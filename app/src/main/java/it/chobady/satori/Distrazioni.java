package it.chobady.satori;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import java.util.HashSet;
import java.util.Set;

/**
 * App che distraggono: dopo N minuti di fila (10 di base) Satori mette davanti un avviso.
 * Durante un pomodoro o con IPERZEN quelle app non si aprono proprio.
 * Lo usa il servizio di accessibilità (VolumeKeys), che sa quale app è in primo piano.
 */
final class Distrazioni {

    private Distrazioni() { }

    /** App proposte la prima volta (solo quelle installate). */
    static final String[] TIPICHE = {
            "com.instagram.android", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.facebook.katana",
            "com.google.android.youtube", "app.revanced.android.youtube", "org.schabi.newpipe", "com.reddit.frontpage",
            "com.twitter.android", "com.netflix.mediaclient", "tv.twitch.android.app", "com.pinterest",
            "com.snapchat.android", "com.facebook.lite", "com.instagram.barcelona", "com.amazon.avod.thirdpartyclient",
            "com.disney.disneyplus", "it.subito", "com.linkedin.android", "com.vinted"};

    static final int[] MINUTI = {5, 10, 15, 20, 30, 45};

    /** Se l'app torna davanti entro questo tempo, il conteggio continua (non riparte da zero). */
    private static final long PAUSA_BREVE_MS = 60_000;

    private static final Handler h = new Handler(Looper.getMainLooper());
    private static String corrente;      // app che distrae in primo piano, o null
    private static long inizio;          // quando è iniziata la sessione
    private static long limite;          // dopo quanti ms avvisare (cresce con "ancora 5 minuti")
    private static boolean avvisato;
    private static String uscita;        // ultima app che distrae lasciata
    private static long uscitaAlle;
    private static Context app;

    // ------------------------------------------------------------------ impostazioni

    static Set<String> elenco(Context c) {
        if (!Prefs.sp(c).getBoolean("distrattiveInit", false)) {
            Set<String> s = new HashSet<>();
            for (String p : TIPICHE) if (Prefs.launchable(c, p)) s.add(p);
            Prefs.sp(c).edit().putStringSet("distrattive", s).putBoolean("distrattiveInit", true).apply();
        }
        return new HashSet<>(Prefs.sp(c).getStringSet("distrattive", new HashSet<>()));
    }

    static void setElenco(Context c, Set<String> s) { Prefs.sp(c).edit().putStringSet("distrattive", new HashSet<>(s)).apply(); }

    static int minuti(Context c) { return Prefs.sp(c).getInt("distrattiveMinuti", 10); }

    static void setMinuti(Context c, int m) { Prefs.sp(c).edit().putInt("distrattiveMinuti", m).apply(); }

    static boolean attivo(Context c) { return Prefs.sp(c).getBoolean("distrattiveOn", true); }

    static void setAttivo(Context c, boolean on) { Prefs.sp(c).edit().putBoolean("distrattiveOn", on).apply(); }

    // ------------------------------------------------------------------ app in primo piano

    /** Chiamato dal servizio di accessibilità quando cambia la finestra in primo piano. */
    static void primoPiano(Context c, String pkg, CharSequence classe) {
        if (pkg == null) return;
        app = c.getApplicationContext();
        if (classe != null && classe.toString().endsWith(".BloccoActivity")) return; // l'avviso stesso
        if (ignora(c, pkg)) return;
        boolean distrae = attivo(c) && elenco(c).contains(pkg);
        if (!distrae) { lascia(); return; }
        if (pkg.equals(corrente)) return;

        // pomodoro o IPERZEN: quell'app resta chiusa
        if (bloccoTotale(c)) {
            lascia();
            mostra(c, pkg, BloccoActivity.MODO_PAUSA);
            return;
        }
        long now = System.currentTimeMillis();
        if (pkg.equals(uscita) && now - uscitaAlle < PAUSA_BREVE_MS) {
            corrente = pkg; // ripresa dopo una pausa brevissima: il conteggio continua
        } else {
            corrente = pkg;
            inizio = now;
            limite = minuti(c) * 60_000L;
            avvisato = false;
        }
        h.removeCallbacks(controllo);
        h.postDelayed(controllo, 5_000);
    }

    private static void lascia() {
        if (corrente != null) { uscita = corrente; uscitaAlle = System.currentTimeMillis(); }
        corrente = null;
        h.removeCallbacks(controllo);
    }

    private static final Runnable controllo = new Runnable() {
        @Override public void run() {
            if (corrente == null || app == null) return;
            long passato = System.currentTimeMillis() - inizio;
            if (!avvisato && passato >= limite) {
                avvisato = true;
                mostra(app, corrente, BloccoActivity.MODO_AVVISO);
                return;
            }
            h.postDelayed(this, Math.max(5_000, Math.min(30_000, limite - passato)));
        }
    };

    /** "Ancora 5 minuti" dall'avviso. */
    static void ancora(int min) {
        limite += min * 60_000L;
        avvisato = false;
        h.removeCallbacks(controllo);
        h.postDelayed(controllo, min * 60_000L);
    }

    /** "Basta" dall'avviso: la sessione finisce davvero. */
    static void basta() {
        corrente = null;
        uscita = null;
        h.removeCallbacks(controllo);
    }

    static long minutiPassati(String pkg) {
        return pkg != null && pkg.equals(corrente) || pkg != null && pkg.equals(uscita)
                ? (System.currentTimeMillis() - inizio) / 60_000L : 0;
    }

    static boolean bloccoTotale(Context c) {
        if (Prefs.iperzen(c)) return true;
        return Pomodoro.endsAt(c) > System.currentTimeMillis() && !Pomodoro.isBreak(c);
    }

    private static void mostra(Context c, String pkg, int modo) {
        try {
            c.startActivity(new Intent(c, BloccoActivity.class)
                    .putExtra(BloccoActivity.EXTRA_PKG, pkg)
                    .putExtra(BloccoActivity.EXTRA_MODO, modo)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
        } catch (Exception ignored) { }
    }

    /** Finestre che non contano: Satori stesso (avviso compreso), la barra di sistema, la tastiera. */
    private static boolean ignora(Context c, String pkg) {
        if (pkg.equals("com.android.systemui") || pkg.equals("android")) return true;
        if (pkg.equals(c.getPackageName())) {
            // tornare a Satori (home) vuol dire lasciare l'app; l'avviso di Satori invece no
            return BloccoActivity.aperta;
        }
        try {
            String ime = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
            if (ime != null && ime.startsWith(pkg + "/")) return true;
        } catch (Exception ignored) { }
        return false;
    }
}
