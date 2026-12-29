package it.chobady.satori;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class PolsoTest {
    private static final LocalDate OGGI = LocalDate.of(2026, 12, 29);
    private static final ZoneId ROMA = ZoneId.of("Europe/Rome");

    @Test public void contiEImpegni() {
        Conto a = new Conto("a", "🎆", "Capodanno", LocalDate.of(2027, 1, 1), true, true, OGGI);
        Conto b = new Conto("b", "✈️", "Londra", LocalDate.of(2027, 1, 14), false, true, OGGI);
        b.ora = 7; b.minuto = 30;
        Conto lontano = new Conto("c", "☀️", "Ferragosto", LocalDate.of(2027, 8, 15), true, false, OGGI);
        List<Polso.Evento> l = Polso.eventi(Arrays.asList(a, b, lontano),
                "{\"next\":[{\"title\":\"Dentista\",\"date\":\"2026-12-30\",\"time\":\"15:30\"},{\"title\":\"Bollette\",\"date\":\"2026-12-31\",\"time\":null},{\"title\":\"Vecchio\",\"date\":\"2026-12-20\",\"time\":null}]}", OGGI, ROMA);
        assertEquals(5, l.size());
        assertEquals("Capodanno 3g · Londra 16g", l.get(0).titolo);
        assertTrue(l.get(0).giornata);
        assertEquals(java.time.Instant.parse("2026-12-29T00:00:00Z").toEpochMilli(), l.get(0).da);
        assertEquals(java.time.Instant.parse("2027-01-14T06:30:00Z").toEpochMilli(), l.get(2).da);
        assertEquals("Dentista", l.get(3).titolo);
        assertEquals(java.time.Instant.parse("2026-12-30T14:30:00Z").toEpochMilli(), l.get(3).da);
        assertEquals(java.time.Instant.parse("2026-12-30T15:00:00Z").toEpochMilli(), l.get(3).a);
        assertTrue(l.get(4).giornata);
        assertEquals(1, Polso.eventi(Arrays.asList(new Conto("d", "🎂", "Festa", OGGI, false, true, OGGI)), "rotto", OGGI, ROMA).size());
    }

    @Test public void meteoPerGadgetbridge() throws Exception {
        long mezzanotte = OGGI.atStartOfDay(ROMA).toEpochSecond(), adesso = mezzanotte + 9 * 3600 + 600;
        JSONArray ore = new JSONArray(), t = new JSONArray(), cod = new JSONArray(), um = new JSONArray();
        for (int i = 0; i < 72; i++) { ore.put(mezzanotte + i * 3600L); t.put(i / 10.0); cod.put(61); um.put(80); }
        JSONObject om = new JSONObject().put("utc_offset_seconds", 3600)
                .put("current", new JSONObject().put("temperature_2m", 6.6).put("weather_code", 3).put("relative_humidity_2m", 81))
                .put("hourly", new JSONObject().put("time", ore).put("temperature_2m", t).put("weather_code", cod).put("relative_humidity_2m", um))
                .put("daily", new JSONObject().put("time", new JSONArray(Arrays.asList(mezzanotte, mezzanotte + 86400, mezzanotte + 2 * 86400)))
                        .put("temperature_2m_max", new JSONArray(Arrays.asList(12, 9, 8))).put("temperature_2m_min", new JSONArray(Arrays.asList(2, 1, -3)))
                        .put("weather_code", new JSONArray(Arrays.asList(3, 0, 71))).put("sunrise", new JSONArray(Arrays.asList(mezzanotte + 27000))));
        JSONArray mia = new JSONArray("[{\"date\":\"2026-12-29\",\"code\":2,\"max\":11,\"min\":3},{\"date\":\"2026-12-30\",\"code\":61,\"max\":10,\"min\":4}]");
        // Gadgetbridge rilegge il testo e vuole interi veri
        JSONObject w = new JSONObject(Polso.meteo(om, mia, "8° · nuvoloso · ↑11° ↓3°", "Milano", 45.46f, 9.19f, adesso).toString());
        assertTrue(w.get("timestamp") instanceof Integer && w.get("sunRise") instanceof Integer);
        assertEquals(281, w.getInt("currentTemp"));
        assertEquals(284, w.getInt("todayMaxTemp"));
        assertEquals(276, w.getInt("todayMinTemp"));
        assertEquals(804, w.getInt("currentConditionCode"));
        assertEquals("nuvoloso", w.getString("currentCondition"));
        assertEquals(2, w.getJSONArray("forecasts").length());
        assertEquals(500, w.getJSONArray("forecasts").getJSONObject(0).getInt("conditionCode"));
        assertEquals(283, w.getJSONArray("forecasts").getJSONObject(0).getInt("maxTemp"));
        assertEquals(270, w.getJSONArray("forecasts").getJSONObject(1).getInt("minTemp"));
        assertEquals(80, w.getJSONArray("forecasts").getJSONObject(1).getInt("humidity") + 0);
        assertEquals(24, w.getJSONArray("hourly").length());
        assertEquals(mezzanotte + 9 * 3600, w.getJSONArray("hourly").getJSONObject(0).getLong("timestamp"));
    }

    @Test public void chiedeISuoiDatiOgniTanto() {
        Context c = RuntimeEnvironment.getApplication();
        assertFalse(Polso.sincronizza(c, true)); // Gadgetbridge non c'è
        PackageInfo p = new PackageInfo();
        p.packageName = "nodomain.freeyourgadget.gadgetbridge";
        Shadows.shadowOf(c.getPackageManager()).installPackage(p);
        assertTrue(Polso.sincronizza(c, false));
        assertFalse(Polso.sincronizza(c, false)); // appena fatto
        assertTrue(Polso.sincronizza(c, true));
        List<Intent> l = Shadows.shadowOf((android.app.Application) c).getBroadcastIntents();
        assertEquals(2, l.size());
        assertEquals("nodomain.freeyourgadget.gadgetbridge.command.ACTIVITY_SYNC", l.get(0).getAction());
        assertEquals("nodomain.freeyourgadget.gadgetbridge", l.get(0).getPackage());
    }

    @Test public void meteoOgniMezzOraAncheInTasca() {
        Context c = RuntimeEnvironment.getApplication();
        android.app.job.JobScheduler js = c.getSystemService(android.app.job.JobScheduler.class);
        Polso.programmaMeteo(c);
        assertEquals(0, js.getAllPendingJobs().size()); // senza Gadgetbridge niente lavoro
        PackageInfo p = new PackageInfo();
        p.packageName = "nodomain.freeyourgadget.gadgetbridge";
        Shadows.shadowOf(c.getPackageManager()).installPackage(p);
        Polso.programmaMeteo(c);
        Polso.programmaMeteo(c);
        assertEquals(1, js.getAllPendingJobs().size());
        assertTrue(js.getAllPendingJobs().get(0).isPeriodic());
        Polso.setMeteo(c, false);
        assertEquals(0, js.getAllPendingJobs().size());
        long ora = 1_000_000_000L;
        assertTrue(Polso.meteoVecchio(c, ora)); // mai mandato
        c.getSharedPreferences("polso", 0).edit().putLong("meteo", ora - 10 * 60_000L).commit();
        assertFalse(Polso.meteoVecchio(c, ora));
        assertTrue(Polso.meteoVecchio(c, ora + 20 * 60_000L));
    }
}
