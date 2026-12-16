package it.chobady.satori;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Context;
import android.media.AudioManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Doppio tocco su volume giù → assistente vocale; e quale app è in primo piano, per l'avviso
 * sulle app che distraggono (Distrazioni).
 * È un servizio di accessibilità perché è l'unico modo per un'app di sentire i tasti del volume;
 * guarda solo quel tasto (non legge lo schermo). Funziona a schermo acceso, anche con le cuffie.
 */
public class VolumeKeys extends AccessibilityService {

    /** Tempo massimo tra i due tocchi. */
    static final long DOPPIO_MS = 450;

    private long ultimo;

    @Override
    protected boolean onKeyEvent(KeyEvent e) {
        if (e.getKeyCode() != KeyEvent.KEYCODE_VOLUME_DOWN) return false;
        if (e.getAction() != KeyEvent.ACTION_DOWN || e.getRepeatCount() != 0) return false;
        long now = SystemClock.uptimeMillis();
        if (now - ultimo <= DOPPIO_MS) {
            ultimo = 0;
            // il primo tocco ha già abbassato il volume di un passo: lo rimetto com'era
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null) {
                try { am.adjustSuggestedStreamVolume(AudioManager.ADJUST_RAISE, AudioManager.USE_DEFAULT_STREAM_TYPE, 0); }
                catch (Exception ignored) { }
            }
            try { Assist.open(this); } catch (Exception ignored) { }
            return true; // il secondo tocco non abbassa il volume
        }
        ultimo = now;
        return false; // il primo tocco funziona come sempre
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        // app in primo piano: serve per l'avviso sulle app che distraggono
        if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence pkg = event.getPackageName();
        if (pkg != null) Distrazioni.primoPiano(this, pkg.toString(), event.getClassName());
    }

    @Override public void onInterrupt() { }

    /** Il servizio è attivo nelle impostazioni di accessibilità? */
    static boolean attivo(Context c) {
        String on = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (on == null) return false;
        String me = new ComponentName(c, VolumeKeys.class).flattenToString();
        String meShort = new ComponentName(c, VolumeKeys.class).flattenToShortString();
        for (String s : on.split(":")) if (s.equalsIgnoreCase(me) || s.equalsIgnoreCase(meShort)) return true;
        return false;
    }
}
