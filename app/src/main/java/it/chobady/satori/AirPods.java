package it.chobady.satori;

import android.app.Notification;
import android.content.Context;
import android.content.Intent;
import android.service.notification.StatusBarNotification;

/**
 * AirPods con LibrePods: Satori non parla da solo con le AirPods (serve il servizio di LibrePods,
 * che resta acceso finché sono collegate), ma ne legge la notifica (batteria) e gli manda
 * i comandi "modalità di ascolto" che LibrePods accetta da altre app.
 */
final class AirPods {

    static final String PKG = "me.kavishdevar.librepods";
    static final String ACTION = "me.kavishdevar.librepods.SET_ANC_MODE";
    // valori del protocollo AirPods usati da LibrePods
    static final int OFF = 1, ANC = 2, TRANSPARENCY = 3, ADAPTIVE = 4;

    private AirPods() { }

    /** "AirPods Pro · L 80% · R 75% · custodia 40%" se le AirPods sono collegate, altrimenti null. */
    static String status() {
        StatusBarNotification[] all = NotifService.current();
        if (all == null) return null;
        for (StatusBarNotification s : all) {
            if (!PKG.equals(s.getPackageName())) continue;
            Notification n = s.getNotification();
            if (n == null) continue;
            CharSequence title = n.extras.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence text = n.extras.getCharSequence(Notification.EXTRA_TEXT);
            String t = text == null ? "" : text.toString();
            if (!t.contains("%")) continue; // solo la notifica con la batteria = AirPods collegate
            t = t.replace("Case:", "custodia").replace("L:", "L").replace("R:", "R")
                    .replaceAll("\\s+", " ").trim();
            String name = title == null ? "AirPods" : title.toString();
            return name + "  ·  " + t;
        }
        return null;
    }

    static void setMode(Context c, int mode) {
        c.sendBroadcast(new Intent(ACTION).setPackage(PKG).putExtra("mode", mode));
    }
}
