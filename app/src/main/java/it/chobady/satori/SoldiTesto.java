package it.chobady.satori;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Trasforma il riassunto di Salvadanaio (satori_v1) in una frase da dire. Niente Android: si prova coi test. */
final class SoldiTesto {

    private SoldiTesto() { }

    static String euro(double v) {
        v = Math.round(v * 100) / 100.0;
        String t = Math.abs(v - Math.rint(v)) < 0.005 ? String.valueOf((long) Math.rint(v)) : String.format(Locale.ITALIAN, "%.2f", v);
        return t + " euro";
    }

    /** [cosa]: "speso", "oggi", "resta" o "giorno". */
    static String risposta(double speso, double disp, double resta, double alGiorno, double oggi, int giorni, long agg,
                           String cosa, long adesso) {
        String b;
        switch (cosa == null ? "speso" : cosa) {
            case "oggi":
                b = oggi > 0 ? "Oggi hai speso " + euro(oggi) + "." : "Oggi non hai ancora segnato spese.";
                break;
            case "giorno":
                b = resta <= 0 ? "Hai già finito il budget del periodo: sei sotto di " + euro(-resta) + "."
                        : "Puoi spendere circa " + euro(alGiorno) + " al giorno" + (giorni > 0 ? " per " + giorniTesto(giorni) : "") + "."
                        + (oggi > 0 ? " Oggi hai già speso " + euro(oggi) + "." : "");
                break;
            case "resta":
                b = resta < 0 ? "Hai sforato il budget di " + euro(-resta) + "."
                        : "Ti restano " + euro(resta) + (giorni > 0 ? " per " + giorniTesto(giorni) + ", circa " + euro(alGiorno) + " al giorno" : "") + ".";
                break;
            default:
                b = "In questo periodo hai speso " + euro(speso) + (disp > 0 ? " su " + euro(disp) : "") + "."
                        + (resta >= 0 ? " Ti restano " + euro(resta) + "." : " Hai sforato di " + euro(-resta) + ".");
        }
        if (agg > 0 && adesso - agg > 6 * 3600_000L) {
            b += " Sono i conti di quando hai aperto Salvadanaio l'ultima volta, " + new SimpleDateFormat("EEEE d MMMM 'alle' H:mm", Locale.ITALIAN).format(new Date(agg)) + ".";
        }
        return b;
    }

    private static String giorniTesto(int g) { return g == 1 ? "un giorno" : g + " giorni"; }
}
