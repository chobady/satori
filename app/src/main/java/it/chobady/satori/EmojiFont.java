package it.chobady.satori;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.fonts.Font;
import android.graphics.fonts.FontFamily;
import android.graphics.text.PositionedGlyphs;
import android.graphics.text.TextRunShaper;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Emoji con un font scelto da te (per esempio «Apple Color Emoji.ttc» copiato dal tuo Mac), solo dentro Satori.
 * Il file resta sul telefono: non fa parte dell'app né del backup.
 * Prima di accettarlo lo provo davvero, disegnando un'emoji: così un formato che Android non sa leggere non passa.
 */
final class EmojiFont {

    private static final String ON = "emojiFont", NOME = "emojiFontNome", AVVII = "emojiFontAvvii";
    private static final long MASSIMO = 400_000_000L;

    private static Typeface tf;
    private static FontFamily famiglia;

    private EmojiFont() { }

    static final class Errore extends Exception { Errore(String m) { super(m); } }

    static File file(Context c) { return new File(c.getFilesDir(), "emoji.font"); }

    static boolean attivo(Context c) { return Prefs.sp(c).getBoolean(ON, false) && file(c).exists(); }

    static String nome(Context c) { return Prefs.sp(c).getString(NOME, ""); }

    /** Il carattere scelto, null se non c'è. */
    static Typeface typeface() { return tf; }

    /** Da aggiungere come riserva ai caratteri del testo. */
    static FontFamily famiglia() { return famiglia; }

    /**
     * Carica il font all'avvio. Se per colpa sua Satori si chiudesse da solo, sarebbe un guaio (è la home del telefono):
     * dopo tre avvii finiti male di fila lo spengo.
     */
    static void avvio(Context c) {
        if (!attivo(c)) return;
        SharedPreferences p = Prefs.sp(c);
        int n = p.getInt(AVVII, 0);
        if (n >= 3) { p.edit().putBoolean(ON, false).putInt(AVVII, 0).commit(); return; }
        p.edit().putInt(AVVII, n + 1).commit();
        new Handler(Looper.getMainLooper()).postDelayed(() -> p.edit().putInt(AVVII, 0).apply(), 8000);
        carica(c);
    }

    private static void carica(Context c) {
        tf = null;
        famiglia = null;
        if (!attivo(c)) return;
        try {
            tf = typefaceDi(file(c));
            if (Build.VERSION.SDK_INT >= 29) famiglia = new FontFamily.Builder(new Font.Builder(file(c)).build()).build();
        } catch (Throwable e) { tf = null; famiglia = null; }
    }

    private static Typeface typefaceDi(File f) {
        return new Typeface.Builder(f).setTtcIndex(0).setFallback("sans-serif").build();
    }

    /** Copia, prova e attiva il font. Va chiamato fuori dal thread principale. */
    static void importa(Context c, Uri u, String nome) throws Exception {
        try (InputStream in = c.getContentResolver().openInputStream(u)) { importa(c, in, nome); }
    }

    static void importa(Context c, InputStream in, String nome) throws Exception {
        File t = new File(c.getFilesDir(), "emoji.font.prova");
        try {
            try (OutputStream out = new FileOutputStream(t)) {
                byte[] b = new byte[1 << 16];
                long tot = 0;
                int n;
                while ((n = in.read(b)) > 0) {
                    if (tot == 0 && !sembraFont(b, n)) throw new Errore(b[0] == 'P' && b[1] == 'K'
                            ? "Questo è uno zip: scegli il file del font (.ttc o .ttf)." : "Questo non è un font (.ttc o .ttf).");
                    if ((tot += n) > MASSIMO) throw new Errore("Questo file è troppo grande.");
                    out.write(b, 0, n);
                }
            }
            if (!disegna(t)) throw new Errore("In questo font non trovo emoji a colori che Android sappia disegnare.");
            if (!t.renameTo(file(c))) throw new Errore("Non riesco a salvarlo: forse manca spazio.");
            Prefs.sp(c).edit().putBoolean(ON, true).putString(NOME, nome == null ? "" : nome).putInt(AVVII, 0).commit();
        } finally {
            t.delete();
        }
        carica(c);
    }

    static void togli(Context c) {
        Prefs.sp(c).edit().remove(ON).remove(NOME).remove(AVVII).commit();
        file(c).delete();
        tf = null;
        famiglia = null;
    }

    private static boolean sembraFont(byte[] b, int n) {
        if (n < 12) return false;
        int m = ((b[0] & 255) << 24) | ((b[1] & 255) << 16) | ((b[2] & 255) << 8) | (b[3] & 255);
        return m == 0x00010000 || m == 0x74746366 /* ttcf */ || m == 0x4F54544F /* OTTO */ || m == 0x74727565 /* true */;
    }

    /** Vero se 😀 esce proprio da questo file, e a colori. */
    static boolean disegna(File f) {
        try {
            Typeface t = typefaceDi(f);
            if (t == null) return false;
            String e = "\uD83D\uDE00";
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setTypeface(t);
            p.setTextSize(64);
            p.setColor(Color.WHITE);
            if (Build.VERSION.SDK_INT >= 31) {
                // senza questo controllo passerebbe qualsiasi font: Android ci metterebbe le sue emoji
                PositionedGlyphs g = TextRunShaper.shapeTextRun(e, 0, e.length(), 0, e.length(), 0, 0, false, p);
                if (g.glyphCount() == 0 || g.getGlyphId(0) == 0 || g.getFont(0).getFile() == null
                        || !g.getFont(0).getFile().getCanonicalPath().equals(f.getCanonicalPath())) return false;
            }
            Bitmap b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
            new Canvas(b).drawText(e, 8, 72, p);
            int colorati = 0;
            for (int y = 0; y < 96; y++) for (int x = 0; x < 96; x++) {
                int k = b.getPixel(x, y);
                int r = Color.red(k), v = Color.green(k), l = Color.blue(k);
                if (Color.alpha(k) > 128 && Math.max(r, Math.max(v, l)) - Math.min(r, Math.min(v, l)) > 40) colorati++;
            }
            return colorati > 200;
        } catch (Throwable x) { return false; }
    }
}
