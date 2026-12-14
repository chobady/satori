package it.chobady.satori;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.CornerPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** Simboli dei comandi musica (⏮ ▶ ⏸ ⏭) disegnati a mano: nitidi e nel colore del tema. */
final class MediaGlyph extends Drawable {

    static final int PREV = 0, PLAY = 1, PAUSE = 2, NEXT = 3;

    private final int kind;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final int size;

    MediaGlyph(int kind, int color, float roundPx, int sizePx) {
        this.kind = kind;
        this.size = sizePx;
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);
        if (roundPx > 0) p.setPathEffect(new CornerPathEffect(roundPx));
    }

    @Override
    public void draw(Canvas c) {
        Rect r = getBounds();
        float s = Math.min(r.width(), r.height());
        float x = r.left + (r.width() - s) / 2f, y = r.top + (r.height() - s) / 2f;
        path.reset();
        switch (kind) {
            case PLAY:
                path.moveTo(x + s * 0.22f, y + s * 0.10f);
                path.lineTo(x + s * 0.92f, y + s * 0.50f);
                path.lineTo(x + s * 0.22f, y + s * 0.90f);
                path.close();
                break;
            case PAUSE:
                path.addRect(x + s * 0.18f, y + s * 0.12f, x + s * 0.40f, y + s * 0.88f, Path.Direction.CW);
                path.addRect(x + s * 0.60f, y + s * 0.12f, x + s * 0.82f, y + s * 0.88f, Path.Direction.CW);
                break;
            case PREV:
                path.addRect(x + s * 0.12f, y + s * 0.16f, x + s * 0.26f, y + s * 0.84f, Path.Direction.CW);
                path.moveTo(x + s * 0.88f, y + s * 0.16f);
                path.lineTo(x + s * 0.30f, y + s * 0.50f);
                path.lineTo(x + s * 0.88f, y + s * 0.84f);
                path.close();
                break;
            default: // NEXT
                path.addRect(x + s * 0.74f, y + s * 0.16f, x + s * 0.88f, y + s * 0.84f, Path.Direction.CW);
                path.moveTo(x + s * 0.12f, y + s * 0.16f);
                path.lineTo(x + s * 0.70f, y + s * 0.50f);
                path.lineTo(x + s * 0.12f, y + s * 0.84f);
                path.close();
                break;
        }
        c.drawPath(path, p);
    }

    @Override public int getIntrinsicWidth() { return size; }
    @Override public int getIntrinsicHeight() { return size; }
    @Override public void setAlpha(int a) { p.setAlpha(a); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter f) { p.setColorFilter(f); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
