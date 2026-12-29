package it.chobady.satori;

import android.Manifest;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.ContentProviderOperation;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Satori e l'orologio, passando da Gadgetbridge:
 *  - gli chiede di scaricare i dati dell'orologio quando accendi lo schermo;
 *  - gli passa il meteo, che l'orologio mostra nella sua schermata;
 *  - scrive conti alla rovescia e impegni di Opifex in un calendario "Satori" del telefono, che Gadgetbridge manda all'orologio.
 */
final class Polso {
    private Polso() { }

    private static final String[] PACCHETTI = {"nodomain.freeyourgadget.gadgetbridge",
            "nodomain.freeyourgadget.gadgetbridge.nightly", "nodomain.freeyourgadget.gadgetbridge.nightly_nopebble"};
    private static final String SINCRONIZZA = "nodomain.freeyourgadget.gadgetbridge.command.ACTIVITY_SYNC";
    private static final String METEO = "nodomain.freeyourgadget.gadgetbridge.ACTION_GENERIC_WEATHER";

    static final String CALENDARIO = "Satori";
    static final String[] PERMESSI = {Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR};
    private static final long OGNI_SYNC = 15 * 60_000L, OGNI_OPIFEX = 30 * 60_000L, OGNI_METEO = 30 * 60_000L;

    /** Quando ha fatto cosa: fuori dal backup. */
    private static SharedPreferences stato(Context c) { return c.getSharedPreferences("polso", Context.MODE_PRIVATE); }

    // ------------------------------------------------------------------ scelte

    /** Il pacchetto di Gadgetbridge installato, o null. */
    static String gadgetbridge(Context c) {
        for (String p : PACCHETTI) {
            try { c.getPackageManager().getPackageInfo(p, 0); return p; } catch (PackageManager.NameNotFoundException ignored) { }
        }
        return null;
    }

    static boolean sync(Context c) { return Prefs.sp(c).getBoolean("polsoSync", true); }
    static void setSync(Context c, boolean on) { Prefs.sp(c).edit().putBoolean("polsoSync", on).apply(); }

    static boolean meteo(Context c) { return Prefs.sp(c).getBoolean("polsoMeteo", true); }
    static void setMeteo(Context c, boolean on) { Prefs.sp(c).edit().putBoolean("polsoMeteo", on).apply(); programmaMeteo(c); }

    static boolean permesso(Context c) {
        for (String p : PERMESSI) if (c.checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return false;
        return true;
    }

    static boolean calendario(Context c) { return Prefs.sp(c).getBoolean("polsoCalendario", false) && permesso(c); }

    /** Acceso: scrive subito. Spento: toglie il calendario dal telefono. */
    static void setCalendario(Context c, boolean on) {
        Prefs.sp(c).edit().putBoolean("polsoCalendario", on).apply();
        Context app = c.getApplicationContext();
        new Thread(() -> { if (on) scrivi(app, true); else togli(app); }).start();
    }

    // ------------------------------------------------------------------ quando

    /** Schermo acceso: dati dell'orologio (ogni 15 minuti al massimo) e calendario, se qualcosa è cambiato. */
    static void schermoAcceso(Context c) {
        Context app = c.getApplicationContext();
        new Thread(() -> {
            try {
                if (sync(app)) sincronizza(app, false);
                if (calendario(app)) scrivi(app, false);
                aggiornaMeteo(app);
            } catch (Exception ignored) { }
        }).start();
    }

    /** Un conto alla rovescia aggiunto, cambiato o tolto. */
    static void contiCambiati(Context c) {
        if (!calendario(c)) return;
        Context app = c.getApplicationContext();
        new Thread(() -> scrivi(app, false)).start();
    }

    // ------------------------------------------------------------------ 1. sincronizzazione

    /** true se la richiesta è partita. Gadgetbridge la ascolta solo se è permesso nelle sue impostazioni (API intenti). */
    static synchronized boolean sincronizza(Context c, boolean subito) {
        String gb = gadgetbridge(c);
        long ora = System.currentTimeMillis(), ultima = stato(c).getLong("sync", 0);
        if (gb == null || !subito && ora - ultima >= 0 && ora - ultima < OGNI_SYNC) return false;
        stato(c).edit().putLong("sync", ora).apply();
        c.sendBroadcast(new Intent(SINCRONIZZA).setPackage(gb));
        return true;
    }

    // ------------------------------------------------------------------ 2. meteo

    /** L'ultimo meteo è partito da più di mezz'ora (o non è mai partito)? */
    static boolean meteoVecchio(Context c, long ora) {
        long ultimo = stato(c).getLong("meteo", 0);
        return ora < ultimo || ora - ultimo >= OGNI_METEO;
    }

    /** Quando è partito l'ultimo meteo, 0 se mai. */
    static long ultimoMeteo(Context c) { return stato(c).getLong("meteo", 0); }

    /** Manda all'orologio un meteo fresco anche se nessuno guarda il telefono. Fuori dal thread UI. */
    static synchronized void aggiornaMeteo(Context c) {
        if (gadgetbridge(c) == null || !meteo(c) || !Glance.weatherOn(c) || !meteoVecchio(c, System.currentTimeMillis())) return;
        if (Glance.weatherStale(c)) Glance.scaricaMeteo(c);
        mandaMeteo(c);
    }

    /** Ogni mezz'ora circa (decide Android), con la rete e anche a schermo spento. Senza Gadgetbridge non c'è nessun lavoro. */
    static void programmaMeteo(Context c) {
        try {
            JobScheduler js = c.getSystemService(JobScheduler.class);
            if (js == null) return;
            if (gadgetbridge(c) == null || !meteo(c)) { js.cancel(LAVORO); return; }
            if (js.getPendingJob(LAVORO) != null) return;
            js.schedule(new JobInfo.Builder(LAVORO, new ComponentName(c, MeteoJob.class))
                    .setPeriodic(OGNI_METEO).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
        } catch (Exception ignored) { }
    }

    private static final int LAVORO = 4201;

    /** Da chiamare fuori dal thread UI, dopo che Satori ha aggiornato il suo meteo. true se è partito. */
    static boolean mandaMeteo(Context c) {
        String gb = gadgetbridge(c);
        if (gb == null || !meteo(c) || !Glance.weatherOn(c)) return false;
        try {
            SharedPreferences g = Glance.sp(c);
            float lat = g.getFloat("lat", 0), lon = g.getFloat("lon", 0);
            JSONObject om = new JSONObject(Glance.get(String.format(Locale.US, "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                    + "&current=temperature_2m,weather_code,apparent_temperature,relative_humidity_2m,dew_point_2m,wind_speed_10m,wind_direction_10m,pressure_msl,cloud_cover"
                    + "&hourly=temperature_2m,weather_code,relative_humidity_2m,dew_point_2m,precipitation_probability,wind_speed_10m,wind_direction_10m,uv_index"
                    + "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset,uv_index_max,wind_speed_10m_max,wind_direction_10m_dominant"
                    + "&forecast_days=6&timeformat=unixtime&timezone=auto", lat, lon)));
            int cielo = Glance.cachedCode(c);
            if (cielo >= 0) om.getJSONObject("current").put("weather_code", cielo);
            JSONObject w = meteo(om, Glance.cachedWeek(c), Glance.cachedWeather(c), Glance.city(c), lat, lon, System.currentTimeMillis() / 1000);
            c.sendBroadcast(new Intent(METEO).setPackage(gb).putExtra("WeatherJson", w.toString()));
            stato(c).edit().putLong("meteo", System.currentTimeMillis()).apply();
            return true;
        } catch (Exception e) {
            return false; // niente rete: l'orologio tiene l'ultimo
        }
    }

    /**
     * Da Open-Meteo al formato di Gadgetbridge (gradi Kelvin, codici OpenWeatherMap, "forecasts" da domani in poi).
     * Temperature e cielo dei giorni, e la temperatura di adesso, sono quelli che mostra Satori (modello italiano), quando ci sono.
     */
    static JSONObject meteo(JSONObject om, JSONArray settimana, String riga, String citta, float lat, float lon, long adesso) throws Exception {
        JSONObject cur = om.getJSONObject("current"), d = om.getJSONObject("daily"), h = om.getJSONObject("hourly");
        JSONArray giorni = d.getJSONArray("time");
        JSONObject out = new JSONObject();
        JSONArray poi = new JSONArray();
        long fuso = om.optLong("utc_offset_seconds");
        for (int i = 0; i < giorni.length(); i++) {
            String data = Instant.ofEpochSecond(giorni.getLong(i) + fuso).atZone(ZoneOffset.UTC).toLocalDate().toString();
            JSONObject mio = null;
            for (int k = 0; k < settimana.length(); k++) if (data.equals(settimana.getJSONObject(k).optString("date"))) mio = settimana.getJSONObject(k);
            int max = kelvin(mio != null ? mio.getDouble("max") : num(d, "temperature_2m_max", i));
            int min = kelvin(mio != null ? mio.getDouble("min") : num(d, "temperature_2m_min", i));
            int codice = owm(mio != null ? mio.getInt("code") : (int) num(d, "weather_code", i));
            JSONObject g = i == 0 ? out : new JSONObject();
            g.put(i == 0 ? "todayMaxTemp" : "maxTemp", max).put(i == 0 ? "todayMinTemp" : "minTemp", min)
                    .put("precipProbability", (int) num(d, "precipitation_probability_max", i))
                    .put("uvIndex", num(d, "uv_index_max", i))
                    .put("sunRise", (int) num(d, "sunrise", i)).put("sunSet", (int) num(d, "sunset", i));
            if (i == 0) continue;
            g.put("conditionCode", codice).put("windSpeed", num(d, "wind_speed_10m_max", i))
                    .put("windDirection", (int) num(d, "wind_direction_10m_dominant", i)).put("humidity", umidita(h, giorni.getLong(i)));
            poi.put(g);
        }
        double t = cur.getDouble("temperature_2m");
        int gradi = riga.indexOf('°'); // "8° · poco nuvoloso · …": la stessa temperatura che si legge in Satori
        if (gradi > 0) try { t = Integer.parseInt(riga.substring(0, gradi).trim()); } catch (NumberFormatException ignored) { }
        int cod = cur.optInt("weather_code", -1);
        out.put("timestamp", (int) adesso).put("location", citta).put("currentTemp", kelvin(t))
                .put("currentCondition", Glance.describe(cod)).put("currentConditionCode", owm(cod))
                .put("currentHumidity", (int) cur.optDouble("relative_humidity_2m", 0))
                .put("feelsLikeTemp", kelvin(cur.optDouble("apparent_temperature", t)))
                .put("dewPoint", kelvin(cur.optDouble("dew_point_2m", t)))
                .put("windSpeed", cur.optDouble("wind_speed_10m", 0)).put("windDirection", (int) cur.optDouble("wind_direction_10m", 0))
                .put("pressure", cur.optDouble("pressure_msl", 0)).put("cloudCover", (int) cur.optDouble("cloud_cover", 0))
                .put("latitude", lat).put("longitude", lon).put("forecasts", poi);
        JSONArray ore = h.getJSONArray("time"), hh = new JSONArray();
        for (int i = 0; i < ore.length() && hh.length() < 24; i++) {
            if (ore.getLong(i) + 3600 <= adesso) continue; // da quella in corso in avanti
            hh.put(new JSONObject().put("timestamp", (int) ore.getLong(i)).put("temp", kelvin(num(h, "temperature_2m", i)))
                    .put("conditionCode", owm((int) num(h, "weather_code", i))).put("humidity", (int) num(h, "relative_humidity_2m", i))
                    .put("dewPoint", kelvin(num(h, "dew_point_2m", i))).put("precipProbability", (int) num(h, "precipitation_probability", i))
                    .put("windSpeed", num(h, "wind_speed_10m", i)).put("windDirection", (int) num(h, "wind_direction_10m", i))
                    .put("uvIndex", num(h, "uv_index", i)));
        }
        return out.put("hourly", hh);
    }

    private static double num(JSONObject o, String chiave, int i) {
        JSONArray a = o.optJSONArray(chiave);
        return a == null || i >= a.length() || a.isNull(i) ? 0 : a.optDouble(i, 0);
    }

    /** Umidità media delle 24 ore che cominciano a [da]. */
    private static int umidita(JSONObject h, long da) throws Exception {
        JSONArray ore = h.getJSONArray("time");
        double somma = 0;
        int n = 0;
        for (int i = 0; i < ore.length(); i++) if (ore.getLong(i) >= da && ore.getLong(i) < da + 86400) { somma += num(h, "relative_humidity_2m", i); n++; }
        return n == 0 ? 0 : (int) Math.round(somma / n);
    }

    /** Gadgetbridge toglie 273 tondi. */
    static int kelvin(double celsius) { return (int) Math.round(celsius) + 273; }

    /** Dai codici WMO (Open-Meteo) a quelli di OpenWeatherMap. */
    static int owm(int wmo) {
        switch (wmo) {
            case 0: return 800;
            case 1: return 801;
            case 2: return 802;
            case 3: return 804;
            case 45: case 48: return 741;
            case 51: return 300;
            case 53: return 301;
            case 55: return 302;
            case 56: case 57: case 66: case 67: return 511;
            case 61: return 500;
            case 63: return 501;
            case 65: return 502;
            case 71: case 77: return 600;
            case 73: return 601;
            case 75: return 602;
            case 80: return 520;
            case 81: return 521;
            case 82: return 522;
            case 85: return 620;
            case 86: return 622;
            case 95: return 211;
            case 96: return 201;
            case 99: return 202;
            default: return 3200; // sconosciuto
        }
    }

    // ------------------------------------------------------------------ 4. calendario

    /** Un evento da scrivere: per quelli di tutto il giorno i tempi sono mezzanotte UTC, come vuole Android. */
    static final class Evento {
        final String titolo;
        final long da, a;
        final boolean giornata;
        Evento(String titolo, long da, long a, boolean giornata) { this.titolo = titolo; this.da = da; this.a = a; this.giornata = giornata; }
        @Override public String toString() { return titolo + "|" + da + "|" + a + "|" + giornata; }
    }

    private static Evento evento(String titolo, LocalDate g, LocalTime ora, int minuti, ZoneId z) {
        if (ora == null) {
            long da = g.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
            return new Evento(titolo, da, da + 86_400_000L, true);
        }
        long da = g.atTime(ora).atZone(z).toInstant().toEpochMilli();
        return new Evento(titolo, da, da + minuti * 60_000L, false);
    }

    /**
     * Che cosa va nel calendario: oggi una riga sola con quanto manca ("Natale 7g · Londra 16g"), poi ogni conto nel suo giorno
     * (entro due mesi) e gli impegni di Opifex. Senza emoji: lo schermo dell'orologio non le ha tutte.
     */
    static List<Evento> eventi(List<Conto> conti, String opifex, LocalDate oggi, ZoneId z) {
        List<Evento> out = new ArrayList<>();
        StringBuilder riga = new StringBuilder();
        int n = 0;
        for (Conto c : conti) {
            long g = c.giorni(oggi);
            if (g < 0) continue;
            String nome = c.nome.isEmpty() ? "Conto alla rovescia" : c.nome;
            if (g > 0 && c.blocco && n < Conti.MAX_BLOCCO) { riga.append(n++ == 0 ? "" : " · ").append(nome).append(' ').append(g).append('g'); }
            if (g <= 60) out.add(evento(nome, c.prossima(oggi), c.ora < 0 ? null : LocalTime.of(c.ora, c.minuto), 60, z));
        }
        if (riga.length() > 0) out.add(0, evento(riga.toString(), oggi, null, 0, z));
        try {
            JSONArray l = opifex == null || opifex.isEmpty() ? null : new JSONObject(opifex).optJSONArray("next");
            for (int i = 0; l != null && i < l.length(); i++) {
                JSONObject o = l.getJSONObject(i);
                LocalDate g = LocalDate.parse(o.getString("date"));
                if (g.isBefore(oggi)) continue;
                String ora = o.isNull("time") ? "" : o.optString("time", "");
                out.add(evento(o.optString("title", "Impegno"), g, ora.isEmpty() ? null : LocalTime.parse(ora), 30, z));
            }
        } catch (Exception ignored) { } // una risposta strana di Opifex non deve fermare i conti
        return out;
    }

    private static Uri comeSync(Uri u) {
        return u.buildUpon().appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
                .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_NAME, CALENDARIO)
                .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL).build();
    }

    private static final String MIO = CalendarContract.Calendars.ACCOUNT_NAME + "=? AND " + CalendarContract.Calendars.ACCOUNT_TYPE + "=?";
    private static final String[] IO = {CALENDARIO, CalendarContract.ACCOUNT_TYPE_LOCAL};

    private static long idCalendario(Context c) {
        try (Cursor q = c.getContentResolver().query(CalendarContract.Calendars.CONTENT_URI, new String[]{CalendarContract.Calendars._ID}, MIO, IO, null)) {
            return q != null && q.moveToFirst() ? q.getLong(0) : -1;
        }
    }

    /** Opifex è già nel telefono con ICSx5? Allora Gadgetbridge lo manda da sé e qui non lo ripeto. */
    private static boolean opifexGiaNelTelefono(Context c) {
        try (Cursor q = c.getContentResolver().query(CalendarContract.Calendars.CONTENT_URI, new String[]{CalendarContract.Calendars.CALENDAR_DISPLAY_NAME}, null, null, null)) {
            while (q != null && q.moveToNext()) if ("Opifex".equalsIgnoreCase(String.valueOf(q.getString(0)).trim())) return true;
        }
        return false;
    }

    private static long crea(Context c) {
        ContentValues v = new ContentValues();
        v.put(CalendarContract.Calendars.ACCOUNT_NAME, CALENDARIO);
        v.put(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL);
        v.put(CalendarContract.Calendars.NAME, CALENDARIO);
        v.put(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, CALENDARIO);
        v.put(CalendarContract.Calendars.CALENDAR_COLOR, 0xFF9E9E9E);
        v.put(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL, CalendarContract.Calendars.CAL_ACCESS_OWNER);
        v.put(CalendarContract.Calendars.OWNER_ACCOUNT, CALENDARIO);
        v.put(CalendarContract.Calendars.VISIBLE, 1);
        v.put(CalendarContract.Calendars.SYNC_EVENTS, 1);
        Uri u = c.getContentResolver().insert(comeSync(CalendarContract.Calendars.CONTENT_URI), v);
        return u == null ? -1 : ContentUris.parseId(u);
    }

    /** Riscrive il calendario se qualcosa è cambiato. Mai sul thread principale. true se è a posto. */
    static synchronized boolean scrivi(Context c, boolean subito) {
        if (!calendario(c)) return false;
        try {
            String opifex = "";
            if (!Integrations.opifexToken(c).isEmpty() && !opifexGiaNelTelefono(c)) {
                long ora = System.currentTimeMillis();
                if (subito || Math.abs(ora - stato(c).getLong("opifex", 0)) > OGNI_OPIFEX) {
                    if (Glance.scaricaOpifex(c)) stato(c).edit().putLong("opifex", ora).apply();
                }
                opifex = Glance.opifexCache(c);
            }
            List<Evento> l = eventi(Conti.tutti(c), opifex, LocalDate.now(), ZoneId.systemDefault());
            long id = idCalendario(c);
            String firma = l.toString();
            if (id >= 0 && firma.equals(stato(c).getString("scritto", null))) return true;
            if (id < 0) id = crea(c);
            if (id < 0) return false;
            Uri uri = comeSync(CalendarContract.Events.CONTENT_URI);
            ArrayList<ContentProviderOperation> ops = new ArrayList<>();
            ops.add(ContentProviderOperation.newDelete(uri).withSelection(CalendarContract.Events.CALENDAR_ID + "=?", new String[]{String.valueOf(id)}).build());
            for (Evento e : l) {
                ops.add(ContentProviderOperation.newInsert(uri)
                        .withValue(CalendarContract.Events.CALENDAR_ID, id).withValue(CalendarContract.Events.TITLE, e.titolo)
                        .withValue(CalendarContract.Events.DTSTART, e.da).withValue(CalendarContract.Events.DTEND, e.a)
                        .withValue(CalendarContract.Events.ALL_DAY, e.giornata ? 1 : 0)
                        .withValue(CalendarContract.Events.EVENT_TIMEZONE, e.giornata ? "UTC" : ZoneId.systemDefault().getId())
                        .withValue(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_FREE).build());
            }
            c.getContentResolver().applyBatch(CalendarContract.AUTHORITY, ops);
            stato(c).edit().putString("scritto", firma).apply();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static synchronized void togli(Context c) {
        stato(c).edit().remove("scritto").apply();
        if (!permesso(c)) return;
        try { c.getContentResolver().delete(comeSync(CalendarContract.Calendars.CONTENT_URI), MIO, IO); } catch (Exception ignored) { }
    }
}
