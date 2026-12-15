package it.chobady.satori;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Process;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Statistiche d'uso: tempo davanti allo schermo (per app) e quante volte accendi / sblocchi il telefono.
 * Le app escluse (di base Google Maps) non vengono contate nel tempo schermo.
 */
final class Stats {

    static final String MAPS = "com.google.android.apps.maps";

    // tipi di evento di UsageEvents (valori numerici: così compila anche per Android vecchi)
    private static final int RESUMED = 1, PAUSED = 2, STOPPED = 23;
    private static final int SCREEN_ON = 15, SCREEN_OFF = 16, UNLOCKED = 18, SHUTDOWN = 26;

    static final class Day {
        long start;
        long screenMs;                       // escluse le app escluse
        int screenOns = -1, unlocks = -1;    // -1 = non disponibile
        Map<String, Long> perApp = new HashMap<>();
    }

    private Stats() { }

    // ---------- permesso "accesso ai dati di utilizzo" ----------

    @SuppressWarnings("deprecation")
    static boolean granted(Context c) {
        try {
            AppOpsManager a = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
            int mode = Build.VERSION.SDK_INT >= 29
                    ? a.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName())
                    : a.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) {
            return false;
        }
    }

    // ---------- app escluse ----------

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("stats", Context.MODE_PRIVATE);
    }

    static final String APPLE_MUSIC = "com.apple.android.music";

    static Set<String> excluded(Context c) {
        Set<String> def = new HashSet<>();
        def.add(MAPS);
        Set<String> s = new HashSet<>(sp(c).getStringSet("excluded", def));
        // una volta sola: Apple Music non conta (richiesto); poi decidi tu dalle Statistiche
        if (!sp(c).getBoolean("appleMusicInit", false)) {
            s.add(APPLE_MUSIC);
            sp(c).edit().putStringSet("excluded", s).putBoolean("appleMusicInit", true).apply();
        }
        return s;
    }

    static void setExcluded(Context c, String pkg, boolean ex) {
        Set<String> s = excluded(c);
        if (ex) s.add(pkg); else s.remove(pkg);
        sp(c).edit().putStringSet("excluded", s).apply();
    }

    // ---------- contatori di riserva per Android 8 e precedenti ----------

    private static String dayKey(long t) {
        return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date(t));
    }

    static void countScreenOn(Context c) { bump(c, "on_" + dayKey(System.currentTimeMillis())); }

    static void countUnlock(Context c) { bump(c, "un_" + dayKey(System.currentTimeMillis())); }

    private static void bump(Context c, String k) {
        SharedPreferences p = sp(c);
        p.edit().putInt(k, p.getInt(k, 0) + 1).apply();
    }

    // ---------- calcolo ----------

    static long startOfDay(int daysAgo) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo);
        return cal.getTimeInMillis();
    }

    /** Statistiche di un giorno (0 = oggi, 1 = ieri, …). */
    static Day day(Context c, int daysAgo) {
        long start = startOfDay(daysAgo);
        long end = daysAgo == 0 ? System.currentTimeMillis() : startOfDay(daysAgo - 1);
        Day d = new Day();
        d.start = start;
        if (!granted(c)) return d;

        Set<String> excluded = excluded(c);
        excluded.add(c.getPackageName()); // Satori (home, iperzen) non conta come "uso"
        Map<String, Long> open = new HashMap<>();
        int ons = 0, unl = 0;
        try {
            UsageStatsManager usm = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
            // si parte un po' prima, per catturare le app già aperte a mezzanotte
            UsageEvents ev = usm.queryEvents(start - 3 * 3600_000L, end);
            UsageEvents.Event e = new UsageEvents.Event();
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e);
                long t = e.getTimeStamp();
                int type = e.getEventType();
                String pkg = e.getPackageName();
                String key = pkg + "|" + e.getClassName();
                if (type == RESUMED) {
                    open.put(key, t);
                } else if (type == PAUSED || type == STOPPED) {
                    Long s = open.remove(key);
                    if (s != null) add(d, pkg, s, t, start, end);
                } else if (type == SCREEN_OFF || type == SHUTDOWN) {
                    for (Map.Entry<String, Long> o : open.entrySet()) add(d, o.getKey().split("\\|")[0], o.getValue(), t, start, end);
                    open.clear();
                } else if (type == SCREEN_ON && t >= start) {
                    ons++;
                } else if (type == UNLOCKED && t >= start) {
                    unl++;
                }
            }
            for (Map.Entry<String, Long> o : open.entrySet()) add(d, o.getKey().split("\\|")[0], o.getValue(), end, start, end);
        } catch (Exception ignored) { }

        for (Map.Entry<String, Long> a : d.perApp.entrySet()) {
            if (!excluded.contains(a.getKey())) d.screenMs += a.getValue();
        }
        d.perApp.remove(c.getPackageName());

        if (Build.VERSION.SDK_INT >= 28) {
            d.screenOns = ons;
            d.unlocks = unl;
        } else {
            String k = dayKey(start);
            d.screenOns = sp(c).getInt("on_" + k, 0);
            d.unlocks = sp(c).getInt("un_" + k, 0);
        }
        return d;
    }

    private static void add(Day d, String pkg, long a, long b, long start, long end) {
        long from = Math.max(a, start), to = Math.min(b, end);
        if (to <= from) return;
        Long cur = d.perApp.get(pkg);
        d.perApp.put(pkg, (cur != null ? cur : 0L) + (to - from));
    }

    static String fmt(long ms) {
        long min = ms / 60_000;
        if (min < 1) return "0m";
        if (min < 60) return min + "m";
        return (min / 60) + "h " + (min % 60) + "m";
    }
}
