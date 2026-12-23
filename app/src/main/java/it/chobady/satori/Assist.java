package it.chobady.satori;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.provider.Settings;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Satori come "assistente digitale": tenendo premuto il tasto di accensione (o il tasto
 * delle cuffie) si apre quello che hai scelto: l'assistente vocale di Satori, la chat AI di Box, Dicio o "chiedi".
 * Non ha una schermata: apre la destinazione e si chiude subito.
 */
public class Assist extends Activity {

    static final String BOX = "com.box.gallery";
    static final String DICIO = "org.stypox.dicio";
    static final String T_BOX = "box", T_DICIO = "dicio", T_CHIEDI = "chiedi", T_VOCE = "voce";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { open(this); } catch (Exception ignored) { }
        finish();
        overridePendingTransition(0, 0);
    }

    static boolean installed(Context c, String pkg) {
        return c.getPackageManager().getLaunchIntentForPackage(pkg) != null;
    }

    /** Destinazioni possibili su questo telefono, nell'ordine in cui le propongo. */
    static List<String> targets(Context c) {
        List<String> out = new ArrayList<>();
        out.add(T_VOCE);
        if (installed(c, BOX)) out.add(T_BOX);
        if (installed(c, DICIO)) out.add(T_DICIO);
        out.add(T_CHIEDI);
        return out;
    }

    static String target(Context c) {
        // una volta sola: con l'arrivo dell'assistente vocale diventa lui la scelta predefinita
        if (!Prefs.sp(c).getBoolean("assistVoceMigrato", false)) {
            Prefs.sp(c).edit().putBoolean("assistVoceMigrato", true).putString("assistTarget", T_VOCE).apply();
        }
        String t = Prefs.sp(c).getString("assistTarget", "");
        List<String> ok = targets(c);
        return ok.contains(t) ? t : ok.get(0);
    }

    static void setTarget(Context c, String t) { Prefs.sp(c).edit().putString("assistTarget", t).apply(); }

    static String label(String t) {
        switch (t) {
            case T_BOX: return "la chat AI di Box";
            case T_VOCE: return "l'assistente vocale di Satori";
            case T_DICIO: return "Dicio (comandi a voce)";
            default: return "\"chiedi\" di Satori";
        }
    }

    static void open(Context c) {
        String t = target(c);
        if (T_VOCE.equals(t)) {
            android.app.KeyguardManager km = c.getSystemService(android.app.KeyguardManager.class);
            boolean sopra = km != null && km.isKeyguardLocked() && Prefs.voceBlocco(c);
            c.startActivity(sopra
                    ? new Intent(c, VoceBloccoActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    : new Intent(c, VoceActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        }
        if (T_DICIO.equals(t)) {
            // Dicio parte già in ascolto
            Intent i = new Intent(Intent.ACTION_ASSIST).setPackage(DICIO).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { c.startActivity(i); return; } catch (Exception ignored) { }
            launch(c, DICIO);
            return;
        }
        if (T_BOX.equals(t)) {
            if (!startBoxChat(c)) launch(c, BOX);
            return;
        }
        c.startActivity(new Intent(c, QuickAskActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    /** La scorciatoia "AI Chat" di Box (quella che vedi tenendo premuta la sua icona). */
    private static boolean startBoxChat(Context c) {
        if (Build.VERSION.SDK_INT < 25) return false;
        try {
            LauncherApps la = (LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE);
            if (la == null || !la.hasShortcutHostPermission()) return false;
            LauncherApps.ShortcutQuery q = new LauncherApps.ShortcutQuery()
                    .setPackage(BOX)
                    .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC
                            | LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
                            | LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED);
            List<ShortcutInfo> list = la.getShortcuts(q, Process.myUserHandle());
            if (list == null) return false;
            for (ShortcutInfo s : list) {
                CharSequence l = s.getShortLabel();
                if (l != null && l.toString().toLowerCase(Locale.ROOT).contains("chat") && s.isEnabled()) {
                    la.startShortcut(s, null, null);
                    return true;
                }
            }
        } catch (Exception ignored) { }
        return false;
    }

    private static void launch(Context c, String pkg) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i != null) c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    /** Apre la pagina di sistema dove si sceglie l'app "assistente digitale". */
    static void openSystemSetting(Context c) {
        String[] actions = {Settings.ACTION_VOICE_INPUT_SETTINGS, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, Settings.ACTION_SETTINGS};
        for (String a : actions) {
            try { c.startActivity(new Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; }
            catch (Exception ignored) { }
        }
    }
}
