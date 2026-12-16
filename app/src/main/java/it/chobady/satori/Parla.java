package it.chobady.satori;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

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
            p = dopo;
            dopo = null;
        }
        if (p != null) main.postDelayed(p, 150);
    }

    static synchronized void zitto() {
        inAttesa = null;
        dopo = null;
        if (tts != null && stato == 1) try { tts.stop(); } catch (Exception ignored) { }
    }

    static synchronized boolean staParlando() {
        return tts != null && stato == 1 && tts.isSpeaking();
    }

    private static void pronuncia(String f) {
        try { tts.speak(f, TextToSpeech.QUEUE_FLUSH, new Bundle(), "satori" + (++contatore)); } catch (Exception ignored) { }
    }

    /** Toglie i simboli che la voce leggerebbe male. */
    static String pulisci(String s) {
        return s.replace("«", "").replace("»", "").replace("…", ".").replace("·", ",")
                .replace("°", " gradi").replace("↑", "massima ").replace("↓", "minima ")
                .replace("%", " per cento").replaceAll("\\s+", " ").trim();
    }
}
