package it.chobady.satori;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Il riquadro di Opifex in home, come il widget di Scriptable sull'iPhone:
 * a sinistra gli anelli a spicchi (esterno = da fare, medio = in corso, interno = fatto) con «fatti/totale»,
 * a destra «OPIFEX» e le prime 4 cose di oggi, col pallino del colore dell'importanza.
 * I dati arrivano da Opifex (api/widget) col codice che Satori ha già; l'ultima risposta resta salvata,
 * così il riquadro compare subito e si aggiorna in silenzio ogni volta che torni in home
 * (al massimo ogni 15 secondi), e subito quando torni da Opifex.
 * Si vede se oggi c'è almeno un impegno da fare; quando li hai fatti tutti diventa d'oro (giornata completa).
 */
final class OpifexWidget extends LinearLayout {

    static final int BG = Color.parseColor("#07090D");
    static final int TRACK = Color.parseColor("#1A212C");
    static final int TEXT = Color.parseColor("#E8EDF5");
    static final int MUTED = Color.parseColor("#8C97A8");
    static final int ORO = Color.parseColor("#FFD34D");

    private static final String PREF = "opifexWidget", PREF_T = "opifexWidgetT";
    private static final long OGNI = 15_000L;
    // aperto Opifex dal riquadro: al ritorno in home si aggiorna subito
    private static boolean daOpifex;

    private final Anelli anelli;
    private final LinearLayout colonna;
    private boolean inCorso;

    OpifexWidget(Context c) {
        super(c);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        int p = dp(14);
        setPadding(p, p, dp(16), p);
        GradientDrawable fondo = new GradientDrawable();
        fondo.setColor(BG);
        fondo.setCornerRadius(dp(26));
        fondo.setStroke(Math.max(1, dp(1)), Color.parseColor("#161B24"));
        setBackground(fondo);
        anelli = new Anelli(c);
        addView(anelli, new LayoutParams(dp(96), dp(96)));
        colonna = new LinearLayout(c);
        colonna.setOrientation(VERTICAL);
        LayoutParams lp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(16);
        addView(colonna, lp);
        setOnClickListener(v -> apri(c));
        setVisibility(GONE);
        mostra(Prefs.sp(c).getString(PREF, ""));
    }

    static boolean attivo(Context c) { return Prefs.opifexHome(c) && !Integrations.opifexToken(c).isEmpty(); }

    /** Da chiamare in onResume: aggiorna se l'ultima risposta ha più di 15 secondi (subito se torni da Opifex). */
    void aggiorna(boolean subito) {
        if (daOpifex) {
            subito = true;
            daOpifex = false;
            postDelayed(() -> aggiorna(true), 5000); // l'ultima spunta può arrivare al server un attimo dopo
        }
        Context c = getContext();
        if (!attivo(c)) { setVisibility(GONE); return; }
        if (getVisibility() != VISIBLE && !Prefs.sp(c).getString(PREF, "").isEmpty()) mostra(Prefs.sp(c).getString(PREF, ""));
        long t = Prefs.sp(c).getLong(PREF_T, 0);
        if (!subito) subito = Stats.apertaDopo(c, Prefs.OPIFEX, t); // appena torni da Opifex
        if (inCorso || (!subito && System.currentTimeMillis() - t < OGNI)) return;
        inCorso = true;
        Context app = c.getApplicationContext();
        new Thread(() -> {
            Collegamenti.Risposta r = Collegamenti.http("GET", Integrations.OPIFEX_CAPTURE.replace("/capture", "/widget"), null, null,
                    "x-opifex-token", Integrations.opifexToken(app));
            post(() -> {
                inCorso = false;
                if (r.codice == 200 && r.testo.startsWith("{")) {
                    Prefs.sp(app).edit().putString(PREF, r.testo).putLong(PREF_T, System.currentTimeMillis()).apply();
                    mostra(r.testo);
                }
            });
        }).start();
    }

    /** Tutti gli impegni degli anelli sono fatti? Vale solo per oggi: di prima mattina la risposta salvata è quella di ieri. */
    static boolean completa(JSONObject d, String oggi) {
        int tot = d.optInt("total");
        return tot > 0 && d.optInt("done") >= tot && oggi.equals(d.optString("today", oggi));
    }

    private void mostra(String json) {
        if (json == null || json.isEmpty() || !attivo(getContext())) { setVisibility(GONE); return; }
        JSONObject d;
        try { d = new JSONObject(json); } catch (Exception e) { setVisibility(GONE); return; }
        String tema = d.optString("theme", "neon");
        anelli.dati(d, tema);
        colonna.removeAllViews();
        TextView head = testo("OPIFEX", 12, colore("normale", tema), Prefs.BOLD);
        head.setLetterSpacing(0.06f);
        colonna.addView(head);
        JSONArray focus = d.optJSONArray("focus"), next = d.optJSONArray("next");
        // giornata completa: anelli d'oro. La regola è quella di Opifex (fatti = totale): i "prima possibile"
        // non contano negli anelli, quindi possono restare in elenco anche a giornata finita
        boolean oro = completa(d, java.time.LocalDate.now().toString());
        anelli.oro = oro;
        anelli.invalidate();
        if (oro) {
            int tot = d.optInt("total");
            head.setTextColor(ORO);
            TextView t = testo("Giornata completa", 15, TEXT, Prefs.BOLD);
            t.setPadding(0, dp(6), 0, 0);
            colonna.addView(t);
            TextView f = testo(tot == 1 ? "1 impegno fatto" : tot + " impegni fatti", 13, ORO, Prefs.MEDIUM);
            f.setPadding(0, dp(4), 0, 0);
            colonna.addView(f);
        }
        int n = 0, max = oro ? 2 : 4;
        for (JSONArray a : new JSONArray[]{focus, next}) {
            if (a == null) continue;
            for (int i = 0; i < a.length() && n < max; i++, n++) colonna.addView(riga(a.optJSONObject(i), tema));
        }
        // niente da fare oggi: il riquadro sparisce
        if (n == 0 && !oro) { setVisibility(GONE); return; }
        JSONObject h = d.optJSONObject("habits");
        if (h != null && h.optInt("total") > 0) {
            TextView t = testo("Abitudini " + h.optInt("done") + "/" + h.optInt("total"), 12, MUTED, Prefs.REGULAR);
            t.setPadding(0, dp(4), 0, 0);
            colonna.addView(t);
        }
        setVisibility(VISIBLE);
    }

    private View riga(JSONObject it, String tema) {
        LinearLayout r = new LinearLayout(getContext());
        r.setOrientation(HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(5), 0, 0);
        if (it == null) return r;
        // un tocco apre Opifex come il resto del riquadro; tenendo premuto lo segni fatto
        r.setOnClickListener(v -> performClick());
        r.setOnLongClickListener(v -> { chiediFatto(r, it); return true; });
        View pallino = new View(getContext());
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(colore(it.optString("priority", "normale"), tema));
        pallino.setBackground(g);
        LayoutParams pl = new LayoutParams(dp(9), dp(9));
        pl.rightMargin = dp(9);
        r.addView(pallino, pl);
        TextView t = testo(it.optString("title", ""), 15, it.optBoolean("late") ? colore("critico", tema) : TEXT, Prefs.BOLD);
        r.addView(t, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        String ora = it.optString("time", "");
        if (!ora.isEmpty() && !"null".equals(ora)) {
            TextView o = testo(ora, 14, MUTED, Prefs.MEDIUM);
            o.setPadding(dp(7), 0, 0, 0);
            r.addView(o);
            // il titolo lascia spazio all'ora
            t.setMaxWidth(dp(190));
        }
        return r;
    }

    private TextView testo(String s, float sp, int col, android.graphics.Typeface tf) {
        TextView t = new TextView(getContext());
        t.setText(s);
        t.setTextColor(col);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, Prefs.sz(sp));
        t.setTypeface(tf);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setIncludeFontPadding(false);
        return t;
    }

    static int colore(String prio, String tema) {
        switch (prio == null ? "" : prio) {
            case "critico": return Color.parseColor("#FF3DA5");
            case "importante": return Color.parseColor("solare".equals(tema) ? "#FF7A3D" : "#FFB020");
            default:
                switch (tema == null ? "" : tema) {
                    case "terminale": return Color.parseColor("#39FF88");
                    case "glaciale": return Color.parseColor("#8AB4FF");
                    case "aurora": return Color.parseColor("#2FF5D8");
                    case "solare": return Color.parseColor("#FFD84D");
                    default: return Color.parseColor("#3DD6FF");
                }
        }
    }

    private void chiediFatto(View riga, JSONObject it) {
        Context c = getContext();
        String id = it.optString("id", ""), titolo = it.optString("title", "");
        if (!(c instanceof android.app.Activity)) return;
        if (id.isEmpty()) { aggiorna(true); android.widget.Toast.makeText(c, "Un attimo, aggiorno Opifex: riprova", android.widget.Toast.LENGTH_SHORT).show(); return; }
        Integrations.dialog((android.app.Activity) c).setTitle(titolo)
                .setPositiveButton("Segna fatto", (d, w) -> {
                    riga.setAlpha(0.35f);
                    Context app = c.getApplicationContext();
                    new Thread(() -> {
                        Collegamenti.Risposta r = Collegamenti.opifexFattoId(app, id);
                        post(() -> {
                            riga.setAlpha(1f);
                            android.widget.Toast.makeText(app, r.testo.isEmpty() ? "Opifex non ha risposto" : r.testo, android.widget.Toast.LENGTH_SHORT).show();
                            Prefs.sp(app).edit().putLong(PREF_T, 0).apply();
                            aggiorna(true);
                        });
                    }).start();
                })
                .setNeutralButton("Apri Opifex", (d, w) -> apri(c))
                .setNegativeButton("Annulla", null)
                .show();
    }

    private static void apri(Context c) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage("app.opifex.life");
        if (i == null) i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://opifex-rho.vercel.app"));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        daOpifex = true;
        try { c.startActivity(i); } catch (Exception ignored) { }
    }

    private int dp(float v) { return Prefs.dp(getContext(), v); }

    /** Gli anelli a spicchi, disegnati come nel widget di Scriptable. */
    static final class Anelli extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private JSONObject d;
        private String tema = "neon";
        boolean oro; // giornata completa

        Anelli(Context c) { super(c); }

        /** Il gradiente d'oro di Opifex, in diagonale sul riquadro degli anelli. */
        private android.graphics.Shader oro(float size) {
            return new android.graphics.LinearGradient(0, 0, size, size,
                    new int[]{0xFFFFF3B0, 0xFFFFD34D, 0xFFE9A300, 0xFFFFF0A0}, new float[]{0f, 0.35f, 0.65f, 1f},
                    android.graphics.Shader.TileMode.CLAMP);
        }

        void dati(JSONObject d, String tema) { this.d = d; this.tema = tema; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            if (d == null) return;
            float size = Math.min(getWidth(), getHeight());
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float w = size * 0.075f;
            float[] raggi = {size * 0.44f, size * 0.33f, size * 0.22f};
            int total = Math.max(0, d.optInt("total"));
            int fette = Math.max(1, total);
            JSONArray slots = d.optJSONArray("slots");
            JSONArray rings = d.optJSONArray("rings");
            float gap = total > 1 ? Math.min(7f, (360f / fette) * 0.3f) : 0f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(w);
            p.setStrokeCap(Paint.Cap.BUTT);
            for (int ring = 0; ring < 3; ring++) {
                float rr = raggi[ring];
                r.set(cx - rr, cy - rr, cx + rr, cy + rr);
                JSONArray lista = rings == null ? null : rings.optJSONArray(ring);
                for (int i = 0; i < fette; i++) {
                    float a0 = -90f + i * 360f / fette + gap / 2f;
                    float sweep = 360f / fette - gap;
                    boolean on;
                    String prio;
                    if (slots != null) {
                        JSONObject s = slots.optJSONObject(i);
                        on = s != null && s.optInt("ring", -1) == ring;
                        prio = s == null ? "normale" : s.optString("p", "normale");
                    } else {
                        on = lista != null && i < lista.length();
                        prio = lista == null ? "normale" : lista.optString(i, "normale");
                    }
                    if (oro) { p.setShader(oro(size)); p.setColor(0xFFFFFFFF); }
                    else { p.setShader(null); p.setColor(on && total > 0 ? colore(prio, tema) : TRACK); }
                    c.drawArc(r, a0, sweep, false, p);
                }
            }
            p.setStyle(Paint.Style.FILL);
            p.setShader(oro ? oro(size) : null);
            p.setColor(oro ? 0xFFFFFFFF : TEXT);
            p.setTypeface(Prefs.BOLD);
            p.setTextSize(size * 0.15f);
            p.setTextAlign(Paint.Align.CENTER);
            String label = total > 0 ? d.optInt("done") + "/" + total : "—";
            Paint.FontMetrics fm = p.getFontMetrics();
            c.drawText(label, cx, cy - (fm.ascent + fm.descent) / 2f, p);
            p.setShader(null);
        }
    }
}
