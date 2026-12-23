package it.chobady.satori;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.Base64;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Accanto all'orologio, a destra: fino a 4 cose che stanno per scadere in Dimmispensa, in una griglia 2×2,
 * con le icone pixel di Dimmispensa (banana → la banana di Dimmispensa).
 * Un tocco dice cos'è e quando scade; tenuto premuto: finito, uno in meno, o apri Dimmispensa.
 * L'ultima risposta resta salvata; si aggiorna in silenzio al massimo ogni 15 minuti.
 */
final class DispensaIcone extends LinearLayout {

    private static final String PREF = "dispensaIcone", PREF_T = "dispensaIconeT";
    private static final long OGNI = 15 * 60_000L;
    static final int GIORNI = 7; // scaduti, oggi e fino a una settimana (le 4 più vicine)

    private boolean inCorso;

    DispensaIcone(Context c) {
        super(c);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);
        setVisibility(GONE);
        mostra(Prefs.sp(c).getString(PREF, ""));
    }

    void aggiorna() {
        Context c = getContext();
        if (Collegamenti.dimmispensaCodice(c).isEmpty()) { setVisibility(GONE); return; }
        long t = Prefs.sp(c).getLong(PREF_T, 0);
        // se nel frattempo hai aperto Dimmispensa, aggiorno subito: forse hai aggiunto o tolto qualcosa
        boolean subito = Stats.apertaDopo(c, Prefs.DIMMISPENSA, t);
        if (inCorso || (!subito && System.currentTimeMillis() - t < OGNI)) return;
        inCorso = true;
        Context app = c.getApplicationContext();
        new Thread(() -> {
            Collegamenti.Risposta r = Collegamenti.http("GET", Integrations.DIMMISPENSA_URL + "api/notify?satori=1&icone=1", null, null,
                    "x-satori-key", Collegamenti.dimmispensaCodice(app));
            post(() -> {
                inCorso = false;
                if (r.codice == 200 && r.testo.startsWith("{")) {
                    Prefs.sp(app).edit().putString(PREF, r.testo).putLong(PREF_T, System.currentTimeMillis()).apply();
                    mostra(r.testo);
                }
            });
        }).start();
    }

    private void mostra(String json) {
        removeAllViews();
        if (json == null || json.isEmpty() || Collegamenti.dimmispensaCodice(getContext()).isEmpty()) { setVisibility(GONE); return; }
        JSONArray a;
        try { a = new JSONObject(json).optJSONArray("items"); } catch (Exception e) { setVisibility(GONE); return; }
        java.util.List<JSONObject> scelti = new java.util.ArrayList<>();
        for (int i = 0; a != null && i < a.length() && scelti.size() < 4; i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null || o.optInt("days", 99) > GIORNI || o.optString("name", "").trim().isEmpty()) continue;
            scelti.add(o);
        }
        if (scelti.isEmpty()) { setVisibility(GONE); return; }
        int lato = dp(42), gap = dp(12);
        LinearLayout riga = null;
        for (int i = 0; i < scelti.size(); i++) {
            if (i % 2 == 0) {
                riga = new LinearLayout(getContext());
                riga.setOrientation(HORIZONTAL);
                LayoutParams rl = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
                if (i > 0) rl.topMargin = gap;
                addView(riga, rl);
            }
            LayoutParams il = new LayoutParams(lato, lato);
            if (i % 2 == 1) il.leftMargin = gap;
            riga.addView(icona(scelti.get(i), lato), il);
        }
        setVisibility(VISIBLE);
    }

    private FrameLayout icona(JSONObject o, int lato) {
        Context c = getContext();
        FrameLayout f = new FrameLayout(c);
        int giorni = o.optInt("days");
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0xFF161616);
        g.setStroke(Math.max(1, dp(1.5f)), giorni <= 0 ? 0xFFFF5A5A : giorni == 1 ? 0xFFFFB020 : 0xFF2E2E2E);
        f.setBackground(g);
        if (o.optString("img", "").isEmpty()) {
            // Dimmispensa non ha mandato l'icona pixel: l'emoji del prodotto, o la sua iniziale
            android.widget.TextView t = new android.widget.TextView(c);
            String em = emoji(o.optString("icon", ""));
            String nm = o.optString("name", "?").trim();
            t.setText(em != null ? em : nm.substring(0, 1).toUpperCase());
            t.setTextColor(Prefs.FG);
            t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, lato * (em != null ? 0.42f : 0.38f));
            t.setGravity(Gravity.CENTER);
            f.addView(t, new FrameLayout.LayoutParams(lato, lato, Gravity.CENTER));
        }
        ImageView iv = new ImageView(c);
        if (!o.optString("img", "").isEmpty()) try {
            String img = o.optString("img");
            byte[] b = Base64.decode(img.substring(img.indexOf(',') + 1), Base64.DEFAULT);
            Bitmap px = BitmapFactory.decodeByteArray(b, 0, b.length);
            int s = Math.round(lato * 0.56f);
            s -= s % px.getWidth(); // pixel tutti uguali
            if (s <= 0) s = px.getWidth();
            Bitmap big = Bitmap.createScaledBitmap(px, s, s, false);
            BitmapDrawable d = new BitmapDrawable(c.getResources(), big);
            d.setFilterBitmap(false);
            iv.setImageDrawable(d);
            iv.setScaleType(ImageView.ScaleType.CENTER);
        } catch (Exception ignored) { }
        f.addView(iv, new FrameLayout.LayoutParams(lato, lato, Gravity.CENTER));
        String nome = o.optString("name", "");
        f.setContentDescription(nome);
        f.setOnClickListener(v -> Toast.makeText(c, nome + " · " + quando(giorni), Toast.LENGTH_SHORT).show());
        f.setOnLongClickListener(v -> { menu(f, o); return true; });
        return f;
    }

    private void menu(FrameLayout f, JSONObject o) {
        Context c = getContext();
        String id = o.optString("id", "");
        if (id.isEmpty() || !(c instanceof android.app.Activity)) { apri(c); return; }
        int qty = (int) o.optDouble("qty", 0);
        java.util.List<String> voci = new java.util.ArrayList<>();
        java.util.List<Runnable> azioni = new java.util.ArrayList<>();
        if ("pz".equals(o.optString("unit")) && qty > 1) {
            voci.add("Uno in meno (ne hai " + qty + ")");
            azioni.add(() -> manda(f, "uno", id));
        }
        voci.add(voci.isEmpty() ? "Finito" : "Finiti tutti");
        azioni.add(() -> manda(f, "finito", id));
        voci.add("Apri Dimmispensa");
        azioni.add(() -> apri(c));
        Integrations.dialog((android.app.Activity) c)
                .setTitle(o.optString("name", "") + " · " + quando(o.optInt("days")))
                .setItems(voci.toArray(new String[0]), (d, w) -> azioni.get(w).run())
                .setNegativeButton("Annulla", null)
                .show();
    }

    private void manda(FrameLayout f, String azione, String id) {
        f.setAlpha(0.35f);
        Context app = getContext().getApplicationContext();
        new Thread(() -> {
            Collegamenti.Risposta r = Collegamenti.dimmispensaAzione(app, azione, id);
            post(() -> {
                f.setAlpha(1f);
                Toast.makeText(app, r.testo, Toast.LENGTH_SHORT).show();
                Prefs.sp(app).edit().putLong(PREF_T, 0).apply(); // rileggo subito
                aggiorna();
            });
        }).start();
    }

    private static void apri(Context c) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage(Prefs.DIMMISPENSA);
        if (i == null) i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(Integrations.DIMMISPENSA_URL));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { c.startActivity(i); } catch (Exception ignored) { }
    }

    /** "1f34c" → 🍌 (anche "1f9c8-fe0f"). */
    static String emoji(String code) {
        if (code == null || code.isEmpty()) return null;
        try {
            StringBuilder b = new StringBuilder();
            for (String p : code.split("-")) b.appendCodePoint(Integer.parseInt(p, 16));
            return b.toString();
        } catch (Exception e) { return null; }
    }

    static String quando(int g) {
        if (g < -1) return "scaduto da " + (-g) + " giorni";
        if (g == -1) return "scaduto ieri";
        if (g == 0) return "scade oggi";
        if (g == 1) return "scade domani";
        return "scade fra " + g + " giorni";
    }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
