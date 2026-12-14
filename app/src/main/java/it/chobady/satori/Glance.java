package it.chobady.satori;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.CalendarContract;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Le due righe della schermata di blocco: meteo (Open-Meteo, gratuito, senza account né Google)
 * e prossimo impegno del calendario del telefono.
 */
final class Glance {

    private static final long WEATHER_TTL = 30 * 60_000L;

    private Glance() { }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("glance", Context.MODE_PRIVATE);
    }

    // ---------- meteo ----------

    static String city(Context c) { return sp(c).getString("city", ""); }

    static boolean weatherOn(Context c) { return sp(c).getBoolean("weatherOn", true) && !city(c).isEmpty(); }

    static void setWeatherOn(Context c, boolean on) { sp(c).edit().putBoolean("weatherOn", on).apply(); }

    /** Cerca la città e la salva. Da chiamare fuori dal thread UI. Restituisce il nome trovato o null. */
    static String setCity(Context c, String query) {
        try {
            String u = "https://geocoding-api.open-meteo.com/v1/search?count=1&language=it&format=json&name=" + Uri.encode(query.trim());
            JSONObject o = new JSONObject(get(u));
            JSONArray r = o.optJSONArray("results");
            if (r == null || r.length() == 0) return null;
            JSONObject p = r.getJSONObject(0);
            String name = p.optString("name", query);
            sp(c).edit().putString("city", name)
                    .putFloat("lat", (float) p.getDouble("latitude"))
                    .putFloat("lon", (float) p.getDouble("longitude"))
                    .putString("weather", "").putLong("weatherAt", 0).putBoolean("weatherOn", true).apply();
            return name;
        } catch (Exception e) {
            return null;
        }
    }

    /** Ultimo meteo salvato (anche vecchio): "12° · nuvoloso · ↑15° ↓7°". */
    static String cachedWeather(Context c) { return weatherOn(c) ? sp(c).getString("weather", "") : ""; }

    /** "alba 07:41  ·  tramonto 16:39" di oggi, o vuoto. */
    static String cachedSun(Context c) {
        if (!weatherOn(c)) return "";
        String today = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new java.util.Date());
        return today.equals(sp(c).getString("sunDay", "")) ? sp(c).getString("sun", "") : "";
    }

    private static String up10(JSONObject day) {
        try { return day.getJSONArray("time").getString(0); } catch (Exception e) { return ""; }
    }

    static boolean weatherStale(Context c) {
        return weatherOn(c) && System.currentTimeMillis() - sp(c).getLong("weatherAt", 0) > WEATHER_TTL;
    }

    /** Scarica il meteo aggiornato. Da chiamare fuori dal thread UI. */
    static String refreshWeather(Context c) {
        if (!weatherOn(c)) return "";
        try {
            float lat = sp(c).getFloat("lat", 0), lon = sp(c).getFloat("lon", 0);
            String u = String.format(Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min,sunrise,sunset&forecast_days=1&timezone=auto",
                    lat, lon);
            JSONObject o = new JSONObject(get(u));
            JSONObject cur = o.getJSONObject("current");
            JSONObject day = o.getJSONObject("daily");
            int t = (int) Math.round(cur.getDouble("temperature_2m"));
            int max = (int) Math.round(day.getJSONArray("temperature_2m_max").getDouble(0));
            int min = (int) Math.round(day.getJSONArray("temperature_2m_min").getDouble(0));
            String s = t + "° · " + describe(cur.optInt("weather_code", -1)) + " · ↑" + max + "° ↓" + min + "°";
            // alba e tramonto arrivano come "2026-12-14T07:41" (ora locale della città)
            String sun = "";
            try {
                String up = day.getJSONArray("sunrise").getString(0);
                String down = day.getJSONArray("sunset").getString(0);
                if (up.length() >= 16 && down.length() >= 16)
                    sun = "alba " + up.substring(11, 16) + "  ·  tramonto " + down.substring(11, 16);
            } catch (Exception ignored) { }
            sp(c).edit().putString("weather", s).putString("sun", sun)
                    .putString("sunDay", up10(day)).putLong("weatherAt", System.currentTimeMillis()).apply();
            return s;
        } catch (Exception e) {
            return cachedWeather(c);
        }
    }

    /** Codici meteo WMO in parole. */
    static String describe(int code) {
        if (code == 0) return "sereno";
        if (code == 1) return "quasi sereno";
        if (code == 2) return "poco nuvoloso";
        if (code == 3) return "nuvoloso";
        if (code == 45 || code == 48) return "nebbia";
        if (code >= 51 && code <= 57) return "pioviggine";
        if (code >= 61 && code <= 67) return "pioggia";
        if (code >= 71 && code <= 77) return "neve";
        if (code >= 80 && code <= 82) return "rovesci";
        if (code == 85 || code == 86) return "rovesci di neve";
        if (code >= 95) return "temporale";
        return "—";
    }

    private static String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent", "Satori");
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        }
    }

    // ---------- prossimo impegno ----------

    static boolean eventOn(Context c) { return sp(c).getBoolean("eventOn", true); }

    static void setEventOn(Context c, boolean on) { sp(c).edit().putBoolean("eventOn", on).apply(); }

    static boolean calendarGranted(Context c) {
        return Build.VERSION.SDK_INT < 23 || c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED;
    }

    /** Un impegno candidato: inizio (ms) e testo già pronto. */
    private static final class Cand {
        final long begin; final String label;
        Cand(long begin, String label) { this.begin = begin; this.label = label; }
    }

    /**
     * Il prossimo impegno fra calendario del telefono e Opifex (il primo che arriva):
     * "oggi 15:30 · dentista", "domani · compleanno Anna"… o "" se non c'è niente.
     * Gli eventi del calendario "Opifex" (abbonato con ICSx5) si saltano: quelli arrivano freschi da Opifex.
     */
    static String nextEvent(Context c) {
        java.util.List<String> l = nextEvents(c, 1);
        return l.isEmpty() ? "" : l.get(0);
    }

    /**
     * Per la schermata di blocco: TUTTI gli impegni di oggi ancora da fare (quanti sono, fino a "max").
     * Se oggi non c'è niente, il primo che arriva nei prossimi giorni.
     */
    static java.util.List<String> todayEvents(Context c, int max) {
        java.util.List<String> all = nextEvents(c, 30);
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String e : all) if (e.startsWith("oggi") && out.size() < max) out.add(e);
        if (out.isEmpty() && !all.isEmpty()) out.add(all.get(0));
        return out;
    }

    /** I prossimi "n" impegni, calendario e Opifex insieme, in ordine di tempo. */
    static java.util.List<String> nextEvents(Context c, int n) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (!eventOn(c)) return out;
        java.util.List<Cand> all = new java.util.ArrayList<>();
        all.addAll(calendarNext(c, n));
        all.addAll(opifexNext(c, n));
        java.util.Collections.sort(all, (a, b) -> Long.compare(a.begin, b.begin));
        for (Cand x : all) {
            if (out.size() >= n) break;
            if (!out.contains(x.label)) out.add(x.label);
        }
        return out;
    }

    private static java.util.List<Cand> calendarNext(Context c, int n) {
        java.util.List<Cand> out = new java.util.ArrayList<>();
        if (!calendarGranted(c)) return out;
        long now = System.currentTimeMillis();
        Uri.Builder b = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(b, now - 12 * 3600_000L);
        ContentUris.appendId(b, now + 7 * 24 * 3600_000L);
        String[] cols = {CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.CALENDAR_DISPLAY_NAME};
        try (Cursor cur = c.getContentResolver().query(b.build(), cols, null, null, CalendarContract.Instances.BEGIN + " ASC")) {
            if (cur == null) return out;
            while (cur.moveToNext() && out.size() < n) {
                String calName = cur.getString(4);
                if (calName != null && calName.trim().equalsIgnoreCase("Opifex") && !opifexCache(c).isEmpty()) continue;
                String title = cur.getString(0);
                long begin = cur.getLong(1), end = cur.getLong(2);
                boolean allDay = cur.getInt(3) == 1;
                if (allDay) {
                    if (end <= startOfTodayUtc()) continue;
                } else if (end < now) {
                    continue;
                }
                if (title == null || title.trim().isEmpty()) title = "impegno";
                // per confrontarlo con Opifex: un evento "tutto il giorno" conta dall'inizio della sua giornata
                long localBegin = allDay ? localStartOfUtcDay(begin) : begin;
                out.add(new Cand(localBegin, when(begin, allDay) + " · " + title.trim()));
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static long localStartOfUtcDay(long utcMidnight) {
        Calendar u = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
        u.setTimeInMillis(utcMidnight);
        Calendar l = Calendar.getInstance();
        l.clear();
        l.set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH));
        return l.getTimeInMillis();
    }

    // ---------- Opifex, sempre aggiornato ----------

    private static String opifexCache(Context c) { return sp(c).getString("opifexNext", ""); }

    /** Chiede a Opifex i prossimi impegni. Da chiamare fuori dal thread UI. true se è arrivato qualcosa. */
    static boolean refreshOpifex(Context c) {
        String token = Integrations.opifexToken(c);
        if (!eventOn(c) || token.isEmpty()) return false;
        try {
            String json = get("https://opifex-rho.vercel.app/api/feed?formato=json&k=" + Integrations.opifexFeedKey(token));
            new JSONObject(json); // controllo che sia valido
            sp(c).edit().putString("opifexNext", json).apply();
            return true;
        } catch (Exception e) {
            return false; // niente rete: resta l'ultimo elenco salvato
        }
    }

    private static java.util.List<Cand> opifexNext(Context c, int n) {
        java.util.List<Cand> out = new java.util.ArrayList<>();
        String json = opifexCache(c);
        if (json.isEmpty()) return out;
        try {
            JSONArray next = new JSONObject(json).optJSONArray("next");
            if (next == null) return out;
            long now = System.currentTimeMillis();
            SimpleDateFormat dayF = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            SimpleDateFormat timeF = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
            String today = dayF.format(new Date());
            for (int i = 0; i < next.length() && out.size() < n; i++) {
                JSONObject o = next.getJSONObject(i);
                String date = o.optString("date", ""), time = o.isNull("time") ? "" : o.optString("time", "");
                String title = o.optString("title", "impegno");
                if (date.compareTo(today) < 0) continue;
                long begin;
                if (time.isEmpty()) {
                    begin = dayF.parse(date).getTime();
                } else {
                    begin = timeF.parse(date + " " + time).getTime();
                    if (begin < now - 60 * 60_000L) continue; // elenco vecchio: già passato da un pezzo
                }
                out.add(new Cand(begin, dayLabel(date, today) + (time.isEmpty() ? "" : " " + time) + " · " + title));
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static String dayLabel(String date, String today) {
        try {
            SimpleDateFormat dayF = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            long d = dayF.parse(date).getTime(), t = dayF.parse(today).getTime();
            long diff = Math.round((d - t) / 86_400_000.0);
            if (diff <= 0) return "oggi";
            if (diff == 1) return "domani";
            return new SimpleDateFormat("EEE d", Locale.getDefault()).format(new Date(d));
        } catch (Exception e) {
            return date;
        }
    }

    private static long startOfTodayUtc() {
        Calendar l = Calendar.getInstance();
        Calendar u = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
        u.clear();
        u.set(l.get(Calendar.YEAR), l.get(Calendar.MONTH), l.get(Calendar.DAY_OF_MONTH));
        return u.getTimeInMillis();
    }

    private static String when(long begin, boolean allDay) {
        Calendar ev = Calendar.getInstance(allDay ? java.util.TimeZone.getTimeZone("UTC") : java.util.TimeZone.getDefault());
        ev.setTimeInMillis(begin);
        Calendar today = Calendar.getInstance();
        int dEv = ev.get(Calendar.YEAR) * 400 + ev.get(Calendar.DAY_OF_YEAR);
        int dNow = today.get(Calendar.YEAR) * 400 + today.get(Calendar.DAY_OF_YEAR);
        String day;
        if (dEv <= dNow) day = "oggi";
        else if (dEv == dNow + 1) day = "domani";
        else {
            SimpleDateFormat f = new SimpleDateFormat("EEE d", Locale.getDefault());
            if (allDay) f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
            day = f.format(new Date(begin));
        }
        if (allDay) return day;
        return day + " " + new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(begin));
    }
}
