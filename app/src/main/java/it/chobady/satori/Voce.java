package it.chobady.satori;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Capisce i comandi vocali in italiano (testo già trascritto, senza punteggiatura,
 * con i numeri spesso scritti in lettere: "sveglia alle sette e mezza").
 * Niente Android qui dentro: così si prova con i test.
 */
final class Voce {

    private Voce() { }

    enum Tipo { CHIAMA, MESSAGGIO, TIMER, SVEGLIA, APRI, PLAY, PAUSA, AVANTI, INDIETRO, VOLUME_SU, VOLUME_GIU,
        ORA, DATA, METEO, IMPEGNI, BOH }

    /** Canale del messaggio: deciso dalla voce ("su whatsapp", "un sms") o lasciato a Satori. */
    static final String WA = "whatsapp", SMS = "sms";

    static final class Comando {
        final Tipo tipo;
        String chi;        // contatto (chiamate e messaggi) o nome dell'app
        String testo;      // testo del messaggio; null se va ancora separato dal nome
        String resto;      // "mario arrivo tra poco": nome + testo da separare coi contatti
        String canale;     // WA, SMS o null
        int secondi;       // timer
        int ora = -1, minuti; // sveglia
        int giorno;           // meteo e impegni: 0 oggi, 1 domani
        final String frase;

        Comando(Tipo t, String frase) { this.tipo = t; this.frase = frase; }

        @Override public String toString() {
            return tipo + " chi=" + chi + " testo=" + testo + " resto=" + resto + " canale=" + canale
                    + " sec=" + secondi + " ora=" + ora + ":" + minuti;
        }
    }

    // ---------------------------------------------------------------- normalizzazione

    /** minuscolo, senza accenti né apostrofi né punteggiatura, spazi singoli. */
    static String norm(String s) {
        if (s == null) return "";
        String t = Normalizer.normalize(s.toLowerCase(Locale.ITALIAN), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        t = t.replaceAll("[’'`´]", " ").replaceAll("[^a-z0-9 ]", " ");
        return t.replaceAll("\\s+", " ").trim();
    }

    private static boolean startsWithAny(String s, String... prefixes) {
        for (String p : prefixes) if (s.equals(p) || s.startsWith(p + " ")) return true;
        return false;
    }

    /** Toglie il primo prefisso (parola intera) che trova; null se nessuno. */
    private static String cut(String s, String... prefixes) {
        for (String p : prefixes) {
            if (s.equals(p)) return "";
            if (s.startsWith(p + " ")) return s.substring(p.length() + 1).trim();
        }
        return null;
    }

    private static final String[] CORTESIA = {"per favore", "per piacere", "grazie", "satori", "ehi satori", "ok satori", "hey satori"};

    private static String pulisci(String s) {
        boolean changed = true;
        while (changed) {
            changed = false;
            for (String c : CORTESIA) {
                String r = cut(s, c);
                if (r != null) { s = r; changed = true; }
                if (s.endsWith(" " + c)) { s = s.substring(0, s.length() - c.length() - 1).trim(); changed = true; }
            }
            String r = cut(s, "puoi", "potresti", "vorrei", "voglio");
            if (r != null) { s = r; changed = true; }
        }
        return s;
    }

    // ---------------------------------------------------------------- analisi

    static Comando capisci(String frase) {
        String s = pulisci(norm(frase));
        Comando c;
        if ((c = domanda(s, frase)) != null) return c;
        if ((c = musica(s, frase)) != null) return c;
        if ((c = sveglia(s, frase)) != null) return c;
        if ((c = timer(s, frase)) != null) return c;
        if ((c = messaggio(s, frase)) != null) return c;
        if ((c = chiama(s, frase)) != null) return c;
        if ((c = apri(s, frase)) != null) return c;
        return new Comando(Tipo.BOH, frase);
    }

    // --- domande: ora, data, meteo, impegni ---
    private static Comando domanda(String s, String frase) {
        String x = " " + s + " ";
        int giorno = x.contains(" domani ") ? 1 : 0;
        if (x.contains(" dopodomani ")) giorno = 2;
        Tipo t = null;
        if (s.matches("(dimmi )?(che|quale|qual|cosa) or[ae] (e|sono|sara|fa)( adesso| ora)?") || s.equals("dimmi l ora")
                || s.equals("ore") || s.equals("che ore sono") || s.equals("l ora") || s.equals("ora esatta")) t = Tipo.ORA;
        else if (s.matches("(dimmi )?(che|quale|qual) (giorno|data) (e|siamo|abbiamo)( oggi)?") || s.equals("che giorno e oggi")
                || s.equals("quanti ne abbiamo oggi") || s.equals("quanti ne abbiamo") || s.equals("che data e oggi")) t = Tipo.DATA;
        else if (x.contains(" tempo fa ") || x.contains(" meteo ") || x.contains(" piove ") || x.contains(" piovera ")
                || x.contains(" pioggia ") || x.contains(" temperatura ") || x.contains(" fa freddo ") || x.contains(" fa caldo ")
                || x.contains(" serve l ombrello ") || x.contains(" previsioni ") || x.contains(" com e il tempo ")
                || x.contains(" quanti gradi ")) t = Tipo.METEO;
        else if (x.contains(" impegni ") || x.contains(" appuntamenti ") || x.contains(" agenda ") || x.contains(" calendario ")
                || s.matches("(cosa|che cosa) (ho|devo fare)( da fare)?( oggi| domani| dopodomani)?")
                || x.contains(" prossimo impegno ") || x.contains(" prossimo appuntamento ")) t = Tipo.IMPEGNI;
        if (t == null) return null;
        Comando c = new Comando(t, frase);
        c.giorno = giorno;
        return c;
    }

    // --- chiamate ---
    private static Comando chiama(String s, String frase) {
        String r = cut(s, "chiama", "chiamami", "telefona", "telefonare", "chiamare", "fai una telefonata", "fai una chiamata",
                "chiamata", "richiama", "componi");
        if (r == null) return null;
        r = cut2(r, "a", "al", "alla", "allo", "ai", "agli", "il", "la", "lo", "i");
        r = taglia(r, " sul cellulare", " al cellulare", " a casa", " sul fisso", " per favore");
        if (r.isEmpty()) return null;
        Comando c = new Comando(Tipo.CHIAMA, frase);
        c.chi = r;
        return c;
    }

    // --- messaggi ---
    private static final String[] SEPARATORI = {
            " che dice ", " con scritto ", " dicendo ", " dicendogli ", " dicendole ", " e digli ", " e dille ",
            " scrivendo ", " con il testo ", " col testo ", " che ", " di "};

    private static Comando messaggio(String s, String frase) {
        String canale = null;
        String r = null;
        String[][] forme = {
                {"manda un whatsapp", WA}, {"invia un whatsapp", WA}, {"scrivi su whatsapp", WA}, {"whatsapp", WA},
                {"manda un sms", SMS}, {"invia un sms", SMS}, {"manda un messaggino", SMS}, {"sms", SMS},
                {"manda un messaggio", null}, {"invia un messaggio", null}, {"mandagli un messaggio", null},
                {"scrivi un messaggio", null}, {"messaggio", null}, {"scrivi", null}, {"scrivigli", null},
                {"di", null}, {"dici", null}, {"avvisa", null}, {"rispondi", null}};
        for (String[] f : forme) {
            String x = cut(s, f[0]);
            if (x != null) { r = x; canale = f[1]; break; }
        }
        if (r == null) return null;
        // "su whatsapp" / "via sms" ovunque nella frase
        String[][] canali = {{" su whatsapp", WA}, {" con whatsapp", WA}, {" via whatsapp", WA}, {" per whatsapp", WA},
                {" via sms", SMS}, {" con un sms", SMS}, {" per sms", SMS}, {" con sms", SMS}};
        for (String[] k : canali) {
            int i = (" " + r + " ").indexOf(k[0] + " ");
            if (i >= 0) {
                r = ((" " + r + " ").substring(0, i) + " " + (" " + r + " ").substring(i + k[0].length())).replaceAll("\\s+", " ").trim();
                canale = k[1];
            }
        }
        r = cut2(r, "a", "al", "alla", "allo", "ad", "per", "verso");
        if (r.isEmpty()) return null;
        Comando c = new Comando(Tipo.MESSAGGIO, frase);
        c.canale = canale;
        String padded = " " + r + " ";
        for (String sep : SEPARATORI) {
            int i = padded.indexOf(sep);
            if (i > 0) {
                String chi = padded.substring(0, i).trim();
                String testo = padded.substring(i + sep.length()).trim();
                // "di" è troppo comune: lo uso solo se il nome è corto
                if (sep.equals(" di ") && chi.split(" ").length > 2) continue;
                if (!chi.isEmpty() && !testo.isEmpty()) {
                    c.chi = chi;
                    c.testo = testo;
                    return c;
                }
            }
        }
        c.resto = r; // nome e testo attaccati: li separa chi conosce i contatti
        return c;
    }

    // --- app ---
    private static Comando apri(String s, String frase) {
        String r = cut(s, "apri", "aprimi", "avvia", "lancia", "fai partire l app", "vai su", "vai in", "apri l app", "apri app");
        if (r == null) return null;
        r = cut2(r, "l app", "app", "l applicazione", "applicazione", "il", "la", "lo", "l");
        if (r.isEmpty()) return null;
        Comando c = new Comando(Tipo.APRI, frase);
        c.chi = r;
        return c;
    }

    // --- musica e volume ---
    private static Comando musica(String s, String frase) {
        String[] pausa = {"pausa", "metti in pausa", "metti pausa", "ferma", "ferma la musica", "stop", "basta musica",
                "stoppa", "interrompi", "silenzio", "spegni la musica", "togli la musica"};
        String[] play = {"play", "continua", "continua riproduzione", "continua la riproduzione", "continua la musica",
                "riprendi", "riprendi la musica", "riproduci", "fai ripartire", "riparti", "metti la musica",
                "fai partire la musica", "accendi la musica", "musica", "metti musica", "suona"};
        String[] avanti = {"avanti", "prossima", "prossima canzone", "canzone successiva", "brano successivo", "successiva",
                "salta", "salta canzone", "salta questa", "cambia canzone", "next", "prossimo brano", "prossimo"};
        String[] indietro = {"indietro", "torna indietro", "precedente", "canzone precedente", "brano precedente",
                "quella di prima", "rimetti quella di prima"};
        String[] su = {"alza il volume", "alza volume", "volume su", "piu forte", "alza"};
        String[] giu = {"abbassa il volume", "abbassa volume", "volume giu", "piu piano", "abbassa"};
        Tipo t = null;
        if (inList(s, pausa)) t = Tipo.PAUSA;
        else if (inList(s, play)) t = Tipo.PLAY;
        else if (inList(s, avanti)) t = Tipo.AVANTI;
        else if (inList(s, indietro)) t = Tipo.INDIETRO;
        else if (inList(s, su)) t = Tipo.VOLUME_SU;
        else if (inList(s, giu)) t = Tipo.VOLUME_GIU;
        return t == null ? null : new Comando(t, frase);
    }

    /** La frase è uno dei comandi, al massimo seguito da "la musica"/"la canzone"/"per favore". */
    private static boolean inList(String s, String[] list) {
        String x = taglia(s, " la musica", " musica", " la canzone", " canzone", " il brano", " la riproduzione");
        for (String l : list) if (s.equals(l) || x.equals(l)) return true;
        return false;
    }

    // --- timer ---
    private static Comando timer(String s, String frase) {
        String r = cut(s, "imposta un timer", "imposta il timer", "metti un timer", "fai partire un timer", "avvia un timer",
                "fammi un timer", "timer", "un timer", "avvisami tra", "avvisami fra", "ricordamelo tra", "conto alla rovescia",
                "metti un conto alla rovescia", "sveglia tra", "sveglia fra", "svegliami tra", "svegliami fra");
        if (r == null) return null;
        r = cut2(r, "di", "da", "per", "tra", "fra", "a");
        int sec = durata(r);
        if (sec <= 0) return null;
        Comando c = new Comando(Tipo.TIMER, frase);
        c.secondi = sec;
        return c;
    }

    /** "cinque minuti e trenta secondi", "un ora e mezza", "mezz ora", "un quarto d ora", "90 secondi". */
    static int durata(String s) {
        s = " " + s + " ";
        s = s.replace(" mezz ora ", " 30 minuti ").replace(" mezzora ", " 30 minuti ").replace(" mezza ora ", " 30 minuti ")
             .replace(" un quarto d ora ", " 15 minuti ").replace(" quarto d ora ", " 15 minuti ")
             .replace(" tre quarti d ora ", " 45 minuti ");
        String[] w = s.trim().split(" ");
        int tot = 0;
        List<String> numero = new ArrayList<>();
        int ultimaUnita = 0;
        for (int i = 0; i < w.length; i++) {
            String x = w[i];
            int unita = unita(x);
            if (unita > 0) {
                int n = numero.isEmpty() ? 1 : numero(String.join(" ", numero));
                if (n < 0) return -1;
                tot += n * unita;
                ultimaUnita = unita;
                numero.clear();
            } else if ((x.equals("mezzo") || x.equals("mezza")) && ultimaUnita > 0) {
                tot += ultimaUnita / 2;
            } else if (x.equals("e") || x.equals("ed")) {
                // separatore
            } else if (numero(x) >= 0 || x.equals("un") || x.equals("una") || x.equals("uno")) {
                numero.add(x);
            } else if (!numero.isEmpty()) {
                return -1; // parola sconosciuta in mezzo a un numero
            }
        }
        if (!numero.isEmpty() && tot == 0) {
            int n = numero(String.join(" ", numero));
            if (n > 0) tot = n * 60; // "timer di cinque" = cinque minuti
        }
        return tot;
    }

    private static int unita(String w) {
        switch (w) {
            case "secondo": case "secondi": case "sec": return 1;
            case "minuto": case "minuti": case "min": return 60;
            case "ora": case "ore": return 3600;
            default: return 0;
        }
    }

    // --- sveglia ---
    private static Comando sveglia(String s, String frase) {
        String r = cut(s, "metti la sveglia", "metti una sveglia", "imposta la sveglia", "imposta una sveglia", "punta la sveglia",
                "sveglia", "svegliami", "una sveglia", "la sveglia");
        if (r == null) return null;
        if (startsWithAny(r, "tra", "fra")) return null; // è un timer
        if ((" " + r + " ").contains(" stasera ")) r = (" " + r + " ").replace(" stasera ", " ").trim() + " di sera";
        // "domani mattina alle ore sette": tolgo tutte le parole introduttive
        String prima;
        do {
            prima = r;
            r = cut2(r, "domani", "domattina", "stanotte", "mattina", "alle", "per le", "a", "all", "alla", "le", "per", "ore");
        } while (!r.equals(prima));
        int[] hm = orario(r);
        if (hm == null) return null;
        Comando c = new Comando(Tipo.SVEGLIA, frase);
        c.ora = hm[0];
        c.minuti = hm[1];
        return c;
    }

    /** "sette e mezza", "6 e 45", "sette meno un quarto di sera", "mezzanotte", "7 30". */
    static int[] orario(String s) {
        s = " " + s + " ";
        boolean pom = false, mat = false;
        String[][] parti = {{" di sera ", "p"}, {" stasera ", "p"}, {" del pomeriggio ", "p"}, {" di pomeriggio ", "p"},
                {" di notte ", "n"}, {" di mattina ", "m"}, {" del mattino ", "m"}, {" di mattino ", "m"}, {" domattina ", "m"}};
        for (String[] p : parti) {
            if (s.contains(p[0])) {
                s = s.replace(p[0], " ");
                if (p[1].equals("p")) pom = true; else mat = true;
            }
        }
        s = s.trim();
        if (s.equals("mezzanotte")) return new int[]{0, 0};
        if (s.equals("mezzogiorno")) return new int[]{12, 0};
        String[] w = s.split(" ");
        // ora = parole numeriche iniziali
        int i = 0;
        StringBuilder h = new StringBuilder();
        while (i < w.length && !w[i].equals("e") && !w[i].equals("meno") && !w[i].equals("in")) {
            if (h.length() > 0) h.append(' ');
            h.append(w[i]);
            i++;
            if (numero(h.toString()) < 0) return null;
        }
        int ora = numero(h.toString());
        if (ora < 0 || ora > 24) {
            // "7 30" detto tutto attaccato: 730 / "sette trenta"
            String[] hw = h.toString().split(" ");
            if (hw.length == 2 && numero(hw[0]) >= 0 && numero(hw[0]) <= 24 && numero(hw[1]) >= 0 && numero(hw[1]) < 60) {
                ora = numero(hw[0]);
                int m = numero(hw[1]);
                return finale(ora, m, pom, mat);
            }
            return null;
        }
        int min = 0;
        if (i < w.length) {
            String op = w[i];
            String resto = String.join(" ", Arrays.copyOfRange(w, i + 1, w.length)).trim();
            resto = cut2(resto, "punto");
            int m;
            switch (resto) {
                case "mezza": case "mezzo": case "trenta": m = 30; break;
                case "un quarto": case "quarto": m = 15; break;
                case "tre quarti": m = 45; break;
                default: m = numero(taglia(resto, " minuti", " minuto"));
            }
            if (m < 0 || m >= 60) return null;
            if (op.equals("meno")) {
                ora = ora - 1;
                if (ora < 0) ora = 23;
                min = 60 - m;
            } else if (op.equals("e")) {
                min = m;
            } else {
                return null;
            }
        }
        return finale(ora, min, pom, mat);
    }

    private static int[] finale(int ora, int min, boolean pom, boolean mat) {
        if (ora == 24) ora = 0;
        if (pom && ora < 12) ora += 12;
        if (mat && ora == 12) ora = 0;
        return new int[]{ora, min};
    }

    // ---------------------------------------------------------------- numeri in lettere

    private static final String[] UNITA = {"zero", "uno", "due", "tre", "quattro", "cinque", "sei", "sette", "otto", "nove",
            "dieci", "undici", "dodici", "tredici", "quattordici", "quindici", "sedici", "diciassette", "diciotto", "diciannove"};
    private static final String[] DECINE = {"", "", "venti", "trenta", "quaranta", "cinquanta", "sessanta", "settanta", "ottanta", "novanta"};

    /** Da "ventitre", "venti tre", "un", "una", "45", "cento venti" a numero; -1 se non è un numero. */
    static int numero(String s) {
        s = s.trim();
        if (s.isEmpty()) return -1;
        if (s.matches("\\d{1,4}")) return Integer.parseInt(s);
        if (s.equals("un") || s.equals("una") || s.equals("l una") || s.equals("luna")) return 1;
        if (s.contains(" ")) {
            int tot = 0;
            for (String p : s.split(" ")) {
                if (p.equals("e")) continue;
                int n = numero(p);
                if (n < 0) return -1;
                if (n == 100 && tot > 0 && tot < 10) tot *= 100; else tot += n;
            }
            return tot;
        }
        return parola(s);
    }

    private static int parola(String w) {
        for (int i = 0; i < UNITA.length; i++) if (UNITA[i].equals(w)) return i;
        if (w.equals("cento")) return 100;
        if (w.startsWith("cento")) { int r = parola(w.substring(5)); return r < 0 ? -1 : 100 + r; }
        for (int d = 2; d < DECINE.length; d++) {
            String dec = DECINE[d];
            if (w.equals(dec)) return d * 10;
            String tronca = dec.substring(0, dec.length() - 1); // "vent" per "ventuno", "ventotto"
            for (String base : new String[]{dec, tronca}) {
                if (w.startsWith(base) && w.length() > base.length()) {
                    String r = w.substring(base.length());
                    if (r.equals("tre")) return d * 10 + 3;
                    int u = parola(r);
                    if (u >= 1 && u <= 9) return d * 10 + u;
                }
            }
        }
        return -1;
    }

    // ---------------------------------------------------------------- utilità

    /** Toglie un articolo/preposizione iniziale (una sola volta). */
    private static String cut2(String s, String... words) {
        String r = cut(s, words);
        return r == null ? s : r;
    }

    private static String taglia(String s, String... suffissi) {
        for (String x : suffissi) if (s.endsWith(x)) return s.substring(0, s.length() - x.length()).trim();
        return s;
    }

    // ---------------------------------------------------------------- confronto nomi (contatti, app)

    /**
     * Quanto [detto] somiglia a [nome] (0 = per niente, 100 = uguale).
     * Tollera piccoli errori di trascrizione e nomi spezzati ("dimmi spensa" → "Dimmispensa").
     */
    static int somiglianza(String detto, String nome) {
        String a = norm(detto), b = norm(nome);
        if (a.isEmpty() || b.isEmpty()) return 0;
        if (a.equals(b)) return 100;
        String ac = a.replace(" ", ""), bc = b.replace(" ", "");
        if (ac.equals(bc)) return 97;
        String[] at = a.split(" "), bt = b.split(" ");
        // tutte le parole dette trovano una parola del nome (uguale, inizio o quasi uguale)
        int sum = 0;
        for (String x : at) {
            int best = 0;
            for (String y : bt) best = Math.max(best, parolaSimile(x, y));
            if (best == 0) { sum = -1; break; }
            sum += best;
        }
        int punti = 0;
        if (sum > 0) {
            punti = sum / at.length;                       // 60..95
            if (at.length == bt.length) punti += 4;        // detto il nome intero
        }
        // nome scritto attaccato / spezzato in modo diverso
        int d = lev(ac, bc);
        int max = Math.max(ac.length(), bc.length());
        if (max >= 4 && d <= Math.max(1, max / 5)) punti = Math.max(punti, 90 - d * 5);
        if (bc.startsWith(ac) && ac.length() >= 4) punti = Math.max(punti, 80);
        return Math.min(punti, 96);
    }

    private static int parolaSimile(String x, String y) {
        if (x.equals(y)) return 95;
        if (y.startsWith(x) && x.length() >= 3) return 80;
        int d = lev(x, y);
        if (x.length() >= 4 && d == 1) return 78;
        if (x.length() >= 7 && d == 2) return 65;
        return 0;
    }

    static int lev(String a, String b) {
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[b.length()];
    }

    /** Numero per WhatsApp: solo cifre col prefisso internazionale (Italia se manca). */
    static String waNumber(String raw) {
        if (raw == null) return "";
        String t = raw.trim();
        boolean plus = t.startsWith("+");
        String d = t.replaceAll("[^0-9]", "");
        if (plus) return d;
        if (d.startsWith("00")) return d.substring(2);
        if (d.startsWith("39") && d.length() >= 11) return d;
        return "39" + d;
    }

    /** Prima lettera maiuscola, per il testo dei messaggi. */
    static String maiuscola(String s) {
        if (s == null || s.isEmpty()) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
