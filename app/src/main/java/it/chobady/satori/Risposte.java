package it.chobady.satori;

/**
 * Le risposte brevi dentro una conversazione con l'assistente: «sì», «no», «il secondo», «Marco Rossi»,
 * e i seguiti come «e domani?» o «e in sterline?». Italiano e inglese. Niente Android: si prova coi test.
 */
final class Risposte {

    private Risposte() { }

    static final int SI = 1, NO = 0, BOH = -1;

    private static String pulito(String s) {
        String t = Voce.norm(s);
        for (String p : new String[]{"ehi satori", "ok satori", "satori", "allora", "beh", "mah", "si grazie", "well", "um", "uh"}) {
            String r = Voce.cut(t, p);
            if (r != null && !r.isEmpty()) t = r;
        }
        return t.replaceAll("\\s+(grazie|per favore|please|thanks)$", "").trim();
    }

    /** Sì / no / non lo so. */
    static int siNo(String frase) {
        String s = pulito(frase);
        String[] si = {"si", "sì", "certo", "certamente", "ok", "okay", "va bene", "esatto", "giusto", "confermo", "conferma",
                "procedi", "vai", "vai pure", "fallo", "chiama", "chiamalo", "chiamala", "chiama pure", "manda", "mandalo",
                "invia", "invialo", "si si", "si chiama", "si manda", "perfetto", "d accordo", "yes", "yeah", "yep", "sure",
                "of course", "do it", "go ahead", "send", "send it", "call", "call them", "correct", "right", "ok go", "subito"};
        String[] no = {"no", "no no", "annulla", "annullare", "lascia stare", "lascia perdere", "niente", "non fa niente",
                "stop", "ferma", "fermati", "aspetta", "non chiamare", "non mandare", "non inviare", "no grazie", "sbagliato",
                "ho sbagliato", "nope", "cancel", "never mind", "nevermind", "don t", "do not", "wait", "wrong", "no thanks"};
        // le parole "sì/no" valgono anche se segue altro ("sì, chiama"); i verbi solo da soli ("chiama", non "chiama mamma")
        String[] siInizio = {"si", "sì", "certo", "ok", "okay", "va bene", "esatto", "confermo", "yes", "yeah", "yep", "sure", "perfetto"};
        for (String x : no) if (s.equals(x) || s.startsWith(x + " ")) return NO;
        for (String x : si) if (s.equals(x)) return SI;
        for (String x : siInizio) if (s.startsWith(x + " ")) return SI;
        return BOH;
    }

    /** «il secondo», «terzo», «quello di prima»… → indice (0..n-1), oppure -1. */
    static int ordinale(String frase, int n) {
        String s = pulito(frase);
        s = Voce.cut2(s, "il", "la", "lo", "quello", "quella", "l", "the", "number", "numero", "opzione", "option");
        s = Voce.cut2(s, "numero", "number");
        String[][] ord = {
                {"primo", "prima", "uno", "1", "first", "one", "1st"},
                {"secondo", "seconda", "due", "2", "second", "two", "2nd"},
                {"terzo", "terza", "tre", "3", "third", "three", "3rd"},
                {"quarto", "quarta", "quattro", "4", "fourth", "four", "4th"},
                {"quinto", "quinta", "cinque", "5", "fifth", "five", "5th"}};
        for (int i = 0; i < ord.length; i++) for (String w : ord[i]) if (s.equals(w) || s.startsWith(w + " ")) return i < n ? i : -1;
        if (s.equals("ultimo") || s.equals("ultima") || s.equals("last") || s.equals("the last one") || s.equals("last one")) return n - 1;
        return -1;
    }

    /** Sceglie tra le opzioni per posizione («il secondo») o per nome («Marco Rossi», «WhatsApp»). -1 se non è chiaro. */
    static int scelta(String frase, String[] opzioni) {
        int o = ordinale(frase, opzioni.length);
        if (o >= 0) return o;
        String s = pulito(frase);
        // WhatsApp e SMS: il riconoscimento li scrive in mille modi ("what's up", "uozzap", "esse emme esse"…)
        String compatto = Voce.cut2(s, "su", "con", "via", "per", "on", "by", "un", "una", "in").replace(" ", "");
        for (int i = 0; i < opzioni.length; i++) {
            String op = Voce.norm(opzioni[i]);
            if (op.equals("whatsapp") && compatto.matches("(wh?|u|v)(h?o|a)(t|tt|z|zz)?s*(ap+|up+|sap+|zap+|ab+)(p)?(e|o)?")) return i;
            if (op.equals("sms") && compatto.matches("(sms|essemmeesse|esseemmeesse|essemmesse|messaggio|messaggino|messaggionormale|textmessage|text|testo|sms?normale)")) return i;
        }
        s = Voce.cut2(s, "chiama", "a", "il", "la", "lo", "con", "su", "via", "call", "on", "by");
        int best = -1, bestScore = 0, second = 0;
        for (int i = 0; i < opzioni.length; i++) {
            int sc = Voce.somiglianza(s, opzioni[i]);
            if (sc > bestScore) { second = bestScore; bestScore = sc; best = i; }
            else if (sc > second) second = sc;
        }
        return bestScore >= 75 && bestScore - second >= 6 ? best : -1;
    }

    /** Seguito di una domanda di prima: «e domani?» → 1, «e dopodomani?» → 2, «e oggi?» → 0; -1 se non lo è. */
    static int giornoSeguito(String frase) {
        String s = pulito(frase);
        s = Voce.cut2(s, "e", "and", "invece", "what about", "how about");
        s = Voce.taglia(s, " invece", " instead");
        switch (s) {
            case "domani": case "per domani": case "tomorrow": case "for tomorrow": return 1;
            case "dopodomani": case "per dopodomani": case "the day after tomorrow": case "day after tomorrow": return 2;
            case "oggi": case "per oggi": case "today": case "for today": return 0;
            default: return -1;
        }
    }

    /** «e in sterline?», «in dollari», «and in pounds?» → codice dell'unità (GBP, USD…), oppure null. */
    static String unitaSeguito(String frase) {
        String s = pulito(frase);
        s = Voce.cut2(s, "e", "and", "invece");
        String r = Voce.cut(s, "in", "a", "to", "into");
        if (r == null) return null;
        return Conversioni.codice(r);
    }
}
