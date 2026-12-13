package it.chobady.satori;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Process;
import android.os.SystemClock;
import android.os.UserManager;

/**
 * Modalità SVAGO: quando Satori è installato in un profilo secondario di GrapheneOS
 * (es. "Svago" con social e giochi), mostra da quanto tempo la sessione è aperta
 * e manda un promemoria ogni tot minuti finché non la chiudi ("Termina sessione").
 */
final class Svago {

    static final String ACTION_REMIND = "it.chobady.satori.SVAGO_REMIND";
    private static final String CHANNEL = "svago";
    private static final int[] INTERVALS = {10, 15, 30, 60, 0}; // 0 = spento

    private Svago() { }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("svago", Context.MODE_PRIVATE);
    }

    /** true se Satori gira in un profilo secondario (non quello principale). */
    static boolean active(Context c) {
        try {
            if (Build.VERSION.SDK_INT >= 23) {
                UserManager um = (UserManager) c.getSystemService(Context.USER_SERVICE);
                return um != null && !um.isSystemUser();
            }
            return Process.myUserHandle().hashCode() != 0;
        } catch (Exception e) {
            return false;
        }
    }

    /** Inizio della sessione attuale del profilo. */
    static long sessionStart(Context c) {
        SharedPreferences p = sp(c);
        long s = p.getLong("start", 0);
        long bootAt = System.currentTimeMillis() - SystemClock.elapsedRealtime();
        if (s == 0 || s < bootAt) {
            s = System.currentTimeMillis();
            p.edit().putLong("start", s).apply();
        }
        return s;
    }

    /** Il profilo è appena stato avviato (dopo "Termina sessione" o dopo il riavvio). */
    static void newSession(Context c) {
        sp(c).edit().putLong("start", System.currentTimeMillis()).apply();
        schedule(c);
    }

    static String elapsed(Context c) {
        return Stats.fmt(System.currentTimeMillis() - sessionStart(c));
    }

    // ---------- promemoria ----------

    static int interval(Context c) { return sp(c).getInt("interval", 15); }

    /** Passa all'intervallo successivo (10 → 15 → 30 → 60 → spento → 10…). Restituisce il nuovo. */
    static int cycleInterval(Context c) {
        int cur = interval(c), next = INTERVALS[0];
        for (int i = 0; i < INTERVALS.length; i++) {
            if (INTERVALS[i] == cur) { next = INTERVALS[(i + 1) % INTERVALS.length]; break; }
        }
        sp(c).edit().putInt("interval", next).apply();
        schedule(c);
        return next;
    }

    private static PendingIntent alarmIntent(Context c) {
        Intent i = new Intent(c, SvagoReceiver.class).setAction(ACTION_REMIND);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        return PendingIntent.getBroadcast(c, 7, i, flags);
    }

    static void schedule(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            PendingIntent pi = alarmIntent(c);
            am.cancel(pi);
            int m = interval(c);
            if (m <= 0 || !active(c)) return;
            long at = System.currentTimeMillis() + m * 60_000L;
            if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC, at, pi);
            else am.set(AlarmManager.RTC, at, pi);
        } catch (Exception ignored) { }
    }

    static void remind(Context c) {
        if (!active(c)) return;
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Promemoria svago", NotificationManager.IMPORTANCE_DEFAULT));
                b = new Notification.Builder(c, CHANNEL);
            } else {
                b = new Notification.Builder(c);
            }
            int flags = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
            PendingIntent open = PendingIntent.getActivity(c, 8, new Intent(c, MainActivity.class), flags);
            Notification n = b.setSmallIcon(R.drawable.ic_launcher)
                    .setContentTitle("Sei nello svago da " + elapsed(c))
                    .setContentText("Hai finito? Menu utenti → Termina sessione.")
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build();
            nm.notify(77, n);
        } catch (Exception ignored) { }
        schedule(c);
    }
}
