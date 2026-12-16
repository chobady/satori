package it.chobady.satori;

import android.annotation.SuppressLint;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;

/**
 * Registra finché parli: capisce da solo quando hai finito (un attimo di silenzio dopo la voce),
 * poi passa l'audio a Whisper. Mentre parli manda il "livello" della voce per animare la schermata.
 */
final class AscoltoWhisper implements Runnable {

    static final int HZ = 16000;
    private static final int FRAME = 480;                 // 30 ms
    private static final int SILENZIO_FINE_MS = 800;      // dopo che hai parlato
    private static final int MAX_MS = 12_000;             // frase lunghissima: mi fermo comunque

    interface Ascoltatore {
        void livello(float zeroUno);
        void staCapendo();
        void fine(Whisper.Risultato r);
        void silenzio();
        void errore(String messaggio);
    }

    private final Handler main;
    private final Ascoltatore a;
    private final String suggerimento;
    private final boolean inglese;
    private final long attesaMs;
    private volatile boolean attivo = true;

    AscoltoWhisper(Handler main, Ascoltatore a, String suggerimento, boolean inglese, long attesaMs) {
        this.main = main;
        this.a = a;
        this.suggerimento = suggerimento;
        this.inglese = inglese;
        this.attesaMs = attesaMs;
    }

    void avvia() { new Thread(this, "voce-whisper").start(); }

    void ferma() { attivo = false; }

    @SuppressLint("MissingPermission")
    @Override
    public void run() {
        AudioRecord rec = null;
        short[] tutto = new short[HZ * MAX_MS / 1000];
        int n = 0;
        try {
            int min = AudioRecord.getMinBufferSize(HZ, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, HZ, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(min, HZ));
            if (rec.getState() != AudioRecord.STATE_INITIALIZED) { post(() -> a.errore("microfono occupato")); return; }
            rec.startRecording();
            short[] frame = new short[FRAME];
            double rumore = -1;           // livello del rumore di fondo (si adatta nei primi istanti)
            int voceFrames = 0, silenzioMs = 0, tot = 0;
            boolean parlato = false;
            int inizio = 0;               // tengo un po' di audio prima della voce
            while (attivo) {
                int r = rec.read(frame, 0, FRAME);
                if (r <= 0) continue;
                double e = 0;
                for (int i = 0; i < r; i++) e += (double) frame[i] * frame[i];
                double rms = Math.sqrt(e / r);
                if (n + r <= tutto.length) { System.arraycopy(frame, 0, tutto, n, r); n += r; }
                tot += r * 1000 / HZ;

                if (rumore < 0) rumore = rms;
                else if (!parlato && voceFrames == 0) rumore = rumore * 0.9 + rms * 0.1;
                double soglia = Math.max(rumore * 2.6, 420);
                boolean voce = rms > soglia;
                final float liv = (float) Math.min(1, rms / Math.max(soglia * 3, 1));
                post(() -> a.livello(liv));

                if (voce) {
                    voceFrames++;
                    silenzioMs = 0;
                    if (!parlato && voceFrames >= 3) {
                        parlato = true;
                        inizio = Math.max(0, n - HZ * 400 / 1000 - voceFrames * FRAME); // 0,4 s prima
                    }
                } else {
                    if (!parlato) voceFrames = Math.max(0, voceFrames - 1);
                    silenzioMs += r * 1000 / HZ;
                }
                if (parlato && silenzioMs >= SILENZIO_FINE_MS) break;
                if (!parlato && tot >= attesaMs) { post(a::silenzio); return; }
                if (n >= tutto.length) break;
            }
            if (!attivo) return;
            try { rec.stop(); } catch (Exception ignored) { }
            if (!parlato) { post(a::silenzio); return; }
            post(a::staCapendo);
            float[] f = new float[n - inizio];
            for (int i = inizio; i < n; i++) f[i - inizio] = tutto[i] / 32768f;
            final Whisper.Risultato res = Whisper.trascrivi(f, suggerimento, inglese);
            if (res == null) post(a::silenzio); else post(() -> a.fine(res));
        } catch (Exception ex) {
            final String m = ex.getMessage();
            post(() -> a.errore(m));
        } finally {
            if (rec != null) { try { rec.stop(); } catch (Exception ignored) { } rec.release(); }
        }
    }

    private void post(Runnable r) { if (attivo) main.post(r); }
}
