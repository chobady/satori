package it.chobady.satori;

import android.content.Context;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Whisper (whisper.cpp) sul telefono: il riconoscimento della voce preciso, italiano e inglese insieme.
 * Il modello (circa 190 MB) si scarica una volta sola; poi tutto avviene offline.
 */
final class Whisper {

    private Whisper() { }

    static final String URL_MODELLO = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small-q5_1.bin";
    static final int MB = 190;

    private static boolean libreria;
    private static long ctx;

    static {
        try { System.loadLibrary("satori_voce"); libreria = true; } catch (Throwable t) { libreria = false; }
    }

    private static native long nativeInit(String path);
    private static native void nativeFree(long ctx);
    private static native byte[] nativeTranscribe(long ctx, float[] audio, String prompt, String lingue, int threads);

    static boolean disponibile() { return libreria; }

    static File file(Context c) { return new File(c.getFilesDir(), "whisper-small-q5_1.bin"); }

    static boolean pronto(Context c) { return libreria && file(c).length() > 100L * 1024 * 1024; }

    /** Whisper è il motore scelto (si torna a Vosk dalle Impostazioni). */
    static boolean attivo(Context c) { return Prefs.sp(c).getBoolean("voceWhisper", true); }

    static void setAttivo(Context c, boolean on) { Prefs.sp(c).edit().putBoolean("voceWhisper", on).apply(); }

    /** Carica il modello in memoria (qualche secondo la prima volta, poi resta caricato). */
    static synchronized boolean carica(Context c) {
        if (ctx != 0) return true;
        if (!pronto(c)) return false;
        ctx = nativeInit(file(c).getAbsolutePath());
        return ctx != 0;
    }

    static synchronized void libera() {
        if (ctx != 0) { nativeFree(ctx); ctx = 0; }
    }

    static final class Risultato {
        final String lingua, testo;
        Risultato(String lingua, String testo) { this.lingua = lingua; this.testo = testo; }
    }

    /** Trascrive l'audio (16 kHz, valori tra -1 e 1). Null se non ha capito niente. */
    static synchronized Risultato trascrivi(float[] audio, String suggerimento, boolean inglese) {
        if (ctx == 0 || audio.length < 1600) return null;
        int threads = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() / 2)); // solo i core veloci
        byte[] b = nativeTranscribe(ctx, audio, suggerimento, inglese ? "it,en" : "it", threads);
        if (b == null || b.length == 0) return null;
        String s = new String(b, StandardCharsets.UTF_8);
        int tab = s.indexOf('\t');
        if (tab < 0) return null;
        String testo = pulisci(s.substring(tab + 1));
        return testo.isEmpty() ? null : new Risultato(s.substring(0, tab), testo);
    }

    /** Toglie i "rumori" tipici di Whisper: [musica], (ride), puntini, frasi fantasma sul silenzio. */
    static String pulisci(String t) {
        t = t.replaceAll("\\[[^\\]]*\\]", " ").replaceAll("\\([^)]*\\)", " ").replaceAll("\\*[^*]*\\*", " ");
        t = t.replaceAll("\\s+", " ").trim();
        String n = Voce.norm(t);
        String[] fantasmi = {"sottotitoli a cura di", "sottotitoli creati dalla comunita", "grazie per la visione",
                "thanks for watching", "thank you for watching", "sottotitoli e revisione a cura di", "amara org"};
        for (String f : fantasmi) if (n.contains(f)) return "";
        return t;
    }

    /** Scarica il modello. Da chiamare fuori dal thread principale. */
    static void scarica(Context c, VoceModel.Progresso p) throws IOException {
        File out = file(c), tmp = new File(c.getFilesDir(), "whisper.part");
        String url = URL_MODELLO;
        HttpURLConnection conn = null;
        for (int hop = 0; hop < 6; hop++) { // Hugging Face reindirizza verso il suo archivio
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("User-Agent", "Satori");
            int code = conn.getResponseCode();
            if (code >= 300 && code < 400 && conn.getHeaderField("Location") != null) {
                url = new URL(new URL(url), conn.getHeaderField("Location")).toString();
                conn.disconnect();
                continue;
            }
            if (code != 200) throw new IOException("server: " + code);
            break;
        }
        long total = conn.getContentLengthLong();
        if (total <= 0) total = MB * 1024L * 1024L;
        try (InputStream in = new BufferedInputStream(conn.getInputStream()); OutputStream os = new FileOutputStream(tmp)) {
            byte[] buf = new byte[128 * 1024];
            long done = 0;
            int n, last = -1;
            while ((n = in.read(buf)) > 0) {
                os.write(buf, 0, n);
                done += n;
                int pc = (int) Math.min(99, done * 100 / total);
                if (pc != last) { last = pc; if (p != null) p.su(pc); }
            }
        } finally {
            conn.disconnect();
        }
        if (tmp.length() < 100L * 1024 * 1024) { tmp.delete(); throw new IOException("file incompleto"); }
        libera();
        if (out.exists()) out.delete();
        if (!tmp.renameTo(out)) throw new IOException("salvataggio");
        if (p != null) p.su(100);
    }

    static void elimina(Context c) {
        libera();
        //noinspection ResultOfMethodCallIgnored
        file(c).delete();
    }
}
