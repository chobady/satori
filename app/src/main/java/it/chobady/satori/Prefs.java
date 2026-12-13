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

    // Palette: bianco e nero
    static final int BG = Color.BLACK;
    static final int FG = Color.rgb(236, 236, 236);
    static final int DIM = Color.rgb(120, 120, 120);
    static final int CARD = Color.rgb(20, 20, 20);
    static final int CARD_HI = Color.rgb(32, 32, 32);

    static final Typeface THIN = Typeface.create("sans-serif-thin", Typeface.NORMAL);
    static final Typeface LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL);
    static final Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);
    static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    private static final Map<String, String> labels = new HashMap<>();

    private Prefs() { }

    private static SharedPreferences sp(Context c) {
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

    static boolean iperzen(Context c) { return sp(c).getBoolean("iperzen", false); }

    static void setIperzen(Context c, boolean v) { sp(c).edit().putBoolean("iperzen", v).apply(); }

    static boolean iperzenDnd(Context c) { return sp(c).getBoolean("iperzenDnd", false); }

    static void setIperzenDnd(Context c, boolean v) { sp(c).edit().putBoolean("iperzenDnd", v).apply(); }

    static boolean monoEmoji(Context c) { return sp(c).getBoolean("monoEmoji", true); }

    static void setMonoEmoji(Context c, boolean v) { sp(c).edit().putBoolean("monoEmoji", v).apply(); }

    static void setHomeApps(Context c, Set<String> s) { sp(c).edit().putStringSet("home", new HashSet<>(s)).apply(); }

    static void setNotifApps(Context c, Set<String> s) { sp(c).edit().putStringSet("notif", new HashSet<>(s)).apply(); }

    /** Al primo avvio: telefono, messaggi, WhatsApp, fotocamera. */
    private static void ensureDefaults(Context c) {
        SharedPreferences p = sp(c);
        if (p.getBoolean("init", false)) return;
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
