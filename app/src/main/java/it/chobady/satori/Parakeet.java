package it.chobady.satori;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.k2fsa.sherpa.onnx.OfflineModelConfig;
import com.k2fsa.sherpa.onnx.OfflineRecognizer;
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig;
import com.k2fsa.sherpa.onnx.OfflineStream;
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Parakeet TDT 0.6B v3 (NVIDIA): riconoscimento della voce sul telefono, più preciso di Vosk,
 * 25 lingue europee (italiano e inglese insieme), punteggiatura e maiuscole. Gira con sherpa-onnx.
 * Non ascolta in diretta: registra la frase intera ({@link AscoltoParakeet}) e la trascrive in un attimo.
 * Il modello (~670 MB) si scarica a parte, da Impostazioni › Assistente vocale.
 */
final class Parakeet {

    private Parakeet() { }

    /** Gli stessi file, già estratti, nella copia di sherpa-onnx su Hugging Face: niente da decomprimere sul telefono. */
    static final String URL_HF = "https://huggingface.co/csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8/resolve/main/";
    /** L'archivio originale (.tar.bz2): estrarlo sul telefono è lentissimo, serve solo se Hugging Face non risponde. */
    static final String URL = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8.tar.bz2";
    static final int MB_DOWNLOAD = 670, MB_SPAZIO = 680;
    private static final String[] FILE = {"tokens.txt", "joiner.int8.onnx", "decoder.int8.onnx", "encoder.int8.onnx"};
    /** Le dimensioni esatte dei file (per controllare che siano arrivati interi). */
    private static final long[] BYTE = {93939L, 6355277L, 11845274L, 653312901L};

    interface Progresso { void su(int percento); }

    static File dir(Context c) { return new File(c.getFilesDir(), "parakeet"); }

    static boolean pronto(Context c) { return new File(dir(c), ".ok").exists(); }

    /** Scelto nelle impostazioni (e scaricato): l'assistente usa Parakeet invece di Vosk. */
    static boolean attivo(Context c) { return Prefs.sp(c).getBoolean("parakeet", false); }

    static void setAttivo(Context c, boolean on) { Prefs.sp(c).edit().putBoolean("parakeet", on).apply(); }

    static boolean usa(Context c) { return attivo(c) && pronto(c); }

    // ------------------------------------------------------------------ scaricare

    /**
     * Scarica il modello. Prima i quattro file già pronti da Hugging Face (va alla velocità della rete);
     * se non si può, l'archivio .tar.bz2 di GitHub estratto mentre arriva (molto più lento: il telefono deve decomprimere).
     * Da chiamare fuori dal thread principale.
     */
    static void scarica(Context c, Progresso p) throws IOException {
        File out = dir(c);
        elimina(c);
        if (!out.mkdirs() && !out.isDirectory()) throw new IOException("cartella");
        try {
            scaricaFile(out, p);
        } catch (IOException e) {
            elimina(c);
            if (!out.mkdirs() && !out.isDirectory()) throw new IOException("cartella");
            scaricaArchivio(out, p);
        }
        for (int i = 0; i < FILE.length; i++) {
            if (new File(out, FILE[i]).length() != BYTE[i]) { elimina(c); throw new IOException("modello incompleto"); }
        }
        //noinspection ResultOfMethodCallIgnored
        new File(out, ".ok").createNewFile();
        if (p != null) p.su(100);
    }

    private static void scaricaFile(File out, Progresso p) throws IOException {
        long totale = 0;
        for (long b : BYTE) totale += b;
        final long[] fatti = {0};
        final int[] ultimo = {-1};
        byte[] buf = new byte[512 * 1024];
        for (int i = 0; i < FILE.length; i++) {
            HttpURLConnection conn = apri(URL_HF + FILE[i]);
            if (conn == null) throw new IOException("non c'è: " + FILE[i]);
            File f = new File(out, FILE[i] + ".part");
            try (InputStream in = new BufferedInputStream(conn.getInputStream(), 512 * 1024); OutputStream os = new FileOutputStream(f)) {
                int n;
                while ((n = in.read(buf)) > 0) {
                    os.write(buf, 0, n);
                    fatti[0] += n;
                    int pc = (int) Math.min(99, fatti[0] * 100 / totale);
                    if (pc != ultimo[0]) { ultimo[0] = pc; if (p != null) p.su(pc); }
                }
            } finally {
                conn.disconnect();
            }
            if (f.length() != BYTE[i] || !f.renameTo(new File(out, FILE[i]))) throw new IOException("file incompleto: " + FILE[i]);
        }
    }

    private static void scaricaArchivio(File out, Progresso p) throws IOException {
        HttpURLConnection conn = apri(URL);
        if (conn == null) throw new IOException("modello non trovato");
        final long total = conn.getContentLengthLong() > 0 ? conn.getContentLengthLong() : 490L * 1024 * 1024;
        final long[] letti = {0};
        final int[] ultimo = {-1};
        // il conteggio sta sotto il buffer: riceve blocchi grandi, non un byte alla volta
        InputStream conta = new FilterInputStream(conn.getInputStream()) {
            @Override public int read() throws IOException {
                int b = super.read();
                if (b >= 0) avanza(1);
                return b;
            }
            @Override public int read(byte[] buf, int off, int len) throws IOException {
                int n = super.read(buf, off, len);
                if (n > 0) avanza(n);
                return n;
            }
            private void avanza(int n) {
                letti[0] += n;
                int pc = (int) Math.min(99, letti[0] * 100 / total);
                if (pc != ultimo[0]) { ultimo[0] = pc; if (p != null) p.su(pc); }
            }
        };
        byte[] buf = new byte[512 * 1024];
        try (TarArchiveInputStream tar = new TarArchiveInputStream(new BZip2CompressorInputStream(new BufferedInputStream(conta, 512 * 1024)))) {
            TarArchiveEntry e;
            while ((e = tar.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                String nome = e.getName().substring(e.getName().lastIndexOf('/') + 1);
                boolean serve = false;
                for (String f : FILE) if (f.equals(nome)) serve = true;
                if (!serve) continue;
                File f = new File(out, nome + ".part");
                try (OutputStream os = new FileOutputStream(f)) {
                    int n;
                    while ((n = tar.read(buf)) > 0) os.write(buf, 0, n);
                }
                if (!f.renameTo(new File(out, nome))) throw new IOException("salvataggio");
            }
        } finally {
            conn.disconnect();
        }
    }

    /** Apre il download seguendo i rimandi (GitHub e Hugging Face rimandano ai loro server dei file); null se non c'è. */
    private static HttpURLConnection apri(String indirizzo) throws IOException {
        String url = indirizzo;
        for (int hop = 0; hop < 8; hop++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(60000);
            conn.setInstanceFollowRedirects(false);
            int code = conn.getResponseCode();
            if (code >= 300 && code < 400 && conn.getHeaderField("Location") != null) {
                url = new URL(new URL(url), conn.getHeaderField("Location")).toString();
                conn.disconnect();
                continue;
            }
            if (code == 404 || code == 401 || code == 403) { conn.disconnect(); return null; }
            if (code != 200) { conn.disconnect(); throw new IOException("server: " + code); }
            return conn;
        }
        throw new IOException("troppi rimandi");
    }

    static synchronized void elimina(Context c) {
        libera();
        File d = dir(c);
        File[] fs = d.listFiles();
        if (fs != null) for (File f : fs) //noinspection ResultOfMethodCallIgnored
            f.delete();
        //noinspection ResultOfMethodCallIgnored
        d.delete();
    }

    // ------------------------------------------------------------------ trascrivere

    private static OfflineRecognizer riconoscitore;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Runnable LIBERA = Parakeet::libera;

    /** Carica il modello (un secondo o due la prima volta). Da chiamare fuori dal thread principale. */
    static synchronized boolean carica(Context c) {
        MAIN.removeCallbacks(LIBERA);
        if (riconoscitore != null) return true;
        if (!pronto(c)) return false;
        try {
            String d = dir(c).getAbsolutePath() + "/";
            OfflineTransducerModelConfig t = new OfflineTransducerModelConfig();
            t.setEncoder(d + "encoder.int8.onnx");
            t.setDecoder(d + "decoder.int8.onnx");
            t.setJoiner(d + "joiner.int8.onnx");
            OfflineModelConfig m = new OfflineModelConfig();
            m.setTransducer(t);
            m.setTokens(d + "tokens.txt");
            m.setModelType("nemo_transducer");
            m.setNumThreads(Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() / 2)));
            m.setProvider("cpu");
            m.setDebug(false);
            OfflineRecognizerConfig cfg = new OfflineRecognizerConfig();
            cfg.setModelConfig(m);
            cfg.setDecodingMethod("greedy_search");
            riconoscitore = new OfflineRecognizer(null, cfg);
            return true;
        } catch (Throwable e) {
            riconoscitore = null;
            return false;
        }
    }

    /** Il testo detto (audio a 16 kHz, valori da -1 a 1), o "" se non ha capito niente. */
    static synchronized String trascrivi(float[] audio) {
        if (riconoscitore == null) return "";
        OfflineStream s = riconoscitore.createStream();
        try {
            s.acceptWaveform(audio, AscoltoParakeet.HZ);
            riconoscitore.decode(s);
            String t = riconoscitore.getResult(s).getText();
            return t == null ? "" : t.trim();
        } finally {
            s.release();
        }
    }

    /** Il modello occupa molta memoria: dopo un po' che l'assistente è chiuso lo libero. */
    static void liberaFra(long ms) {
        MAIN.removeCallbacks(LIBERA);
        MAIN.postDelayed(LIBERA, ms);
    }

    static synchronized void libera() {
        if (riconoscitore != null) {
            try { riconoscitore.release(); } catch (Throwable ignored) { }
            riconoscitore = null;
        }
    }
}
