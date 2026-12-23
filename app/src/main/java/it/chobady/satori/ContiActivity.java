package it.chobady.satori;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.time.LocalDate;
import java.util.List;

/**
 * I conti alla rovescia: l'elenco (emoji nel cerchio, nome, data, giorni grandi a destra, come nell'app
 * Countdown per iPhone) e la pagina per crearne o cambiarne uno.
 */
public class ContiActivity extends Base {

    static final String EXTRA_NUOVO = "nuovo";

    private static final String[] EMOJI = {
            "✈️", "🧳", "🏖️", "🏝️", "🏔️", "⛷️", "🚗",
            "🎂", "🎁", "🎉", "🥳", "🎈", "💍", "❤️",
            "🎄", "🎅", "🎆", "🐣", "🎃", "🌸", "☀️",
            "🎓", "📚", "💼", "🏠", "📦", "💰", "🦷",
            "🎵", "🎸", "🎬", "🎭", "⚽", "🏆", "🏃",
            "🍕", "🍣", "🍷", "☕", "🐶", "🐱", "👶",
            "⭐", "🌙", "🔥", "🚀", "🌍", "⏳", "🏁"};

    private ScrollView scroll;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(Prefs.BG);
        setContentView(scroll);
        if (getIntent().getBooleanExtra(EXTRA_NUOVO, false)) modifica(null);
        else elenco();
    }

    // ------------------------------------------------------------------ elenco

    private boolean inElenco;

    private void elenco() {
        inElenco = true;
        scroll.removeAllViews();
        LinearLayout col = column();
        scroll.addView(col);
        col.addView(text("Conti alla rovescia", 30, Prefs.FG, Prefs.THIN));
        col.addView(space(16));
        col.addView(button("+  nuovo conto alla rovescia", v -> modifica(null)));
        col.addView(space(8));

        LocalDate oggi = LocalDate.now();
        List<Conto> l = Conti.tutti(this);
        if (l.isEmpty()) {
            TextView vuoto = text("Ancora nessuno. Un viaggio, un compleanno, un concerto: scegli un giorno e Satori conta quanto manca.",
                    15, Prefs.DIM, Prefs.LIGHT);
            vuoto.setPadding(dp(4), dp(18), dp(4), dp(8));
            vuoto.setLineSpacing(dp(3), 1f);
            col.addView(vuoto);
        }
        for (int i = 0; i < l.size(); i++) {
            if (i > 0) {
                View linea = new View(this);
                linea.setBackgroundColor(0xFF1F1F1F);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.7f)));
                lp.leftMargin = dp(72);
                col.addView(linea, lp);
            }
            col.addView(riga(l.get(i), oggi));
        }

        col.addView(space(24));
        TextView nota = text("Sulla schermata di blocco si vedono i primi quattro (puoi nasconderne qualcuno). "
                + "Puoi anche dirlo all'assistente: «conto alla rovescia per Londra il 3 gennaio», «quanto manca a Natale?», "
                + "«togli il conto alla rovescia di Londra».", 13, Prefs.DIM, Prefs.LIGHT);
        nota.setLineSpacing(dp(3), 1f);
        col.addView(nota);
    }

    private View riga(Conto x, LocalDate oggi) {
        long g = x.giorni(oggi);
        boolean passato = g < 0;
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(14), 0, dp(14));
        r.setAlpha(passato ? 0.5f : 1f);

        Conti.Cerchio cerchio = new Conti.Cerchio(this, x);
        cerchio.soloEmoji = true;
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(56), dp(56));
        clp.rightMargin = dp(16);
        r.addView(cerchio, clp);

        LinearLayout mezzo = new LinearLayout(this);
        mezzo.setOrientation(LinearLayout.VERTICAL);
        TextView nome = text(x.nome.isEmpty() ? "Senza nome" : x.nome, 20, Prefs.FG, Prefs.LIGHT);
        nome.setSingleLine(true);
        nome.setEllipsize(TextUtils.TruncateAt.END);
        mezzo.addView(nome);
        String sotto = Conto.giorno(x.prossima(oggi), oggi) + (x.ora < 0 ? "" : " · " + x.orario())
                + (x.ogniAnno ? " · ogni anno" : "") + (x.blocco || passato ? "" : " · nascosto");
        TextView data = text(sotto, 13, Prefs.DIM, Prefs.LIGHT);
        data.setSingleLine(true);
        data.setEllipsize(TextUtils.TruncateAt.END);
        data.setPadding(0, dp(2), 0, 0);
        mezzo.addView(data);
        r.addView(mezzo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // a destra i giorni, grandi
        LinearLayout destra = new LinearLayout(this);
        destra.setOrientation(LinearLayout.VERTICAL);
        destra.setGravity(Gravity.END);
        // nelle ultime 24 ore: ore (o minuti) invece dei giorni
        String breve = x.breve(java.time.LocalDateTime.now());
        String numero = g == 0 && !breve.matches("\\d+[hm]") ? "oggi" : String.valueOf(Math.abs(g));
        String unita = null;
        if (breve.matches("\\d+[hm]")) {
            numero = breve.substring(0, breve.length() - 1);
            unita = breve.endsWith("h") ? (numero.equals("1") ? "ora" : "ore") : (numero.equals("1") ? "minuto" : "minuti");
        }
        TextView n = text(numero, numero.equals("oggi") ? 26 : 34, Prefs.FG, Prefs.THIN);
        n.setGravity(Gravity.END);
        destra.addView(n);
        String parola = unita != null ? unita : g == 0 ? "" : passato ? (g == -1 ? "giorno fa" : "giorni fa") : (g == 1 ? "giorno" : "giorni");
        if (!parola.isEmpty()) {
            TextView u = text(parola, 11, Prefs.DIM, Prefs.LIGHT);
            u.setGravity(Gravity.END);
            destra.addView(u);
        }
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.leftMargin = dp(12);
        r.addView(destra, dlp);

        r.setOnClickListener(v -> modifica(x));
        return r;
    }

    // ------------------------------------------------------------------ crea / cambia

    private Conto inModifica;
    private boolean emojiScelta;

    private void modifica(Conto esistente) {
        inElenco = false;
        LocalDate oggi = LocalDate.now();
        final boolean nuovo = esistente == null;
        inModifica = nuovo ? new Conto(null, "⏳", "", oggi.plusDays(7), false, true, oggi)
                : new Conto(esistente.id, esistente.emoji, esistente.nome, esistente.data, esistente.ogniAnno, esistente.blocco, esistente.creato);
        if (!nuovo) { inModifica.ora = esistente.ora; inModifica.minuto = esistente.minuto; }
        emojiScelta = !nuovo;

        scroll.removeAllViews();
        LinearLayout col = column();
        scroll.addView(col);
        TextView indietro = text("‹  conti alla rovescia", 14, Prefs.DIM, Prefs.LIGHT);
        indietro.setPadding(0, dp(4), 0, dp(10));
        indietro.setOnClickListener(v -> elenco());
        col.addView(indietro);
        col.addView(text(nuovo ? "Nuovo" : "Cambia", 30, Prefs.FG, Prefs.THIN));
        col.addView(space(18));

        // anteprima: il cerchio grande e i giorni
        LinearLayout prova = new LinearLayout(this);
        prova.setOrientation(LinearLayout.HORIZONTAL);
        prova.setGravity(Gravity.CENTER_VERTICAL);
        Conti.Cerchio cerchio = new Conti.Cerchio(this, inModifica);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(92), dp(92));
        clp.rightMargin = dp(20);
        prova.addView(cerchio, clp);
        TextView quanto = text("", 17, Prefs.FG, Prefs.LIGHT);
        quanto.setLineSpacing(dp(3), 1f);
        prova.addView(quanto, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(prova);
        col.addView(space(22));

        Runnable aggiorna = () -> {
            cerchio.cambia(inModifica);
            LocalDate o = LocalDate.now();
            quanto.setText(Conto.quando(inModifica.giorni(o)) + "\n" + Conto.giorno(inModifica.prossima(o), o)
                    + (inModifica.ora < 0 ? "" : " · " + inModifica.orario()));
        };

        // nome
        col.addView(etichetta("nome"));
        EditText nome = campo("es. Viaggio a Londra");
        nome.setText(inModifica.nome);
        nome.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        nome.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable e) {
                inModifica.nome = e.toString().trim();
                if (!emojiScelta) inModifica.emoji = Conto.emojiPer(inModifica.nome);
                aggiorna.run();
            }
        });
        col.addView(nome);

        // emoji: si cerca con una parola, in italiano o in inglese; senza ricerca, le ultime usate e una scelta
        col.addView(etichetta("emoji"));
        EditText cerca = campo("cerca: natale, aereo, mare, party…");
        cerca.setSingleLine(true);
        cerca.setTextSize(Prefs.ts(16));
        col.addView(cerca);
        TextView vuoto = text("", 13, Prefs.DIM, Prefs.LIGHT);
        vuoto.setPadding(dp(4), dp(8), 0, dp(4));
        vuoto.setVisibility(View.GONE);
        col.addView(vuoto);
        LinearLayout griglia = new LinearLayout(this);
        griglia.setOrientation(LinearLayout.VERTICAL);
        col.addView(griglia);
        final java.util.List<TextView> celle = new java.util.ArrayList<>();
        Runnable segna = () -> {
            for (TextView t : celle) t.setBackground(t.getText().toString().equals(inModifica.emoji) ? anello() : null);
        };
        java.util.function.BiConsumer<String, java.util.List<String>> mostra = (titolo, lista) -> {
            if (titolo != null) {
                TextView tt = text(titolo, 12, Prefs.DIM, Prefs.LIGHT);
                tt.setPadding(dp(4), dp(10), 0, dp(2));
                griglia.addView(tt);
            }
            LinearLayout fila = null;
            for (int i = 0; i < lista.size(); i++) {
                if (i % 7 == 0) {
                    fila = new LinearLayout(this);
                    fila.setOrientation(LinearLayout.HORIZONTAL);
                    griglia.addView(fila);
                }
                String e = lista.get(i);
                TextView t = text(e, 25, Prefs.FG, Prefs.LIGHT);
                t.setGravity(Gravity.CENTER);
                t.setPadding(0, dp(7), 0, dp(7));
                t.setOnClickListener(v -> { inModifica.emoji = e; emojiScelta = true; segna.run(); aggiorna.run(); });
                celle.add(t);
                fila.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            // l'ultima fila incompleta: celle vuote, così le emoji restano in colonna
            if (fila != null) for (int k = lista.size() % 7; k > 0 && k < 7; k++) fila.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        };
        Runnable predefinite = () -> {
            griglia.removeAllViews();
            celle.clear();
            vuoto.setVisibility(View.GONE);
            java.util.List<String> recenti = recenti();
            if (!recenti.isEmpty()) mostra.accept("usate di recente", recenti);
            mostra.accept(recenti.isEmpty() ? null : "altre", java.util.Arrays.asList(EMOJI));
            segna.run();
        };
        predefinite.run();
        cerca.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable e) {
                String q = e.toString().trim();
                if (q.isEmpty()) { predefinite.run(); return; }
                griglia.removeAllViews();
                celle.clear();
                java.util.List<String> trovate;
                if (Conto.haEmoji(q)) {
                    // un'emoji incollata o scritta con la tastiera: è quella
                    String x = q.length() > 12 ? q.substring(0, 12) : q;
                    trovate = java.util.Collections.singletonList(x);
                    inModifica.emoji = x;
                    emojiScelta = true;
                    aggiorna.run();
                } else {
                    // solo quelle che il telefono sa disegnare
                    android.graphics.Paint prova = new android.graphics.Paint();
                    if (EmojiFont.typeface() != null) prova.setTypeface(EmojiFont.typeface());
                    trovate = new java.util.ArrayList<>();
                    for (String x : EmojiCerca.cerca(dati(), q, 60)) {
                        if (trovate.size() >= 42) break;
                        if (prova.hasGlyph(x)) trovate.add(x);
                    }
                }
                vuoto.setText(trovate.isEmpty() ? "Nessuna emoji per «" + q + "». Prova con un'altra parola, anche in inglese." : "");
                vuoto.setVisibility(trovate.isEmpty() ? View.VISIBLE : View.GONE);
                mostra.accept(null, trovate);
                segna.run();
            }
        });

        // data
        col.addView(etichetta("giorno"));
        TextView data = button("", null);
        Runnable scriviData = () -> data.setText(Conto.giorno(inModifica.data, LocalDate.now()) + " " + inModifica.data.getYear() + "  ›");
        scriviData.run();
        data.setOnClickListener(v -> {
            DatePickerDialog d = new DatePickerDialog(this, android.R.style.Theme_Material_Dialog_Alert,
                    (picker, y, m, g) -> {
                        inModifica.data = LocalDate.of(y, m + 1, g);
                        scriviData.run();
                        aggiorna.run();
                    }, inModifica.data.getYear(), inModifica.data.getMonthValue() - 1, inModifica.data.getDayOfMonth());
            d.show();
        });
        col.addView(data);

        // ora: facoltativa ("tutto il giorno" se non c'è)
        col.addView(etichetta("ora"));
        TextView ora = button("", null);
        Runnable scriviOra = () -> ora.setText((inModifica.ora < 0 ? "tutto il giorno" : "alle " + inModifica.orario()) + "  ›");
        scriviOra.run();
        ora.setOnClickListener(v -> {
            int h = inModifica.ora < 0 ? 9 : inModifica.ora, m = inModifica.ora < 0 ? 0 : inModifica.minuto;
            android.app.TimePickerDialog t = new android.app.TimePickerDialog(this, android.R.style.Theme_Material_Dialog_Alert,
                    (picker, hh, mm) -> {
                        inModifica.ora = hh;
                        inModifica.minuto = mm;
                        scriviOra.run();
                        aggiorna.run();
                    }, h, m, true);
            t.setButton(android.content.DialogInterface.BUTTON_NEUTRAL, "Tutto il giorno", (d, w) -> {
                inModifica.ora = -1;
                inModifica.minuto = 0;
                scriviOra.run();
                aggiorna.run();
            });
            t.show();
        });
        col.addView(ora);

        col.addView(space(6));
        Switch anno = interruttore("Ogni anno (compleanni, anniversari, feste)", inModifica.ogniAnno);
        anno.setOnCheckedChangeListener((sw, on) -> { inModifica.ogniAnno = on; aggiorna.run(); });
        col.addView(anno);
        Switch blocco = interruttore("Sulla schermata di blocco", inModifica.blocco);
        blocco.setOnCheckedChangeListener((sw, on) -> inModifica.blocco = on);
        col.addView(blocco);

        col.addView(space(18));
        col.addView(button("Salva", v -> {
            if (inModifica.nome.isEmpty()) inModifica.nome = "Conto alla rovescia";
            Conti.metti(this, inModifica);
            ricorda(inModifica.emoji);
            nascondiTastiera(nome);
            elenco();
        }));
        if (!nuovo) {
            TextView elimina = button("Elimina", v -> {
                Conti.togli(this, inModifica.id);
                nascondiTastiera(nome);
                elenco();
            });
            elimina.setTextColor(Prefs.DIM);
            col.addView(elimina);
        }
        aggiorna.run();
    }

    @Override
    public void onBackPressed() {
        if (!inElenco && !getIntent().getBooleanExtra(EXTRA_NUOVO, false)) { elenco(); return; }
        super.onBackPressed();
    }

    // ------------------------------------------------------------------ pezzi

    private TextView etichetta(String s) {
        TextView t = text(s.toUpperCase(java.util.Locale.ITALIAN), 11, Prefs.DIM, Prefs.MEDIUM);
        t.setLetterSpacing(0.12f);
        t.setPadding(dp(4), dp(14), 0, dp(4));
        return t;
    }

    private static java.util.List<EmojiCerca.Riga> dati;

    /** Le emoji con le loro parole (file emoji.txt), lette una volta sola. */
    private java.util.List<EmojiCerca.Riga> dati() {
        if (dati == null) {
            try (java.io.Reader r = new java.io.InputStreamReader(getAssets().open("emoji.txt"), java.nio.charset.StandardCharsets.UTF_8)) {
                dati = EmojiCerca.leggi(r);
            } catch (Exception e) {
                dati = new java.util.ArrayList<>();
            }
        }
        return dati;
    }

    private java.util.List<String> recenti() {
        String s = Prefs.sp(this).getString("contiEmoji", "").trim();
        java.util.List<String> l = new java.util.ArrayList<>();
        if (!s.isEmpty()) for (String e : s.split(" ")) if (!e.isEmpty()) l.add(e);
        return l;
    }

    private void ricorda(String emoji) {
        java.util.List<String> l = recenti();
        l.remove(emoji);
        l.add(0, emoji);
        while (l.size() > 7) l.remove(l.size() - 1);
        Prefs.sp(this).edit().putString("contiEmoji", String.join(" ", l)).apply();
    }

    private android.graphics.drawable.GradientDrawable anello() {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setCornerRadius(dp(12));
        g.setColor(0xFF1E1E1E);
        g.setStroke(Math.max(1, dp(1)), 0xFF5A5A5A);
        return g;
    }

    private EditText campo(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextColor(Prefs.FG);
        e.setHintTextColor(Prefs.DIM);
        e.setTextSize(Prefs.ts(18));
        e.setTypeface(Prefs.LIGHT);
        e.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF3A3A3A));
        return e;
    }

    private Switch interruttore(String testo, boolean on) {
        Switch sw = new Switch(this);
        sw.setText(testo);
        sw.setTextColor(Prefs.FG);
        sw.setTextSize(Prefs.ts(16));
        sw.setTypeface(Prefs.REGULAR);
        sw.setPadding(dp(4), dp(10), dp(4), dp(10));
        sw.setChecked(on);
        return sw;
    }

    private void nascondiTastiera(View v) {
        try {
            InputMethodManager im = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (im != null) im.hideSoftInputFromWindow(v.getWindowToken(), 0);
        } catch (Exception ignored) { }
    }

    static void apri(android.content.Context c) {
        c.startActivity(new Intent(c, ContiActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
}
