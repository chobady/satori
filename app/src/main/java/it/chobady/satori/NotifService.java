package it.chobady.satori;

import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/** Legge le notifiche del telefono e avvisa la home quando cambiano. */
public class NotifService extends NotificationListenerService {

    private static NotifService instance;
    private static Runnable onChange;
    private static final Handler main = new Handler(Looper.getMainLooper());

    static void setOnChange(Runnable r) { onChange = r; }

    static boolean connected() { return instance != null; }

    static StatusBarNotification[] current() {
        NotifService s = instance;
        if (s == null) return new StatusBarNotification[0];
        try {
            StatusBarNotification[] a = s.getActiveNotifications();
            return a != null ? a : new StatusBarNotification[0];
        } catch (Exception e) {
            return new StatusBarNotification[0];
        }
    }

    static void dismiss(String key) {
        NotifService s = instance;
        if (s == null) return;
        try { s.cancelNotification(key); } catch (Exception ignored) { }
    }

    /** Stato "Non disturbare": -1 se non disponibile. */
    static int filter() {
        NotifService s = instance;
        if (s == null) return -1;
        try { return s.getCurrentInterruptionFilter(); } catch (Exception e) { return -1; }
    }

    static boolean setFilter(int f) {
        NotifService s = instance;
        if (s == null) return false;
        try { s.requestInterruptionFilter(f); return true; } catch (Exception e) { return false; }
    }

    private static void changed() {
        main.removeCallbacksAndMessages(null);
        // piccolo ritardo: WhatsApp spesso pubblica più notifiche di fila
        main.postDelayed(() -> { Runnable r = onChange; if (r != null) r.run(); }, 150);
    }

    @Override public void onListenerConnected() { instance = this; changed(); }

    @Override public void onListenerDisconnected() { instance = null; changed(); }

    @Override public void onNotificationPosted(StatusBarNotification sbn) { changed(); }

    @Override public void onNotificationRemoved(StatusBarNotification sbn) { changed(); }

    @Override public void onInterruptionFilterChanged(int f) { changed(); }

    @Override public void onDestroy() { instance = null; super.onDestroy(); }
}
