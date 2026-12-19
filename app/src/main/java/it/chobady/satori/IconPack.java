package it.chobady.satori;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.InputStream;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pacchetti di icone (quelli fatti per Nova, ADW, Lawnchair…): leggo il loro appfilter.xml,
 * che dice quale disegno usare per ogni app, e lo uso per le icone della home e della schermata di blocco.
 * Le app che il pacchetto non conosce restano con la loro icona.
 */
final class IconPack {

    private IconPack() { }

    private static final String[] AZIONI = {"org.adw.launcher.THEMES", "com.novalauncher.THEME",
            "com.gau.go.launcherex.theme", "com.teslacoilsw.launcher.THEME", "app.lawnchair.icons.THEMED_ICON"};

    /** I pacchetti di icone installati: pacchetto → nome. */
    static Map<String, String> installati(Context c) {
        Map<String, String> out = new LinkedHashMap<>();
        PackageManager pm = c.getPackageManager();
        for (String a : AZIONI) {
            try {
                List<ResolveInfo> l = pm.queryIntentActivities(new Intent(a), PackageManager.GET_META_DATA);
                for (ResolveInfo r : l) {
                    String p = r.activityInfo.packageName;
                    if (!out.containsKey(p)) out.put(p, String.valueOf(r.loadLabel(pm)));
                }
            } catch (Exception ignored) { }
        }
        return out;
    }

    static String scelto(Context c) { return Prefs.sp(c).getString("iconPack", ""); }

    static void scegli(Context c, String pkg) {
        Prefs.sp(c).edit().putString("iconPack", pkg == null ? "" : pkg).apply();
        caricato = null;
        mappa = null;
    }

    private static String caricato;
    private static Map<String, String> mappa; // "pkg/activity" e "pkg" → nome del disegno
    private static Resources risorse;
    private static final Map<String, Drawable.ConstantState> CACHE = new HashMap<>();

    /** Il disegno del pacchetto per questa app, o null (nessun pacchetto scelto, o app che non conosce). */
    static Drawable icona(Context c, String pkg) {
        String pack = scelto(c);
        if (pack.isEmpty()) return null;
        if (!pack.equals(caricato)) carica(c, pack);
        if (mappa == null || risorse == null) return null;
        String nome = null;
        try {
            Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
            if (i != null && i.getComponent() != null) nome = mappa.get(pkg + "/" + i.getComponent().getClassName());
        } catch (Exception ignored) { }
        if (nome == null) nome = mappa.get(pkg);
        if (nome == null) return null;
        Drawable.ConstantState cs = CACHE.get(nome);
        if (cs != null) return cs.newDrawable(risorse).mutate();
        try {
            int id = risorse.getIdentifier(nome, "drawable", pack);
            if (id == 0) id = risorse.getIdentifier(nome, "mipmap", pack);
            if (id == 0) return null;
            Drawable d = risorse.getDrawable(id, null);
            if (d != null && d.getConstantState() != null) CACHE.put(nome, d.getConstantState());
            return d;
        } catch (Exception e) {
            return null;
        }
    }

    private static synchronized void carica(Context c, String pack) {
        caricato = pack;
        mappa = new HashMap<>();
        CACHE.clear();
        try {
            risorse = c.getPackageManager().getResourcesForApplication(pack);
        } catch (Exception e) {
            risorse = null;
            return;
        }
        XmlPullParser x = null;
        InputStream in = null;
        try {
            int id = risorse.getIdentifier("appfilter", "xml", pack);
            if (id != 0) x = risorse.getXml(id);
            else {
                in = risorse.getAssets().open("appfilter.xml");
                x = XmlPullParserFactory.newInstance().newPullParser();
                x.setInput(in, "UTF-8");
            }
            int ev;
            while ((ev = x.next()) != XmlPullParser.END_DOCUMENT) {
                if (ev != XmlPullParser.START_TAG || !"item".equals(x.getName())) continue;
                String comp = x.getAttributeValue(null, "component");
                String draw = x.getAttributeValue(null, "drawable");
                if (comp == null || draw == null) continue;
                // ComponentInfo{com.whatsapp/com.whatsapp.Main}
                int a = comp.indexOf('{'), b = comp.indexOf('}');
                if (a < 0 || b < a) continue;
                String ci = comp.substring(a + 1, b);
                int s = ci.indexOf('/');
                if (s <= 0) continue;
                String p = ci.substring(0, s), cls = ci.substring(s + 1);
                if (cls.startsWith(".")) cls = p + cls;
                mappa.put(p + "/" + cls, draw);
                if (!mappa.containsKey(p)) mappa.put(p, draw);
            }
        } catch (Exception ignored) {
        } finally {
            try { if (in != null) in.close(); } catch (Exception ignored) { }
        }
    }

    // ------------------------------------------------------------------ icone per i contatti

    /** Il pacchetto di icone scelto per i contatti della rubrica ("" = forme geometriche di Satori). */
    static String perContatti(Context c) { return Prefs.sp(c).getString("iconPackContatti", ""); }

    static void scegliPerContatti(Context c, String pkg) {
        Prefs.sp(c).edit().putString("iconPackContatti", pkg == null ? "" : pkg).apply();
        nomiDi = null;
    }

    private static String nomiDi;
    private static java.util.List<String> nomi;
    private static Resources risorseContatti;
    private static final Map<String, Drawable.ConstantState> CACHE_CONTATTI = new HashMap<>();

    /**
     * Un'icona del pacchetto per questo contatto: scelta a caso, ma sempre la stessa per lo stesso nome.
     * Null se non c'è un pacchetto scelto (si usano le forme geometriche).
     */
    static synchronized Drawable perContatto(Context c, String nome) {
        String pack = perContatti(c);
        if (pack.isEmpty()) return null;
        if (!pack.equals(nomiDi)) {
            nomiDi = pack;
            CACHE_CONTATTI.clear();
            Map<String, String> m = leggiMappa(c, pack);
            java.util.TreeSet<String> tutti = new java.util.TreeSet<>(m.values());
            nomi = new java.util.ArrayList<>(tutti);
            try { risorseContatti = c.getPackageManager().getResourcesForApplication(pack); } catch (Exception e) { risorseContatti = null; }
        }
        if (nomi == null || nomi.isEmpty() || risorseContatti == null) return null;
        long h = Forme.seme(nome);
        // provo qualche icona: alcune voci del pacchetto possono non avere il disegno
        for (int tentativo = 0; tentativo < 6; tentativo++) {
            String n = nomi.get((int) Math.floorMod(h + tentativo * 7919L, (long) nomi.size()));
            Drawable.ConstantState cs = CACHE_CONTATTI.get(n);
            if (cs != null) return cs.newDrawable(risorseContatti).mutate();
            try {
                int id = risorseContatti.getIdentifier(n, "drawable", pack);
                if (id == 0) id = risorseContatti.getIdentifier(n, "mipmap", pack);
                if (id == 0) continue;
                Drawable d = risorseContatti.getDrawable(id, null);
                if (d == null) continue;
                if (d.getConstantState() != null) CACHE_CONTATTI.put(n, d.getConstantState());
                return d;
            } catch (Exception ignored) { }
        }
        return null;
    }

    /** Legge l'appfilter.xml di un pacchetto: componente o pacchetto → nome del disegno. */
    private static Map<String, String> leggiMappa(Context c, String pack) {
        String prima = caricato;
        Map<String, String> primaMappa = mappa;
        Resources primeRisorse = risorse;
        carica(c, pack);
        Map<String, String> m = mappa == null ? new HashMap<>() : mappa;
        // rimetto com'era il pacchetto delle app
        caricato = prima;
        mappa = primaMappa;
        risorse = primeRisorse;
        CACHE.clear();
        return m;
    }
}
