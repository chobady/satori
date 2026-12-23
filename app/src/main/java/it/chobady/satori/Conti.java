package it.chobady.satori;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * I conti alla rovescia salvati sul telefono (la logica è in {@link Conto}) e il loro cerchio:
 * l'emoji, i giorni che mancano e un anello sottile che si chiude man mano che il giorno si avvicina.
 */
final class Conti {

    private Conti() { }

    static final int MAX_BLOCCO = 4;
    private static final String CHIAVE = "conti";

    /** Tutti, in ordine (prima i prossimi). Quelli passati da più di 30 giorni spariscono da soli. */
    static List<Conto> tutti(Context c) {
        List<Conto> l = Conto.lista(Prefs.sp(c).getString(CHIAVE, ""));
        LocalDate oggi = LocalDate.now();
        boolean tolti = false;
        for (Iterator<Conto> it = l.iterator(); it.hasNext(); ) {
            Conto x = it.next();
            if (x.passato(oggi) && ChronoUnit.DAYS.between(x.data, oggi) > 30) { it.remove(); tolti = true; }
        }
        if (tolti) salva(c, l);
        Conto.ordina(l, oggi);
        return l;
    }

    /** Quelli da mostrare sulla schermata di blocco (non passati), al massimo quattro. */
    static List<Conto> sulBlocco(Context c) {
        List<Conto> out = new ArrayList<>();
        LocalDate oggi = LocalDate.now();
        for (Conto x : tutti(c)) {
            if (x.blocco && !x.passato(oggi)) out.add(x);
            if (out.size() == MAX_BLOCCO) break;
        }
        return out;
    }

    static void salva(Context c, List<Conto> l) { Prefs.sp(c).edit().putString(CHIAVE, Conto.testo(l)).apply(); }

    /** Aggiunge o sostituisce (stesso id). */
    static void metti(Context c, Conto x) {
        List<Conto> l = Conto.lista(Prefs.sp(c).getString(CHIAVE, ""));
        boolean fatto = false;
        for (int i = 0; i < l.size(); i++) if (l.get(i).id.equals(x.id)) { l.set(i, x); fatto = true; }
        if (!fatto) l.add(x);
        salva(c, l);
    }

    static void togli(Context c, String id) {
        List<Conto> l = Conto.lista(Prefs.sp(c).getString(CHIAVE, ""));
        for (Iterator<Conto> it = l.iterator(); it.hasNext(); ) if (it.next().id.equals(id)) it.remove();
        salva(c, l);
    }

    /** Quello che si chiama così, o il cui nome contiene (o è contenuto in) quello detto. */
    static Conto trova(Context c, String nome) {
        String n = Voce.norm(nome);
        if (n.isEmpty()) return null;
        List<Conto> l = tutti(c);
        for (Conto x : l) if (Voce.norm(x.nome).equals(n)) return x;
        for (Conto x : l) {
            String m = Voce.norm(x.nome);
            if (!m.isEmpty() && ((" " + m + " ").contains(" " + n + " ") || (" " + n + " ").contains(" " + m + " "))) return x;
        }
        // almeno una parola importante in comune ("londra" per "Viaggio a Londra")
        for (Conto x : l) {
            for (String w : Voce.norm(x.nome).split(" ")) {
                if (w.length() >= 4 && (" " + n + " ").contains(" " + w + " ")) return x;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ il cerchio

    /** L'emoji al centro, sotto il numero di giorni, intorno l'anello dell'attesa. */
    static final class Cerchio extends View {
        private Conto conto;
        boolean soloEmoji; // nell'elenco i giorni sono già a destra, grandi
        boolean vetro;     // sulla schermata di blocco: anello più sottile e chiaro, sopra il vetro
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        Cerchio(Context c, Conto conto) {
            super(c);
            this.conto = conto;
            setContentDescription(conto == null ? "" : conto.frase(LocalDate.now()));
        }

        private static void emoji(Paint p) { if (EmojiFont.typeface() != null) p.setTypeface(EmojiFont.typeface()); }

        void cambia(Conto x) { conto = x; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            if (conto == null) return;
            float s = Math.min(getWidth(), getHeight());
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float sp = vetro ? Math.max(2f, s * 0.085f) : Math.max(2f, s * 0.045f);
            LocalDate oggi = LocalDate.now();
            long g = conto.giorni(oggi);
            r.set(cx - s / 2 + sp, cy - s / 2 + sp, cx + s / 2 - sp, cy + s / 2 - sp);
            // il fondo dell'anello e, sopra, quanto dell'attesa è già passato
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(sp);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(vetro ? 0x40FFFFFF : 0xFF2C2C2C);
            c.drawOval(r, p);
            float a = g <= 0 ? 1f : conto.avanzamento(oggi);
            if (a > 0.005f) {
                p.setColor(g < 0 ? Prefs.DIM : Prefs.FG);
                c.drawArc(r, -90, 360 * a, false, p);
            }
            // emoji in alto, numero sotto
            p.setStyle(Paint.Style.FILL);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Prefs.LIGHT);
            p.setColor(Prefs.FG);
            if (soloEmoji) {
                p.setTextSize(s * (vetro ? 0.54f : 0.4f));
                Paint.FontMetrics fm = p.getFontMetrics();
                emoji(p);
                c.drawText(conto.emoji, cx, cy - (fm.ascent + fm.descent) / 2, p);
                return;
            }
            p.setTextSize(s * 0.27f);
            emoji(p);
            c.drawText(conto.emoji, cx, cy - s * 0.02f, p);
            p.setTypeface(Prefs.LIGHT);
            String num;
            float ts;
            if (g == 0) { num = "oggi"; ts = 0.2f; }
            else if (g < 0) { num = "−" + (-g); ts = 0.24f; }
            else { num = String.valueOf(g); ts = g >= 1000 ? 0.2f : 0.27f; }
            p.setTextSize(s * ts);
            p.setColor(g < 0 ? Prefs.DIM : Prefs.FG);
            c.drawText(num, cx, cy + s * 0.29f, p);
        }
    }
}
