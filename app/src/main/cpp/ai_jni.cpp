// Ponte tra Java e llama.cpp: il modello di intelligenza artificiale che gira sul telefono, senza rete.
// Carica il modello (GGUF, letto dal disco con mmap), riceve il prompt già formattato e restituisce
// la risposta un pezzo alla volta, così Satori può iniziare a parlare prima che abbia finito.
#include <jni.h>
#include <algorithm>
#include <string>
#include <vector>
#include <android/log.h>
#include "llama.h"

#define LOG(...) __android_log_print(ANDROID_LOG_INFO, "SatoriAI", __VA_ARGS__)

struct Ai {
    llama_model *model = nullptr;
    llama_context *ctx = nullptr;
    const llama_vocab *vocab = nullptr;
    std::vector<llama_token> inMemoria; // token già calcolati nel contesto (per riusare l'inizio uguale)
};

static void zitto(ggml_log_level level, const char *text, void *) {
    if (level >= GGML_LOG_LEVEL_WARN) __android_log_print(ANDROID_LOG_WARN, "SatoriAI", "%s", text);
}

extern "C" JNIEXPORT jlong JNICALL
Java_it_chobady_satori_Cervello_nativeLoad(JNIEnv *env, jclass, jstring path, jint nCtx, jint threads) {
    static bool init = false;
    if (!init) { llama_log_set(zitto, nullptr); llama_backend_init(); init = true; }
    const char *p = env->GetStringUTFChars(path, nullptr);
    llama_model_params mp = llama_model_default_params();
    mp.n_gpu_layers = 0;
    mp.load_mode = LLAMA_LOAD_MODE_MMAP;
    // niente copia "riordinata" dei pesi in RAM: con 4 GB di modello su 8 GB di telefono
    // è meglio che restino nel file mappato (Android può liberare quelle pagine e rileggerle)
    mp.use_extra_bufts = false;
    llama_model *model = llama_model_load_from_file(p, mp);
    env->ReleaseStringUTFChars(path, p);
    if (!model) return 0;
    llama_context_params cp = llama_context_default_params();
    cp.n_ctx = nCtx;
    cp.n_batch = 512;
    cp.n_ubatch = 512;
    cp.n_threads = threads;
    cp.n_threads_batch = threads;
    llama_context *ctx = llama_init_from_model(model, cp);
    if (!ctx) { llama_model_free(model); return 0; }
    Ai *ai = new Ai();
    ai->model = model;
    ai->ctx = ctx;
    ai->vocab = llama_model_get_vocab(model);
    return reinterpret_cast<jlong>(ai);
}

extern "C" JNIEXPORT void JNICALL
Java_it_chobady_satori_Cervello_nativeFree(JNIEnv *, jclass, jlong h) {
    auto *ai = reinterpret_cast<Ai *>(h);
    if (!ai) return;
    if (ai->ctx) llama_free(ai->ctx);
    if (ai->model) llama_model_free(ai->model);
    delete ai;
}

// Genera la risposta al prompt (già nel formato del modello). Ogni pezzo di testo (byte UTF-8) va a
// pezzi.pezzo(byte[]): se risponde false mi fermo. Ritorna il numero di token generati, o -1 se qualcosa va storto.
extern "C" JNIEXPORT jint JNICALL
Java_it_chobady_satori_Cervello_nativeGenerate(JNIEnv *env, jclass, jlong h, jbyteArray promptUtf8, jint maxTokens,
                                              jfloat temp, jobject pezzi) {
    auto *ai = reinterpret_cast<Ai *>(h);
    if (!ai) return -1;
    jclass cls = env->GetObjectClass(pezzi);
    jmethodID metodo = env->GetMethodID(cls, "pezzo", "([B)Z");
    if (!metodo) return -1;

    jsize len = env->GetArrayLength(promptUtf8);
    std::string prompt(len, '\0');
    env->GetByteArrayRegion(promptUtf8, 0, len, reinterpret_cast<jbyte *>(&prompt[0]));

    int n = -llama_tokenize(ai->vocab, prompt.c_str(), (int32_t) prompt.size(), nullptr, 0, true, true);
    if (n <= 0) return -1;
    std::vector<llama_token> tok(n);
    if (llama_tokenize(ai->vocab, prompt.c_str(), (int32_t) prompt.size(), tok.data(), n, true, true) < 0) return -1;
    const int nCtx = (int) llama_n_ctx(ai->ctx);
    if (n + maxTokens > nCtx) {
        // troppo lungo: tengo la fine (la domanda è in fondo)
        int keep = nCtx - maxTokens - 8;
        if (keep < 32) return -1;
        tok.erase(tok.begin(), tok.end() - keep);
        n = keep;
    }

    // riuso l'inizio uguale alla volta scorsa (le istruzioni fisse): ricalcolo solo il resto
    llama_memory_t mem = llama_get_memory(ai->ctx);
    int uguali = 0;
    while (uguali < (int) ai->inMemoria.size() && uguali < n - 1 && ai->inMemoria[uguali] == tok[uguali]) uguali++;
    if (!llama_memory_seq_rm(mem, 0, uguali, -1)) { llama_memory_clear(mem, true); uguali = 0; }
    ai->inMemoria.assign(tok.begin(), tok.begin() + uguali);

    // il resto del prompt a pezzi di n_batch token
    const int nBatch = (int) llama_n_batch(ai->ctx);
    for (int i = uguali; i < n; i += nBatch) {
        int m = std::min(nBatch, n - i);
        if (llama_decode(ai->ctx, llama_batch_get_one(tok.data() + i, m)) != 0) {
            llama_memory_clear(mem, true);
            ai->inMemoria.clear();
            return -1;
        }
        ai->inMemoria.insert(ai->inMemoria.end(), tok.begin() + i, tok.begin() + i + m);
    }

    llama_sampler *smpl = llama_sampler_chain_init(llama_sampler_chain_default_params());
    if (temp <= 0.0f) {
        llama_sampler_chain_add(smpl, llama_sampler_init_greedy());
    } else {
        llama_sampler_chain_add(smpl, llama_sampler_init_top_k(20));
        llama_sampler_chain_add(smpl, llama_sampler_init_top_p(0.8f, 1));
        llama_sampler_chain_add(smpl, llama_sampler_init_temp(temp));
        llama_sampler_chain_add(smpl, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    }

    int generati = 0;
    char buf[256];
    for (; generati < maxTokens; generati++) {
        llama_token t = llama_sampler_sample(smpl, ai->ctx, -1);
        if (llama_vocab_is_eog(ai->vocab, t)) break;
        int k = llama_token_to_piece(ai->vocab, t, buf, sizeof(buf), 0, false);
        if (k > 0) {
            jbyteArray a = env->NewByteArray(k);
            env->SetByteArrayRegion(a, 0, k, reinterpret_cast<const jbyte *>(buf));
            jboolean ancora = env->CallBooleanMethod(pezzi, metodo, a);
            env->DeleteLocalRef(a);
            if (env->ExceptionCheck() || !ancora) { generati++; break; }
        }
        llama_token tt = t;
        if (llama_decode(ai->ctx, llama_batch_get_one(&tt, 1)) != 0) break;
        ai->inMemoria.push_back(t);
    }
    llama_sampler_free(smpl);
    return generati;
}

// Prepara le istruzioni fisse (l'inizio di ogni prompt): le legge dal file salvato se c'è e combacia,
// altrimenti le calcola una volta e le salva. Così la prima domanda non aspetta il calcolo delle istruzioni.
// Ritorna 1 se le ha lette dal file, 2 se le ha calcolate, -1 se qualcosa è andato storto.
extern "C" JNIEXPORT jint JNICALL
Java_it_chobady_satori_Cervello_nativeWarm(JNIEnv *env, jclass, jlong h, jbyteArray prefixUtf8, jstring statePath) {
    auto *ai = reinterpret_cast<Ai *>(h);
    if (!ai) return -1;
    jsize len = env->GetArrayLength(prefixUtf8);
    std::string prefix(len, '\0');
    env->GetByteArrayRegion(prefixUtf8, 0, len, reinterpret_cast<jbyte *>(&prefix[0]));
    int n = -llama_tokenize(ai->vocab, prefix.c_str(), (int32_t) prefix.size(), nullptr, 0, true, true);
    if (n <= 0 || n > (int) llama_n_ctx(ai->ctx) / 2) return -1;
    std::vector<llama_token> tok(n);
    llama_tokenize(ai->vocab, prefix.c_str(), (int32_t) prefix.size(), tok.data(), n, true, true);

    // già pronte in memoria?
    if ((int) ai->inMemoria.size() >= n && std::equal(tok.begin(), tok.end(), ai->inMemoria.begin())) return 1;

    const char *path = env->GetStringUTFChars(statePath, nullptr);
    std::string p(path);
    env->ReleaseStringUTFChars(statePath, path);
    llama_memory_t mem = llama_get_memory(ai->ctx);

    std::vector<llama_token> letti(n + 16);
    size_t quanti = 0;
    if (llama_state_load_file(ai->ctx, p.c_str(), letti.data(), letti.size(), &quanti) && (int) quanti == n
        && std::equal(tok.begin(), tok.end(), letti.begin())) {
        ai->inMemoria = tok;
        return 1;
    }
    llama_memory_clear(mem, true);
    ai->inMemoria.clear();
    const int nBatch = (int) llama_n_batch(ai->ctx);
    for (int i = 0; i < n; i += nBatch) {
        int m = std::min(nBatch, n - i);
        if (llama_decode(ai->ctx, llama_batch_get_one(tok.data() + i, m)) != 0) {
            llama_memory_clear(mem, true);
            ai->inMemoria.clear();
            return -1;
        }
    }
    ai->inMemoria = tok;
    llama_state_save_file(ai->ctx, p.c_str(), tok.data(), tok.size());
    return 2;
}
