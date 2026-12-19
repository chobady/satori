package it.chobady.satori;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;

/** Icone delle app su base nera rotonda, come l'icona di Satori. */
final class Icons {

    private Icons() { }

    static Drawable onBlack(Context c, String pkg, int size) {
        try {
            Drawable icon = c.getPackageManager().getApplicationIcon(pkg);
            Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(bmp);
            float r = size / 2f;

            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(Prefs.BG);
            cv.drawCircle(r, r, r, p);

            Path clip = new Path();
            clip.addCircle(r, r, r, Path.Direction.CW);
            cv.save();
            cv.clipPath(clip);

            Drawable fg = icon;
            if (Build.VERSION.SDK_INT >= 26 && icon instanceof AdaptiveIconDrawable) {
                AdaptiveIconDrawable a = (AdaptiveIconDrawable) icon;
                Drawable mono = Build.VERSION.SDK_INT >= 33 ? a.getMonochrome() : null;
                if (mono != null) {
                    fg = mono.mutate();
                    fg.setTint(Prefs.FG); // versione monocromatica: bianca su nero
                } else {
                    fg = a.getForeground(); // solo il disegno, senza lo sfondo colorato
                }
                // il livello adattivo è 1,5 volte la parte visibile
                int ext = Math.round(size * 0.25f);
                if (fg != null) fg.setBounds(-ext, -ext, size + ext, size + ext);
            } else {
                int in = Math.round(size * 0.16f);
                fg.setBounds(in, in, size - in, size - in);
            }
            if (fg != null) fg.draw(cv);
            cv.restore();

            // sottile bordo grigio, per staccare il cerchio dal nero dello sfondo
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, size / 48f));
            p.setColor(Prefs.RING);
            cv.drawCircle(r, r, r - p.getStrokeWidth() / 2f, p);

            return new BitmapDrawable(c.getResources(), bmp);
        } catch (Exception e) {
            return null;
        }
    }

    /** L'icona originale (con i suoi colori) in un cerchio, con il bordino grigio. */
    static Drawable colori(Context c, String pkg, int size) {
        Bitmap b = bitmapColori(c, pkg, size, true);
        return b == null ? null : new BitmapDrawable(c.getResources(), b);
    }

    /** Icona della home: a colori, o bianca su nero come le altre di Satori. */
    static Drawable tonda(Context c, String pkg, int size, boolean aColori) {
        Drawable d = aColori ? colori(c, pkg, size) : null;
        return d != null ? d : onBlack(c, pkg, size);
    }

    private static Bitmap bitmapColori(Context c, String pkg, int size, boolean bordo) {
        try {
            Drawable icon = c.getPackageManager().getApplicationIcon(pkg);
            Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(bmp);
            float r = size / 2f;
            Path clip = new Path();
            clip.addCircle(r, r, r, Path.Direction.CW);
            cv.save();
            cv.clipPath(clip);
            if (Build.VERSION.SDK_INT >= 26 && icon instanceof AdaptiveIconDrawable) {
                AdaptiveIconDrawable a = (AdaptiveIconDrawable) icon;
                int ext = Math.round(size * 0.25f);
                Drawable bg = a.getBackground(), fg = a.getForeground();
                if (bg != null) { bg.setBounds(-ext, -ext, size + ext, size + ext); bg.draw(cv); }
                if (fg != null) { fg.setBounds(-ext, -ext, size + ext, size + ext); fg.draw(cv); }
            } else {
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(0xFF1C1C1C);
                cv.drawCircle(r, r, r, p);
                int in = Math.round(size * 0.12f);
                icon.setBounds(in, in, size - in, size - in);
                icon.draw(cv);
            }
            cv.restore();
            if (bordo) {
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1f, size / 48f));
                p.setColor(Prefs.RING);
                cv.drawCircle(r, r, r - p.getStrokeWidth() / 2f, p);
            }
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }

    private static final java.util.Map<String, Float> TINTE = new java.util.HashMap<>();

    /**
     * Dove sta l'icona nell'arcobaleno: rosso, arancione, giallo, verde, azzurro, blu, viola, rosa
     * (da 0 a 360), poi le icone senza colore, dalle più chiare alle più scure (oltre 400).
     * Conta il colore che si vede di più, pesato per quanto è acceso.
     */
    static float tinta(Context c, String pkg) {
        Float t = TINTE.get(pkg);
        if (t != null) return t;
        float risultato = 999f;
        Bitmap b = bitmapColori(c, pkg, 48, false);
        if (b != null) {
            double x = 0, y = 0, peso = 0, luce = 0;
            int n = 0;
            float[] hsv = new float[3];
            for (int py = 0; py < 48; py += 2) for (int px = 0; px < 48; px += 2) {
                int col = b.getPixel(px, py);
                if ((col >>> 24) < 128) continue;
                android.graphics.Color.colorToHSV(col, hsv);
                n++;
                luce += hsv[2];
                double w = hsv[1] * hsv[2]; // conta il colore acceso, non il bianco o il nero
                w = w * w;
                if (w < 0.02) continue;
                x += Math.cos(Math.toRadians(hsv[0])) * w;
                y += Math.sin(Math.toRadians(hsv[0])) * w;
                peso += w;
            }
            b.recycle();
            if (n > 0 && peso / n > 0.04) {
                double h = Math.toDegrees(Math.atan2(y, x));
                if (h < 0) h += 360;
                // il rosso a cavallo dello zero: i rosa-rossi (oltre 345°) vanno insieme ai rossi
                h = (h + 15) % 360;
                risultato = (float) h;
            } else if (n > 0) {
                risultato = 400f + (float) (1 - luce / n) * 100f; // grigi: chiari prima, scuri dopo
            }
        }
        TINTE.put(pkg, risultato);
        return risultato;
    }
}
