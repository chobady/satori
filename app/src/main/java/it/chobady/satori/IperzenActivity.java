package it.chobady.satori;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextClock;
import android.widget.TextView;

import java.util.Random;

/**
 * Modalità IPERZEN: schermo nero, solo l'ora. Silenzia le notifiche (non disturbare).
 * Resta attiva finché non tieni premuto lo schermo per 2 secondi.
 */
public class IperzenActivity extends Base {

    private static final long HOLD_MS = 2000;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Random rnd = new Random();
    private TextClock clock;
    private TextView hint;

    private final Runnable mover = new Runnable() {
        @Override public void run() {
            // sposta l'ora di poco ogni minuto: evita di "bruciare" lo schermo OLED
            clock.animate()
                    .translationX(rnd.nextInt(dp(80) + 1) - dp(40))
                    .translationY(rnd.nextInt(dp(240) + 1) - dp(120))
                    .setDuration(1500).start();
            main.postDelayed(this, 60_000);
        }
    };

    private final Runnable exit = this::exitIperzen;

    static void start(Context c) {
        Prefs.setIperzen(c, true);
        if (NotifService.filter() == NotificationListenerService.INTERRUPTION_FILTER_ALL
                && NotifService.setFilter(NotificationListenerService.INTERRUPTION_FILTER_PRIORITY)) {
            Prefs.setIperzenDnd(c, true); // l'abbiamo attivato noi: lo spegneremo all'uscita
        }
        c.startActivity(new Intent(c, IperzenActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = 0.03f; // luminosità minima solo qui
        getWindow().setAttributes(lp);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Prefs.BG);

        clock = new TextClock(this);
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("HH:mm");
        clock.setTextSize(72);
        clock.setTypeface(Prefs.CLOCK);
        if (Prefs.TERMINAL) clock.setTextSize(58);
        clock.setTextColor(Prefs.TERMINAL ? Prefs.DIM : 0xFF8A8A8A);
        root.addView(clock, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        hint = text("tieni premuto per uscire", 13, 0xFF505050, Prefs.LIGHT);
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
        main.postDelayed(mover, 60_000);
    }

    @Override
    protected void onPause() {
        super.onPause();
        main.removeCallbacks(mover);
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

    private void exitIperzen() {
        Prefs.setIperzen(this, false);
        if (Prefs.iperzenDnd(this)) {
            NotifService.setFilter(NotificationListenerService.INTERRUPTION_FILTER_ALL);
            Prefs.setIperzenDnd(this, false);
        }
        finish();
        overridePendingTransition(0, android.R.anim.fade_out);
    }
}
