package it.chobady.satori;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Scegli le app della home e quali app possono mostrarti notifiche. */
public class SettingsActivity extends Activity {

    private Set<String> home;
    private Set<String> notif;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Prefs.BG);
        getWindow().setNavigationBarColor(Prefs.BG);
        home = Prefs.homeApps(this);
        notif = Prefs.notifApps(this);
        setContentView(buildUi());
    }

    @Override
    protected void onPause() {
        super.onPause();
        Prefs.setHomeApps(this, home);
        Prefs.setNotifApps(this, notif);
    }

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Prefs.BG);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = Prefs.dp(this, 22);
        col.setPadding(pad, Prefs.dp(this, 32), pad, Prefs.dp(this, 32));
        scroll.addView(col);

        col.addView(text("Impostazioni", 30, Prefs.FG, Prefs.THIN));
        col.addView(space(16));

        col.addView(button("Accesso alle notifiche  " + (Prefs.listenerEnabled(this) ? "✓" : "— da attivare"), v -> {
            try { startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); }
            catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        }));
        col.addView(button("Usa Satori come schermata Home", v -> {
            try { startActivity(new Intent(Settings.ACTION_HOME_SETTINGS)); }
            catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        }));
        col.addView(button("Fatto", v -> finish()));

        col.addView(space(24));
        col.addView(text("Per ogni app scegli:", 15, Prefs.DIM, Prefs.LIGHT));
        col.addView(text("HOME = compare nella lista (max " + Prefs.MAX_HOME_APPS + ")", 15, Prefs.DIM, Prefs.LIGHT));
        col.addView(text("AVVISI = le sue notifiche compaiono in home", 15, Prefs.DIM, Prefs.LIGHT));
        col.addView(space(12));

        LinearLayout header = row();
        TextView h0 = text("", 12, Prefs.DIM, Prefs.MEDIUM);
        header.addView(h0, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(colLabel("HOME"));
        header.addView(colLabel("AVVISI"));
        col.addView(header);

        for (Map.Entry<String, String> app : launchableApps().entrySet()) {
            final String pkg = app.getKey();
            LinearLayout r = row();
            TextView name = text(app.getValue(), 17, Prefs.FG, Prefs.LIGHT);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            r.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            CheckBox ch = checkbox(home.contains(pkg));
            ch.setOnCheckedChangeListener((cb, on) -> {
                if (on && !home.contains(pkg) && home.size() >= Prefs.MAX_HOME_APPS) {
                    cb.setChecked(false);
                    Toast.makeText(this, "Massimo " + Prefs.MAX_HOME_APPS + " app: è un detox 🙂", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (on) home.add(pkg); else home.remove(pkg);
            });
            r.addView(ch, cellParams());

            CheckBox cn = checkbox(notif.contains(pkg));
            cn.setOnCheckedChangeListener((cb, on) -> { if (on) notif.add(pkg); else notif.remove(pkg); });
            r.addView(cn, cellParams());
            col.addView(r);
        }

        col.addView(space(28));
        col.addView(text("Consiglio: in Opzioni sviluppatore → \"Simula spazio colore\" → Monocromia, il telefono diventa in scala di grigi ed è molto meno attraente da usare.",
                13, Prefs.DIM, Prefs.LIGHT));
        return scroll;
    }

    private Map<String, String> launchableApps() {
        PackageManager pm = getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(i, 0);
        List<String[]> pairs = new ArrayList<>();
        for (ResolveInfo ri : list) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            boolean dup = false;
            for (String[] p : pairs) if (p[0].equals(pkg)) { dup = true; break; }
            if (!dup) pairs.add(new String[]{pkg, ri.loadLabel(pm).toString()});
        }
        Collections.sort(pairs, (a, b) -> a[1].toLowerCase(Locale.getDefault()).compareTo(b[1].toLowerCase(Locale.getDefault())));
        Map<String, String> out = new LinkedHashMap<>();
        for (String[] p : pairs) out.put(p[0], p[1]);
        return out;
    }

    // ---------- helper grafici ----------

    private TextView text(CharSequence s, float sp, int color, android.graphics.Typeface tf) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(tf);
        return t;
    }

    private View space(int dp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, Prefs.dp(this, dp)));
        return v;
    }

    private TextView button(String label, View.OnClickListener l) {
        TextView t = text(label, 16, Prefs.FG, Prefs.REGULAR);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Prefs.CARD_HI);
        g.setCornerRadius(Prefs.dp(this, 12));
        t.setBackground(g);
        int p = Prefs.dp(this, 14);
        t.setPadding(p, p, p, p);
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Prefs.dp(this, 8);
        t.setLayoutParams(lp);
        return t;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, Prefs.dp(this, 2), 0, Prefs.dp(this, 2));
        return r;
    }

    private TextView colLabel(String s) {
        TextView t = text(s, 11, Prefs.DIM, Prefs.MEDIUM);
        t.setGravity(Gravity.CENTER);
        t.setLayoutParams(cellParams());
        return t;
    }

    private LinearLayout.LayoutParams cellParams() {
        return new LinearLayout.LayoutParams(Prefs.dp(this, 64), ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private CheckBox checkbox(boolean on) {
        CheckBox c = new CheckBox(this);
        c.setChecked(on);
        c.setGravity(Gravity.CENTER);
        return c;
    }
}
