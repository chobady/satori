package it.chobady.satori;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

import java.util.List;

/** Schermata di blocco di Satori: si mette sopra quella di sistema quando lo schermo si spegne. */
public class LockActivity extends Base {

    private LinearLayout notifBox;
    private Anello anello;             // null se le attività sono spente
    private boolean conAnello;
    private LinearLayout numeriBox;
    private TextView battView;
    private TextView weatherView, eventView;
    private LinearLayout weatherRow;
    private Disegni.Meteo meteoIcona;
    private final Disegni.Meteo[] prossimiIcone = new Disegni.Meteo[3]; // domani, dopodomani, il giorno dopo
    private Disegni.LineaSole lineaSole;
    private LinearLayout contiBox, root;
    private TextView contoInfo;
    private int maxNotifiche = 6;
    private LinearLayout musicBox, airBox, pomoBox, tomato, lockDock;
    private float downY = -1;
    private final Runnable refresher = this::render;
    /** Caricatore attaccato o staccato: il lampo accanto alla batteria cambia subito. */
    private final android.content.BroadcastReceiver caricatore = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { root.postDelayed(refresher, 400); }
    };
    private boolean ascolta;
    private static final int ORA_DP = 166, ORA_ANELLO_DP = 143; // corpo dell'ora, senza e con le linee delle attività intorno
    private static final int PASSO_DP = 68; // distanza fra un conto (o un'app) e il successivo

    /** "mar 29 dic" → "Mar 29 dic". */
    private static final android.text.method.TransformationMethod INIZIALE_GRANDE = new android.text.method.TransformationMethod() {
        @Override public CharSequence getTransformation(CharSequence s, View v) {
            return s == null || s.length() == 0 ? s : s.toString().substring(0, 1).toUpperCase() + s.toString().substring(1);
        }
        @Override public void onFocusChanged(View v, CharSequence s, boolean f, int d, android.graphics.Rect r) { }
    };

    /** Le ore o i minuti, grandi e un po' strette. In dp: non cambiano con la dimensione dei caratteri scelta in Android. */
    private TextClock cifre(String formato, int corpo) {
        TextClock c = new TextClock(this);
        c.setFormat24Hour(formato);
        c.setFormat12Hour(formato);
        c.setTypeface(Prefs.CLOCK_HOME);
        c.setTextColor(Prefs.FG);
        c.setIncludeFontPadding(false);
        c.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, corpo);
        c.setTextScaleX(0.84f);
        c.setLetterSpacing(-0.035f);
        return c;
    }

    /** Il meteo senza la descrizione, che la dice già il disegno: "8° · poco nuvoloso · ↑11° ↓3°" → "8°  ↑11° ↓3°". */
    static String corto(String meteo) {
        String[] p = meteo.split(" · ");
        return p.length == 3 ? p[0] + "  " + p[2] : meteo;
    }

    /** Chiamato da NotifService quando lo schermo si spegne. */
    static void maybeShow(Context c) {
        if (!Prefs.lockScreen(c)) return;
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(c)) return;
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            int mode = am.getMode();
            // durante una chiamata (anche WhatsApp) lo schermo si spegne col sensore: non coprire la chiamata
            if (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION || mode == AudioManager.MODE_RINGTONE) return;
        }
        try {
            c.startActivity(new Intent(c, LockActivity.class).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS));
        } catch (Exception ignored) { }
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true);
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Prefs.BG);
        int pad = dp(24); // come in home
        root.setPadding(pad, dp(62), pad, dp(36));
        root.setClipToPadding(false); // il lettore sporge un po' oltre i margini
        root.setClipChildren(false);

        // in alto, al centro: la giornata del sole (chiaro · alba · tramonto · buio)
        lineaSole = new Disegni.LineaSole(this);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(230), ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(lineaSole, slp);

        // l'ora su due righe al centro; a sinistra i conti alla rovescia, a destra le app (tocco: sblocca e apri · pressione lunga: scorciatoia)
        android.widget.FrameLayout zona = new android.widget.FrameLayout(this);
        zona.setClipChildren(false);
        conAnello = Salute.attivo(this);
        int corpo = dp(conAnello ? ORA_ANELLO_DP : ORA_DP);
        if (conAnello) {
            anello = new Anello(this);
            zona.addView(anello, new android.widget.FrameLayout.LayoutParams(dp(Anello.LARGO), dp(Anello.ALTO), Gravity.CENTER));
        }
        LinearLayout ora = new LinearLayout(this);
        ora.setOrientation(LinearLayout.VERTICAL);
        ora.setGravity(Gravity.CENTER_HORIZONTAL);
        ora.setClipChildren(false);
        LinearLayout.LayoutParams minuti = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        minuti.topMargin = -Math.round(corpo * 0.37f); // le due righe vicine: il carattere ha molto vuoto sopra e sotto
        ora.addView(cifre("HH", corpo));
        ora.addView(cifre("mm", corpo), minuti);
        zona.addView(ora, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        // i conti: emoji nel suo anello e "7g" (tocco: nome e data · pressione lunga: modifica)
        contiBox = new LinearLayout(this);
        contiBox.setOrientation(LinearLayout.VERTICAL);
        zona.addView(contiBox, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START | Gravity.CENTER_VERTICAL));
        lockDock = new LinearLayout(this);
        lockDock.setOrientation(LinearLayout.VERTICAL);
        zona.addView(lockDock, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END | Gravity.CENTER_VERTICAL));
        fillDock(lockDock, this::openAfterUnlock, this::shortcutAfterUnlock, 1, dp(PASSO_DP - 42), 4);
        LinearLayout.LayoutParams zlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        zlp.topMargin = dp(14) - Math.round(corpo * 0.24f); // si conta dalle cifre, non dal riquadro del testo
        zlp.bottomMargin = dp(16) - Math.round(corpo * 0.24f);
        if (conAnello) {
            zlp.topMargin = zlp.bottomMargin = dp(10);
            contiBox.setTranslationX(-dp(5)); // un po' d'aria fra le linee e le colonne
            lockDock.setTranslationX(dp(5));
        }
        root.addView(zona, zlp);

        // sotto l'ora: la data e la batteria
        TextClock date = new TextClock(this);
        String df = "EEE d MMM";
        date.setFormat24Hour(df);
        date.setFormat12Hour(df);
        date.setTransformationMethod(INIZIALE_GRANDE);
        glow(date);
        date.setTextSize(Prefs.ts(18));
        date.setTypeface(Prefs.MEDIUM);
        date.setTextColor(Prefs.FG);
        LinearLayout sub = new LinearLayout(this);
        sub.setOrientation(LinearLayout.HORIZONTAL);
        sub.setGravity(Gravity.CENTER);
        sub.addView(date);
        battView = text("", 18, Prefs.DIM, Prefs.LIGHT); // la barra di stato è nascosta: la batteria si legge qui
        sub.addView(battView);
        root.addView(sub, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        contoInfo = text("", 13, Prefs.DIM, Prefs.LIGHT);
        contoInfo.setGravity(Gravity.CENTER);
        contoInfo.setPadding(0, dp(4), 0, 0);
        contoInfo.setVisibility(View.GONE);
        root.addView(contoInfo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // meteo con un piccolo disegno: adesso, e i prossimi tre giorni
        weatherRow = new LinearLayout(this);
        weatherRow.setOrientation(LinearLayout.HORIZONTAL);
        weatherRow.setGravity(Gravity.CENTER);
        weatherRow.setPadding(0, dp(10), 0, 0);
        meteoIcona = new Disegni.Meteo(this, Prefs.FG);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(26), dp(26));
        ilp.rightMargin = dp(10);
        weatherRow.addView(meteoIcona, ilp);
        weatherView = text("", 16, Prefs.FG, Prefs.LIGHT);
        weatherRow.addView(weatherView);
        for (int i = 0; i < prossimiIcone.length; i++) {
            prossimiIcone[i] = new Disegni.Meteo(this, Prefs.DIM);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(20), dp(20));
            dlp.leftMargin = dp(i == 0 ? 16 : 8);
            weatherRow.addView(prossimiIcone[i], dlp);
        }
        // tocca il meteo: la settimana, senza sbloccare
        weatherRow.setOnClickListener(v -> WeatherActivity.open(this, true));
        root.addView(weatherRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));



        if (conAnello) {
            numeriBox = new LinearLayout(this);
            numeriBox.setOrientation(LinearLayout.HORIZONTAL);
            numeriBox.setGravity(Gravity.CENTER);
            numeriBox.setPadding(0, dp(10), 0, 0);
            root.addView(numeriBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        eventView = text("", 15, Prefs.FG, Prefs.LIGHT);
        eventView.setPadding(0, dp(4), 0, 0);
        eventView.setMaxLines(8);
        eventView.setLineSpacing(dp(4), 1f);
        eventView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        eventView.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(eventView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        notifBox = new LinearLayout(this);
        notifBox.setOrientation(LinearLayout.VERTICAL);
        notifBox.setPadding(0, dp(24), 0, 0);
        // quante ce ne stanno davvero (meno se suona la musica o ci sono le cuffie)
        notifBox.addOnLayoutChangeListener((v, l, t, r, b2, ol, ot, or, ob) -> {
            int n = Math.max(1, Math.min(6, (b2 - t - dp(24) - dp(22)) / dp(41)));
            if (n != maxNotifiche) { maxNotifiche = n; v.post(this::renderNotifiche); }
        });
        root.addView(notifBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // timer pomodoro: durante il pomodoro "Non disturbare"
        pomoBox = new LinearLayout(this);
        pomoBox.setOrientation(LinearLayout.VERTICAL);
        pomoBox.setGravity(Gravity.CENTER_HORIZONTAL);
        pomoBox.setPadding(0, dp(6), 0, dp(4));
        root.addView(pomoBox);

        // AirPods (LibrePods): batteria e modalità di ascolto, senza aprire l'app
        airBox = new LinearLayout(this);
        airBox.setOrientation(LinearLayout.VERTICAL);
        airBox.setPadding(0, dp(8), 0, dp(10));
        root.addView(airBox);

        // cosa sta suonando: lettore "glass" in fondo, più largo del resto (vicino ai bordi)
        musicBox = new LinearLayout(this);
        musicBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.leftMargin = -dp(16);
        mlp.rightMargin = -dp(16);
        mlp.bottomMargin = dp(12);
        root.addView(musicBox, mlp);

        // in fondo: il pomodoro a sinistra e la torcia a destra (scorri in su per sbloccare)
        android.widget.FrameLayout bottom = new android.widget.FrameLayout(this);
        tomato = new LinearLayout(this);
        tomato.setOrientation(LinearLayout.VERTICAL);
        tomato.setGravity(Gravity.CENTER_HORIZONTAL);
        bottom.addView(tomato, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START | Gravity.CENTER_VERTICAL));
        // torcia: cerchio in basso a destra (tocco = accendi/spegni, senza sbloccare)
        bottom.addView(new Disegni.Torcia(this), new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END | Gravity.CENTER_VERTICAL));
        root.addView(bottom, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (conAnello != Salute.attivo(this)) { recreate(); return; } // acceso o spento nelle impostazioni
        NotifService.addListener(refresher);
        if (!ascolta) {
            android.content.IntentFilter f = new android.content.IntentFilter(Intent.ACTION_POWER_CONNECTED);
            f.addAction(Intent.ACTION_POWER_DISCONNECTED);
            registerReceiver(caricatore, f);
            ascolta = true;
        }
        render();
        root.removeCallbacks(ticConti);
        root.postDelayed(ticConti, 60_000);
        // pomodoro in corso: torna lo schermo nero (se non l'hai chiuso tu)
        if (Pomodoro.endsAt(this) > System.currentTimeMillis()) SchermoNeroActivity.apri(this);
    }

    /** Ogni minuto i conti alla rovescia ("8h", "45m") si aggiornano. */
    private final Runnable ticConti = new Runnable() {
        @Override public void run() {
            if (contiBox != null && contiBox.getVisibility() == View.VISIBLE) renderConti();
            if (root != null) root.postDelayed(this, 60_000);
        }
    };

    @Override
    protected void onPause() {
        super.onPause();
        if (root != null) root.removeCallbacks(ticConti);
        NotifService.removeListener(refresher);
        if (ascolta) { unregisterReceiver(caricatore); ascolta = false; }
    }

    @Override public void onBackPressed() { /* niente */ }

    /** Le attività di oggi: le linee e, sotto il meteo, i numeri. Prima quelle salvate, poi quelle appena lette. */
    private void renderAttivita() {
        if (anello == null) return;
        anello.aggiorna();
        numeriBox.removeAllViews();
        boolean qualcosa = false;
        for (int i = 0; i < 4; i++) {
            float v = Salute.valore(this, i);
            if (v < 0) continue;
            qualcosa = true;
            View punto = new View(this);
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            g.setColor(Salute.colore(this, i));
            punto.setBackground(g);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(6), dp(6));
            plp.leftMargin = numeriBox.getChildCount() == 0 ? 0 : dp(14);
            plp.rightMargin = dp(5);
            numeriBox.addView(punto, plp);
            TextView t = text(Salute.scrivi(i, v), 13, Prefs.FG, Prefs.LIGHT);
            t.setMaxLines(1);
            numeriBox.addView(t);
        }
        numeriBox.setVisibility(qualcosa && Salute.numeri(this) ? View.VISIBLE : View.GONE);
    }

    /** Meteo e prossimo impegno sotto la data. */
    private void renderGlance() {
        String w = Glance.cachedWeather(this);
        weatherView.setText(corto(w));
        weatherRow.setVisibility(w.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
        showSun();
        if (Glance.weatherStale(this)) {
            new Thread(() -> {
                String fresh = Glance.refreshWeather(this);
                runOnUiThread(() -> {
                    weatherView.setText(corto(fresh));
                    weatherRow.setVisibility(fresh.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
                    showSun();
                });
            }).start();
        }
        showEvent();
    }

    private void showSun() {
        meteoIcona.setTipo(Disegni.tipo(Glance.cachedCode(this), Glance.notte(this)));
        for (int i = 0; i < prossimiIcone.length; i++) {
            org.json.JSONObject g = Glance.giorno(this, i + 1);
            prossimiIcone[i].setVisibility(g == null ? View.GONE : View.VISIBLE);
            if (g != null) prossimiIcone[i].setTipo(Disegni.tipo(g.optInt("code", -1), false));
        }
        mostraSole();
    }

    /** La linea del sole, calcolata sul telefono con la posizione della città del meteo; dopo il buio mostra domani. */
    private void mostraSole() {
        double[] pos = Glance.posizione(this);
        if (pos == null) { lineaSole.setVisibility(View.GONE); return; }
        lineaSole.setVisibility(View.VISIBLE);
        java.util.Calendar oggi = java.util.Calendar.getInstance();
        int ora = oggi.get(java.util.Calendar.HOUR_OF_DAY) * 60 + oggi.get(java.util.Calendar.MINUTE);
        int[] t = Sole.tempi(pos[0], pos[1], oggi);
        int buio = t[3] >= 0 ? t[3] : t[2] + 30;
        if (t[2] >= 0 && ora > buio) {
            java.util.Calendar dom = (java.util.Calendar) oggi.clone();
            dom.add(java.util.Calendar.DAY_OF_YEAR, 1);
            lineaSole.imposta(Sole.tempi(pos[0], pos[1], dom), -1, true);
        } else {
            lineaSole.imposta(t, ora, false);
        }
    }

    private void renderPomodoro() {
        pomoBox.removeAllViews();
        tomato.removeAllViews();
        tomato.setVisibility(View.GONE);
        long end = Pomodoro.endsAt(this);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        if (end > 0) {
            boolean pause = Pomodoro.isBreak(this);
            TextView label = text(pause ? "pausa " : "", 18, Prefs.FG, Prefs.LIGHT);
            if (!pause) { label.setTypeface(android.graphics.Typeface.DEFAULT); label.setText("🍅 "); }
            row.addView(label);
            android.widget.Chronometer ch = new android.widget.Chronometer(this);
            ch.setTextSize(Prefs.sz(18));
            ch.setTextColor(Prefs.FG);
            ch.setTypeface(Prefs.LIGHT);
            glow(ch);
            if (Build.VERSION.SDK_INT >= 24) {
                ch.setBase(android.os.SystemClock.elapsedRealtime() + (end - System.currentTimeMillis()));
                ch.setCountDown(true);
                ch.setOnChronometerTickListener(c -> { if (System.currentTimeMillis() >= end) render(); });
                ch.start();
            } else {
                ch.setText(((end - System.currentTimeMillis()) / 60_000 + 1) + "′");
            }
            row.addView(ch);
            TextView stop = pomoPill("stop", v -> { Pomodoro.finish(this, false); render(); });
            row.addView(stop);
            pomoBox.addView(row);
            if (!pause) {
                TextView dnd = text("non disturbare attivo · se sblocchi lo perdi", 12, Prefs.DIM, Prefs.LIGHT);
                dnd.setGravity(Gravity.CENTER);
                pomoBox.addView(dnd);
            }
            return;
        }
        // fermo: solo il pomodoro (a colori) in fondo a destra; il timer compare quando parte
        TextView icon = new TextView(this);
        icon.setText("🍅"); // niente carattere del tema né emoji in bianco e nero: quella a colori del sistema
        icon.setTextSize(20);
        icon.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable disc = new android.graphics.drawable.GradientDrawable();
        disc.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        disc.setColor(Prefs.BG == android.graphics.Color.BLACK ? 0xFF000000 : Prefs.BG);
        disc.setStroke(Math.max(1, dp(1)), Prefs.RING);
        icon.setBackground(disc);
        icon.setContentDescription("Avvia un pomodoro di " + Pomodoro.minutes(this) + " minuti");
        icon.setOnClickListener(v -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            Pomodoro.start(this, false);
            toast("pomodoro " + Pomodoro.minutes(this) + "′ · non disturbare");
            render();
        });
        // tieni premuto: cambia la durata
        icon.setOnLongClickListener(v -> {
            int[] opts = {15, 25, 45, 50};
            int cur = Pomodoro.minutes(this), next = opts[0];
            for (int i = 0; i < opts.length; i++) if (opts[i] == cur) { next = opts[(i + 1) % opts.length]; break; }
            Pomodoro.setMinutes(this, next);
            toast("pomodoro da " + next + " minuti");
            return true;
        });
        tomato.addView(icon, new LinearLayout.LayoutParams(dp(40), dp(40)));
        int done = Pomodoro.doneToday(this), lost = Pomodoro.lostToday(this);
        if (done > 0 || lost > 0) {
            TextView d = text(done + (lost > 0 ? " · " + lost + "✕" : ""), 11, Prefs.DIM, Prefs.LIGHT);
            d.setGravity(Gravity.CENTER);
            tomato.addView(d);
        }
        tomato.setVisibility(View.VISIBLE);
        if (Pomodoro.justFinished(this)) {
            row.addView(pomoPill("pausa 5′", v -> { Pomodoro.start(this, true); render(); }));
            pomoBox.addView(row);
        }
    }

    private TextView pomoPill(CharSequence label, View.OnClickListener l) {
        TextView b = text("", 14, Prefs.FG, Prefs.LIGHT);
        b.setText(label);
        b.setBackground(card(false));
        b.setPadding(dp(14), dp(9), dp(14), dp(9));
        b.setOnClickListener(v -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            l.onClick(v);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(6), 0, dp(6), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private void renderAirPods() {
        airBox.removeAllViews();
        String st = AirPods.status();
        if (st == null) { airBox.setVisibility(View.GONE); return; }
        airBox.setVisibility(View.VISIBLE);
        TextView t = text(st, 13, Prefs.DIM, Prefs.LIGHT);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        airBox.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        String[] names = {"off", "riduzione", "trasparenza", "adattiva"};
        int[] modes = {AirPods.OFF, AirPods.ANC, AirPods.TRANSPARENCY, AirPods.ADAPTIVE};
        for (int i = 0; i < names.length; i++) {
            final int mode = modes[i];
            TextView b = text(names[i], 13, Prefs.FG, Prefs.LIGHT);
            b.setBackground(card(false));
            b.setPadding(dp(10), dp(9), dp(10), dp(9));
            b.setOnClickListener(v -> {
                v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                v.animate().alpha(0.35f).setDuration(80).withEndAction(() -> v.animate().alpha(1f).setDuration(160).start()).start();
                AirPods.setMode(this, mode);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(dp(3), dp(6), dp(3), 0);
            row.addView(b, lp);
        }
        airBox.addView(row);
    }

    /** Riquadro musica: copertina, titolo, artista e ⏮ ▶/⏸ ⏭. */
    private void renderMusic() {
        musicBox.removeAllViews();
        final android.media.session.MediaController mc = Music.current(this);
        View card = musicCard(mc, this::renderMusic, mc == null ? null : v -> apriLettore(mc));
        musicBox.setVisibility(card == null ? View.GONE : View.VISIBLE);
        if (card != null) musicBox.addView(card);
    }

    private void showEvent() {
        // tutti gli impegni di oggi, uno per riga (se oggi non c'è niente, il prossimo)
        java.util.List<String> evs = Glance.todayEvents(this, 8);
        java.util.List<String> bdays = Birthdays.soon(this); // compleanni dalla rubrica (anche iCloud via DAVx5)
        StringBuilder sb = new StringBuilder();
        for (String b : bdays) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(b);
        }
        for (String e : evs) {
            if (sb.length() > 0) sb.append('\n');
            sb.append("◷  ").append(e.length() > 42 ? e.substring(0, 41) + "…" : e);
        }
        eventView.setText(Emoji.apply(this, sb.toString()));
        eventView.setVisibility(sb.length() == 0 ? android.view.View.GONE : android.view.View.VISIBLE);
    }

    private void render() {
        Intent batt = registerReceiver(null, new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (batt != null) {
            int level = batt.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = batt.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int stato = batt.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            boolean carica = stato == BatteryManager.BATTERY_STATUS_CHARGING || stato == BatteryManager.BATTERY_STATUS_FULL;
            if (level >= 0) battView.setText(Emoji.apply(this, "  ·  " + Math.round(level * 100f / scale) + "%" + (carica ? " ⚡" : "")));
        }

        renderGlance();
        renderConti();
        renderAttivita();
        Salute.aggiorna(this, this::renderAttivita);
        renderMusic();
        renderAirPods();
        renderPomodoro();
        renderNotifiche();
    }

    private void renderNotifiche() {
        notifBox.removeAllViews();
        List<StatusBarNotification> list = Notifs.visible(this);
        int shown = 0;
        for (StatusBarNotification s : list) {
            String who = Notifs.who(s);
            if (TextUtils.isEmpty(who)) continue;
            int n = Notifs.count(s);
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setPadding(0, dp(6), 0, dp(6));
            TextView name = text(who, 19, Prefs.FG, Prefs.LIGHT);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            r.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            r.setGravity(Gravity.CENTER_VERTICAL);
            if (n > 1) {
                TextView cnt = text(String.valueOf(n), 14, Prefs.DIM, Prefs.LIGHT);
                cnt.setPadding(dp(8), 0, dp(10), 0);
                r.addView(cnt);
            }
            // icona dell'app in bianco e nero, al posto del nome
            android.graphics.drawable.Drawable ic = Icons.onBlack(this, s.getPackageName(), dp(22));
            if (ic != null) {
                ic = ic.mutate();
                android.graphics.ColorMatrix gray = new android.graphics.ColorMatrix();
                gray.setSaturation(0);
                ic.setColorFilter(new android.graphics.ColorMatrixColorFilter(gray));
                android.widget.ImageView iv = new android.widget.ImageView(this);
                iv.setImageDrawable(ic);
                iv.setAlpha(0.8f);
                iv.setContentDescription(Prefs.label(this, s.getPackageName()));
                r.addView(iv, new LinearLayout.LayoutParams(dp(22), dp(22)));
            } else {
                r.addView(text(Prefs.label(this, s.getPackageName()).toLowerCase(), 14, Prefs.DIM, Prefs.LIGHT));
            }
            notifBox.addView(r);
            if (++shown >= maxNotifiche) break;
        }
        if (list.size() > shown) {
            notifBox.addView(text("e altre " + (list.size() - shown), 14, Prefs.DIM, Prefs.LIGHT));
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downY = e.getY();
                return true;
            case MotionEvent.ACTION_UP:
                if (downY >= 0 && downY - e.getY() > dp(90)) unlock();
                downY = -1;
                return true;
        }
        return super.onTouchEvent(e);
    }

    /**
     * I conti alla rovescia in colonna a sinistra dell'ora, discreti: per ognuno l'emoji colorata nel suo anello sottile
     * e quanto manca ("7g", nelle ultime 24 ore "8h", "oggi"). Toccandone uno compaiono nome e data.
     */
    private void renderConti() {
        contiBox.removeAllViews();
        java.util.List<Conto> l = Conti.sulBlocco(this);
        contiBox.setVisibility(l.isEmpty() ? View.GONE : View.VISIBLE);
        if (l.isEmpty()) return;
        java.time.LocalDateTime adesso = java.time.LocalDateTime.now();

        View.OnLongClickListener modifica = v -> { afterUnlock(() -> ContiActivity.apri(this)); return true; };
        for (int i = 0; i < l.size(); i++) {
            Conto x = l.get(i);
            LinearLayout voce = new LinearLayout(this);
            voce.setOrientation(LinearLayout.HORIZONTAL);
            voce.setGravity(Gravity.CENTER_VERTICAL);
            Conti.Cerchio c = new Conti.Cerchio(this, x);
            c.soloEmoji = true;
            c.vetro = true;
            voce.addView(c, new LinearLayout.LayoutParams(dp(24), dp(24)));
            TextView t = text(x.breve(adesso), 14, Prefs.FG, Prefs.LIGHT);
            t.setPadding(dp(6), 0, 0, 0);
            voce.addView(t);
            voce.setOnClickListener(v -> {
                java.time.LocalDate o = java.time.LocalDate.now();
                long g = x.giorni(o);
                contoInfo.setText(x.nome + " · " + (g == 0 ? "oggi" : Conto.quando(g)) + " · " + Conto.giorno(x.prossima(o), o));
                contoInfo.setVisibility(View.VISIBLE);
                contoInfo.removeCallbacks(nascondiInfo);
                contoInfo.postDelayed(nascondiInfo, 5000);
            });
            voce.setOnLongClickListener(modifica);
            LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42)); // alta come un'app: le righe si corrispondono
            if (i > 0) vlp.topMargin = dp(PASSO_DP - 42);
            contiBox.addView(voce, vlp);
        }
    }

    private final Runnable nascondiInfo = () -> { if (contoInfo != null) contoInfo.setVisibility(View.GONE); };

    /** Tocco su un'icona: chiede lo sblocco, poi apre l'app. */
    private void openAfterUnlock(String pkg) {
        afterUnlock(() -> {
            if (Prefs.SALVADANAIO.equals(pkg) && Curve.sendToSalvadanaio(this)) return;
            Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
            if (i != null) startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        });
    }

    /** Pressione lunga: dopo lo sblocco la scorciatoia (pensiero Opifex, spesa…) si apre in home. */
    private void shortcutAfterUnlock(String pkg) {
        afterUnlock(() -> startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(MainActivity.EXTRA_LONG_PRESS, pkg)));
    }

    private void afterUnlock(Runnable then) {
        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && km != null && km.isKeyguardLocked()) {
            km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                @Override public void onDismissSucceeded() { then.run(); finishQuietly(); }
            });
        } else {
            then.run();
            finishQuietly();
        }
    }

    /** Tocco sul lettore: sblocca e apre l'app che sta suonando (sulla sua schermata del brano, se la offre). */
    private void apriLettore(android.media.session.MediaController mc) {
        final String pkg = mc.getPackageName();
        final android.app.PendingIntent pi = mc.getSessionActivity();
        Runnable apri = () -> {
            boolean ok = false;
            if (pi != null) {
                try {
                    if (Build.VERSION.SDK_INT >= 34) {
                        android.app.ActivityOptions o = android.app.ActivityOptions.makeBasic();
                        o.setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                        pi.send(this, 0, null, null, null, null, o.toBundle());
                    } else {
                        pi.send();
                    }
                    ok = true;
                } catch (Exception ignored) { }
            }
            if (!ok) {
                Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
                if (i != null) try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { }
            }
            finishQuietly();
        };
        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && km != null && km.isKeyguardLocked()) {
            km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                @Override public void onDismissSucceeded() { apri.run(); }
            });
        } else {
            apri.run();
        }
    }

    private void unlock() {
        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && km != null && km.isKeyguardLocked()) {
            km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                @Override public void onDismissSucceeded() { finishQuietly(); }
            });
        } else {
            finishQuietly();
        }
    }

    private void finishQuietly() {
        finish();
        overridePendingTransition(0, android.R.anim.fade_out);
    }
}
