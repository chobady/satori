package it.chobady.satori;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

import java.util.Random;

/**
 * Lo schermo nero del pomodoro: solo l'ora e i minuti che mancano, luminosità al minimo.
 * Si apre da solo quando parte un pomodoro (anche sopra la schermata di blocco) e si chiude alla fine.
 * Tenendo premuto 2 secondi si torna alla schermata di blocco: il pomodoro continua.
 */
public class SchermoNeroActivity extends Base {

    private static final long HOLD_MS = 2000;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Random rnd = new Random();
    private LinearLayout blocco;
    private TextView resta, hint;

    /** Apre lo schermo nero se c'è un pomodoro (non una pausa) e non l'hai chiuso tu. */
    static void apri(Context c) {
        if (Pomodoro.endsAt(c) == 0 || Pomodoro.isBreak(c) || !Pomodoro.schermoNero(c)) return;
        c.startActivity(new Intent(c, SchermoNeroActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
    }

    private final Runnable mover = new Runnable() {
        @Override public void run() {
            // sposta l'ora di poco ogni minuto: evita di "bruciare" lo schermo OLED
            blocco.animate()
                    .translationX(rnd.nextInt(dp(80) + 1) - dp(40))
                    .translationY(rnd.nextInt(dp(240) + 1) - dp(120))
                    .setDuration(1500).start();
            main.postDelayed(this, 60_000);
        }
    };

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            long end = Pomodoro.endsAt(SchermoNeroActivity.this);
            long left = end - System.currentTimeMillis();
            if (end == 0 || left <= 0 || Pomodoro.isBreak(SchermoNeroActivity.this)) { chiudi(); return; }
            int min = (int) Math.ceil(left / 60_000.0);
            resta.setText("🍅  " + min + (min == 1 ? " minuto" : " minuti"));
            main.postDelayed(this, 15_000);
        }
    };

    private final Runnable exit = () -> {
        Pomodoro.setSchermoNero(this, false); // l'hai chiuso tu: non si riapre fino al prossimo pomodoro
        chiudi();
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true);
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = 0.03f; // luminosità minima solo qui
        getWindow().setAttributes(lp);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Prefs.BG);

        blocco = new LinearLayout(this);
        blocco.setOrientation(LinearLayout.VERTICAL);
        blocco.setGravity(Gravity.CENTER_HORIZONTAL);
        TextClock clock = new TextClock(this);
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("HH:mm");
        clock.setTextSize(72);
        clock.setTypeface(Prefs.CLOCK);
        clock.setTextColor(0xFF8A8A8A);
        blocco.addView(clock);
        resta = text("", 15, 0xFF5A5A5A, Prefs.LIGHT);
        resta.setGravity(Gravity.CENTER);
        blocco.addView(resta);
        root.addView(blocco, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        hint = text("tieni premuto per uscire · il pomodoro continua", 13, 0xFF505050, Prefs.LIGHT);
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
        hp.bottomMargin = dp(48);
        root.addView(hint, hp);

        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        hint.setAlpha(1f);
        hint.animate().alpha(0f).setStartDelay(3000).setDuration(1500).start();
        main.post(tick);
        main.postDelayed(mover, 60_000);
    }

    @Override
    protected void onPause() {
        super.onPause();
        main.removeCallbacks(mover);
        main.removeCallbacks(tick);
        main.removeCallbacks(exit);
    }

    @Override public void onBackPressed() { /* si esce solo tenendo premuto */ }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                hint.animate().cancel();
                hint.setAlpha(1f);
                main.postDelayed(exit, HOLD_MS);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                main.removeCallbacks(exit);
                hint.animate().alpha(0f).setStartDelay(1500).setDuration(1000).start();
                return true;
        }
        return super.onTouchEvent(e);
    }

    private void chiudi() {
        finish();
        overridePendingTransition(0, android.R.anim.fade_out);
    }
}
