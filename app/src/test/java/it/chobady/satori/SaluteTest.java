package it.chobady.satori;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SaluteTest {
    @Test public void scriveIValori() {
        assertEquals("6.240", Salute.scrivi(Salute.PASSI, 6240));
        assertEquals("4,8 km", Salute.scrivi(Salute.DISTANZA, 4.81f));
        assertEquals("310 kcal", Salute.scrivi(Salute.CALORIE, 309.7f));
        assertEquals("7h 10m", Salute.scrivi(Salute.SONNO, 7 + 10 / 60f));
        assertEquals("8h", Salute.scrivi(Salute.SONNO, 8));
        assertEquals("–", Salute.scrivi(Salute.PASSI, -1));
    }

    @Test public void leggeGliObiettivi() {
        assertEquals(10000, Salute.leggi(Salute.PASSI, "10.000"), 0);
        assertEquals(7.5f, Salute.leggi(Salute.DISTANZA, "7,5"), 0);
        assertEquals(7.5f, Salute.leggi(Salute.SONNO, " 7.5 "), 0);
        assertEquals(0, Salute.leggi(Salute.SONNO, "otto"), 0);
        assertEquals(0, Salute.leggi(Salute.CALORIE, "-3"), 0);
    }

    @Test public void parteDellObiettivo() {
        assertEquals(0.5f, Salute.parte(5000, 10000), 0);
        assertEquals(1f, Salute.parte(15000, 10000), 0);
        assertEquals(0f, Salute.parte(-1, 10000), 0);
        assertEquals(0f, Salute.parte(5, 0), 0);
    }
}
