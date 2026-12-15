package it.chobady.satori;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Tiene acceso il LocalSend di Satori anche quando la pagina non è in primo piano o lo schermo
 * è spento (una notifica fissa lo segnala). Si spegne da solo 15 minuti dopo l'ultima volta
 * che hai aperto la pagina, o con "spegni" nella notifica.
 */
public class LocalSendService extends Service implements LocalSend.Listener {

    static final String STOP = "stop";
    private static final String CHANNEL = "localsend";
    private static final int ID = 7301, ID_OFFER = 7302, ID_GOT = 7303;
    private static final long IDLE_MS = 15 * 60_000L;

    static volatile LocalSend ls;
    /** La pagina aperta, se c'è: riceve gli eventi e mostra le domande. */
    static volatile LocalSend.Listener ui;

    /** Un'offerta di file in attesa di risposta, quando la pagina non era aperta. */
    static final class Offer {
        LocalSend.Device from;
        List<LocalSend.Incoming> files;
        final CountDownLatch latch = new CountDownLatch(1);
        volatile boolean accepted;
    }
    static volatile Offer pendingOffer;

    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable idleStop = this::stopSelf;

    static void start(Context c) {
        Intent i = new Intent(c, LocalSendService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (Exception ignored) { }
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && STOP.equals(i.getAction())) { stopSelf(); return START_NOT_STICKY; }
        startForeground(ID, ongoing());
        if (ls == null) {
            ls = new LocalSend(this, this, null);
            ls.start();
        } else {
            ls.search();
        }
        h.removeCallbacks(idleStop);
        h.postDelayed(idleStop, IDLE_MS);
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        h.removeCallbacks(idleStop);
        LocalSend l = ls;
        ls = null;
        if (l != null) l.stop();
        super.onDestroy();
    }

    private void channel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(new NotificationChannel(CHANNEL, "LocalSend", NotificationManager.IMPORTANCE_LOW));
        }
    }

    private Notification.Builder builder() {
        channel();
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.stat_sys_upload);
    }

    private PendingIntent openPage(int code) {
        Intent open = new Intent(this, LocalSendActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(this, code, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification ongoing() {
        PendingIntent stop = PendingIntent.getService(this, 2, new Intent(this, LocalSendService.class).setAction(STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return builder()
                .setContentTitle("LocalSend attivo")
                .setContentText("visibile come «Satori» per 15 minuti")
                .setOngoing(true)
                .setContentIntent(openPage(1))
                .addAction(new Notification.Action.Builder(null, "spegni", stop).build())
                .build();
    }

    private void notify(int id, String title, String text) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm == null) return;
        nm.notify(id, builder().setContentTitle(title).setContentText(text).setAutoCancel(true)
                .setContentIntent(openPage(id)).build());
    }

    // ------------------------------------------------------------------ eventi di LocalSend

    @Override
    public boolean onOffer(LocalSend.Device from, List<LocalSend.Incoming> files) {
        if (getSharedPreferences("localsend", MODE_PRIVATE).getBoolean("auto", false)) return true;
        LocalSend.Listener u = ui;
        if (u != null) return u.onOffer(from, files);
        // pagina chiusa: notifica, e aspetto che la apri e risponda (fino a 60 secondi)
        Offer o = new Offer();
        o.from = from;
        o.files = files;
        pendingOffer = o;
        notify(ID_OFFER, from.alias + " vuole inviarti " + files.size() + (files.size() == 1 ? " file" : " file"), "tocca per accettare o rifiutare");
        try { o.latch.await(60, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
        pendingOffer = null;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(ID_OFFER);
        return o.accepted;
    }

    @Override
    public void onText(LocalSend.Device from, String text) {
        LocalSend.Listener u = ui;
        if (u != null) { u.onText(from, text); return; }
        notify(ID_GOT, "Testo da " + from.alias, text);
    }

    @Override
    public void onReceived(String name, Uri uri) {
        LocalSend.Listener u = ui;
        if (u != null) u.onReceived(name, uri);
        else notify(ID_GOT, "Ricevuto da LocalSend", name + " · in Download/Satori");
    }

    @Override
    public void onDevicesChanged() {
        LocalSend.Listener u = ui;
        if (u != null) u.onDevicesChanged();
    }

    @Override
    public void onStatus(String s) {
        LocalSend.Listener u = ui;
        if (u != null) u.onStatus(s);
    }
}
