package it.chobady.satori;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * "Domanda veloce": una ricerca e poche pagine, poi si chiude.
 * Niente barra degli indirizzi, schede, cronologia o segnalibri. Massimo 3 pagine e 5 minuti.
 * Social, video e notizie non si aprono. Alla chiusura si cancella tutto (cookie e cache compresi).
 */
public class QuickAskActivity extends Base {

    static final int MAX_PAGES = 3;
    static final long MAX_MS = 5 * 60_000L;

    private static final String[] BLOCKED = {
            "youtube.com", "youtu.be", "instagram.com", "facebook.com", "fb.com", "tiktok.com", "x.com", "twitter.com",
            "reddit.com", "threads.net", "snapchat.com", "pinterest.", "twitch.tv", "netflix.com", "primevideo.com",
            "linkedin.com", "9gag.com",
            "repubblica.it", "corriere.it", "ansa.it", "ilpost.it", "fanpage.it", "tgcom24.mediaset.it", "ilfattoquotidiano.it",
            "lastampa.it", "ilsole24ore.com", "skytg24.it", "open.online", "today.it", "rainews.it", "gazzetta.it", "corrieredellosport.it"
    };

    private WebView web;
    private EditText query;
    private TextView timerView, pagesView;
    private CountDownTimer timer;
    private int pages;
    private long startedAt;
    private boolean closing;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(Prefs.BG);
        col.setPadding(dp(16), dp(14), dp(16), 0);

        // barra in alto: tempo rimasto, pagine usate, chiudi
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        timerView = text("5:00", 14, Prefs.DIM, Prefs.LIGHT);
        top.addView(timerView);
        pagesView = text("", 14, Prefs.DIM, Prefs.LIGHT);
        pagesView.setPadding(dp(16), 0, 0, 0);
        top.addView(pagesView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = text("chiudi", 15, Prefs.FG, Prefs.MEDIUM);
        close.setPadding(dp(12), dp(6), 0, dp(6));
        close.setOnClickListener(v -> finish());
        top.addView(close);
        col.addView(top);

        query = new EditText(this);
        query.setHint("cosa vuoi sapere?");
        query.setHintTextColor(Prefs.DIM);
        query.setTextColor(Prefs.FG);
        query.setTextSize(Prefs.ts(18));
        query.setTypeface(Prefs.LIGHT);
        query.setSingleLine(true);
        query.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        query.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        query.setBackground(card(false));
        int p = dp(14);
        query.setPadding(p, p, p, p);
        query.setOnEditorActionListener((v, id, ev) -> {
            if (id == EditorInfo.IME_ACTION_SEARCH || (ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER)) { search(); return true; }
            return false;
        });
        LinearLayout.LayoutParams qp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qp.topMargin = dp(10);
        qp.bottomMargin = dp(10);
        col.addView(query, qp);

        web = new WebView(this);
        setupWeb(web);
        web.setVisibility(View.GONE);
        col.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(col);
        query.requestFocus();
        updatePages();
        startTimer();
    }

    /** Qui le barre restano visibili: la tastiera funziona meglio. */
    @Override
    protected void applyImmersive() { }

    @SuppressLint("SetJavaScriptEnabled")
    @SuppressWarnings("deprecation")
    private void setupWeb(WebView w) {
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true); // molte pagine non funzionano senza
        s.setDomStorageEnabled(true);
        s.setSupportMultipleWindows(false); // niente finestre o schede nuove
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setSaveFormData(false);
        if (Build.VERSION.SDK_INT >= 33) s.setAlgorithmicDarkeningAllowed(true); // pagine scure
        else if (Build.VERSION.SDK_INT >= 29) s.setForceDark(WebSettings.FORCE_DARK_ON);
        w.setBackgroundColor(Prefs.BG);
        w.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                String scheme = u.getScheme() == null ? "" : u.getScheme();
                if (!scheme.equals("http") && !scheme.equals("https")) return true; // niente app esterne
                if (blocked(u.getHost())) {
                    toast("Questo non è una domanda veloce 🙂");
                    return true;
                }
                boolean redirect = Build.VERSION.SDK_INT >= 24 && req.isRedirect();
                if (!redirect && !isSearch(u.getHost())) {
                    if (pages >= MAX_PAGES) { askDone(); return true; }
                    pages++;
                    updatePages();
                }
                return false;
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                Uri u = Uri.parse(url);
                if (blocked(u.getHost())) { view.stopLoading(); toast("Questo non è una domanda veloce 🙂"); }
            }
        });
    }

    /** Le pagine di Google (risultati, consenso, link di uscita) non contano tra le 3 pagine. */
    private static boolean isSearch(String host) {
        if (host == null) return false;
        host = host.toLowerCase(Locale.ROOT);
        for (String g : new String[]{"google.com", "google.it"}) {
            if (host.equals(g) || host.endsWith("." + g)) return true;
        }
        return false;
    }

    private static boolean blocked(String host) {
        if (host == null) return false;
        host = host.toLowerCase(Locale.ROOT);
        for (String b : BLOCKED) {
            if (b.endsWith(".")) { if (host.contains(b)) return true; }
            else if (host.equals(b) || host.endsWith("." + b)) return true;
        }
        return false;
    }

    private void search() {
        String q = query.getText().toString().trim();
        if (q.isEmpty()) return;
        web.setVisibility(View.VISIBLE);
        // Google, scheda "Web": solo link, niente immagini, video o risposte AI; in italiano.
        // Il cookie SOCS dice "rifiuta tutto" alla pagina del consenso, che altrimenti
        // comparirebbe ogni volta (i cookie vengono cancellati alla chiusura).
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        for (String d : new String[]{"https://www.google.com", "https://www.google.it"}) {
            cm.setCookie(d, "SOCS=CAESHAgBEhJnd3NfMjAyNDA1MDEtMF9SQzIaAml0IAEaBgiAo_CxBg; Domain=" + d.substring(12) + "; Path=/; Secure");
        }
        cm.flush();
        web.loadUrl("https://www.google.com/search?udm=14&hl=it&gl=it&q=" + Uri.encode(q));
        query.clearFocus();
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(query.getWindowToken(), 0);
    }

    private void updatePages() {
        pagesView.setText("pagine " + pages + " / " + MAX_PAGES);
    }

    private void startTimer() {
        startedAt = System.currentTimeMillis();
        timer = new CountDownTimer(MAX_MS, 1000) {
            @Override public void onTick(long left) {
                long s = (left + 999) / 1000;
                timerView.setText(String.format(Locale.getDefault(), "%d:%02d", s / 60, s % 60));
                if (s <= 30) timerView.setTextColor(Prefs.FG);
            }
            @Override public void onFinish() {
                toast("Tempo finito: la domanda veloce si chiude.");
                finish();
            }
        }.start();
    }

    private void askDone() {
        if (closing) return;
        closing = true;
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Domanda risposta?")
                .setMessage("Hai già aperto " + MAX_PAGES + " pagine. Una domanda veloce finisce qui.")
                .setPositiveButton("Sì, chiudi", (d, w) -> finish())
                .setNegativeButton("Torno ai risultati", (d, w) -> { closing = false; while (web.canGoBack()) web.goBack(); })
                .setCancelable(false)
                .show();
    }

    @Override
    public void onBackPressed() {
        if (web.getVisibility() == View.VISIBLE && web.canGoBack()) web.goBack();
        else finish();
    }

    @Override
    protected void onDestroy() {
        if (timer != null) timer.cancel();
        logUse(this, System.currentTimeMillis() - startedAt, web.getVisibility() == View.VISIBLE);
        // non resta niente: cookie, cache, cronologia, dati dei siti
        try {
            web.stopLoading();
            web.clearHistory();
            web.clearCache(true);
            web.clearFormData();
            CookieManager.getInstance().removeAllCookies(null);
            CookieManager.getInstance().flush();
            WebStorage.getInstance().deleteAllData();
            web.destroy();
        } catch (Exception ignored) { }
        super.onDestroy();
    }

    // ---------- statistiche delle domande veloci ----------

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("quickask", Context.MODE_PRIVATE);
    }

    private static String today() {
        return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
    }

    private static void logUse(Context c, long ms, boolean searched) {
        if (!searched) return;
        String d = today();
        SharedPreferences p = sp(c);
        p.edit().putInt("n_" + d, p.getInt("n_" + d, 0) + 1).putLong("ms_" + d, p.getLong("ms_" + d, 0) + Math.max(0, ms)).apply();
    }

    static int countToday(Context c) { return sp(c).getInt("n_" + today(), 0); }

    static long msToday(Context c) { return sp(c).getLong("ms_" + today(), 0); }
}
