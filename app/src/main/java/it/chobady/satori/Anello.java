package it.chobady.satori;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.view.View;

/** Quattro linee colorate, una dentro l'altra, intorno all'ora: quanto manca agli obiettivi di oggi (dall'esterno: passi, distanza, calorie, allenamento). */
final class Anello extends View {
    static final int LARGO = 223, ALTO = 309; // dp
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path giro = new Path(), pezzo = new Path();
    private final PathMeasure misura = new PathMeasure();

    Anello(Context c) {
        super(c);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        descrivi();
    }

    void aggiorna() { descrivi(); invalidate(); }

    private void descrivi() {
        StringBuilder s = new StringBuilder("Attività di oggi");
        for (int i = 0; i < 4; i++) s.append(", ").append(Salute.NOMI[i]).append(": ").append(Salute.scrivi(i, Salute.valore(getContext(), i)));
        setContentDescription(s);
    }

    @Override
    protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density, spesso = 3.4f * d, passo = 6.5f * d;
        p.setStrokeWidth(spesso);
        for (int i = 0; i < 4; i++) {
            float o = spesso / 2 + i * passo;
            rettangolo(o, o, getWidth() - o, getHeight() - o, 36 * d - i * passo);
            int col = Salute.colore(getContext(), i);
            p.setColor(col);
            p.setAlpha(50);
            c.drawPath(giro, p);
            float parte = Salute.parte(Salute.valore(getContext(), i), Salute.obiettivo(getContext(), i));
            if (parte <= 0) continue;
            p.setAlpha(255);
            if (parte >= 1) { c.drawPath(giro, p); continue; }
            misura.setPath(giro, false);
            pezzo.rewind();
            misura.getSegment(0, misura.getLength() * parte, pezzo, true);
            c.drawPath(pezzo, p);
        }
    }

    /** Parte dal centro in alto e gira in senso orario. */
    private void rettangolo(float l, float t, float r, float b, float g) {
        float m = (l + r) / 2;
        giro.rewind();
        giro.moveTo(m, t);
        giro.lineTo(r - g, t);
        giro.arcTo(r - 2 * g, t, r, t + 2 * g, -90, 90, false);
        giro.lineTo(r, b - g);
        giro.arcTo(r - 2 * g, b - 2 * g, r, b, 0, 90, false);
        giro.lineTo(l + g, b);
        giro.arcTo(l, b - 2 * g, l + 2 * g, b, 90, 90, false);
        giro.lineTo(l, t + g);
        giro.arcTo(l, t, l + 2 * g, t + 2 * g, 180, 90, false);
        giro.close();
    }
}
