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
 * l'icona del meteo, l'arco del sole (alba → tramonto) e il pulsante tondo della torcia.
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
                case VARIABILE: sole(c, s * 0.36f, s * 0.36f, s * 0.14f, s * 0.72f); nuvola(c, s, 0.1f, 0.38f); break;
                case VARIABILE_NOTTE: luna(c, s * 0.38f, s * 0.36f, s * 0.18f); nuvola(c, s, 0.1f, 0.38f); break;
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

    // ------------------------------------------------------------------ alba e tramonto

    /**
     * L'arco del sole: orizzonte, arco tratteggiato, il sole nel punto in cui si trova adesso,
     * l'alba a sinistra e il tramonto a destra. Dopo il tramonto mostra domani (sole ancora all'orizzonte).
     */
    static final class ArcoSole extends View {
        private String alba = "", tramonto = "", etichetta = "";
        private float fatto = -1; // 0..1 durante il giorno, -1 = notte
        private final Paint linea = new Paint(Paint.ANTI_ALIAS_FLAG), tratteggio = new Paint(Paint.ANTI_ALIAS_FLAG),
                testo = new Paint(Paint.ANTI_ALIAS_FLAG), pieno = new Paint(Paint.ANTI_ALIAS_FLAG);

        ArcoSole(Context c) {
            super(c);
            float d = c.getResources().getDisplayMetrics().density;
            linea.setStyle(Paint.Style.STROKE);
            linea.setStrokeWidth(1.2f * d);
            linea.setColor(Prefs.DIM);
            linea.setStrokeCap(Paint.Cap.ROUND);
            tratteggio.set(linea);
            tratteggio.setPathEffect(new DashPathEffect(new float[]{2.5f * d, 3.5f * d}, 0));
            testo.setColor(Prefs.DIM);
            testo.setTextSize(Prefs.ts(12) * c.getResources().getDisplayMetrics().scaledDensity);
            testo.setTypeface(Prefs.LIGHT);
            pieno.setColor(Prefs.FG);
        }

        /** Orari "07:41" e "16:39"; [frazione] del giorno passata (0..1) o -1 se è notte; [etichetta] es. "domani". */
        void imposta(String alba, String tramonto, float frazione, String etichetta) {
            this.alba = alba;
            this.tramonto = tramonto;
            this.fatto = frazione;
            this.etichetta = etichetta == null ? "" : etichetta;
            invalidate();
        }

        @Override
        protected void onMeasure(int w, int h) {
            float d = getResources().getDisplayMetrics().density;
            setMeasuredDimension(resolveSize((int) (230 * d), w), (int) (78 * d));
        }

        /** Arco come ellisse (più largo che alto) da [da] ad [a] (frazioni 0..1 del giorno). */
        private static Path arco(float cx, float base, float rx, float ry, float da, float a) {
            Path p = new Path();
            int n = 48;
            for (int i = 0; i <= n; i++) {
                double t = Math.PI * (1 - (da + (a - da) * i / (float) n));
                float x = cx + (float) Math.cos(t) * rx, y = base - (float) Math.sin(t) * ry;
                if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
            }
            return p;
        }

        @Override
        protected void onDraw(Canvas c) {
            if (alba.isEmpty()) return;
            float d = getResources().getDisplayMetrics().density;
            float w = getWidth(), testoH = testo.getTextSize() + 6 * d;
            float base = getHeight() - testoH;           // orizzonte
            float rx = (w - 64 * d) / 2f, ry = base - 10 * d;
            float cx = w / 2f;
            c.drawLine(cx - rx - 22 * d, base, cx + rx + 22 * d, base, linea);
            if (fatto >= 0) {
                c.drawPath(arco(cx, base, rx, ry, 0, fatto), linea);
                c.drawPath(arco(cx, base, rx, ry, fatto, 1), tratteggio);
                double t = Math.PI * (1 - fatto);
                float sx = cx + (float) Math.cos(t) * rx, sy = base - (float) Math.sin(t) * ry;
                Paint alone = new Paint(pieno);
                alone.setAlpha(50);
                c.drawCircle(sx, sy, 8f * d, alone);
                c.drawCircle(sx, sy, 4.5f * d, pieno);
            } else {
                c.drawPath(arco(cx, base, rx, ry, 0, 1), tratteggio);
                Paint vuoto = new Paint(linea);
                vuoto.setColor(Prefs.FG);
                c.drawCircle(cx - rx, base, 3.5f * d, vuoto); // il sole che deve ancora sorgere
            }
            float y = getHeight() - 3 * d;
            testo.setTextAlign(Paint.Align.CENTER);
            c.drawText("↑ " + alba, cx - rx, y, testo);
            c.drawText("↓ " + tramonto, cx + rx, y, testo);
            if (!etichetta.isEmpty()) c.drawText(etichetta, cx, base - ry * 0.35f, testo);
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
