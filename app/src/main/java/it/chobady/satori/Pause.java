package it.chobady.satori;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.os.Build;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Pausa da Satori: per 5 minuti il tasto Home apre il launcher di sistema.
 * Per ottenerla bisogna ricopiare delle frasi; ogni pausa della giornata ne aggiunge una (max 5).
 */
final class Pause {

    static final long DURATION = 5 * 60_000L;
    static final String ACTION_END = "it.chobady.satori.PAUSE_END";
    private static final String CHANNEL = "pausa";
    private static final int NOTIF_ID = 78;

    static final String[] PHRASES = {
            "Scelgo consapevolmente di uscire dalla calma per cinque minuti e poi ritorno.",
            "Il telefono è uno strumento, non un posto dove abitare.",
            "Quello che sto per fare può aspettare, ma decido di farlo lo stesso.",
            "Cinque minuti passano in fretta, la mia attenzione vale di più.",
            "Respiro, rallento e solo dopo apro quello che mi serve davvero.",
            "Non sto cercando niente di importante, lo so e lo accetto.",
            "Ogni pausa la scelgo io, non la sceglie una notifica.",
            "Torno a Satori appena ho finito, senza scorrere all'infinito.",
            "La noia non è un problema da risolvere con uno schermo.",
            "Sto per entrare nel rumore: ci resto poco e ne esco presto."
    };

    private Pause() { }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("pause", Context.MODE_PRIVATE);
    }

    private static String today() {
        return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
    }

    static boolean active(Context c) { return System.currentTimeMillis() < sp(c).getLong("until", 0); }

    static long until(Context c) { return sp(c).getLong("until", 0); }

    static int countToday(Context c) { return sp(c).getInt("n_" + today(), 0); }

    /** Quante frasi servono per la prossima pausa: 1 la prima volta, poi +1, massimo 5. */
    static int phrasesNeeded(Context c) { return Math.min(5, countToday(c) + 1); }

    static String randomPhrase(Random r, String avoid) {
        String p;
        do { p = PHRASES[r.nextInt(PHRASES.length)]; } while (p.equals(avoid) && PHRASES.length > 1);
        return p;
    }

    /** Il launcher di sistema (non Satori). */
    static ComponentName systemHome(Context c) {
        try {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            List<ResolveInfo> list = c.getPackageManager().queryIntentActivities(i, 0);
            for (ResolveInfo ri : list) {
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(c.getPackageName()) || "android".equals(pkg)) continue;
                return new ComponentName(pkg, ri.activityInfo.name);
            }
        } catch (Exception ignored) { }
        return null;
    }

    static boolean openSystemHome(Context c) {
        ComponentName cn = systemHome(c);
        if (cn == null) return false;
        try {
            c.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .setComponent(cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static void start(Context c) {
        long until = System.currentTimeMillis() + DURATION;
        String k = "n_" + today();
        sp(c).edit().putLong("until", until).putInt(k, sp(c).getInt(k, 0) + 1).apply();
        notifyRunning(c, until);
        scheduleEnd(c, until);
        openSystemHome(c);
    }

    static void end(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(NOTIF_ID);
        try {
            // con "Mostra sopra altre app" Satori può tornare da solo in primo piano
            c.startActivity(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) { }
    }

    private static void scheduleEnd(Context c, long at) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            Intent i = new Intent(c, PauseReceiver.class).setAction(ACTION_END);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
            PendingIntent pi = PendingIntent.getBroadcast(c, 9, i, flags);
            if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            else am.set(AlarmManager.RTC_WAKEUP, at, pi);
        } catch (Exception ignored) { }
    }

    private static void notifyRunning(Context c, long until) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Pausa da Satori", NotificationManager.IMPORTANCE_LOW));
                b = new Notification.Builder(c, CHANNEL);
            } else {
                b = new Notification.Builder(c);
            }
            int flags = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
            Intent back = new Intent(c, PauseReceiver.class).setAction(ACTION_END);
            PendingIntent endNow = PendingIntent.getBroadcast(c, 10, back, flags);
            b.setSmallIcon(R.drawable.ic_launcher)
                    .setContentTitle("Pausa da Satori")
                    .setContentText("Tra 5 minuti torna tutto com'era. Tocca per tornare subito.")
                    .setContentIntent(endNow)
                    .setOngoing(true)
                    .setWhen(until)
                    .setShowWhen(true);
            if (Build.VERSION.SDK_INT >= 24) b.setUsesChronometer(true).setChronometerCountDown(true);
            nm.notify(NOTIF_ID, b.build());
        } catch (Exception ignored) { }
    }

    /** "Torna subito": la pausa finisce adesso. */
    static void stopNow(Context c) {
        sp(c).edit().putLong("until", 0).apply();
        end(c);
    }
}
