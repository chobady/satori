package it.chobady.satori;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/**
 * Un conto alla rovescia nella schermata di blocco: un cerchio grande come un'app con la sua emoji e,
 * a cavallo del bordo in basso, una targhetta con quanto manca ("7g", "6h", "oggi"). Nelle ultime 24 ore la targhetta è bianca.
 */
final class Gettone extends View {
    private final Conto conto;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    Gettone(Context c, Conto conto) {
        super(c);
        this.conto = conto;
        setContentDescription(conto.frase(java.time.LocalDate.now()));
    }

    /** Dove finisce il numero e comincia l'unità: "120g" → 3, "oggi" → 4 (tutto numero). */
    static int numero(String s) {
        int n = 0;
        while (n < s.length() && Character.isDigit(s.charAt(n))) n++;
        return n == 0 ? s.length() : n;
    }

    @Override
    protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density, s = getWidth(), m = s / 2;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF1B1B1D);
        c.drawCircle(m, m, m, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1, d));
        p.setColor(0xFF2E2E2E); // lo stesso anello delle app
        c.drawCircle(m, m, m - d / 2, p);

        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(Prefs.FG);
        p.setTypeface(EmojiFont.typeface() != null ? EmojiFont.typeface() : Prefs.LIGHT);
        p.setTextSize(s * 0.44f);
        Paint.FontMetrics f = p.getFontMetrics();
        c.drawText(conto.emoji, m, m - s * 0.115f - (f.ascent + f.descent) / 2, p);

        java.time.LocalDateTime adesso = java.time.LocalDateTime.now();
        String t = conto.breve(adesso);
        boolean presto = !t.endsWith("g") && !t.endsWith("fa"); // ore, minuti, oggi
        int n = numero(t);
        String num = t.substring(0, n), unita = t.substring(n);
        p.setTextAlign(Paint.Align.LEFT);
        p.setTypeface(Prefs.MEDIUM);
        p.setTextSize(12 * d);
        float ln = p.measureText(num), lu = unita.isEmpty() ? 0 : p.measureText(unita) + 0.8f * d;
        float alta = 17 * d, larga = Math.max(26 * d, ln + lu + 12 * d), y = s - 2.5f * d;
        // un filo nero intorno la stacca dal cerchio
        p.setColor(Prefs.BG);
        c.drawRoundRect(m - larga / 2 - 2 * d, y - alta / 2 - 2 * d, m + larga / 2 + 2 * d, y + alta / 2 + 2 * d, alta, alta, p);
        p.setColor(presto ? Prefs.FG : 0xFF2C2C2F);
        c.drawRoundRect(m - larga / 2, y - alta / 2, m + larga / 2, y + alta / 2, alta / 2, alta / 2, p);
        f = p.getFontMetrics();
        android.graphics.Rect r = new android.graphics.Rect();
        p.getTextBounds("0", 0, 1, r);
        float base = y - (r.top + r.bottom) / 2f, x = m - (ln + lu) / 2;
        p.setColor(presto ? 0xFF000000 : Prefs.FG);
        c.drawText(num, x, base, p);
        if (!unita.isEmpty()) {
            p.setColor(presto ? 0xFF5A5A5A : 0xFF9C9CA2);
            c.drawText(unita, x + ln + 0.8f * d, base, p);
        }
    }
}
