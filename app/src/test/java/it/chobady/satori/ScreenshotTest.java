package it.chobady.satori;

import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Looper;
import android.os.Process;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.view.View;
import android.view.ViewGroup;

import org.robolectric.RuntimeEnvironment;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowPackageManager;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Arrays;
import java.util.HashSet;

/** Non è un vero test: fotografa le schermate (Pixel 10a, 1080×2424) per controllare la grafica. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w411dp-h923dp-port-420dpi")
public class ScreenshotTest {

    private static final int W = 1080, H = 2424;

    private void prepare(String theme) {
        Context c = RuntimeEnvironment.getApplication();
        ShadowPackageManager spm = shadowOf(c.getPackageManager());
        String[][] apps = {
                {"com.whatsapp", "WhatsApp"}, {"com.android.dialer", "Telefono"}, {"com.android.messaging", "Messaggi"},
                {"app.grapheneos.camera", "Fotocamera"}, {"com.brave.browser", "Brave"},
                {Prefs.OPIFEX, "Opifex"}, {Prefs.DIMMISPENSA, "Dimmispensa"}, {Prefs.SALVADANAIO, "Salvadanaio"}};
        for (String[] a : apps) {
            PackageInfo pi = new PackageInfo();
            pi.packageName = a[0];
            pi.applicationInfo = new ApplicationInfo();
            pi.applicationInfo.packageName = a[0];
            pi.applicationInfo.nonLocalizedLabel = a[1];
            spm.installPackage(pi);
            ComponentName cn = new ComponentName(a[0], a[0] + ".Main");
            spm.addActivityIfNotPresent(cn);
            IntentFilter f = new IntentFilter(Intent.ACTION_MAIN);
            f.addCategory(Intent.CATEGORY_LAUNCHER);
            f.addCategory(Intent.CATEGORY_DEFAULT);
            try { spm.addIntentFilterForActivity(cn, f); } catch (Exception ignored) { }
            // un'icona finta a tinta unita, per vedere dove stanno le app
            android.graphics.drawable.Drawable ic = new android.graphics.drawable.ColorDrawable(0xFF000000 | (a[1].hashCode() & 0x7F7F7F) + 0x303030);
            spm.setApplicationIcon(a[0], ic);
            spm.addActivityIcon(cn, ic);
        }
        SharedPreferences p = c.getSharedPreferences("satori", Context.MODE_PRIVATE);
        p.edit().clear()
                .putBoolean("init", true).putBoolean("pinnedInit", true).putBoolean("dimmiNotif", true)
                .putStringSet("ondateChi", new HashSet<>(Arrays.asList("Mamma", "Giulia"))).putStringSet("ondateGruppi", new HashSet<>(Arrays.asList("Famiglia")))
                .putStringSet("home", new HashSet<>(Arrays.asList("com.whatsapp", "com.android.dialer", "com.android.messaging", "app.grapheneos.camera", "com.brave.browser")))
                .putStringSet("notif", new HashSet<>(Arrays.asList("com.whatsapp", Prefs.OPIFEX, Prefs.DIMMISPENSA)))
                .putString("pinned", "com.whatsapp," + Prefs.OPIFEX + "," + Prefs.DIMMISPENSA + "," + Prefs.SALVADANAIO)
                .putString("theme", theme)
                .commit();
        // meteo finto per la schermata di blocco (icona, domani, arco del sole)
        java.text.SimpleDateFormat fd = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
        java.util.Calendar cal = java.util.Calendar.getInstance();
        String oggi = fd.format(cal.getTime());
        cal.add(java.util.Calendar.DAY_OF_YEAR, 1);
        String domani = fd.format(cal.getTime());
        c.getSharedPreferences("glance", Context.MODE_PRIVATE).edit().clear()
                .putString("city", "Milano").putString("cityName", "Milano").putFloat("lat", 45.46f).putFloat("lon", 9.19f)
                .putString("weather", "8° · poco nuvoloso · ↑11° ↓3°").putInt("weatherCode", 2)
                .putLong("weatherAt", System.currentTimeMillis())
                .putString("week", "[{\"date\":\"" + oggi + "\",\"code\":2,\"max\":11,\"min\":3,\"sunrise\":\"07:52\",\"sunset\":\"16:42\"},"
                        + "{\"date\":\"" + domani + "\",\"code\":61,\"max\":9,\"min\":4,\"prob\":70,\"sunrise\":\"07:53\",\"sunset\":\"16:42\"},"
                        + "{\"date\":\"" + java.time.LocalDate.now().plusDays(2) + "\",\"code\":3,\"max\":9,\"min\":4},{\"date\":\"" + java.time.LocalDate.now().plusDays(3) + "\",\"code\":0,\"max\":9,\"min\":4}]")
                .commit();
        Settings.Secure.putString(c.getContentResolver(), "enabled_notification_listeners",
                new ComponentName(c, NotifService.class).flattenToString());
        NotifService.demo = new StatusBarNotification[]{
                sbn(c, "com.whatsapp", 1, "Mario", "ci vediamo alle 8 da Gigi?", 60_000),
                sbn(c, "com.whatsapp", 2, "Mamma", "chiamami quando puoi", 300_000),
                sbn(c, Prefs.OPIFEX, 3, "Dentista alle 15:30", "promemoria", 600_000),
                sbn(c, Prefs.DIMMISPENSA, 4, "Scade domani", "yogurt greco", 3_600_000)};
        // conti alla rovescia di prova
        java.time.LocalDate og = java.time.LocalDate.now();
        java.util.List<Conto> conti = new java.util.ArrayList<>();
        conti.add(new Conto("t1", "✈️", "Londra", og.plusDays(16), false, true, og.minusDays(20)));
        conti.add(new Conto("t2", "🎂", "Mamma", og.plusDays(84), true, true, og.minusDays(200)));
        Conto volo = new Conto("t3", "🎵", "Concerto", og.plusDays(1), false, true, og.minusDays(40));
        volo.ora = 21; volo.minuto = 0;
        conti.add(volo);
        conti.add(new Conto("t4", "🎄", "Natale", og.plusDays(7), true, true, og.minusDays(300)));
        conti.add(new Conto("t5", "📚", "Esame", og.minusDays(4), false, true, og.minusDays(60)));
        c.getSharedPreferences("satori", Context.MODE_PRIVATE).edit().putString("conti", Conto.testo(conti)).commit();
        // riquadro di Opifex con dati finti (niente rete: l'ultima risposta è "appena arrivata")
        String opx = "{\"theme\":\"glaciale\",\"total\":3,\"done\":0,"
                + "\"slots\":[{\"p\":\"critico\",\"ring\":0},{\"p\":\"critico\",\"ring\":0},{\"p\":\"normale\",\"ring\":0}],"
                + "\"focus\":[{\"title\":\"ETA\",\"priority\":\"critico\",\"time\":\"09:00\"},{\"title\":\"Recinzione Giove\",\"priority\":\"critico\"}],"
                + "\"next\":[{\"title\":\"Salvare foto in Hard Disk\",\"priority\":\"importante\"},{\"title\":\"Sistemare Dash Cam\",\"priority\":\"normale\"}],"
                + "\"habits\":{\"done\":0,\"total\":0}}";
        c.getSharedPreferences("integrations", Context.MODE_PRIVATE).edit().putString("opifexToken", "prova").commit();
        c.getSharedPreferences("satori", Context.MODE_PRIVATE).edit()
                .putString("dimmiKey", "prova").putString("dispensaIcone", "{\"items\":[{\"name\":\"Banane\",\"days\":-1,\"img\":\"data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAoAAAAKCAYAAACNMs+9AAAAaElEQVR42mNgYGBg+P+2+z8DAcAEY/x/aPqfsMIvqxgYeMLwKmZiIBIwMTAwMLx/+5SgqYwYbuQJY2D4soqBUf40I1ar3799imICuslwhUJGzxiRnYCuGMUzQkbPGJFDAa+v4W5DUwwAjPYucTrMt+UAAAAASUVORK5CYII=\"},{\"name\":\"Latte\",\"days\":0,\"img\":\"data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAoAAAAKCAYAAACNMs+9AAAAX0lEQVR42mNgYGBgYLj4+z8DNrDpAVycBS548ff/ReIsKOriTj1kwFB4SZGFQYcX1cA4JDYTA5FgABWiBMW////hGDloUIOHgYHhymckzv///3Aq1DuACDcGRkYUZwEAE04kPW9YqAwAAAAASUVORK5CYII=\"},{\"name\":\"Yogurt\",\"days\":1,\"img\":\"data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAoAAAAKCAYAAACNMs+9AAAAbElEQVR42mNggIKXT2/+f/n05n8GYsCTB1dwKmZC5rCysjL8/v2bAZtiJmy6f//+jdtEdFPQ+SwwxpsTTQwMDAwMopKKDK+f38cwEa5QVFKRARsbw2oxqxZGmEmvn99nELNqYSToGYLBgw8AAPZJLGHM+qYRAAAAAElFTkSuQmCC\"},{\"name\":\"Insalata\",\"days\":3,\"img\":\"data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAoAAAAKCAYAAACNMs+9AAAASklEQVR42mNkQAar3P7D2WG7GJGlGLEqQgZQDUzoitYYRqLQMMCErgDGDjm/nAHTaqiJMMVwRUjuZEIWQDcF2UlMuDwykG5EC3AAucAqswB2hWMAAAAASUVORK5CYII=\"}]}").putLong("dispensaIconeT", System.currentTimeMillis())
                .putString("opifexWidget", opx).putLong("opifexWidgetT", System.currentTimeMillis()).commit();
        Prefs.applyTheme(c);
    }

    private static StatusBarNotification sbn(Context c, String pkg, int id, String title, String text, long ago) {
        Notification.Builder nb = new Notification.Builder(c, "demo")
                .setContentTitle(title).setContentText(text)
                .setSmallIcon(android.R.drawable.ic_dialog_info);
        if (pkg.equals("com.whatsapp")) {
            // "foto" del contatto: un cerchio colorato con l'iniziale
            Bitmap face = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(face);
            cv.drawColor(id == 1 ? 0xFF7A5C3E : 0xFF3E6A7A);
            android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            pt.setColor(0xFFFFFFFF);
            pt.setTextSize(64);
            pt.setTextAlign(android.graphics.Paint.Align.CENTER);
            cv.drawText(title.substring(0, 1), 60, 82, pt);
            nb.setLargeIcon(face);
        }
        Notification n = nb.build();
        long t = System.currentTimeMillis() - ago;
        n.when = t;
        return new StatusBarNotification(pkg, pkg, id, null, 0, 0, 0, n, Process.myUserHandle(), t);
    }

    private void shot(Activity a, String name) throws Exception {
        shadowOf(Looper.getMainLooper()).idle();
        View v = a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, W, H);
        shadowOf(Looper.getMainLooper()).idle();
        v.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, W, H);
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        File dir = new File("build/screens");
        dir.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(dir, name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }

    private void all(String theme) throws Exception {
        prepare(theme);
        Class<?>[] screens = {MainActivity.class, LockActivity.class, SettingsActivity.class, ToolsActivity.class, QuickAskActivity.class, ContiActivity.class, OndateActivity.class};
        for (Class<?> k : screens) {
            try {
                @SuppressWarnings("unchecked")
                Activity a = Robolectric.buildActivity((Class<? extends Activity>) k).setup().get();
                shot(a, theme + "-" + k.getSimpleName());
            } catch (Throwable e) {
                File dir = new File("build/screens");
                dir.mkdirs();
                try (java.io.PrintWriter w = new java.io.PrintWriter(new File(dir, theme + "-" + k.getSimpleName() + ".err.txt"))) { e.printStackTrace(w); }
            }
        }
    }


    /** La schermata di blocco con le attività di oggi intorno all'ora, telefono in carica. */
    @Test public void bloccoConAttivita() throws Exception {
        prepare("classico");
        Context c = RuntimeEnvironment.getApplication();
        Salute.setAttivo(c, true);
        Salute.provaDati(c, 6240, 4.8f, 310, 42);
        c.sendStickyBroadcast(new Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(android.os.BatteryManager.EXTRA_LEVEL, 92)
                .putExtra(android.os.BatteryManager.EXTRA_SCALE, 100)
                .putExtra(android.os.BatteryManager.EXTRA_STATUS, android.os.BatteryManager.BATTERY_STATUS_CHARGING));
        shot(Robolectric.buildActivity(LockActivity.class).setup().get(), "blocco-attivita");
        Salute.prova = true;
        Activity s = Robolectric.buildActivity(SettingsActivity.class, new Intent(c, SettingsActivity.class).putExtra("sezione", "blocco")).setup().get();
        shot(s, "impostazioni-blocco");
        Salute.prova = false;
        PackageInfo gb = new PackageInfo();
        gb.packageName = "nodomain.freeyourgadget.gadgetbridge";
        shadowOf(c.getPackageManager()).installPackage(gb);
        shot(Robolectric.buildActivity(SettingsActivity.class, new Intent(c, SettingsActivity.class).putExtra("sezione", "collegamenti")).setup().get(), "impostazioni-orologio");
    }

    /** Tutte le coppie di cifre si vedono intere, nessuna tagliata ai bordi. */
    @Test public void cifreIntere() throws Exception {
        prepare("classico");
        Prefs.caratteri(RuntimeEnvironment.getApplication());
        Cifre v = new Cifre(RuntimeEnvironment.getApplication(), "HH", 376);
        for (int n = 0; n < 60; n++) {
            String t = String.format("%02d", n);
            v.setText(t);
            v.measure(View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.AT_MOST));
            v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight());
            int w = v.getWidth(), h = v.getHeight();
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            v.draw(new Canvas(b));
            int[] px = new int[w * h];
            b.getPixels(px, 0, w, 0, 0, w, h);
            int sin = 0, des = 0, bordo = 0;
            for (int i = 0; i < px.length; i++) {
                if (px[i] >>> 24 < 128) continue;
                int x = i % w;
                if (x < w / 2) sin++; else des++;
                if (x == 0 || x == w - 1) bordo++;
            }
            org.junit.Assert.assertTrue(t + ": manca una cifra (" + sin + ", " + des + ")", sin > 8000 && des > 8000);
            org.junit.Assert.assertEquals(t + ": tagliata al bordo", 0, bordo);
            if (n == 8) try (FileOutputStream o = new FileOutputStream(new File(cartella(), "cifre-08.png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
        }
    }

    private static File cartella() { File d = new File("build/screens"); d.mkdirs(); return d; }

    /** Il riquadro musica da solo, con una copertina finta. */
    private void music(String theme) throws Exception {
        prepare(theme);
        Context c = RuntimeEnvironment.getApplication();
        android.media.session.MediaSession ses = new android.media.session.MediaSession(c, "demo");
        Bitmap art = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888);
        Canvas ac = new Canvas(art);
        android.graphics.Paint gp = new android.graphics.Paint();
        gp.setShader(new android.graphics.LinearGradient(0, 0, 300, 300, 0xFFE0703A, 0xFF3A2A7A, android.graphics.Shader.TileMode.CLAMP));
        ac.drawRect(0, 0, 300, 300, gp);
        gp.setShader(null);
        gp.setColor(0x66FFFFFF);
        ac.drawCircle(190, 120, 70, gp);
        ses.setMetadata(new android.media.MediaMetadata.Builder()
                .putString(android.media.MediaMetadata.METADATA_KEY_TITLE, "Teardrop")
                .putString(android.media.MediaMetadata.METADATA_KEY_ARTIST, "Massive Attack")
                .putBitmap(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART, art).build());
        ses.setPlaybackState(new android.media.session.PlaybackState.Builder()
                .setState(android.media.session.PlaybackState.STATE_PLAYING, 0, 1f).build());
        android.media.session.MediaController mc = new android.media.session.MediaController(c, ses.getSessionToken());
        android.media.MediaMetadata md = new android.media.MediaMetadata.Builder()
                .putLong(android.media.MediaMetadata.METADATA_KEY_DURATION, 330_000)
                .putString(android.media.MediaMetadata.METADATA_KEY_TITLE, "Teardrop")
                .putString(android.media.MediaMetadata.METADATA_KEY_ARTIST, "Massive Attack")
                .putBitmap(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART, art).build();
        org.robolectric.shadows.ShadowMediaController smc = shadowOf(mc);
        smc.setMetadata(md);
        smc.setPlaybackState(new android.media.session.PlaybackState.Builder()
                .setActions(android.media.session.PlaybackState.ACTION_SEEK_TO)
                .setState(android.media.session.PlaybackState.STATE_PLAYING, 112_000, 0f).build());
        smc.setPackageName("com.apple.android.music");
        try {
            SettingsActivity a = Robolectric.buildActivity(SettingsActivity.class).setup().get();
            android.widget.LinearLayout col = new android.widget.LinearLayout(a);
            col.setOrientation(android.widget.LinearLayout.VERTICAL);
            col.setBackgroundColor(Prefs.BG);
            col.setPadding(60, 200, 60, 0);
            View card = a.musicCard(mc, null, null);
            if (card != null) col.addView(card);
            a.setContentView(col);
            shot(a, "musica-" + theme);
        } catch (Throwable e) {
            File dir = new File("build/screens");
            dir.mkdirs();
            try (java.io.PrintWriter w = new java.io.PrintWriter(new File(dir, "musica-" + theme + ".err.txt"))) { e.printStackTrace(w); }
        }
    }


    /** I disegni della schermata di blocco, tutti insieme (la torcia anche accesa). */
    @Test public void disegni() throws Exception {
        prepare("classico");
        SettingsActivity a = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        android.widget.LinearLayout col = new android.widget.LinearLayout(a);
        col.setOrientation(android.widget.LinearLayout.VERTICAL);
        col.setBackgroundColor(Prefs.BG);
        col.setPadding(60, 200, 60, 0);
        android.widget.LinearLayout riga = new android.widget.LinearLayout(a);
        for (int t = 0; t <= 8; t++) {
            Disegni.Meteo m = new Disegni.Meteo(a, Prefs.FG);
            m.setTipo(t);
            riga.addView(m, new android.widget.LinearLayout.LayoutParams(100, 100));
        }
        col.addView(riga);
        int[] giorno = {7 * 60 + 25, 7 * 60 + 59, 16 * 60 + 42, 17 * 60 + 16};
        int[] ore = {7 * 60 + 40, 12 * 60, 16 * 60 + 58, -1};
        for (int o : ore) {
            Disegni.LineaSole l = new Disegni.LineaSole(a);
            l.imposta(giorno, o, o < 0);
            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(580, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = 50;
            col.addView(l, lp);
        }
        Disegni.Torcia t = new Disegni.Torcia(a);
        t.setVisibility(View.VISIBLE);
        col.addView(t);
        // i disegni dei contatti senza foto
        String[] nomi = {"Mamma", "Papa", "Mario", "Gigi", "Aleccina", "Giulia", "Dentista", "Lorenzo", "Sara", "Nonna",
                "Luca", "Francesca", "Elena", "Paolo", "Andrea", "Matteo", "Zia Anna", "Davide"};
        android.widget.LinearLayout r2 = null;
        for (int i = 0; i < nomi.length; i++) {
            if (i % 6 == 0) {
                r2 = new android.widget.LinearLayout(a);
                android.widget.LinearLayout.LayoutParams rp = new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rp.topMargin = 30;
                col.addView(r2, rp);
            }
            android.widget.ImageView iv = new android.widget.ImageView(a);
            iv.setImageDrawable(new Volti.Disegno(nomi[i], true));
            android.widget.LinearLayout.LayoutParams ip = new android.widget.LinearLayout.LayoutParams(130, 130);
            ip.rightMargin = 30;
            r2.addView(iv, ip);
        }
        a.setContentView(col);
        shot(a, "disegni");
    }

    @Test public void musicaClassico() throws Exception { music("classico"); }

    @Test public void classico() throws Exception { all("classico"); }

    /** La pagina per creare un conto alla rovescia (griglia delle emoji). */
    @Test public void contiNuovo() throws Exception {
        prepare("classico");
        Intent i = new Intent(RuntimeEnvironment.getApplication(), ContiActivity.class).putExtra(ContiActivity.EXTRA_NUOVO, true);
        Activity a = Robolectric.buildActivity(ContiActivity.class, i).setup().get();
        shot(a, "conti-nuovo");
        // la ricerca delle emoji con una parola
        android.widget.EditText cerca = trovaCampo(a.getWindow().getDecorView(), "cerca");
        if (cerca != null) {
            cerca.setText("mare");
            shot(a, "conti-cerca");
        }
    }

    private static android.widget.EditText trovaCampo(View v, String hint) {
        if (v instanceof android.widget.EditText && ((android.widget.EditText) v).getHint() != null
                && ((android.widget.EditText) v).getHint().toString().startsWith(hint)) return (android.widget.EditText) v;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.widget.EditText e = trovaCampo(g.getChildAt(i), hint);
                if (e != null) return e;
            }
        }
        return null;
    }
}
