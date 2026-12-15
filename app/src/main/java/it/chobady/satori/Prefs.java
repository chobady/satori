package it.chobady.satori;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.provider.Settings;
import android.provider.Telephony;
import android.telecom.TelecomManager;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Impostazioni salvate + piccole utilità condivise. */
final class Prefs {

    static final String WHATSAPP = "com.whatsapp";
    static final String WHATSAPP_BIZ = "com.whatsapp.w4b";
    static final int MAX_HOME_APPS = 8;
    static final int MAX_PINNED = 4;

    // le app fondamentali dell'utente (APK Capacitor)
    static final String OPIFEX = "app.opifex.life";
    static final String DIMMISPENSA = "app.dimmispensa.app";
    static final String SALVADANAIO = "app.salvadanaio.app";

    // Palette: cambia col tema (classico bianco e nero, oppure terminale verde)
    static int BG = Color.BLACK;
    static int FG = Color.rgb(236, 236, 236);
    static int DIM = Color.rgb(120, 120, 120);
    static int CARD = Color.rgb(20, 20, 20);
    static int CARD_HI = Color.rgb(32, 32, 32);
    static int RING = 0xFF2E2E2E;

    static Typeface THIN = Typeface.create("sans-serif-thin", Typeface.NORMAL);
    static Typeface LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL);
    static Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);
    static Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    /** Carattere dell'orologio grande. */
    static Typeface CLOCK = THIN;
    /** true col tema terminale: angoli dritti, bordi, cifre LCD. */
    static boolean TERMINAL = false;

    static final String THEME_CLASSIC = "classico";
    static final String THEME_TERMINAL = "terminale";
    private static String appliedTheme = null;
    /** Cresce a ogni cambio di tema: le schermate aperte si ricostruiscono. */
    static int themeGen = 0;

    static String theme(Context c) { return sp(c).getString("theme", THEME_CLASSIC); }

    static void setTheme(Context c, String t) {
        sp(c).edit().putString("theme", t).apply();
        applyTheme(c);
    }

    /** Il carattere a pixel è più piccolo a parità di dimensione: ingrandisco solo il testo piccolo. */
    static float sz(float sp) {
        if (!TERMINAL) return sp;
        return sp <= 18 ? sp * 1.2f : sp * 1.02f;
    }

    static float ts(float sp) { return sz(sp); }

    /** Carica i colori e i caratteri del tema scelto (una volta sola, finché non cambia). */
    static synchronized void applyTheme(Context c) {
        String t = theme(c);
        if (t.equals(appliedTheme)) return;
        if (appliedTheme != null) themeGen++;
        appliedTheme = t;
        if (THEME_TERMINAL.equals(t)) {
            Typeface mono = font(c, "fonts/VT323.ttf", Typeface.MONOSPACE);
            BG = Color.rgb(4, 8, 5);
            FG = Color.rgb(57, 255, 106);       // fosforo verde
            DIM = Color.rgb(34, 160, 66);
            CARD = Color.rgb(8, 20, 11);
            CARD_HI = Color.rgb(12, 32, 17);
            RING = Color.rgb(34, 160, 66);
            THIN = LIGHT = REGULAR = MEDIUM = mono;
            CLOCK = font(c, "fonts/DSEG7.ttf", mono);
            TERMINAL = true;
        } else {
            BG = Color.BLACK;
            FG = Color.rgb(236, 236, 236);
            DIM = Color.rgb(120, 120, 120);
            CARD = Color.rgb(20, 20, 20);
            CARD_HI = Color.rgb(32, 32, 32);
            RING = 0xFF2E2E2E;
            THIN = Typeface.create("sans-serif-thin", Typeface.NORMAL);
            LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL);
            REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);
            MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
            CLOCK = THIN;
            TERMINAL = false;
        }
    }

    private static Typeface font(Context c, String asset, Typeface fallback) {
        try { return Typeface.createFromAsset(c.getAssets(), asset); }
        catch (Exception e) { return fallback; }
    }

    private static final Map<String, String> labels = new HashMap<>();

    private Prefs() { }

    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("satori", Context.MODE_PRIVATE);
    }

    static Set<String> homeApps(Context c) {
        ensureDefaults(c);
        return new HashSet<>(sp(c).getStringSet("home", new HashSet<>()));
    }

    static Set<String> notifApps(Context c) {
        ensureDefaults(c);
        return new HashSet<>(sp(c).getStringSet("notif", new HashSet<>()));
    }

    static boolean hideBars(Context c) { return sp(c).getBoolean("hideBars", true); }

    static void setHideBars(Context c, boolean v) { sp(c).edit().putBoolean("hideBars", v).apply(); }

    static boolean lockScreen(Context c) { return sp(c).getBoolean("lockScreen", true); }

    static void setLockScreen(Context c, boolean v) { sp(c).edit().putBoolean("lockScreen", v).apply(); }

    /** App a cui Satori ha tolto internet (vedi NetBlock). */
    static Set<String> netBlocked(Context c) {
        return new HashSet<>(sp(c).getStringSet("netBlocked", new HashSet<>()));
    }

    static void setNetBlocked(Context c, Set<String> s) {
        sp(c).edit().putStringSet("netBlocked", new HashSet<>(s)).apply();
    }

    static final String VAULTX = "com.chiranth7.vaultx";

    /** App aperta con due tocchi sull'orologio ("" = niente). Di base VaultX, se installata. */
    static String clockDoubleTap(Context c) {
        String v = sp(c).getString("clockDouble", null);
        if (v != null) return v;
        return launchable(c, VAULTX) ? VAULTX : "";
    }

    static void setClockDoubleTap(Context c, String pkg) { sp(c).edit().putString("clockDouble", pkg).apply(); }

    static boolean iperzen(Context c) { return sp(c).getBoolean("iperzen", false); }

    static void setIperzen(Context c, boolean v) { sp(c).edit().putBoolean("iperzen", v).apply(); }

    static boolean iperzenDnd(Context c) { return sp(c).getBoolean("iperzenDnd", false); }

    static void setIperzenDnd(Context c, boolean v) { sp(c).edit().putBoolean("iperzenDnd", v).apply(); }

    static boolean monoEmoji(Context c) { return sp(c).getBoolean("monoEmoji", true); }

    static void setMonoEmoji(Context c, boolean v) { sp(c).edit().putBoolean("monoEmoji", v).apply(); }

    static void setHomeApps(Context c, Set<String> s) { sp(c).edit().putStringSet("home", new HashSet<>(s)).apply(); }

    static void setNotifApps(Context c, Set<String> s) { sp(c).edit().putStringSet("notif", new HashSet<>(s)).apply(); }

    /** Al primo avvio: telefono, messaggi, WhatsApp, fotocamera. */
    /** App con l'icona accanto all'orologio. */
    static java.util.List<String> pinned(Context c) {
        ensureDefaults(c);
        java.util.List<String> out = new java.util.ArrayList<>();
        String saved = sp(c).getString("pinned", "");
        for (String s : saved.split(",")) if (!s.isEmpty()) out.add(s);
        return out;
    }

    static void setPinned(Context c, java.util.List<String> list) {
        sp(c).edit().putString("pinned", android.text.TextUtils.join(",", list)).apply();
    }

    static boolean isPinned(Context c, String pkg) { return pinned(c).contains(pkg); }

    /** Una volta sola: Opifex, Dimmispensa e Salvadanaio accanto all'orologio, avvisi di Opifex attivi. */
    private static void migratePinned(Context c) {
        SharedPreferences p = sp(c);
        if (p.getBoolean("pinnedInit", false)) return;
        java.util.List<String> list = new java.util.ArrayList<>();
        for (String pkg : new String[]{OPIFEX, DIMMISPENSA, SALVADANAIO}) list.add(pkg);
        Set<String> notif = new HashSet<>(p.getStringSet("notif", new HashSet<>()));
        notif.add(OPIFEX);
        p.edit().putString("pinned", android.text.TextUtils.join(",", list))
                .putStringSet("notif", notif).putBoolean("pinnedInit", true).apply();
    }

    /** Una volta sola: avvisi di Dimmispensa attivi (scadenze). */
    private static void migrateDimmiNotif(Context c) {
        SharedPreferences p = sp(c);
        if (p.getBoolean("dimmiNotif", false)) return;
        Set<String> notif = new HashSet<>(p.getStringSet("notif", new HashSet<>()));
        notif.add(DIMMISPENSA);
        p.edit().putStringSet("notif", notif).putBoolean("dimmiNotif", true).apply();
    }

    private static void ensureDefaults(Context c) {
        SharedPreferences p = sp(c);
        if (p.getBoolean("init", false)) { migratePinned(c); migrateDimmiNotif(c); return; }
        String dialer = defaultDialer(c);
        String sms = defaultSms(c);
        String camera = resolvePkg(c, new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA));

        Set<String> home = new HashSet<>();
        Set<String> notif = new HashSet<>();
        for (String pkg : new String[]{dialer, sms, WHATSAPP, WHATSAPP_BIZ, camera}) {
            if (pkg != null && launchable(c, pkg)) home.add(pkg);
        }
        for (String pkg : new String[]{dialer, sms, WHATSAPP, WHATSAPP_BIZ}) {
            if (pkg != null) notif.add(pkg);
        }
        // il servizio "telefono" di sistema che mostra le chiamate perse
        notif.add("com.android.server.telecom");
        p.edit().putStringSet("home", home).putStringSet("notif", notif).putBoolean("init", true).apply();
        migratePinned(c);
        migrateDimmiNotif(c);
    }

    static String defaultDialer(Context c) {
        if (Build.VERSION.SDK_INT >= 23) {
            try {
                TelecomManager tm = (TelecomManager) c.getSystemService(Context.TELECOM_SERVICE);
                if (tm != null && tm.getDefaultDialerPackage() != null) return tm.getDefaultDialerPackage();
            } catch (Exception ignored) { }
        }
        return resolvePkg(c, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:")));
    }

    static String defaultSms(Context c) {
        try { return Telephony.Sms.getDefaultSmsPackage(c); } catch (Exception e) { return null; }
    }

    private static String resolvePkg(Context c, Intent i) {
        try {
            ResolveInfo ri = c.getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri == null || ri.activityInfo == null) return null;
            String pkg = ri.activityInfo.packageName;
            return "android".equals(pkg) ? null : pkg; // "android" = finestra di scelta
        } catch (Exception e) {
            return null;
        }
    }

    static boolean launchable(Context c, String pkg) {
        try { return c.getPackageManager().getLaunchIntentForPackage(pkg) != null; } catch (Exception e) { return false; }
    }

    static String label(Context c, String pkg) {
        String l = labels.get(pkg);
        if (l != null) return l;
        try {
            PackageManager pm = c.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            l = pm.getApplicationLabel(ai).toString();
        } catch (Exception e) {
            l = pkg;
        }
        labels.put(pkg, l);
        return l;
    }

    static boolean listenerEnabled(Context c) {
        String flat = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        if (flat == null) return false;
        ComponentName me = new ComponentName(c, NotifService.class);
        for (String s : flat.split(":")) {
            ComponentName cn = ComponentName.unflattenFromString(s);
            if (me.equals(cn)) return true;
        }
        return false;
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }
}
