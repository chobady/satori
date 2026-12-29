package it.chobady.satori;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.TextPaint;
import android.util.TypedValue;
import android.widget.TextClock;

/**
 * Le ore o i minuti in grande nella schermata di blocco. TextClock pensa solo a tenere l'ora giusta: misura e disegno
 * sono fatti qui, perché con le cifre ristrette Android poteva calcolare una larghezza troppo piccola
 * e mandare a capo la seconda cifra ("0" invece di "08").
 */
final class Cifre extends TextClock {
    private final TextPaint pennello = new TextPaint(Paint.ANTI_ALIAS_FLAG);

    Cifre(Context c, String formato, int corpo) {
        super(c);
        setFormat24Hour(formato);
        setFormat12Hour(formato);
        setTextColor(Prefs.FG);
        setTextSize(TypedValue.COMPLEX_UNIT_PX, corpo);
        pennello.setTypeface(Prefs.CLOCK_HOME);
        pennello.setColor(Prefs.FG);
        pennello.setTextSize(corpo);
        pennello.setTextScaleX(0.84f);
        pennello.setLetterSpacing(-0.035f);
        pennello.setTextAlign(Paint.Align.CENTER);
    }

    @Override
    protected void onMeasure(int w, int h) {
        float cifra = 0;
        for (int i = 0; i < 10; i++) cifra = Math.max(cifra, pennello.measureText(String.valueOf(i)));
        Paint.FontMetrics f = pennello.getFontMetrics();
        setMeasuredDimension((int) Math.ceil(cifra * 2), Math.round(f.descent - f.ascent));
    }

    @Override
    protected void onDraw(Canvas c) {
        CharSequence t = getText();
        if (t != null) c.drawText(t.toString(), getWidth() / 2f, -pennello.getFontMetrics().ascent, pennello);
    }
}
