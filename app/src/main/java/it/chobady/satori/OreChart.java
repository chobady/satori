package it.chobady.satori;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** 24 barrette sottili, una per ora: si vede a colpo d'occhio quando usi il telefono. */
final class OreChart extends View {

    private final long[] ore;
    private final Paint barra = new Paint(Paint.ANTI_ALIAS_FLAG), forte = new Paint(Paint.ANTI_ALIAS_FLAG),
            vuota = new Paint(Paint.ANTI_ALIAS_FLAG), testo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    OreChart(Context c, long[] ore) {
        super(c);
        this.ore = ore;
        barra.setColor(0xFF7A7A7A);
        forte.setColor(Prefs.FG);
        vuota.setColor(0xFF1E1E1E);
        testo.setColor(Prefs.DIM);
        testo.setTextSize(Prefs.dp(c, 10));
        testo.setTypeface(Prefs.LIGHT);
        testo.setTextAlign(Paint.Align.CENTER);
        setContentDescription("Uso del telefono per ora del giorno");
    }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Prefs.dp(getContext(), 96));
    }

    @Override protected void onDraw(Canvas c) {
        long max = 1;
        for (long x : ore) max = Math.max(max, x);
        float etichette = Prefs.dp(getContext(), 16);
        float h = getHeight() - etichette, w = getWidth();
        float passo = w / 24f, larg = passo * 0.62f, raggio = larg / 2;
        // le 3 ore più usate in bianco pieno
        long terzo = 0;
        long[] ord = ore.clone();
        java.util.Arrays.sort(ord);
        terzo = ord[21];
        for (int i = 0; i < 24; i++) {
            float x0 = i * passo + (passo - larg) / 2;
            r.set(x0, 0, x0 + larg, h);
            c.drawRoundRect(r, raggio, raggio, vuota);
            if (ore[i] <= 0) continue;
            float alt = Math.max(larg, h * ore[i] / (float) max);
            r.set(x0, h - alt, x0 + larg, h);
            c.drawRoundRect(r, raggio, raggio, ore[i] >= terzo && ore[i] >= 5 * 60_000L ? forte : barra);
        }
        for (int i = 0; i <= 24; i += 6) {
            float x = Math.min(w - passo / 2, Math.max(passo / 2, i * passo));
            c.drawText(String.valueOf(i), x, getHeight() - Prefs.dp(getContext(), 2), testo);
        }
    }
}
