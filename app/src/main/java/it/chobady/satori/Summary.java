package it.chobady.satori;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;

/** Riepilogo serale alle 21: tempo schermo, accensioni e pause, confrontati con ieri. */
final class Summary {

    static final String ACTION = "it.chobady.satori.SUMMARY";
    private static final String CHANNEL = "riepilogo";
    static final int HOUR = 21;

    private Summary() { }

    static boolean enabled(Context c) {
        return c.getSharedPreferences("summary", Context.MODE_PRIVATE).getBoolean("summary", true);
    }

    static void setEnabled(Context c, boolean on) {
        c.getSharedPreferences("summary", Context.MODE_PRIVATE).edit().putBoolean("summary", on).apply();
        schedule(c);
    }

    private static PendingIntent intent(Context c) {
        Intent i = new Intent(c, SvagoReceiver.class).setAction(ACTION);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        return PendingIntent.getBroadcast(c, 11, i, flags);
    }

    /** Programma il prossimo riepilogo (solo nel profilo principale). */
    static void schedule(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            PendingIntent pi = intent(c);
            am.cancel(pi);
            if (!enabled(c) || Svago.active(c)) return;
            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.HOUR_OF_DAY, HOUR);
            cal.set(Calendar.MINUTE, 0);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            if (cal.getTimeInMillis() <= System.currentTimeMillis() + 60_000) cal.add(Calendar.DAY_OF_YEAR, 1);
            if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.getTimeInMillis(), pi);
            else am.set(AlarmManager.RTC_WAKEUP, cal.getTimeInMillis(), pi);
        } catch (Exception ignored) { }
    }

    static void show(Context c) {
        try {
            if (!enabled(c)) return;
            String title, text;
            if (Stats.granted(c)) {
                Stats.Day today = Stats.day(c, 0), yesterday = Stats.day(c, 1);
                long diff = today.screenMs - yesterday.screenMs;
                String cmp = Math.abs(diff) < 60_000 ? "come ieri"
                        : (diff < 0 ? Stats.fmt(-diff) + " in meno di ieri" : Stats.fmt(diff) + " in più di ieri");
                title = "Oggi " + Stats.fmt(today.screenMs) + " di schermo · " + cmp;
                StringBuilder sb = new StringBuilder();
                if (today.screenOns >= 0) sb.append(today.screenOns).append(" accensioni · ").append(today.unlocks).append(" sblocchi");
                int p = Pause.countToday(c);
                if (p > 0) sb.append(" · ").append(p).append(p == 1 ? " pausa" : " pause");
                int q = QuickAskActivity.countToday(c);
                if (q > 0) sb.append(" · ").append(q).append(q == 1 ? " domanda veloce" : " domande veloci")
                        .append(" (").append(Stats.fmt(QuickAskActivity.msToday(c))).append(")");
                text = sb.length() > 0 ? sb.toString() : "Tocca per le statistiche.";
            } else {
                title = "Riepilogo di Satori";
                text = "Dai a Satori l'accesso ai dati di utilizzo per vedere il tempo schermo.";
            }
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Riepilogo serale", NotificationManager.IMPORTANCE_LOW));
                b = new Notification.Builder(c, CHANNEL);
            } else {
                b = new Notification.Builder(c);
            }
            int flags = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
            PendingIntent open = PendingIntent.getActivity(c, 12, new Intent(c, StatsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags);
            nm.notify(79, b.setSmallIcon(R.drawable.ic_launcher).setContentTitle(title).setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true).build());
        } catch (Exception ignored) { }
        schedule(c);
    }
}
