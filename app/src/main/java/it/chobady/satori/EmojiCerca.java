package it.chobady.satori;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Cerca un'emoji con una parola, in italiano o in inglese ("natale", "aereo", "cane", "party", "regalo"…).
 * Le parole vengono da Unicode CLDR (tramite emojibase): per ogni emoji il nome italiano, le parole chiave
 * italiane e quelle inglesi. Java puro: si prova anche sul computer.
 */
final class EmojiCerca {

    private EmojiCerca() { }

    static final class Riga {
        final String emoji;
        final String[] nome;      // parole del nome italiano
        final String nomeIntero;
        final String[] chiavi;    // parole chiave italiane (anche di più parole)
        final String[] inglese;   // nome e parole chiave inglesi
        final int ordine;

        Riga(String emoji, String nome, String[] chiavi, String[] inglese, int ordine) {
            this.emoji = emoji;
            this.nomeIntero = nome;
            this.nome = nome.split(" ");
            this.chiavi = chiavi;
            this.inglese = inglese;
            this.ordine = ordine;
        }
    }

    /** Legge il file: emoji, nome, chiavi italiane separate da |, chiavi inglesi separate da |. */
    static List<Riga> leggi(Reader in) throws IOException {
        List<Riga> l = new ArrayList<>();
        BufferedReader b = new BufferedReader(in);
        String r;
        while ((r = b.readLine()) != null) {
            String[] p = r.split("\t", -1);
            if (p.length < 4 || p[0].isEmpty()) continue;
            l.add(new Riga(p[0], p[1], p[2].isEmpty() ? new String[0] : p[2].split("\\|"),
                    p[3].isEmpty() ? new String[0] : p[3].split("\\|"), l.size()));
        }
        return l;
    }

    /** Le emoji più adatte alla ricerca, dalla migliore; al massimo {@code max}. */
    static List<String> cerca(List<Riga> dati, String domanda, int max) {
        String q = Voce.norm(domanda);
        List<String> out = new ArrayList<>();
        if (q.isEmpty() || dati == null) return out;
        String[] parole = q.split(" ");
        List<long[]> punti = new ArrayList<>(); // {punteggio, indice}
        for (int i = 0; i < dati.size(); i++) {
            Riga r = dati.get(i);
            int tot = 0;
            boolean tutte = true;
            for (String w : parole) {
                int p = punteggio(r, w);
                if (p == 0) { tutte = false; break; }
                tot += p;
            }
            if (!tutte) continue;
            if (r.nomeIntero.equals(q)) tot += 200;
            else if (r.nomeIntero.startsWith(q)) tot += 40;
            for (String k : r.chiavi) if (k.equals(q)) { tot += 60; break; }
            punti.add(new long[]{tot, i});
        }
        Collections.sort(punti, (a, b) -> a[0] != b[0] ? Long.compare(b[0], a[0]) : Long.compare(a[1], b[1]));
        // se ci sono risultati buoni, via quelli presi solo perché la parola sta dentro un'altra ("mare" in "fumare")
        boolean buoni = false;
        for (long[] p : punti) if (p[0] >= 30 * parole.length) { buoni = true; break; }
        if (buoni) punti.removeIf(p -> p[0] < 30 * parole.length);
        // prima quella che Satori sceglierebbe da solo per questa parola ("mare" → 🏖️, "londra" → 🇬🇧)
        String scelta = Conto.emojiDi(q);
        if (scelta != null) out.add(scelta);
        for (long[] p : punti) {
            if (out.contains(dati.get((int) p[1]).emoji)) continue;
            if (out.size() >= max) break;
            out.add(dati.get((int) p[1]).emoji);
        }
        return out;
    }

    private static int punteggio(Riga r, String w) {
        int best = 0;
        for (String x : r.nome) if (x.equals(w)) return 100;
        for (String k : r.chiavi) {
            if (k.equals(w)) best = Math.max(best, 90);
            else for (String x : k.split(" ")) if (x.equals(w)) best = Math.max(best, 80);
        }
        for (String k : r.inglese) {
            if (k.equals(w)) best = Math.max(best, 75);
            else for (String x : k.split(" ")) if (x.equals(w)) best = Math.max(best, 65);
        }
        if (best > 0 || w.length() < 2) return best;
        // l'inizio di una parola ("aere" → aereo), o la stessa radice ("palloncini" → palloncino)
        String radice = w.length() >= 5 ? w.substring(0, w.length() - 1) : w;
        for (String x : r.nome) {
            if (x.startsWith(w)) best = Math.max(best, 60);
            else if (radice != w && x.startsWith(radice)) best = Math.max(best, 50);
        }
        for (String k : r.chiavi) for (String x : k.split(" ")) {
            if (x.startsWith(w)) best = Math.max(best, 48);
            else if (radice != w && x.startsWith(radice)) best = Math.max(best, 42);
        }
        for (String k : r.inglese) for (String x : k.split(" ")) if (x.startsWith(w)) best = Math.max(best, 32);
        if (best > 0 || w.length() < 4) return best;
        // dentro una parola ("compleanno" in "buoncompleanno")
        for (String x : r.nome) if (x.contains(w)) return 15;
        for (String k : r.chiavi) if (k.contains(w)) return 12;
        return 0;
    }
}
