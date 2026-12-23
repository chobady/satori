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
    static final int MAX_HOME_APPS = 12;
    static final int MAX_PINNED = 4;

    // le app fondamentali dell'utente (APK Capacitor)
    static final String OPIFEX = "app.opifex.life";
    static final String DIMMISPENSA = "app.dimmispensa.app";
    static final String SALVADANAIO = "app.salvadanaio.app";

    // Palette: bianco e nero su fondo nero
    static final int BG = Color.BLACK;
    static final int FG = Color.rgb(236, 236, 236);
    static final int DIM = Color.rgb(120, 120, 120);
    static final int CARD = Color.rgb(20, 20, 20);
    static final int CARD_HI = Color.rgb(32, 32, 32);
    static final int RING = 0xFF2E2E2E;

    // I caratteri: Inter (il più simile a quello dell'iPhone, libero), o quello di Android. Li sceglie caratteri().
    static Typeface THIN = Typeface.create("sans-serif-thin", Typeface.NORMAL);
    static Typeface LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL);
    static Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);
    static Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    /** Carattere dell'orologio grande. */
    static Typeface CLOCK = THIN;
    static Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);
    static Typeface CLOCK_HOME = Typeface.create("sans-serif-medium", Typeface.NORMAL); // orologio della home, più pieno

    /** Icone della home a colori (sì) o bianche su nero. */
    static boolean iconeColori(Context c) { return sp(c).getBoolean("iconeColori", true); }
    static void setIconeColori(Context c, boolean on) { sp(c).edit().putBoolean("iconeColori", on).apply(); }

    /** App della home in ordine di colore (sì) o di nome. */
    static boolean ordineColori(Context c) { return sp(c).getBoolean("ordineColori", true); }
    static void setOrdineColori(Context c, boolean on) { sp(c).edit().putBoolean("ordineColori", on).apply(); }

    /** Il riquadro di Opifex in home (anelli + cose di oggi), se c'è il codice di Opifex. */
    static boolean opifexHome(Context c) { return sp(c).getBoolean("opifexHome", true); }

    static void setOpifexHome(Context c, boolean on) { sp(c).edit().putBoolean("opifexHome", on).apply(); }

    /** L'assistente vocale funziona anche a telefono bloccato (solo i comandi che non toccano niente di tuo). */
    static boolean voceBlocco(Context c) { return sp(c).getBoolean("voceBlocco", true); }

    static void setVoceBlocco(Context c, boolean on) { sp(c).edit().putBoolean("voceBlocco", on).apply(); }

    /** A telefono bloccato, con le cuffie Bluetooth: legge messaggi e impegni all'orecchio, senza scriverli. */
    static boolean voceBloccoCuffie(Context c) { return sp(c).getBoolean("voceBloccoCuffie", false); }

    static void setVoceBloccoCuffie(Context c, boolean on) { sp(c).edit().putBoolean("voceBloccoCuffie", on).apply(); }

    static boolean inter(Context c) { return sp(c).getBoolean("inter", true); }

    static void setInter(Context c, boolean on) { sp(c).edit().putBoolean("inter", on).apply(); caratteri(c); }

    /**
     * Carica i caratteri. Inter è un carattere variabile: un solo file per tutti i pesi;
     * per i testi grandi (orologio, titoli) usa la versione "display", più stretta, come fa l'iPhone.
     */
    static void caratteri(Context c) {
        Typeface t = null, l = null, r = null, m = null, k = null;
        if (inter(c)) {
            try {
                t = inter(c, 250, 32);
                l = inter(c, 330, 14);
                r = inter(c, 420, 14);
                m = inter(c, 540, 14);
                k = inter(c, 200, 32);
            } catch (Throwable e) { t = null; }
        }
        if (t == null || l == null || r == null || m == null || k == null) {
            t = Typeface.create("sans-serif-thin", Typeface.NORMAL);
            l = Typeface.create("sans-serif-light", Typeface.NORMAL);
            r = Typeface.create("sans-serif", Typeface.NORMAL);
            m = Typeface.create("sans-serif-medium", Typeface.NORMAL);
            k = t;
        }
        THIN = t; LIGHT = l; REGULAR = r; MEDIUM = m; CLOCK = k;
        Typeface b = null;
        if (inter(c)) { try { b = inter(c, 700, 14); } catch (Throwable ignored) { } }
        BOLD = b != null ? b : Typeface.create("sans-serif", Typeface.BOLD);
        Typeface ch = null;
        if (inter(c)) { try { ch = inter(c, 600, 32); } catch (Throwable ignored) { } }
        CLOCK_HOME = ch != null ? ch : Typeface.create("sans-serif-medium", Typeface.NORMAL);
    }

    private static Typeface inter(Context c, int peso, int dimensione) {
        android.graphics.fonts.FontFamily emoji = EmojiFont.famiglia();
        if (emoji != null && android.os.Build.VERSION.SDK_INT >= 29) {
            // Inter, poi le emoji scelte da te, poi i caratteri di sistema
            try {
                android.graphics.fonts.Font f = new android.graphics.fonts.Font.Builder(c.getAssets(), "fonts/InterVariable.ttf")
                        .setFontVariationSettings("'wght' " + peso + ", 'opsz' " + dimensione).build();
                return new Typeface.CustomFallbackBuilder(new android.graphics.fonts.FontFamily.Builder(f).build())
                        .addCustomFallback(emoji).setSystemFallback("sans-serif").build();
            } catch (Exception ignored) { }
        }
        return new Typeface.Builder(c.getAssets(), "fonts/InterVariable.ttf")
                .setFontVariationSettings("'wght' " + peso + ", 'opsz' " + dimensione)
                .build();
    }


    static float sz(float sp) { return sp; }

    static float ts(float sp) { return sp; }

    /** Un tempo caricava il tema scelto; ora c'è solo quello bianco e nero. */
    static void applyTheme(Context c) { }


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
        PackageManager pm = c.getPackageManager();
        try {
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            l = pm.getApplicationLabel(ai).toString();
        } catch (Exception e) {
            l = null;
        }
        // Subito dopo un riavvio o un aggiornamento Android può non riuscire a leggere il nome
        // e restituisce il nome tecnico (es. "com.tplink.iot"): allora provo l'icona del launcher
        // e, se ancora niente, NON lo tengo in memoria, così al prossimo giro riprova.
        if (l == null || l.trim().isEmpty() || l.equals(pkg)) {
            try {
                Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg);
                java.util.List<android.content.pm.ResolveInfo> r = pm.queryIntentActivities(main, 0);
                if (!r.isEmpty()) {
                    CharSequence cs = r.get(0).loadLabel(pm);
                    if (cs != null && cs.length() > 0 && !cs.toString().equals(pkg)) l = cs.toString();
                }
            } catch (Exception ignored) { }
        }
        if (l == null || l.trim().isEmpty() || l.equals(pkg)) return pkg;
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
