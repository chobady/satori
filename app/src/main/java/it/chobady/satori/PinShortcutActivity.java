package it.chobady.satori;

import android.app.Activity;
import android.content.Context;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;

/** Android 8+: un'app (es. Brave) chiede di aggiungere una scorciatoia alla home. Satori accetta. */
public class PinShortcutActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                LauncherApps la = (LauncherApps) getSystemService(Context.LAUNCHER_APPS_SERVICE);
                LauncherApps.PinItemRequest req = la.getPinItemRequest(getIntent());
                if (req != null && req.getRequestType() == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT && req.isValid()) {
                    ShortcutInfo si = req.getShortcutInfo();
                    CharSequence label = si.getShortLabel() != null ? si.getShortLabel() : si.getLongLabel();
                    if (req.accept()) {
                        String name = label != null ? label.toString() : "web app";
                        String key = Shortcuts.addPinned(this, si.getPackage(), si.getId(), name);
                        boolean onHome = Shortcuts.addToHome(this, key);
                        Toast.makeText(this, onHome
                                ? "Aggiunta alla home: " + name
                                : "Home piena: attiva " + name + " dalle impostazioni", Toast.LENGTH_LONG).show();
                    }
                }
            } catch (Exception e) {
                Toast.makeText(this, "Non sono riuscito ad aggiungerla", Toast.LENGTH_SHORT).show();
            }
        }
        finish();
    }
}
