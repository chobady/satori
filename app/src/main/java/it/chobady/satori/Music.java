package it.chobady.satori;

import android.content.ComponentName;
import android.content.Context;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;

import java.util.List;

/** Cosa sta suonando (Apple Music, Spotify, radio…), letto tramite l'accesso alle notifiche. */
final class Music {

    private Music() { }

    static MediaController current(Context c) {
        if (!NotifService.connected()) return null;
        try {
            MediaSessionManager m = (MediaSessionManager) c.getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (m == null) return null;
            List<MediaController> list = m.getActiveSessions(new ComponentName(c, NotifService.class));
            MediaController fallback = null;
            for (MediaController mc : list) {
                PlaybackState st = mc.getPlaybackState();
                if (st != null && st.getState() == PlaybackState.STATE_PLAYING && mc.getMetadata() != null) return mc;
                if (fallback == null && mc.getMetadata() != null) fallback = mc;
            }
            return fallback;
        } catch (Exception e) {
            return null;
        }
    }

    static final int PREV = 0, TOGGLE = 1, NEXT = 2;

    /**
     * Comando musica deciso al momento del tocco (non quando è stato disegnato il riquadro):
     * prende il lettore attuale, usa i comandi di sistema e, se l'app non li dichiara,
     * manda i "tasti multimediali" come farebbero le cuffie.
     */
    static void command(Context c, String pkg, int cmd) {
        MediaController mc = null;
        try {
            MediaSessionManager m = (MediaSessionManager) c.getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (m != null && NotifService.connected()) {
                for (MediaController x : m.getActiveSessions(new ComponentName(c, NotifService.class))) {
                    if (x.getPackageName().equals(pkg)) { mc = x; break; }
                }
            }
        } catch (Exception ignored) { }
        if (mc == null) mc = current(c);
        if (mc == null) return;
        // Prima i pulsanti della notifica musicale dell'app: sono suoi, li accetta sempre
        // (alcune app, es. BitChord, ignorano i comandi che arrivano da altre app).
        boolean playingNow = isPlaying(mc);
        if (notificationAction(pkg != null ? pkg : mc.getPackageName(), cmd, playingNow)) return;
        PlaybackState st = mc.getPlaybackState();
        long actions = st != null ? st.getActions() : 0;
        MediaController.TransportControls tc = mc.getTransportControls();
        try {
            switch (cmd) {
                case PREV:
                    if ((actions & PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0) tc.skipToPrevious();
                    else key(mc, android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS);
                    break;
                case NEXT:
                    if ((actions & PlaybackState.ACTION_SKIP_TO_NEXT) != 0) tc.skipToNext();
                    else key(mc, android.view.KeyEvent.KEYCODE_MEDIA_NEXT);
                    break;
                default:
                    boolean playing = isPlaying(mc)
                            || (st != null && (st.getState() == PlaybackState.STATE_BUFFERING || st.getState() == PlaybackState.STATE_CONNECTING));
                    long want = playing ? PlaybackState.ACTION_PAUSE : PlaybackState.ACTION_PLAY;
                    if ((actions & (want | PlaybackState.ACTION_PLAY_PAUSE)) != 0 || actions == 0) {
                        if (playing) tc.pause(); else tc.play();
                    } else {
                        key(mc, android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
                    }
            }
        } catch (Exception e) {
            int code = cmd == PREV ? android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS
                    : cmd == NEXT ? android.view.KeyEvent.KEYCODE_MEDIA_NEXT : android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
            key(mc, code);
        }
    }

    /** Preme il pulsante giusto (⏮ ⏯ ⏭) della notifica musicale di [pkg]. */
    private static boolean notificationAction(String pkg, int cmd, boolean playing) {
        android.service.notification.StatusBarNotification[] all = NotifService.current();
        if (all == null || pkg == null) return false;
        for (android.service.notification.StatusBarNotification sbn : all) {
            if (!pkg.equals(sbn.getPackageName())) continue;
            android.app.Notification n = sbn.getNotification();
            if (n == null || n.actions == null || n.actions.length == 0) continue;
            if (n.extras == null || !n.extras.containsKey(android.app.Notification.EXTRA_MEDIA_SESSION)) continue;
            android.app.Notification.Action a = pick(n.actions, cmd, playing);
            if (a == null || a.actionIntent == null) return false;
            try { a.actionIntent.send(); return true; } catch (Exception e) { return false; }
        }
        return false;
    }

    private static android.app.Notification.Action pick(android.app.Notification.Action[] acts, int cmd, boolean playing) {
        String[][] words = {
                {"prev", "precedent", "indietro", "back"},
                {"play", "pause", "pausa", "riprodu", "avvia"},
                {"next", "successiv", "avanti", "skip"}};
        for (android.app.Notification.Action a : acts) {
            String t = a.title == null ? "" : a.title.toString().toLowerCase(java.util.Locale.ROOT);
            for (String w : words[cmd]) if (t.contains(w)) return a;
        }
        // senza titoli riconoscibili: la disposizione classica ⏮ ⏯ ⏭ (al centro se sono 5)
        int off = acts.length >= 5 ? 1 : 0;
        if (acts.length - off < 3) return null;
        return acts[off + cmd];
    }

    private static void key(MediaController mc, int code) {
        try {
            mc.dispatchMediaButtonEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, code));
            mc.dispatchMediaButtonEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, code));
        } catch (Exception ignored) { }
    }

    static boolean isPlaying(MediaController mc) {
        PlaybackState st = mc.getPlaybackState();
        return st != null && st.getState() == PlaybackState.STATE_PLAYING;
    }
}
