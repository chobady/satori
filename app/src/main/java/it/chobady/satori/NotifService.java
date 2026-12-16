package it.chobady.satori;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/** Legge le notifiche del telefono e avvisa la home quando cambiano. */
public class NotifService extends NotificationListenerService {

    private static NotifService instance;
    private static final java.util.List<Runnable> listeners = new java.util.concurrent.CopyOnWriteArrayList<>();
    private boolean screenRxOn;
    private final BroadcastReceiver screenRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (Intent.ACTION_SCREEN_OFF.equals(a)) { LockActivity.maybeShow(c); Stats.snapshot(c); }
            else if (Intent.ACTION_SCREEN_ON.equals(a)) Stats.countScreenOn(c);
            else if (Intent.ACTION_USER_PRESENT.equals(a)) { Stats.countUnlock(c); Pomodoro.onUnlock(c); }
        }
    };
    private static final Handler main = new Handler(Looper.getMainLooper());

    static void addListener(Runnable r) { if (!listeners.contains(r)) listeners.add(r); }

    static void removeListener(Runnable r) { listeners.remove(r); }

    /** Solo per le foto automatiche delle schermate: notifiche finte. */
    static StatusBarNotification[] demo = null;

    static boolean connected() { return instance != null || demo != null; }

    static StatusBarNotification[] current() {
        if (demo != null) return demo;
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
        main.postDelayed(() -> { for (Runnable r : listeners) r.run(); }, 150);
    }

    @Override public void onListenerConnected() {
        instance = this;
        if (!screenRxOn) {
            try { IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
                f.addAction(Intent.ACTION_SCREEN_ON);
                f.addAction(Intent.ACTION_USER_PRESENT);
                registerReceiver(screenRx, f); screenRxOn = true; } catch (Exception ignored) { }
        }
        changed();
    }

    @Override public void onListenerDisconnected() { instance = null; stopScreenRx(); changed(); }

    private void stopScreenRx() {
        if (!screenRxOn) return;
        try { unregisterReceiver(screenRx); } catch (Exception ignored) { }
        screenRxOn = false;
    }

    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        Curve.capture(this, sbn); // pagamenti Curve Pay → coda per Salvadanaio
        Cuffie.forse(this, sbn);   // messaggi letti ad alta voce con le cuffie
        if (Notifs.isWhatsApp(sbn) && (sbn.getNotification().flags & android.app.Notification.FLAG_GROUP_SUMMARY) == 0
                && !sbn.getNotification().extras.getBoolean(android.app.Notification.EXTRA_IS_GROUP_CONVERSATION, false)
                && !"WhatsApp".equalsIgnoreCase(Notifs.who(sbn))) {
            Frequenti.usato(this, Notifs.who(sbn)); // chi ti scrive: l'assistente capirà meglio il suo nome
        }
        changed();
    }

    @Override public void onNotificationRemoved(StatusBarNotification sbn) { changed(); }

    @Override public void onInterruptionFilterChanged(int f) { changed(); }

    @Override public void onDestroy() { instance = null; stopScreenRx(); super.onDestroy(); }
}
