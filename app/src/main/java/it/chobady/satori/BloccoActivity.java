package it.chobady.satori;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * La schermata che compare davanti a un'app che distrae: dopo N minuti (avviso, con "ancora 5 minuti")
 * oppure subito, se c'è un pomodoro o IPERZEN (pausa: l'app non si apre).
 */
public class BloccoActivity extends Base {

    static final String EXTRA_PKG = "pkg", EXTRA_MODO = "modo";
    static final int MODO_AVVISO = 0, MODO_PAUSA = 1;
    static boolean aperta;

    private String pkg;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        mostra(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        mostra(i);
    }

    @Override protected void onResume() { super.onResume(); aperta = true; }

    @Override protected void onPause() { aperta = false; super.onPause(); }

    private void mostra(Intent i) {
        pkg = i.getStringExtra(EXTRA_PKG);
        int modo = i.getIntExtra(EXTRA_MODO, MODO_AVVISO);
        String nome = pkg == null ? "quest'app" : Prefs.label(this, pkg);

        LinearLayout col = column();
        col.setGravity(Gravity.CENTER_VERTICAL);
        col.setPadding(dp(30), dp(40), dp(30), dp(40));

        String titolo, testo;
        if (modo == MODO_PAUSA) {
            titolo = nome + " è in pausa.";
            if (Prefs.iperzen(this)) {
                testo = "IPERZEN è attivo: le app che distraggono restano chiuse.";
            } else {
                String fine = new SimpleDateFormat("H:mm", Locale.ITALIAN).format(new Date(Pomodoro.endsAt(this)));
                testo = "C'è un pomodoro in corso: puoi riaprirla dopo le " + fine + ". Concentrati ancora un po'.";
            }
        } else {
            long min = Math.max(Distrazioni.minuti(this), Distrazioni.minutiPassati(pkg));
            titolo = "Sei su " + nome + " da " + min + " minuti.";
            testo = "Il tempo vola. Ti serviva davvero, o è il momento di posare il telefono?";
        }
        TextView t = text(titolo, 32, Prefs.FG, Prefs.THIN);
        col.addView(t);
        TextView s = text(testo, 17, Prefs.DIM, Prefs.LIGHT);
        s.setPadding(0, dp(16), 0, dp(40));
        col.addView(s);

        col.addView(button(modo == MODO_PAUSA ? "Ok, torno alla home" : "Basta, chiudi " + nome, v -> {
            Distrazioni.basta();
            casa();
        }));
        if (modo == MODO_AVVISO) {
            TextView ancora = text("ancora 5 minuti", 15, Prefs.DIM, Prefs.LIGHT);
            ancora.setGravity(Gravity.CENTER);
            ancora.setPadding(0, dp(14), 0, dp(14));
            ancora.setOnClickListener(v -> {
                Distrazioni.ancora(5);
                finish();
            });
            col.addView(ancora, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        setContentView(col);
    }

    private void casa() {
        startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
        finish();
    }

    @Override
    public void onBackPressed() {
        // indietro = basta: non si torna all'app che distrae
        Distrazioni.basta();
        casa();
    }
}
