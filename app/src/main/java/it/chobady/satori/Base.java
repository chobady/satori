package it.chobady.satori;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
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
        themeGen = Prefs.themeGen;
        super.onCreate(b);
        Window w = getWindow();
        if (Prefs.TERMINAL && Build.VERSION.SDK_INT >= 23) w.getDecorView().setForeground(new Scanlines(dp(3)));
        w.setStatusBarColor(Prefs.BG);
        w.setNavigationBarColor(Prefs.BG);
    }

    private int themeGen;

    @Override
    protected void onResume() {
        super.onResume();
        Prefs.applyTheme(this);
        if (themeGen != Prefs.themeGen) { recreate(); return; } // tema cambiato: ridisegno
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
        if (Prefs.TERMINAL) {
            // riquadro da terminale: angoli dritti, bordo pieno o tratteggiato
            if (highlight) g.setStroke(Math.max(1, dp(1)), Prefs.FG);
            else g.setStroke(Math.max(1, dp(1)), Prefs.DIM, dp(5), dp(3));
        } else {
            g.setCornerRadius(dp(14));
        }
        return g;
    }

    /** Leggero bagliore del fosforo attorno alle lettere (solo tema terminale). */
    static void glow(TextView t) {
        if (Prefs.TERMINAL) t.setShadowLayer(dpStatic(t, 3), 0, 0, (Prefs.FG & 0x00FFFFFF) | 0x55000000);
    }

    /**
     * Orologio grande. Col tema terminale usa cifre LCD a 7 segmenti e mostra,
     * dietro, i segmenti spenti ("88:88") come sul display di un orologio digitale.
     */
    protected View bigClock(android.widget.TextClock clock, float sp) {
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("HH:mm");
        clock.setTypeface(Prefs.CLOCK);
        clock.setTextColor(Prefs.FG);
        clock.setIncludeFontPadding(false);
        if (!Prefs.TERMINAL) { clock.setTextSize(sp); return clock; }
        float size = sp * 0.78f;
        clock.setTextSize(size);
        glow(clock);
        android.widget.FrameLayout f = new android.widget.FrameLayout(this);
        f.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView ghost = new TextView(this);
        ghost.setText("88:88");
        ghost.setTextSize(size);
        ghost.setTypeface(Prefs.CLOCK);
        ghost.setTextColor((Prefs.FG & 0x00FFFFFF) | 0x1A000000);
        ghost.setIncludeFontPadding(false);
        // ora e segmenti spenti allineati a destra: le cifre coincidono
        f.addView(ghost, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.END));
        f.addView(clock, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.END));
        return f;
    }

    protected TextView button(String label, View.OnClickListener l) {
        TextView t = text(label, 16, Prefs.FG, Prefs.REGULAR);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Prefs.CARD_HI);
        if (Prefs.TERMINAL) g.setStroke(Math.max(1, dp(1)), Prefs.DIM);
        else g.setCornerRadius(dp(12));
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
     * Riquadro musica (home e schermata di blocco): copertina, titolo, artista e
     * i comandi ⏮ ▶/⏸ ⏭. Null se non suona niente.
     */
    protected View musicCard(android.media.session.MediaController mc, Runnable after, View.OnClickListener onInfo) {
        if (mc == null || mc.getMetadata() == null) return null;
        android.media.MediaMetadata md = mc.getMetadata();
        CharSequence title = md.getText(android.media.MediaMetadata.METADATA_KEY_TITLE);
        CharSequence artist = md.getText(android.media.MediaMetadata.METADATA_KEY_ARTIST);
        if (android.text.TextUtils.isEmpty(title)) return null;
        // tema classico: lettore "glass" con barra di avanzamento; il tema terminale tiene il suo riquadro
        if (!Prefs.TERMINAL) return new GlassPlayer(this, mc, after, onInfo);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(android.view.Gravity.CENTER_VERTICAL);
        box.setBackground(card(false));
        box.setPadding(dp(10), dp(10), dp(4), dp(10));

        android.graphics.Bitmap art = cover(md);
        if (art != null) {
            android.widget.ImageView img = new android.widget.ImageView(this);
            img.setImageBitmap(art);
            img.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            final float radius = Prefs.TERMINAL ? 0 : dp(8);
            img.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View v, android.graphics.Outline o) {
                    o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
                }
            });
            img.setClipToOutline(true);
            if (Prefs.TERMINAL && Build.VERSION.SDK_INT >= 23) {
                GradientDrawable frame = new GradientDrawable();
                frame.setStroke(Math.max(1, dp(1)), Prefs.DIM);
                img.setForeground(frame);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(52), dp(52));
            lp.rightMargin = dp(12);
            box.addView(img, lp);
        } else {
            box.setPadding(dp(16), dp(10), dp(4), dp(10));
        }

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        TextView t = text(String.valueOf(title), 15, Prefs.FG, Prefs.MEDIUM);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(t);
        String sub = (artist != null ? artist + "  ·  " : "") + Prefs.label(this, mc.getPackageName()).toLowerCase(java.util.Locale.getDefault());
        TextView a = text(sub, 12, Prefs.DIM, Prefs.LIGHT);
        a.setSingleLine(true);
        a.setEllipsize(android.text.TextUtils.TruncateAt.END);
        a.setPadding(0, dp(2), 0, 0);
        info.addView(a);
        if (onInfo != null) info.setOnClickListener(onInfo);
        box.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        boolean playing = Music.isPlaying(mc);
        final String pkg = mc.getPackageName();
        box.addView(mediaButton(MediaGlyph.PREV, "Brano precedente", pkg, Music.PREV, after));
        box.addView(mediaButton(playing ? MediaGlyph.PAUSE : MediaGlyph.PLAY, playing ? "Pausa" : "Riproduci", pkg, Music.TOGGLE, after));
        box.addView(mediaButton(MediaGlyph.NEXT, "Brano successivo", pkg, Music.NEXT, after));
        return box;
    }

    private View mediaButton(int kind, String desc, String pkg, int cmd, Runnable after) {
        android.widget.ImageView b = new android.widget.ImageView(this);
        boolean main = kind == MediaGlyph.PLAY || kind == MediaGlyph.PAUSE;
        int size = main ? dp(22) : dp(18);
        b.setImageDrawable(new MediaGlyph(kind, Prefs.FG, Prefs.TERMINAL ? 0 : dp(2), size));
        b.setContentDescription(desc);
        b.setClickable(true);
        b.setFocusable(true);
        int pad = (dp(44) - size) / 2; // area da toccare di 44dp
        b.setPadding(pad, pad, pad, pad);
        b.setOnClickListener(v -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            v.animate().alpha(0.35f).setDuration(80).withEndAction(() -> v.animate().alpha(1f).setDuration(160).start()).start();
            Music.command(this, pkg, cmd);
            if (after != null) { v.postDelayed(after, 450); v.postDelayed(after, 1300); }
        });
        return b;
    }

    /** Copertina del brano, se l'app che suona la fornisce. */
    private static android.graphics.Bitmap cover(android.media.MediaMetadata md) {
        String[] keys = {android.media.MediaMetadata.METADATA_KEY_ALBUM_ART,
                android.media.MediaMetadata.METADATA_KEY_ART, android.media.MediaMetadata.METADATA_KEY_DISPLAY_ICON};
        for (String k : keys) {
            try {
                android.graphics.Bitmap b = md.getBitmap(k);
                if (b != null) return b;
            } catch (Exception ignored) { }
        }
        return null;
    }

    interface PkgAction { void run(String pkg); }

    /** Griglia 2×2 delle app fondamentali (home e schermata di blocco), icone su base nera. */
    protected void fillDock(LinearLayout dock, PkgAction tap, PkgAction longPress) {
        dock.removeAllViews();
        int size = dp(37);
        LinearLayout row = null;
        int inRow = 0;
        for (String pkg : Prefs.pinned(this)) {
            if (!Prefs.launchable(this, pkg)) continue;
            android.graphics.drawable.Drawable d = Icons.onBlack(this, pkg, size);
            if (d == null) continue;
            android.widget.ImageView iv = new android.widget.ImageView(this);
            iv.setImageDrawable(d);
            iv.setContentDescription(Prefs.label(this, pkg));
            iv.setOnClickListener(v -> tap.run(pkg));
            if (Integrations.hasShortcut(pkg)) {
                iv.setOnLongClickListener(v -> { longPress.run(pkg); return true; });
            }
            if (row == null || inRow == 2) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(android.view.Gravity.CENTER);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
                if (dock.getChildCount() > 0) rp.topMargin = dp(8);
                dock.addView(row, rp);
                inRow = 0;
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.leftMargin = dp(4);
            lp.rightMargin = dp(4);
            row.addView(iv, lp);
            inRow++;
        }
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

    /** Righe orizzontali scure, come su un vecchio monitor a tubo catodico. */
    static final class Scanlines extends android.graphics.drawable.Drawable {
        private final android.graphics.Paint p = new android.graphics.Paint();
        private final int step;
        Scanlines(int step) { this.step = Math.max(2, step); p.setColor(0x2E000000); }
        @Override public void draw(android.graphics.Canvas c) {
            android.graphics.Rect r = getBounds();
            for (int y = r.top; y < r.bottom; y += step) c.drawRect(r.left, y, r.right, y + step / 3f, p);
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    protected int dp(float v) { return Prefs.dp(this, v); }

    private static float dpStatic(View v, float d) { return d * v.getResources().getDisplayMetrics().density; }

    @Override
    public void setContentView(View view) {
        super.setContentView(view);
        themeTree(view);
    }

    /** Col tema terminale colora anche interruttori e campi di testo (niente bianco di Android). */
    protected void themeTree(View v) {
        if (!Prefs.TERMINAL || Build.VERSION.SDK_INT < 23 || v == null) return;
        if (v instanceof android.widget.Switch) {
            android.widget.Switch sw = (android.widget.Switch) v;
            int[][] st = {{android.R.attr.state_checked}, {}};
            sw.setThumbTintList(new android.content.res.ColorStateList(st, new int[]{Prefs.FG, Prefs.DIM}));
            sw.setTrackTintList(new android.content.res.ColorStateList(st,
                    new int[]{(Prefs.FG & 0x00FFFFFF) | 0x55000000, (Prefs.DIM & 0x00FFFFFF) | 0x33000000}));
            sw.setTextSize(Prefs.sz(16));
            glow(sw);
        } else if (v instanceof android.widget.EditText) {
            android.widget.EditText e = (android.widget.EditText) v;
            // Solo i campi con la riga standard di Android: colorare i riquadri di Satori
            // li riempiva tutti di verde e il testo spariva (es. "scrivi…" di WhatsApp).
            if (!(e.getBackground() instanceof GradientDrawable))
                e.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Prefs.DIM));
            e.setHighlightColor((Prefs.FG & 0x00FFFFFF) | 0x44000000);
            e.setHintTextColor(Prefs.DIM);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) themeTree(g.getChildAt(i));
        }
    }

    protected void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
