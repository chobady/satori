package it.chobady.satori;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class VoceTest {

    private static Voce.Comando c(String s) { return Voce.capisci(s); }

    @Test public void chiamate() {
        assertEquals(Voce.Tipo.CHIAMA, c("chiama mamma").tipo);
        assertEquals("mamma", c("chiama mamma").chi);
        assertEquals("mario rossi", c("Chiama Mario Rossi").chi);
        assertEquals("marco", c("telefona a marco").chi);
        assertEquals("papa", c("chiama papà sul cellulare").chi);
        assertEquals("giulia", c("ehi satori chiama giulia per favore").chi);
    }

    @Test public void messaggi() {
        Voce.Comando m = c("scrivi a marco che arrivo tra dieci minuti");
        assertEquals(Voce.Tipo.MESSAGGIO, m.tipo);
        assertEquals("marco", m.chi);
        assertEquals("arrivo tra dieci minuti", m.testo);
        assertNull(m.canale);

        m = c("manda un whatsapp a giulia che ci vediamo alle otto");
        assertEquals(Voce.WA, m.canale);
        assertEquals("giulia", m.chi);
        assertEquals("ci vediamo alle otto", m.testo);

        m = c("manda un messaggio a mamma su whatsapp che sto tornando");
        assertEquals(Voce.WA, m.canale);
        assertEquals("mamma", m.chi);
        assertEquals("sto tornando", m.testo);

        m = c("manda un sms a luca dicendo richiamami");
        assertEquals(Voce.SMS, m.canale);
        assertEquals("luca", m.chi);
        assertEquals("richiamami", m.testo);

        m = c("scrivi a marco arrivo subito");
        assertNull(m.chi);
        assertEquals("marco arrivo subito", m.resto);
    }

    @Test public void timer() {
        assertEquals(300, c("timer di cinque minuti").secondi);
        assertEquals(330, c("imposta un timer di cinque minuti e trenta secondi").secondi);
        assertEquals(1800, c("metti un timer di mezz'ora").secondi);
        assertEquals(5400, c("timer di un'ora e mezza").secondi);
        assertEquals(900, c("avvisami tra un quarto d'ora").secondi);
        assertEquals(1500, c("timer 25 minuti").secondi);
        assertEquals(1260, c("timer di ventuno minuti").secondi);
        assertEquals(Voce.Tipo.TIMER, c("sveglia tra venti minuti").tipo);
        assertEquals(600, c("timer dieci").secondi);
    }

    @Test public void sveglie() {
        hm(c("sveglia alle sette"), 7, 0);
        hm(c("svegliami alle sette e mezza"), 7, 30);
        hm(c("metti la sveglia alle 6 e 45"), 6, 45);
        hm(c("sveglia domani mattina alle sei e un quarto"), 6, 15);
        hm(c("sveglia alle otto meno un quarto"), 7, 45);
        hm(c("sveglia alle nove di sera"), 21, 0);
        hm(c("sveglia stasera alle dieci"), 22, 0);
        hm(c("imposta una sveglia per le sette trenta"), 7, 30);
        hm(c("sveglia alle ventitre e cinque"), 23, 5);
        hm(c("sveglia a mezzanotte"), 0, 0);
    }

    private static void hm(Voce.Comando x, int h, int m) {
        assertEquals(x.toString(), Voce.Tipo.SVEGLIA, x.tipo);
        assertEquals(x.toString(), h, x.ora);
        assertEquals(x.toString(), m, x.minuti);
    }

    @Test public void app() {
        assertEquals(Voce.Tipo.APRI, c("apri opifex").tipo);
        assertEquals("opifex", c("apri l'app opifex").chi);
        assertEquals("dimmi spensa", c("apri dimmi spensa").chi);
        assertTrue(Voce.somiglianza("dimmi spensa", "Dimmispensa") >= 90);
        assertTrue(Voce.somiglianza("salvadanaio", "Salvadanaio") >= 95);
        assertTrue(Voce.somiglianza("fotocamera", "Telefono") < 60);
    }

    @Test public void musica() {
        assertEquals(Voce.Tipo.PAUSA, c("metti in pausa").tipo);
        assertEquals(Voce.Tipo.PAUSA, c("ferma la musica").tipo);
        assertEquals(Voce.Tipo.PLAY, c("continua riproduzione").tipo);
        assertEquals(Voce.Tipo.PLAY, c("riprendi la musica").tipo);
        assertEquals(Voce.Tipo.AVANTI, c("prossima canzone").tipo);
        assertEquals(Voce.Tipo.INDIETRO, c("canzone precedente").tipo);
        assertEquals(Voce.Tipo.VOLUME_SU, c("alza il volume").tipo);
        assertEquals(Voce.Tipo.BOH, c("raccontami una barzelletta").tipo);
    }

    @Test public void domande() {
        assertEquals(Voce.Tipo.ORA, c("che ore sono").tipo);
        assertEquals(Voce.Tipo.ORA, c("che ora è").tipo);
        assertEquals(Voce.Tipo.DATA, c("che giorno è oggi").tipo);
        assertEquals(Voce.Tipo.METEO, c("che tempo fa").tipo);
        Voce.Comando m = c("che tempo fa domani");
        assertEquals(Voce.Tipo.METEO, m.tipo);
        assertEquals(1, m.giorno);
        assertEquals(Voce.Tipo.METEO, c("domani piove").tipo);
        assertEquals(Voce.Tipo.IMPEGNI, c("che impegni ho oggi").tipo);
        assertEquals(Voce.Tipo.IMPEGNI, c("cosa ho domani").tipo);
        assertEquals(Voce.Tipo.CHIAMA, c("chiama mamma").tipo);
    }

    @Test public void nomi() {
        assertTrue(Voce.somiglianza("mario", "Mario Rossi") >= 80);
        assertTrue(Voce.somiglianza("mario rossi", "Mario Rossi") == 100);
        assertTrue(Voce.somiglianza("mama", "Mamma") >= 70);
        assertTrue(Voce.somiglianza("luca", "Lucia Bianchi") < Voce.somiglianza("luca", "Luca Verdi"));
    }

    @Test public void testoDiWhisper() {
        assertEquals("marco", c("Chiama Marco.").chi);
        Voce.Comando a = c("Sveglia alle 7:30.");
        assertEquals(7, a.ora);
        assertEquals(30, a.minuti);
        assertEquals(300, c("Timer di 5 minuti.").secondi);
        Voce.Comando x = c("Quanti dollari sono 50 €?");
        assertEquals(Voce.Tipo.CONVERTI, x.tipo);
        assertEquals(50.0, x.valore, 0.001);
        x = c("Quanti dollari sono €12.50?");
        assertEquals(12.5, x.valore, 0.001);
        assertEquals(36.0, c("Quanto fa 12 × 3?").risultato, 0.001);
        assertEquals(12.5, c("Converti 12,5 chili in libbre.").valore, 0.001);
        assertEquals("393471234567", Voce.waNumber(c("Chiama +39 347 123 4567.").numero));
        assertEquals(Voce.Tipo.MESSAGGIO, c("Scrivi a Giulia che arrivo alle 8:15.").tipo);
        Voce.Comando e = VoceEn.capisci("Set an alarm for 7:30 a.m.");
        assertEquals(7, e.ora);
        assertEquals(30, e.minuti);
        e = VoceEn.capisci("What's $50 in euros?");
        assertEquals(Voce.Tipo.CONVERTI, e.tipo);
        assertEquals(50.0, e.valore, 0.001);
        assertEquals(1.5, VoceEn.capisci("Convert 1.5 liters to gallons.").valore, 0.001);
        assertEquals(Voce.Tipo.ORA, VoceEn.capisci("What time is it?").tipo);
    }

    @Test public void risposte() {
        assertEquals(Risposte.SI, Risposte.siNo("Sì."));
        assertEquals(Risposte.SI, Risposte.siNo("sì chiama"));
        assertEquals(Risposte.SI, Risposte.siNo("Yes, send it."));
        assertEquals(Risposte.NO, Risposte.siNo("No, annulla."));
        assertEquals(Risposte.NO, Risposte.siNo("lascia stare"));
        assertEquals(Risposte.NO, Risposte.siNo("cancel"));
        assertEquals(Risposte.BOH, Risposte.siNo("chiama mamma"));
        assertEquals(1, Risposte.ordinale("il secondo", 3));
        assertEquals(0, Risposte.ordinale("Il primo.", 3));
        assertEquals(2, Risposte.ordinale("l'ultimo", 3));
        assertEquals(2, Risposte.ordinale("the third one", 4));
        assertEquals(-1, Risposte.ordinale("il quinto", 3));
        String[] op = {"Marco Rossi", "Marco Bianchi", "Marta Verdi"};
        assertEquals(1, Risposte.scelta("Marco Bianchi", op));
        assertEquals(1, Risposte.scelta("Bianchi", op));
        assertEquals(2, Risposte.scelta("la terza", op));
        assertEquals(1, Risposte.scelta("SMS", new String[]{"WhatsApp", "SMS"}));
        assertEquals(0, Risposte.scelta("su WhatsApp", new String[]{"WhatsApp", "SMS"}));
        assertEquals(1, Risposte.giornoSeguito("E domani?"));
        assertEquals(2, Risposte.giornoSeguito("e dopodomani"));
        assertEquals(1, Risposte.giornoSeguito("And tomorrow?"));
        assertEquals(-1, Risposte.giornoSeguito("chiama mamma"));
        assertEquals("GBP", Risposte.unitaSeguito("E in sterline?"));
        assertEquals("USD", Risposte.unitaSeguito("and in dollars"));
        assertEquals("km", Risposte.unitaSeguito("in chilometri"));
    }

    @Test public void numeri() {
        assertEquals(23, Voce.numero("ventitre"));
        assertEquals(21, Voce.numero("ventuno"));
        assertEquals(38, Voce.numero("trentotto"));
        assertEquals(45, Voce.numero("quarantacinque"));
        assertEquals(1, Voce.numero("un"));
        assertEquals("393471234567", Voce.waNumber("347 123 4567"));
        assertEquals("393471234567", Voce.waNumber("+39 347 1234567"));
        assertEquals("447700900123", Voce.waNumber("0044 7700 900123"));
    }
}
