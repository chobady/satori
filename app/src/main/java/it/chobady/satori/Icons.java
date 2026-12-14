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
            p.setColor(0xFF000000);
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
            p.setColor(0xFF2E2E2E);
            cv.drawCircle(r, r, r - p.getStrokeWidth() / 2f, p);

            return new BitmapDrawable(c.getResources(), bmp);
        } catch (Exception e) {
            return null;
        }
    }
}
