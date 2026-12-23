package it.chobady.satori;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Scatta all'inizio e alla fine di ogni blocco orario delle notifiche a ondate. */
public class OndateReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (Ondate.AZIONE.equals(i.getAction())) Ondate.confine(c.getApplicationContext());
    }
}
