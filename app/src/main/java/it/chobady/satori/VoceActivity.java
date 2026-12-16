package it.chobady.satori;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.AlarmClock;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.RecognitionListener;
import org.vosk.android.SpeechService;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Assistente vocale di Satori: ascolta (offline, col modello Vosk italiano) e fa quello che dici.
 * "chiama mamma", "scrivi a Marco che arrivo", "timer di 5 minuti", "sveglia alle 7 e mezza",
 * "apri Opifex", "pausa", "continua", "prossima".
 */
public class VoceActivity extends Base implements RecognitionListener {

    private static final int REQ_PERMESSI = 41;
    private static final long ASCOLTO_MS = 8000;
    private static final long ATTESA_CHIAMATA_MS = 2500;

    private final Handler main = new Handler(Looper.getMainLooper());
    private TextView stato, detto, azione;
    private LinearLayout scelte;
    private SpeechService ascolto;
    private String ultimoParziale = "";
    private boolean gestito;
    private Runnable chiamataInAttesa;
    private List<Contatto> contatti;

    /** Un contatto con i suoi numeri (il primo è quello preferito). */
    static final class Contatto {
        final String nome;
        final List<String> numeri = new ArrayList<>();
        boolean preferito;
        Contatto(String nome) { this.nome = nome; }
    }

    // ------------------------------------------------------------------ schermata

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Prefs.BG);
        scroll.setFillViewport(true);
        LinearLayout col = column();
        col.setGravity(Gravity.BOTTOM);
        col.setPadding(dp(26), dp(40), dp(26), dp(36));
        scroll.addView(col, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        stato = text("", 15, Prefs.DIM, Prefs.LIGHT);
        stato.setPadding(0, 0, 0, dp(10));
        stato.setOnClickListener(v -> riascolta());
        col.addView(stato);

        detto = text("", 30, Prefs.FG, Prefs.THIN);
        detto.setPadding(0, 0, 0, dp(14));
        detto.setOnClickListener(v -> riascolta());
        col.addView(detto);

        azione = text("", 18, Prefs.FG, Prefs.LIGHT);
        azione.setPadding(0, 0, 0, dp(14));
        col.addView(azione);

        scelte = new LinearLayout(this);
        scelte.setOrientation(LinearLayout.VERTICAL);
        col.addView(scelte);

        LinearLayout basso = new LinearLayout(this);
        basso.setOrientation(LinearLayout.HORIZONTAL);
        basso.setPadding(0, dp(18), 0, 0);
        TextView ancora = text("parla di nuovo", 15, Prefs.FG, Prefs.MEDIUM);
        ancora.setPadding(0, dp(8), dp(24), dp(8));
        ancora.setOnClickListener(v -> riascolta());
        basso.addView(ancora);
        TextView chiudi = text("chiudi", 15, Prefs.DIM, Prefs.MEDIUM);
        chiudi.setPadding(0, dp(8), 0, dp(8));
        chiudi.setOnClickListener(v -> finish());
        basso.addView(chiudi);
        col.addView(basso);

        setContentView(scroll);
        themeTree(scroll);
        if (Parla.attiva(this)) Parla.prepara(this);
        avvia();
    }

    private void avvia() {
        List<String> mancano = new ArrayList<>();
        for (String p : new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE}) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) mancano.add(p);
        }
        if (!mancano.isEmpty()) {
            stato.setText("Satori ha bisogno del microfono (e dei contatti per chiamare e scrivere)");
            requestPermissions(mancano.toArray(new String[0]), REQ_PERMESSI);
            return;
        }
        caricaContattiDopo();
        if (!VoceModel.pronto(this)) { proponiDownload(); return; }
        preparaEAscolta();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req != REQ_PERMESSI) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            stato.setText("Senza microfono non posso ascoltarti.");
            scelte.removeAllViews();
            scelte.addView(button("Apri i permessi di Satori", v -> {
                try {
                    startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + getPackageName())));
                } catch (Exception ignored) { }
            }));
            return;
        }
        avvia();
    }

    private void proponiDownload() {
        stato.setText("Prima volta: serve il modello per capire l'italiano");
        detto.setText("Circa " + VoceModel.MB_CIRCA + " MB, una volta sola. Poi funziona sempre senza internet.");
        detto.setTextSize(Prefs.sz(18));
        scelte.removeAllViews();
        scelte.addView(button("Scarica il modello vocale", v -> scaricaModello()));
    }

    private void scaricaModello() {
        scelte.removeAllViews();
        stato.setText("Scarico il modello vocale…");
        new Thread(() -> {
            try {
                VoceModel.scarica(this, pc -> main.post(() -> detto.setText(pc + "%")));
                main.post(() -> {
                    detto.setTextSize(Prefs.sz(30));
                    detto.setText("");
                    preparaEAscolta();
                });
            } catch (Exception e) {
                main.post(() -> {
                    stato.setText("Download non riuscito: " + e.getMessage());
                    scelte.removeAllViews();
                    scelte.addView(button("Riprova", v -> scaricaModello()));
                });
            }
        }, "voce-download").start();
    }

    private void preparaEAscolta() {
        stato.setText("un attimo…");
        new Thread(() -> {
            try {
                Model m = VoceModel.carica(this);
                main.post(() -> ascolta(m));
            } catch (Exception e) {
                main.post(() -> {
                    stato.setText("Il modello vocale non si carica. Lo riscarico?");
                    scelte.removeAllViews();
                    scelte.addView(button("Riscarica il modello", v -> { VoceModel.elimina(this); scaricaModello(); }));
                });
            }
        }, "voce-modello").start();
    }

    private void ascolta(Model m) {
        if (isFinishing()) return;
        fermaAscolto();
        Parla.zitto(); // il microfono non deve sentire la voce dell'assistente
        gestito = false;
        ultimoParziale = "";
        scelte.removeAllViews();
        azione.setText("");
        detto.setText("");
        try {
            Recognizer r = new Recognizer(m, 16000.0f);
            ascolto = new SpeechService(r, 16000.0f);
            ascolto.startListening(this, (int) ASCOLTO_MS);
            stato.setText("● ti ascolto…");
            stato.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
        } catch (Exception e) {
            stato.setText("Il microfono non risponde (" + e.getMessage() + ")");
        }
    }

    private void riascolta() {
        annullaChiamata();
        if (!VoceModel.pronto(this)) return;
        preparaEAscolta();
    }

    private void fermaAscolto() {
        if (ascolto != null) {
            try { ascolto.stop(); ascolto.shutdown(); } catch (Exception ignored) { }
            ascolto = null;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        fermaAscolto();
    }

    @Override
    protected void onDestroy() {
        annullaChiamata();
        fermaAscolto();
        super.onDestroy();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        // tasto delle cuffie premuto di nuovo: riascolta
        if (keyCode == KeyEvent.KEYCODE_HEADSETHOOK) { riascolta(); return true; }
        return super.onKeyDown(keyCode, event);
    }

    // ------------------------------------------------------------------ Vosk

    @Override public void onPartialResult(String json) {
        String t = campo(json, "partial");
        if (!t.isEmpty()) { ultimoParziale = t; detto.setText(t); }
    }

    @Override public void onResult(String json) {
        String t = campo(json, "text");
        if (!t.isEmpty()) fine(t);
    }

    @Override public void onFinalResult(String json) {
        String t = campo(json, "text");
        if (!t.isEmpty()) fine(t);
    }

    @Override public void onError(Exception e) {
        stato.setText("Errore del microfono: " + e.getMessage());
    }

    @Override public void onTimeout() {
        if (!ultimoParziale.isEmpty()) { fine(ultimoParziale); return; }
        fermaAscolto();
        stato.setText("Non ho sentito niente. Tocca qui per riprovare.");
        mostraEsempi();
    }

    private static String campo(String json, String k) {
        try { return new JSONObject(json).optString(k, "").trim(); } catch (Exception e) { return ""; }
    }

    private void fine(String frase) {
        if (gestito) return;
        gestito = true;
        fermaAscolto();
        detto.setText("«" + frase + "»");
        stato.setText("");
        esegui(Voce.capisci(frase));
    }

    // ------------------------------------------------------------------ azioni

    private void esegui(Voce.Comando c) {
        switch (c.tipo) {
            case CHIAMA: chiama(c); break;
            case MESSAGGIO: messaggio(c); break;
            case TIMER: timer(c.secondi); break;
            case SVEGLIA: sveglia(c.ora, c.minuti); break;
            case APRI: apri(c.chi); break;
            case PLAY: case PAUSA: case AVANTI: case INDIETRO: musica(c.tipo); break;
            case VOLUME_SU: volume(true); break;
            case VOLUME_GIU: volume(false); break;
            case ORA: di("Sono le " + new java.text.SimpleDateFormat("H:mm", Locale.ITALIAN).format(new java.util.Date()) + "."); avvisaVoce(); break;
            case DATA: di("Oggi è " + new java.text.SimpleDateFormat("EEEE d MMMM", Locale.ITALIAN).format(new java.util.Date()) + "."); avvisaVoce(); break;
            case METEO: meteo(c.giorno); break;
            case IMPEGNI: impegni(c.giorno); break;
            default:
                di("Non ho capito.");
                mostraEsempi();
        }
    }

    /** Mostra la risposta e la dice a voce. */
    private void di(String s) {
        azione.setText(s);
        Parla.di(this, s);
    }

    private void mostraEsempi() {
        scelte.removeAllViews();
        TextView ex = text("Prova con: «chiama mamma» · «scrivi a Marco che arrivo» · «timer di 5 minuti» · "
                + "«sveglia alle 7 e mezza» · «apri Opifex» · «pausa» · «continua» · «prossima»", 14, Prefs.DIM, Prefs.LIGHT);
        scelte.addView(ex);
    }

    /** Se manca un motore vocale, lo dico (una volta per apertura) sotto la risposta. */
    private void avvisaVoce() {
        if (!Parla.attiva(this) || !Parla.manca()) return;
        scelte.removeAllViews();
        scelte.addView(text("Per sentirmi parlare installa una voce italiana (per esempio RHVoice o SherpaTTS) "
                + "e sceglila in Impostazioni › Sistema › Lingue › Output sintesi vocale.", 13, Prefs.DIM, Prefs.LIGHT));
        scelte.addView(button("Apri le impostazioni della voce", v -> {
            try { startActivity(new Intent("com.android.settings.TTS_SETTINGS")); }
            catch (Exception e) { try { startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)); } catch (Exception ignored) { } }
        }));
    }

    // --- domande ---

    private void meteo(int giorno) {
        if (!Glance.weatherOn(this)) { di("Non so dove sei: imposta la città del meteo nelle Impostazioni di Satori."); return; }
        if (Glance.weatherStale(this)) {
            azione.setText("controllo il meteo…");
            new Thread(() -> {
                try { Glance.refreshWeather(this); } catch (Exception ignored) { }
                main.post(() -> rispondiMeteo(giorno));
            }, "voce-meteo").start();
        } else {
            rispondiMeteo(giorno);
        }
    }

    private void rispondiMeteo(int giorno) {
        if (isFinishing()) return;
        String m = Glance.meteoParlato(this, giorno);
        di(m != null ? m : "Non ho il meteo, prova tra poco.");
        avvisaVoce();
    }

    private void impegni(int giorno) {
        List<String> tutti = Glance.nextEvents(this, 30);
        String chiave = giorno == 0 ? "oggi" : giorno == 1 ? "domani" : null;
        List<String> scelti = new ArrayList<>();
        for (String e : tutti) if (chiave == null || e.startsWith(chiave)) scelti.add(e);
        if (scelti.isEmpty()) {
            String prossimo = tutti.isEmpty() ? null : tutti.get(0);
            di((giorno == 0 ? "Oggi" : "Domani") + " non hai impegni." + (prossimo != null ? " Il prossimo: " + prossimo + "." : ""));
        } else {
            StringBuilder b = new StringBuilder();
            b.append(scelti.size() == 1 ? "Hai un impegno: " : "Hai " + scelti.size() + " impegni: ");
            for (int i = 0; i < Math.min(5, scelti.size()); i++) {
                String e = scelti.get(i);
                if (chiave != null && e.startsWith(chiave)) e = e.substring(chiave.length()).trim();
                b.append(i == 0 ? "" : "; ").append(e);
            }
            di(b.append(".").toString());
        }
        avvisaVoce();
    }

    // --- chiamate ---

    private void chiama(Voce.Comando c) {
        List<Contatto> trovati = cerca(c.chi);
        if (trovati.isEmpty()) { di("Non trovo «" + c.chi + "» nei contatti."); return; }
        if (trovati.size() == 1) { scegliNumero(trovati.get(0), this::chiamaTra); return; }
        di("Chi chiamo?");
        scelte.removeAllViews();
        for (Contatto k : trovati) scelte.addView(button(k.nome, v -> scegliNumero(k, this::chiamaTra)));
    }

    interface ConNumero { void fai(Contatto k, String numero); }

    private void scegliNumero(Contatto k, ConNumero poi) {
        scelte.removeAllViews();
        if (k.numeri.size() <= 1) { poi.fai(k, k.numeri.isEmpty() ? "" : k.numeri.get(0)); return; }
        di(k.nome + ": quale numero?");
        for (String n : k.numeri) scelte.addView(button(n, v -> poi.fai(k, n)));
    }

    /** Chiama dopo un attimo, così se ho capito male fai in tempo ad annullare. */
    private void chiamaTra(Contatto k, String numero) {
        scelte.removeAllViews();
        di("Chiamo " + k.nome + "…");
        scelte.addView(button("annulla", v -> { annullaChiamata(); di("Chiamata annullata."); scelte.removeAllViews(); }));
        scelte.addView(button("chiama subito", v -> { annullaChiamata(); telefona(numero); }));
        chiamataInAttesa = () -> { chiamataInAttesa = null; telefona(numero); };
        main.postDelayed(chiamataInAttesa, ATTESA_CHIAMATA_MS);
    }

    private void annullaChiamata() {
        if (chiamataInAttesa != null) { main.removeCallbacks(chiamataInAttesa); chiamataInAttesa = null; }
    }

    private void telefona(String numero) {
        boolean diretto = checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED;
        try {
            startActivity(new Intent(diretto ? Intent.ACTION_CALL : Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(numero)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            finish();
        } catch (Exception e) {
            di("Non riesco a chiamare.");
        }
    }

    // --- messaggi ---

    private void messaggio(Voce.Comando c) {
        String chi = c.chi, testo = c.testo;
        List<Contatto> trovati;
        if (chi == null) {
            // "scrivi a marco arrivo subito": provo a separare il nome dal testo
            String[] w = c.resto.split(" ");
            int bestK = 0, bestScore = 0;
            for (int k = Math.min(4, w.length - 1); k >= 1; k--) {
                String nome = String.join(" ", java.util.Arrays.copyOfRange(w, 0, k));
                int s = miglior(nome);
                if (s > bestScore + 3) { bestScore = s; bestK = k; }
            }
            if (bestK == 0 || bestScore < 75) {
                di("A chi lo mando? Dimmi «scrivi a … che …».");
                return;
            }
            chi = String.join(" ", java.util.Arrays.copyOfRange(w, 0, bestK));
            testo = String.join(" ", java.util.Arrays.copyOfRange(w, bestK, w.length));
        }
        trovati = cerca(chi);
        if (trovati.isEmpty()) { di("Non trovo «" + chi + "» nei contatti."); return; }
        final String msg = Voce.maiuscola(testo);
        final String canale = c.canale;
        if (trovati.size() == 1) { scegliNumero(trovati.get(0), (k, n) -> invia(k, n, msg, canale)); return; }
        di("A chi scrivo?");
        scelte.removeAllViews();
        for (Contatto k : trovati) scelte.addView(button(k.nome, v -> scegliNumero(k, (kk, n) -> invia(kk, n, msg, canale))));
    }

    private void invia(Contatto k, String numero, String testo, String canale) {
        boolean wa = Prefs.launchable(this, Prefs.WHATSAPP) || Prefs.launchable(this, Prefs.WHATSAPP_BIZ);
        if (Voce.SMS.equals(canale) || !wa) { sms(numero, testo); return; }
        if (Voce.WA.equals(canale)) { whatsapp(numero, testo); return; }
        scelte.removeAllViews();
        di("A " + k.nome + ": «" + testo + "»");
        scelte.addView(button("WhatsApp", v -> whatsapp(numero, testo)));
        scelte.addView(button("SMS", v -> sms(numero, testo)));
    }

    private void whatsapp(String numero, String testo) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=" + Voce.waNumber(numero)
                + "&text=" + Uri.encode(testo)));
        if (Prefs.launchable(this, Prefs.WHATSAPP)) i.setPackage(Prefs.WHATSAPP);
        else if (Prefs.launchable(this, Prefs.WHATSAPP_BIZ)) i.setPackage(Prefs.WHATSAPP_BIZ);
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish(); }
        catch (Exception e) { di("WhatsApp non trovato."); }
    }

    private void sms(String numero, String testo) {
        Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(numero))).putExtra("sms_body", testo);
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish(); }
        catch (Exception e) { di("Nessuna app per gli SMS."); }
    }

    // --- contatti ---

    private void caricaContattiDopo() {
        if (contatti != null) return;
        new Thread(() -> {
            List<Contatto> l = leggiContatti(this);
            main.post(() -> contatti = l);
        }, "voce-contatti").start();
    }

    private List<Contatto> tutti() {
        if (contatti == null) contatti = leggiContatti(this);
        return contatti;
    }

    static List<Contatto> leggiContatti(Context c) {
        Map<String, Contatto> byId = new LinkedHashMap<>();
        if (c.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return new ArrayList<>();
        String[] cols = {Phone.CONTACT_ID, Phone.DISPLAY_NAME, Phone.NUMBER, Phone.TYPE, Phone.IS_SUPER_PRIMARY, Phone.STARRED};
        try (Cursor cur = c.getContentResolver().query(Phone.CONTENT_URI, cols, null, null, null)) {
            if (cur == null) return new ArrayList<>();
            while (cur.moveToNext()) {
                String id = cur.getString(0), nome = cur.getString(1), num = cur.getString(2);
                if (nome == null || num == null) continue;
                Contatto k = byId.get(id);
                if (k == null) { k = new Contatto(nome); byId.put(id, k); }
                k.preferito |= cur.getInt(5) == 1;
                // stesso numero scritto in due modi (+39 347… e 347…): lo tengo una volta sola
                boolean dup = false;
                for (String x : k.numeri) if (coda(x).equals(coda(num))) dup = true;
                if (dup) continue;
                boolean primo = cur.getInt(4) == 1 || cur.getInt(3) == Phone.TYPE_MOBILE;
                if (primo) k.numeri.add(0, num); else k.numeri.add(num);
            }
        } catch (Exception ignored) { }
        return new ArrayList<>(byId.values());
    }

    private static String coda(String n) {
        String d = n.replaceAll("[^0-9]", "");
        return d.length() > 8 ? d.substring(d.length() - 8) : d;
    }

    private int miglior(String detto) {
        int best = 0;
        for (Contatto k : tutti()) best = Math.max(best, Voce.somiglianza(detto, k.nome));
        return best;
    }

    /** Contatti che somigliano a quello che hai detto: uno solo se è chiaro, altrimenti i migliori. */
    private List<Contatto> cerca(String detto) {
        List<int[]> punti = new ArrayList<>();
        List<Contatto> l = tutti();
        for (int i = 0; i < l.size(); i++) {
            int s = Voce.somiglianza(detto, l.get(i).nome);
            if (s >= 70) punti.add(new int[]{s + (l.get(i).preferito ? 2 : 0), i});
        }
        Collections.sort(punti, (a, b) -> b[0] - a[0]);
        List<Contatto> out = new ArrayList<>();
        if (punti.isEmpty()) return out;
        int top = punti.get(0)[0];
        boolean chiaro = punti.size() == 1 || top - punti.get(1)[0] >= 8;
        if (chiaro && top >= 85) { out.add(l.get(punti.get(0)[1])); return out; }
        for (int[] p : punti) {
            if (out.size() >= 5 || p[0] < top - 20) break;
            out.add(l.get(p[1]));
        }
        return out;
    }

    // --- timer e sveglia ---

    private void timer(int secondi) {
        Intent i = new Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, secondi)
                .putExtra(AlarmClock.EXTRA_MESSAGE, "Satori")
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
            di("Timer di " + durataTesto(secondi) + " avviato.");
            chiudiTra(1600);
        } catch (Exception e) {
            di("Non trovo un'app orologio per il timer.");
        }
    }

    static String durataTesto(int s) {
        int h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        StringBuilder b = new StringBuilder();
        if (h > 0) b.append(h).append(h == 1 ? " ora" : " ore");
        if (m > 0) { if (b.length() > 0) b.append(" e "); b.append(m).append(m == 1 ? " minuto" : " minuti"); }
        if (sec > 0) { if (b.length() > 0) b.append(" e "); b.append(sec).append(sec == 1 ? " secondo" : " secondi"); }
        return b.toString();
    }

    private void sveglia(int ora, int minuti) {
        Intent i = new Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, ora)
                .putExtra(AlarmClock.EXTRA_MINUTES, minuti)
                .putExtra(AlarmClock.EXTRA_MESSAGE, "Satori")
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
            di(String.format(Locale.ITALIAN, "Sveglia alle %d:%02d.", ora, minuti));
            chiudiTra(1600);
        } catch (Exception e) {
            di("Non trovo un'app orologio per la sveglia.");
        }
    }

    // --- app ---

    private void apri(String nome) {
        PackageManager pm = getPackageManager();
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = pm.queryIntentActivities(q, 0);
        List<Object[]> punti = new ArrayList<>();
        for (ResolveInfo ri : apps) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            String label = String.valueOf(ri.loadLabel(pm));
            int s = Voce.somiglianza(nome, label);
            if (s >= 70) punti.add(new Object[]{s, pkg, label});
        }
        Collections.sort(punti, (a, b) -> (Integer) b[0] - (Integer) a[0]);
        if (punti.isEmpty()) { di("Non trovo l'app «" + nome + "»."); return; }
        int top = (Integer) punti.get(0)[0];
        if (punti.size() == 1 || top - (Integer) punti.get(1)[0] >= 8) {
            lancia((String) punti.get(0)[1]);
            return;
        }
        di("Quale app?");
        scelte.removeAllViews();
        for (int i = 0; i < Math.min(4, punti.size()); i++) {
            final String pkg = (String) punti.get(i)[1];
            scelte.addView(button((String) punti.get(i)[2], v -> lancia(pkg)));
        }
    }

    private void lancia(String pkg) {
        if (Prefs.iperzen(this)) { di("IPERZEN attivo."); return; }
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) { di("Non riesco ad aprirla."); return; }
        startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }

    // --- musica ---

    private void musica(Voce.Tipo t) {
        android.media.session.MediaController mc = Music.current(this);
        String fatto;
        switch (t) {
            case PAUSA: fatto = "In pausa."; break;
            case PLAY: fatto = "Riprendo la musica."; break;
            case AVANTI: fatto = "Prossima."; break;
            default: fatto = "Precedente."; break;
        }
        if (mc != null) {
            boolean suona = Music.isPlaying(mc);
            String pkg = mc.getPackageName();
            switch (t) {
                case PAUSA: if (suona) Music.command(this, pkg, Music.TOGGLE); break;
                case PLAY: if (!suona) Music.command(this, pkg, Music.TOGGLE); break;
                case AVANTI: Music.command(this, pkg, Music.NEXT); break;
                default: Music.command(this, pkg, Music.PREV);
            }
        } else {
            // nessun lettore attivo visibile: il tasto multimediale "di sistema" riprende l'ultima app usata
            int code;
            switch (t) {
                case PAUSA: code = KeyEvent.KEYCODE_MEDIA_PAUSE; break;
                case PLAY: code = KeyEvent.KEYCODE_MEDIA_PLAY; break;
                case AVANTI: code = KeyEvent.KEYCODE_MEDIA_NEXT; break;
                default: code = KeyEvent.KEYCODE_MEDIA_PREVIOUS;
            }
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null) {
                am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
                am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
            }
        }
        di(fatto);
        chiudiTra(900);
    }

    private void volume(boolean su) {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (am != null) {
            for (int i = 0; i < 2; i++) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, su ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER,
                        i == 1 ? AudioManager.FLAG_SHOW_UI : 0);
            }
        }
        di(su ? "Volume su." : "Volume giù.");
        chiudiTra(900);
    }

    private void chiudiTra(long ms) {
        main.postDelayed(() -> { if (!isFinishing()) finish(); }, ms);
    }
}
