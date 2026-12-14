package it.chobady.satori;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Fine della pausa (allo scadere dei 5 minuti o toccando la notifica). */
public class PauseReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (Pause.ACTION_END.equals(i.getAction())) Pause.stopNow(c);
    }
}
