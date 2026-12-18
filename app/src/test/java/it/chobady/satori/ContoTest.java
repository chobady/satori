package it.chobady.satori;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Conti alla rovescia: giorni che mancano, feste, salvataggio e frasi dette a voce. */
public class ContoTest {

    private static final LocalDate OGGI = LocalDate.of(2026, 12, 18); // venerdì

    @Before public void fissa() { Voce.oggiPerProve = OGGI; }
    @After public void libera() { Voce.oggiPerProve = null; }

    private static Voce.Comando it(String f) { return Voce.capisci(f); }
    private static Voce.Comando en(String f) { return VoceEn.capisci(f); }

    private static void nuovo(Voce.Comando c, String nome, String data, boolean ogniAnno, String frase) {
        assertEquals(frase, Voce.Tipo.CONTO, c.tipo);
        assertEquals(frase, nome, c.testo);
        assertEquals(frase, data, c.data);
        assertEquals(frase, ogniAnno, c.ogniAnno);
    }

    @Test public void giorni() {
        Conto c = new Conto(null, "", "Londra", LocalDate.of(2027, 1, 3), false, true, LocalDate.of(2026, 12, 1));
        assertEquals(16, c.giorni(OGGI));
        assertEquals("✈️", new Conto(null, "", "Viaggio a Londra", OGGI, false, true, OGGI).emoji);
        assertEquals("🇬🇧", c.emoji);
        assertTrue(c.avanzamento(OGGI) > 0.5f && c.avanzamento(OGGI) < 0.6f);
        Conto b = new Conto(null, "", "Compleanno di mamma", LocalDate.of(1960, 3, 12), true, true, OGGI);
        assertEquals(LocalDate.of(2027, 3, 12), b.prossima(OGGI));
        assertEquals("🎂", b.emoji);
        Conto oggi = new Conto(null, "", "Festa", LocalDate.of(1990, 12, 18), true, true, OGGI);
        assertEquals(0, oggi.giorni(OGGI));
        Conto bis = new Conto(null, "", "Bisestile", LocalDate.of(2024, 2, 29), true, true, OGGI);
        assertEquals(LocalDate.of(2027, 2, 28), bis.prossima(OGGI));
        Conto vecchio = new Conto(null, "", "Esame", LocalDate.of(2026, 12, 10), false, true, LocalDate.of(2026, 11, 1));
        assertTrue(vecchio.passato(OGGI));
        assertEquals(-8, vecchio.giorni(OGGI));
        assertEquals("tra 16 giorni", Conto.quando(16));
        assertEquals("domani", Conto.quando(1));
        assertEquals("Londra è tra 16 giorni, domenica 3 gennaio.", c.frase(OGGI));
    }

    @Test public void breveEEmoji() {
        Conto c = new Conto(null, "", "Londra", LocalDate.of(2026, 12, 25), false, true, OGGI);
        assertEquals("7g", c.breve(OGGI.atTime(10, 0)));
        Conto d = new Conto(null, "", "Domani", LocalDate.of(2026, 12, 19), false, true, OGGI);
        assertEquals("8h", d.breve(OGGI.atTime(16, 0)));
        assertEquals("30m", d.breve(OGGI.atTime(23, 30)));
        assertEquals("2g", new Conto(null, "", "x", LocalDate.of(2026, 12, 20), false, true, OGGI).breve(OGGI.atTime(9, 0)));
        assertEquals("oggi", new Conto(null, "", "x", OGGI, false, true, OGGI).breve(OGGI.atTime(9, 0)));
        // una parola al posto dell'emoji (tastiera senza emoji): diventa l'emoji giusta
        assertEquals("🎄", new Conto(null, "natale", "Vacanze", OGGI, false, true, OGGI).emoji);
        assertEquals("🎄", Conto.daRiga("a\u001fnatale\u001fNatale\u001f2026-12-25\u001f1\u001f1\u001f2026-01-01").emoji);
        assertEquals("✈️", new Conto(null, "boh", "Viaggio", OGGI, false, true, OGGI).emoji);
        assertEquals("🦄", new Conto(null, "🦄", "x", OGGI, false, true, OGGI).emoji);
        assertTrue(Conto.haEmoji("❤️"));
        assertFalse(Conto.haEmoji("natale"));
    }

    @Test public void conLOra() {
        Conto c = new Conto(null, "", "Volo", LocalDate.of(2026, 12, 19), false, true, OGGI);
        c.ora = 7; c.minuto = 30;
        assertEquals("16h", c.breve(OGGI.atTime(15, 45)));
        assertEquals("45m", c.breve(LocalDate.of(2026, 12, 19).atTime(6, 45)));
        assertEquals("oggi", c.breve(LocalDate.of(2026, 12, 19).atTime(9, 0)));
        assertEquals("Volo è domani, sabato 19 dicembre alle 7:30.", c.frase(OGGI));
        Conto r = Conto.daRiga(c.riga());
        assertEquals(7, r.ora);
        assertEquals(30, r.minuto);
        assertEquals(-1, Conto.daRiga("a\u001f🎄\u001fNatale\u001f2026-12-25\u001f1\u001f1\u001f2026-01-01").ora);
        Conto.Orario o = Conto.trovaOra("volo il 3 gennaio alle 7 e 30");
        assertEquals(7, o.ora);
        assertEquals(30, o.minuto);
        assertEquals("volo il 3 gennaio", o.resto);
        assertEquals(18, Conto.trovaOra("cena alle sei di sera").ora);
        assertEquals(12, Conto.trovaOra("pranzo a mezzogiorno").ora);
        assertEquals(19, Conto.trovaOra("london at 7 pm").ora);
        assertNull(Conto.trovaOra("conta i giorni che mancano alle vacanze"));
        Voce.Comando v = Voce.capisci("conto alla rovescia per il volo il 3 gennaio alle 7 e 30");
        assertEquals(Voce.Tipo.CONTO, v.tipo);
        assertEquals("Volo", v.testo);
        assertEquals("2027-01-03", v.data);
        assertEquals(7, v.ora);
        assertEquals(30, v.minuti);
        v = VoceEn.capisci("countdown to the concert on january 10 at 9 pm");
        assertEquals(Voce.Tipo.CONTO, v.tipo);
        assertEquals("Concert", v.testo);
        assertEquals(21, v.ora);
        assertEquals(-1, Voce.capisci("conto alla rovescia per Londra il 3 gennaio").ora);
    }

    @Test public void cercaEmoji() throws Exception {
        java.util.List<EmojiCerca.Riga> d;
        try (java.io.Reader r = new java.io.InputStreamReader(new java.io.FileInputStream(trovaFile("app/src/main/assets/emoji.txt")), "UTF-8")) {
            d = EmojiCerca.leggi(r);
        }
        assertTrue(d.size() > 1500);
        assertEquals("✈️", EmojiCerca.cerca(d, "aereo", 10).get(0));
        assertEquals("🎂", EmojiCerca.cerca(d, "compleanno", 10).get(0));
        assertEquals("🎁", EmojiCerca.cerca(d, "regalo", 10).get(0));
        assertEquals("🇮🇹", EmojiCerca.cerca(d, "italia", 10).get(0));
        assertTrue(EmojiCerca.cerca(d, "natale", 10).contains("🎄"));
        assertTrue(EmojiCerca.cerca(d, "birthday", 10).contains("🎂"));
        assertTrue(EmojiCerca.cerca(d, "palloncini", 10).contains("🎈"));
        assertTrue(EmojiCerca.cerca(d, "zzzzqqq", 10).isEmpty());
    }

    private static java.io.File trovaFile(String p) {
        for (String base : new String[]{"", "../", "/home/claude/satori/"}) {
            java.io.File f = new java.io.File(base + p);
            if (f.exists()) return f;
        }
        return new java.io.File(p);
    }

    @Test public void ordine() {
        List<Conto> l = new ArrayList<>();
        l.add(new Conto("a", "", "Lontano", LocalDate.of(2027, 6, 1), false, true, OGGI));
        l.add(new Conto("b", "", "Passato", LocalDate.of(2026, 12, 1), false, true, OGGI));
        l.add(new Conto("c", "", "Vicino", LocalDate.of(2026, 12, 20), false, true, OGGI));
        Conto.ordina(l, OGGI);
        assertEquals("c", l.get(0).id);
        assertEquals("a", l.get(1).id);
        assertEquals("b", l.get(2).id);
    }

    @Test public void salvataggio() {
        List<Conto> l = new ArrayList<>();
        l.add(new Conto("x1", "🎄", "Natale", LocalDate.of(2026, 12, 25), true, false, LocalDate.of(2026, 1, 1)));
        l.add(new Conto("x2", "✈️", "Viaggio a Londra", LocalDate.of(2027, 1, 3), false, true, OGGI));
        List<Conto> r = Conto.lista(Conto.testo(l));
        assertEquals(2, r.size());
        assertEquals("x1", r.get(0).id);
        assertEquals("🎄", r.get(0).emoji);
        assertEquals("Natale", r.get(0).nome);
        assertTrue(r.get(0).ogniAnno);
        assertFalse(r.get(0).blocco);
        assertEquals(LocalDate.of(2027, 1, 3), r.get(1).data);
        assertEquals(0, Conto.lista("rotto\n\n").size());
    }

    @Test public void feste() {
        assertEquals(LocalDate.of(2026, 12, 25), Conto.festa("natale", OGGI));
        assertEquals(LocalDate.of(2027, 1, 1), Conto.festa("capodanno", OGGI));
        assertEquals(LocalDate.of(2027, 8, 15), Conto.festa("ferragosto", OGGI));
        assertEquals(LocalDate.of(2027, 3, 28), Conto.festa("pasqua", OGGI));
        assertEquals(LocalDate.of(2027, 3, 29), Conto.festa("pasquetta", OGGI));
        assertEquals(LocalDate.of(2025, 4, 20), Conto.pasqua(2025));
        assertEquals(LocalDate.of(2026, 4, 5), Conto.pasqua(2026));
        assertNull(Conto.festa("londra", OGGI));
    }

    @Test public void date() {
        assertEquals(LocalDate.of(2027, 1, 3), Conto.trova("londra il 3 gennaio", OGGI).data);
        assertEquals("londra", Conto.trova("londra il 3 gennaio", OGGI).resto);
        assertEquals(LocalDate.of(2027, 1, 3), Conto.trova("il tre gennaio per londra", OGGI).data);
        assertEquals("per londra", Conto.trova("il tre gennaio per londra", OGGI).resto);
        assertEquals(LocalDate.of(2027, 5, 1), Conto.trova("primo maggio", OGGI).data);
        assertEquals(LocalDate.of(2026, 12, 24), Conto.trova("ventiquattro dicembre", OGGI).data);
        assertEquals(LocalDate.of(2028, 6, 10), Conto.trova("matrimonio il 10 giugno 2028", OGGI).data);
        assertEquals(LocalDate.of(2028, 6, 10), Conto.trova("matrimonio il 10 giugno del 2028", OGGI).data);
        assertEquals(LocalDate.of(2026, 12, 19), Conto.trova("domani", OGGI).data);
        assertEquals(LocalDate.of(2026, 12, 20), Conto.trova("dopodomani", OGGI).data);
        assertEquals(LocalDate.of(2026, 12, 28), Conto.trova("tra 10 giorni", OGGI).data);
        assertEquals(LocalDate.of(2027, 1, 1), Conto.trova("fra due settimane", OGGI).data);
        assertEquals(LocalDate.of(2027, 1, 18), Conto.trova("tra un mese", OGGI).data);
        assertEquals(LocalDate.of(2026, 12, 19), Conto.trova("sabato", OGGI).data);
        assertEquals(LocalDate.of(2026, 12, 25), Conto.trova("venerdi prossimo", OGGI).data);
        assertEquals(LocalDate.of(2027, 1, 3), Conto.trova("london on january 3rd", OGGI).data);
        assertEquals("london", Conto.trova("london on january 3rd", OGGI).resto);
        assertEquals(LocalDate.of(2027, 1, 3), Conto.trova("january third", OGGI).data);
        assertEquals(LocalDate.of(2027, 1, 25), Conto.trova("january twenty fifth", OGGI).data);
        assertEquals(LocalDate.of(2027, 1, 3), Conto.trova("the 3rd of january", OGGI).data);
        assertNull(Conto.trova("dieci minuti", OGGI));
        assertNull(Conto.trova("la pasta", OGGI));
    }

    @Test public void nomi() {
        assertEquals("matrimonio di luca", Conto.pulisciNome("per il matrimonio di luca il"));
        assertEquals("Matrimonio di Luca", Conto.bello("matrimonio di luca"));
        assertEquals("Viaggio a Londra", Conto.bello("viaggio a londra"));
        assertEquals("Natale", Conto.bello("natale"));
    }

    @Test public void voceNuovo() {
        nuovo(it("conto alla rovescia per Londra il 3 gennaio"), "Londra", "2027-01-03", false, "1");
        nuovo(it("metti un conto alla rovescia per il viaggio a Londra il 3 gennaio"), "Viaggio a Londra", "2027-01-03", false, "2");
        nuovo(it("crea un countdown per il matrimonio di Luca il 10 giugno 2028"), "Matrimonio di Luca", "2028-06-10", false, "3");
        nuovo(it("aggiungi un conto alla rovescia per il compleanno di mamma il 12 marzo"), "Compleanno di Mamma", "2027-03-12", true, "4");
        nuovo(it("fai un conto alla rovescia per natale"), "Natale", "2026-12-25", true, "5");
        nuovo(it("conta i giorni che mancano alle vacanze il primo agosto"), "Vacanze", "2027-08-01", false, "6");
        nuovo(it("conto alla rovescia per il 3 gennaio per Londra"), "Londra", "2027-01-03", false, "7");
        nuovo(it("per favore metti un conto alla rovescia per il concerto tra due settimane"), "Concerto", "2027-01-01", false, "8");
        nuovo(it("conto alla rovescia per l'anniversario il 14 febbraio"), "Anniversario", "2027-02-14", true, "9");
        nuovo(it("countdown per la partita sabato"), "Partita", "2026-12-19", false, "10");
        nuovo(it("conto alla rovescia per la festa il 31 dicembre ogni anno"), "Festa", "2026-12-31", true, "11");
        nuovo(en("countdown to London on January 3rd"), "London", "2027-01-03", false, "12");
        nuovo(en("start a countdown for my birthday on march twelfth"), "Birthday", "2027-03-12", true, "13");
        nuovo(en("add a countdown to christmas"), "Christmas", "2026-12-25", true, "14");
    }

    @Test public void voceNonToccaITimer() {
        assertEquals(Voce.Tipo.TIMER, it("metti un conto alla rovescia di 10 minuti").tipo);
        assertEquals(Voce.Tipo.TIMER, it("conto alla rovescia di cinque minuti").tipo);
        assertEquals(Voce.Tipo.FERMA_TIMER, it("ferma il conto alla rovescia").tipo);
        assertEquals(Voce.Tipo.FERMA_TIMER, it("cancella il conto alla rovescia").tipo);
        assertEquals(Voce.Tipo.TIMER, en("countdown 5 minutes").tipo);
        assertEquals(Voce.Tipo.TIMER, en("start a countdown for ten minutes").tipo);
    }

    @Test public void voceDomande() {
        Voce.Comando c = it("quanto manca a Natale");
        assertEquals(Voce.Tipo.CONTO_QUANTO, c.tipo);
        assertEquals("natale", c.testo);
        c = it("quanti giorni mancano al viaggio a Londra?");
        assertEquals(Voce.Tipo.CONTO_QUANTO, c.tipo);
        assertEquals("viaggio a londra", c.testo);
        c = it("quanto manca al 3 gennaio");
        assertEquals(Voce.Tipo.CONTO_QUANTO, c.tipo);
        assertEquals("2027-01-03", c.data);
        c = it("tra quanti giorni è il compleanno di mamma");
        assertEquals(Voce.Tipo.CONTO_QUANTO, c.tipo);
        assertEquals("compleanno di mamma", c.testo);
        c = it("ma quanto manca ancora alle vacanze");
        assertEquals(Voce.Tipo.CONTO_QUANTO, c.tipo);
        assertEquals("vacanze", c.testo);
        assertEquals(Voce.Tipo.CONTO_QUANTO, it("quali conti alla rovescia ho").tipo);
        assertEquals("", it("quanto manca").testo);
        c = en("how many days until christmas");
        assertEquals(Voce.Tipo.CONTO_QUANTO, c.tipo);
        assertEquals("christmas", c.testo);
        c = en("how long until my trip to london");
        assertEquals(Voce.Tipo.CONTO_QUANTO, c.tipo);
        assertEquals("trip to london", c.testo);
        c = it("togli il conto alla rovescia di Londra");
        assertEquals(Voce.Tipo.CONTO_TOGLI, c.tipo);
        assertEquals("londra", c.testo);
        c = it("cancella il countdown per il matrimonio");
        assertEquals(Voce.Tipo.CONTO_TOGLI, c.tipo);
        assertEquals("matrimonio", c.testo);
        c = en("delete the countdown for london");
        assertEquals(Voce.Tipo.CONTO_TOGLI, c.tipo);
        assertEquals("london", c.testo);
    }
}
