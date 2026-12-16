package it.chobady.satori;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Conversioni di unità (sul telefono) e di valute (tassi BCE da Frankfurter, calcolati in VoceActivity).
 * Capisce italiano e inglese: "quanti dollari sono 50 euro", "10 miglia in chilometri", "convert 5 pounds to kilos".
 */
final class Conversioni {

    private Conversioni() { }

    static final String VAL = "valuta", LUN = "lunghezza", MAS = "peso", VOL = "volume", TEMP = "temperatura", VEL = "velocità";

    static final class Unita {
        final String codice, categoria, nome, plurale;
        final double fattore; // verso l'unità base della categoria
        Unita(String codice, String categoria, double fattore, String nome, String plurale) {
            this.codice = codice; this.categoria = categoria; this.fattore = fattore; this.nome = nome; this.plurale = plurale;
        }
    }

    private static final Map<String, Unita> PAROLE = new LinkedHashMap<>();
    private static final Map<String, Unita> CODICI = new LinkedHashMap<>();

    private static void u(String codice, String cat, double f, String nome, String plurale, String... parole) {
        Unita x = new Unita(codice, cat, f, nome, plurale);
        CODICI.put(codice, x);
        for (String p : parole) PAROLE.put(p, x);
    }

    static {
        // lunghezze (base: metro)
        u("m", LUN, 1, "metro", "metri", "metro", "metri", "meter", "meters", "metre", "metres");
        u("km", LUN, 1000, "chilometro", "chilometri", "chilometro", "chilometri", "kilometro", "kilometri", "km", "kilometer", "kilometers", "kilometre", "kilometres");
        u("cm", LUN, 0.01, "centimetro", "centimetri", "centimetro", "centimetri", "cm", "centimeter", "centimeters", "centimetre", "centimetres");
        u("mm", LUN, 0.001, "millimetro", "millimetri", "millimetro", "millimetri", "mm", "millimeter", "millimeters");
        u("mi", LUN, 1609.344, "miglio", "miglia", "miglio", "miglia", "mile", "miles");
        u("ft", LUN, 0.3048, "piede", "piedi", "piede", "piedi", "foot", "feet", "ft");
        u("in", LUN, 0.0254, "pollice", "pollici", "pollice", "pollici", "inch", "inches");
        u("yd", LUN, 0.9144, "iarda", "iarde", "iarda", "iarde", "yard", "yards");
        // pesi (base: grammo)
        u("g", MAS, 1, "grammo", "grammi", "grammo", "grammi", "gram", "grams", "gramme", "grammes");
        u("kg", MAS, 1000, "chilo", "chili", "chilo", "chili", "chilogrammo", "chilogrammi", "kg", "kilo", "kilos", "kilogram", "kilograms", "chilogramma");
        u("hg", MAS, 100, "etto", "etti", "etto", "etti");
        u("mg", MAS, 0.001, "milligrammo", "milligrammi", "milligrammo", "milligrammi", "mg", "milligram", "milligrams");
        u("lb", MAS, 453.59237, "libbra", "libbre", "libbra", "libbre", "lb", "lbs", "pound", "pounds");
        u("oz", MAS, 28.349523, "oncia", "once", "oncia", "once", "ounce", "ounces", "oz");
        u("t", MAS, 1e6, "tonnellata", "tonnellate", "tonnellata", "tonnellate", "ton", "tons", "tonne", "tonnes");
        // volumi (base: litro)
        u("l", VOL, 1, "litro", "litri", "litro", "litri", "liter", "liters", "litre", "litres");
        u("ml", VOL, 0.001, "millilitro", "millilitri", "millilitro", "millilitri", "ml", "milliliter", "milliliters", "millilitre", "millilitres");
        u("cl", VOL, 0.01, "centilitro", "centilitri", "centilitro", "centilitri", "cl", "centiliter", "centiliters");
        u("dl", VOL, 0.1, "decilitro", "decilitri", "decilitro", "decilitri", "dl");
        u("gal", VOL, 3.785411784, "gallone", "galloni", "gallone", "galloni", "gallon", "gallons");
        u("cup", VOL, 0.2365882, "tazza", "tazze", "tazza", "tazze", "cup", "cups");
        u("pt", VOL, 0.4731765, "pinta", "pinte", "pinta", "pinte", "pint", "pints");
        u("tbsp", VOL, 0.0147868, "cucchiaio", "cucchiai", "cucchiaio", "cucchiai", "tablespoon", "tablespoons");
        u("tsp", VOL, 0.0049289, "cucchiaino", "cucchiaini", "cucchiaino", "cucchiaini", "teaspoon", "teaspoons");
        // velocità (base: km/h)
        u("kmh", VEL, 1, "chilometro orario", "chilometri orari", "chilometri orari", "chilometri all ora", "chilometri l ora", "km h",
                "kmh", "km all ora", "kilometers per hour", "kilometres per hour", "km per hour");
        u("mph", VEL, 1.609344, "miglio orario", "miglia orarie", "miglia orarie", "miglia all ora", "miglia l ora", "mph", "miles per hour", "miles an hour");
        u("kn", VEL, 1.852, "nodo", "nodi", "nodo", "nodi", "knot", "knots");
        u("ms", VEL, 3.6, "metro al secondo", "metri al secondo", "metri al secondo", "meters per second", "metres per second");
        // temperature (gestite a parte)
        u("C", TEMP, 1, "grado", "gradi", "gradi celsius", "gradi centigradi", "celsius", "centigradi", "gradi", "degrees celsius", "degrees", "centigrade");
        u("F", TEMP, 1, "grado Fahrenheit", "gradi Fahrenheit", "gradi fahrenheit", "fahrenheit", "degrees fahrenheit");
        u("K", TEMP, 1, "kelvin", "kelvin", "kelvin", "kelvins");
        // valute (codici ISO; i tassi arrivano da Frankfurter)
        u("EUR", VAL, 1, "euro", "euro", "euro", "euros", "eur");
        u("USD", VAL, 1, "dollaro", "dollari", "dollaro", "dollari", "dollari americani", "dollaro americano", "dollar", "dollars", "us dollars", "usd", "bucks");
        u("GBP", VAL, 1, "sterlina", "sterline", "sterlina", "sterline", "sterline inglesi", "pounds sterling", "pound sterling", "british pounds", "gbp", "quid");
        u("CHF", VAL, 1, "franco svizzero", "franchi svizzeri", "franco svizzero", "franchi svizzeri", "swiss francs", "swiss franc", "francs", "chf");
        u("JPY", VAL, 1, "yen", "yen", "yen", "jpy");
        u("CNY", VAL, 1, "yuan", "yuan", "yuan", "renminbi", "cny");
        u("CAD", VAL, 1, "dollaro canadese", "dollari canadesi", "dollari canadesi", "dollaro canadese", "canadian dollars", "canadian dollar", "cad");
        u("AUD", VAL, 1, "dollaro australiano", "dollari australiani", "dollari australiani", "dollaro australiano", "australian dollars", "australian dollar", "aud");
        u("PLN", VAL, 1, "zloty", "zloty", "zloty", "zloti", "pln");
        u("SEK", VAL, 1, "corona svedese", "corone svedesi", "corone svedesi", "corona svedese", "swedish krona", "swedish kronor", "sek");
        u("NOK", VAL, 1, "corona norvegese", "corone norvegesi", "corone norvegesi", "corona norvegese", "norwegian krone", "nok");
        u("DKK", VAL, 1, "corona danese", "corone danesi", "corone danesi", "corona danese", "danish krone", "dkk");
        u("CZK", VAL, 1, "corona ceca", "corone ceche", "corone ceche", "corona ceca", "czech koruna", "czk");
        u("HUF", VAL, 1, "fiorino", "fiorini", "fiorini", "fiorino", "fiorini ungheresi", "forint", "huf");
        u("INR", VAL, 1, "rupia", "rupie", "rupie", "rupia", "rupee", "rupees", "inr");
        u("BRL", VAL, 1, "real", "real", "real brasiliani", "reais", "brazilian real", "brl");
        u("KRW", VAL, 1, "won", "won", "won coreani", "korean won", "krw");
        u("MXN", VAL, 1, "peso messicano", "pesos messicani", "pesos messicani", "peso messicano", "mexican pesos", "mexican peso", "mxn");
        u("TRY", VAL, 1, "lira turca", "lire turche", "lire turche", "lira turca", "turkish lira");
        u("RON", VAL, 1, "leu", "lei", "lei rumeni", "romanian leu", "ron");
        u("ZAR", VAL, 1, "rand", "rand", "rand", "zar");
        u("THB", VAL, 1, "baht", "baht", "baht", "thb");
        u("HKD", VAL, 1, "dollaro di Hong Kong", "dollari di Hong Kong", "dollari di hong kong", "hong kong dollars", "hkd");
    }

    static Unita unita(String codice) { return CODICI.get(codice); }

    /** Codice dell'unità detta a parole ("sterline" → GBP, "chilometri" → km); null se non la conosco. */
    static String codice(String parole) {
        Unita u = PAROLE.get(Voce.norm(parole));
        return u == null ? null : u.codice;
    }

    private static final class Trovata { Unita u; int da, a; }

    /** Tutte le unità nella frase (la più lunga vince: "dollari canadesi" prima di "dollari"). */
    private static List<Trovata> trova(String[] w) {
        List<Trovata> out = new ArrayList<>();
        int i = 0;
        while (i < w.length) {
            Trovata best = null;
            for (int len = Math.min(4, w.length - i); len >= 1; len--) {
                String k = join(w, i, i + len);
                Unita u = PAROLE.get(k);
                if (u != null) { best = new Trovata(); best.u = u; best.da = i; best.a = i + len; break; }
            }
            if (best != null) { out.add(best); i = best.a; } else i++;
        }
        return out;
    }

    /**
     * Riconosce una conversione. [en] = frase inglese. Riempie valore/unitaDa/unitaA del comando e ritorna true.
     */
    static boolean capisci(String s, boolean en, Voce.Comando c) {
        String[] w = s.split(" ");
        List<Trovata> t = trova(w);
        if (t.isEmpty()) return false;
        boolean domanda = en
                ? s.startsWith("convert") || s.startsWith("how many") || s.startsWith("how much") || s.startsWith("what s")
                    || s.startsWith("what is") || s.contains(" in ") || s.contains(" to ") || s.contains("exchange rate")
                : s.startsWith("converti") || s.startsWith("quant") || s.startsWith("cambio") || s.startsWith("tasso")
                    || s.contains(" in ") || s.contains(" a ") || s.startsWith("a quanto") || s.contains("valore");
        if (!domanda) return false;
        Trovata da = null, a = null;
        double valore = Double.NaN;
        if (t.size() >= 2) {
            // l'unità con il numero davanti è quella di partenza
            for (Trovata x : t) {
                double v = numeroPrima(w, x.da, en);
                if (!Double.isNaN(v)) { da = x; valore = v; break; }
            }
            if (da == null) { da = t.get(0); valore = 1; }
            for (Trovata x : t) if (x != da && x.u != da.u) { a = x; break; }
            if (a == null) return false;
            // "pounds" è ambiguo: con una valuta dall'altra parte sono sterline
            if (da.u.categoria.equals(VAL) && a.u.codice.equals("lb")) a.u = CODICI.get("GBP");
            if (a.u.categoria.equals(VAL) && da.u.codice.equals("lb")) da.u = CODICI.get("GBP");
            if (!da.u.categoria.equals(a.u.categoria)) return false;
        } else {
            // una sola valuta: "quanto vale il dollaro", "cambio della sterlina" → in euro
            Trovata x = t.get(0);
            if (!x.u.categoria.equals(VAL) || x.u.codice.equals("EUR")) return false;
            double v = numeroPrima(w, x.da, en);
            da = x;
            valore = Double.isNaN(v) ? 1 : v;
            a = new Trovata();
            a.u = CODICI.get("EUR");
        }
        c.valore = valore;
        c.unitaDa = da.u.codice;
        c.unitaA = a.u.codice;
        return true;
    }

    /** Il numero subito prima della parola [fine] ("50", "cinquanta", "uno virgola cinque", "one point five"). */
    private static double numeroPrima(String[] w, int fine, boolean en) {
        for (int inizio = Math.max(0, fine - 6); inizio < fine; inizio++) {
            String testo = join(w, inizio, fine);
            double v = leggi(testo, en);
            if (!Double.isNaN(v)) return v;
        }
        return Double.NaN;
    }

    static double leggi(String s, boolean en) {
        String sep = en ? " point " : " virgola ";
        String[] p = (" " + s + " ").split(sep);
        if (p.length == 2) {
            int intero = en ? VoceEn.numero(p[0].trim()) : Voce.numero(p[0].trim());
            String dec = p[1].trim().replace(" ", "");
            int d = en ? VoceEn.numero(p[1].trim()) : Voce.numero(p[1].trim());
            if (intero < 0 || d < 0) return Double.NaN;
            int cifre = dec.matches("\\d+") ? dec.length() : String.valueOf(d).length();
            return intero + d / Math.pow(10, cifre);
        }
        int n = en ? VoceEn.numero(s.trim()) : Voce.numero(s.trim());
        return n < 0 ? Double.NaN : n;
    }

    /** Converte unità non valutarie. NaN se le categorie non combaciano. */
    static double converti(double v, String da, String a) {
        Unita x = CODICI.get(da), y = CODICI.get(a);
        if (x == null || y == null || !x.categoria.equals(y.categoria) || x.categoria.equals(VAL)) return Double.NaN;
        if (x.categoria.equals(TEMP)) {
            double c = da.equals("C") ? v : da.equals("F") ? (v - 32) * 5 / 9 : v - 273.15;
            return a.equals("C") ? c : a.equals("F") ? c * 9 / 5 + 32 : c + 273.15;
        }
        return v * x.fattore / y.fattore;
    }

    /** "50 euro", "1 dollaro", "3,5 chilometri". */
    static String descrivi(double v, String codice) {
        Unita u = CODICI.get(codice);
        String n = numero(v);
        if (u == null) return n + " " + codice;
        return n + " " + (Math.abs(v - 1) < 1e-9 ? u.nome : u.plurale);
    }

    static String numero(double v) {
        double a = Math.abs(v);
        String t;
        if (Math.abs(v - Math.rint(v)) < 1e-9 && a < 1e12) t = String.valueOf((long) Math.rint(v));
        else if (a >= 100) t = String.format(Locale.ITALIAN, "%.1f", v);
        else if (a >= 1) t = String.format(Locale.ITALIAN, "%.2f", v);
        else t = String.format(Locale.ITALIAN, "%.3f", v);
        if (t.contains(",")) { while (t.endsWith("0")) t = t.substring(0, t.length() - 1); if (t.endsWith(",")) t = t.substring(0, t.length() - 1); }
        return t;
    }

    private static String join(String[] w, int from, int to) {
        StringBuilder b = new StringBuilder();
        for (int i = Math.max(0, from); i < Math.min(w.length, to); i++) { if (b.length() > 0) b.append(' '); b.append(w[i]); }
        return b.toString();
    }
}
