package it.chobady.satori;

import static org.junit.Assert.*;

import org.junit.Test;

public class CassaforteTest {
    @Test public void vaEviene() throws Exception {
        byte[] d = "ciao 🍌 {\"a\":1}".getBytes("UTF-8");
        byte[] f = Cassaforte.chiudi(d, "password1".toCharArray());
        assertArrayEquals(d, Cassaforte.apri(f, "password1".toCharArray()));
        assertFalse(new String(f, "ISO-8859-1").contains("ciao"));
    }

    private void nonApre(byte[] f, String pw, String msg) throws Exception {
        try { Cassaforte.apri(f, pw.toCharArray()); fail(); }
        catch (Cassaforte.Errore e) { assertTrue(e.getMessage(), e.getMessage().contains(msg)); }
    }

    @Test public void sbagliata() throws Exception {
        byte[] f = Cassaforte.chiudi(new byte[]{1, 2, 3}, "password1".toCharArray());
        nonApre(f, "password2", "sbagliata");
        f[f.length - 1] ^= 1;
        nonApre(f, "password1", "rovinato");
        nonApre("un file qualsiasi, abbastanza lungo da superare la testata del backup".getBytes(), "x", "non è un backup");
        nonApre(new byte[0], "x", "non è un backup");
    }

    @Test public void blocco() {
        assertEquals(VoceBlocco.Permesso.LIBERO, VoceBlocco.di(Voce.capisci("timer di 5 minuti").tipo));
        assertEquals(VoceBlocco.Permesso.CUFFIE, VoceBlocco.di(Voce.capisci("leggi i messaggi").tipo));
        for (Voce.Tipo t : new Voce.Tipo[]{Voce.Tipo.CHIAMA, Voce.Tipo.MESSAGGIO, Voce.Tipo.APRI, Voce.Tipo.SPESO, Voce.Tipo.SPESA,
                Voce.Tipo.FATTO, Voce.Tipo.NAVIGA, Voce.Tipo.FOTO, Voce.Tipo.SVEGLIA, Voce.Tipo.CONTO_QUANTO, Voce.Tipo.CONTO_TOGLI}) {
            assertEquals(t.name(), VoceBlocco.Permesso.SBLOCCO, VoceBlocco.di(t));
        }
    }
}
