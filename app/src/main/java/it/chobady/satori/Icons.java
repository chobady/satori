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
        Bitmap dalPacchetto = dalPacchetto(c, pkg, size);
        if (dalPacchetto != null) return new BitmapDrawable(c.getResources(), dalPacchetto);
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

    /** L'icona del pacchetto di icone scelto, già con la sua forma, o null. */
    private static Bitmap dalPacchetto(Context c, String pkg, int size) {
        Drawable d = IconPack.icona(c, pkg);
        if (d == null) return null;
        try {
            Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, size, size);
            d.draw(new Canvas(bmp));
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }

    /** Da chiamare quando cambia il pacchetto di icone: i colori vanno ricalcolati. */
    static void dimentica() { TINTE.clear(); }

    private static Bitmap bitmapColori(Context c, String pkg, int size, boolean bordo) {
        Bitmap dalPacchetto = dalPacchetto(c, pkg, size);
        if (dalPacchetto != null) return dalPacchetto;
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
     * Dove sta l'icona nell'arcobaleno, guardando il colore che occupa più spazio (come la vede l'occhio):
     * rosso, arancione, giallo, verde, azzurro, blu, viola, rosa (da 0 a 360); poi le icone soprattutto
     * bianche (400), grigie (500) e nere o scure (600). Un'icona bianca con un puntino rosso è bianca, non rossa.
     */
    static float tinta(Context c, String pkg) {
        Float t = TINTE.get(pkg);
        if (t != null) return t;
        float risultato = 999f;
        Bitmap b = bitmapColori(c, pkg, 48, false);
        if (b != null) {
            int[] conta = new int[12 + 3]; // 12 spicchi di colore da 30°, poi bianco, grigio, nero
            double[] sommaH = new double[12];
            float[] hsv = new float[3];
            int n = 0;
            for (int py = 0; py < 48; py++) for (int px = 0; px < 48; px++) {
                // solo dentro il cerchio
                int dx = px - 24, dy = py - 24;
                if (dx * dx + dy * dy > 23 * 23) continue;
                int col = b.getPixel(px, py);
                if ((col >>> 24) < 128) continue;
                android.graphics.Color.colorToHSV(col, hsv);
                n++;
                int k;
                if (hsv[2] < 0.22f) k = 14;                          // nero / scuro
                else if (hsv[1] < 0.18f) k = hsv[2] > 0.78f ? 12 : 13; // bianco / grigio
                else {
                    float h = (hsv[0] + 15) % 360;                   // il rosso a cavallo dello zero
                    k = (int) (h / 30);
                    sommaH[k] += h;
                }
                conta[k]++;
            }
            b.recycle();
            if (n > 0) {
                int best = 0;
                for (int k = 1; k < conta.length; k++) if (conta[k] > conta[best]) best = k;
                if (best < 12) risultato = (float) (sommaH[best] / conta[best]);
                else {
                    // dentro bianchi, grigi e neri: prima quelli che hanno un po' di colore, in ordine di colore
                    int colore = -1;
                    for (int k = 0; k < 12; k++) if (conta[k] > n / 12 && (colore < 0 || conta[k] > conta[colore])) colore = k;
                    risultato = 400 + (best - 12) * 100 + (colore < 0 ? 99 : (float) (sommaH[colore] / conta[colore]) / 4f);
                }
            }
        }
        TINTE.put(pkg, risultato);
        return risultato;
    }
}
