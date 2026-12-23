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
    private TextView battView;
    private TextView weatherView, eventView;
    private LinearLayout weatherRow;
    private TextView gradi;
    private final TextView[] prossimiNomi = new TextView[3];
    private Disegni.Meteo meteoIcona;
    private final Disegni.Meteo[] prossimiIcone = new Disegni.Meteo[3]; // domani, dopodomani, il giorno dopo
    private Disegni.LineaSole lineaSole;
    private LinearLayout contiBox, root;
    private TextView contoInfo;
    private LinearLayout musicBox, airBox, pomoBox, tomato, lockDock;
    private float downY = -1;
    private final Runnable refresher = this::render;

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
        root.setPadding(pad, dp(36), pad, dp(24)); // data e ora nello stesso punto della home
        root.setClipToPadding(false); // il lettore sporge un po' oltre i margini
        root.setClipChildren(false);

        TextClock clock = new TextClock(this);
        // ora e, accanto, le 4 app come in home (tocco: sblocca e apri · pressione lunga: scorciatoia)
        View clockView = bigClock(clock, 84);
        clock.setTypeface(Prefs.CLOCK_HOME); // pieno come in home
        clock.setLetterSpacing(-0.03f);
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(clockView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        lockDock = new LinearLayout(this);
        lockDock.setOrientation(LinearLayout.VERTICAL);
        lockDock.setGravity(Gravity.CENTER);
        top.setBaselineAligned(false);
        // le app a destra, staccate dall'orologio e dal bordo, come le scadenze in home
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        LinearLayout.LayoutParams dockLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dockLp.leftMargin = dp(24);
        dockLp.rightMargin = dp(12);
        top.addView(lockDock, dockLp);
        // a metà fra il bordo dello schermo e le app; senza app parte dove parte la data (come in home)
        TextClock date = new TextClock(this);
        centraOra(clock, top, lockDock, pad, () -> {
            if (date.getText() == null || date.getText().length() == 0) return 0;
            android.graphics.Rect bd = new android.graphics.Rect();
            date.getPaint().getTextBounds(date.getText().toString(), 0, 1, bd);
            return bd.left;
        });
        alignToDigits(clock, clockView, lockDock);
        fillDock(lockDock, this::openAfterUnlock, this::shortcutAfterUnlock);

        // la data (e la batteria) sopra l'orologio
        LinearLayout sub = new LinearLayout(this);
        sub.setOrientation(LinearLayout.HORIZONTAL);
        String df = "EEEE d MMMM";
        date.setFormat24Hour(df);
        date.setFormat12Hour(df);
        glow(date);
        date.setTextSize(Prefs.sz(15));
        date.setTypeface(Prefs.LIGHT);
        date.setTextColor(Prefs.DIM);
        sub.addView(date);
        battView = text("", 15, Prefs.DIM, Prefs.LIGHT);
        sub.addView(battView);
        sub.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(sub, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(14);
        root.addView(top, tlp);
        // sotto l'orologio, piccoli: i conti alla rovescia (emoji nel suo anello e "7g"; tocco: nome e data · pressione lunga: modifica)
        contiBox = new LinearLayout(this);
        contiBox.setOrientation(LinearLayout.VERTICAL);
        contiBox.setPadding(dp(2), dp(16), 0, 0);
        root.addView(contiBox);

        eventView = text("", 15, Prefs.FG, Prefs.LIGHT);
        eventView.setPadding(0, dp(16), 0, 0);
        eventView.setMaxLines(8);
        eventView.setLineSpacing(dp(4), 1f);
        eventView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        root.addView(eventView);

        notifBox = new LinearLayout(this);
        notifBox.setOrientation(LinearLayout.VERTICAL);
        notifBox.setPadding(0, dp(28), 0, dp(12));
        // quando cambia lo spazio (musica, pomodoro…) ricalcolo quante notifiche ci stanno
        notifBox.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> { if (bt - t != ob - ot) notifBox.post(this::renderNotifiche); });
        root.addView(notifBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // il meteo: una scheda in basso, come il riquadro di Opifex in home
        weatherRow = new LinearLayout(this);
        weatherRow.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable fondo = new android.graphics.drawable.GradientDrawable();
        fondo.setColor(OpifexWidget.BG);
        fondo.setCornerRadius(dp(26));
        fondo.setStroke(Math.max(1, dp(1)), 0xFF161B24);
        weatherRow.setBackground(fondo);
        weatherRow.setPadding(dp(18), dp(14), dp(18), dp(8));
        LinearLayout su = new LinearLayout(this);
        su.setGravity(Gravity.CENTER_VERTICAL);
        meteoIcona = new Disegni.Meteo(this, Prefs.FG);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(36), dp(36));
        ilp.rightMargin = dp(12);
        su.addView(meteoIcona, ilp);
        gradi = text("", 28, Prefs.FG, Prefs.BOLD);
        su.addView(gradi);
        weatherView = text("", 13, Prefs.DIM, Prefs.REGULAR);
        weatherView.setPadding(dp(12), 0, dp(8), 0);
        weatherView.setLineSpacing(dp(2), 1f);
        weatherView.setMaxLines(2);
        su.addView(weatherView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        // i prossimi tre giorni: disegno e, sotto, il giorno
        for (int i = 0; i < prossimiIcone.length; i++) {
            LinearLayout g = new LinearLayout(this);
            g.setOrientation(LinearLayout.VERTICAL);
            g.setGravity(Gravity.CENTER_HORIZONTAL);
            prossimiIcone[i] = new Disegni.Meteo(this, 0xFFB4B4B4);
            g.addView(prossimiIcone[i], new LinearLayout.LayoutParams(dp(24), dp(24)));
            prossimiNomi[i] = text("", 10.5f, Prefs.DIM, Prefs.REGULAR);
            prossimiNomi[i].setPadding(0, dp(3), 0, 0);
            g.addView(prossimiNomi[i]);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.leftMargin = dp(12);
            su.addView(g, dlp);
        }
        weatherRow.addView(su, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // e la giornata del sole (chiaro · alba · tramonto · buio)
        lineaSole = new Disegni.LineaSole(this);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(10);
        slp.leftMargin = slp.rightMargin = -dp(5); // la linea lascia già un piccolo margine
        weatherRow.addView(lineaSole, slp);
        // tocca il meteo: la settimana, senza sbloccare
        weatherRow.setOnClickListener(v -> WeatherActivity.open(this, true));
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wlp.bottomMargin = dp(14);
        root.addView(weatherRow, wlp);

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

        // in fondo: il pomodoro a sinistra, "scorri in su" al centro, la torcia a destra
        android.widget.FrameLayout bottom = new android.widget.FrameLayout(this);
        TextView hint = text("︿\nscorri in su", 13, Prefs.DIM, Prefs.LIGHT);
        hint.setGravity(Gravity.CENTER);
        bottom.addView(hint, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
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
        NotifService.addListener(refresher);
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
    }

    @Override public void onBackPressed() { /* niente */ }

    /** Meteo e prossimo impegno sotto la data. */
    private void renderGlance() {
        String w = Glance.cachedWeather(this);
        mostraMeteo(w);
        showSun();
        if (Glance.weatherStale(this)) {
            new Thread(() -> {
                String fresh = Glance.refreshWeather(this);
                runOnUiThread(() -> {
                    mostraMeteo(fresh);
                    showSun();
                });
            }).start();
        }
        showEvent();
    }

    /** "8° · poco nuvoloso · ↑11° ↓3°": i gradi grandi, il resto accanto su due righe. */
    private void mostraMeteo(String w) {
        String[] x = w.split(" · ", 2);
        gradi.setText(x[0]);
        weatherView.setText(x.length > 1 ? x[1].replace(" · ", "\n") : "");
        weatherRow.setVisibility(w.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void showSun() {
        meteoIcona.setTipo(Disegni.tipo(Glance.cachedCode(this), Glance.notte(this)));
        for (int i = 0; i < prossimiIcone.length; i++) {
            org.json.JSONObject g = Glance.giorno(this, i + 1);
            ((View) prossimiIcone[i].getParent()).setVisibility(g == null ? View.GONE : View.VISIBLE);
            prossimiNomi[i].setText(java.time.LocalDate.now().plusDays(i + 1).getDayOfWeek().getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ITALIAN));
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
            if (level >= 0) battView.setText("  ·  " + Math.round(level * 100f / scale) + "%");
        }

        renderGlance();
        renderConti();
        renderMusic();
        renderAirPods();
        renderPomodoro();
        renderNotifiche();
    }

    /**
     * Le notifiche come in home: titoletto, righe con foto o icona e una linea sottile. Chi scrive e da quale app,
     * mai il testo: qui può leggere chiunque. Ne mostro quante ce ne stanno intere.
     */
    private void renderNotifiche() {
        notifBox.removeAllViews();
        List<StatusBarNotification> list = new java.util.ArrayList<>();
        for (StatusBarNotification s : Notifs.visible(this)) if (!TextUtils.isEmpty(Notifs.who(s))) list.add(s);
        if (list.isEmpty()) return;
        TextView ht = text("NOTIFICHE  ·  " + list.size(), 11, Prefs.DIM, Prefs.MEDIUM);
        ht.setLetterSpacing(0.14f);
        ht.setPadding(0, 0, 0, dp(6));
        notifBox.addView(ht);
        // altezze fisse: titoletto 22, riga 64, "e altre" 28
        int libero = notifBox.getHeight() - notifBox.getPaddingTop() - notifBox.getPaddingBottom() - dp(24);
        int posto = notifBox.getHeight() == 0 ? 5 : Math.max(0, libero / dp(65));
        int quante = Math.min(list.size(), posto);
        if (quante < list.size()) quante = Math.min(quante, Math.max(0, (libero - dp(28)) / dp(65)));
        for (int i = 0; i < quante; i++) {
            linea();
            notifBox.addView(rigaNotifica(list.get(i)), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)));
        }
        linea();
        if (list.size() > quante && quante > 0) {
            TextView altre = text(list.size() - quante == 1 ? "e un'altra" : "e altre " + (list.size() - quante), 12, 0xFF6E6E6E, Prefs.LIGHT);
            altre.setPadding(0, dp(8), 0, 0);
            notifBox.addView(altre);
        }
    }

    private void linea() {
        View l = new View(this);
        l.setBackgroundColor(0xFF2A2A2A);
        notifBox.addView(l, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1) / 2 + 1)));
    }

    private View rigaNotifica(StatusBarNotification s) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(avatar(s), new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), 0, dp(8), 0);
        TextView chi = text(Notifs.who(s), 16, Prefs.FG, Prefs.MEDIUM);
        chi.setSingleLine(true);
        chi.setEllipsize(TextUtils.TruncateAt.END);
        c.addView(chi);
        int n = Notifs.count(s);
        TextView app = text(Prefs.label(this, s.getPackageName()) + (n > 1 ? "  ·  " + n + " messaggi" : ""), 13, 0xFF8F8F8F, Prefs.LIGHT);
        app.setSingleLine(true);
        app.setPadding(0, dp(2), 0, 0);
        c.addView(app);
        r.addView(c, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView quando = text(new java.text.SimpleDateFormat("HH:mm", java.util.Locale.ROOT).format(new java.util.Date(s.getPostTime())), 12, 0xFF6E6E6E, Prefs.LIGHT);
        r.addView(quando);
        return r;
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
     * I conti alla rovescia sotto l'orologio, discreti: per ognuno l'emoji colorata nel suo anello sottile
     * e quanto manca ("7g", nelle ultime 24 ore "8h", "oggi"). Toccandone uno compaiono nome e data.
     */
    private void renderConti() {
        contiBox.removeAllViews();
        java.util.List<Conto> l = Conti.sulBlocco(this);
        contiBox.setVisibility(l.isEmpty() ? View.GONE : View.VISIBLE);
        if (l.isEmpty()) return;
        java.time.LocalDateTime adesso = java.time.LocalDateTime.now();

        LinearLayout fila = new LinearLayout(this);
        fila.setOrientation(LinearLayout.HORIZONTAL);
        fila.setGravity(Gravity.CENTER_VERTICAL);
        contoInfo = text("", 13, Prefs.DIM, Prefs.LIGHT);
        contoInfo.setPadding(0, dp(6), 0, 0);
        contoInfo.setVisibility(View.GONE);
        View.OnLongClickListener modifica = v -> { afterUnlock(() -> ContiActivity.apri(this)); return true; };
        for (int i = 0; i < l.size(); i++) {
            Conto x = l.get(i);
            LinearLayout voce = new LinearLayout(this);
            voce.setOrientation(LinearLayout.HORIZONTAL);
            voce.setGravity(Gravity.CENTER_VERTICAL);
            voce.setPadding(0, dp(4), 0, dp(4));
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
            LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) vlp.leftMargin = dp(16);
            fila.addView(voce, vlp);
        }
        contiBox.addView(fila);
        contiBox.addView(contoInfo);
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
