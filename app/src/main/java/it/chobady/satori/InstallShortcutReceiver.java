package it.chobady.satori;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/** Android 7 e precedenti: richiesta di scorciatoia "vecchio stile". */
public class InstallShortcutReceiver extends BroadcastReceiver {
    @Override
    @SuppressWarnings("deprecation")
    public void onReceive(Context c, Intent i) {
        Intent target = i.getParcelableExtra(Intent.EXTRA_SHORTCUT_INTENT);
        String name = i.getStringExtra(Intent.EXTRA_SHORTCUT_NAME);
        if (target == null) return;
        String key = Shortcuts.addLegacy(c, target.toUri(0), name);
        boolean onHome = Shortcuts.addToHome(c, key);
        Toast.makeText(c, onHome ? "Aggiunta alla home: " + name : "Home piena: attivala dalle impostazioni", Toast.LENGTH_LONG).show();
    }
}
