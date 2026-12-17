package it.chobady.satori;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Il disegno geometrico di un contatto senza foto, nello stile dell'icona di Satori:
 * fondo nero e forme chiare (pietre, cerchi nell'acqua, sabbia rastrellata, ensō, luna…).
 * Lo stesso nome dà sempre lo stesso disegno. Java puro (niente Android), così si prova anche sul computer.
 * Le coordinate vanno da 0 a 1; tutto sta dentro un cerchio di raggio 0.42 attorno al centro,
 * così chi ritaglia la foto a cerchio non taglia niente.
 */
final class Forme {
    private Forme() { }

    static final int PUNTO = 0, ANELLO = 1, ARCO = 2, LINEA = 3, RETT = 4;

    /** Una forma: chiara (sopra il nero) o nera (per "scavare" in una forma chiara). */
    static final class F {
        final int tipo;
        final boolean chiara;
        final float[] v; // PUNTO: cx cy r · ANELLO: cx cy r spessore · ARCO: cx cy r spessore inizio° ampiezza° · LINEA: x1 y1 x2 y2 spessore · RETT: x1 y1 x2 y2
        F(int tipo, boolean chiara, float... v) { this.tipo = tipo; this.chiara = chiara; this.v = v; }
    }

    static final int VARIANTI = 12;

    static List<F> per(String nome) {
        long h = seme(nome);
        return disegno((int) Math.floorMod(h, (long) VARIANTI), new Random(h));
    }

    static long seme(String nome) {
        String s = nome == null ? "" : nome.trim().toLowerCase(Locale.ROOT);
        long h = 0xcbf29ce484222325L;
        for (int i = 0; i < s.length(); i++) { h ^= s.charAt(i); h *= 0x100000001b3L; }
        h ^= (h >>> 31); h *= 0x7fb5d329728ea185L; h ^= (h >>> 27);
        return h;
    }

    private static float tra(Random r, float a, float b) { return a + r.nextFloat() * (b - a); }

    static List<F> disegno(int variante, Random r) {
        List<F> l = new ArrayList<>();
        float c = 0.5f;
        switch (variante) {
            case 0: { // pietra, come l'icona
                float rad = tra(r, 0.09f, 0.15f);
                double a = r.nextDouble() * Math.PI * 2;
                float d = r.nextInt(3) == 0 ? 0 : tra(r, 0.04f, 0.16f);
                l.add(new F(PUNTO, true, c + (float) Math.cos(a) * d, c + (float) Math.sin(a) * d, rad));
                break;
            }
            case 1: { // pietra con cerchi nell'acqua
                float rad = tra(r, 0.05f, 0.08f);
                float x = c + tra(r, -0.05f, 0.05f), y = c + tra(r, -0.05f, 0.05f);
                int n = 2 + r.nextInt(2);
                float passo = tra(r, 0.06f, 0.08f), sp = tra(r, 0.012f, 0.02f);
                l.add(new F(PUNTO, true, x, y, rad));
                for (int k = 1; k <= n; k++) {
                    float rr = rad + passo * k;
                    if (rr + 0.08f > 0.42f) break;
                    l.add(new F(ANELLO, true, x, y, rr, sp));
                }
                break;
            }
            case 2: { // due pietre, una grande e una piccola
                float g = tra(r, 0.12f, 0.17f), p = tra(r, 0.035f, 0.065f);
                double a = r.nextDouble() * Math.PI * 2;
                float d = (g + p) / 2 + tra(r, 0.05f, 0.09f);
                float gx = c - (float) Math.cos(a) * d * 0.55f, gy = c - (float) Math.sin(a) * d * 0.55f;
                l.add(new F(PUNTO, true, gx, gy, g));
                l.add(new F(PUNTO, true, gx + (float) Math.cos(a) * (g + p + 0.06f), gy + (float) Math.sin(a) * (g + p + 0.06f), p));
                break;
            }
            case 3: { // ensō: un cerchio a pennello lasciato aperto
                float rad = tra(r, 0.22f, 0.28f), sp = tra(r, 0.045f, 0.07f);
                float inizio = tra(r, 0, 360), ampiezza = tra(r, 275, 330);
                l.add(new F(ARCO, true, c, c, rad, sp, inizio, ampiezza));
                if (r.nextBoolean()) l.add(new F(PUNTO, true, c, c, tra(r, 0.03f, 0.05f)));
                break;
            }
            case 4: { // luna crescente
                float rad = tra(r, 0.2f, 0.25f);
                double a = r.nextDouble() * Math.PI * 2;
                float d = tra(r, 0.08f, 0.13f);
                l.add(new F(PUNTO, true, c, c, rad));
                l.add(new F(PUNTO, false, c + (float) Math.cos(a) * d, c + (float) Math.sin(a) * d, rad * tra(r, 0.92f, 1.0f)));
                break;
            }
            case 5: { // giardino zen: sabbia rastrellata attorno a una pietra
                int n = 4 + r.nextInt(3);
                float passo = tra(r, 0.065f, 0.08f), sp = tra(r, 0.012f, 0.018f);
                float y0 = c - passo * (n - 1) / 2f;
                for (int k = 0; k < n; k++) {
                    float y = y0 + passo * k, dy = y - c;
                    float mezza = (float) Math.sqrt(Math.max(0, 0.36f * 0.36f - dy * dy));
                    if (mezza < 0.06f) continue;
                    l.add(new F(LINEA, true, c - mezza, y, c + mezza, y, sp));
                }
                float rad = tra(r, 0.07f, 0.1f);
                float sx = c + tra(r, -0.12f, 0.12f), sy = c + tra(r, -0.1f, 0.1f);
                l.add(new F(PUNTO, false, sx, sy, rad + 0.055f));
                l.add(new F(ANELLO, true, sx, sy, rad + 0.03f, sp));
                l.add(new F(PUNTO, true, sx, sy, rad));
                break;
            }
            case 6: { // orizzonte: un sole che sorge su una linea
                float y = c + tra(r, 0.04f, 0.1f), sp = tra(r, 0.016f, 0.024f);
                float rad = tra(r, 0.12f, 0.17f), x = c + tra(r, -0.08f, 0.08f);
                l.add(new F(PUNTO, true, x, y, rad));
                l.add(new F(RETT, false, 0, y, 1, 1));
                float mezza = (float) Math.sqrt(0.34f * 0.34f - (y - c) * (y - c));
                l.add(new F(LINEA, true, c - mezza, y + sp * 1.8f, c + mezza, y + sp * 1.8f, sp));
                if (r.nextBoolean()) {
                    float y2 = y + sp * 1.8f + tra(r, 0.06f, 0.08f), m2 = (float) Math.sqrt(Math.max(0, 0.3f * 0.3f - (y2 - c) * (y2 - c))) * 0.6f;
                    if (m2 > 0.05f) l.add(new F(LINEA, true, c - m2, y2, c + m2, y2, sp));
                }
                break;
            }
            case 8: { // mezzo disco, tagliato di netto, con una pietra piccola dall'altra parte
                float rad = tra(r, 0.19f, 0.24f);
                int lato = r.nextInt(4);
                float g = 0.025f;
                l.add(new F(PUNTO, true, c, c, rad));
                float px = c, py = c, d = rad * 0.55f;
                if (lato == 0) { l.add(new F(RETT, false, 0, c - g, 1, 1)); py = c + d; }
                else if (lato == 1) { l.add(new F(RETT, false, 0, 0, 1, c + g)); py = c - d; }
                else if (lato == 2) { l.add(new F(RETT, false, c - g, 0, 1, 1)); px = c + d; }
                else { l.add(new F(RETT, false, 0, 0, c + g, 1)); px = c - d; }
                l.add(new F(PUNTO, true, px, py, tra(r, 0.035f, 0.06f)));
                break;
            }
            case 9: { // una piccola griglia di punti, accesi e spenti
                float passo = tra(r, 0.12f, 0.15f), rad = tra(r, 0.03f, 0.042f);
                int bit, accesi;
                do { bit = r.nextInt(512); accesi = Integer.bitCount(bit); } while (accesi < 4 || accesi > 7);
                for (int k = 0; k < 9; k++) {
                    if ((bit >> k & 1) == 0) continue;
                    l.add(new F(PUNTO, true, c + (k % 3 - 1) * passo, c + (k / 3 - 1) * passo, rad));
                }
                break;
            }
            case 10: { // anello con una pietra in orbita o al centro
                float rad = tra(r, 0.17f, 0.22f), sp = tra(r, 0.035f, 0.055f);
                l.add(new F(ANELLO, true, c, c, rad, sp));
                if (r.nextBoolean()) l.add(new F(PUNTO, true, c, c, tra(r, 0.04f, 0.07f)));
                else {
                    double a = r.nextDouble() * Math.PI * 2;
                    float o = rad + sp / 2 + 0.07f, pr = tra(r, 0.03f, 0.045f);
                    l.add(new F(PUNTO, true, c + (float) Math.cos(a) * o, c + (float) Math.sin(a) * o, pr));
                }
                break;
            }
            case 11: { // canne di bambù: linee verticali di altezze diverse
                int n = 3 + r.nextInt(3);
                float passo = tra(r, 0.09f, 0.11f), sp = tra(r, 0.036f, 0.048f);
                float x0 = c - passo * (n - 1) / 2f;
                for (int k = 0; k < n; k++) {
                    float h = tra(r, 0.18f, 0.42f), y = c + tra(r, -0.05f, 0.05f);
                    l.add(new F(LINEA, true, x0 + passo * k, y - h / 2, x0 + passo * k, y + h / 2, sp));
                }
                break;
            }
            case 7: { // tre pietre in fila, sempre più piccole
                double a = r.nextDouble() * Math.PI * 2;
                float[] rs = {tra(r, 0.08f, 0.11f), tra(r, 0.05f, 0.07f), tra(r, 0.025f, 0.04f)};
                float gap = tra(r, 0.04f, 0.06f);
                float tot = rs[0] * 2 + rs[1] * 2 + rs[2] * 2 + gap * 2;
                float pos = -tot / 2;
                for (float rr : rs) {
                    pos += rr;
                    l.add(new F(PUNTO, true, c + (float) Math.cos(a) * pos, c + (float) Math.sin(a) * pos, rr));
                    pos += rr + gap;
                }
                break;
            }
            default: break;
        }
        return l;
    }
}
