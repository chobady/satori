package it.chobady.satori;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * Orari del sole calcolati sul telefono (algoritmo dell'Almanacco nautico, errore di un paio di minuti):
 * crepuscolo civile del mattino (inizia a far chiaro), alba, tramonto, fine del crepuscolo civile (diventa buio).
 * Niente Android: si prova coi test.
 */
final class Sole {

    private Sole() { }

    static final double ALBA = 90.833;  // il bordo del sole tocca l'orizzonte (con la rifrazione)
    static final double CIVILE = 96.0;  // sole 6° sotto l'orizzonte: fine del crepuscolo civile

    /** {inizio crepuscolo, alba, tramonto, fine crepuscolo} in minuti dalla mezzanotte locale; -1 se non c'è. */
    static int[] tempi(double lat, double lon, Calendar giorno) {
        return new int[]{
                minuti(lat, lon, giorno, CIVILE, true), minuti(lat, lon, giorno, ALBA, true),
                minuti(lat, lon, giorno, ALBA, false), minuti(lat, lon, giorno, CIVILE, false)};
    }

    static int minuti(double lat, double lon, Calendar giorno, double zenit, boolean sorge) {
        int n = giorno.get(Calendar.DAY_OF_YEAR);
        double lngHour = lon / 15.0;
        double t = n + ((sorge ? 6 : 18) - lngHour) / 24.0;
        double m = 0.9856 * t - 3.289;
        double l = norm360(m + 1.916 * sin(m) + 0.020 * sin(2 * m) + 282.634);
        double ra = norm360(Math.toDegrees(Math.atan(0.91764 * Math.tan(Math.toRadians(l)))));
        ra += Math.floor(l / 90) * 90 - Math.floor(ra / 90) * 90;
        ra /= 15.0;
        double sinDec = 0.39782 * sin(l);
        double cosDec = Math.cos(Math.asin(sinDec));
        double cosH = (cos(zenit) - sinDec * sin(lat)) / (cosDec * cos(lat));
        if (cosH > 1 || cosH < -1) return -1; // sole sempre sotto o sempre sopra
        double h = sorge ? 360 - Math.toDegrees(Math.acos(cosH)) : Math.toDegrees(Math.acos(cosH));
        h /= 15.0;
        double tt = h + ra - 0.06571 * t - 6.622;
        double ut = ((tt - lngHour) % 24 + 24) % 24;
        Calendar mezzogiorno = (Calendar) giorno.clone();
        mezzogiorno.set(Calendar.HOUR_OF_DAY, 12);
        TimeZone tz = giorno.getTimeZone();
        double locale = ut + tz.getOffset(mezzogiorno.getTimeInMillis()) / 3_600_000.0;
        locale = (locale % 24 + 24) % 24;
        return (int) Math.round(locale * 60) % 1440;
    }

    static String hhmm(int min) {
        if (min < 0) return "—";
        return String.format(java.util.Locale.ROOT, "%02d:%02d", min / 60, min % 60);
    }

    private static double sin(double deg) { return Math.sin(Math.toRadians(deg)); }

    private static double cos(double deg) { return Math.cos(Math.toRadians(deg)); }

    private static double norm360(double d) { return (d % 360 + 360) % 360; }
}
