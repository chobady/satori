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
        int pad = dp(28);
        root.setPadding(pad, dp(90), pad, dp(36));
        root.setClipToPadding(false); // il lettore sporge un po' oltre i margini
        root.setClipChildren(false);

        TextClock clock = new TextClock(this);
        // ora e, accanto, le 4 app come in home (tocco: sblocca e apri · pressione lunga: scorciatoia)
        View clockView = bigClock(clock, 88);
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(clockView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        lockDock = new LinearLayout(this);
        lockDock.setOrientation(LinearLayout.VERTICAL);
        lockDock.setGravity(Gravity.CENTER);
        top.addView(lockDock, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        alignToDigits(clock, clockView, lockDock);
        fillDock(lockDock, this::openAfterUnlock, this::shortcutAfterUnlock);

        // la data (e la batteria) sopra l'orologio
        LinearLayout sub = new LinearLayout(this);
        sub.setOrientation(LinearLayout.HORIZONTAL);
        TextClock date = new TextClock(this);
        String df = "EEEE d MMMM";
        date.setFormat24Hour(df);
        date.setFormat12Hour(df);
        glow(date);
        date.setTextSize(Prefs.ts(16));
        date.setTypeface(Prefs.LIGHT);
        date.setTextColor(Prefs.DIM);
        sub.addView(date);
        battView = text("", 16, Prefs.DIM, Prefs.LIGHT);
        sub.addView(battView);
        sub.setGravity(Gravity.CENTER_VERTICAL);
        // accanto alla data, a destra: la giornata del sole (chiaro · alba · tramonto · buio)
        lineaSole = new Disegni.LineaSole(this);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        slp.leftMargin = dp(18);
        sub.addView(lineaSole, slp);
        sub.setPadding(0, 0, 0, dp(2));
        // in cima: i conti alla rovescia in una capsula di vetro (emoji nel cerchio e giorni; tocco: nome e data · pressione lunga: modifica)
        contiBox = new LinearLayout(this);
        contiBox.setOrientation(LinearLayout.VERTICAL);
        contiBox.setPadding(0, 0, 0, dp(16));
        root.addView(contiBox);
        root.addView(sub, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(top);

        // meteo con un piccolo disegno: adesso, domani, e l'arco del sole (alba → tramonto)
        weatherRow = new LinearLayout(this);
        weatherRow.setOrientation(LinearLayout.HORIZONTAL);
        weatherRow.setGravity(Gravity.CENTER_VERTICAL);
        weatherRow.setPadding(0, dp(14), 0, 0);
        meteoIcona = new Disegni.Meteo(this, Prefs.FG);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(30), dp(30));
        ilp.rightMargin = dp(12);
        weatherRow.addView(meteoIcona, ilp);
        weatherView = text("", 16, Prefs.FG, Prefs.LIGHT);
        weatherRow.addView(weatherView);
        // i prossimi tre giorni: solo le icone, accanto al meteo di oggi
        for (int i = 0; i < prossimiIcone.length; i++) {
            prossimiIcone[i] = new Disegni.Meteo(this, Prefs.DIM);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(22), dp(22));
            dlp.leftMargin = dp(i == 0 ? 16 : 8);
            weatherRow.addView(prossimiIcone[i], dlp);
        }
        // tocca il meteo: la settimana, senza sbloccare
        weatherRow.setOnClickListener(v -> WeatherActivity.open(this, true));
        root.addView(weatherRow);



        eventView = text("", 15, Prefs.FG, Prefs.LIGHT);
        eventView.setPadding(0, dp(4), 0, 0);
        eventView.setMaxLines(8);
        eventView.setLineSpacing(dp(4), 1f);
        eventView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        root.addView(eventView);

        notifBox = new LinearLayout(this);
        notifBox.setOrientation(LinearLayout.VERTICAL);
        notifBox.setPadding(0, dp(32), 0, 0);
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
        // pomodoro in corso: torna lo schermo nero (se non l'hai chiuso tu)
        if (Pomodoro.endsAt(this) > System.currentTimeMillis()) SchermoNeroActivity.apri(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        NotifService.removeListener(refresher);
    }

    @Override public void onBackPressed() { /* niente */ }

    /** Meteo e prossimo impegno sotto la data. */
    private void renderGlance() {
        String w = Glance.cachedWeather(this);
        weatherView.setText(w);
        weatherRow.setVisibility(w.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
        showSun();
        if (Glance.weatherStale(this)) {
            new Thread(() -> {
                String fresh = Glance.refreshWeather(this);
                runOnUiThread(() -> {
                    weatherView.setText(fresh);
                    weatherRow.setVisibility(fresh.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
                    showSun();
                });
            }).start();
        }
        showEvent();
        // Opifex: chiedo subito il prossimo impegno, così la schermata di blocco è sempre aggiornata
        new Thread(() -> {
            if (Glance.refreshOpifex(this)) runOnUiThread(this::showEvent);
        }).start();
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
            if (level >= 0) battView.setText("  ·  " + Math.round(level * 100f / scale) + "%");
        }

        renderGlance();
        renderConti();
        renderMusic();
        renderAirPods();
        renderPomodoro();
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
            if (++shown >= 6) break;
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
     * I conti alla rovescia in cima allo schermo: una capsula di vetro con, per ognuno, l'emoji colorata
     * nel suo anello e i giorni. Niente nomi: toccandone uno compaiono nome e data per qualche secondo.
     */
    private void renderConti() {
        contiBox.removeAllViews();
        java.util.List<Conto> l = Conti.sulBlocco(this);
        contiBox.setVisibility(l.isEmpty() ? View.GONE : View.VISIBLE);
        // con la capsula in cima, l'orologio sale un po' per non scendere troppo
        root.setPadding(root.getPaddingLeft(), dp(l.isEmpty() ? 90 : 46), root.getPaddingRight(), root.getPaddingBottom());
        if (l.isEmpty()) return;
        java.time.LocalDate oggi = java.time.LocalDate.now();

        LinearLayout capsula = new LinearLayout(this);
        capsula.setOrientation(LinearLayout.HORIZONTAL);
        capsula.setGravity(Gravity.CENTER_VERTICAL);
        capsula.setPadding(dp(7), dp(6), dp(16), dp(6));
        android.graphics.drawable.GradientDrawable vetro = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{android.graphics.Color.argb(52, 255, 255, 255), android.graphics.Color.argb(22, 255, 255, 255)});
        vetro.setCornerRadius(dp(40));
        vetro.setStroke(Math.max(1, dp(0.8f)), android.graphics.Color.argb(58, 255, 255, 255));
        capsula.setBackground(vetro);

        contoInfo = text("", 13, Prefs.DIM, Prefs.LIGHT);
        contoInfo.setPadding(dp(4), dp(8), 0, 0);
        contoInfo.setVisibility(View.GONE);
        View.OnLongClickListener modifica = v -> { afterUnlock(() -> ContiActivity.apri(this)); return true; };
        boolean uno = l.size() == 1;
        for (int i = 0; i < l.size(); i++) {
            Conto x = l.get(i);
            long g = x.giorni(oggi);
            LinearLayout voce = new LinearLayout(this);
            voce.setOrientation(LinearLayout.HORIZONTAL);
            voce.setGravity(Gravity.CENTER_VERTICAL);
            Conti.Cerchio c = new Conti.Cerchio(this, x);
            c.soloEmoji = true;
            c.vetro = true;
            voce.addView(c, new LinearLayout.LayoutParams(dp(30), dp(30)));
            String quanto = uno ? (g == 0 ? "è oggi" : Conto.quando(g)) : (g == 0 ? "oggi" : g + "g");
            TextView t = text(quanto, uno ? 15 : 14, Prefs.FG, Prefs.REGULAR);
            t.setPadding(dp(8), 0, 0, 0);
            voce.addView(t);
            voce.setOnClickListener(v -> {
                contoInfo.setText(x.nome + " · " + (x.giorni(java.time.LocalDate.now()) == 0 ? "oggi" : Conto.quando(x.giorni(java.time.LocalDate.now())))
                        + " · " + Conto.giorno(x.prossima(java.time.LocalDate.now()), java.time.LocalDate.now()));
                contoInfo.setVisibility(View.VISIBLE);
                contoInfo.removeCallbacks(nascondiInfo);
                contoInfo.postDelayed(nascondiInfo, 5000);
            });
            voce.setOnLongClickListener(modifica);
            LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) vlp.leftMargin = dp(14);
            capsula.addView(voce, vlp);
        }
        contiBox.addView(capsula, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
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
