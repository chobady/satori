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
            else if (Intent.ACTION_SCREEN_ON.equals(a)) { Stats.countScreenOn(c); Ondate.applica(c); Polso.schermoAcceso(c); }
            else if (Intent.ACTION_USER_PRESENT.equals(a)) { Stats.countUnlock(c); Pomodoro.onUnlock(c); }
            else Ondate.cambiato(c); // ora o fuso orario cambiati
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
        // se era l'ultima notifica del gruppo, tolgo anche il "riassunto" (es. WhatsApp senza foto),
        // altrimenti resta lì e va tolto una seconda volta
        java.util.List<String> keys = new java.util.ArrayList<>();
        keys.add(key);
        try {
            StatusBarNotification[] all = s.getActiveNotifications();
            String group = null;
            if (all != null) for (StatusBarNotification n : all) if (key.equals(n.getKey())) group = n.getGroupKey();
            if (group != null && all != null) {
                boolean altri = false;
                java.util.List<String> riassunti = new java.util.ArrayList<>();
                for (StatusBarNotification n : all) {
                    if (key.equals(n.getKey()) || !group.equals(n.getGroupKey())) continue;
                    if ((n.getNotification().flags & android.app.Notification.FLAG_GROUP_SUMMARY) != 0) riassunti.add(n.getKey());
                    else altri = true;
                }
                if (!altri) keys.addAll(riassunti);
            }
        } catch (Exception ignored) { }
        for (String k : keys) {
            try { s.cancelNotification(k); } catch (Exception ignored) { }
        }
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

    /** Le regole sono cambiate: home e schermata di blocco si ridisegnano. */
    static void avvisa() { changed(); }

    /** Fuori dal Non disturbare questa notifica farebbe rumore? (e non è già passata da sola) */
    static boolean suonerebbe(String key) {
        NotifService s = instance;
        if (s == null) return false;
        try {
            Ranking r = new Ranking();
            if (!s.getCurrentRanking().getRanking(key, r)) return true;
            return r.getImportance() >= android.app.NotificationManager.IMPORTANCE_DEFAULT && !r.matchesInterruptionFilter();
        } catch (Exception e) { return true; }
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
                f.addAction(Intent.ACTION_TIME_CHANGED);
                f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
                registerReceiver(screenRx, f); screenRxOn = true; } catch (Exception ignored) { }
        }
        Ondate.applica(this);
        Ondate.programma(this);
        Polso.programmaMeteo(this);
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
        Ondate.arrivata(this, sbn);
        if (!Ondate.aspetta(this, sbn)) Cuffie.forse(this, sbn);   // messaggi letti ad alta voce con le cuffie
        changed();
    }

    @Override public void onNotificationRemoved(StatusBarNotification sbn) { changed(); }

    @Override public void onInterruptionFilterChanged(int f) { Ondate.applica(this); changed(); }

    @Override public void onDestroy() { instance = null; stopScreenRx(); super.onDestroy(); }
}
