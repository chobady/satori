package it.chobady.satori;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.SharedPreferences;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.HashSet;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class BackupTest {
    @Test public void giroCompleto() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        SharedPreferences p = c.getSharedPreferences("satori", 0), g = c.getSharedPreferences("glance", 0), i = c.getSharedPreferences("integrations", 0);
        p.edit().clear().putBoolean("b", true).putInt("i", 7).putLong("l", 9007199254740993L).putString("conti", "a\u001fb\n🎄")
                .putStringSet("home", new HashSet<>(Arrays.asList("x", "y"))).putString("opifexWidget", "vecchio").commit();
        g.edit().clear().putFloat("lat", 45.46f).commit();
        i.edit().clear().putString("opifexToken", "segreto").commit();
        byte[] f = Backup.file(c, "password1".toCharArray());
        assertFalse(new String(f, "ISO-8859-1").contains("segreto"));

        p.edit().clear().putString("nuova", "via").putString("opifexWidget", "di adesso").commit();
        g.edit().clear().commit();
        i.edit().clear().commit();
        Backup.ripristina(c, Backup.leggi(f, "password1".toCharArray()));
        assertTrue(p.getBoolean("b", false));
        assertEquals(7, p.getInt("i", 0));
        assertEquals(9007199254740993L, p.getLong("l", 0));
        assertEquals("a\u001fb\n🎄", p.getString("conti", ""));
        assertEquals(new HashSet<>(Arrays.asList("x", "y")), p.getStringSet("home", null));
        assertFalse(p.contains("nuova"));
        assertEquals("di adesso", p.getString("opifexWidget", "")); // le cose del momento non si toccano
        assertEquals(45.46f, g.getFloat("lat", 0), 0);
        assertEquals("segreto", i.getString("opifexToken", ""));
    }
}
