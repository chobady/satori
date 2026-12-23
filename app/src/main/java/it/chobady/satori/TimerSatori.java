package it.chobady.satori;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.os.Build;

/**
 * Il timer avviato dall'assistente a telefono bloccato. L'app Orologio non si può comandare in modo affidabile
 * senza sbloccare, quindi lo fa Satori: notifica col conto alla rovescia, poi suona come una sveglia (5 minuti al massimo).
 */
public class TimerSatori extends BroadcastReceiver {

    private static final String FINE = "it.chobady.satori.TIMER_FINE", STOP = "it.chobady.satori.TIMER_STOP";
    private static final String CORRE = "timer_corre", SUONA = "timer_suona";
    private static final int ID = 91;

    /** Quando suona (ms), 0 se non c'è. */
    static long fine(Context c) { return Prefs.sp(c).getLong("timer", 0); }

    /** Senza notifiche il timer non suonerebbe: in quel caso si passa dall'Orologio, dopo lo sblocco. */
    static boolean possibile(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (nm == null || am == null || !nm.areNotificationsEnabled()) return false;
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) return false;
        canali(nm);
        NotificationChannel s = nm.getNotificationChannel(SUONA);
        return s != null && s.getImportance() >= NotificationManager.IMPORTANCE_DEFAULT;
    }

    static boolean avvia(Context c, int secondi) {
        if (!possibile(c)) return false;
        long fine = System.currentTimeMillis() + secondi * 1000L;
        try {
            PendingIntent pi = intento(c, FINE);
            c.getSystemService(AlarmManager.class).setAlarmClock(new AlarmManager.AlarmClockInfo(fine, null), pi);
        } catch (Exception e) { return false; }
        Prefs.sp(c).edit().putLong("timer", fine).apply();
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.cancel(ID);
        nm.notify(ID, new Notification.Builder(c, CORRE)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Timer")
                .setWhen(fine).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
                .setOngoing(true).setOnlyAlertOnce(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(new Notification.Action.Builder(null, "Annulla", intento(c, STOP)).build())
                .build());
        return true;
    }

    /** Ferma il timer (in corso o che sta suonando). false se non ce n'era uno. */
    static boolean ferma(Context c) {
        boolean cera = fine(c) > 0;
        try { c.getSystemService(AlarmManager.class).cancel(intento(c, FINE)); } catch (Exception ignored) { }
        c.getSystemService(NotificationManager.class).cancel(ID);
        Prefs.sp(c).edit().remove("timer").apply();
        return cera;
    }

    @Override
    public void onReceive(Context c, Intent i) {
        if (STOP.equals(i.getAction())) { ferma(c); return; }
        if (!FINE.equals(i.getAction()) || fine(c) == 0) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        canali(nm);
        Notification n = new Notification.Builder(c, SUONA)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Timer finito")
                .setContentText("tocca per fermarlo")
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(intento(c, STOP))
                .setDeleteIntent(intento(c, STOP))
                .addAction(new Notification.Action.Builder(null, "Ferma", intento(c, STOP)).build())
                .setTimeoutAfter(5 * 60_000L)
                .build();
        n.flags |= Notification.FLAG_INSISTENT; // continua a suonare finché non lo fermi
        nm.cancel(ID);
        nm.notify(ID, n);
    }

    private static PendingIntent intento(Context c, String azione) {
        return PendingIntent.getBroadcast(c, ID, new Intent(c, TimerSatori.class).setAction(azione),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void canali(NotificationManager nm) {
        nm.createNotificationChannel(new NotificationChannel(CORRE, "Timer in corso", NotificationManager.IMPORTANCE_LOW));
        NotificationChannel s = new NotificationChannel(SUONA, "Timer finito", NotificationManager.IMPORTANCE_HIGH);
        s.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        s.enableVibration(true);
        s.setVibrationPattern(new long[]{0, 500, 300, 500, 700});
        nm.createNotificationChannel(s);
    }
}
