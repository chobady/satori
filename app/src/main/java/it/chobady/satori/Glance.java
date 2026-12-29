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

    static SharedPreferences sp(Context c) {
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

    /** Latitudine e longitudine della città del meteo, o null se non è impostata. */
    static double[] posizione(Context c) {
        if (city(c).isEmpty() || !sp(c).contains("lat")) return null;
        return new double[]{sp(c).getFloat("lat", 0), sp(c).getFloat("lon", 0)};
    }

    /** Codice meteo WMO di adesso (dall'ultimo aggiornamento), -1 se non c'è. */
    static int cachedCode(Context c) { return sp(c).getInt("weatherCode", -1); }

    /** Il giorno [offset] (0 oggi, 1 domani) dalla settimana salvata, o null. */
    static JSONObject giorno(Context c, int offset) { return weatherOn(c) ? weekDay(c, offset) : null; }

    /** È notte adesso? (prima dell'alba o dopo il tramonto di oggi) */
    static boolean notte(Context c) {
        JSONObject d = giorno(c, 0);
        String now = new java.text.SimpleDateFormat("HH:mm", Locale.US).format(new java.util.Date());
        if (d == null || d.optString("sunrise").isEmpty()) {
            int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
            return h < 7 || h >= 19;
        }
        return now.compareTo(d.optString("sunrise")) < 0 || now.compareTo(d.optString("sunset")) >= 0;
    }

    private static JSONObject weekDay(Context c, int offset) {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.add(java.util.Calendar.DAY_OF_YEAR, offset);
        String want = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.getTime());
        JSONArray w = cachedWeek(c);
        for (int i = 0; i < w.length(); i++) {
            JSONObject d = w.optJSONObject(i);
            if (d != null && want.equals(d.optString("date"))) return d;
        }
        return null;
    }

    /**
     * "alba 07:41  ·  tramonto 16:39" di oggi; dopo il tramonto quelli di domani
     * ("domani  alba …"). Vuoto se non ci sono dati.
     */
    static String cachedSun(Context c) {
        if (!weatherOn(c)) return "";
        JSONObject today = weekDay(c, 0);
        if (today == null || today.optString("sunset").isEmpty()) return "";
        String now = new java.text.SimpleDateFormat("HH:mm", Locale.US).format(new java.util.Date());
        if (now.compareTo(today.optString("sunset")) >= 0) {
            JSONObject tom = weekDay(c, 1);
            if (tom != null && !tom.optString("sunrise").isEmpty())
                return "domani  alba " + tom.optString("sunrise") + "  ·  tramonto " + tom.optString("sunset");
        }
        return "alba " + today.optString("sunrise") + "  ·  tramonto " + today.optString("sunset");
    }

    /** "domani  nuvoloso · ↑12° ↓4° · pioggia 30%", o vuoto. */
    static String cachedTomorrow(Context c) {
        if (!weatherOn(c)) return "";
        JSONObject d = weekDay(c, 1);
        if (d == null) return "";
        String s = "domani  " + describe(d.optInt("code", -1)) + " · ↑" + d.optInt("max") + "° ↓" + d.optInt("min") + "°";
        int p = d.optInt("prob", -1);
        if (p >= 20) s += " · pioggia " + p + "%";
        return s;
    }

    /** Il meteo detto a voce dall'assistente: "Oggi ci sono 12 gradi, nuvoloso, massima 15 e minima 7." */
    static String meteoParlato(Context c, int offset) {
        if (!weatherOn(c)) return null;
        JSONObject d = weekDay(c, offset);
        StringBuilder b = new StringBuilder(offset == 0 ? "Oggi" : offset == 1 ? "Domani" : "Dopodomani");
        if (offset == 0) {
            String w = cachedWeather(c);
            int i = w.indexOf('°');
            if (i > 0) b.append(" ci sono ").append(w.substring(0, i).trim()).append(" gradi");
        }
        if (d == null) return b.length() > 6 ? b.append(".").toString() : null;
        b.append(offset == 0 && b.length() > 4 ? ", " : " ").append(describe(d.optInt("code", -1)))
                .append(", massima ").append(d.optInt("max")).append(" e minima ").append(d.optInt("min")).append(" gradi");
        int p = d.optInt("prob", -1);
        if (p >= 20) b.append(", probabilità di pioggia ").append(p).append(" per cento");
        return b.append(".").toString();
    }

    static boolean weatherStale(Context c) {
        return weatherOn(c) && System.currentTimeMillis() - sp(c).getLong("weatherAt", 0) > WEATHER_TTL;
    }

    static final String MODEL_IT = "italia_meteo_arpae_icon_2i";

    /**
     * Scarica il meteo aggiornato. Da chiamare fuori dal thread UI.
     * Due richieste a Open-Meteo:
     *  - ItaliaMeteo ARPAE ICON-2I (modello italiano, ~2 km): ora e prossimi 3 giorni;
     *  - previsione standard a 7 giorni (scelta automatica del modello migliore) per il resto
     *    della settimana e per la probabilità di pioggia.
     * Fuori dall'Italia il modello italiano non ha dati e si usa solo la seconda.
     */
    static String refreshWeather(Context c) {
        long prima = sp(c).getLong("weatherAt", 0);
        String s = scaricaMeteo(c);
        if (sp(c).getLong("weatherAt", 0) != prima) {
            Context app = c.getApplicationContext();
            new Thread(() -> Polso.mandaMeteo(app)).start(); // lo stesso meteo va all'orologio, senza far aspettare lo schermo
        }
        return s;
    }

    /** Solo lo scaricamento, senza passarlo all'orologio. */
    static String scaricaMeteo(Context c) {
        if (!weatherOn(c)) return "";
        try {
            float lat = sp(c).getFloat("lat", 0), lon = sp(c).getFloat("lon", 0);
            String daily = "weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,sunrise,sunset";
            JSONObject week = new JSONObject(get(String.format(Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,weather_code"
                            + "&daily=" + daily + ",precipitation_probability_max&forecast_days=7&timezone=auto", lat, lon)));
            JSONObject it = null;
            try {
                it = new JSONObject(get(String.format(Locale.US,
                        "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,weather_code"
                                + "&daily=" + daily + "&models=" + MODEL_IT + "&forecast_days=3&timezone=auto", lat, lon)));
            } catch (Exception ignored) { }

            // adesso: modello italiano se ha il dato, altrimenti quello standard
            JSONObject cur = week.getJSONObject("current");
            boolean itNow = false;
            if (it != null) {
                JSONObject ci = it.optJSONObject("current");
                if (ci != null && !ci.isNull("temperature_2m")) { cur = ci; itNow = true; }
            }
            JSONObject wd = week.getJSONObject("daily");
            JSONObject id = it != null ? it.optJSONObject("daily") : null;

            JSONArray days = new JSONArray();
            JSONArray time = wd.getJSONArray("time");
            int italian = 0;
            for (int i = 0; i < time.length(); i++) {
                JSONObject d = new JSONObject();
                d.put("date", time.getString(i));
                JSONArray itMax = id != null ? id.optJSONArray("temperature_2m_max") : null;
                boolean useIt = itMax != null && i < itMax.length() && !itMax.isNull(i);
                JSONObject src = useIt ? id : wd;
                if (useIt) italian++;
                d.put("code", pickInt(src, wd, "weather_code", i));
                d.put("max", (int) Math.round(pickNum(src, wd, "temperature_2m_max", i)));
                d.put("min", (int) Math.round(pickNum(src, wd, "temperature_2m_min", i)));
                d.put("rain", pickNum(src, wd, "precipitation_sum", i));
                d.put("prob", wd.getJSONArray("precipitation_probability_max").isNull(i) ? -1
                        : wd.getJSONArray("precipitation_probability_max").getInt(i));
                d.put("sunrise", hhmm(wd, "sunrise", i));
                d.put("sunset", hhmm(wd, "sunset", i));
                d.put("it", useIt);
                days.put(d);
            }

            JSONObject today = days.getJSONObject(0);
            int t = (int) Math.round(cur.getDouble("temperature_2m"));
            String s = t + "° · " + describe(cur.optInt("weather_code", -1)) + " · ↑" + today.getInt("max") + "° ↓" + today.getInt("min") + "°";
            String sun = today.getString("sunrise").isEmpty() ? ""
                    : "alba " + today.getString("sunrise") + "  ·  tramonto " + today.getString("sunset");
            sp(c).edit().putString("weather", s).putInt("weatherCode", cur.optInt("weather_code", -1)).putString("sun", sun).putString("sunDay", today.getString("date"))
                    .putString("week", days.toString()).putInt("weekItalian", itNow ? Math.max(1, italian) : italian)
                    .putLong("weatherAt", System.currentTimeMillis()).apply();
            return s;
        } catch (Exception e) {
            return cachedWeather(c);
        }
    }

    private static double pickNum(JSONObject a, JSONObject b, String key, int i) throws Exception {
        JSONArray x = a.optJSONArray(key);
        if (x != null && i < x.length() && !x.isNull(i)) return x.getDouble(i);
        JSONArray y = b.getJSONArray(key);
        return y.isNull(i) ? 0 : y.getDouble(i);
    }

    private static int pickInt(JSONObject a, JSONObject b, String key, int i) throws Exception {
        JSONArray x = a.optJSONArray(key);
        if (x != null && i < x.length() && !x.isNull(i)) return x.getInt(i);
        JSONArray y = b.getJSONArray(key);
        return y.isNull(i) ? -1 : y.getInt(i);
    }

    private static String hhmm(JSONObject d, String key, int i) {
        try {
            String v = d.getJSONArray(key).getString(i);
            return v.length() >= 16 ? v.substring(11, 16) : "";
        } catch (Exception e) { return ""; }
    }

    /** I 7 giorni salvati (anche vecchi), o un array vuoto. */
    static JSONArray cachedWeek(Context c) {
        try { return new JSONArray(sp(c).getString("week", "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    /** Quanti dei primi giorni vengono dal modello italiano. */
    static int weekItalianDays(Context c) { return sp(c).getInt("weekItalian", 0); }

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

    static String get(String url) throws Exception {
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
     * Solo calendario: gli impegni di Opifex sono nel riquadro della home, non qui.
     */
    static java.util.List<String> todayEvents(Context c, int max) {
        java.util.List<String> all = nextEvents(c, 30, false);
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String e : all) if (e.startsWith("oggi") && out.size() < max) out.add(e);
        if (out.isEmpty() && !all.isEmpty()) out.add(all.get(0));
        return out;
    }

    /** I prossimi "n" impegni, calendario e Opifex insieme, in ordine di tempo. */
    static java.util.List<String> nextEvents(Context c, int n) { return nextEvents(c, n, true); }

    static java.util.List<String> nextEvents(Context c, int n, boolean conOpifex) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (!eventOn(c)) return out;
        java.util.List<Cand> all = new java.util.ArrayList<>();
        all.addAll(calendarNext(c, n, !conOpifex));
        if (conOpifex) all.addAll(opifexNext(c, n));
        java.util.Collections.sort(all, (a, b) -> Long.compare(a.begin, b.begin));
        for (Cand x : all) {
            if (out.size() >= n) break;
            if (!out.contains(x.label)) out.add(x.label);
        }
        return out;
    }

    private static java.util.List<Cand> calendarNext(Context c, int n, boolean senzaOpifex) {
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
                if (calName != null && calName.trim().equalsIgnoreCase("Opifex") && (senzaOpifex || !opifexCache(c).isEmpty())) continue;
                if (Polso.CALENDARIO.equals(calName)) continue; // lo scrive Satori per l'orologio: qui c'è già tutto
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

    static String opifexCache(Context c) { return sp(c).getString("opifexNext", ""); }

    /** Chiede a Opifex i prossimi impegni. Da chiamare fuori dal thread UI. true se è arrivato qualcosa. */
    static boolean refreshOpifex(Context c) { return eventOn(c) && scaricaOpifex(c); }

    static boolean scaricaOpifex(Context c) {
        String token = Integrations.opifexToken(c);
        if (token.isEmpty()) return false;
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
