package it.chobady.satori;

import static org.junit.Assert.*;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

/** prova-emoji.ttc: una faccina arancione disegnata per il test, nello stesso formato (sbix, .ttc) di quelle del Mac. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34)
public class EmojiFontTest {

    private static boolean arancione(android.graphics.Typeface t) {
        Paint p = new Paint();
        p.setTypeface(t);
        p.setTextSize(64);
        Bitmap b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        new Canvas(b).drawText("\uD83D\uDE00", 8, 72, p);
        int n = 0;
        for (int y = 0; y < 96; y++) for (int x = 0; x < 96; x++) if (b.getPixel(x, y) == 0xFFFF7800) n++;
        return n > 500;
    }

    @Test public void delMac() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        try (InputStream in = getClass().getResourceAsStream("/prova-emoji.ttc")) { EmojiFont.importa(c, in, "Prova"); }
        assertTrue(EmojiFont.attivo(c));
        assertTrue(arancione(EmojiFont.typeface()));
        Prefs.caratteri(c);
        assertTrue("anche dentro il testo in Inter", arancione(Prefs.LIGHT));

        // tre avvii finiti male: si spegne da solo
        for (int i = 0; i < 4; i++) EmojiFont.avvio(c);
        assertFalse(EmojiFont.attivo(c));

        EmojiFont.togli(c);
        assertFalse(EmojiFont.file(c).exists());
        Prefs.caratteri(c);
        assertFalse(arancione(Prefs.LIGHT));
    }

    @Test public void rifiutati() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        try (InputStream in = c.getAssets().open("fonts/InterVariable.ttf")) { EmojiFont.importa(c, in, "Inter"); fail(); }
        catch (EmojiFont.Errore e) { assertTrue(e.getMessage(), e.getMessage().contains("non trovo emoji")); }
        try { EmojiFont.importa(c, new ByteArrayInputStream("PK\3\4 uno zip qualsiasi".getBytes()), "z"); fail(); }
        catch (EmojiFont.Errore e) { assertTrue(e.getMessage(), e.getMessage().contains("zip")); }
        assertFalse(EmojiFont.attivo(c));
    }
}
