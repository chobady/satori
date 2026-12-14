package it.chobady.satori;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Meteo della settimana: un giorno per riga. Si apre toccando il meteo nella schermata di blocco. */
public class WeatherActivity extends Base {

    static final String EXTRA_LOCK = "fromLock";

    private LinearLayout list;
    private TextView now, sun, source;

    static void open(Context c, boolean fromLock) {
        c.startActivity(new Intent(c, WeatherActivity.class).putExtra(EXTRA_LOCK, fromLock)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        // aperta dalla schermata di blocco: si vede senza sbloccare
        if (getIntent().getBooleanExtra(EXTRA_LOCK, false) && Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Prefs.BG);
        LinearLayout col = column();
        scroll.addView(col);

        col.addView(text(Glance.city(this).isEmpty() ? "Meteo" : Glance.city(this), 30, Prefs.FG, Prefs.THIN));
        now = text("", 16, Prefs.FG, Prefs.LIGHT);
        now.setPadding(0, dp(6), 0, 0);
        col.addView(now);
        sun = text("", 13, Prefs.DIM, Prefs.LIGHT);
        sun.setPadding(0, dp(2), 0, 0);
        col.addView(sun);
        col.addView(space(22));

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        col.addView(list);

        source = text("", 12, Prefs.DIM, Prefs.LIGHT);
        source.setPadding(0, dp(18), 0, 0);
        col.addView(source);

        col.addView(space(18));
        col.addView(button("aggiorna", v -> refresh(true)));
        col.addView(button("chiudi", v -> finish()));

        setContentView(scroll);
        render();
        refresh(false);
    }

    private void refresh(boolean force) {
        if (!force && !Glance.weatherStale(this)) return;
        now.setText("aggiorno…");
        new Thread(() -> {
            Glance.refreshWeather(this);
            runOnUiThread(this::render);
        }).start();
    }

    private void render() {
        now.setText(Glance.cachedWeather(this).isEmpty() ? "Imposta la città nelle Impostazioni di Satori." : "adesso  " + Glance.cachedWeather(this));
        String s = Glance.cachedSun(this);
        sun.setText(s);
        sun.setVisibility(s.isEmpty() ? View.GONE : View.VISIBLE);

        list.removeAllViews();
        JSONArray days = Glance.cachedWeek(this);
        SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        SimpleDateFormat out = new SimpleDateFormat("EEE d", Locale.ITALIAN);
        String today = in.format(new Date());
        for (int i = 0; i < days.length(); i++) {
            try {
                JSONObject d = days.getJSONObject(i);
                String date = d.getString("date");
                String label;
                String prev = i > 0 ? days.getJSONObject(i - 1).getString("date") : "";
                if (date.equals(today)) label = "oggi";
                else if (prev.equals(today)) label = "domani";
                else {
                    Date dd = in.parse(date);
                    label = dd == null ? date : out.format(dd);
                }
                list.addView(row(label, d, date.equals(today)));
            } catch (Exception ignored) { }
        }

        int it = Glance.weekItalianDays(this);
        source.setText(it > 0
                ? "dati Open-Meteo · primi " + it + " giorni col modello italiano ItaliaMeteo ARPAE ICON-2I (2 km), poi previsione europea"
                : "dati Open-Meteo");
    }

    private View row(String label, JSONObject d, boolean today) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(card(today));
        box.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        box.setLayoutParams(lp);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        String l = Prefs.TERMINAL ? label.toUpperCase(Locale.ITALIAN) : label;
        TextView day = text(l, 16, Prefs.FG, Prefs.MEDIUM);
        top.addView(day, new LinearLayout.LayoutParams(dp(78), ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView desc = text(Glance.describe(d.optInt("code", -1)), 15, Prefs.FG, Prefs.LIGHT);
        desc.setSingleLine(true);
        desc.setEllipsize(android.text.TextUtils.TruncateAt.END);
        top.addView(desc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView temps = text("↑" + d.optInt("max") + "°  ↓" + d.optInt("min") + "°", 15, Prefs.FG, Prefs.LIGHT);
        top.addView(temps);
        box.addView(top);

        StringBuilder sub = new StringBuilder();
        int prob = d.optInt("prob", -1);
        double rain = d.optDouble("rain", 0);
        if (prob >= 0) sub.append("pioggia ").append(prob).append("%");
        if (rain >= 0.1) {
            if (sub.length() > 0) sub.append("  ·  ");
            sub.append(rain < 1 ? String.format(Locale.ITALIAN, "%.1f mm", rain) : Math.round(rain) + " mm");
        }
        if (sub.length() > 0) {
            TextView s = text(sub.toString(), 12, Prefs.DIM, Prefs.LIGHT);
            s.setPadding(dp(78), dp(2), 0, 0);
            box.addView(s);
        }
        return box;
    }
}
