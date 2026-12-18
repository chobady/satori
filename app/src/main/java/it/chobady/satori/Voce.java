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
        ORA, DATA, METEO, IMPEGNI,
        TORCIA, NON_DISTURBARE, BATTERIA, LEGGI_MESSAGGI, CALCOLO, MONETA, DADO, CASUALE, NAVIGA, FOTO,
        RICORDA, FERMA_TIMER, FERMA_SVEGLIA, SALUTO, GRAZIE, POMODORO,
        NOTA, WIKI, CONVERTI, BRIEFING,
        DA_FARE, FATTO, SCADENZE, SPESO, SPESA, LINGUA_PAROLA, LINGUA_QUIZ,
        CONTO, CONTO_QUANTO, CONTO_TOGLI, AI, BOH }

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
        String numero;        // chiamata a un numero detto a voce
        int acceso = -1;      // torcia / non disturbare: 1 accendi, 0 spegni, -1 cambia
        double risultato = Double.NaN; // calcolo
        int da = 1, a = 100;  // numero a caso
        double valore;        // conversioni: quanto
        String unitaDa, unitaA; // conversioni: codici (EUR, USD, km, mi…)
        String data;          // conti alla rovescia: il giorno (aaaa-mm-gg), se detto
        boolean ogniAnno;     // conti alla rovescia: si ripete ogni anno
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

    static boolean startsWithAny(String s, String... prefixes) {
        for (String p : prefixes) if (s.equals(p) || s.startsWith(p + " ")) return true;
        return false;
    }

    /** Toglie il primo prefisso (parola intera) che trova; null se nessuno. */
    static String cut(String s, String... prefixes) {
        for (String p : prefixes) {
            if (s.equals(p)) return "";
            if (s.startsWith(p + " ")) return s.substring(p.length() + 1).trim();
        }
        return null;
    }

    private static final String[] CORTESIA = {"per favore", "per piacere", "per cortesia", "ehi satori", "ok satori", "hey satori",
            "ciao satori", "senti satori", "satori", "senti un po", "senti", "allora", "dai", "ok", "okay", "ehi", "hey", "scusa",
            "scusami", "ti dispiacerebbe", "ti dispiace", "vorrei che tu", "fammi un favore", "fammi una cortesia", "ascoltami",
            "ascolta", "gentilmente", "cortesemente", "se puoi", "quando puoi", "ecco", "bene", "allora satori", "per piacere satori",
            "mi faresti il favore di", "mi fai il favore di", "per cortesia satori"};
    /** Code dette in fondo alla frase che non cambiano il comando. */
    private static final String[] CODE = {"grazie mille", "grazie", "per piacere", "per favore", "se puoi",
            "gentilmente", "please", "per cortesia"};
    /** Parole in fondo che non cambiano un comando, ma che in un messaggio o in una nota fanno parte del testo. */
    private static final String[] CODE_COMANDO = {"subito", "adesso", "ora", "dai", "velocemente", "in fretta", "ok", "per me",
            "al volo", "un attimo", "immediatamente", "per cortesia", "please"};

    private static String pulisci(String s) {
        boolean changed = true;
        while (changed) {
            changed = false;
            for (String c : CORTESIA) {
                String r = cut(s, c);
                if (r != null) { s = r; changed = true; }
                if (s.endsWith(" " + c)) { s = s.substring(0, s.length() - c.length() - 1).trim(); changed = true; }
            }
            for (String c : CODE) {
                if (s.endsWith(" " + c) && s.length() > c.length() + 3) { s = s.substring(0, s.length() - c.length() - 1).trim(); changed = true; }
            }
            String r = cut(s, "puoi", "potresti", "riesci a", "mi puoi", "mi potresti", "vorrei", "voglio", "devo", "fammi il favore di",
                    "ti va di", "ti andrebbe di", "potresti per favore", "saresti cosi gentile da", "mi serve che tu", "ho bisogno che tu");
            if (r != null) { s = r; changed = true; }
        }
        return s;
    }

    // ---------------------------------------------------------------- analisi

    /**
     * Prepara il testo scritto da Whisper (punteggiatura, cifre, simboli) per le regole:
     * "7:30" → "7 e 30", "12,5 €" → "12 virgola 5 euro", "1.000" → "1000", "5 × 3" → "5 per 3".
     */
    static String preparaIt(String f) {
        if (f == null) return "";
        f = f.replaceAll("€\\s?(\\d[\\d.,]*)", "$1 euro").replaceAll("\\$\\s?(\\d[\\d.,]*)", "$1 dollari")
             .replaceAll("£\\s?(\\d[\\d.,]*)", "$1 sterline");
        f = f.replace("€", " euro ").replace("$", " dollari ").replace("£", " sterline ").replace("%", " per cento ")
             .replace("°C", " gradi celsius").replace("°F", " gradi fahrenheit").replace("°", " gradi")
             .replace("×", " per ").replace("÷", " diviso ").replace("+", " più ").replace(" x ", " per ");
        f = f.replaceAll("\\b(\\d{1,2})[:.](\\d{2})\\b(?![.,]\\d)(?!\\s*(euro|dollari|sterline|franchi|yen|per cento))", "$1 e $2"); // orari
        f = f.replaceAll("(\\d)\\.(\\d{3})(?!\\d)", "$1$2");                        // migliaia
        f = f.replaceAll("(\\d)[,.](\\d{1,2})(?=\\s*(euro|dollari|sterline|franchi|yen))", "$1 virgola $2"); // prezzi
        f = f.replaceAll("(\\d),(\\d)", "$1 virgola $2");                             // decimali
        return f;
    }

    static Comando capisci(String frase) {
        frase = preparaIt(frase);
        String s = pulisci(norm(frase));
        Comando c;
        if (s.isEmpty()) return new Comando(norm(frase).isEmpty() ? Tipo.BOH : Tipo.SALUTO, frase);
        c = analizza(s, frase);
        if (c.tipo != Tipo.BOH && c.tipo != Tipo.APRI) return c;
        // non capita (o "apri", che prende tutto): riprovo senza le parole in fondo che non cambiano il comando
        String s2 = senzaCode(s);
        if (s2.equals(s) || s2.isEmpty()) return c;
        Comando c2 = analizza(s2, frase);
        return c2.tipo != Tipo.BOH && (c2.tipo != Tipo.APRI || c.tipo == Tipo.BOH) ? c2 : c;
    }

    /** Toglie in fondo "subito", "adesso", "ora" (non in "che ora", "mezz'ora"…). */
    static String senzaCode(String s) {
        boolean changed = true;
        while (changed) {
            changed = false;
            for (String c : CODE_COMANDO) {
                if (!s.endsWith(" " + c) || s.split(" ").length < 2) continue;
                if (c.equals("ora") && s.matches(".*\\b(che|l|a|d|dell|quell|un|mezz|una|ogni|nell|all|quale|di|in|tra un|fra un)\\s+ora$")) continue;
                s = s.substring(0, s.length() - c.length() - 1).trim();
                changed = true;
            }
        }
        return s;
    }

    /** Riscrive alcuni giri di parole nella forma che le regole conoscono. */
    static String forma(String s) {
        s = s.replaceAll("^(manda|invia|scrivi|mandi) (a|ad|al|alla) (.+?) (un|due|il) (messaggio|messaggino|whatsapp|sms|righe|messaggio su whatsapp) (che|dicendo|con scritto|scrivendo) ",
                "scrivi a $3 che ");
        s = s.replaceAll("^(manda|invia|scrivi) due righe (a|ad|al|alla) ", "scrivi a ");
        s = s.replaceAll("^(domani mattina|domattina|domani) (svegliami|sveglia|devo alzarmi|mi devo alzare|devo svegliarmi) (alle|per le) ",
                "sveglia domani alle ");
        s = s.replaceAll("^(puntami|puntare|punta) (la|una) sveglia ", "metti la sveglia ");
        return s;
    }

    private static Comando analizza(String s, String frase) {
        s = forma(s);
        Comando c;
        if ((c = cortesie(s, frase)) != null) return c;
        if ((c = VoceApp.it(s, frase)) != null) return c;
        if ((c = conto(s, frase)) != null) return c;
        if ((c = wiki(s, frase)) != null) return c;
        if ((c = ricorda(s, frase)) != null) return c;
        if ((c = nota(s, frase)) != null) return c;
        if ((c = ferma(s, frase)) != null) return c;
        if ((c = extra(s, frase)) != null) return c;
        if ((c = converti(s, frase)) != null) return c;
        if ((c = calcolo(s, frase)) != null) return c;
        if ((c = domanda(s, frase)) != null) return c;
        if ((c = musica(s, frase)) != null) return c;
        if ((c = sveglia(s, frase)) != null) return c;
        if ((c = timer(s, frase)) != null) return c;
        if ((c = messaggio(s, frase)) != null) return c;
        if ((c = chiama(s, frase)) != null) return c;
        if ((c = apri(s, frase)) != null) return c;
        return new Comando(Tipo.BOH, frase);
    }

    // --- saluti e cortesie ---
    private static Comando cortesie(String s, String frase) {
        String[] mattina = {"buongiorno", "buondi", "briefing", "riepilogo", "il riepilogo", "dammi il riepilogo", "fammi il riepilogo",
                "riepilogo della giornata", "riepilogo di oggi", "aggiornami", "fammi il punto", "fammi il punto della situazione", "fammi il punto della giornata",
                "il punto della giornata", "com e la mia giornata",
                "com e la giornata", "com e la giornata di oggi", "cosa mi aspetta oggi", "che giornata e oggi", "novita di oggi",
                "buongiorno satori", "giorno"};
        String[] sera = {"buonanotte", "notte", "vado a dormire", "vado a letto", "sto andando a letto", "sto andando a dormire",
                "me ne vado a letto", "a letto", "nanna", "si va a nanna", "buonanotte satori", "e ora di dormire", "riepilogo della sera"};
        for (String x : mattina) if (s.equals(x)) { Comando c = new Comando(Tipo.BRIEFING, frase); c.giorno = 0; return c; }
        for (String x : sera) if (s.equals(x)) { Comando c = new Comando(Tipo.BRIEFING, frase); c.giorno = 1; return c; }
        String[] saluti = {"ciao", "buonasera", "salve", "come stai", "come va", "tutto bene",
                "ci sei", "mi senti", "sei li", "chi sei", "come ti chiami"};
        String[] grazie = {"grazie", "grazie mille", "ti ringrazio", "perfetto grazie", "ok grazie", "bravo", "brava", "ottimo",
                "perfetto", "va bene grazie", "sei grande"};
        for (String x : grazie) if (s.equals(x)) return new Comando(Tipo.GRAZIE, frase);
        for (String x : saluti) if (s.equals(x)) return new Comando(Tipo.SALUTO, frase);
        return null;
    }

    // --- conti alla rovescia verso un giorno: "conto alla rovescia per Londra il 3 gennaio", "quanto manca a Natale" ---
    static java.time.LocalDate oggiPerProve; // nei test: un giorno fisso

    private static java.time.LocalDate oggi() { return oggiPerProve != null ? oggiPerProve : java.time.LocalDate.now(); }

    private static final String NOME_CONTO = "(il |un |una |i |dei |dei miei |il mio |i miei )?(conto alla rovescia|conti alla rovescia|conteggio alla rovescia|countdown|count down|conto dei giorni)";

    private static Comando conto(String s, String frase) {
        // elenco
        if (s.matches("(quali|che|quanti|dimmi i|leggimi i|elenca i|mostrami i|i miei|ho dei|ho qualche) (conti alla rovescia|countdown|count down)( ho| ci sono| attivi| ho attivi)?")
                || s.matches("(conti alla rovescia|i conti alla rovescia|countdown|i countdown)")
                || s.matches("(quanto manca|quanti giorni mancano)")) {
            Comando c = new Comando(Tipo.CONTO_QUANTO, frase);
            c.testo = "";
            return c;
        }
        // togliere
        java.util.regex.Matcher t = java.util.regex.Pattern.compile("^(togli|toglimi|cancella|cancellami|elimina|rimuovi|leva|levami) "
                + NOME_CONTO + " (di|per|del|della|dello|dei|delle|al|alla|allo|a|ad|verso) (.+)$").matcher(s);
        if (t.find()) {
            String nome = Conto.pulisciNome(t.group(5));
            if (!nome.isEmpty() && !nome.matches("(il )?(timer|pasta|pomodoro|sveglia).*")) {
                Comando c = new Comando(Tipo.CONTO_TOGLI, frase);
                c.testo = nome;
                return c;
            }
        }
        // quanto manca
        java.util.regex.Matcher q = java.util.regex.Pattern.compile("^(?:ma )?(?:quanto|quanti giorni|quante settimane|quanti mesi|quanto tempo) (?:ci )?(?:manca|mancano|resta|restano)(?: ancora)?(?: ancora)? (?:a |ad |al |alla |allo |all |ai |agli |alle |per |per il |per la |prima di |prima del |prima della |fino a |fino al |fino alla |che arrivi |che arrivino |che sia )?(.+)$").matcher(s);
        java.util.regex.Matcher q2 = java.util.regex.Pattern.compile("^(?:tra|fra) (?:quanto|quanti giorni|quante settimane|quanto tempo) (?:e|sara|arriva|c e|ci sara|cade|sono) (.+)$").matcher(s);
        String chi = q.find() ? q.group(1) : q2.find() ? q2.group(1) : null;
        if (chi != null) {
            if (chi.matches("(il |la |al |alla )?(timer|sveglia|pomodoro|pasta|fine del timer|fine del pomodoro).*")) return null;
            Comando c = new Comando(Tipo.CONTO_QUANTO, frase);
            Conto.Trovata d = Conto.trova(chi, oggi());
            if (d != null && Conto.pulisciNome(d.resto).isEmpty()) c.data = d.data.toString();
            c.testo = Conto.pulisciNome(chi);
            return c;
        }
        // nuovo
        String r = cut(s, "metti un conto alla rovescia", "fai un conto alla rovescia", "crea un conto alla rovescia", "aggiungi un conto alla rovescia",
                "imposta un conto alla rovescia", "inizia un conto alla rovescia", "fammi un conto alla rovescia", "fammi il conto alla rovescia",
                "nuovo conto alla rovescia", "conto alla rovescia dei giorni", "conto alla rovescia", "metti un countdown", "crea un countdown",
                "aggiungi un countdown", "fai un countdown", "fammi un countdown", "imposta un countdown", "nuovo countdown", "countdown",
                "count down", "conta i giorni che mancano", "contami i giorni che mancano", "conta i giorni", "contami i giorni",
                "segna i giorni che mancano", "segnami i giorni che mancano", "tieni il conto dei giorni", "aggiungi il conto dei giorni",
                "fammi vedere i giorni che mancano", "mostrami i giorni che mancano", "metti i giorni che mancano");
        if (r == null) return null;
        boolean ogniAnno = false;
        for (String x : new String[]{" ogni anno", " tutti gli anni", " che si ripete ogni anno", " che si ripete", " ripetuto ogni anno"}) {
            if (r.endsWith(x)) { r = r.substring(0, r.length() - x.length()).trim(); ogniAnno = true; }
            int k = r.indexOf(x + " ");
            if (k >= 0) { r = (r.substring(0, k) + r.substring(k + x.length())).trim(); ogniAnno = true; }
        }
        r = r.replaceAll(" (sulla|nella) schermata di blocco$", "").replaceAll(" (sul|nel) blocco schermo$", "").trim();
        Conto.Orario oraDetta = Conto.trovaOra(r);
        if (oraDetta != null) r = oraDetta.resto;
        java.time.LocalDate quando;
        String nome;
        Conto.Trovata d = Conto.trova(r, oggi());
        if (d != null) {
            quando = d.data;
            nome = Conto.pulisciNome(d.resto);
        } else {
            nome = Conto.pulisciNome(r);
            quando = nome.isEmpty() ? null : Conto.festa(nome, oggi());
            if (quando != null) ogniAnno = true;
        }
        if (quando == null) return null; // "conto alla rovescia di 10 minuti": è un timer
        if (nome.matches(".*\\b(minuti|minuto|secondi|ore|ora)\\b.*")) return null;
        String n = " " + nome + " ";
        if (n.contains(" compleanno ") || n.contains(" anniversario ") || n.contains(" onomastico ")) ogniAnno = true;
        Comando c = new Comando(Tipo.CONTO, frase);
        c.testo = Conto.bello(nome);
        c.data = quando.toString();
        c.ogniAnno = ogniAnno;
        if (oraDetta != null) { c.ora = oraDetta.ora; c.minuti = oraDetta.minuto; }
        return c;
    }

    // --- promemoria: "ricordami di comprare il latte alle sei", "ricordami tra 10 minuti di girare la pasta" ---
    private static Comando ricorda(String s, String frase) {
        String r = cut(s, "ricordami", "ricordati", "ricorda mi", "mettimi un promemoria", "metti un promemoria",
                "crea un promemoria", "imposta un promemoria", "promemoria", "avvisami", "fammi ricordare", "non farmi dimenticare",
                "non farmelo dimenticare", "fa che non mi dimentichi", "non lasciarmi dimenticare", "non scordarmi", "fammi pensare");
        if (r == null) return null;
        r = cut2(r, "che", "per");
        // tempo all'inizio o alla fine
        Comando c = new Comando(Tipo.RICORDA, frase);
        String[] parole = r.split(" ");
        // "tra/fra N minuti" ovunque
        for (int i = 0; i < parole.length; i++) {
            if (!parole[i].equals("tra") && !parole[i].equals("fra")) continue;
            for (int j = parole.length; j > i + 1; j--) {
                int sec = durata(join(parole, i + 1, j), true);
                if (sec > 0) {
                    c.secondi = sec;
                    c.testo = cut2((join(parole, 0, i) + " " + join(parole, j, parole.length)).trim(), "di", "che");
                    if (java.util.Arrays.asList(CODE_COMANDO).contains(c.testo)) c.testo = "";
                    return c.testo.isEmpty() ? null : c; // senza testo è un timer normale
                }
            }
        }
        // "alle H" ovunque
        for (int i = 0; i < parole.length; i++) {
            String w = parole[i];
            if (!w.equals("alle") && !w.equals("all") && !w.equals("a") && !w.equals("per")) continue;
            for (int j = parole.length; j > i + 1; j--) {
                int[] hm = orario(join(parole, i + 1, j));
                if (hm != null) {
                    c.ora = hm[0];
                    c.minuti = hm[1];
                    String testo = (join(parole, 0, i) + " " + join(parole, j, parole.length)).trim();
                    testo = cut2(taglia(testo, " domani", " stasera", " oggi"), "domani", "stasera", "oggi");
                    c.testo = cut2(testo, "di", "che");
                    if (c.testo.isEmpty()) { // senza testo è una sveglia normale
                        Comando sv = new Comando(Tipo.SVEGLIA, frase);
                        sv.ora = c.ora;
                        sv.minuti = c.minuti;
                        return sv;
                    }
                    return c;
                }
            }
        }
        // "domani mattina", "stasera", "a pranzo": un orario di massima
        String[][] momenti = {{"domani mattina", "9", "0"}, {"domattina", "9", "0"}, {"domani pomeriggio", "15", "0"},
                {"domani sera", "20", "0"}, {"stasera", "20", "0"}, {"stamattina", "10", "0"}, {"oggi pomeriggio", "15", "0"},
                {"nel pomeriggio", "15", "0"}, {"questo pomeriggio", "15", "0"}, {"a pranzo", "12", "30"}, {"a cena", "19", "30"},
                {"stanotte", "22", "0"}, {"domani", "9", "0"}, {"stasera tardi", "22", "0"}, {"prima di cena", "19", "0"},
                {"dopo pranzo", "14", "0"}};
        String rx = " " + r + " ";
        for (String[] m : momenti) {
            if (!rx.contains(" " + m[0] + " ")) continue;
            String testo = cut2(rx.replace(" " + m[0] + " ", " ").trim(), "di", "che");
            if (testo.isEmpty()) break;
            c.ora = Integer.parseInt(m[1]);
            c.minuti = Integer.parseInt(m[2]);
            c.testo = testo;
            return c;
        }
        if (s.startsWith("avvisami")) return null; // "avvisami tra" lo gestisce il timer
        // "ricordami di comprare il latte" senza un quando: diventa un pensiero per Opifex
        if (s.startsWith("ricordami") || s.startsWith("ricordati")) {
            String t = cut2(r, "di", "che");
            if (t.isEmpty()) return null;
            Comando n = new Comando(Tipo.NOTA, frase);
            n.testo = t;
            return n;
        }
        return null;
    }

    private static String join(String[] w, int from, int to) {
        StringBuilder b = new StringBuilder();
        for (int i = Math.max(0, from); i < Math.min(w.length, to); i++) { if (b.length() > 0) b.append(' '); b.append(w[i]); }
        return b.toString();
    }

    // --- fermare timer e sveglie ---
    private static Comando ferma(String s, String frase) {
        String x = " " + s + " ";
        boolean stop = startsWithAny(s, "ferma", "stoppa", "annulla", "cancella", "spegni", "togli", "elimina", "disattiva", "basta", "stop",
                "niente", "nessuna", "non voglio");
        if (!stop) return null;
        if (x.contains(" timer ") || x.contains(" conto alla rovescia ")) return new Comando(Tipo.FERMA_TIMER, frase);
        if (x.contains(" sveglia ") || x.contains(" sveglie ")) return new Comando(Tipo.FERMA_SVEGLIA, frase);
        return null;
    }

    // --- torcia, non disturbare, batteria, messaggi, moneta, dado, navigazione, foto, pomodoro ---
    private static Comando extra(String s, String frase) {
        String x = " " + s + " ";
        int on = startsWithAny(s, "accendi", "attiva", "metti", "apri", "avvia", "abilita", "voglio")
                ? 1 : startsWithAny(s, "spegni", "disattiva", "togli", "chiudi", "disabilita", "leva", "basta") ? 0 : -1;
        if (x.contains(" torcia ") || x.contains(" torcetta ") || x.contains(" flash ") || x.contains(" lampadina ")
                || s.matches("(accendi|spegni) (la )?luce( del telefono)?") || s.equals("fammi luce") || s.equals("luce")) {
            Comando c = new Comando(Tipo.TORCIA, frase);
            c.acceso = on;
            return c;
        }
        if (x.contains(" non disturbare ") || x.contains(" silenzioso ") || x.contains(" modalita silenziosa ")
                || s.matches("silenzia( il telefono)?") || s.matches("non (voglio|vorrei) essere disturbat[oa]")
                || s.matches("niente (notifiche|disturbi)") || s.matches("(togli|blocca|zittisci) (le )?notifiche")
                || x.contains(" modalita notte ") || x.contains(" modalita riposo ") || s.equals("silenzio totale")
                || x.contains(" suoneria ")) {
            Comando c = new Comando(Tipo.NON_DISTURBARE, frase);
            c.acceso = x.contains(" suoneria ") ? (on == 1 ? 0 : on == 0 ? 1 : -1) : on;
            return c;
        }
        if (x.contains(" batteria ") || x.contains(" carica ho ") || s.matches("quanta carica( ho| resta| rimane| c e)?")
                || s.equals("carica") || x.contains(" sto caricando ") || x.contains(" in carica ")
                || s.matches("sono carico|sono carica|sto per scaricarmi|mi sto scaricando|quanto dura ancora il telefono")) {
            return new Comando(Tipo.BATTERIA, frase);
        }
        if (s.matches("(leggi|leggimi|dimmi|mostrami|fammi sentire)( i| le| gli)? (messaggi|notifiche|whatsapp|nuovi messaggi|ultimi messaggi)( nuovi| nuove| di whatsapp)?")
                || s.matches("(ho|ci sono|hai) (nuovi |dei |delle |altri )?(messaggi|notifiche)( nuovi| nuove)?")
                || s.matches("chi mi (ha|hanno) (scritto|cercato)") || s.equals("messaggi nuovi") || s.equals("novita")
                || s.equals("chi mi ha scritto") || s.equals("ci sono novita") || s.equals("leggi")
                || s.matches("(nuovi|ultimi) messaggi") || s.matches("mi (ha|hanno) scritto qualcuno") || s.matches("messaggi (non letti|da leggere)")
                || s.matches("(qualcuno|nessuno) mi ha (scritto|cercato)") || s.matches("ho (messaggi|notifiche) non lett[ie]")) {
            return new Comando(Tipo.LEGGI_MESSAGGI, frase);
        }
        if (s.matches("(lancia|tira|fai) (una )?moneta") || s.equals("testa o croce") || s.equals("moneta")
                || s.equals("fai testa o croce") || s.equals("lancia la moneta") || s.matches("(lancia|tira) (la |una )?monetina")
                || s.matches("(fai|facciamo) a testa o croce")) return new Comando(Tipo.MONETA, frase);
        if (s.matches("(lancia|tira|tirami|lanciami) (un |il |i |due )?(dado|dadi)") || s.equals("dado") || s.equals("dadi")
                || s.matches("(dammi|dimmi) un numero (col|con il|con un) dado")) return new Comando(Tipo.DADO, frase);
        if ((" " + s + " ").contains(" dado ")) return new Comando(Tipo.DADO, frase);
        String casuale = cut(s, "dammi un numero a caso", "dimmi un numero a caso", "numero a caso", "un numero a caso",
                "dammi un numero casuale", "numero casuale", "scegli un numero", "pensa un numero", "pensa a un numero",
                "dimmi un numero", "dammi un numero", "estrai un numero");
        if (casuale != null) {
            Comando c = new Comando(Tipo.CASUALE, frase);
            String[] w = cut2(casuale, "tra", "fra", "da").split(" e | a ");
            if (w.length == 2 && numero(w[0]) >= 0 && numero(w[1]) > numero(w[0])) { c.da = numero(w[0]); c.a = numero(w[1]); }
            return c;
        }
        String dest = cut(s, "portami a", "portami al", "portami alla", "portami in", "portami da", "portami verso", "portami",
                "naviga verso", "naviga fino a", "naviga a", "naviga", "navigatore per", "navigatore verso",
                "indicazioni per", "indicazioni stradali per", "dammi le indicazioni per", "come arrivo a", "come arrivo al",
                "come arrivo alla", "come si arriva a", "come si va a", "strada per", "percorso per", "andiamo a", "andiamo al",
                "andiamo alla", "andiamo in", "mappa di", "dov e", "dove si trova", "cerca sulla mappa", "trova sulla mappa",
                "andare a", "andare al", "andare alla", "andare in", "mappa per", "mappa verso", "come ci arrivo a", "accompagnami a",
                "guidami a", "guidami verso");
        if (dest != null && !dest.isEmpty()) {
            Comando c = new Comando(Tipo.NAVIGA, frase);
            c.testo = cut2(dest, "il", "la", "lo", "l", "i", "le");
            return c;
        }
        if (s.matches("(scatta|fai|fammi|facciamo|scattami|fammi fare) (una |un )?(foto|fotografia|selfie)") || s.equals("foto")
                || s.matches("(apri|avvia|accendi) (la )?(fotocamera|camera|macchina fotografica)") || s.equals("fotocamera")
                || s.equals("selfie") || s.matches("(fare|scattare) (una |un )?(foto|fotografia|selfie)")
                || s.equals("macchina fotografica")) return new Comando(Tipo.FOTO, frase);
        if (x.contains(" pomodoro ") || s.matches("((voglio|devo|fammi) )?(concentrarmi|studiare|lavorare)( un po)?")
                || s.equals("modalita concentrazione") || s.equals("concentrazione")
                || s.matches("fammi (concentrare|studiare|lavorare)( un po)?")) return new Comando(Tipo.POMODORO, frase);
        return null;
    }

    // --- calcoli: "quanto fa 12 per 3", "venti diviso quattro", "calcola 15 piu 27" ---
    private static Comando calcolo(String s, String frase) {
        java.util.regex.Matcher pc = java.util.regex.Pattern.compile("^(quanto (e|fa) )?(il )?(.+?) (per cento|percento) (di|su) (.+)$").matcher(s);
        if (pc.matches()) {
            double a = Conversioni.leggi(pc.group(4), false), b = Conversioni.leggi(pc.group(7), false);
            if (!Double.isNaN(a) && !Double.isNaN(b)) {
                Comando c = new Comando(Tipo.CALCOLO, frase);
                c.risultato = a * b / 100.0;
                c.testo = pc.group(4) + " per cento di " + pc.group(7);
                return c;
            }
        }
        java.util.regex.Matcher rq = java.util.regex.Pattern.compile("^(quanto (e|fa) )?(la )?radice (quadrata )?di (.+)$").matcher(s);
        if (rq.matches()) {
            double a = Conversioni.leggi(rq.group(5), false);
            if (!Double.isNaN(a) && a >= 0) {
                Comando c = new Comando(Tipo.CALCOLO, frase);
                c.risultato = Math.sqrt(a);
                c.testo = "radice di " + rq.group(5);
                return c;
            }
        }
        String r = cut(s, "quanto fa", "quanto viene", "quanto e", "quant e", "calcola", "calcolami", "fammi il conto di",
                "fai il conto di", "risolvi", "fa");
        if (r == null) r = s;
        r = r.replace(" moltiplicato per ", " per ").replace(" diviso per ", " diviso ").replace(" fratto ", " diviso ")
                .replace(" moltiplicato ", " per ").replace(" piu ", " + ").replace(" meno ", " - ").replace(" per ", " * ")
                .replace(" diviso ", " / ").replace(" x ", " * ").replace(" e ", " + ");
        if (!r.matches(".*[+*/-].*")) return null;
        double v = valuta(r, Voce::numero);
        if (Double.isNaN(v)) return null;
        Comando c = new Comando(Tipo.CALCOLO, frase);
        c.risultato = v;
        return c;
    }

    interface Numeri { int leggi(String s); }

    /** Valuta "12 + 3 * 4" (parole o cifre), con * e / prima di + e -. NaN se non è un'espressione. */
    static double valuta(String expr, Numeri num) {
        String[] t = expr.trim().split(" ");
        List<Double> vals = new ArrayList<>();
        List<Character> ops = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String w : t) {
            if (w.length() == 1 && "+-*/".contains(w)) {
                if (cur.length() == 0) return Double.NaN;
                int n = num.leggi(cur.toString().trim());
                if (n < 0) return Double.NaN;
                vals.add((double) n);
                ops.add(w.charAt(0));
                cur.setLength(0);
            } else {
                cur.append(w).append(' ');
            }
        }
        if (cur.length() == 0) return Double.NaN;
        int last = num.leggi(cur.toString().trim());
        if (last < 0) return Double.NaN;
        vals.add((double) last);
        if (ops.isEmpty()) return Double.NaN;
        // prima * e /
        for (int i = 0; i < ops.size(); ) {
            char o = ops.get(i);
            if (o == '*' || o == '/') {
                double a = vals.get(i), b = vals.get(i + 1);
                if (o == '/' && b == 0) return Double.NaN;
                vals.set(i, o == '*' ? a * b : a / b);
                vals.remove(i + 1);
                ops.remove(i);
            } else i++;
        }
        double r = vals.get(0);
        for (int i = 0; i < ops.size(); i++) r = ops.get(i) == '+' ? r + vals.get(i + 1) : r - vals.get(i + 1);
        return r;
    }

    /** "3 4 7 1 2 3" o "tre quattro sette…" → "347123"; null se non sembra un numero di telefono. */
    static String cifre(String s, Numeri num) {
        StringBuilder b = new StringBuilder();
        for (String w : s.split(" ")) {
            if (w.isEmpty() || w.equals("e")) continue;
            if (w.equals("piu") || w.equals("plus")) { if (b.length() == 0) b.append('+'); continue; }
            if (w.matches("\\+?\\d+")) { b.append(w); continue; }
            int n = num.leggi(w);
            if (n < 0) return null;
            b.append(n);
        }
        return b.length() >= 3 ? b.toString() : null;
    }

    // --- note per Opifex: "annota idea per l'app", "segna di chiamare il dentista" ---
    private static Comando nota(String s, String frase) {
        String r = cut(s, "prendi nota che", "prendi nota di", "prendi nota", "prendi un appunto", "annota che", "annotami", "annota",
                "annotati", "appunta", "appuntati", "appuntami", "segnati che", "segnati", "segnami", "segna che", "segna",
                "scrivi una nota", "scrivimi una nota", "fai una nota", "crea una nota", "nuova nota", "aggiungi una nota", "nota che",
                "nota", "un pensiero", "pensiero", "idea", "ho un idea", "mi e venuta un idea", "manda a opifex", "invia a opifex",
                "aggiungi a opifex", "metti in opifex", "metti su opifex", "salva in opifex", "salva su opifex", "scrivi su opifex",
                "opifex", "salva");
        if (r == null) {
            // "aggiungi il latte alla lista della spesa", "metti le pile tra le cose da comprare"
            String x = " " + s + " ";
            if (startsWithAny(s, "aggiungi", "metti", "inserisci") && (x.contains(" lista ") || x.contains(" opifex ")
                    || x.contains(" cose da fare ") || x.contains(" cose da comprare ") || x.contains(" spesa ") || x.contains(" da comprare "))) {
                r = s;
            } else {
                return null;
            }
        }
        r = cut2(r, "di", "che", "su opifex", "in opifex");
        r = taglia(r, " su opifex", " in opifex", " a opifex");
        if (r.isEmpty()) return null;
        Comando c = new Comando(Tipo.NOTA, frase);
        c.testo = r;
        return c;
    }

    // --- Wikipedia: "chi era Leonardo da Vinci", "cos'è un buco nero" ---
    private static Comando wiki(String s, String frase) {
        String r = cut(s, "chi e stato", "chi e stata", "chi erano", "chi era", "chi sono", "chi e", "che cos e", "che cosa e",
                "che cosa sono", "dimmi cos e", "dimmi che cos e", "spiegami cos e", "cos e", "cosa e", "cosa sono", "cos erano", "cosa erano", "cosa era", "che cosa era",
                "dimmi qualcosa su", "dimmi qualcosa di", "dimmi qualcosa sul", "dimmi qualcosa sulla", "dimmi qualcosa sugli",
                "parlami di", "parlami del", "parlami della", "parlami dello", "parlami dei", "parlami delle", "parlami degli",
                "cerca su wikipedia", "cerca in wikipedia", "wikipedia", "cosa dice wikipedia su", "cosa significa", "che significa",
                "cosa vuol dire", "che vuol dire", "spiegami", "spiegami cos e", "spiegami cosa e", "quando e nato", "quando e nata",
                "quando e morto", "quando e morta", "dove e nato", "dove e nata", "chi ha inventato", "chi ha scoperto",
                "chi ha scritto", "chi ha dipinto", "chi ha fondato", "qual e la capitale del", "qual e la capitale della",
                "qual e la capitale dell", "qual e la capitale di", "capitale del", "capitale della", "capitale di");
        if (r == null) return null;
        String q = cut2(r, "il", "lo", "la", "i", "gli", "le", "l", "un", "uno", "una", "dei", "degli", "delle", "del", "della");
        if (q.isEmpty() || q.equals("questo") || q.equals("questa") || q.equals("tu")) return null;
        // "chi ha inventato il telefono": cerco "telefono invenzione"; per le capitali cerco il paese
        Comando c = new Comando(Tipo.WIKI, frase);
        c.testo = q;
        return c;
    }

    // --- conversioni: "quanti dollari sono 50 euro", "10 miglia in chilometri", "cambio euro sterlina" ---
    private static Comando converti(String s, String frase) {
        Comando c = new Comando(Tipo.CONVERTI, frase);
        return Conversioni.capisci(s, false, c) ? c : null;
    }

    // --- domande: ora, data, meteo, impegni ---
    private static Comando domanda(String s, String frase) {
        String x = " " + s + " ";
        int giorno = x.contains(" domani ") ? 1 : 0;
        if (x.contains(" dopodomani ")) giorno = 2;
        Tipo t = null;
        if (s.matches("(dimmi )?(che|quale|qual|cosa) or[ae] (e|sono|sara|fa)( adesso| ora)?") || s.equals("dimmi l ora")
                || s.equals("ore") || s.equals("che ore sono") || s.equals("l ora") || s.equals("ora esatta")
                || s.matches("(mi )?(dici|sai dirmi|puoi dirmi|sapresti dirmi) (l ora|che ore sono|che ora e)")
                || s.matches("(sai|sapresti) (che ore sono|che ora e)") || s.matches("che or[ae] (abbiamo|facciamo|si e fatto|si sono fatte)")
                || s.matches("(quanto e|si e fatto|e) tardi") || s.matches("a che ora siamo") || s.equals("l ora esatta")
                || s.equals("che ore") || s.equals("ora attuale")) t = Tipo.ORA;
        else if (s.matches("(dimmi )?(che|quale|qual) (giorno|data) (e|siamo|abbiamo)( oggi)?") || s.equals("che giorno e oggi")
                || s.equals("quanti ne abbiamo oggi") || s.equals("quanti ne abbiamo") || s.equals("che data e oggi")
                || s.matches("oggi (che giorno|che data|quanti ne abbiamo) e?") || s.matches("oggi che (giorno|data) e")
                || s.matches("(dimmi|mi dici) (la data|che giorno e)( di oggi)?") || s.matches("(in )?che giorno (siamo|e)( oggi)?")
                || s.matches("che giorno della settimana (e|siamo)( oggi)?") || s.matches("che (mese|anno) (e|siamo)")
                || s.matches("(la )?data( di oggi)?")) t = Tipo.DATA;
        else if (x.contains(" tempo fa ") || x.contains(" meteo ") || x.contains(" piove ") || x.contains(" piovera ")
                || x.contains(" pioggia ") || x.contains(" temperatura ") || x.contains(" fa freddo ") || x.contains(" fa caldo ")
                || x.contains(" serve l ombrello ") || x.contains(" previsioni ") || x.contains(" com e il tempo ")
                || x.contains(" quanti gradi ") || x.contains(" ombrello ") || x.contains(" fara bel tempo ") || x.contains(" bel tempo ")
                || x.contains(" brutto tempo ") || x.contains(" tempo fara ") || x.contains(" nevica ") || x.contains(" nevichera ")
                || x.contains(" neve ") || s.matches("(c e|ci sara|esce|uscira) il sole( oggi| domani)?") || x.contains(" grandine ")
                || x.contains(" vento ") || x.contains(" temporale ") || x.contains(" afa ") || x.contains(" umidita ")) t = Tipo.METEO;
        else if (x.contains(" impegni ") || x.contains(" appuntamenti ") || x.contains(" agenda ") || x.contains(" calendario ")
                || s.matches("(cosa|che cosa) (ho|devo fare)( da fare)?( oggi| domani| dopodomani)?")
                || s.matches("ho (qualcosa|impegni|appuntamenti)( oggi| domani| dopodomani)?")
                || s.matches("(sono|saro) libero( oggi| domani| dopodomani)?")
                || x.contains(" prossimo impegno ") || x.contains(" prossimo appuntamento ")) t = Tipo.IMPEGNI;
        if (t == null) return null;
        Comando c = new Comando(t, frase);
        c.giorno = giorno;
        return c;
    }

    // --- chiamate ---
    private static Comando chiama(String s, String frase) {
        String r = cut(s, "chiama", "chiamami", "telefona", "telefonare", "chiamare", "fai una telefonata", "fai una chiamata",
                "fai partire una chiamata", "avvia una chiamata", "avvia la chiamata", "chiamata", "richiama", "componi", "fai il numero",
                "videochiama", "fammi parlare con", "metti in chiamata", "squilla", "fai uno squillo", "mettimi in contatto con",
                "mettimi in comunicazione con", "voglio parlare con", "devo parlare con", "prova a chiamare", "prova a telefonare",
                "fammi chiamare", "fammi telefonare", "telefonami", "chiamalo", "chiamala", "fai partire la chiamata",
                "chiamo", "telefono a", "fai una chiamatina a", "dai un colpo di telefono a", "dai un colpo a", "fai un colpo di telefono a",
                "contatta", "parlare con", "chiamare a", "telefonare a", "chiamata a", "fai una chiamata veloce a");
        if (r == null) {
            // "telefono a mamma", "mamma chiamala"
            if (s.endsWith(" chiamala") || s.endsWith(" chiamalo")) r = s.substring(0, s.lastIndexOf(' '));
            else return null;
        }
        r = cut2(r, "subito", "un attimo", "velocemente", "di nuovo", "ancora", "per me", "adesso", "ora");
        r = cut2(r, "a", "al", "alla", "allo", "ai", "agli", "il", "la", "lo", "i", "con", "da", "per");
        r = cut2(r, "numero", "il numero");
        r = senzaCode(r);
        r = taglia(r, " sul cellulare", " al cellulare", " a casa", " sul fisso", " per favore", " subito", " adesso",
                " ora", " su whatsapp", " col vivavoce", " in vivavoce");
        if (r.isEmpty()) return null;
        Comando c = new Comando(Tipo.CHIAMA, frase);
        String n = cifre(r, Voce::numero);
        if (n != null && n.replace("+", "").length() >= 3) c.numero = n; else c.chi = r;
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
                {"rispondi a", null}, {"manda un messaggino", null}, {"invia un messaggino", null}, {"mandagli un whatsapp", WA},
                {"mandale un messaggio", null}, {"scrivile", null}, {"manda un vocale", WA}, {"messaggia", null},
                {"di", null}, {"dici", null}, {"avvisa", null}, {"rispondi", null}, {"fai sapere", null}, {"comunica", null}};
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
        String r = cut(s, "apri", "aprimi", "avvia", "lancia", "fai partire l app", "vai su", "vai in", "apri l app", "apri app",
                "aprire", "accedi a", "entra in", "entra su", "mostrami", "fammi vedere", "portami su", "voglio aprire",
                "voglio usare", "usa", "metti", "avviami", "lanciami");
        if (r == null) return null;
        r = cut2(r, "l app", "app", "l applicazione", "applicazione", "il", "la", "lo", "l");
        r = senzaCode(r);
        if (r.isEmpty()) return null;
        Comando c = new Comando(Tipo.APRI, frase);
        c.chi = r;
        return c;
    }

    // --- musica e volume ---
    private static Comando musica(String s, String frase) {
        String[] pausa = {"pausa", "metti in pausa", "metti pausa", "fai pausa", "ferma", "ferma la musica", "fermati", "stop",
                "basta musica", "basta", "stoppa", "interrompi", "silenzio", "spegni la musica", "togli la musica", "zitto",
                "spegni", "metti in pausa la musica", "pausa musica", "ferma tutto", "ferma la riproduzione", "spegni l audio",
                "metti pausa alla musica", "abbassa tutto", "muto"};
        String[] play = {"play", "continua", "continua riproduzione", "continua la riproduzione", "continua la musica",
                "riprendi", "riprendi la musica", "riprendi la riproduzione", "riproduci", "fai ripartire", "riparti", "metti la musica",
                "fai partire la musica", "accendi la musica", "musica", "metti musica", "suona", "vai", "via", "fai partire",
                "metti play", "premi play", "togli la pausa", "togli pausa", "rimetti la musica", "fammi sentire la musica",
                "metti un po di musica", "un po di musica", "voglio la musica", "voglio ascoltare la musica", "avvia la musica",
                "fai suonare", "riaccendi la musica", "continua ad ascoltare", "musica per favore", "riprendi da dove eri",
                "ascoltare la musica", "ascoltare musica", "sentire la musica", "sentire musica", "ascoltare un po di musica"};
        String[] avanti = {"avanti", "prossima", "prossima canzone", "canzone successiva", "brano successivo", "successiva",
                "salta", "salta canzone", "salta questa", "salta questo", "cambia canzone", "cambia", "cambia brano", "next",
                "prossimo brano", "prossimo", "vai avanti", "passa alla prossima", "passa avanti", "la prossima", "metti la prossima",
                "questa non mi piace", "salta il brano", "skip", "dopo", "successivo", "prossima traccia", "traccia successiva"};
        String[] indietro = {"indietro", "torna indietro", "precedente", "canzone precedente", "brano precedente",
                "quella di prima", "rimetti quella di prima", "vai indietro", "metti la precedente", "la precedente",
                "torna alla precedente", "traccia precedente", "rimettila", "ricomincia", "ricominciala", "da capo", "riascolta"};
        String[] su = {"alza il volume", "alza volume", "volume su", "piu forte", "alza", "alza un po", "alza la musica",
                "alza un po il volume", "non sento", "non si sente", "aumenta il volume", "aumenta volume", "volume piu alto",
                "metti piu forte", "piu volume", "alzala"};
        String[] giu = {"abbassa il volume", "abbassa volume", "volume giu", "piu piano", "abbassa", "abbassa un po",
                "abbassa la musica", "abbassa un po il volume", "troppo forte", "e troppo forte", "diminuisci il volume",
                "diminuisci volume", "volume piu basso", "metti piu piano", "meno volume", "abbassala"};
        pausa = unisci(pausa, "stop alla musica", "stop musica", "metti la musica in pausa", "fermati con la musica", "ferma la canzone",
                "pausa la canzone", "stoppa la musica", "metti in pausa la canzone", "ferma un attimo", "pausa un attimo", "aspetta un attimo",
                "fermala", "stoppala", "mettila in pausa");
        play = unisci(play, "metti su qualcosa", "fai andare la musica", "parti con la musica", "metti un po di musica", "un po di musica",
                "rimettila", "fai ripartire la canzone", "riprendi la canzone", "continua la canzone", "metti qualcosa", "metti su la musica",
                "dai la musica", "accendi lo stereo", "fai partire la riproduzione", "voglio sentire la musica", "ripartire", "ripartiamo");
        avanti = unisci(avanti, "vai avanti di una canzone", "skippa", "skippala", "un altra canzone", "un altra", "questa non mi piace cambia",
                "avanti con la prossima", "la prossima canzone", "salta la canzone", "salta avanti", "passa alla successiva", "metti un altra canzone",
                "cambia pezzo", "pezzo successivo", "la successiva", "passa oltre", "next song");
        indietro = unisci(indietro, "torna alla canzone di prima", "torna indietro di una canzone", "la canzone di prima", "ricomincia la canzone",
                "torna alla precedente", "rimettila da capo", "da capo", "ricominciala", "ricomincia", "torna a quella di prima", "il pezzo di prima",
                "rimetti la canzone di prima", "di nuovo questa canzone");
        su = unisci(su, "metti piu alto", "non sento niente alza", "non si sente niente", "non sento", "volume su", "sentire piu forte",
                "alza un po", "piu alto", "alzala", "alza di piu", "volume al massimo", "a palla", "piu volume", "alza tutto");
        giu = unisci(giu, "metti piu basso", "un po piu piano", "piu basso", "abbassala", "abbassa di piu", "volume al minimo", "meno forte",
                "fai piano", "un po meno forte", "troppo alto");
        Tipo t = null;
        if (inList(s, pausa)) t = Tipo.PAUSA;
        else if (inList(s, play)) t = Tipo.PLAY;
        else if (inList(s, avanti)) t = Tipo.AVANTI;
        else if (inList(s, indietro)) t = Tipo.INDIETRO;
        else if (inList(s, su)) t = Tipo.VOLUME_SU;
        else if (inList(s, giu)) t = Tipo.VOLUME_GIU;
        return t == null ? null : new Comando(t, frase);
    }

    private static String[] unisci(String[] a, String... b) {
        String[] out = java.util.Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    /** La frase è uno dei comandi, al massimo seguito da "la musica"/"la canzone"/"per favore". */
    private static boolean inList(String s, String[] list) {
        String x = taglia(s, " la musica", " musica", " la canzone", " canzone", " il brano", " la riproduzione");
        for (String l : list) if (s.equals(l) || x.equals(l)) return true;
        return false;
    }

    // --- timer ---
    private static Comando timer(String s, String frase) {
        String r = cut(s, "imposta un timer", "imposta il timer", "metti un timer", "metti il timer", "fai partire un timer",
                "fai partire il timer", "avvia un timer", "avvia il timer", "fammi un timer", "crea un timer", "parti con un timer",
                "timer", "un timer", "il timer", "avvisami tra", "avvisami fra", "ricordamelo tra", "ricordamelo fra",
                "conto alla rovescia", "metti un conto alla rovescia", "fai un conto alla rovescia", "sveglia tra", "sveglia fra",
                "svegliami tra", "svegliami fra", "cronometrami", "cronometra", "fammi sapere tra", "fammi sapere fra",
                "dimmi quando sono passati", "dimmi quando passano", "dimmi quando passa", "fai suonare tra", "fai suonare fra",
                "suona tra", "suona fra", "imposta il conto alla rovescia", "imposta un conto alla rovescia", "conta",
                "avviami un timer", "dammi un timer", "fammi partire un timer", "metti un timer da", "timer da", "timer per",
                "fai partire un conto alla rovescia", "chiamami tra", "chiamami fra", "avvertimi tra", "avvertimi fra",
                "fra", "tra", "aspetta");
        if (r == null) {
            // "cinque minuti di timer", "dieci minuti timer"
            String t = taglia(s, " di timer", " timer", " di conto alla rovescia");
            if (!t.equals(s) && durata(t) > 0) r = t;
        }
        if (r == null) return null;
        r = cut2(r, "di", "da", "per", "tra", "fra", "a");
        // "dieci minuti per la pasta": la durata e poi a cosa serve
        r = r.replaceAll(" (per|che) (la|il|lo|le|i|gli|un|una) .*$", "").replaceAll(" per (cuocere|fare|finire|studiare|riposare) .*$", "");
        int sec = durata(r);
        if (sec <= 0) return null;
        Comando c = new Comando(Tipo.TIMER, frase);
        c.secondi = sec;
        return c;
    }

    /** "cinque minuti e trenta secondi", "un ora e mezza", "mezz ora", "un quarto d ora", "90 secondi". */
    static int durata(String s) { return durata(s, false); }

    /** [esatta]: ogni parola deve far parte della durata (per separarla dal testo di un promemoria). */
    static int durata(String s, boolean esatta) {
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
            } else if (!numero.isEmpty() || esatta) {
                return -1; // parola sconosciuta in mezzo a un numero
            }
        }
        if (esatta && !numero.isEmpty()) return -1;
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
                "crea una sveglia", "aggiungi una sveglia", "programma la sveglia", "programma una sveglia", "mettimi la sveglia",
                "mettimi una sveglia", "sveglia", "svegliami", "una sveglia", "la sveglia", "fammi svegliare", "devo svegliarmi",
                "voglio svegliarmi", "mi devo svegliare", "mi voglio svegliare", "svegliarmi", "mi sveglio", "alzarmi",
                "mi devo alzare", "chiamami", "devo alzarmi", "voglio alzarmi", "mi alzo", "punta una sveglia",
                "crea una sveglia per", "sveglia domattina", "sveglia per domani", "metti una sveglia per");
        if (r != null && s.startsWith("chiamami") && !(" " + r + " ").contains(" alle ")) return null;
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
        if (s.matches("\\d{1,6}")) return Integer.parseInt(s);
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
        if (w.equals("mille")) return 1000;
        if (w.startsWith("mille")) { int r = parola(w.substring(5)); return r < 0 ? -1 : 1000 + r; }
        int mila = w.indexOf("mila");
        if (mila > 0) {
            int left = parola(w.substring(0, mila));
            String rest = w.substring(mila + 4);
            int right = rest.isEmpty() ? 0 : parola(rest);
            return left < 2 || right < 0 ? -1 : left * 1000 + right;
        }
        if (w.equals("cento")) return 100;
        if (w.startsWith("cento")) { int r = parola(w.substring(5)); return r < 0 ? -1 : 100 + r; }
        int cento = w.indexOf("cento");
        if (cento > 0) {
            int left = parola(w.substring(0, cento));
            String rest = w.substring(cento + 5);
            int right = rest.isEmpty() ? 0 : parola(rest);
            return left < 2 || left > 9 || right < 0 ? -1 : left * 100 + right;
        }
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
    static String cut2(String s, String... words) {
        String r = cut(s, words);
        return r == null ? s : r;
    }

    static String taglia(String s, String... suffissi) {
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
        // suona uguale: doppie, h, k/j/y… ("dalla cina" ≈ "Aleccina", "Kevin" ≈ "chevin")
        String ak = chiave(ac), bk = chiave(bc);
        int kd = lev(ak, bk), km = Math.max(ak.length(), bk.length());
        if (km >= 5 && kd <= km / 4) punti = Math.max(punti, 86 - kd * 5);
        return Math.min(punti, 96);
    }

    /** Chiave "come suona" di un nome scritto attaccato: niente doppie né h, k→c, j/y→i, w→v. */
    static String chiave(String s) {
        String t = s.replace("ch", "c").replace("gh", "g").replace("h", "").replace('k', 'c').replace('j', 'i')
                .replace('y', 'i').replace('w', 'v').replace("x", "cs").replace("q", "c");
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < t.length(); i++) if (i == 0 || t.charAt(i) != t.charAt(i - 1)) b.append(t.charAt(i));
        return b.toString();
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
