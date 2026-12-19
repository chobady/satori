package it.chobady.satori;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.LauncherApps;
import android.os.Build;
import android.os.Process;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Web app e scorciatoie aggiunte "alla schermata Home" da Brave, Chrome & co.
 * Nella lista della home sono salvate con chiave "sc:…".
 */
final class Shortcuts {

    static final String PREFIX = "sc:";

    private Shortcuts() { }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("shortcuts", Context.MODE_PRIVATE);
    }

    static boolean isShortcut(String key) { return key.startsWith(PREFIX); }

    /** Scorciatoia moderna (Android 8+): pacchetto + id. */
    static String addPinned(Context c, String pkg, String id, String label) {
        String key = PREFIX + pkg + "/" + id;
        save(c, key, "pin", pkg, id, null, label);
        return key;
    }

    /** Scorciatoia vecchio stile (Android 7 e precedenti): un Intent. */
    static String addLegacy(Context c, String uri, String label) {
        String key = PREFIX + Integer.toHexString(uri.hashCode());
        save(c, key, "legacy", null, null, uri, label);
        return key;
    }

    private static void save(Context c, String key, String type, String pkg, String id, String uri, String label) {
        try {
            JSONObject o = new JSONObject();
            o.put("type", type);
            if (pkg != null) o.put("pkg", pkg);
            if (id != null) o.put("id", id);
            if (uri != null) o.put("uri", uri);
            o.put("label", label != null ? label : "web app");
            sp(c).edit().putString(key, o.toString()).apply();
        } catch (Exception ignored) { }
    }

    /** Aggiunge alla home se c'è posto. Restituisce true se aggiunta. */
    static boolean addToHome(Context c, String key) {
        Set<String> home = Prefs.homeApps(c);
        if (home.contains(key)) return true;
        if (home.size() >= Prefs.MAX_HOME_APPS) return false;
        home.add(key);
        Prefs.setHomeApps(c, home);
        return true;
    }

    static void remove(Context c, String key) {
        sp(c).edit().remove(key).apply();
        Set<String> home = Prefs.homeApps(c);
        if (home.remove(key)) Prefs.setHomeApps(c, home);
    }

    static boolean exists(Context c, String key) { return sp(c).contains(key); }

    static String label(Context c, String key) {
        JSONObject o = get(c, key);
        return o != null ? o.optString("label", "web app") : "web app";
    }

    /** chiave → nome, per la lista delle impostazioni. */
    static Map<String, String> all(Context c) {
        Map<String, String> out = new LinkedHashMap<>();
        for (String key : sp(c).getAll().keySet()) out.put(key, label(c, key));
        return out;
    }

    /** L'app a cui appartiene la scorciatoia (per l'icona e il colore). */
    static String pkg(Context c, String key) {
        JSONObject o = get(c, key);
        return o == null ? null : o.optString("pkg", null);
    }

    private static JSONObject get(Context c, String key) {
        String s = sp(c).getString(key, null);
        if (s == null) return null;
        try { return new JSONObject(s); } catch (Exception e) { return null; }
    }

    static void launch(Activity a, String key) {
        JSONObject o = get(a, key);
        if (o == null) return;
        try {
            if ("pin".equals(o.optString("type"))) {
                if (Build.VERSION.SDK_INT < 25) throw new Exception();
                LauncherApps la = (LauncherApps) a.getSystemService(Context.LAUNCHER_APPS_SERVICE);
                la.startShortcut(o.getString("pkg"), o.getString("id"), null, null, Process.myUserHandle());
            } else {
                Intent i = Intent.parseUri(o.getString("uri"), 0);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                a.startActivity(i);
            }
        } catch (Exception e) {
            Toast.makeText(a, "Non riesco ad aprirla: prova a riaggiungerla dal browser", Toast.LENGTH_LONG).show();
        }
    }
}
