package it.chobady.satori;

/** Il quiz a voce: la risposta detta va bene se somiglia a uno dei significati della carta. */
final class Quiz {

    private Quiz() { }

    private static String pulita(String s) {
        String t = Voce.norm(s);
        t = Voce.cut2(t, "vuol dire", "vuole dire", "significa", "e", "forse", "credo", "penso", "secondo me", "it means", "means", "it s");
        t = Voce.cut2(t, "il", "lo", "la", "l", "i", "gli", "le", "un", "uno", "una", "to", "the", "a", "an");
        return t.trim();
    }

    static boolean giusta(String risposta, String significato) {
        String r = pulita(risposta);
        if (r.isEmpty()) return false;
        for (String parte : significato.split("[,;/()\\n]| o | oppure ")) {
            String p = pulita(parte);
            if (p.isEmpty()) continue;
            if (p.equals(r)) return true;
            if (Voce.somiglianza(r, p) >= 82) return true;
            if (p.length() >= 4 && (" " + r + " ").contains(" " + p + " ")) return true;
            if (r.length() >= 4 && (" " + p + " ").contains(" " + r + " ") && r.length() * 2 >= p.length()) return true;
        }
        return false;
    }
}
