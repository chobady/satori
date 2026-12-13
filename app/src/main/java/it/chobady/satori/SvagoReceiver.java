package it.chobady.satori;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Avvio del profilo (nuova sessione svago) e promemoria periodici. */
public class SvagoReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(a)) {
            if (Svago.active(c)) Svago.newSession(c);
        } else if (Svago.ACTION_REMIND.equals(a)) {
            Svago.remind(c);
        }
    }
}
