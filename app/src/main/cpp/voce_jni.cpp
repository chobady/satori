// Ponte tra Java e whisper.cpp: carica il modello e trascrive un pezzo di audio (16 kHz, mono, float).
// Sceglie da solo tra italiano e inglese e accetta un "suggerimento" (nomi dei contatti, app…).
#include <jni.h>
#include <string>
#include <vector>
#include <android/log.h>
#include "whisper.h"

#define LOG(...) __android_log_print(ANDROID_LOG_INFO, "SatoriWhisper", __VA_ARGS__)

extern "C" JNIEXPORT jlong JNICALL
Java_it_chobady_satori_Whisper_nativeInit(JNIEnv *env, jclass, jstring path) {
    const char *p = env->GetStringUTFChars(path, nullptr);
    whisper_context_params cp = whisper_context_default_params();
    cp.use_gpu = false;
    whisper_context *ctx = whisper_init_from_file_with_params(p, cp);
    env->ReleaseStringUTFChars(path, p);
    return reinterpret_cast<jlong>(ctx);
}

extern "C" JNIEXPORT void JNICALL
Java_it_chobady_satori_Whisper_nativeFree(JNIEnv *, jclass, jlong ptr) {
    if (ptr) whisper_free(reinterpret_cast<whisper_context *>(ptr));
}

// Ritorna i byte UTF-8 di "lingua\ttesto" (es. "it\tChiama Marco."), vuoti se non ha capito niente.
// (byte e non stringa: NewStringUTF non accetta tutti i caratteri che Whisper può scrivere)
// [lingue]: "it,en" per scegliere tra le due; una sola lingua per forzarla.
static jbyteArray bytes(JNIEnv *env, const std::string &s) {
    jbyteArray a = env->NewByteArray((jsize) s.size());
    env->SetByteArrayRegion(a, 0, (jsize) s.size(), reinterpret_cast<const jbyte *>(s.data()));
    return a;
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_it_chobady_satori_Whisper_nativeTranscribe(JNIEnv *env, jclass, jlong ptr, jfloatArray audio,
                                                jstring prompt, jstring lingue, jint threads) {
    auto *ctx = reinterpret_cast<whisper_context *>(ptr);
    if (!ctx) return bytes(env, "");
    jsize n = env->GetArrayLength(audio);
    std::vector<float> pcm(n);
    env->GetFloatArrayRegion(audio, 0, n, pcm.data());

    const char *pr = prompt ? env->GetStringUTFChars(prompt, nullptr) : nullptr;
    const char *lg = lingue ? env->GetStringUTFChars(lingue, nullptr) : nullptr;
    std::string lingueS = lg ? lg : "it";
    std::string lang = "it";

    // lingua: se le opzioni sono più d'una, lascio decidere a Whisper ma solo tra quelle
    if (lingueS.find(',') != std::string::npos) {
        if (whisper_pcm_to_mel(ctx, pcm.data(), (int) pcm.size(), threads) == 0) {
            std::vector<float> probs(whisper_lang_max_id() + 1, 0.0f);
            if (whisper_lang_auto_detect(ctx, 0, threads, probs.data()) >= 0) {
                float best = -1;
                size_t start = 0;
                while (start <= lingueS.size()) {
                    size_t end = lingueS.find(',', start);
                    std::string code = lingueS.substr(start, end == std::string::npos ? std::string::npos : end - start);
                    int id = whisper_lang_id(code.c_str());
                    if (id >= 0 && probs[id] > best) { best = probs[id]; lang = code; }
                    if (end == std::string::npos) break;
                    start = end + 1;
                }
            }
        }
    } else {
        lang = lingueS;
    }

    whisper_full_params p = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    p.n_threads = threads;
    p.language = lang.c_str();
    p.translate = false;
    p.no_context = true;
    p.single_segment = true;
    p.no_timestamps = true;
    p.print_progress = false;
    p.print_realtime = false;
    p.print_special = false;
    p.print_timestamps = false;
    p.suppress_blank = true;
    p.suppress_nst = true;
    p.temperature = 0.0f;
    p.max_tokens = 96;
    p.initial_prompt = pr;

    std::string out;
    if (whisper_full(ctx, p, pcm.data(), (int) pcm.size()) == 0) {
        int segs = whisper_full_n_segments(ctx);
        for (int i = 0; i < segs; i++) out += whisper_full_get_segment_text(ctx, i);
    }
    if (pr) env->ReleaseStringUTFChars(prompt, pr);
    if (lg) env->ReleaseStringUTFChars(lingue, lg);

    // tolgo spazi all'inizio
    size_t k = out.find_first_not_of(" \t\n");
    out = k == std::string::npos ? "" : out.substr(k);
    if (out.empty()) return bytes(env, "");
    return bytes(env, lang + "\t" + out);
}
