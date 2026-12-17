package it.chobady.satori;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.View;

/**
 * Piccoli disegni a linee sottili per la schermata di blocco, nello stile bianco e nero di Satori:
 * l'icona del meteo, la linea del sole (chiaro → alba → tramonto → buio) e il pulsante tondo della torcia.
 */
final class Disegni {

    private Disegni() { }

    // ------------------------------------------------------------------ meteo

    static final int SOLE = 0, LUNA = 1, VARIABILE = 2, VARIABILE_NOTTE = 3, NUVOLE = 4, PIOGGIA = 5, NEVE = 6, TEMPORALE = 7, NEBBIA = 8;

    /** Codice meteo WMO → disegno (di notte la luna al posto del sole). */
    static int tipo(int code, boolean notte) {
        if (code == 0 || code == 1) return notte ? LUNA : SOLE;
        if (code == 2) return notte ? VARIABILE_NOTTE : VARIABILE;
        if (code == 45 || code == 48) return NEBBIA;
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return NEVE;
        if (code >= 95) return TEMPORALE;
        if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) return PIOGGIA;
        return NUVOLE;
    }

    /** Icona del meteo disegnata a linee. */
    static final class Meteo extends View {
        private int tipo = NUVOLE;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Meteo(Context c, int colore) {
            super(c);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setColor(colore);
        }

        void setTipo(int t) { tipo = t; invalidate(); }

        @Override
        protected void onDraw(Canvas c) {
            float s = Math.min(getWidth(), getHeight());
            float ox = (getWidth() - s) / 2f, oy = (getHeight() - s) / 2f;
            c.save();
            c.translate(ox, oy);
            p.setStrokeWidth(Math.max(1.5f, s / 18f));
            switch (tipo) {
                case SOLE: sole(c, s * 0.5f, s * 0.5f, s * 0.2f, s); break;
                case LUNA: luna(c, s * 0.5f, s * 0.5f, s * 0.27f); break;
                case VARIABILE: sole(c, s * 0.36f, s * 0.36f, s * 0.14f, s * 0.72f); nuvola(c, s, 0.1f, 0.32f); break;
                case VARIABILE_NOTTE: luna(c, s * 0.38f, s * 0.36f, s * 0.18f); nuvola(c, s, 0.1f, 0.32f); break;
                case NUVOLE: nuvola(c, s, 0f, 0.18f); break;
                case PIOGGIA:
                    nuvola(c, s, 0f, 0.06f);
                    for (int i = 0; i < 3; i++) {
                        float x = s * (0.32f + i * 0.18f);
                        c.drawLine(x, s * 0.72f, x - s * 0.06f, s * 0.9f, p);
                    }
                    break;
                case NEVE:
                    nuvola(c, s, 0f, 0.06f);
                    p.setStyle(Paint.Style.FILL);
                    for (int i = 0; i < 3; i++) c.drawCircle(s * (0.32f + i * 0.18f), s * (i == 1 ? 0.86f : 0.78f), s * 0.035f, p);
                    p.setStyle(Paint.Style.STROKE);
                    break;
                case TEMPORALE:
                    nuvola(c, s, 0f, 0.06f);
                    Path z = new Path();
                    z.moveTo(s * 0.55f, s * 0.66f);
                    z.lineTo(s * 0.44f, s * 0.8f);
                    z.lineTo(s * 0.56f, s * 0.8f);
                    z.lineTo(s * 0.46f, s * 0.95f);
                    c.drawPath(z, p);
                    break;
                case NEBBIA:
                    for (int i = 0; i < 4; i++) {
                        float y = s * (0.3f + i * 0.14f), a = i % 2 == 0 ? 0.15f : 0.25f;
                        c.drawLine(s * a, y, s * (a + 0.6f), y, p);
                    }
                    break;
                default:
            }
            c.restore();
        }

        private void sole(Canvas c, float cx, float cy, float r, float s) {
            c.drawCircle(cx, cy, r, p);
            for (int i = 0; i < 8; i++) {
                double a = Math.PI * i / 4;
                float r1 = r * 1.5f, r2 = r * 2.05f;
                c.drawLine(cx + (float) Math.cos(a) * r1, cy + (float) Math.sin(a) * r1,
                        cx + (float) Math.cos(a) * r2, cy + (float) Math.sin(a) * r2, p);
            }
        }

        private void luna(Canvas c, float cx, float cy, float r) {
            Path m = new Path();
            m.addArc(new RectF(cx - r, cy - r, cx + r, cy + r), 70, 250);
            m.arcTo(new RectF(cx - r * 0.35f, cy - r * 1.05f, cx + r * 1.15f, cy + r * 0.85f), 240, -200);
            m.close();
            c.drawPath(m, p);
        }

        /** Nuvola: [dx], [dy] spostano la nuvola (frazioni della misura). */
        private void nuvola(Canvas c, float s, float dx, float dy) {
            float x = s * dx, y = s * dy;
            Path n = new Path();
            n.moveTo(x + s * 0.22f, y + s * 0.62f);
            n.arcTo(new RectF(x + s * 0.08f, y + s * 0.36f, x + s * 0.36f, y + s * 0.64f), 90, 180);
            n.arcTo(new RectF(x + s * 0.26f, y + s * 0.18f, x + s * 0.66f, y + s * 0.58f), 200, 150);
            n.arcTo(new RectF(x + s * 0.58f, y + s * 0.34f, x + s * 0.88f, y + s * 0.64f), 270, 180);
            n.close();
            Paint fondo = new Paint(Paint.ANTI_ALIAS_FLAG);
            fondo.setColor(Prefs.BG);
            c.drawPath(n, fondo); // la nuvola copre il sole dietro
            c.drawPath(n, p);
        }
    }

    // ------------------------------------------------------------------ linea del sole

    /**
     * La giornata come una retta: dal crepuscolo del mattino (inizia a far chiaro) alla fine del crepuscolo della
     * sera (diventa buio). I due crepuscoli sono tratteggiati, la luce piena è continua; il pezzo già passato è
     * più chiaro e il sole è il punto di adesso. Sopra: alba e tramonto; sotto, più piccoli: chiaro e buio.
     */
    static final class LineaSole extends View {
        private int[] t;            // {chiaro, alba, tramonto, buio} in minuti
        private int adesso = -1;    // minuti; -1 = la giornata non è ancora iniziata (o è quella di domani)
        private boolean domani;
        private final Paint fg = new Paint(Paint.ANTI_ALIAS_FLAG), dim = new Paint(Paint.ANTI_ALIAS_FLAG),
                fgTr = new Paint(Paint.ANTI_ALIAS_FLAG), dimTr = new Paint(Paint.ANTI_ALIAS_FLAG),
                grande = new Paint(Paint.ANTI_ALIAS_FLAG), piccolo = new Paint(Paint.ANTI_ALIAS_FLAG), sole = new Paint(Paint.ANTI_ALIAS_FLAG);

        LineaSole(Context c) {
            super(c);
            float d = c.getResources().getDisplayMetrics().density, sd = c.getResources().getDisplayMetrics().scaledDensity;
            for (Paint p : new Paint[]{fg, dim, fgTr, dimTr}) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.6f * d);
                p.setStrokeCap(Paint.Cap.ROUND);
            }
            fg.setColor(Prefs.FG);
            fgTr.setColor(Prefs.FG);
            dim.setColor(0xFF4A4A4A);
            dimTr.setColor(0xFF4A4A4A);
            DashPathEffect tr = new DashPathEffect(new float[]{2f * d, 3.5f * d}, 0);
            fgTr.setPathEffect(tr);
            dimTr.setPathEffect(tr);
            grande.setColor(Prefs.FG);
            grande.setTextSize(Prefs.ts(12) * sd);
            grande.setTypeface(Prefs.LIGHT);
            piccolo.setColor(Prefs.DIM);
            piccolo.setTextSize(Prefs.ts(10.5f) * sd);
            piccolo.setTypeface(Prefs.LIGHT);
            sole.setColor(Prefs.FG);
        }

        void imposta(int[] tempi, int adesso, boolean domani) {
            this.t = tempi;
            this.adesso = adesso;
            this.domani = domani;
            invalidate();
        }

        @Override
        protected void onMeasure(int w, int h) {
            float d = getResources().getDisplayMetrics().density;
            setMeasuredDimension(resolveSize((int) (200 * d), w), (int) (46 * d));
        }

        @Override
        protected void onDraw(Canvas c) {
            if (t == null || t[1] < 0 || t[2] < 0) return;
            float d = getResources().getDisplayMetrics().density;
            int chiaro = t[0] >= 0 ? t[0] : t[1] - 30, buio = t[3] >= 0 ? t[3] : t[2] + 30;
            float x0 = 6 * d, x1 = getWidth() - 6 * d, y = 22 * d;
            float span = Math.max(1, buio - chiaro);
            float xa = x0 + (x1 - x0) * (t[1] - chiaro) / span, xt = x0 + (x1 - x0) * (t[2] - chiaro) / span;
            float xn = adesso < 0 ? x0 : x0 + (x1 - x0) * Math.max(0, Math.min(1, (adesso - chiaro) / span));

            // i tre pezzi: crepuscolo, giorno, crepuscolo — passato chiaro, futuro scuro
            pezzo(c, x0, xa, y, xn, fgTr, dimTr);
            pezzo(c, xa, xt, y, xn, fg, dim);
            pezzo(c, xt, x1, y, xn, fgTr, dimTr);
            // tacche su alba e tramonto
            Paint tacca = new Paint(dim);
            tacca.setStrokeWidth(1.2f * d);
            c.drawLine(xa, y - 4 * d, xa, y + 4 * d, adesso >= t[1] ? fg : tacca);
            c.drawLine(xt, y - 4 * d, xt, y + 4 * d, adesso >= t[2] ? fg : tacca);

            // il sole adesso: pieno di giorno, vuoto nei crepuscoli o prima che sorga
            if (adesso >= chiaro && adesso <= buio) {
                boolean giorno = adesso >= t[1] && adesso <= t[2];
                if (giorno) {
                    Paint alone = new Paint(sole);
                    alone.setAlpha(55);
                    c.drawCircle(xn, y, 8 * d, alone);
                    c.drawCircle(xn, y, 4.5f * d, sole);
                } else {
                    Paint vuoto = new Paint(fg);
                    c.drawCircle(xn, y, 4f * d, nero());
                    c.drawCircle(xn, y, 4f * d, vuoto);
                }
            } else {
                Paint vuoto = new Paint(dim);
                vuoto.setColor(Prefs.DIM);
                c.drawCircle(x0, y, 3.5f * d, nero());
                c.drawCircle(x0, y, 3.5f * d, vuoto);
            }

            // sopra: alba e tramonto; sotto: inizia a far chiaro / diventa buio (e "domani")
            float top = y - 8 * d, sotto = y + 8 * d - piccolo.ascent();
            testo(c, "↑ " + Sole.hhmm(t[1]), xa, top, grande, x0, x1);
            testo(c, "↓ " + Sole.hhmm(t[2]), xt, top, grande, x0, x1);
            piccolo.setTextAlign(Paint.Align.LEFT);
            c.drawText(Sole.hhmm(chiaro), x0 - 2 * d, sotto, piccolo);
            piccolo.setTextAlign(Paint.Align.RIGHT);
            c.drawText(Sole.hhmm(buio), x1 + 2 * d, sotto, piccolo);
            if (domani) {
                piccolo.setTextAlign(Paint.Align.CENTER);
                c.drawText("domani", (xa + xt) / 2, sotto, piccolo);
            }
        }

        private static Paint nero() {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(Prefs.BG);
            return p;
        }

        /** Disegna il segmento [a, b]: la parte prima di [xn] col colore "passato", il resto "futuro". */
        private static void pezzo(Canvas c, float a, float b, float y, float xn, Paint passato, Paint futuro) {
            if (b <= a) return;
            float m = Math.max(a, Math.min(b, xn));
            if (m > a) c.drawLine(a, y, m, y, passato);
            if (b > m) c.drawLine(m, y, b, y, futuro);
        }

        /** Testo centrato su [x] ma senza uscire dai bordi. */
        private static void testo(Canvas c, String s, float x, float y, Paint p, float min, float max) {
            float w = p.measureText(s);
            p.setTextAlign(Paint.Align.LEFT);
            float sx = Math.max(min - 2, Math.min(max + 2 - w, x - w / 2));
            c.drawText(s, sx, y, p);
        }
    }

    // ------------------------------------------------------------------ torcia

    /** Pulsante tondo con la torcia: tocco = accendi/spegni. Pieno bianco quando è accesa. */
    static final class Torcia extends View {
        private final CameraManager cam;
        private String id;
        private boolean accesa;
        private final Paint cerchio = new Paint(Paint.ANTI_ALIAS_FLAG), icona = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final CameraManager.TorchCallback cb = new CameraManager.TorchCallback() {
            @Override public void onTorchModeChanged(String camId, boolean on) {
                if (camId.equals(id)) { accesa = on; invalidate(); }
            }
        };

        Torcia(Context c) {
            super(c);
            cam = c.getSystemService(CameraManager.class);
            try {
                for (String i : cam.getCameraIdList()) {
                    Boolean f = cam.getCameraCharacteristics(i).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                    if (Boolean.TRUE.equals(f)) { id = i; break; }
                }
            } catch (Exception ignored) { }
            icona.setStyle(Paint.Style.STROKE);
            icona.setStrokeCap(Paint.Cap.ROUND);
            icona.setStrokeJoin(Paint.Join.ROUND);
            setContentDescription("torcia");
            setOnClickListener(v -> {
                if (id == null) return;
                v.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
                try { cam.setTorchMode(id, !accesa); } catch (Exception ignored) { }
            });
            setVisibility(id == null ? GONE : VISIBLE);
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (id != null) try { cam.registerTorchCallback(cb, new Handler(Looper.getMainLooper())); } catch (Exception ignored) { }
        }

        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            try { cam.unregisterTorchCallback(cb); } catch (Exception ignored) { }
        }

        @Override
        protected void onMeasure(int w, int h) {
            int s = (int) (52 * getResources().getDisplayMetrics().density);
            setMeasuredDimension(s, s);
        }

        @Override
        protected void onDraw(Canvas c) {
            float s = getWidth(), m = s / 2f;
            cerchio.setStyle(Paint.Style.FILL);
            cerchio.setColor(accesa ? Prefs.FG : 0x26FFFFFF);
            c.drawCircle(m, m, m, cerchio);
            int col = accesa ? Prefs.BG : Prefs.FG;
            icona.setColor(col);
            icona.setStrokeWidth(s / 26f);
            // testa (trapezio) e manico della torcia
            Path t = new Path();
            t.moveTo(s * 0.38f, s * 0.30f);
            t.lineTo(s * 0.62f, s * 0.30f);
            t.lineTo(s * 0.58f, s * 0.42f);
            t.lineTo(s * 0.42f, s * 0.42f);
            t.close();
            c.drawPath(t, icona);
            c.drawRoundRect(new RectF(s * 0.43f, s * 0.42f, s * 0.57f, s * 0.72f), s * 0.03f, s * 0.03f, icona);
            c.drawLine(m, s * 0.5f, m, s * 0.56f, icona); // pulsante
            if (accesa) { // raggi
                c.drawLine(m, s * 0.17f, m, s * 0.23f, icona);
                c.drawLine(s * 0.33f, s * 0.21f, s * 0.36f, s * 0.26f, icona);
                c.drawLine(s * 0.67f, s * 0.21f, s * 0.64f, s * 0.26f, icona);
            }
        }
    }
}
