package it.chobady.satori;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** I blocchi orari delle notifiche a ondate: solo conti sull'orologio, niente Android (così si prova con i test). */
final class OndateOre {

    private OndateOre() { }

    /** "780-810,1380-60" → {inizio, fine} in minuti; se la fine viene prima dell'inizio, il blocco passa la mezzanotte. */
    static List<int[]> leggi(String s) {
        List<int[]> out = new ArrayList<>();
        if (s == null) return out;
        for (String p : s.split(",")) {
            String[] x = p.trim().split("-");
            if (x.length != 2) continue;
            try {
                int a = Integer.parseInt(x[0]), b = Integer.parseInt(x[1]);
                if (a >= 0 && a < 1440 && b >= 0 && b < 1440 && a != b) out.add(new int[]{a, b});
            } catch (NumberFormatException ignored) { }
        }
        Collections.sort(out, (u, v) -> u[0] != v[0] ? Integer.compare(u[0], v[0]) : Integer.compare(u[1], v[1]));
        return out;
    }

    static String scrivi(List<int[]> l) {
        StringBuilder b = new StringBuilder();
        for (int[] x : l) b.append(b.length() == 0 ? "" : ",").append(x[0]).append('-').append(x[1]);
        return b.toString();
    }

    static String ora(int min) { return String.format(java.util.Locale.ROOT, "%02d:%02d", min / 60, min % 60); }

    private static long ms(LocalDate g, int min, ZonedDateTime z) {
        return g.atTime(min / 60, min % 60).atZone(z.getZone()).toInstant().toEpochMilli();
    }

    /** Tutti i blocchi intorno ad adesso, come {inizio, fine} in millisecondi. */
    private static List<long[]> intorno(List<int[]> l, ZonedDateTime ora) {
        List<long[]> out = new ArrayList<>();
        for (int g = -2; g <= 2; g++) {
            LocalDate d = ora.toLocalDate().plusDays(g);
            for (int[] x : l) out.add(new long[]{ms(d, x[0], ora), ms(x[1] < x[0] ? d.plusDays(1) : d, x[1], ora)});
        }
        return out;
    }

    static boolean dentro(List<int[]> l, ZonedDateTime ora) {
        long t = ora.toInstant().toEpochMilli();
        for (long[] x : intorno(l, ora)) if (t >= x[0] && t < x[1]) return true;
        return false;
    }

    /** Quando è finito l'ultimo blocco: quello che è arrivato dopo aspetta il prossimo. */
    static long ultimaFine(List<int[]> l, ZonedDateTime ora) {
        long t = ora.toInstant().toEpochMilli(), m = 0;
        for (long[] x : intorno(l, ora)) if (x[1] <= t) m = Math.max(m, x[1]);
        return m;
    }

    /** Il prossimo inizio, 0 se non ci sono blocchi. */
    static long prossimoInizio(List<int[]> l, ZonedDateTime ora) {
        long t = ora.toInstant().toEpochMilli(), m = Long.MAX_VALUE;
        for (long[] x : intorno(l, ora)) if (x[0] > t) m = Math.min(m, x[0]);
        return m == Long.MAX_VALUE ? 0 : m;
    }

    /** Il prossimo momento in cui cambia qualcosa (un inizio o una fine), 0 se non ci sono blocchi. */
    static long prossimoConfine(List<int[]> l, ZonedDateTime ora) {
        long t = ora.toInstant().toEpochMilli(), m = Long.MAX_VALUE;
        for (long[] x : intorno(l, ora)) for (long y : x) if (y > t) m = Math.min(m, y);
        return m == Long.MAX_VALUE ? 0 : m;
    }

    /** Nome da confrontare: senza maiuscole, spazi doppi, caratteri invisibili e "(3 messaggi)" in coda. */
    static String nome(String s) {
        if (s == null) return "";
        return s.replaceAll("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2069\\uFEFF]", "")
                .replaceAll("\\s*\\(\\d+[^)]*\\)\\s*$", "")
                .replaceAll("\\s+", " ").trim().toLowerCase(java.util.Locale.ROOT);
    }
}
