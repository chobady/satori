package it.chobady.satori;

import android.annotation.SuppressLint;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;

import org.json.JSONArray;
import org.json.JSONObject;
import org.vosk.Recognizer;

/**
 * Ascolta il microfono e passa lo stesso audio a due riconoscitori (italiano e, se c'è, inglese).
 * Alla fine della frase consegna i due testi con la loro "sicurezza" (0..1): sceglie poi chi li usa.
 */
final class Ascolto implements Runnable {

    static final int HZ = 16000;

    interface Ascoltatore {
        void parziale(String testo);
        void fine(String it, double sicIt, String en, double sicEn);
        void silenzio();
        void errore(String messaggio);
    }

    private final Recognizer it, en;
    private final Handler main;
    private final Ascoltatore a;
    private final long timeoutMs;
    private volatile boolean attivo = true;
    private Thread thread;

    Ascolto(Recognizer it, Recognizer en, Handler main, Ascoltatore a, long timeoutMs) {
        this.it = it;
        this.en = en;
        this.main = main;
        this.a = a;
        this.timeoutMs = timeoutMs;
    }

    void avvia() {
        thread = new Thread(this, "voce-ascolto");
        thread.start();
    }

    void ferma() { attivo = false; }

    @SuppressLint("MissingPermission")
    @Override
    public void run() {
        AudioRecord rec = null;
        try {
            int min = AudioRecord.getMinBufferSize(HZ, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, HZ, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(min, HZ));
            if (rec.getState() != AudioRecord.STATE_INITIALIZED) { post(() -> a.errore("microfono occupato")); return; }
            rec.startRecording();
            byte[] buf = new byte[3200]; // 0,1 secondi
            long start = System.currentTimeMillis();
            String ultimo = "";
            String enFinale = null;
            while (attivo) {
                int n = rec.read(buf, 0, buf.length);
                if (n <= 0) continue;
                boolean fineIt = it.acceptWaveForm(buf, n);
                boolean fineEn = en != null && en.acceptWaveForm(buf, n);
                // l'inglese può finire prima: tengo da parte la sua frase e aspetto l'italiano
                if (fineEn) {
                    String r = en.getResult();
                    if (!testo(r).isEmpty()) enFinale = r;
                }
                if (fineIt) {
                    String rIt = it.getResult();
                    String rEn = en == null ? null : (enFinale != null ? enFinale : en.getFinalResult());
                    String tIt = testo(rIt), tEn = testo(rEn);
                    if (!tIt.isEmpty() || !tEn.isEmpty()) { consegna(tIt, rIt, tEn, rEn); return; }
                    enFinale = null; // pausa senza parole: continuo ad ascoltare
                } else if (enFinale != null && campo(it.getPartialResult(), "partial").isEmpty()) {
                    // l'italiano non ha sentito niente ma l'inglese sì
                    consegna("", null, testo(enFinale), enFinale);
                    return;
                } else {
                    String p = campo(it.getPartialResult(), "partial");
                    if (p.isEmpty() && en != null) p = campo(en.getPartialResult(), "partial");
                    if (!p.equals(ultimo)) {
                        ultimo = p;
                        final String q = p;
                        post(() -> a.parziale(q));
                    }
                }
                if (System.currentTimeMillis() - start > timeoutMs) {
                    String rIt = it.getFinalResult();
                    String rEn = en == null ? null : (enFinale != null ? enFinale : en.getFinalResult());
                    String tIt = testo(rIt), tEn = testo(rEn);
                    if (tIt.isEmpty() && tEn.isEmpty()) post(a::silenzio); else consegna(tIt, rIt, tEn, rEn);
                    return;
                }
            }
        } catch (Exception e) {
            final String m = e.getMessage();
            post(() -> a.errore(m));
        } finally {
            if (rec != null) { try { rec.stop(); } catch (Exception ignored) { } rec.release(); }
            try { it.close(); } catch (Exception ignored) { }
            if (en != null) try { en.close(); } catch (Exception ignored) { }
        }
    }

    private void consegna(String tIt, String rIt, String tEn, String rEn) {
        final double sIt = sicurezza(rIt), sEn = sicurezza(rEn);
        post(() -> a.fine(tIt, sIt, tEn, sEn));
    }

    private void post(Runnable r) { if (attivo) main.post(r); }

    private static String testo(String json) { return campo(json, "text"); }

    static String campo(String json, String k) {
        if (json == null) return "";
        try { return new JSONObject(json).optString(k, "").trim(); } catch (Exception e) { return ""; }
    }

    /** Media della sicurezza delle parole (serve setWords(true) sul riconoscitore); 0 se non c'è. */
    static double sicurezza(String json) {
        if (json == null) return 0;
        try {
            JSONArray w = new JSONObject(json).optJSONArray("result");
            if (w == null || w.length() == 0) return 0;
            double s = 0;
            for (int i = 0; i < w.length(); i++) s += w.getJSONObject(i).optDouble("conf", 0);
            return s / w.length();
        } catch (Exception e) {
            return 0;
        }
    }
}
