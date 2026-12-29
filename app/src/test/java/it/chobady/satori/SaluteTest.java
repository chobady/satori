package it.chobady.satori;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SaluteTest {
    @Test public void scriveIValori() {
        assertEquals("6.240", Salute.scrivi(Salute.PASSI, 6240));
        assertEquals("4,8 km", Salute.scrivi(Salute.DISTANZA, 4.81f));
        assertEquals("310 kcal", Salute.scrivi(Salute.CALORIE, 309.7f));
        assertEquals("42 min", Salute.scrivi(Salute.ALLENAMENTO, 42));
        assertEquals("1h 12m", Salute.scrivi(Salute.ALLENAMENTO, 72));
        assertEquals("–", Salute.scrivi(Salute.PASSI, -1));
    }

    @Test public void leggeGliObiettivi() {
        assertEquals(10000, Salute.leggi(Salute.PASSI, "10.000"), 0);
        assertEquals(7.5f, Salute.leggi(Salute.DISTANZA, "7,5"), 0);
        assertEquals(7.5f, Salute.leggi(Salute.ALLENAMENTO, " 7.5 "), 0);
        assertEquals(0, Salute.leggi(Salute.ALLENAMENTO, "otto"), 0);
        assertEquals(0, Salute.leggi(Salute.CALORIE, "-3"), 0);
    }

    @Test public void parteDellObiettivo() {
        assertEquals(0.5f, Salute.parte(5000, 10000), 0);
        assertEquals(1f, Salute.parte(15000, 10000), 0);
        assertEquals(0f, Salute.parte(-1, 10000), 0);
        assertEquals(0f, Salute.parte(5, 0), 0);
    }

    private static int minuti(int... passi) {
        int[] g = new int[200];
        System.arraycopy(passi, 0, g, 20, passi.length);
        return Salute.conta(Salute.camminate(g));
    }

    private static int[] ripeti(int quanti, int passi) { int[] a = new int[quanti]; java.util.Arrays.fill(a, passi); return a; }

    @Test public void riconosceUnaPasseggiata() { assertEquals(25, minuti(ripeti(25, 95))); }

    @Test public void colCaneCheSiFerma() {
        // 6 minuti di cammino, 3 fermi, 7 di cammino, 4 quasi fermi, 5 di cammino
        int[] p = new int[25];
        for (int i = 0; i < 25; i++) p[i] = i < 6 || (i >= 9 && i < 16) || i >= 20 ? 80 : 10;
        assertEquals(25, minuti(p));
    }

    @Test public void iPassiInCasaNonContano() {
        assertEquals(0, minuti(ripeti(60, 20)));               // giri per casa
        assertEquals(0, minuti(ripeti(8, 100)));               // troppo breve
        int[] sparsi = new int[60];
        for (int i = 0; i < 60; i += 5) sparsi[i] = 90;        // un minuto ogni cinque
        assertEquals(0, minuti(sparsi));
    }

    @Test public void passiSegnatiTuttiInsieme() {
        int[] p = new int[30];
        p[14] = 1500;                                          // 15 minuti di cammino scritti in uno solo
        assertEquals(15, minuti(p));
    }

    @Test public void duePasseggiateDistinte() {
        int[] p = new int[60];
        java.util.Arrays.fill(p, 0, 12, 100);
        java.util.Arrays.fill(p, 40, 55, 100);
        assertEquals(27, minuti(p));
    }
}
