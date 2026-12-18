package it.chobady.satori;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.util.List;
import java.util.Locale;

/**
 * La voce dell'assistente: usa il motore di sintesi vocale installato sul telefono
 * (su GrapheneOS non ce n'è uno di serie: SherpaTTS con una voce italiana).
 * Resta viva anche quando la schermata dell'assistente si chiude, così finisce la frase.
 */
final class Parla {

    private Parla() { }

    private static TextToSpeech tts;
    private static int stato = 0;          // 0 avvio, 1 pronta, -1 nessun motore o niente italiano
    private static String inAttesa;
    private static Runnable dopo;          // da fare quando ha finito di parlare (es. riascoltare)
    private static int contatore;
    /** Pezzi ancora da dire in altre lingue: {tag, testo, ripiego in italiano o null}. */
    private static boolean straniera; // la voce è stata spostata su un'altra lingua
    private static boolean inCorso;   // sta dicendo i pezzi della coda
    private static final java.util.ArrayDeque<String[]> coda = new java.util.ArrayDeque<>();
    private static final Handler main = new Handler(Looper.getMainLooper());

    static boolean attiva(Context c) { return Prefs.sp(c).getBoolean("voceParla", true); }

    static void setAttiva(Context c, boolean on) { Prefs.sp(c).edit().putBoolean("voceParla", on).apply(); }

    /** true se manca un motore vocale (o la lingua italiana): l'assistente lo dice una volta. */
    static boolean manca() { return stato == -1; }

    static synchronized void prepara(Context c) {
        if (tts != null && stato == -1) { // magari nel frattempo hai installato una voce: riprovo
            try { tts.shutdown(); } catch (Exception ignored) { }
            tts = null;
        }
        if (tts != null) return;
        stato = 0;
        tts = new TextToSpeech(c.getApplicationContext(), s -> {
            synchronized (Parla.class) {
                if (s != TextToSpeech.SUCCESS || tts == null) { stato = -1; return; }
                int r = tts.setLanguage(Locale.ITALIAN);
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) { stato = -1; return; }
                tts.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
                stato = 1;
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) { }
                    @Override public void onDone(String id) { finito(id); }
                    @Override public void onError(String id) { finito(id); }
                    @Override public void onStop(String id, boolean interrupted) { }
                });
                if (inAttesa != null) { pronuncia(inAttesa); inAttesa = null; }
            }
        });
    }

    /** Dice la frase (se le risposte a voce sono attive). */
    static synchronized void di(Context c, String frase) { di(c, frase, null); }

    /**
     * Dice la frase e, quando ha finito, esegue [poi] sul thread principale (subito se la voce è spenta o manca).
     * Serve per riascoltare dopo una domanda senza che il microfono senta l'assistente.
     */
    static synchronized void di(Context c, String frase, Runnable poi) {
        dopo = null;
        coda.clear();
        inCorso = false;
        if (frase == null || frase.isEmpty() || !attiva(c) || stato == -1) {
            if (poi != null) main.postDelayed(poi, 250);
            return;
        }
        prepara(c);
        dopo = poi;
        String f = pulisci(frase);
        if (stato == 1) pronuncia(f);
        else if (stato == 0) inAttesa = f;
        if (poi != null) {
            // se il motore vocale non risponde, non resto ad aspettare per sempre
            final Runnable p = poi;
            main.postDelayed(() -> { synchronized (Parla.class) { if (dopo == p) { dopo = null; p.run(); } } }, 1500L + f.length() * 90L);
        }
    }

    private static void finito(String id) {
        final Runnable p;
        synchronized (Parla.class) {
            if (!("satori" + contatore).equals(id)) return;
            if (!coda.isEmpty()) { prossimoPezzo(); return; }
            inCorso = false;
            p = dopo;
            dopo = null;
        }
        if (p != null) main.postDelayed(p, 150);
    }

    static synchronized void zitto() {
        inAttesa = null;
        dopo = null;
        coda.clear();
        inCorso = false;
        if (tts != null && stato == 1) try { tts.stop(); } catch (Exception ignored) { }
    }

    static synchronized boolean staParlando() {
        return tts != null && stato == 1 && tts.isSpeaking();
    }

    /**
     * Dice più pezzi di seguito, ognuno nella sua lingua: {"it", "Parola del giorno:"}, {"zh-CN", "你好", "ni hao"}…
     * Se la voce di quella lingua manca, dice il ripiego in italiano (o salta il pezzo). Poi esegue [poi].
     */
    static synchronized void diMisto(Context c, List<String[]> pezzi, Runnable poi) {
        StringBuilder solo = new StringBuilder();
        for (String[] x : pezzi) {
            String t = x[0].startsWith("it") ? x[1] : x.length > 2 ? x[2] : null;
            if (t != null && !t.isEmpty()) solo.append(t).append(' ');
        }
        if (stato != 1 || !attiva(c)) { di(c, solo.toString().trim(), poi); return; } // ancora in avvio o spenta: niente lingue
        dopo = null;
        inAttesa = null;
        coda.clear();
        coda.addAll(pezzi);
        dopo = poi;
        inCorso = true;
        prossimoPezzo();
        if (poi != null) {
            final Runnable p = poi;
            main.postDelayed(() -> { synchronized (Parla.class) { if (dopo == p && coda.isEmpty() && !staParlando()) { dopo = null; p.run(); } } },
                    3000L + solo.length() * 110L);
        }
    }

    private static void prossimoPezzo() {
        String[] x = coda.poll();
        if (x == null) return;
        Locale l = Locale.forLanguageTag(x[0]);
        String testo = x[1];
        int r;
        try { r = tts.setLanguage(l); straniera = !l.getLanguage().equals("it"); } catch (Exception e) { r = TextToSpeech.LANG_NOT_SUPPORTED; }
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            try { tts.setLanguage(Locale.ITALIAN); straniera = false; } catch (Exception ignored) { }
            testo = x.length > 2 ? x[2] : null;
        }
        if (testo == null || testo.isEmpty()) { if (!coda.isEmpty()) prossimoPezzo(); else { inCorso = false; finitoTutto(); } return; }
        try { tts.speak(pulisci(testo), TextToSpeech.QUEUE_FLUSH, new Bundle(), "satori" + (++contatore)); } catch (Exception ignored) { }
        if (coda.isEmpty() && !l.getLanguage().equals("it")) {
            // l'ultimo pezzo era straniero: la prossima frase torna in italiano
            main.postDelayed(() -> { synchronized (Parla.class) { if (coda.isEmpty() && !staParlando() && tts != null && straniera) { tts.setLanguage(Locale.ITALIAN); straniera = false; } } }, 4000);
        }
    }

    private static void finitoTutto() {
        Runnable p = dopo;
        dopo = null;
        if (p != null) main.postDelayed(p, 150);
    }

    private static void pronuncia(String f) {
        if (straniera) try { tts.setLanguage(Locale.ITALIAN); straniera = false; } catch (Exception ignored) { }
        try { tts.speak(f, TextToSpeech.QUEUE_FLUSH, new Bundle(), "satori" + (++contatore)); } catch (Exception ignored) { }
    }

    /**
     * Mette in coda pezzi da dire dopo quelli già in corso, ognuno nella sua lingua (risposte dell'IA che arrivano
     * a frasi). Se non sta parlando parte subito. [poi] (se non è null) si esegue alla fine di tutta la coda.
     */
    static synchronized void accoda(Context c, List<String[]> pezzi, Runnable poi) {
        if (pezzi.isEmpty()) { if (poi != null && !inCorso) main.post(poi); return; }
        if (!attiva(c) || stato == -1) { if (poi != null) main.postDelayed(poi, 250); return; }
        if (stato != 1) { // la voce si sta ancora preparando: dico tutto in italiano
            StringBuilder b = new StringBuilder();
            for (String[] x : pezzi) b.append(x[1]).append(' ');
            prepara(c);
            inAttesa = (inAttesa == null ? "" : inAttesa + " ") + pulisci(b.toString());
            if (poi != null) dopo = poi;
            return;
        }
        coda.addAll(pezzi);
        if (poi != null) dopo = poi;
        if (!inCorso && !staParlando()) { inCorso = true; prossimoPezzo(); }
        else if (!inCorso) inCorso = true; // finita la frase di adesso, finito() prende la coda
    }

    /** Aggiunge una frase in coda a quella che sta dicendo (risposte che arrivano a pezzi); poi esegue [poi]. */
    static synchronized void aggiungi(Context c, String frase, Runnable poi) {
        if (frase == null || frase.isEmpty() || !attiva(c) || stato != 1 || !coda.isEmpty()) { if (poi != null) main.post(poi); return; }
        if (straniera) try { tts.setLanguage(Locale.ITALIAN); straniera = false; } catch (Exception ignored) { }
        dopo = poi;
        try { tts.speak(pulisci(frase), TextToSpeech.QUEUE_ADD, new Bundle(), "satori" + (++contatore)); } catch (Exception ignored) { }
    }

    /** Toglie i simboli che la voce leggerebbe male. */
    static String pulisci(String s) {
        s = s.replace("«", "").replace("»", "").replace("…", ".").replace("·", ",")
                .replace("°", " gradi").replace("↑", "massima ").replace("↓", "minima ")
                .replace("%", " per cento");
        // le emoji non si leggono ("aeroplano", "torta di compleanno"…)
        return Emoji.togli(s).replaceAll("\\s+", " ").trim();
    }
}
