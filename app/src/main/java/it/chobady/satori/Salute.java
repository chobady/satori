package it.chobady.satori;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;

/**
 * Passi, distanza, calorie attive e minuti di allenamento di oggi, letti da Connessione Salute (l'archivio di Android 14 e successivi,
 * dove li scrive per esempio Gadgetbridge). Restano sul telefono: Satori li legge soltanto e non li mette nel backup.
 */
final class Salute {
    private Salute() { }

    static final int PASSI = 0, DISTANZA = 1, CALORIE = 2, ALLENAMENTO = 3;
    static final String[] NOMI = {"Passi", "Distanza", "Calorie attive", "Allenamento"};
    /** Unità degli obiettivi, come li scrive l'utente. */
    static final String[] UNITA = {"passi", "km", "kcal", "minuti"};
    private static final float[] OBIETTIVI = {10_000, 8, 400, 30};
    private static final int[] COLORI = {0xFF3D8BFD, 0xFF2ECC71, 0xFFFF9F43, 0xFFA66BFF};
    static final String[] PERMESSI = {"android.permission.health.READ_STEPS", "android.permission.health.READ_DISTANCE",
            "android.permission.health.READ_ACTIVE_CALORIES_BURNED", "android.permission.health.READ_EXERCISE"};

    private static final long OGNI = 50_000;
    private static volatile long ultima;

    // ------------------------------------------------------------------ scelte

    static boolean attivo(Context c) { return Prefs.sp(c).getBoolean("anello", false); }

    static void setAttivo(Context c, boolean on) { Prefs.sp(c).edit().putBoolean("anello", on).apply(); }

    static boolean numeri(Context c) { return Prefs.sp(c).getBoolean("anelloNumeri", true); }

    static void setNumeri(Context c, boolean on) { Prefs.sp(c).edit().putBoolean("anelloNumeri", on).apply(); }

    /** La quarta linea nella 1.36 era il sonno: chiave diversa, così ore e minuti non si confondono. */
    private static String chiave(int i) { return i == ALLENAMENTO ? "3m" : String.valueOf(i); }

    static float obiettivo(Context c, int i) { return Prefs.sp(c).getFloat("anelloObiettivo" + chiave(i), OBIETTIVI[i]); }

    static void setObiettivo(Context c, int i, float v) { Prefs.sp(c).edit().putFloat("anelloObiettivo" + chiave(i), v).apply(); }

    static int colore(Context c, int i) { return Prefs.sp(c).getInt("anelloColore" + i, COLORI[i]); }

    static void setColore(Context c, int i, int v) { Prefs.sp(c).edit().putInt("anelloColore" + i, v | 0xFF000000).apply(); }

    // ------------------------------------------------------------------ permessi

    static boolean prova; // solo per i test: l'archivio di Android lì non c'è

    static boolean disponibile(Context c) {
        return prova || Build.VERSION.SDK_INT >= 34 && c.getSystemService("healthconnect") != null;
    }

    /** Quanti dei quattro permessi ci sono. */
    static int permessi(Context c) {
        int n = 0;
        for (String p : PERMESSI) if (ha(c, p)) n++;
        return n;
    }

    private static boolean ha(Context c, String p) { return c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }

    // ------------------------------------------------------------------ dati

    private static SharedPreferences dati(Context c) { return c.getSharedPreferences("salute", Context.MODE_PRIVATE); }

    /** Il valore di oggi nell'unità dell'obiettivo (passi, km, kcal, minuti), o -1 se non c'è. */
    static float valore(Context c, int i) {
        SharedPreferences p = dati(c);
        if (!LocalDate.now().toString().equals(p.getString("giorno", ""))) return -1;
        return p.getFloat("v" + chiave(i), -1);
    }

    static float parte(float valore, float obiettivo) {
        if (valore <= 0 || obiettivo <= 0) return 0;
        return Math.min(1f, valore / obiettivo);
    }

    /** "6.240", "4,8 km", "310 kcal", "42 min", "1h 12m". */
    static String scrivi(int i, float v) {
        if (v < 0) return "–";
        switch (i) {
            case PASSI: return String.format(Locale.ITALIAN, "%,d", Math.round(v));
            case DISTANZA: return String.format(Locale.ITALIAN, "%.1f km", v);
            case CALORIE: return Math.round(v) + " kcal";
            default:
                int m = Math.round(v);
                return m < 60 ? m + " min" : m / 60 + "h" + (m % 60 == 0 ? "" : " " + m % 60 + "m");
        }
    }

    /** Un obiettivo scritto a mano ("7,5", "10.000"); 0 se non è un numero valido. */
    static float leggi(int i, String s) {
        String t = s == null ? "" : s.trim().replace(" ", "");
        // nei passi il punto separa le migliaia, negli altri separa i decimali
        t = i == PASSI ? t.replace(".", "").replace(",", "") : t.replace(',', '.');
        try {
            float v = Float.parseFloat(t);
            return v > 0 && v < 1_000_000 ? v : 0;
        } catch (NumberFormatException e) { return 0; }
    }

    /** La prossima volta rilegge senza aspettare il minuto. */
    static void rileggi() { ultima = 0; }

    /** Rilegge i dati (al massimo una volta al minuto) e poi chiama [poi] sul thread principale se è cambiato qualcosa. */
    static void aggiorna(Activity a, Runnable poi) {
        if (prova || !attivo(a) || !disponibile(a) || permessi(a) == 0) return;
        long ora = System.currentTimeMillis();
        if (ora - ultima < OGNI) return;
        ultima = ora;
        try { Lettore.leggi(a, poi); } catch (Throwable ignored) { } // un archivio diverso da come lo aspettiamo non deve toccare il blocco
    }

    private static synchronized void salva(Context c, int i, float v) {
        SharedPreferences p = dati(c);
        String oggi = LocalDate.now().toString();
        SharedPreferences.Editor e = p.edit();
        if (!oggi.equals(p.getString("giorno", ""))) e.clear().putString("giorno", oggi);
        e.putFloat("v" + chiave(i), v).commit();
    }

    static void provaDati(Context c, float... v) { for (int i = 0; i < v.length; i++) salva(c, i, v[i]); }

    // ------------------------------------------------------------------ passeggiate

    /**
     * I minuti di camminata riconosciuti dai passi (uno per minuto dalla mezzanotte), anche senza avviare niente sull'orologio:
     * almeno 10 minuti di seguito, con soste fino a 4 minuti (il cane che annusa) e almeno metà del tempo in movimento.
     */
    static boolean[] camminate(int[] passi) {
        int[] p = passi.clone();
        // l'orologio a volte segna in un minuto solo i passi di parecchi minuti: li distribuisco su quelli vuoti prima
        for (int i = 0; i < p.length; i++) {
            if (p[i] <= 220) continue;
            int n = 1, voluti = (p[i] + 99) / 100;
            while (n < voluti && i - n >= 0 && p[i - n] == 0) n++;
            int quota = p[i] / n;
            for (int k = 0; k < n; k++) p[i - k] = quota;
        }
        boolean[] out = new boolean[p.length];
        int inizio = -1, ultimo = -1, mossi = 0;
        for (int i = 0; i <= p.length; i++) {
            boolean muove = i < p.length && p[i] >= 50;
            if (inizio >= 0 && (i == p.length || i - ultimo > 5)) {
                int lungo = ultimo - inizio + 1;
                if (lungo >= 10 && mossi * 2 >= lungo) java.util.Arrays.fill(out, inizio, ultimo + 1, true);
                inizio = -1;
                mossi = 0;
            }
            if (!muove) continue;
            if (inizio < 0) inizio = i;
            ultimo = i;
            mossi++;
        }
        return out;
    }

    static int conta(boolean[] m) { int n = 0; for (boolean b : m) if (b) n++; return n; }

    /** Le classi di Android 14 stanno qui dentro, così sui telefoni più vecchi non vengono mai caricate. */
    @android.annotation.TargetApi(34)
    private static final class Lettore {
        static void leggi(Activity a, Runnable poi) {
            Instant ora = Instant.now();
            ZoneId z = ZoneId.systemDefault();
            Instant inizio = LocalDate.now().atStartOfDay(z).toInstant();
            if (!ora.isAfter(inizio)) return;
            chiedi(a, PASSI, android.health.connect.datatypes.StepsRecord.STEPS_COUNT_TOTAL, inizio, ora, v -> v, poi);
            chiedi(a, DISTANZA, android.health.connect.datatypes.DistanceRecord.DISTANCE_TOTAL, inizio, ora, v -> v.getInMeters() / 1000, poi);
            chiedi(a, CALORIE, android.health.connect.datatypes.ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL, inizio, ora, v -> v.getInCalories() / 1000, poi);
            allenamento(a, inizio, ora, poi);
        }

        /** Le passeggiate riconosciute dai passi più gli allenamenti avviati sull'orologio, senza contare due volte lo stesso minuto. */
        private static void allenamento(Activity a, Instant inizio, Instant ora, Runnable poi) {
            Context app = a.getApplicationContext();
            android.health.connect.TimeInstantRangeFilter oggi = new android.health.connect.TimeInstantRangeFilter.Builder().setStartTime(inizio).setEndTime(ora).build();
            int quanti = (int) Math.min(1500, java.time.Duration.between(inizio, ora).toMinutes() + 1);
            if (!ha(a, PERMESSI[PASSI])) { sessioni(a, app, oggi, inizio, new boolean[quanti], poi); return; }
            android.health.connect.datatypes.AggregationType<Long> tipo = android.health.connect.datatypes.StepsRecord.STEPS_COUNT_TOTAL;
            a.getSystemService(android.health.connect.HealthConnectManager.class).aggregateGroupByDuration(
                    new android.health.connect.AggregateRecordsRequest.Builder<Long>(oggi).addAggregationType(tipo).build(),
                    java.time.Duration.ofMinutes(1), Runnable::run,
                    new android.os.OutcomeReceiver<java.util.List<android.health.connect.AggregateRecordsGroupedByDurationResponse<Long>>, android.health.connect.HealthConnectException>() {
                        @Override public void onResult(java.util.List<android.health.connect.AggregateRecordsGroupedByDurationResponse<Long>> l) {
                            int[] passi = new int[quanti];
                            for (android.health.connect.AggregateRecordsGroupedByDurationResponse<Long> r : l) {
                                Long v = r.get(tipo);
                                long i = java.time.Duration.between(inizio, r.getStartTime()).toMinutes();
                                if (v != null && i >= 0 && i < quanti) passi[(int) i] += v.intValue();
                            }
                            sessioni(a, app, oggi, inizio, camminate(passi), poi);
                        }
                        @Override public void onError(android.health.connect.HealthConnectException e) {
                            sessioni(a, app, oggi, inizio, new boolean[quanti], poi);
                        }
                    });
        }

        private static void sessioni(Activity a, Context app, android.health.connect.TimeInstantRangeFilter oggi, Instant inizio, boolean[] minuti, Runnable poi) {
            if (!ha(app, PERMESSI[ALLENAMENTO])) { nuovo(a, app, ALLENAMENTO, conta(minuti), poi); return; }
            app.getSystemService(android.health.connect.HealthConnectManager.class).readRecords(
                    new android.health.connect.ReadRecordsRequestUsingFilters.Builder<>(android.health.connect.datatypes.ExerciseSessionRecord.class)
                            .setTimeRangeFilter(oggi).build(), Runnable::run,
                    new android.os.OutcomeReceiver<android.health.connect.ReadRecordsResponse<android.health.connect.datatypes.ExerciseSessionRecord>, android.health.connect.HealthConnectException>() {
                        @Override public void onResult(android.health.connect.ReadRecordsResponse<android.health.connect.datatypes.ExerciseSessionRecord> r) {
                            for (android.health.connect.datatypes.ExerciseSessionRecord e : r.getRecords()) {
                                long da = Math.max(0, java.time.Duration.between(inizio, e.getStartTime()).toMinutes());
                                long al = Math.min(minuti.length, java.time.Duration.between(inizio, e.getEndTime()).toMinutes());
                                for (long i = da; i < al; i++) minuti[(int) i] = true;
                            }
                            nuovo(a, app, ALLENAMENTO, conta(minuti), poi);
                        }
                        @Override public void onError(android.health.connect.HealthConnectException e) { nuovo(a, app, ALLENAMENTO, conta(minuti), poi); }
                    });
        }

        private static void nuovo(Activity a, Context app, int i, float n, Runnable poi) {
            if (n == valore(app, i)) return;
            salva(app, i, n);
            a.runOnUiThread(() -> { if (!a.isDestroyed()) poi.run(); });
        }

        interface InNumero<T> { double da(T v); }

        private static <T> void chiedi(Activity a, int i, android.health.connect.datatypes.AggregationType<T> tipo,
                                       Instant da, Instant al, InNumero<T> conv, Runnable poi) {
            if (!ha(a, PERMESSI[i])) return;
            Context app = a.getApplicationContext();
            android.health.connect.HealthConnectManager m = a.getSystemService(android.health.connect.HealthConnectManager.class);
            m.aggregate(new android.health.connect.AggregateRecordsRequest.Builder<T>(
                            new android.health.connect.TimeInstantRangeFilter.Builder().setStartTime(da).setEndTime(al).build())
                            .addAggregationType(tipo).build(),
                    Runnable::run,
                    new android.os.OutcomeReceiver<android.health.connect.AggregateRecordsResponse<T>, android.health.connect.HealthConnectException>() {
                        @Override public void onResult(android.health.connect.AggregateRecordsResponse<T> r) {
                            T v = r.get(tipo);
                            nuovo(a, app, i, v == null ? -1 : (float) conv.da(v), poi);
                        }
                        @Override public void onError(android.health.connect.HealthConnectException e) { }
                    });
        }
    }
}
