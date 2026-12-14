package it.chobady.satori;

import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.Spanned;
import android.text.TextWatcher;
import android.view.ActionMode;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Random;

/** La procedura noiosa: ricopia le frasi, lettera per lettera. Niente incolla, niente suggerimenti. */
public class PauseActivity extends Base {

    private final Random rnd = new Random();
    private int needed, done;
    private String phrase;
    private TextView phraseView, progress, status;
    private EditText input;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout col = column();

        col.addView(text("Pausa da Satori", 30, Prefs.FG, Prefs.THIN));
        needed = Pause.phrasesNeeded(this);
        int already = Pause.countToday(this);
        String intro = already == 0
                ? "Ricopia la frase, identica. Poi per 5 minuti il tasto Home aprirà il launcher di sistema."
                : "Oggi hai già fatto " + already + (already == 1 ? " pausa" : " pause") + ": stavolta le frasi sono " + needed + ".";
        TextView introV = text(intro, 14, Prefs.DIM, Prefs.LIGHT);
        introV.setPadding(0, dp(6), 0, dp(22));
        col.addView(introV);

        progress = text("", 13, Prefs.DIM, Prefs.LIGHT);
        col.addView(progress);

        phraseView = text("", 20, Prefs.FG, Prefs.LIGHT);
        phraseView.setPadding(0, dp(8), 0, dp(18));
        col.addView(phraseView);

        input = new EditText(this);
        input.setTextColor(Prefs.FG);
        input.setHintTextColor(Prefs.DIM);
        input.setHint("riscrivi qui…");
        input.setTextSize(Prefs.ts(17));
        input.setTypeface(Prefs.LIGHT);
        // niente suggerimenti, niente scrittura a scorrimento: una lettera alla volta
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setBackground(card(false));
        int p = dp(14);
        input.setPadding(p, p, p, p);
        blockPaste(input);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void afterTextChanged(Editable e) { check(e.toString()); }
        });
        col.addView(input);

        status = text("", 13, Prefs.DIM, Prefs.LIGHT);
        status.setPadding(0, dp(10), 0, 0);
        col.addView(status);

        col.addView(space(24));
        col.addView(button("Lascia stare, resto in Satori", v -> finish()));

        setContentView(col);
        nextPhrase();
    }

    /** La tastiera funziona meglio con le barre visibili. */
    @Override
    protected void applyImmersive() { }

    @Override
    protected void onStop() {
        super.onStop();
        // se esci a metà, si ricomincia da capo
        if (!isFinishing()) { done = 0; nextPhrase(); }
    }

    private void nextPhrase() {
        phrase = Pause.randomPhrase(rnd, phrase);
        phraseView.setText(Emoji.apply(this, phrase));
        progress.setText("frase " + (done + 1) + " di " + needed);
        input.setText("");
        status.setText("");
    }

    private static String norm(String s) {
        return s.replace('’', '\'').replace('‘', '\'').replace('`', '\'');
    }

    private void check(String typed) {
        String t = norm(typed), target = norm(phrase);
        if (t.equals(target)) {
            done++;
            if (done >= needed) {
                status.setText("Fatto. Pausa di 5 minuti.");
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 4);
                }
                Pause.start(this);
                finish();
            } else {
                nextPhrase();
            }
        } else if (!target.startsWith(t)) {
            status.setText("c'è un errore: controlla lettere, maiuscole e punteggiatura");
        } else {
            status.setText(t.length() + " / " + target.length());
        }
    }

    private static void blockPaste(EditText e) {
        e.setLongClickable(false);
        e.setTextIsSelectable(false);
        ActionMode.Callback none = new ActionMode.Callback() {
            @Override public boolean onCreateActionMode(ActionMode m, Menu menu) { return false; }
            @Override public boolean onPrepareActionMode(ActionMode m, Menu menu) { return false; }
            @Override public boolean onActionItemClicked(ActionMode m, MenuItem item) { return false; }
            @Override public void onDestroyActionMode(ActionMode m) { }
        };
        e.setCustomSelectionActionModeCallback(none);
        if (Build.VERSION.SDK_INT >= 23) e.setCustomInsertionActionModeCallback(none);
        // rifiuta inserimenti di più di 2 caratteri alla volta (incolla, appunti della tastiera…)
        e.setFilters(new InputFilter[]{(source, start, end, dest, dstart, dend) -> {
            if (end - start > 2) return "";
            return null;
        }});
    }
}
