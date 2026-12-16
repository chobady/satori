package it.chobady.satori;

import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Quanto usi il telefono: oggi, per app, ultimi 7 giorni. */
public class StatsActivity extends Base {

    private LinearLayout col;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Prefs.BG);
        scroll.setVerticalScrollBarEnabled(false);
        col = column();
        scroll.addView(col);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        col.removeAllViews();
        col.addView(text("Statistiche", 30, Prefs.FG, Prefs.THIN));
        col.addView(space(16));

        if (!Stats.granted(this)) {
            col.addView(text("Per contare il tempo davanti allo schermo, Satori ha bisogno dell'accesso ai dati di utilizzo. Restano sul telefono, non vanno da nessuna parte.",
                    15, Prefs.DIM, Prefs.LIGHT));
            col.addView(space(12));
            col.addView(button("Consenti accesso all'utilizzo", v -> {
                try { startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); }
                catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            }));
            return;
        }

        col.addView(text("calcolo…", 15, Prefs.DIM, Prefs.LIGHT));
        new Thread(() -> {
            // solo i giorni da quando Satori è su questo telefono (massimo 7)
            long first = Stats.firstDay(this);
            List<Stats.Day> days = new ArrayList<>();
            for (int i = 0; i < 7; i++) {
                if (i > 0 && Stats.startOfDay(i) < first) break;
                days.add(Stats.day(this, i));
            }
            runOnUiThread(() -> render(days));
        }).start();
    }

    private boolean pickerOpen = false;

    private int excludedInstalled(Set<String> ex) {
        int n = 0;
        for (String p : ex) if (getPackageManager().getLaunchIntentForPackage(p) != null) n++;
        return n;
    }

    /** Tutte le app del telefono: tocca per decidere se il loro tempo conta. */
    private void renderPicker(Set<String> excluded, List<Stats.Day> days) {
        android.content.Intent main = new android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER);
        List<android.content.pm.ResolveInfo> all = getPackageManager().queryIntentActivities(main, 0);
        java.util.TreeMap<String, String> byLabel = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (android.content.pm.ResolveInfo r : all) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            byLabel.put(String.valueOf(r.loadLabel(getPackageManager())) + "\u0000" + pkg, pkg);
        }
        for (Map.Entry<String, String> e : byLabel.entrySet()) {
            final String pkg = e.getValue();
            final boolean ex = excluded.contains(pkg);
            String name = e.getKey().substring(0, e.getKey().indexOf('\u0000')).toLowerCase(Locale.getDefault());
            LinearLayout r = row(name, ex ? "non conta" : "conta", ex ? Prefs.DIM : Prefs.FG);
            r.setOnClickListener(v -> {
                Stats.setExcluded(this, pkg, !ex);
                load(); // ricalcola i tempi senza (o con) quell'app
            });
            col.addView(r);
        }
    }

    private void render(List<Stats.Day> days) {
        col.removeViews(2, col.getChildCount() - 2);
        Stats.Day today = days.get(0);
        Set<String> excluded = Stats.excluded(this);

        // --- oggi ---
        col.addView(text("oggi", 15, Prefs.DIM, Prefs.LIGHT));
        col.addView(text(Stats.fmt(today.screenMs), 56, Prefs.FG, Prefs.THIN));
        col.addView(text(countsLine(today), 15, Prefs.DIM, Prefs.LIGHT));
        col.addView(space(24));

        // --- fasce orarie di oggi ---
        if (Stats.haOre(today)) {
            col.addView(text("quando l'hai usato di più", 15, Prefs.DIM, Prefs.LIGHT));
            col.addView(space(8));
            col.addView(new OreChart(this, today.perOra));
            List<Stats.Fascia> fs = Stats.fasce(today, 3);
            for (Stats.Fascia fa : fs) {
                col.addView(row(Stats.fasciaTesto(fa), Stats.fmt(fa.ms), Prefs.FG));
            }
            if (fs.isEmpty()) col.addView(text("nessuna fascia sopra i 5 minuti: bene così.", 15, Prefs.DIM, Prefs.LIGHT));
            col.addView(space(24));
        }

        // --- app di oggi ---
        col.addView(text("app di oggi", 15, Prefs.DIM, Prefs.LIGHT));
        List<Map.Entry<String, Long>> apps = new ArrayList<>(today.perApp.entrySet());
        Collections.sort(apps, (x, y) -> Long.compare(y.getValue(), x.getValue()));
        int n = 0;
        for (Map.Entry<String, Long> a : apps) {
            if (a.getValue() < 60_000) continue;
            final String pkg = a.getKey();
            boolean ex = excluded.contains(pkg);
            LinearLayout r = row(Prefs.label(this, pkg).toLowerCase(Locale.getDefault()) + (ex ? "  · non contata" : ""),
                    Stats.fmt(a.getValue()), ex ? Prefs.DIM : Prefs.FG);
            r.setOnLongClickListener(v -> {
                Stats.setExcluded(this, pkg, !ex);
                toast(Prefs.label(this, pkg) + (ex ? " torna a essere contata" : " non viene più contata"));
                load();
                return true;
            });
            col.addView(r);
            if (++n >= 8) break;
        }
        if (n == 0) col.addView(text("ancora niente: ottimo.", 15, Prefs.DIM, Prefs.LIGHT));
        TextView hint = text("tieni premuta un'app per contarla o non contarla", 12, Prefs.DIM, Prefs.LIGHT);
        hint.setPadding(0, dp(6), 0, 0);
        col.addView(hint);
        col.addView(space(16));
        col.addView(button("app che non contano (" + excludedInstalled(excluded) + ")  " + (pickerOpen ? "▴" : "▾"), v -> {
            pickerOpen = !pickerOpen;
            render(days);
        }));
        if (pickerOpen) renderPicker(excluded, days);
        col.addView(space(24));

        // --- ultimi 7 giorni ---
        col.addView(text(days.size() >= 7 ? "ultimi 7 giorni" : "da quando usi Satori", 15, Prefs.DIM, Prefs.LIGHT));
        long max = 1;
        for (Stats.Day d : days) max = Math.max(max, d.screenMs);
        SimpleDateFormat f = new SimpleDateFormat("EEE d", Locale.getDefault());
        long total = 0;
        int full = 0;
        for (Stats.Day d : days) {
            if (d != today) { total += d.screenMs; full++; } // oggi non è finito: non entra nella media
            col.addView(bar(f.format(new Date(d.start)), d.screenMs, max, d.screenOns));
        }
        TextView avg = text(full == 0 ? "la media arriva da domani, dopo il primo giorno intero"
                : "media: " + Stats.fmt(total / full) + " al giorno" + (full == 1 ? " (1 giorno)" : " (" + full + " giorni)"),
                13, Prefs.DIM, Prefs.LIGHT);
        avg.setPadding(0, dp(8), 0, 0);
        col.addView(avg);
        col.addView(space(24));

        // --- escluse ---
        if (!excluded.isEmpty()) {
            List<String> names = new ArrayList<>();
            for (String p : excluded) names.add(Prefs.label(this, p));
            col.addView(text("non contate nel tempo schermo: " + TextUtils.join(", ", names), 13, Prefs.DIM, Prefs.LIGHT));
        }
    }

    private String countsLine(Stats.Day d) {
        if (d.screenOns < 0) return "";
        String s = d.screenOns + " accensioni  ·  " + d.unlocks + " sblocchi";
        if (d.start == Stats.startOfDay(0)) {
            int p = Pause.countToday(this);
            if (p > 0) s += "  ·  " + p + (p == 1 ? " pausa" : " pause");
        }
        return s;
    }

    private LinearLayout row(String left, String right, int color) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(8), 0, dp(8));
        TextView l = text(left, 18, color, Prefs.LIGHT);
        l.setSingleLine(true);
        l.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(text(right, 16, Prefs.DIM, Prefs.LIGHT));
        return r;
    }

    private View bar(String label, long ms, long max, int ons) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(5), 0, dp(5));

        TextView l = text(label, 14, Prefs.DIM, Prefs.LIGHT);
        r.addView(l, new LinearLayout.LayoutParams(dp(64), ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout track = new LinearLayout(this);
        View fill = new View(this);
        fill.setBackground(card(true));
        float w = Math.max(0.02f, ms / (float) max);
        track.addView(fill, new LinearLayout.LayoutParams(0, dp(10), w));
        View rest = new View(this);
        track.addView(rest, new LinearLayout.LayoutParams(0, dp(10), 1f - w));
        r.addView(track, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        String right = Stats.fmt(ms) + (ons >= 0 ? "  ·  " + ons + "×" : "");
        TextView t = text(right, 13, Prefs.FG, Prefs.LIGHT);
        t.setGravity(Gravity.END);
        r.addView(t, new LinearLayout.LayoutParams(dp(96), ViewGroup.LayoutParams.WRAP_CONTENT));
        return r;
    }
}
