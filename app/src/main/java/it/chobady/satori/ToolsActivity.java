package it.chobady.satori;

import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.Locale;

/** Pannello minimale al posto della tendina e delle impostazioni di sistema. */
public class ToolsActivity extends Base {

    private final Handler main = new Handler(Looper.getMainLooper());

    private TextView dndValue;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Prefs.BG);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout col = column();
        scroll.addView(col);

        col.addView(text("Strumenti", 30, Prefs.FG, Prefs.THIN));
        col.addView(space(18));

        // --- LocalSend: file e testi col Mac senza aprire l'app ---
        row(col, "localsend", v -> startActivity(new Intent(this, LocalSendActivity.class))).setText("›");

        // --- conti alla rovescia ---
        row(col, "conti alla rovescia", v -> startActivity(new Intent(this, ContiActivity.class))).setText("›");

        // --- meteo della settimana ---
        if (Glance.weatherOn(this)) {
            row(col, "meteo della settimana", v -> WeatherActivity.open(this, false)).setText("›");
        }

        // --- non disturbare ---
        if (NotifService.connected()) {
            dndValue = row(col, "non disturbare", v -> toggleDnd());
        }

        col.addView(space(20));

        // --- luminosità ---
        col.addView(label("luminosità"));
        SeekBar bright = slider(255, currentBrightness());
        bright.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar s) { ensureWriteSettings(); }
            @Override public void onStopTrackingTouch(SeekBar s) { }
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (fromUser) setBrightness(Math.max(1, p));
            }
        });
        col.addView(bright);

        // --- volume ---
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            col.addView(label("suoneria"));
            col.addView(volumeSlider(am, AudioManager.STREAM_RING));
            col.addView(label("musica e video"));
            col.addView(volumeSlider(am, AudioManager.STREAM_MUSIC));
        }

        col.addView(space(20));

        // --- sveglia ---
        row(col, "nuova sveglia", v -> newAlarm()).setText("+");
        row(col, "sveglie", v -> open(new Intent(AlarmClock.ACTION_SHOW_ALARMS))).setText("›");

        col.addView(space(28));
        TextView stats = text("statistiche", 14, Prefs.DIM, Prefs.LIGHT);
        stats.setPadding(0, dp(8), 0, dp(8));
        stats.setOnClickListener(v -> startActivity(new Intent(this, StatsActivity.class)));
        col.addView(stats);
        TextView pause = text("metti in pausa satori (5 minuti)", 14, Prefs.DIM, Prefs.LIGHT);
        pause.setPadding(0, dp(8), 0, dp(8));
        pause.setOnClickListener(v -> startActivity(new Intent(this, PauseActivity.class)));
        col.addView(pause);
        TextView sys = text("impostazioni di sistema", 14, Prefs.DIM, Prefs.LIGHT);
        sys.setPadding(0, dp(8), 0, dp(8));
        sys.setOnClickListener(v -> open(new Intent(Settings.ACTION_SETTINGS)));
        col.addView(sys);
        TextView satori = text("impostazioni di satori", 14, Prefs.DIM, Prefs.LIGHT);
        satori.setPadding(0, dp(8), 0, dp(8));
        satori.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        col.addView(satori);

        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateStates();
    }

    private void updateStates() {
        if (dndValue != null) {
            int f = NotifService.filter();
            dndValue.setText(f == -1 ? "—" : (f == NotificationListenerService.INTERRUPTION_FILTER_ALL ? "spento" : "attivo"));
        }
    }

    // ---------- UI ----------

    /** Riga "etichetta ........ valore", tutta toccabile. Restituisce il valore. */
    private TextView row(LinearLayout col, String label, View.OnClickListener l) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(12), 0, dp(12));
        TextView name = text(label, 21, Prefs.FG, Prefs.LIGHT);
        r.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView value = text("", 16, Prefs.DIM, Prefs.LIGHT);
        r.addView(value);
        r.setOnClickListener(l);
        col.addView(r);
        return value;
    }

    private TextView label(String s) {
        TextView t = text(s, 15, Prefs.DIM, Prefs.LIGHT);
        t.setPadding(0, dp(12), 0, dp(4));
        return t;
    }

    private SeekBar slider(int max, int value) {
        SeekBar s = new SeekBar(this);
        s.setMax(max);
        s.setProgress(value);
        s.setPadding(dp(4), dp(10), dp(4), dp(10));
        return s;
    }

    private SeekBar volumeSlider(AudioManager am, int stream) {
        SeekBar s = slider(am.getStreamMaxVolume(stream), am.getStreamVolume(stream));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { }
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                if (!fromUser) return;
                try { am.setStreamVolume(stream, p, 0); }
                catch (SecurityException e) { toast("Spegni prima \"non disturbare\""); }
            }
        });
        return s;
    }

    // ---------- non disturbare ----------

    private void toggleDnd() {
        int f = NotifService.filter();
        int next = f == NotificationListenerService.INTERRUPTION_FILTER_ALL
                ? NotificationListenerService.INTERRUPTION_FILTER_PRIORITY
                : NotificationListenerService.INTERRUPTION_FILTER_ALL;
        if (!NotifService.setFilter(next)) toast("Non disponibile su questo telefono");
        main.postDelayed(this::updateStates, 400);
    }

    // ---------- luminosità ----------

    private int currentBrightness() {
        try { return Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS); } catch (Exception e) { return 128; }
    }

    private boolean canWriteSettings() {
        return Build.VERSION.SDK_INT < 23 || Settings.System.canWrite(this);
    }

    private void ensureWriteSettings() {
        if (canWriteSettings()) return;
        toast("Permetti a Satori di cambiare la luminosità, poi torna qui");
        try {
            open(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + getPackageName())));
        } catch (Exception ignored) { }
    }

    private void setBrightness(int v) {
        if (!canWriteSettings()) return;
        try {
            Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, v);
        } catch (Exception ignored) { }
    }

    // ---------- sveglia ----------

    private void newAlarm() {
        new TimePickerDialog(this, (picker, h, m) -> {
            Intent i = new Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, h)
                    .putExtra(AlarmClock.EXTRA_MINUTES, m)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, "Satori")
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true);
            try {
                startActivity(i);
                toast(String.format(Locale.getDefault(), "Sveglia alle %02d:%02d", h, m));
            } catch (Exception e) {
                toast("Nessuna app sveglia trovata");
            }
        }, 7, 0, true).show();
    }

    private void open(Intent i) {
        try { startActivity(i); } catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Exception ignored) { }
        }
    }
}
