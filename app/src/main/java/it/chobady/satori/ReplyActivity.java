package it.chobady.satori;

import android.app.Notification;
import android.app.RemoteInput;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;
import android.text.InputType;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Rispondi a un messaggio (WhatsApp & co.) senza aprire l'app, tramite il "Rispondi" della notifica. */
public class ReplyActivity extends Base {

    static final String EXTRA_KEY = "key";

    private StatusBarNotification sbn;
    private EditText input;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String key = getIntent().getStringExtra(EXTRA_KEY);
        for (StatusBarNotification s : NotifService.current()) {
            if (s.getKey().equals(key)) { sbn = s; break; }
        }
        if (sbn == null) { toast("Messaggio non più disponibile"); finish(); return; }

        Notification n = sbn.getNotification();
        LinearLayout col = column();

        TextView who = text(Notifs.who(sbn), 28, Prefs.FG, Prefs.THIN);
        who.setSingleLine(true);
        who.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(who);
        col.addView(text(Prefs.label(this, sbn.getPackageName()).toLowerCase(), 13, Prefs.DIM, Prefs.LIGHT));

        ScrollView scroll = new ScrollView(this);
        LinearLayout msgs = new LinearLayout(this);
        msgs.setOrientation(LinearLayout.VERTICAL);
        msgs.setPadding(0, dp(18), 0, dp(18));
        boolean group = Build.VERSION.SDK_INT >= 24 && !TextUtils.isEmpty(n.extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE));
        List<String> lines = Notifs.lines(n.extras, group, 12);
        for (String l : lines) {
            TextView t = text(l, 17, Prefs.FG, Prefs.LIGHT);
            t.setPadding(0, dp(5), 0, dp(5));
            msgs.addView(t);
        }
        scroll.addView(msgs);
        col.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        input = new EditText(this);
        input.setHint("scrivi…");
        input.setHintTextColor(Prefs.DIM);
        input.setTextColor(Prefs.FG);
        input.setTextSize(Prefs.ts(17));
        input.setTypeface(Prefs.LIGHT);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setMaxLines(5);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setBackground(card(false));
        int p = dp(14);
        input.setPadding(p, p, p, p);
        input.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void afterTextChanged(android.text.Editable e) { Emoji.refresh(ReplyActivity.this, e); }
        });
        boolean canReply = Notifs.replyAction(n) != null;
        if (canReply) col.addView(input);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(10), 0, 0);
        if (canReply) actions.addView(action("invia", v -> send()));
        if (Notifs.readAction(n) != null) actions.addView(action("segna letto", v -> markRead()));
        actions.addView(action("apri app", v -> openApp()));
        col.addView(actions);

        setContentView(col);
        if (canReply) input.requestFocus();
    }

    /** Qui le barre restano visibili: la tastiera funziona meglio. */
    @Override
    protected void applyImmersive() { }

    @Override public void onBackPressed() { finish(); }

    private TextView action(String label, View.OnClickListener l) {
        TextView a = text(label, 15, Prefs.FG, Prefs.MEDIUM);
        a.setBackground(card(true));
        a.setPadding(dp(16), dp(10), dp(16), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        a.setLayoutParams(lp);
        a.setOnClickListener(l);
        return a;
    }

    private void send() {
        String msg = input.getText().toString().trim();
        if (msg.isEmpty()) return;
        Notification.Action a = Notifs.replyAction(sbn.getNotification());
        if (a == null) { toast("Non si può rispondere da qui"); return; }
        try {
            RemoteInput[] inputs = a.getRemoteInputs();
            Bundle results = new Bundle();
            for (RemoteInput ri : inputs) results.putCharSequence(ri.getResultKey(), msg);
            Intent fill = new Intent();
            RemoteInput.addResultsToIntent(inputs, fill, results);
            if (Build.VERSION.SDK_INT >= 28) RemoteInput.setResultsSource(fill, RemoteInput.SOURCE_FREE_FORM_INPUT);
            a.actionIntent.send(this, 0, fill);
            toast("Inviato");
            clearAfterReply(sbn.getKey());
            finish();
        } catch (Exception e) {
            toast("Invio non riuscito: apri l'app");
        }
    }

    /**
     * Dopo la risposta WhatsApp aggiorna la notifica mettendoci il tuo messaggio, invece di toglierla.
     * La tolgo io: dopo un attimo (il tempo che WhatsApp riceva la risposta) e di nuovo poco dopo,
     * nel caso WhatsApp la ripubblichi.
     */
    private static void clearAfterReply(String key) {
        android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        h.postDelayed(() -> NotifService.dismiss(key), 1500);
        h.postDelayed(() -> NotifService.dismiss(key), 4500);
    }

    private void markRead() {
        Notification.Action a = Notifs.readAction(sbn.getNotification());
        if (a == null) return;
        try { a.actionIntent.send(); } catch (Exception ignored) { }
        NotifService.dismiss(sbn.getKey());
        finish();
    }

    private void openApp() {
        try {
            android.app.PendingIntent pi = sbn.getNotification().contentIntent;
            if (pi != null) {
                // da Android 14 chi apre la notifica deve permettere esplicitamente l'apertura dell'app,
                // altrimenti il sistema la blocca senza dire nulla (era il problema di "apri app")
                if (android.os.Build.VERSION.SDK_INT >= 34) {
                    android.app.ActivityOptions o = android.app.ActivityOptions.makeBasic();
                    o.setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                    pi.send(this, 0, null, null, null, null, o.toBundle());
                } else {
                    pi.send();
                }
                finish();
                return;
            }
        } catch (Exception ignored) { }
        Intent i = getPackageManager().getLaunchIntentForPackage(sbn.getPackageName());
        if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i); }
        finish();
    }
}
