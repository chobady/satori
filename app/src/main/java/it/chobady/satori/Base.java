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
        super.onCreate(b);
        Window w = getWindow();
        w.setStatusBarColor(Prefs.BG);
        w.setNavigationBarColor(Prefs.BG);
    }

    @Override
    protected void onResume() {
        super.onResume();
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
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(tf);
        return t;
    }

    protected GradientDrawable card(boolean highlight) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(highlight ? Prefs.CARD_HI : Prefs.CARD);
        g.setCornerRadius(dp(14));
        return g;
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

    protected int dp(float v) { return Prefs.dp(this, v); }

    protected void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
