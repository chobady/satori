package it.chobady.satori;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Base comune: schermo intero senza barre di sistema + mattoncini grafici. */
abstract class Base extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        Prefs.applyTheme(this);
        super.onCreate(b);
        Window w = getWindow();
        w.setStatusBarColor(Prefs.BG);
        w.setNavigationBarColor(Prefs.BG);
    }


    @Override
    protected void onResume() {
        super.onResume();
        Prefs.applyTheme(this);
        applyImmersive();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyImmersive();
    }

    /** Nasconde barra di stato e barra di navigazione (si rivedono scorrendo dal bordo). */
    @SuppressWarnings("deprecation")
    protected void applyImmersive() {
        boolean hide = Prefs.hideBars(this);
        Window w = getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = w.getInsetsController();
            if (c == null) return;
            int types = WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars();
            if (hide) {
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                c.hide(types);
            } else {
                c.show(types);
            }
        } else {
            int flags = hide
                    ? View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                      | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    : 0;
            w.getDecorView().setSystemUiVisibility(flags);
        }
    }

    // ---------- mattoncini ----------

    protected TextView text(CharSequence s, float sp, int color, Typeface tf) {
        TextView t = new TextView(this);
        t.setText(Emoji.apply(this, s));
        t.setTextSize(Prefs.sz(sp));
        t.setTextColor(color);
        t.setTypeface(tf);
        glow(t);
        return t;
    }

    protected GradientDrawable card(boolean highlight) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(highlight ? Prefs.CARD_HI : Prefs.CARD);
        g.setCornerRadius(dp(14));
        return g;
    }

    /** Non fa più niente (serviva al vecchio tema terminale): resta perché è chiamato in tanti punti. */
    static void glow(TextView t) { }

    /** Orologio grande. */
    protected View bigClock(android.widget.TextClock clock, float sp) {
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("HH:mm");
        clock.setTypeface(Prefs.CLOCK);
        clock.setTextColor(Prefs.FG);
        clock.setIncludeFontPadding(false);
        clock.setTextSize(sp);
        return clock;
    }

    protected TextView button(String label, View.OnClickListener l) {
        TextView t = text(label, 16, Prefs.FG, Prefs.REGULAR);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Prefs.CARD_HI);
        g.setCornerRadius(dp(12));
        t.setBackground(g);
        int p = dp(14);
        t.setPadding(p, p, p, p);
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        t.setLayoutParams(lp);
        return t;
    }

    protected View space(int dpValue) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(dpValue)));
        return v;
    }

    protected LinearLayout column() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(Prefs.BG);
        int pad = dp(22);
        col.setPadding(pad, dp(32), pad, dp(24));
        return col;
    }

    /**
     * Lettore musicale "glass" (schermata di blocco): copertina, titolo, artista, barra di avanzamento
     * e i comandi ⏮ ▶/⏸ ⏭. Null se non suona niente.
     */
    protected View musicCard(android.media.session.MediaController mc, Runnable after, View.OnClickListener onInfo) {
        if (mc == null || mc.getMetadata() == null) return null;
        android.media.MediaMetadata md = mc.getMetadata();
        CharSequence title = md.getText(android.media.MediaMetadata.METADATA_KEY_TITLE);
        CharSequence artist = md.getText(android.media.MediaMetadata.METADATA_KEY_ARTIST);
        if (android.text.TextUtils.isEmpty(title)) return null;
        return new GlassPlayer(this, mc, after, onInfo);
    }

    /**
     * Foto della persona (es. il contatto WhatsApp che ti scrive) con la piccola icona dell'app
     * nell'angolo; se la notifica non ha una foto, l'icona dell'app su base nera.
     */
    protected View avatar(android.service.notification.StatusBarNotification s) {
        android.widget.FrameLayout f = new android.widget.FrameLayout(this);
        android.graphics.drawable.Drawable photo = null;
        try {
            android.graphics.drawable.Icon li = s.getNotification().getLargeIcon();
            if (li != null) photo = li.loadDrawable(this);
        } catch (Exception ignored) { }
        android.widget.ImageView main = new android.widget.ImageView(this);
        main.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        if (photo != null) {
            main.setImageDrawable(photo);
            main.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View v, android.graphics.Outline o) {
                    o.setOval(0, 0, v.getWidth(), v.getHeight());
                }
            });
            main.setClipToOutline(true);
            f.addView(main, new android.widget.FrameLayout.LayoutParams(dp(44), dp(44)));
            android.graphics.drawable.Drawable badge = Icons.tonda(this, s.getPackageName(), dp(18), true);
            if (badge != null) {
                android.widget.ImageView b = new android.widget.ImageView(this);
                b.setImageDrawable(badge);
                f.addView(b, new android.widget.FrameLayout.LayoutParams(dp(18), dp(18), Gravity.END | Gravity.BOTTOM));
            }
        } else {
            android.graphics.drawable.Drawable app = Icons.tonda(this, s.getPackageName(), dp(44), true);
            if (app != null) {
                main.setImageDrawable(app);
                // icona dell'app a colori, come quelle in fondo alla home, dentro un cerchio con un bordo sottile
                android.graphics.drawable.GradientDrawable anello = new android.graphics.drawable.GradientDrawable();
                anello.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                anello.setStroke(Math.max(1, dp(1)), 0xFF2E2E2E);
                f.setForeground(anello);
            } else {
                // niente icona: un cerchio con l'iniziale dell'app
                String l = Prefs.label(this, s.getPackageName());
                TextView ini = text(l.isEmpty() ? "·" : l.substring(0, 1).toUpperCase(java.util.Locale.getDefault()), 18, Prefs.FG, Prefs.LIGHT);
                ini.setGravity(Gravity.CENTER);
                android.graphics.drawable.GradientDrawable c = new android.graphics.drawable.GradientDrawable();
                c.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                c.setColor(0xFF1E1E1E);
                c.setStroke(Math.max(1, dp(1)), 0xFF2E2E2E);
                ini.setBackground(c);
                f.addView(ini, new android.widget.FrameLayout.LayoutParams(dp(44), dp(44)));
                return f;
            }
            f.addView(main, new android.widget.FrameLayout.LayoutParams(dp(44), dp(44)));
        }
        return f;
    }

    interface PkgAction { void run(String pkg); }

    /** Griglia 2×2 delle app fondamentali (home e schermata di blocco), icone su base nera. */
    protected void fillDock(LinearLayout dock, PkgAction tap, PkgAction longPress) {
        fillDock(dock, tap, longPress, 2, dp(12), Integer.MAX_VALUE);
    }

    /** Le app scelte in righe da [perRiga] (1 = in colonna), staccate di [gap], al massimo [max]. */
    protected void fillDock(LinearLayout dock, PkgAction tap, PkgAction longPress, int perRiga, int gap, int max) {
        // come le scadenze accanto all'orologio in home: cerchi da 42dp, 12dp fra l'uno e l'altro, a colori con un bordo sottile
        dock.removeAllViews();
        int size = dp(42), messe = 0;
        boolean colori = Prefs.iconeColori(this);
        LinearLayout row = null;
        int inRow = 0;
        for (String pkg : Prefs.pinned(this)) {
            if (!Prefs.launchable(this, pkg)) continue;
            android.graphics.drawable.Drawable d = Icons.tonda(this, pkg, size, colori);
            if (d == null) continue;
            android.widget.ImageView iv = new android.widget.ImageView(this);
            iv.setImageDrawable(d);
            // un anello sottile, così anche le icone con lo sfondo nero si staccano dal nero dello schermo
            GradientDrawable anello = new GradientDrawable();
            anello.setShape(GradientDrawable.OVAL);
            anello.setStroke(Math.max(1, dp(1)), 0xFF2E2E2E);
            iv.setForeground(anello);
            iv.setContentDescription(Prefs.label(this, pkg));
            iv.setOnClickListener(v -> tap.run(pkg));
            if (Integrations.hasShortcut(pkg)) {
                iv.setOnLongClickListener(v -> { longPress.run(pkg); return true; });
            }
            if (row == null || inRow == perRiga) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (dock.getChildCount() > 0) rp.topMargin = gap;
                dock.addView(row, rp);
                inRow = 0;
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            if (inRow > 0) lp.leftMargin = gap;
            row.addView(iv, lp);
            inRow++;
            if (++messe >= max) break;
        }
    }

    /**
     * Mette le cifre dell'ora a metà strada fra il bordo sinistro dello schermo e la griglia di icone a destra.
     * [margine] è il margine sinistro della pagina (la riga parte lì). Se la griglia non c'è, [senzaGriglia]
     * dice dove metterle (null = nessuno spostamento).
     */
    protected void centraOra(android.widget.TextView clock, View riga, View griglia, int margine, java.util.function.IntSupplier senzaGriglia) {
        riga.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            CharSequence ora = clock.getText();
            if (ora == null || ora.length() == 0) return;
            android.graphics.Rect inchiostro = new android.graphics.Rect();
            clock.getPaint().getTextBounds(ora.toString(), 0, ora.length(), inchiostro);
            float sinistra = clock.getLeft() + clock.getPaddingLeft() + inchiostro.left;
            float x;
            if (griglia.getVisibility() == View.VISIBLE && griglia.getWidth() > 0) {
                float voluto = (-margine + griglia.getLeft() - inchiostro.width()) / 2f;
                x = voluto - sinistra;
            } else {
                x = senzaGriglia == null ? 0 : senzaGriglia.getAsInt() - sinistra;
            }
            if (Math.abs(clock.getTranslationX() - x) > 0.5f) clock.setTranslationX(x);
        });
    }

    /** Allinea la griglia al centro delle cifre dell'ora (il testo ha spazio vuoto sopra). */
    protected void alignToDigits(android.widget.TextView clock, View clockBox, View target) {
        clock.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            android.graphics.Rect bounds = new android.graphics.Rect();
            clock.getPaint().getTextBounds("0", 0, 1, bounds);
            float digitsCenter = clock.getBaseline() + (bounds.top + bounds.bottom) / 2f;
            target.setTranslationY(digitsCenter + clock.getTop() - clockBox.getHeight() / 2f);
        });
    }

    protected int dp(float v) { return Prefs.dp(this, v); }

    private static float dpStatic(View v, float d) { return d * v.getResources().getDisplayMetrics().density; }

    @Override
    public void setContentView(View view) {
        super.setContentView(view);
        themeTree(view);
    }

    /** Serviva al vecchio tema terminale: resta vuoto perché è chiamato in più punti. */
    protected void themeTree(View v) { }

    protected void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
