package it.chobady.satori;

import it.chobady.satori.Voce.Comando;
import it.chobady.satori.Voce.Tipo;

/**
 * Frasi per le tue app: Opifex (cose da fare, segna come fatto), Dimmispensa (scadenze),
 * Salvadanaio (quanto ho speso, nuova spesa), Linguanki (parola del giorno, quiz) e le routine.
 * Riceve la frase già normalizzata (minuscole, senza accenti né punteggiatura).
 */
final class VoceApp {

    private VoceApp() { }

    // ------------------------------------------------------------------ italiano

    static Comando it(String s, String frase) {
        String x = " " + s + " ";
        Comando c;

        // --- domanda diretta all'intelligenza artificiale sul telefono ---
        String ai = Voce.cut(s, "chiedi all intelligenza artificiale", "chiedi all ia", "chiedi alla ia", "chiedi all ai", "chiedi a qwen",
                "chiedi al cervello", "intelligenza artificiale", "domanda per l ia", "ehi ia", "ia");
        if (ai != null && !ai.isEmpty()) {
            c = new Comando(Tipo.AI, frase);
            c.testo = ai;
            return c;
        }

        // --- Opifex: segna come fatto ---
        String r = Voce.cut(s, "segna come fatto", "segna come fatta", "segna come fatti", "segna come completato",
                "segna come completata", "segnami come fatto", "metti come fatto", "metti fatto", "segna fatto", "segna fatta",
                "spunta", "completa", "ho completato", "ho finito di", "ho fatto", "fatto", "fatta");
        if (r != null) {
            r = Voce.taglia(r, " come fatto", " come fatta", " in opifex", " su opifex", " su opifex");
            r = Voce.cut2(r, "il", "lo", "la", "l", "i", "gli", "le", "di", "anche");
            if (!r.isEmpty() && !r.matches("(tutto|niente|bene|male|cosa|questo|quello)")) {
                c = new Comando(Tipo.FATTO, frase);
                c.testo = r;
                return c;
            }
            if (s.startsWith("segna") || s.startsWith("spunta")) return null;
        }

        // --- Opifex: cose da fare ---
        if (s.matches("(dimmi |leggimi |leggi |quali sono )?(le )?(mie )?cose da fare( di oggi| per oggi| oggi)?")
                || s.matches("(cosa|che cosa) (c e|ho|mi resta|resta|devo ancora fare|ho ancora) (da fare )?(in|su) opifex( oggi)?")
                || s.matches("(cosa|che cosa) (mi resta|resta|devo ancora|ho ancora) da fare( oggi)?")
                || s.matches("(il |qual e il |dimmi il )?(mio )?focus( di oggi| per oggi)?")
                || s.matches("(la )?lista (delle )?cose da fare") || s.equals("opifex oggi") || s.equals("cosa dice opifex")) {
            return new Comando(Tipo.DA_FARE, frase);
        }

        // --- Dimmispensa: scadenze ---
        if (x.contains(" scade ") || x.contains(" scadono ") || x.contains(" scadenza ") || x.contains(" scadenze ")
                || x.contains(" sta per scadere ") || x.contains(" stanno per scadere ") || x.contains(" scaduto ")
                || x.contains(" scaduta ") || x.contains(" scaduti ") || x.contains(" scadute ")) {
            if (x.contains(" carta ") || x.contains(" garanzia ") || x.contains(" bolletta ") || x.contains(" abbonamento ")) return null;
            c = new Comando(Tipo.SCADENZE, frase);
            c.testo = x.contains(" frigo ") || x.contains(" frigorifero ") ? "frigo" : x.contains(" freezer ") || x.contains(" congelatore ")
                    ? "freezer" : x.contains(" dispensa ") ? "dispensa" : null;
            return c;
        }

        // --- Salvadanaio: domande sui soldi ---
        if (s.matches("quanto (ho|abbiamo) (gia )?speso( finora| fino ad ora| fin qui)?( questo mese| in questo periodo| nel periodo| oggi| ad oggi)?")
                || s.matches("quanti soldi (ho )?speso( questo mese| oggi)?")) {
            c = new Comando(Tipo.SPESO, frase);
            c.testo = x.contains(" oggi ") && !x.contains(" ad oggi ") ? "oggi" : "speso";
            return c;
        }
        if (s.matches("quanto (mi|ci) (resta|rimane)( da spendere)?( questo mese| per il mese| nel budget)?")
                || s.matches("quanto (budget|soldi) (mi )?(resta|rimane|ho)( questo mese)?") || s.matches("(com e|come va) (il )?budget")
                || s.matches("come sono messo( con i soldi| col budget| con il budget| a soldi)?") || s.equals("budget")
                || s.equals("salvadanaio") || s.equals("situazione soldi")) {
            c = new Comando(Tipo.SPESO, frase);
            c.testo = "resta";
            return c;
        }
        if (s.matches("quanto posso (ancora )?spendere( oggi| al giorno| ogni giorno)?")) {
            c = new Comando(Tipo.SPESO, frase);
            c.testo = "giorno";
            return c;
        }

        // --- Salvadanaio: nuova spesa ("segna 12 euro di pizza", "ho speso 30 euro al supermercato") ---
        if ((c = spesa(s, frase, false)) != null) return c;

        // --- Linguanki ---
        String lingua = linguaIn(s);
        if (s.matches("(dimmi |dammi |qual e |insegnami )?(la )?parola del giorno( in [a-z]+| di [a-z]+)?")
                || s.matches("(dimmi|dammi|insegnami) una parola( nuova)?( in [a-z]+| di [a-z]+| [a-z]+)?")
                || s.matches("parola (cinese|giapponese|tedesca|inglese|francese|spagnola|coreana) del giorno")) {
            if (s.startsWith("dimmi una parola") && lingua == null) return null; // "dimmi una parola" senza lingua: no
            c = new Comando(Tipo.LINGUA_PAROLA, frase);
            c.chi = lingua;
            return c;
        }
        if (s.matches("(fammi |facciamo |famo |inizia |avvia |fai )?(un |il )?quiz( di| in| su| del)?( [a-z]+)?")
                || s.matches("(interrogami|interroga mi|allenami|ripassiamo|ripasso|fammi ripassare|facciamo ripasso)( di| in| su| sul| con il| col| il| la)?( [a-z]+)?")) {
            if (lingua == null && !s.matches("(fammi |facciamo |inizia |avvia |fai )?(un |il )?quiz")
                    && !s.matches("(interrogami|allenami|ripassiamo|ripasso|fammi ripassare)")) return null;
            c = new Comando(Tipo.LINGUA_QUIZ, frase);
            c.chi = lingua;
            return c;
        }

        // --- routine ---
        r = Voce.cut(s, "avvia la routine", "avvia routine", "fai la routine", "lancia la routine", "parti con la routine",
                "inizia la routine", "esegui la routine", "metti la routine", "routine");
        if (r != null && !r.isEmpty()) {
            c = new Comando(Tipo.ROUTINE, frase);
            c.chi = Voce.cut2(r, "di", "del", "della", "per");
            return c;
        }
        return null;
    }

    /** "cinese", "giapponese"… se nella frase c'è una lingua; null se no. */
    static String linguaIn(String s) {
        String x = " " + s + " ";
        String[][] l = {{"cinese", "cinese"}, {"mandarino", "cinese"}, {"giapponese", "giapponese"}, {"tedesco", "tedesco"},
                {"tedesca", "tedesco"}, {"inglese", "inglese"}, {"francese", "francese"}, {"spagnolo", "spagnolo"},
                {"spagnola", "spagnolo"}, {"coreano", "coreano"}, {"coreana", "coreano"}, {"russo", "russo"}, {"portoghese", "portoghese"},
                {"chinese", "cinese"}, {"japanese", "giapponese"}, {"german", "tedesco"}, {"french", "francese"}, {"spanish", "spagnolo"},
                {"korean", "coreano"}};
        for (String[] w : l) if (x.contains(" " + w[0] + " ")) return w[1];
        return null;
    }

    /** Importo seguito da "euro"; il resto dopo diventa la descrizione. */
    static Comando spesa(String s, String frase, boolean en) {
        String r = en
                ? Voce.cut(s, "log an expense of", "log", "add an expense of", "add expense", "i spent", "i paid", "spent", "paid", "expense of", "new expense")
                : Voce.cut(s, "segna una spesa di", "segnami una spesa di", "aggiungi una spesa di", "nuova spesa di", "spesa di",
                "segna", "segnami", "aggiungi", "registra", "metti", "ho speso", "ho pagato", "ho appena speso", "ho appena pagato",
                "nuova spesa", "annota una spesa di");
        if (r == null || r.isEmpty()) return null;
        String[] w = r.split(" ");
        int e = -1;
        for (int i = 0; i < w.length; i++) {
            if (w[i].equals("euro") || w[i].equals("euri") || w[i].equals("euros") || w[i].equals("eur")) { e = i; break; }
        }
        if (e <= 0) return null;
        double v = Double.NaN;
        for (int inizio = 0; inizio < e; inizio++) {
            String n = join(w, inizio, e);
            v = Conversioni.leggi(n, en);
            if (Double.isNaN(v) && !en && n.matches("\\d+ \\d{2}")) v = Double.parseDouble(n.replace(' ', '.'));
            if (!Double.isNaN(v)) {
                if (inizio > 0 && !join(w, 0, inizio).matches("(una spesa di|una spesa da|spesa di|per|di|tipo|circa)")) return null;
                break;
            }
        }
        if (Double.isNaN(v) || v <= 0 || v > 100000) return null;
        int dopo = e + 1;
        // "12 euro e 50"
        if (dopo + 1 < w.length + 1 && dopo < w.length && (w[dopo].equals("e") || w[dopo].equals("and")) && dopo + 1 < w.length) {
            int cent = en ? VoceEn.numero(w[dopo + 1]) : Voce.numero(w[dopo + 1]);
            if (cent >= 0 && cent < 100) { v += cent / 100.0; dopo += 2; if (dopo < w.length && w[dopo].matches("centesimi|cents")) dopo++; }
        }
        String cosa = join(w, dopo, w.length);
        cosa = en ? Voce.cut2(cosa, "for", "on", "at", "in", "of") : Voce.cut2(cosa, "di", "per", "al", "alla", "allo", "da", "dal", "dalla", "in", "a", "nel", "nella", "su");
        Comando c = new Comando(Tipo.SPESA, frase);
        c.valore = Math.round(v * 100) / 100.0;
        c.testo = cosa;
        return c;
    }

    private static String join(String[] w, int from, int to) {
        StringBuilder b = new StringBuilder();
        for (int i = Math.max(0, from); i < Math.min(w.length, to); i++) { if (b.length() > 0) b.append(' '); b.append(w[i]); }
        return b.toString();
    }

    // ------------------------------------------------------------------ inglese

    static Comando en(String s, String frase) {
        String x = " " + s + " ";
        Comando c;
        String ai = Voce.cut(s, "ask the ai", "ask ai", "hey ai", "ask qwen");
        if (ai != null && !ai.isEmpty()) {
            c = new Comando(Tipo.AI, frase);
            c.testo = ai;
            return c;
        }
        String r = Voce.cut(s, "mark", "check off", "tick off", "i finished", "i did", "i ve done", "done with", "complete");
        if (r != null) {
            r = Voce.taglia(r, " as done", " as complete", " as completed", " done", " off", " in opifex");
            r = Voce.cut2(r, "the", "my");
            if (!r.isEmpty() && !r.matches("(it|that|this|everything)")) {
                c = new Comando(Tipo.FATTO, frase);
                c.testo = r;
                return c;
            }
        }
        if (s.matches("(what s|what is|whats|read|read me|tell me)? ?(on )?my (to do|todo|to-do) list( for today| today)?")
                || s.matches("what (do i|else do i) (still )?have to do( today)?") || s.matches("(my |today s )focus( for today)?|focus for today")
                || s.matches("what s left to do( today)?") || s.equals("to do list") || s.equals("my tasks")) {
            return new Comando(Tipo.DA_FARE, frase);
        }
        if (x.contains(" expire ") || x.contains(" expires ") || x.contains(" expiring ") || x.contains(" expired ") || x.contains(" goes bad ")) {
            c = new Comando(Tipo.SCADENZE, frase);
            c.testo = x.contains(" fridge ") ? "frigo" : x.contains(" freezer ") ? "freezer" : x.contains(" pantry ") ? "dispensa" : null;
            return c;
        }
        if (s.matches("how much (have i|did i|i ve) (spent|spend)( so far)?( this month| today)?")) {
            c = new Comando(Tipo.SPESO, frase);
            c.testo = x.contains(" today ") ? "oggi" : "speso";
            return c;
        }
        if (s.matches("how much (money |budget )?(is |do i have )?(left|remaining)( this month)?( in my budget)?") || s.matches("how s my budget")) {
            c = new Comando(Tipo.SPESO, frase);
            c.testo = "resta";
            return c;
        }
        if (s.matches("how much can i (still )?spend( today| per day)?")) {
            c = new Comando(Tipo.SPESO, frase);
            c.testo = "giorno";
            return c;
        }
        if ((c = spesa(s, frase, true)) != null) return c;
        String lingua = linguaIn(s);
        if (s.matches("(what s |tell me |give me )?(the )?word of the day( in [a-z]+)?") || s.matches("teach me a ([a-z]+ )?word( in [a-z]+)?")) {
            c = new Comando(Tipo.LINGUA_PAROLA, frase);
            c.chi = lingua;
            return c;
        }
        if (s.matches("(quiz me|give me a quiz|let s do a quiz|start a quiz|test me)( on| in)?( [a-z]+)?")) {
            c = new Comando(Tipo.LINGUA_QUIZ, frase);
            c.chi = lingua;
            return c;
        }
        r = Voce.cut(s, "start the routine", "start routine", "run the routine", "run routine", "routine");
        if (r != null && !r.isEmpty()) {
            c = new Comando(Tipo.ROUTINE, frase);
            c.chi = r;
            return c;
        }
        return null;
    }
}
