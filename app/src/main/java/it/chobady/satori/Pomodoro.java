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
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.service.notification.NotificationListenerService;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Timer pomodoro (dalla schermata di blocco). Durante il pomodoro il telefono va in
 * "Non disturbare" (solo priorità); alla fine vibra, avvisa e rimette tutto com'era.
 * Dopo un pomodoro si può partire con una pausa di 5 minuti (senza Non disturbare).
 */
final class Pomodoro {

    static final String ACTION_END = "it.chobady.satori.POMODORO_END";
    private static final String CHANNEL = "pomodoro";
    private static final int NOTIF = 7401;

    private Pomodoro() { }

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("pomodoro", Context.MODE_PRIVATE); }

    static int minutes(Context c) { return sp(c).getInt("minutes", 25); }

    static void setMinutes(Context c, int m) { sp(c).edit().putInt("minutes", m).apply(); }

    /** Fine del timer in corso (0 = nessuno). */
    static long endsAt(Context c) {
        long e = sp(c).getLong("endsAt", 0);
        if (e != 0 && System.currentTimeMillis() >= e) { finish(c, true); return 0; }
        return e;
    }

    static boolean isBreak(Context c) { return sp(c).getBoolean("break", false); }

    /** Pomodoro finito da meno di 15 minuti: si propone la pausa. */
    static boolean justFinished(Context c) {
        return System.currentTimeMillis() - sp(c).getLong("finishedAt", 0) < 15 * 60_000L;
    }

    static int doneToday(Context c) {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        return today.equals(sp(c).getString("day", "")) ? sp(c).getInt("count", 0) : 0;
    }

    static void start(Context c, boolean pause) {
        int min = pause ? 5 : minutes(c);
        long end = System.currentTimeMillis() + min * 60_000L;
        boolean dndByUs = false;
        if (!pause) {
            int f = NotifService.filter();
            if (f == NotificationListenerService.INTERRUPTION_FILTER_ALL || f == NotificationListenerService.INTERRUPTION_FILTER_UNKNOWN) {
                dndByUs = NotifService.setFilter(NotificationListenerService.INTERRUPTION_FILTER_PRIORITY);
            }
        }
        sp(c).edit().putLong("endsAt", end).putBoolean("break", pause).putBoolean("dndByUs", dndByUs)
                .putLong("startedAt", System.currentTimeMillis())
                .putBoolean("nero", !pause)
                .putLong("finishedAt", 0).apply();
        schedule(c, end);
        if (!pause) SchermoNeroActivity.apri(c); // schermo nero con l'ora finché dura
    }

    /** Lo schermo nero va mostrato (finché non lo chiudi tu tenendo premuto). */
    static boolean schermoNero(Context c) { return sp(c).getBoolean("nero", false); }

    static void setSchermoNero(Context c, boolean on) { sp(c).edit().putBoolean("nero", on).apply();
    }

    /**
     * Sbloccare il telefono durante un pomodoro lo fa perdere (le pause no).
     * 15 secondi di tolleranza appena partito, se lo avvii e sblocchi subito per sbaglio.
     */
    static void onUnlock(Context c) {
        SharedPreferences p = sp(c);
        long end = p.getLong("endsAt", 0);
        if (end == 0 || p.getBoolean("break", false)) return;
        if (System.currentTimeMillis() >= end) { finish(c, true); return; }
        if (System.currentTimeMillis() - p.getLong("startedAt", 0) < 15_000) return;
        finish(c, false);
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        int lost = today.equals(p.getString("lostDay", "")) ? p.getInt("lost", 0) : 0;
        p.edit().putString("lostDay", today).putInt("lost", lost + 1).apply();
        notify(c, "Pomodoro perso 🍅", "hai sbloccato il telefono · riparti dalla schermata di blocco");
    }

    static int lostToday(Context c) {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        return today.equals(sp(c).getString("lostDay", "")) ? sp(c).getInt("lost", 0) : 0;
    }

    /** Fine (naturale o "stop"): toglie il Non disturbare se l'aveva messo Satori. */
    static void finish(Context c, boolean natural) {
        SharedPreferences p = sp(c);
        if (p.getLong("endsAt", 0) == 0) return;
        boolean wasBreak = p.getBoolean("break", false);
        if (p.getBoolean("dndByUs", false)
                && NotifService.filter() == NotificationListenerService.INTERRUPTION_FILTER_PRIORITY) {
            NotifService.setFilter(NotificationListenerService.INTERRUPTION_FILTER_ALL);
        }
        SharedPreferences.Editor e = p.edit().putLong("endsAt", 0).putBoolean("dndByUs", false);
        if (natural && !wasBreak) {
            String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            int n = today.equals(p.getString("day", "")) ? p.getInt("count", 0) : 0;
            e.putString("day", today).putInt("count", n + 1).putLong("finishedAt", System.currentTimeMillis());
        }
        e.apply();
        // un attimo dopo, quando Android ha davvero cambiato stato, le ondate riprendono il loro silenzio
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> Ondate.applica(c.getApplicationContext()), 1500);
        cancelAlarm(c);
        if (natural) {
            buzz(c);
            notifyEnd(c, wasBreak);
        }
    }

    private static PendingIntent alarmIntent(Context c) {
        Intent i = new Intent(c, PomodoroReceiver.class).setAction(ACTION_END);
        return PendingIntent.getBroadcast(c, 74, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void schedule(Context c, long at) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            PendingIntent pi = alarmIntent(c);
            boolean exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
            if (exact && Build.VERSION.SDK_INT >= 23) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            else if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            else am.set(AlarmManager.RTC_WAKEUP, at, pi);
        } catch (Exception ignored) { }
    }

    private static void cancelAlarm(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            am.cancel(alarmIntent(c));
        } catch (Exception ignored) { }
    }

    @SuppressWarnings("deprecation")
    private static void buzz(Context c) {
        try {
            Vibrator v = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
            long[] pattern = {0, 400, 200, 400, 200, 700};
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(pattern, -1));
            else v.vibrate(pattern, -1);
        } catch (Exception ignored) { }
    }

    private static void notifyEnd(Context c, boolean wasBreak) {
        notify(c, wasBreak ? "Pausa finita" : "Pomodoro finito 🍅",
                wasBreak ? "si riparte quando vuoi" : "oggi: " + doneToday(c) + " · fai 5 minuti di pausa");
    }

    private static void notify(Context c, String title, String text) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Pomodoro", NotificationManager.IMPORTANCE_HIGH));
            }
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CHANNEL) : new Notification.Builder(c);
            b.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setAutoCancel(true)
                    .setTimeoutAfter(15 * 60_000L);
            nm.notify(NOTIF, b.build());
        } catch (Exception ignored) { }
    }
}
