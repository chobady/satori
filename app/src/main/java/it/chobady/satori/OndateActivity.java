package it.chobady.satori;

import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Notifiche a ondate: a che ora arrivano, e chi passa sempre. */
public class OndateActivity extends Base {

    private static final int REQ_CONTATTO = 31;
    private ScrollView scroll;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(Prefs.BG);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        disegna();
    }

    private void disegna() {
        int y = scroll.getScrollY();
        LinearLayout col = column();
        col.addView(text("Notifiche a ondate", 30, Prefs.FG, Prefs.THIN));
        TextView sotto = text("Le notifiche aspettano in silenzio e arrivano tutte insieme, negli orari che scegli tu.", 14, Prefs.DIM, Prefs.LIGHT);
        sotto.setPadding(0, dp(6), 0, dp(12));
        col.addView(sotto);

        Switch sw = new Switch(this);
        sw.setText("Accese");
        sw.setTextColor(Prefs.FG);
        sw.setTextSize(18);
        sw.setTypeface(Prefs.REGULAR);
        sw.setPadding(0, dp(8), 0, dp(8));
        sw.setChecked(Ondate.accese(this));
        sw.setOnCheckedChangeListener((v, on) -> {
            if (on && !Prefs.listenerEnabled(this)) { v.setChecked(false); toast("Prima dai a Satori l'accesso alle notifiche"); return; }
            Ondate.setAccese(this, on);
            disegna();
        });
        col.addView(sw);
        if (Ondate.accese(this) && !Ondate.puoRegole(this)) {
            col.addView(button("Permetti a Satori di regolare «Non disturbare»  ›", v -> {
                try { startActivity(new Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)); } catch (Exception ignored) { }
            }));
            nota(col, "Senza, il silenzio usa le regole che hai già in Android: controlla che lì le chiamate siano permesse.");
        }

        // --- orari ---
        gruppo(col, "arrivano in questi orari");
        List<int[]> l = Ondate.blocchi(this);
        for (int i = 0; i < l.size(); i++) {
            final int n = i;
            int[] x = l.get(i);
            col.addView(riga(OndateOre.ora(x[0]) + " – " + OndateOre.ora(x[1]), 22, x[1] < x[0] ? "fino al giorno dopo" : "",
                    v -> chiediBlocco(n), v -> { l.remove(n); Ondate.setBlocchi(this, l); disegna(); }));
        }
        if (l.isEmpty()) nota(col, "Nessun orario: finché non ne aggiungi uno, le notifiche arrivano normalmente.");
        col.addView(aggiungi("Aggiungi un orario", v -> chiediBlocco(-1)));
        nota(col, "Durante il blocco le notifiche arrivano e suonano come sempre. Quando finisce, le nuove aspettano il blocco dopo.");

        // --- chi ---
        gruppo(col, "persone che passano sempre");
        elenco(col, Ondate.persone(this), x -> { Set<String> s = Ondate.persone(this); s.remove(x); Ondate.setPersone(this, s); });
        col.addView(aggiungi("Aggiungi dalla rubrica", v -> {
            try { startActivityForResult(new Intent(Intent.ACTION_PICK, ContactsContract.Contacts.CONTENT_URI), REQ_CONTATTO); }
            catch (Exception e) { toast("Non trovo l'app dei contatti"); }
        }));
        nota(col, "Vale per i messaggi diretti in qualsiasi app, se il nome è lo stesso della rubrica. Se scrivono in un gruppo, aspettano col gruppo.");

        gruppo(col, "gruppi che passano sempre");
        elenco(col, Ondate.gruppi(this), x -> { Set<String> s = Ondate.gruppi(this); s.remove(x); Ondate.setGruppi(this, s); });
        col.addView(aggiungi("Aggiungi un gruppo", v -> scegliGruppi()));

        // --- app ---
        gruppo(col, "app che passano sempre");
        Map<String, String> nomi = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String p : Ondate.app(this)) if (Prefs.launchable(this, p)) nomi.put(Prefs.label(this, p), p);
        elenco(col, nomi.keySet(), x -> { Set<String> s = Ondate.app(this); s.remove(nomi.get(x)); Ondate.setApp(this, s); });
        col.addView(aggiungi("Scegli le app", v -> scegliApp()));

        // --- chiamate ---
        gruppo(col, "chiamate");
        boolean solo = Ondate.chiamate(this) == Ondate.CONTATTI;
        col.addView(button("Suonano: " + (solo ? "solo chi è in rubrica" : "tutte") + "  ⇄", v -> {
            Ondate.setChiamate(this, solo ? Ondate.TUTTI : Ondate.CONTATTI);
            disegna();
        }));
        nota(col, "Chi richiama entro 15 minuti suona sempre. Sveglie, musica e appuntamenti non vengono mai zittiti.");

        nota(col, "Le notifiche in attesa non si perdono: restano nella tendina di Android, e in home tocchi «in attesa» per vederle prima.");
        scroll.removeAllViews();
        scroll.addView(col);
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    // ------------------------------------------------------------------ scelte

    private void chiediBlocco(int n) {
        List<int[]> l = Ondate.blocchi(this);
        int[] x = n >= 0 && n < l.size() ? l.get(n) : new int[]{13 * 60, 13 * 60 + 30};
        ora("Dalle", x[0], a -> ora("Alle", n >= 0 ? x[1] : (a + 30) % 1440, b -> {
            if (a == b) { toast("Inizio e fine sono uguali"); return; }
            List<int[]> m = Ondate.blocchi(this);
            if (n >= 0 && n < m.size()) m.set(n, new int[]{a, b}); else m.add(new int[]{a, b});
            Ondate.setBlocchi(this, m);
            disegna();
        }));
    }

    private void ora(String titolo, int min, java.util.function.IntConsumer poi) {
        TimePickerDialog t = new TimePickerDialog(this, android.R.style.Theme_Material_Dialog_Alert,
                (p, h, m) -> poi.accept(h * 60 + m), min / 60, min % 60, true);
        t.setTitle(titolo);
        t.show();
    }

    private void scegliGruppi() {
        List<String> visti = new ArrayList<>(Ondate.gruppiVisti(this));
        Set<String> scelti = Ondate.gruppi(this);
        for (String g : scelti) if (!visti.contains(g)) visti.add(g);
        if (visti.isEmpty()) { toast("Non ho ancora visto gruppi: compaiono qui dopo il primo messaggio"); return; }
        spunte("Gruppi", visti, visti, scelti, s -> Ondate.setGruppi(this, s));
    }

    private void scegliApp() {
        Map<String, String> m = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (ResolveInfo r : getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            String p = r.activityInfo.packageName;
            if (!p.equals(getPackageName())) m.put(r.loadLabel(getPackageManager()).toString() + (m.containsValue(p) ? " " : ""), p);
        }
        // Satori non mostra comunque le app senza AVVISI, ma qui decidi anche se possono suonare
        spunte("App che passano sempre", new ArrayList<>(m.keySet()), new ArrayList<>(m.values()), Ondate.app(this), s -> Ondate.setApp(this, s));
    }

    private void spunte(String titolo, List<String> nomi, List<String> chiavi, Set<String> scelti, java.util.function.Consumer<Set<String>> poi) {
        boolean[] on = new boolean[nomi.size()];
        for (int i = 0; i < on.length; i++) on[i] = scelti.contains(chiavi.get(i));
        Integrations.dialog(this).setTitle(titolo)
                .setMultiChoiceItems(nomi.toArray(new String[0]), on, (d, i, v) -> on[i] = v)
                .setPositiveButton("Fatto", (d, w) -> {
                    for (int i = 0; i < on.length; i++) if (on[i]) scelti.add(chiavi.get(i)); else scelti.remove(chiavi.get(i));
                    poi.accept(scelti);
                    NotifService.avvisa();
                    disegna();
                })
                .setNegativeButton("Annulla", null).show();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_CONTATTO || res != RESULT_OK || data == null || data.getData() == null) return;
        String nome = null;
        try (Cursor k = getContentResolver().query(data.getData(), new String[]{ContactsContract.Contacts.DISPLAY_NAME}, null, null, null)) {
            if (k != null && k.moveToFirst()) nome = k.getString(0);
        } catch (Exception ignored) { }
        if (nome == null || nome.trim().isEmpty()) { toast("Non riesco a leggere questo contatto"); return; }
        Set<String> s = Ondate.persone(this);
        s.add(nome.trim());
        Ondate.setPersone(this, s);
        NotifService.avvisa();
        disegna();
    }

    // ------------------------------------------------------------------ mattoncini

    private void gruppo(LinearLayout col, String t) {
        TextView v = text(t.toUpperCase(java.util.Locale.ITALIAN), 11, Prefs.DIM, Prefs.MEDIUM);
        v.setLetterSpacing(0.14f);
        v.setPadding(0, dp(26), 0, dp(8));
        col.addView(v);
    }

    private void nota(LinearLayout col, String t) {
        TextView v = text(t, 13, Prefs.DIM, Prefs.LIGHT);
        v.setPadding(0, dp(6), 0, dp(4));
        col.addView(v);
    }

    private void elenco(LinearLayout col, Collection<String> nomi, java.util.function.Consumer<String> togli) {
        for (String x : nomi) col.addView(riga(x, 18, "", null, v -> { togli.accept(x); NotifService.avvisa(); disegna(); }));
    }

    private View riga(String t, float sp, String sotto, View.OnClickListener tocco, View.OnClickListener togli) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView a = text(t, sp, Prefs.FG, Prefs.REGULAR);
        a.setPadding(0, dp(10), 0, dp(10));
        r.addView(a);
        TextView b = text(sotto, 13, Prefs.DIM, Prefs.LIGHT);
        b.setPadding(dp(10), 0, 0, 0);
        r.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView x = text("✕", 16, Prefs.DIM, Prefs.LIGHT);
        x.setPadding(dp(16), dp(10), dp(4), dp(10));
        x.setContentDescription("Togli " + t);
        x.setOnClickListener(togli);
        r.addView(x);
        if (tocco != null) r.setOnClickListener(tocco);
        return r;
    }

    private View aggiungi(String t, View.OnClickListener l) { return button("+  " + t, l); }
}
