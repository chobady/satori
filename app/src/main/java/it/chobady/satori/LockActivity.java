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
    private TextView weatherView, sunView, eventView;
    private LinearLayout musicBox;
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

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Prefs.BG);
        int pad = dp(28);
        root.setPadding(pad, dp(90), pad, dp(36));

        TextClock clock = new TextClock(this);
        root.addView(bigClock(clock, 88));

        LinearLayout sub = new LinearLayout(this);
        sub.setOrientation(LinearLayout.HORIZONTAL);
        TextClock date = new TextClock(this);
        String df = Prefs.TERMINAL ? "EEE d MMM" : "EEEE d MMMM";
        date.setFormat24Hour(df);
        date.setFormat12Hour(df);
        date.setAllCaps(Prefs.TERMINAL);
        glow(date);
        date.setTextSize(Prefs.ts(16));
        date.setTypeface(Prefs.LIGHT);
        date.setTextColor(Prefs.DIM);
        sub.addView(date);
        battView = text("", 16, Prefs.DIM, Prefs.LIGHT);
        sub.addView(battView);
        root.addView(sub);

        weatherView = text("", 15, Prefs.DIM, Prefs.LIGHT);
        weatherView.setPadding(0, dp(10), 0, 0);
        root.addView(weatherView);
        sunView = text("", 15, Prefs.DIM, Prefs.LIGHT);
        sunView.setPadding(0, dp(2), 0, 0);
        root.addView(sunView);
        eventView = text("", 15, Prefs.FG, Prefs.LIGHT);
        eventView.setPadding(0, dp(4), 0, 0);
        eventView.setMaxLines(8);
        eventView.setLineSpacing(dp(4), 1f);
        eventView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        root.addView(eventView);

        // cosa sta suonando, con i comandi (come il riquadro musica di Android)
        musicBox = new LinearLayout(this);
        musicBox.setOrientation(LinearLayout.VERTICAL);
        musicBox.setPadding(0, dp(28), 0, 0);
        root.addView(musicBox);

        notifBox = new LinearLayout(this);
        notifBox.setOrientation(LinearLayout.VERTICAL);
        notifBox.setPadding(0, dp(32), 0, 0);
        root.addView(notifBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView hint = text("︿\nscorri in su", 13, Prefs.DIM, Prefs.LIGHT);
        hint.setGravity(Gravity.CENTER);
        root.addView(hint, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        NotifService.addListener(refresher);
        render();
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
        weatherView.setVisibility(w.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
        showSun();
        if (Glance.weatherStale(this)) {
            new Thread(() -> {
                String fresh = Glance.refreshWeather(this);
                runOnUiThread(() -> {
                    weatherView.setText(fresh);
                    weatherView.setVisibility(fresh.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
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
        String s = Glance.cachedSun(this);
        sunView.setText(s);
        sunView.setVisibility(s.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
    }

    /** Riquadro musica: titolo, artista e indietro / pausa / avanti. */
    private void renderMusic() {
        musicBox.removeAllViews();
        android.media.session.MediaController mc = Music.current(this);
        if (mc == null || mc.getMetadata() == null) { musicBox.setVisibility(android.view.View.GONE); return; }
        android.media.MediaMetadata md = mc.getMetadata();
        CharSequence title = md.getText(android.media.MediaMetadata.METADATA_KEY_TITLE);
        CharSequence artist = md.getText(android.media.MediaMetadata.METADATA_KEY_ARTIST);
        if (TextUtils.isEmpty(title)) { musicBox.setVisibility(android.view.View.GONE); return; }
        musicBox.setVisibility(android.view.View.VISIBLE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(card(false));
        box.setPadding(dp(16), dp(10), dp(6), dp(10));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        TextView t = text("♪  " + title, 15, Prefs.FG, Prefs.MEDIUM);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(t);
        String sub = (artist != null ? artist + "  ·  " : "") + Prefs.label(this, mc.getPackageName()).toLowerCase();
        TextView a = text(sub, 12, Prefs.DIM, Prefs.LIGHT);
        a.setSingleLine(true);
        a.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(a);
        box.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        android.media.session.MediaController.TransportControls tc = mc.getTransportControls();
        boolean playing = Music.isPlaying(mc);
        box.addView(musicButton("«", tc::skipToPrevious));
        box.addView(musicButton(playing ? "pausa" : "play", playing ? tc::pause : tc::play));
        box.addView(musicButton("»", tc::skipToNext));
        musicBox.addView(box);
    }

    private TextView musicButton(String label, Runnable action) {
        TextView b = text(label, 16, Prefs.FG, Prefs.LIGHT);
        b.setPadding(dp(10), dp(10), dp(10), dp(10));
        b.setOnClickListener(v -> {
            try { action.run(); } catch (Exception ignored) { }
            musicBox.postDelayed(this::renderMusic, 400);
        });
        return b;
    }

    private void showEvent() {
        // tutti gli impegni di oggi, uno per riga (se oggi non c'è niente, il prossimo)
        java.util.List<String> evs = Glance.todayEvents(this, 8);
        StringBuilder sb = new StringBuilder();
        for (String e : evs) {
            if (sb.length() > 0) sb.append('\n');
            sb.append("◷  ").append(e.length() > 42 ? e.substring(0, 41) + "…" : e);
        }
        eventView.setText(sb.toString());
        eventView.setVisibility(evs.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
    }

    private void render() {
        Intent batt = registerReceiver(null, new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (batt != null) {
            int level = batt.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = batt.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            if (level >= 0) battView.setText("  ·  " + Math.round(level * 100f / scale) + "%");
        }

        renderGlance();
        renderMusic();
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
            String meta = Prefs.label(this, s.getPackageName()).toLowerCase() + (n > 1 ? "  " + n : "");
            r.addView(text(meta, 14, Prefs.DIM, Prefs.LIGHT));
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
