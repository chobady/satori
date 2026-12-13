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

    static boolean isPlaying(MediaController mc) {
        PlaybackState st = mc.getPlaybackState();
        return st != null && st.getState() == PlaybackState.STATE_PLAYING;
    }
}
