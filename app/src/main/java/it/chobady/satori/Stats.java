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
        long[] perOra = new long[24];        // tempo schermo per ora del giorno (vuoto se non disponibile)
    }

    /** Una fascia oraria di uso intenso: dalle [da] alle [a] (ore intere), con il tempo totale. */
    static final class Fascia {
        final int da, a;
        final long ms;
        Fascia(int da, int a, long ms) { this.da = da; this.a = a; this.ms = ms; }
    }

    static boolean haOre(Day d) {
        for (long x : d.perOra) if (x > 0) return true;
        return false;
    }

    /**
     * Le fasce in cui hai usato di più il telefono (massimo [quante]): parte dall'ora più usata e
     * la allarga alle ore vicine se sono almeno la metà, poi passa alla successiva.
     */
    static java.util.List<Fascia> fasce(Day d, int quante) {
        long[] h = d.perOra.clone();
        java.util.List<Fascia> out = new java.util.ArrayList<>();
        while (out.size() < quante) {
            int top = -1;
            for (int i = 0; i < 24; i++) if (h[i] > 0 && (top < 0 || h[i] > h[top])) top = i;
            if (top < 0 || h[top] < 5 * 60_000L) break; // sotto i 5 minuti non è una "fascia"
            int da = top, a = top;
            long soglia = h[top] / 2, tot = h[top];
            while (da > 0 && h[da - 1] >= soglia && h[da - 1] >= 3 * 60_000L) { da--; tot += h[da]; }
            while (a < 23 && h[a + 1] >= soglia && h[a + 1] >= 3 * 60_000L) { a++; tot += h[a]; }
            for (int i = da; i <= a; i++) h[i] = 0;
            out.add(new Fascia(da, a + 1, tot));
        }
        java.util.Collections.sort(out, (x, y) -> Long.compare(y.ms, x.ms));
        return out;
    }

    /** "tra le 21 e le 23" */
    static String fasciaTesto(Fascia f) {
        return "tra le " + f.da + " e le " + (f.a == 24 ? "24" : String.valueOf(f.a));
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

    /**
     * Statistiche di un giorno (0 = oggi, 1 = ieri, …).
     * Android a volte non restituisce più il dettaglio dei giorni passati: per questo Satori salva
     * una copia di ogni giorno mentre lo usi e, se serve, usa quella (o i totali giornalieri di Android).
     */
    static Day day(Context c, int daysAgo) {
        Day ev = fromEvents(c, daysAgo);
        if (!granted(c)) return ev;
        String k = dayKey(ev.start);
        if (daysAgo == 0) {
            save(c, k, ev);
            return ev;
        }
        Day best = ev;
        Day saved = load(c, k);
        if (saved != null && saved.screenMs > best.screenMs) best = saved;
        if (best.screenMs == 0) {
            Day agg = fromDailyTotals(c, ev.start, startOfDay(daysAgo - 1));
            if (agg.screenMs > 0) best = agg;
        }
        // accensioni e sblocchi: se Android non li ha più, uso i contatori di Satori
        int ons = Math.max(Math.max(ev.screenOns, saved != null ? saved.screenOns : -1), sp(c).getInt("on_" + k, -1));
        int unl = Math.max(Math.max(ev.unlocks, saved != null ? saved.unlocks : -1), sp(c).getInt("un_" + k, -1));
        if (!haOre(best)) {
            if (haOre(ev)) best.perOra = ev.perOra;
            else if (saved != null && haOre(saved)) best.perOra = saved.perOra;
        }
        best.screenOns = Math.max(ons, 0);
        best.unlocks = Math.max(unl, 0);
        best.start = ev.start;
        if (best.screenMs > 0 || best.screenOns > 0) save(c, k, best);
        return best;
    }

    private static long lastSnapshot;

    /** Salva i dati di oggi (al massimo ogni 5 minuti): chiamato a ogni spegnimento dello schermo. */
    static void snapshot(Context c) {
        long now = System.currentTimeMillis();
        if (now - lastSnapshot < 5 * 60_000L || !granted(c)) return;
        lastSnapshot = now;
        final Context app = c.getApplicationContext();
        new Thread(() -> {
            try { day(app, 0); } catch (Exception ignored) { }
        }, "stats-snapshot").start();
    }

    /** Primo giorno con Satori su questo telefono (i giorni prima non vanno nelle medie). */
    static long firstDay(Context c) {
        long t = System.currentTimeMillis();
        try { t = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).firstInstallTime; } catch (Exception ignored) { }
        long stored = sp(c).getLong("primoGiorno", 0);
        if (stored > 0 && stored < t) t = stored;
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(t);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    // ---------- copia salvata dei giorni ----------

    private static void save(Context c, String k, Day d) {
        try {
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("ms", d.screenMs);
            o.put("on", d.screenOns);
            o.put("un", d.unlocks);
            org.json.JSONObject apps = new org.json.JSONObject();
            for (Map.Entry<String, Long> a : d.perApp.entrySet()) if (a.getValue() >= 30_000) apps.put(a.getKey(), a.getValue());
            o.put("app", apps);
            if (haOre(d)) {
                org.json.JSONArray ore = new org.json.JSONArray();
                for (long x : d.perOra) ore.put(x / 1000);
                o.put("ore", ore);
            }
            sp(c).edit().putString("giorno_" + k, o.toString()).apply();
        } catch (Exception ignored) { }
    }

    private static Day load(Context c, String k) {
        String s = sp(c).getString("giorno_" + k, null);
        if (s == null) return null;
        try {
            org.json.JSONObject o = new org.json.JSONObject(s);
            Day d = new Day();
            d.screenMs = o.optLong("ms");
            d.screenOns = o.optInt("on", -1);
            d.unlocks = o.optInt("un", -1);
            org.json.JSONObject apps = o.optJSONObject("app");
            if (apps != null) {
                java.util.Iterator<String> it = apps.keys();
                while (it.hasNext()) { String p = it.next(); d.perApp.put(p, apps.optLong(p)); }
            }
            org.json.JSONArray ore = o.optJSONArray("ore");
            if (ore != null && ore.length() == 24) for (int i = 0; i < 24; i++) d.perOra[i] = ore.optLong(i) * 1000;
            // se nel frattempo hai cambiato le app che non contano, ricalcolo il totale
            if (!d.perApp.isEmpty()) {
                Set<String> excluded = excluded(c);
                long tot = 0;
                for (Map.Entry<String, Long> a : d.perApp.entrySet()) if (!excluded.contains(a.getKey())) tot += a.getValue();
                d.screenMs = tot;
            }
            return d;
        } catch (Exception e) {
            return null;
        }
    }

    /** Ultima risorsa: i totali giornalieri per app che Android conserva più a lungo del dettaglio. */
    private static Day fromDailyTotals(Context c, long start, long end) {
        Day d = new Day();
        d.start = start;
        try {
            UsageStatsManager usm = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
            java.util.List<android.app.usage.UsageStats> list = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end);
            if (list == null) return d;
            Set<String> excluded = excluded(c);
            excluded.add(c.getPackageName());
            for (android.app.usage.UsageStats u : list) {
                long first = u.getFirstTimeStamp();
                if (first < start - 2 * 3600_000L || first >= end) continue; // solo il "secchio" di quel giorno
                long ms = Build.VERSION.SDK_INT >= 29 ? u.getTotalTimeVisible() : u.getTotalTimeInForeground();
                if (ms <= 0) continue;
                String pkg = u.getPackageName();
                Long cur = d.perApp.get(pkg);
                d.perApp.put(pkg, (cur != null ? cur : 0L) + ms);
            }
            for (Map.Entry<String, Long> a : d.perApp.entrySet()) if (!excluded.contains(a.getKey())) d.screenMs += a.getValue();
            d.perApp.remove(c.getPackageName());
        } catch (Exception ignored) { }
        return d;
    }

    private static Day fromEvents(Context c, int daysAgo) {
        long start = startOfDay(daysAgo);
        long end = daysAgo == 0 ? System.currentTimeMillis() : startOfDay(daysAgo - 1);
        Day d = new Day();
        d.start = start;
        if (!granted(c)) return d;

        Set<String> excluded = excluded(c);
        excluded.add(c.getPackageName()); // Satori (home, schermo nero) non conta come "uso"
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
                    if (s != null) add(d, pkg, s, t, start, end, excluded);
                } else if (type == SCREEN_OFF || type == SHUTDOWN) {
                    for (Map.Entry<String, Long> o : open.entrySet()) add(d, o.getKey().split("\\|")[0], o.getValue(), t, start, end, excluded);
                    open.clear();
                } else if (type == SCREEN_ON && t >= start) {
                    ons++;
                } else if (type == UNLOCKED && t >= start) {
                    unl++;
                }
            }
            for (Map.Entry<String, Long> o : open.entrySet()) add(d, o.getKey().split("\\|")[0], o.getValue(), end, start, end, excluded);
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

    private static void add(Day d, String pkg, long a, long b, long start, long end, Set<String> excluded) {
        long from = Math.max(a, start), to = Math.min(b, end);
        if (to <= from) return;
        Long cur = d.perApp.get(pkg);
        d.perApp.put(pkg, (cur != null ? cur : 0L) + (to - from));
        if (excluded.contains(pkg)) return;
        // divido l'intervallo sulle ore del giorno
        long t = from;
        while (t < to) {
            int ora = (int) Math.min(23, Math.max(0, (t - start) / 3600_000L));
            long fineOra = start + (ora + 1) * 3600_000L;
            long fino = ora == 23 ? to : Math.min(to, fineOra);
            d.perOra[ora] += fino - t;
            t = fino;
        }
    }

    static String fmt(long ms) {
        long min = ms / 60_000;
        if (min < 1) return "0m";
        if (min < 60) return min + "m";
        return (min / 60) + "h " + (min % 60) + "m";
    }

    /** Vero se l'app [pkg] è stata aperta (in primo piano) dopo il momento [da]. Serve il permesso di utilizzo. */
    static boolean apertaDopo(Context c, String pkg, long da) {
        try {
            UsageStatsManager usm = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
            long ora = System.currentTimeMillis();
            UsageEvents ev = usm.queryEvents(Math.max(da, ora - 24 * 3600_000L), ora);
            UsageEvents.Event e = new UsageEvents.Event();
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e);
                if (pkg.equals(e.getPackageName()) && (e.getEventType() == UsageEvents.Event.ACTIVITY_PAUSED
                        || e.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED)) return true;
            }
        } catch (Exception ignored) { }
        return false;
    }
}
