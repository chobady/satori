package it.chobady.satori;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.service.notification.StatusBarNotification;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Con le cuffie addosso, Satori legge ad alta voce i messaggi nuovi (WhatsApp, Signal, Telegram, SMS…),
 * abbassando un attimo la musica. Niente se sei in chiamata, in Non disturbare o senza cuffie.
 */
final class Cuffie {

    private Cuffie() { }

    static boolean leggi(Context c) { return Prefs.sp(c).getBoolean("leggiCuffia", false); }

    static void setLeggi(Context c, boolean on) { Prefs.sp(c).edit().putBoolean("leggiCuffia", on).apply(); }

    private static final String[] MESSAGGI = {"com.whatsapp", "com.whatsapp.w4b", "org.thoughtcrime.securesms", "org.telegram.messenger",
            "org.telegram.messenger.web", "org.telegram.plus", "org.thunderdog.challegram", "com.google.android.apps.messaging",
            "org.fossify.messages", "com.simplemobiletools.smsmessenger", "com.android.messaging", "im.vector.app", "chat.simplex.app",
            "eu.siacs.conversations", "ch.threema.app", "ch.threema.app.libre", "org.briarproject.briar.android"};

    /** Ultimo testo letto per notifica: WhatsApp aggiorna la stessa notifica più volte. */
    private static final Map<String, String> letti = new HashMap<>();

    static void forse(Context c, StatusBarNotification sbn) {
        try {
            if (!leggi(c) || android.os.Build.VERSION.SDK_INT < 28) return;
            String pkg = sbn.getPackageName();
            boolean msg = false;
            for (String p : MESSAGGI) if (p.equals(pkg)) { msg = true; break; }
            Notification n = sbn.getNotification();
            if (!msg && !Notification.CATEGORY_MESSAGE.equals(n.category)) return;
            if (c.getPackageName().equals(pkg)) return;
            if ((n.flags & (Notification.FLAG_GROUP_SUMMARY | Notification.FLAG_ONGOING_EVENT)) != 0) return;
            if (!Prefs.notifApps(c).contains(pkg)) return; // solo le app che hai scelto di vedere in Satori
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            // il silenzio delle ondate non conta: qui arriva solo chi passa sempre
            if (nm != null && nm.getCurrentInterruptionFilter() > NotificationManager.INTERRUPTION_FILTER_ALL && !Ondate.nostro(c)) return;
            AudioManager am = c.getSystemService(AudioManager.class);
            if (am == null || am.getMode() != AudioManager.MODE_NORMAL || !cuffie(am)) return;

            String chi = Notifs.who(sbn);
            boolean gruppo = n.extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false);
            List<String> righe = Notifs.lines(n.extras, gruppo, 1);
            String testo = righe.isEmpty() ? "" : righe.get(0);
            if (testo.isEmpty() || testo.matches("(?i).*\\d+ (nuovi )?messaggi.*")) return;
            String chiave = sbn.getKey();
            if (testo.equals(letti.get(chiave))) return;
            letti.put(chiave, testo);
            if (letti.size() > 50) letti.clear();
            if (testo.length() > 220) testo = testo.substring(0, 220) + "…";

            AudioFocusRequest req = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()).build();
            am.requestAudioFocus(req);
            Parla.di(c, (chi.isEmpty() ? "Messaggio" : "Messaggio da " + chi) + ": " + testo, () -> am.abandonAudioFocusRequest(req));
        } catch (Exception ignored) { }
    }

    /** Solo cuffie Bluetooth (già abbinate da te): quelle col filo potrebbe attaccarle chiunque. */
    static boolean bluetooth(Context c) {
        AudioManager am = c.getSystemService(AudioManager.class);
        if (am == null) return false;
        for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            if (d.getType() == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || d.getType() == AudioDeviceInfo.TYPE_BLE_HEADSET) return true;
        }
        return false;
    }

    static boolean cuffie(AudioManager am) {
        for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            switch (d.getType()) {
                case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
                case AudioDeviceInfo.TYPE_WIRED_HEADSET:
                case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
                case AudioDeviceInfo.TYPE_USB_HEADSET:
                case AudioDeviceInfo.TYPE_BLE_HEADSET:
                    return true;
                default:
            }
        }
        return false;
    }
}
