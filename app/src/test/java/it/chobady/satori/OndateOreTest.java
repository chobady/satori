package it.chobady.satori;

import static org.junit.Assert.*;

import org.junit.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

public class OndateOreTest {
    private static final ZoneId R = ZoneId.of("Europe/Rome");
    private static ZonedDateTime il(int g, int h, int m) { return ZonedDateTime.of(2026, 12, g, h, m, 0, 0, R); }
    private static long ms(int g, int h, int m) { return il(g, h, m).toInstant().toEpochMilli(); }

    @Test public void giorno() {
        List<int[]> l = OndateOre.leggi("1140-1200, 780-810,rotto,5-5,9999-1");
        assertEquals("780-810,1140-1200", OndateOre.scrivi(l));
        assertFalse(OndateOre.dentro(l, il(23, 12, 59)));
        assertTrue(OndateOre.dentro(l, il(23, 13, 0)));
        assertFalse(OndateOre.dentro(l, il(23, 13, 30)));
        assertEquals(ms(22, 20, 0), OndateOre.ultimaFine(l, il(23, 9, 0)));
        assertEquals(ms(23, 13, 30), OndateOre.ultimaFine(l, il(23, 15, 0)));
        assertEquals(ms(23, 19, 0), OndateOre.prossimoInizio(l, il(23, 15, 0)));
        assertEquals(ms(24, 13, 0), OndateOre.prossimoInizio(l, il(23, 21, 0)));
        assertEquals(ms(23, 13, 30), OndateOre.prossimoConfine(l, il(23, 13, 0)));
    }

    @Test public void mezzanotte() {
        List<int[]> l = OndateOre.leggi("1380-60");
        assertTrue(OndateOre.dentro(l, il(23, 23, 30)));
        assertTrue(OndateOre.dentro(l, il(24, 0, 59)));
        assertFalse(OndateOre.dentro(l, il(24, 1, 0)));
        assertEquals(ms(24, 1, 0), OndateOre.ultimaFine(l, il(24, 12, 0)));
    }

    @Test public void oraLegale() {
        // 28 marzo 2027: alle 2 si passa alle 3
        List<int[]> l = OndateOre.leggi("780-810");
        ZonedDateTime prima = ZonedDateTime.of(2027, 3, 27, 20, 0, 0, 0, R);
        assertEquals(ZonedDateTime.of(2027, 3, 28, 13, 0, 0, 0, R).toInstant().toEpochMilli(), OndateOre.prossimoInizio(l, prima));
        assertEquals(0, OndateOre.prossimoInizio(OndateOre.leggi(""), prima));
    }

    @Test public void nomi() {
        assertEquals("mario rossi", OndateOre.nome("\u200EMario  Rossi (3 messaggi)"));
        assertEquals("mamma", OndateOre.nome(" Mamma "));
    }
}
