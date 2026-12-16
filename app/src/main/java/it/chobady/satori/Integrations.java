package it.chobady.satori;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Scorciatoie tenendo premuta un'icona accanto all'orologio:
 *  - Opifex: un pensiero veloce, inviato all'indirizzo di cattura di Opifex (lo stesso dei Comandi Rapidi)
 *  - Dimmispensa: aggiungi prodotti oppure aggiungi alla lista della spesa
 *  - Salvadanaio: si apre direttamente la sua finestra "nuova spesa"
 * Per Dimmispensa e Salvadanaio Satori apre l'app con un indirizzo che la sua parte web capisce.
 */
final class Integrations {

    static final String OPIFEX_CAPTURE = "https://opifex-rho.vercel.app/api/capture";
    static final String DIMMISPENSA_URL = "https://dimmispensa.vercel.app/";
    static final String SALVADANAIO_URL = "https://salvadanaio11.vercel.app/";

    private Integrations() { }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("integrations", Context.MODE_PRIVATE);
    }

    static String opifexToken(Context c) { return sp(c).getString("opifexToken", ""); }

    static void setOpifexToken(Context c, String t) { sp(c).edit().putString("opifexToken", t.trim()).apply(); }

    static boolean hasShortcut(String pkg) {
        return Prefs.OPIFEX.equals(pkg) || Prefs.DIMMISPENSA.equals(pkg) || Prefs.SALVADANAIO.equals(pkg);
    }

    static void longPress(Activity a, String pkg) {
        if (Prefs.OPIFEX.equals(pkg)) opifexThought(a);
        else if (Prefs.DIMMISPENSA.equals(pkg)) dimmispensaMenu(a);
        else if (Prefs.SALVADANAIO.equals(pkg)) salvadanaioExpense(a);
    }

    // ---------- finestre ----------

    private static AlertDialog.Builder dialog(Activity a) {
        return new AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert);
    }

    private static EditText field(Activity a, String hint, int type) {
        EditText e = new EditText(a);
        e.setHint(hint);
        e.setInputType(type);
        e.setTextColor(Prefs.FG);
        e.setHintTextColor(Prefs.DIM);
        e.setTypeface(Prefs.LIGHT);
        return e;
    }

    private static LinearLayout box(Activity a) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = Prefs.dp(a, 20);
        l.setPadding(p, Prefs.dp(a, 8), p, 0);
        return l;
    }

    private static void toast(Context c, String s) { Toast.makeText(c, s, Toast.LENGTH_LONG).show(); }

    // ---------- Opifex ----------

    static void askOpifexToken(Activity a, Runnable then) {
        LinearLayout l = box(a);
        EditText t = field(a, "codice di cattura", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        t.setText(opifexToken(a));
        l.addView(t);
        dialog(a).setTitle("Codice di Opifex")
                .setMessage("È il CAPTURE_TOKEN che hai messo su Vercel per i Comandi Rapidi. Serve una volta sola.")
                .setView(l)
                .setPositiveButton("Salva", (d, w) -> {
                    setOpifexToken(a, t.getText().toString());
                    if (then != null && !opifexToken(a).isEmpty()) then.run();
                })
                .setNegativeButton("Annulla", null)
                .show();
    }

    static void opifexThought(Activity a) {
        if (opifexToken(a).isEmpty()) { askOpifexToken(a, () -> opifexThought(a)); return; }
        LinearLayout l = box(a);
        EditText t = field(a, "cosa ti passa per la testa?", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        t.setMinLines(2);
        l.addView(t);
        dialog(a).setTitle("Pensiero per Opifex")
                .setView(l)
                .setPositiveButton("Invia", (d, w) -> sendToOpifex(a, t.getText().toString().trim()))
                .setNegativeButton("Annulla", null)
                .show();
        t.requestFocus();
    }

    private static void sendToOpifex(Activity a, String text) {
        if (text.isEmpty()) return;
        final Context app = a.getApplicationContext();
        toast(a, "Invio a Opifex…");
        new Thread(() -> {
            final String out = inviaOpifex(app, text);
            a.runOnUiThread(() -> toast(app, out));
        }).start();
    }

    /**
     * Manda un pensiero a Opifex (che lo fa ordinare a Gemini). Blocca: da chiamare fuori dal thread UI.
     * Ritorna un messaggio da mostrare o dire.
     */
    static String inviaOpifex(Context ctx, String text) {
        final String token = opifexToken(ctx);
        if (token.isEmpty()) return "Manca il codice di Opifex: inseriscilo nelle impostazioni di Satori.";
        String msg;
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(OPIFEX_CAPTURE).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(45000); // Opifex fa ordinare il pensiero a Gemini
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            c.setRequestProperty("x-opifex-token", token);
            JSONObject body = new JSONObject().put("text", text);
            try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes("UTF-8")); }
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            msg = in != null ? read(in) : "";
            if (code == 401) msg = "Codice di Opifex sbagliato: correggilo nelle impostazioni di Satori.";
            else if (code >= 400 && msg.isEmpty()) msg = "Opifex non ha risposto (" + code + ").";
            else if (msg.isEmpty()) msg = "Inviato a Opifex.";
        } catch (Exception e) {
            msg = "Niente rete: pensiero non inviato.";
        }
        return msg;
    }

    private static String read(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        return out.toString("UTF-8").trim();
    }

    /** Chiave in sola lettura del calendario di Opifex: HMAC-SHA256(codice di cattura, "opifex-feed"), primi 32 caratteri. */
    static String opifexFeedKey(String captureToken) {
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(captureToken.getBytes("UTF-8"), "HmacSHA256"));
            byte[] h = mac.doFinal("opifex-feed".getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : h) sb.append(String.format("%02x", b));
            return sb.substring(0, 32);
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * Abbona il calendario degli impegni di Opifex: lo apre in ICSx5 (indirizzo webcal://) e copia
     * l'indirizzo negli appunti. Da lì lo vedono Etar e la schermata di blocco di Satori.
     */
    static void subscribeOpifexCalendar(Activity a) {
        if (opifexToken(a).isEmpty()) { askOpifexToken(a, () -> subscribeOpifexCalendar(a)); return; }
        String path = "opifex-rho.vercel.app/api/feed?k=" + opifexFeedKey(opifexToken(a));
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("Calendario Opifex", "https://" + path));
        } catch (Exception ignored) { }
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("webcal://" + path)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            toast(a, "In ICSx5 conferma l'abbonamento (indirizzo copiato anche negli appunti)");
        } catch (Exception e) {
            toast(a, "Installa ICSx5 (F-Droid), poi riprova. L'indirizzo è già negli appunti.");
        }
    }

    // ---------- Dimmispensa ----------

    static void dimmispensaMenu(Activity a) {
        dialog(a).setTitle("Dimmispensa")
                .setItems(new String[]{"aggiungi prodotti", "aggiungi alla lista della spesa"}, (d, which) -> {
                    if (which == 0) openWithUrl(a, Prefs.DIMMISPENSA, DIMMISPENSA_URL + "?vai=aggiungi&t=" + nonce());
                    else shoppingList(a);
                })
                .show();
    }

    private static void shoppingList(Activity a) {
        LinearLayout l = box(a);
        EditText t = field(a, "es. 2 latte, pane, 500 g macinato", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        l.addView(t);
        dialog(a).setTitle("Lista della spesa")
                .setView(l)
                .setPositiveButton("Aggiungi", (d, w) -> {
                    String s = t.getText().toString().trim();
                    if (s.isEmpty()) return;
                    openWithUrl(a, Prefs.DIMMISPENSA, DIMMISPENSA_URL + "?spesa=" + Uri.encode(s) + "&t=" + nonce());
                })
                .setNegativeButton("Annulla", null)
                .show();
        t.requestFocus();
    }

    // ---------- Salvadanaio ----------

    /** Apre Salvadanaio direttamente sulla sua finestra "nuova spesa". */
    static void salvadanaioExpense(Activity a) {
        openWithUrl(a, Prefs.SALVADANAIO, SALVADANAIO_URL + "?nuova=1&da=Satori&t=" + nonce());
    }

    // ---------- apertura dell'app con un indirizzo ----------

    private static String nonce() { return Long.toString(System.currentTimeMillis(), 36); }

    static void openWithUrl(Activity a, String pkg, String url) {
        Intent i = a.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) { toast(a, "App non installata"); return; }
        i.setAction(Intent.ACTION_VIEW);
        i.setData(Uri.parse(url));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { a.startActivity(i); } catch (Exception e) { toast(a, "Non riesco ad aprirla"); }
    }
}
