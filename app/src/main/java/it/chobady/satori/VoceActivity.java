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
public class VoceActivity extends Base implements Ascolto.Ascoltatore {

    private static final int REQ_PERMESSI = 41;
    private static final long ASCOLTO_MS = 8000;
    private static final long ATTESA_CHIAMATA_MS = 2500;

    private final Handler main = new Handler(Looper.getMainLooper());
    private TextView stato, detto, azione;
    private LinearLayout scelte;
    private Ascolto ascolto;
    private AscoltoParakeet ascoltoP;

    /** Domanda in sospeso: la prossima frase può essere la risposta («sì», «il secondo», «SMS»…). */
    private static final class Domanda {
        String testo;
        String[] opzioni = new String[0];
        Runnable[] azioni = new Runnable[0];
        Runnable si, no;
        /** Risposta libera (quiz): riceve la frase com'è. */
        java.util.function.Consumer<String> libera;
        int tentativi;
    }
    private Domanda domanda;
    /** Riascolto per una risposta: non cancello domanda e pulsanti sullo schermo. */
    private boolean mantieni;
    /** Ultimo comando, per i seguiti («e domani?», «e in sterline?»): vale due minuti. */
    private static Voce.Comando ultimo;
    private static long ultimoAlle;
    private TextView inglese;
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
        // se lo scaricamento dell'IA è finito, sistema il file (l'IA si carica solo quando serve,
        // così non rallenta il riconoscimento della voce)
        new Thread(() -> Cervello.avanzamento(getApplicationContext()), "ai-controlla").start();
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

        // l'inglese si aggiunge con un tocco (secondo modello, circa 40 MB)
        inglese = text("", 13, Prefs.DIM, Prefs.LIGHT);
        inglese.setPadding(0, dp(10), 0, 0);
        inglese.setOnClickListener(v -> scaricaInglese());
        col.addView(inglese);
        aggiornaInglese();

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
        if (!mancano.isEmpty() && bloccato()) {
            stato.setText("Prima volta: sblocca il telefono e aprimi, devo chiederti i permessi.");
            return;
        }
        if (!mancano.isEmpty()) {
            stato.setText("Satori ha bisogno del microfono (e dei contatti per chiamare e scrivere)");
            requestPermissions(mancano.toArray(new String[0]), REQ_PERMESSI);
            return;
        }
        caricaContattiDopo();
        // Whisper non c'è più (troppo lento): libero i suoi 190 MB se erano rimasti
        new java.io.File(getFilesDir(), "whisper-small-q5_1.bin").delete();
        new java.io.File(getFilesDir(), "whisper.part").delete();
        if (Parakeet.usa(this)) { preparaParakeet(); return; }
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
        boolean en = VoceModel.inglese(this);
        int mb = VoceModel.mb(VoceModel.IT) + (en ? VoceModel.mb(VoceModel.EN) : 0);
        stato.setText("Prima volta: servono i modelli per capire la voce");
        detto.setText((en ? "Italiano e inglese" : "Italiano") + ", circa " + mb + " MB, una volta sola. Poi funziona sempre senza internet.");
        detto.setTextSize(Prefs.sz(18));
        scelte.removeAllViews();
        scelte.addView(button("Scarica i modelli vocali", v -> scaricaModello()));
    }

    private void scaricaModello() {
        scelte.removeAllViews();
        final boolean en = VoceModel.inglese(this);
        new Thread(() -> {
            try {
                if (!VoceModel.pronto(this, VoceModel.IT)) {
                    main.post(() -> stato.setText("Scarico l'italiano…"));
                    VoceModel.scarica(this, VoceModel.IT, pc -> main.post(() -> detto.setText(pc + "%")));
                }
                if (en && !VoceModel.pronto(this, VoceModel.EN)) {
                    main.post(() -> stato.setText("Scarico l'inglese…"));
                    VoceModel.scarica(this, VoceModel.EN, pc -> main.post(() -> detto.setText(pc + "%")));
                }
                main.post(() -> {
                    detto.setTextSize(Prefs.sz(30));
                    detto.setText("");
                    aggiornaInglese();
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

    private boolean scaricandoInglese;

    private void aggiornaInglese() {
        if (inglese == null) return;
        boolean serve = VoceModel.inglese(this) && VoceModel.pronto(this, VoceModel.IT) && !VoceModel.pronto(this, VoceModel.EN);
        inglese.setVisibility(serve ? View.VISIBLE : View.GONE);
        if (serve && !scaricandoInglese) inglese.setText("+ capisci anche l'inglese (" + VoceModel.mb(VoceModel.EN) + " MB)");
    }

    private void scaricaInglese() {
        if (scaricandoInglese) return;
        scaricandoInglese = true;
        inglese.setText("scarico l'inglese… 0%");
        new Thread(() -> {
            try {
                VoceModel.scarica(this, VoceModel.EN, pc -> main.post(() -> inglese.setText("scarico l'inglese… " + pc + "%")));
                main.post(() -> {
                    scaricandoInglese = false;
                    inglese.setText("inglese pronto: dalla prossima frase ti capisco in tutte e due le lingue");
                    main.postDelayed(this::aggiornaInglese, 2500);
                });
            } catch (Exception e) {
                main.post(() -> {
                    scaricandoInglese = false;
                    inglese.setText("inglese non scaricato (" + e.getMessage() + "): tocca per riprovare");
                });
            }
        }, "voce-download-en").start();
    }

    private void preparaEAscolta() {
        if (Parakeet.usa(this) && !parakeetGuasto) { preparaParakeet(); return; }
        stato.setText("un attimo…");
        new Thread(() -> {
            try {
                Model it = VoceModel.carica(this, VoceModel.IT);
                Model en = null;
                if (VoceModel.inglese(this) && VoceModel.pronto(this, VoceModel.EN)) {
                    try { en = VoceModel.carica(this, VoceModel.EN); } catch (Exception ignored) { } // senza inglese si va avanti lo stesso
                }
                final Model enF = en;
                main.post(() -> ascolta(it, enF));
            } catch (Exception e) {
                main.post(() -> {
                    stato.setText("Il modello vocale non si carica. Lo riscarico?");
                    scelte.removeAllViews();
                    scelte.addView(button("Riscarica il modello", v -> { VoceModel.elimina(this); scaricaModello(); }));
                });
            }
        }, "voce-modello").start();
    }

    private void ascolta(Model it, Model en) {
        if (isFinishing()) return;
        fermaAscolto();
        Parla.zitto(); // il microfono non deve sentire la voce dell'assistente
        gestito = false;
        ultimoParziale = "";
        if (!mantieni) { scelte.removeAllViews(); azione.setText(""); detto.setText(""); domanda = null; }
        mantieni = false;
        turnoAI++;
        try {
            Recognizer ri = new Recognizer(it, Ascolto.HZ);
            ri.setWords(true);
            Recognizer re = null;
            if (en != null && domanda == null) { re = new Recognizer(en, Ascolto.HZ); re.setWords(true); } // risposte: solo italiano
            ascolto = new Ascolto(ri, re, main, this, ASCOLTO_MS);
            // un piccolo bip per dire "ti ascolto"; il microfono parte subito dopo, così non lo sente
            final Ascolto a = ascolto;
            bip();
            main.postDelayed(() -> { if (ascolto == a) a.avvia(); }, 230);
            stato.setText(en != null ? "● ti ascolto…  (it · en)" : "● ti ascolto…");
            stato.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
        } catch (Exception e) {
            stato.setText("Il microfono non risponde (" + e.getMessage() + ")");
        }
    }

    // ------------------------------------------------------------------ Parakeet

    private boolean parakeetGuasto; // non si è caricato: per questa volta, Vosk

    private void preparaParakeet() {
        stato.setText("un attimo…");
        new Thread(() -> {
            boolean ok = Parakeet.carica(this);
            main.post(() -> {
                if (isFinishing()) return;
                if (ok) { ascoltaParakeet(); return; }
                parakeetGuasto = true;
                if (VoceModel.pronto(this)) preparaEAscolta();
                else {
                    stato.setText("Parakeet non si carica. Lo riscarichi da Impostazioni › Assistente vocale.");
                    scelte.removeAllViews();
                }
            });
        }, "voce-parakeet-carica").start();
    }

    private void ascoltaParakeet() {
        if (isFinishing()) return;
        fermaAscolto();
        Parla.zitto(); // il microfono non deve sentire la voce dell'assistente
        gestito = false;
        ultimoParziale = "";
        if (!mantieni) { scelte.removeAllViews(); azione.setText(""); detto.setText(""); domanda = null; }
        mantieni = false;
        turnoAI++;
        final AscoltoParakeet ap = new AscoltoParakeet(main, new AscoltoParakeet.Ascoltatore() {
            @Override public void livello(float x) {
                if (ascoltoP == null) return;
                stato.setAlpha(0.45f + 0.55f * x);
                stato.setText(x > 0.15f ? "● ti ascolto…" : "○ ti ascolto…");
            }
            @Override public void staCapendo() { stato.setAlpha(1f); stato.setText("sto capendo…"); }
            @Override public void fine(String testo) { ascoltoP = null; stato.setAlpha(1f); fineParakeet(testo); }
            @Override public void silenzio() { ascoltoP = null; stato.setAlpha(1f); VoceActivity.this.silenzio(); }
            @Override public void errore(String m) { ascoltoP = null; stato.setAlpha(1f); VoceActivity.this.errore(m); }
        }, ASCOLTO_MS);
        ascoltoP = ap;
        stato.setText("○ ti ascolto…");
        stato.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
        bip();
        main.postDelayed(() -> { if (ascoltoP == ap) ap.avvia(); }, 230);
    }

    /** Parakeet ha scritto la frase (con punteggiatura): la provo con le regole italiane e, se non capiscono, con quelle inglesi. */
    private void fineParakeet(String testo) {
        if (gestito) return;
        gestito = true;
        stato.setText("");
        String t = testo.replaceAll("[.!?…]+$", "").trim();
        Voce.Comando c = Voce.capisci(t);
        if (c.tipo == Voce.Tipo.BOH || c.tipo == Voce.Tipo.AI) {
            Voce.Comando en = VoceEn.capisci(t);
            if (en.tipo != Voce.Tipo.BOH && en.tipo != Voce.Tipo.AI) c = en;
        }
        detto.setText("«" + t + "»");
        gestisci(t, c);
    }

    /** Bip breve e discreto (volume della musica, così segue i tasti del volume). */
    private void bip() {
        try {
            final android.media.ToneGenerator tg = new android.media.ToneGenerator(AudioManager.STREAM_MUSIC, 55);
            tg.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 110);
            main.postDelayed(tg::release, 400);
        } catch (Exception ignored) { }
    }

    private void riascolta() {
        annullaChiamata();
        if (!VoceModel.pronto(this) && !Parakeet.usa(this)) return;
        preparaEAscolta();
    }

    private void fermaAscolto() {
        if (ascolto != null) {
            ascolto.ferma();
            ascolto = null;
        }
        if (ascoltoP != null) {
            ascoltoP.ferma();
            ascoltoP = null;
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
        turnoAI++;
        Cervello.liberaSeFerma(5 * 60_000L);
        Parakeet.liberaFra(5 * 60_000L);
        super.onDestroy();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        // tasto delle cuffie premuto di nuovo: riascolta
        if (keyCode == KeyEvent.KEYCODE_HEADSETHOOK) { riascolta(); return true; }
        return super.onKeyDown(keyCode, event);
    }

    // ------------------------------------------------------------------ voce → comando

    @Override public void parziale(String t) {
        if (!t.isEmpty()) { ultimoParziale = t; detto.setText(t); }
    }

    @Override public void fine(String it, double sicIt, String en, double sicEn) {
        if (gestito) return;
        gestito = true;
        ascolto = null;
        stato.setText("");
        Voce.Comando ci = it.isEmpty() ? null : Voce.capisci(it);
        Voce.Comando ce = en.isEmpty() ? null : VoceEn.capisci(en);
        Voce.Comando scelto;
        String frase;
        boolean okIt = ci != null && ci.tipo != Voce.Tipo.BOH, okEn = ce != null && ce.tipo != Voce.Tipo.BOH;
        if (okIt && okEn) {
            // capiscono tutti e due: vince il riconoscitore più sicuro (a parità, l'italiano)
            boolean english = sicEn > sicIt + 0.08;
            scelto = english ? ce : ci;
            frase = english ? en : it;
        } else if (okEn) { scelto = ce; frase = en; }
        else if (okIt) { scelto = ci; frase = it; }
        else { scelto = ci != null ? ci : ce; frase = !it.isEmpty() ? it : en; }
        detto.setText("«" + frase + "»");
        gestisci(frase, scelto);
    }

    @Override public void silenzio() {
        ascolto = null;
        if (domanda != null) {
            stato.setText("Non ho sentito la risposta: tocca un'opzione o «parla di nuovo».");
            return;
        }
        stato.setText("Non ho sentito niente. Tocca qui per riprovare.");
        mostraEsempi();
    }

    @Override public void errore(String m) {
        ascolto = null;
        stato.setText("Errore del microfono: " + m);
    }

    // ------------------------------------------------------------------ conversazione

    /** La frase è la risposta a una domanda, un seguito («e domani?») o un comando nuovo. */
    private void gestisci(String frase, Voce.Comando c) {
        Domanda d = domanda;
        if (d != null) {
            int sn = Risposte.siNo(frase);
            // risposta libera (testo di un messaggio, quiz): «no» annulla solo se è detto da solo o quasi
            if (d.libera != null && !(sn == Risposte.NO && Voce.norm(frase).split(" ").length <= 3)) {
                domanda = null;
                d.libera.accept(frase);
                return;
            }
            if (sn == Risposte.SI && d.si != null) { domanda = null; d.si.run(); return; }
            if (sn == Risposte.NO) {
                domanda = null;
                scelte.removeAllViews();
                if (d.no != null) d.no.run(); else di("Va bene, lascio stare.");
                return;
            }
            int i = Risposte.scelta(frase, d.opzioni);
            if (i >= 0) { domanda = null; d.azioni[i].run(); return; }
            if (c.tipo == Voce.Tipo.BOH && ++d.tentativi < 2) {
                chiedi("Non ho capito. " + d.testo, d);
                return;
            }
            domanda = null; // era un comando nuovo
            scelte.removeAllViews();
        }
        if (ultimo != null && System.currentTimeMillis() - ultimoAlle < 120_000) {
            int g = Risposte.giornoSeguito(frase);
            if (g >= 0 && (ultimo.tipo == Voce.Tipo.METEO || ultimo.tipo == Voce.Tipo.IMPEGNI)) {
                Voce.Comando n = new Voce.Comando(ultimo.tipo, frase);
                n.giorno = g;
                esegui(n);
                return;
            }
            String u = ultimo.tipo == Voce.Tipo.CONVERTI ? Risposte.unitaSeguito(frase) : null;
            if (u != null && !u.equals(ultimo.unitaDa)) {
                Voce.Comando n = new Voce.Comando(Voce.Tipo.CONVERTI, frase);
                n.valore = ultimo.valore;
                n.unitaDa = ultimo.unitaDa;
                n.unitaA = u;
                Conversioni.Unita a = Conversioni.unita(n.unitaDa), b = Conversioni.unita(u);
                if (a != null && b != null && a.categoria.equals(b.categoria)) { esegui(n); return; }
            }
        }
        esegui(c);
    }

    /**
     * Fa una domanda a voce, mostra le opzioni come pulsanti e, quando ha finito di parlare,
     * riascolta per la risposta (una sola volta: niente microfono acceso a lungo).
     */
    private void chiedi(String testo, Domanda d) {
        d.testo = d.testo == null ? testo : d.testo;
        domanda = d;
        scelte.removeAllViews();
        for (int i = 0; i < d.opzioni.length; i++) {
            final Runnable a = d.azioni[i];
            scelte.addView(button(d.opzioni[i], v -> { fermaAscolto(); domanda = null; a.run(); }));
        }
        azione.setText(testo);
        Parla.di(this, testo, () -> { if (domanda == d && !isFinishing()) riascoltaRisposta(); });
    }

    private void riascoltaRisposta() {
        mantieni = true;
        if (VoceModel.pronto(this) || Parakeet.usa(this)) preparaEAscolta();
        else mantieni = false;
    }

    /** "Marco Rossi, Marco Bianchi o Marta Verdi" */
    private static String elenco(String[] nomi) {
        int n = Math.min(nomi.length, 4);
        if (n == 1) return nomi[0];
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) b.append(i == 0 ? "" : i == n - 1 ? " o " : ", ").append(nomi[i]);
        return b.toString();
    }

    // ------------------------------------------------------------------ azioni

    private boolean bloccato() {
        android.app.KeyguardManager km = getSystemService(android.app.KeyguardManager.class);
        return km != null && km.isKeyguardLocked();
    }

    /** Vero mentre rispondo all'orecchio a telefono bloccato: il testo non va scritto sullo schermo. */
    private boolean soloVoce;
    private boolean appenaSbloccato;

    /** Chiede lo sblocco (impronta o PIN) e poi fa [poi]. */
    private void dopoSblocco(Runnable poi) {
        fermaAscolto();
        azione.setText("Sblocca il telefono e lo faccio.");
        android.app.KeyguardManager km = getSystemService(android.app.KeyguardManager.class);
        km.requestDismissKeyguard(this, new android.app.KeyguardManager.KeyguardDismissCallback() {
            @Override public void onDismissSucceeded() {
                if (isFinishing()) return;
                azione.setText("");
                appenaSbloccato = true; // Android può dire "bloccato" ancora per un istante
                poi.run();
            }
            @Override public void onDismissCancelled() { azione.setText("Per questo serve il telefono sbloccato."); }
            @Override public void onDismissError() { azione.setText("Per questo serve il telefono sbloccato."); }
        });
    }

    private void esegui(Voce.Comando c) {
        soloVoce = false;
        boolean libero = appenaSbloccato;
        appenaSbloccato = false;
        if (!libero && bloccato()) {
            VoceBlocco.Permesso p = VoceBlocco.di(c.tipo);
            boolean orecchio = p == VoceBlocco.Permesso.CUFFIE && Prefs.voceBloccoCuffie(this) && Parla.attiva(this) && Cuffie.bluetooth(this);
            if (p != VoceBlocco.Permesso.LIBERO && !orecchio) {
                // «ferma il timer»: se è quello di Satori non serve sbloccare
                if (c.tipo == Voce.Tipo.FERMA_TIMER && TimerSatori.ferma(this)) { di("Timer fermato."); chiudiTra(1500); return; }
                dopoSblocco(() -> esegui(c));
                return;
            }
            soloVoce = orecchio;
            if (c.tipo == Voce.Tipo.TIMER) {
                if (TimerSatori.avvia(this, c.secondi)) { di("Timer di " + durataTesto(c.secondi) + " avviato."); chiudiTra(2200); }
                else dopoSblocco(() -> esegui(c));
                return;
            }
        }
        if (c.tipo == Voce.Tipo.METEO || c.tipo == Voce.Tipo.IMPEGNI || c.tipo == Voce.Tipo.CONVERTI) {
            ultimo = c;
            ultimoAlle = System.currentTimeMillis();
        }
        switch (c.tipo) {
            case CHIAMA: chiama(c); break;
            case MESSAGGIO: messaggio(c); break;
            case TIMER: timer(c.secondi, null); break;
            case SVEGLIA: sveglia(c.ora, c.minuti, null); break;
            case RICORDA:
                if (c.secondi > 0) timer(c.secondi, c.testo); else sveglia(c.ora, c.minuti, c.testo);
                break;
            case FERMA_TIMER: fermaOrologio(true); break;
            case FERMA_SVEGLIA: fermaOrologio(false); break;
            case TORCIA: torcia(c.acceso); break;
            case NON_DISTURBARE: nonDisturbare(c.acceso); break;
            case BATTERIA: batteria(); break;
            case LEGGI_MESSAGGI: leggiMessaggi(); break;
            case CALCOLO: di("Fa " + numeroBello(c.risultato) + "."); break;
            case MONETA: di(new java.util.Random().nextBoolean() ? "Testa." : "Croce."); break;
            case DADO: di("È uscito " + (1 + new java.util.Random().nextInt(6)) + "."); break;
            case CASUALE: di("Il numero è " + (c.da + new java.util.Random().nextInt(c.a - c.da + 1)) + "."); break;
            case NAVIGA: naviga(c.testo); break;
            case FOTO: foto(); break;
            case POMODORO: pomodoro(); break;
            case SALUTO: di(saluto()); break;
            case GRAZIE: di("Figurati."); chiudiTra(1500); break;
            case NOTA: nota(c.testo); break;
            case WIKI: wikipedia(c.testo); break;
            case CONVERTI: converti(c); break;
            case BRIEFING: briefing(c.giorno == 1); break;
            case APRI: apri(c.chi); break;
            case PLAY: case PAUSA: case AVANTI: case INDIETRO: musica(c.tipo); break;
            case VOLUME_SU: volume(true); break;
            case VOLUME_GIU: volume(false); break;
            case ORA: di("Sono le " + new java.text.SimpleDateFormat("H:mm", Locale.ITALIAN).format(new java.util.Date()) + "."); avvisaVoce(); break;
            case DATA: di("Oggi è " + new java.text.SimpleDateFormat("EEEE d MMMM", Locale.ITALIAN).format(new java.util.Date()) + "."); avvisaVoce(); break;
            case METEO: meteo(c.giorno); break;
            case IMPEGNI: impegni(c.giorno); break;
            case DA_FARE: inRete("chiedo a Opifex…", () -> Collegamenti.opifexOggi(this)); break;
            case FATTO: fatto(c.testo, false); break;
            case SCADENZE: inRete("chiedo a Dimmispensa…", () -> Collegamenti.scadenze(this, c.testo)); break;
            case SPESO: speso(c.testo); break;
            case SPESA: nuovaSpesa(c); break;
            case LINGUA_PAROLA: parolaDelGiorno(c.chi); break;
            case LINGUA_QUIZ: quiz(c.chi); break;
            case CONTO: contoNuovo(c); break;
            case CONTO_QUANTO: contoQuanto(c); break;
            case CONTO_TOGLI: contoTogli(c); break;
            case AI: pensa(c.testo, false); break;
            default:
                if (Cervello.usabile(this) && c.frase != null && !c.frase.trim().isEmpty()) { pensa(c.frase, true); break; }
                di("Non ho capito.");
                mostraEsempi();
        }
    }

    // ------------------------------------------------------------------ conti alla rovescia

    private void contoNuovo(Voce.Comando c) {
        java.time.LocalDate oggi = java.time.LocalDate.now();
        java.time.LocalDate d = java.time.LocalDate.parse(c.data);
        String nome = c.testo == null || c.testo.isEmpty() ? "Conto alla rovescia" : c.testo;
        Conto esiste = Conti.trova(this, nome);
        Conto x;
        if (esiste != null && Voce.norm(esiste.nome).equals(Voce.norm(nome))) {
            esiste.data = d;
            esiste.ogniAnno = c.ogniAnno;
            x = esiste;
        } else {
            x = new Conto(null, "", nome, d, c.ogniAnno, true, oggi);
        }
        if (c.ora >= 0) { x.ora = c.ora; x.minuto = c.minuti; }
        Conti.metti(this, x);
        long g = x.giorni(oggi);
        di(x.emoji + " " + x.nome + ": " + (g == 0 ? "è oggi" : Conto.quando(g)) + ", " + Conto.giorno(x.prossima(oggi), oggi)
                + (x.ora >= 0 ? " alle " + x.orario() : "") + (x.ogniAnno ? ", ogni anno" : "") + ". Lo vedi sulla schermata di blocco.");
    }

    private void contoQuanto(Voce.Comando c) {
        java.time.LocalDate oggi = java.time.LocalDate.now();
        String nome = c.testo == null ? "" : c.testo;
        if (nome.isEmpty()) {
            java.util.List<Conto> l = Conti.tutti(this);
            java.util.List<String> pezzi = new java.util.ArrayList<>();
            for (Conto x : l) if (!x.passato(oggi) && pezzi.size() < 5) pezzi.add(x.nome + " " + (x.giorni(oggi) == 0 ? "è oggi" : Conto.quando(x.giorni(oggi))));
            if (pezzi.isEmpty()) di("Non hai conti alla rovescia. Prova: «conto alla rovescia per Londra il 3 gennaio».");
            else di((pezzi.size() == 1 ? "Ne hai uno: " : "Ne hai " + pezzi.size() + ": ") + String.join("; ", pezzi) + ".");
            return;
        }
        Conto x = Conti.trova(this, nome);
        if (x != null) { di(x.emoji + " " + x.frase(oggi)); return; }
        java.time.LocalDate f = Conto.festa(nome, oggi);
        if (f == null && c.data != null) f = java.time.LocalDate.parse(c.data);
        if (f != null) {
            long g = java.time.temporal.ChronoUnit.DAYS.between(oggi, f);
            String chi = Conto.bello(nome);
            di(g == 0 ? chi + " è oggi!" : (g == 1 ? "Manca un giorno" : "Mancano " + g + " giorni") + (c.data != null && Conto.festa(nome, oggi) == null ? "" : " a " + chi)
                    + ": " + Conto.giorno(f, oggi) + ".");
            return;
        }
        di("Non trovo un conto alla rovescia per " + nome + ". Puoi crearlo: «conto alla rovescia per " + nome + " il 3 gennaio».");
    }

    private void contoTogli(Voce.Comando c) {
        Conto x = Conti.trova(this, c.testo);
        if (x == null) { di("Non trovo un conto alla rovescia per " + c.testo + "."); return; }
        Conti.togli(this, x.id);
        di("Tolto il conto alla rovescia per " + x.nome + ".");
    }

    // ------------------------------------------------------------------ le tue app

    interface Lavoro { String fai(); }

    /** Lavori in rete ancora in corso: le routine aspettano che finiscano. */
    private int lavori;

    /** Lavoro in rete fuori dal thread principale, poi lo dice. */
    private void inRete(String attesa, Lavoro l) {
        azione.setText(attesa);
        lavori++;
        new Thread(() -> {
            String t = l.fai();
            main.post(() -> { lavori--; if (!isFinishing()) di(t); });
        }, "voce-app").start();
    }

    /** «Segna come fatto …» in Opifex; se ce n'è più d'uno simile chiede quale. */
    private void fatto(String cosa, boolean primo) {
        azione.setText("lo segno in Opifex…");
        new Thread(() -> {
            Collegamenti.Risposta r = Collegamenti.opifexFatto(this, cosa, primo);
            main.post(() -> {
                if (isFinishing()) return;
                if (r.codice == 300) {
                    int k = r.testo.indexOf(':');
                    String elenco = k < 0 ? "" : r.testo.substring(k + 1).replaceAll("\\.$", "").trim();
                    String[] titoli = elenco.isEmpty() ? new String[0] : elenco.split(", ");
                    if (titoli.length < 2) { di(r.testo); return; }
                    Domanda d = new Domanda();
                    d.opzioni = titoli;
                    d.azioni = new Runnable[titoli.length];
                    for (int i = 0; i < titoli.length; i++) { final String t = titoli[i]; d.azioni[i] = () -> fatto(t, true); }
                    chiedi("Quale: " + elenco(titoli) + "?", d);
                } else {
                    di(r.testo.isEmpty() ? "Opifex non ha risposto." : r.testo);
                }
            });
        }, "voce-fatto").start();
    }

    private void speso(String cosa) {
        azione.setText("guardo in Salvadanaio…");
        lavori++;
        new Thread(() -> {
            org.json.JSONObject j = Collegamenti.salvadanaio(this);
            String t = j.has("errore") ? j.optString("errore") : SoldiTesto.risposta(j.optDouble("speso", 0), j.optDouble("disponibile", 0),
                    j.optDouble("rimasto", 0), j.optDouble("alGiorno", 0), j.optDouble("oggi", 0), j.optInt("giorniRimasti", 0),
                    j.optLong("aggiornato", 0), cosa, System.currentTimeMillis());
            main.post(() -> { lavori--; if (!isFinishing()) di(t); });
        }, "voce-soldi").start();
    }

    /** Apre «Nuova spesa» in Salvadanaio con importo e descrizione già scritti. */
    private void nuovaSpesa(Voce.Comando c) {
        String importo = String.format(Locale.ROOT, "%.2f", c.valore).replace(".00", "");
        String url = Integrations.SALVADANAIO_URL + "?nuova=1&importo=" + importo
                + (c.testo == null || c.testo.isEmpty() ? "" : "&cosa=" + Uri.encode(c.testo))
                + "&da=Satori&t=" + Long.toString(System.currentTimeMillis(), 36);
        String detto = numeroBello(c.valore) + " euro" + (c.testo == null || c.testo.isEmpty() ? "" : " per " + c.testo);
        di("Apro Salvadanaio: " + detto + ".");
        main.postDelayed(() -> {
            if (isFinishing()) return;
            Integrations.openWithUrl(this, Prefs.SALVADANAIO, url);
            finish();
        }, 1600);
    }

    private void parolaDelGiorno(String lingua) {
        azione.setText("apro Linguanki…");
        lavori++;
        new Thread(() -> {
            Collegamenti.Lingua l = Collegamenti.linguanki(this, lingua);
            main.post(() -> {
                lavori--;
                if (isFinishing()) return;
                if (l.carte.isEmpty()) { di(l.errore != null ? l.errore : "Non ho trovato carte."); return; }
                java.util.Calendar cal = java.util.Calendar.getInstance();
                int giorno = cal.get(java.util.Calendar.YEAR) * 400 + cal.get(java.util.Calendar.DAY_OF_YEAR);
                Collegamenti.Carta k = l.carte.get(Math.floorMod(giorno * 7919, l.carte.size()));
                String lettura = k.lettura.isEmpty() ? "" : " (" + k.lettura + ")";
                azione.setText("Parola del giorno in " + l.nome.toLowerCase(Locale.ITALIAN) + ": " + k.parola + lettura + " = " + k.significato);
                java.util.List<String[]> p = new ArrayList<>();
                p.add(new String[]{"it", "Parola del giorno in " + l.nome.toLowerCase(Locale.ITALIAN) + "."});
                if (l.tag != null) { p.add(new String[]{l.tag, k.parola, k.lettura.isEmpty() ? null : k.lettura}); }
                else if (!k.lettura.isEmpty()) p.add(new String[]{"it", k.lettura});
                p.add(new String[]{"it", "Vuol dire: " + k.significato + "."});
                if (l.tag != null) p.add(new String[]{l.tag, k.parola, null});
                Parla.diMisto(this, p, null);
            });
        }, "voce-parola").start();
    }

    // --- quiz a voce: dice la parola straniera, tu rispondi in italiano ---

    private static final int DOMANDE_QUIZ = 5;

    private void quiz(String lingua) {
        azione.setText("preparo il quiz…");
        new Thread(() -> {
            Collegamenti.Lingua l = Collegamenti.linguanki(this, lingua);
            main.post(() -> {
                if (isFinishing()) return;
                if (l.carte.size() < 2) { di(l.errore != null ? l.errore : "Servono più carte per un quiz."); return; }
                java.util.List<Collegamenti.Carta> mazzo = new ArrayList<>(l.carte);
                java.util.Collections.shuffle(mazzo);
                Parla.di(this, "Quiz di " + l.nome.toLowerCase(Locale.ITALIAN) + ": " + DOMANDE_QUIZ
                        + " parole. Dimmi cosa vogliono dire. Per smettere di' basta.", () -> domandaQuiz(l, mazzo, 0, 0));
                azione.setText("Quiz di " + l.nome.toLowerCase(Locale.ITALIAN));
            });
        }, "voce-quiz").start();
    }

    private void domandaQuiz(Collegamenti.Lingua l, java.util.List<Collegamenti.Carta> mazzo, int n, int giuste) {
        if (isFinishing()) return;
        if (n >= Math.min(DOMANDE_QUIZ, mazzo.size())) {
            int tot = Math.min(DOMANDE_QUIZ, mazzo.size());
            di("Fine! " + giuste + " su " + tot + "." + (giuste == tot ? " Perfetto!" : giuste * 2 >= tot ? " Bene." : " Ripassale in Linguanki."));
            return;
        }
        Collegamenti.Carta k = mazzo.get(n);
        Domanda d = new Domanda();
        d.testo = "Cosa vuol dire?";
        d.no = () -> di("Quiz finito: " + giuste + " su " + n + ".");
        d.libera = risposta -> {
            boolean ok = Quiz.giusta(risposta, k.significato);
            String esito = ok ? "Giusto!" : "No, vuol dire " + k.significato + ".";
            azione.setText(k.parola + (k.lettura.isEmpty() ? "" : " (" + k.lettura + ")") + " = " + k.significato);
            Parla.di(this, esito, () -> domandaQuiz(l, mazzo, n + 1, giuste + (ok ? 1 : 0)));
        };
        domanda = d;
        scelte.removeAllViews();
        scelte.addView(button("non lo so", v -> { fermaAscolto(); domanda = null; d.libera.accept(""); }));
        scelte.addView(button("basta", v -> { fermaAscolto(); domanda = null; d.no.run(); }));
        azione.setText((n + 1) + ". " + k.parola + (k.lettura.isEmpty() ? "" : "  " + k.lettura));
        java.util.List<String[]> p = new ArrayList<>();
        if (l.tag != null) p.add(new String[]{l.tag, k.parola, k.lettura.isEmpty() ? k.parola : k.lettura});
        else p.add(new String[]{"it", k.lettura.isEmpty() ? k.parola : k.lettura});
        p.add(new String[]{"it", "Cosa vuol dire?"});
        Parla.diMisto(this, p, () -> { if (domanda == d && !isFinishing()) riascoltaRisposta(); });
    }

    // ------------------------------------------------------------------ intelligenza artificiale sul telefono

    /** Cambia a ogni nuova domanda: una risposta vecchia ancora in corso si ferma. */
    private volatile int turnoAI;

    /**
     * Chiede al modello sul telefono. Se capisce che è un'azione («AZIONE: …») la fa fare alle regole di Satori;
     * altrimenti dice la risposta frase per frase, appena arriva. [daRegole]: le regole non avevano capito.
     */
    private void pensa(String domanda, boolean daRegole) {
        if (!Cervello.pronto(this)) {
            di(Cervello.disponibile() ? "L'intelligenza artificiale non è ancora scaricata: la trovi nelle impostazioni di Satori, sezione Assistente."
                    : "Questa versione di Satori non ha l'intelligenza artificiale.");
            return;
        }
        final int mio = ++turnoAI;
        final long t0 = System.currentTimeMillis();
        scelte.removeAllViews();
        azione.setText(Cervello.caricato() ? "ci penso…" : "carico l'intelligenza artificiale…");
        lavori++;
        new Thread(() -> {
            final boolean[] parlato = {false};
            final StringBuilder mostrato = new StringBuilder();
            Cervello.Frasi frasi = frase -> {
                if (turnoAI != mio || isFinishing()) return false;
                main.post(() -> {
                    if (turnoAI != mio || isFinishing()) return;
                    if (mostrato.length() == 0) stato.setText("IA: prima frase in " + secondi(t0) + " s");
                    mostrato.append(mostrato.length() == 0 ? "" : " ").append(Lingue.testo(frase));
                    azione.setText(mostrato.toString());
                    parlato[0] = true;
                    Parla.accoda(this, Lingue.pezzi(frase), null);
                });
                return true;
            };
            String r = Cervello.chiedi(this, domanda, frasi);

            // l'IA chiede di cercare su internet: cerco, poi le faccio leggere i risultati
            String q = Cervello.ricerca(r);
            String motore = null;
            if (q != null && turnoAI == mio) {
                if (!Ricerca.attiva(this)) {
                    r = "";
                } else {
                    motore = Ricerca.motore(this);
                    final String mq = q, mm = motore;
                    main.post(() -> { if (turnoAI == mio && !isFinishing()) azione.setText("cerco su " + mm + ": «" + mq + "»…"); });
                    String ris = Ricerca.cerca(this, q);
                    if (turnoAI != mio) { main.post(() -> lavori--); return; }
                    if (ris == null) {
                        r = "Non sono riuscito a cercare su internet: forse manca la rete.";
                    } else {
                        main.post(() -> { if (turnoAI == mio && !isFinishing()) azione.setText("leggo i risultati…"); });
                        r = Cervello.chiedi(this, domanda, ris, frasi);
                        if (Cervello.ricerca(r) != null) r = "Non ho trovato una risposta sicura.";
                    }
                }
            }
            final String risposta = r;
            final String fonte = motore;
            main.post(() -> {
                lavori--;
                if (turnoAI != mio || isFinishing()) return;
                stato.setText("IA: " + secondi(t0) + " s" + (fonte != null ? " · cercato su " + fonte : "") + " · tocca qui per parlare");
                if (risposta == null) { di("L'intelligenza artificiale non è riuscita a partire: forse manca memoria. Riprova tra poco."); return; }
                String az = Cervello.azione(risposta);
                if (az != null) {
                    Voce.Comando c = Voce.capisci(az);
                    if (c.tipo == Voce.Tipo.BOH) c = VoceEn.capisci(az);
                    if (c.tipo != Voce.Tipo.BOH && c.tipo != Voce.Tipo.AI) {
                        detto.setText(detto.getText() + "  →  «" + az + "»");
                        esegui(c);
                        return;
                    }
                    di("Non ho capito.");
                    mostraEsempi();
                    return;
                }
                if (risposta.isEmpty()) { di(daRegole ? "Non ho capito." : "Non so cosa rispondere."); return; }
                azione.setText(Lingue.testo(risposta));
                if (!parlato[0]) Parla.accoda(this, Lingue.pezzi(risposta), null);
            });
        }, "voce-ai").start();
    }

    private static String secondi(long t0) {
        return String.valueOf(Math.round((System.currentTimeMillis() - t0) / 1000.0));
    }

    /** Mostra la risposta e la dice a voce. */
    private void di(String s) {
        azione.setText(soloVoce && bloccato() ? "te lo dico in cuffia" : s);
        Parla.di(this, s);
    }

    private void mostraEsempi() {
        scelte.removeAllViews();
        TextView ex = text("Prova con: «chiama mamma» · «scrivi a Marco che arrivo» · «timer di 5 minuti» · "
                + "«sveglia alle 7 e mezza» · «ricordami di comprare il latte alle 6» · «apri Opifex» · «pausa» · «prossima» · "
                + "«che tempo fa domani» · «leggi i messaggi» · «accendi la torcia» · «portami alla stazione» · "
                + "«buongiorno» · «buonanotte» · «chi era Leonardo da Vinci» · «quanti dollari sono 50 euro» · "
                + "«annota: idea per Opifex…» · «cose da fare» · «segna come fatta la lavatrice» · «cosa scade in frigo» · "
                + "«quanto ho speso» · «segna 12 euro di pizza» · «parola del giorno» · «fammi un quiz di cinese» · «routine mattina» · "
                + "«call mom» · «set a timer for ten minutes»", 14, Prefs.DIM, Prefs.LIGHT);
        scelte.addView(ex);
    }

    /** Se manca un motore vocale, lo dico (una volta per apertura) sotto la risposta. */
    private void avvisaVoce() {
        if (!Parla.attiva(this) || !Parla.manca() || bloccato()) return;
        scelte.removeAllViews();
        scelte.addView(text("Per sentirmi parlare installa SherpaTTS da F-Droid con una voce italiana "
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
            lavori++;
            new Thread(() -> {
                try { Glance.refreshWeather(this); } catch (Exception ignored) { }
                main.post(() -> { lavori--; rispondiMeteo(giorno); });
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
        di(impegniTesto(giorno, true));
        avvisaVoce();
    }

    /** "Hai 2 impegni: 15:00 dentista; 18:00 palestra." */
    private String impegniTesto(int giorno, boolean prossimo) {
        List<String> tutti = Glance.nextEvents(this, 30);
        String chiave = giorno == 0 ? "oggi" : giorno == 1 ? "domani" : null;
        List<String> scelti = new ArrayList<>();
        for (String e : tutti) if (chiave == null || e.startsWith(chiave)) scelti.add(e);
        String quando = giorno == 0 ? "Oggi" : "Domani";
        if (scelti.isEmpty()) {
            String p = prossimo && !tutti.isEmpty() ? tutti.get(0) : null;
            return quando + " non hai impegni." + (p != null ? " Il prossimo: " + p + "." : "");
        }
        StringBuilder b = new StringBuilder(quando + (scelti.size() == 1 ? " hai un impegno: " : " hai " + scelti.size() + " impegni: "));
        for (int i = 0; i < Math.min(5, scelti.size()); i++) {
            String e = scelti.get(i);
            if (chiave != null && e.startsWith(chiave)) e = e.substring(chiave.length()).trim();
            b.append(i == 0 ? "" : "; ").append(e);
        }
        return b.append(".").toString();
    }

    // --- briefing del mattino e della sera ---

    private void briefing(boolean sera) {
        azione.setText("preparo il riepilogo…");
        lavori++;
        new Thread(() -> {
            if (Glance.weatherStale(this)) { try { Glance.refreshWeather(this); } catch (Exception ignored) { } }
            try { Glance.refreshOpifex(this); } catch (Exception ignored) { }
            String testo = sera ? briefingSera() : briefingMattina();
            main.post(() -> { lavori--; if (!isFinishing()) { di(testo); avvisaVoce(); } });
        }, "voce-briefing").start();
    }

    private String briefingMattina() {
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        StringBuilder b = new StringBuilder(h < 12 ? "Buongiorno! " : h < 18 ? "Ciao! " : "Buonasera! ");
        b.append("Sono le ").append(new java.text.SimpleDateFormat("H:mm", Locale.ITALIAN).format(new java.util.Date()))
                .append(" di ").append(new java.text.SimpleDateFormat("EEEE d MMMM", Locale.ITALIAN).format(new java.util.Date())).append(". ");
        String meteo = Glance.meteoParlato(this, 0);
        if (meteo != null) b.append(meteo).append(' ');
        b.append(impegniTesto(0, false)).append(' ');
        b.append(riassuntoNotifiche());
        return b.toString().trim();
    }

    private String briefingSera() {
        StringBuilder b = new StringBuilder("Buonanotte! ");
        if (Stats.granted(this)) {
            long ms = Stats.day(this, 0).screenMs;
            Stats.Day oggi = Stats.day(this, 0);
            if (ms >= 60_000) b.append("Oggi hai usato il telefono per ").append(durataTesto((int) (ms / 1000) / 60 * 60)).append(". ");
            List<Stats.Fascia> fs = Stats.fasce(oggi, 1);
            if (!fs.isEmpty()) b.append("Soprattutto ").append(Stats.fasciaTesto(fs.get(0))).append(". ");
        }
        b.append(prossimaSveglia()).append(' ');
        String meteo = Glance.meteoParlato(this, 1);
        if (meteo != null) b.append(meteo).append(' ');
        b.append(impegniTesto(1, false)).append(' ');
        // la sera il telefono si zittisce
        int f = NotifService.filter();
        if (f == android.service.notification.NotificationListenerService.INTERRUPTION_FILTER_ALL
                && NotifService.setFilter(android.service.notification.NotificationListenerService.INTERRUPTION_FILTER_PRIORITY)) {
            b.append("Ho attivato il non disturbare.");
        }
        return b.toString().trim();
    }

    private String prossimaSveglia() {
        try {
            android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
            android.app.AlarmManager.AlarmClockInfo n = am == null ? null : am.getNextAlarmClock();
            if (n == null) return "Non hai sveglie impostate.";
            long t = n.getTriggerTime();
            if (Math.abs(t - TimerSatori.fine(this)) < 1000) return ""; // è il timer di Satori, non una sveglia
            if (t - System.currentTimeMillis() > 36 * 3600_000L) return "Domani non suona nessuna sveglia.";
            java.util.Calendar cal = java.util.Calendar.getInstance();
            cal.setTimeInMillis(t);
            boolean domani = cal.get(java.util.Calendar.DAY_OF_YEAR) != java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR);
            return "La sveglia suona " + (domani ? "domani " : "") + "alle " + new java.text.SimpleDateFormat("H:mm", Locale.ITALIAN).format(new java.util.Date(t)) + ".";
        } catch (Exception e) {
            return "";
        }
    }

    /** "Hai 3 notifiche, da Marco, Giulia e Opifex." */
    private String riassuntoNotifiche() {
        if (!NotifService.connected()) return "";
        List<android.service.notification.StatusBarNotification> l = Notifs.visible(this);
        if (l.isEmpty()) return "Nessun messaggio nuovo.";
        List<String> chi = new ArrayList<>();
        for (android.service.notification.StatusBarNotification sbn : l) {
            String w = Notifs.who(sbn);
            if (w.isEmpty()) w = Prefs.label(this, sbn.getPackageName());
            if (!chi.contains(w)) chi.add(w);
            if (chi.size() >= 4) break;
        }
        String elenco = chi.size() == 1 ? chi.get(0) : String.join(", ", chi.subList(0, chi.size() - 1)) + " e " + chi.get(chi.size() - 1);
        return (l.size() == 1 ? "Hai una notifica, da " : "Hai " + l.size() + " notifiche, da ") + elenco + ".";
    }

    // --- note in Opifex ---

    private void nota(String testo) {
        if (testo == null || testo.isEmpty()) { di("Cosa devo annotare?"); return; }
        if (Integrations.opifexToken(this).isEmpty()) {
            di("Per mandare le note a Opifex mi serve il suo codice: inseriscilo nelle impostazioni di Satori.");
            return;
        }
        azione.setText("lo mando a Opifex…");
        final String t = Voce.maiuscola(testo);
        new Thread(() -> {
            String r = Integrations.inviaOpifex(this, t);
            String detto = r;
            if (r.startsWith("{")) {
                try {
                    JSONObject o = new JSONObject(r);
                    detto = o.optString("message", o.optString("messaggio", o.optString("summary", "")));
                } catch (Exception ignored) { detto = ""; }
                if (detto.isEmpty()) detto = "Fatto, è in Opifex.";
            } else if (r.length() > 160) {
                detto = "Fatto, è in Opifex.";
            }
            final String out = detto;
            main.post(() -> { if (!isFinishing()) { di(out); chiudiTra(2500); } });
        }, "voce-opifex").start();
    }

    // --- Wikipedia ---

    private void wikipedia(String cosa) {
        azione.setText("cerco su Wikipedia…");
        new Thread(() -> {
            String r;
            try { r = riassuntoWikipedia(cosa); }
            catch (Exception e) { r = null; }
            final String out = r != null ? r : "Non ho trovato niente su «" + cosa + "».";
            main.post(() -> { if (!isFinishing()) { di(out); avvisaVoce(); } });
        }, "voce-wiki").start();
    }

    /** Cerca su it.wikipedia e ritorna le prime due frasi del riassunto della voce migliore. */
    static String riassuntoWikipedia(String cosa) throws Exception {
        String cerca = rete("https://it.wikipedia.org/w/api.php?action=query&list=search&format=json&utf8=1&srlimit=4&srsearch="
                + Uri.encode(cosa));
        org.json.JSONArray ris = new JSONObject(cerca).getJSONObject("query").getJSONArray("search");
        for (int i = 0; i < ris.length(); i++) {
            String titolo = ris.getJSONObject(i).getString("title");
            JSONObject sum = new JSONObject(rete("https://it.wikipedia.org/api/rest_v1/page/summary/" + Uri.encode(titolo.replace(' ', '_'))));
            if ("disambiguation".equals(sum.optString("type"))) continue;
            String ex = sum.optString("extract", "").replaceAll("\\[[^\\]]*\\]", "").trim();
            if (ex.isEmpty()) continue;
            return primeFrasi(ex, 2, 420);
        }
        return null;
    }

    static String primeFrasi(String t, int n, int max) {
        StringBuilder b = new StringBuilder();
        int frasi = 0, i = 0;
        while (i < t.length() && frasi < n) {
            int p = t.indexOf(". ", i);
            if (p < 0) { b.append(t.substring(i)); break; }
            b.append(t, i, p + 1).append(' ');
            i = p + 2;
            frasi++;
        }
        String out = b.toString().trim();
        if (out.length() > max) {
            int cut = out.lastIndexOf(' ', max);
            out = out.substring(0, cut > 0 ? cut : max) + "…";
        }
        return out;
    }

    // --- cambi e conversioni ---

    private void converti(Voce.Comando c) {
        Conversioni.Unita da = Conversioni.unita(c.unitaDa);
        if (da == null) { di("Non ho capito le unità."); return; }
        if (!da.categoria.equals(Conversioni.VAL)) {
            double v = Conversioni.converti(c.valore, c.unitaDa, c.unitaA);
            if (Double.isNaN(v)) { di("Non so convertire queste unità."); return; }
            di(Conversioni.descrivi(c.valore, c.unitaDa) + " sono " + Conversioni.descrivi(v, c.unitaA) + ".");
            return;
        }
        azione.setText("controllo il cambio…");
        new Thread(() -> {
            String out;
            try {
                double tasso = cambio(c.unitaDa, c.unitaA);
                double v = c.valore * tasso;
                out = Conversioni.descrivi(c.valore, c.unitaDa) + " sono " + Conversioni.descrivi(v, c.unitaA) + ".";
                if (Math.abs(c.valore - 1) > 1e-9) out += " Un " + Conversioni.unita(c.unitaDa).nome + " vale " + Conversioni.descrivi(tasso, c.unitaA) + ".";
            } catch (Exception e) {
                out = "Non riesco a leggere il cambio adesso: serve internet.";
            }
            final String o = out;
            main.post(() -> { if (!isFinishing()) di(o); });
        }, "voce-cambio").start();
    }

    /** Tasso di cambio BCE (Frankfurter, gratuito e senza account). */
    static double cambio(String da, String a) throws Exception {
        if (da.equals(a)) return 1;
        try {
            JSONObject o = new JSONObject(rete("https://api.frankfurter.dev/v2/rate/" + da + "/" + a));
            double r = o.optDouble("rate", Double.NaN);
            if (!Double.isNaN(r)) return r;
        } catch (Exception ignored) { }
        JSONObject o = new JSONObject(rete("https://api.frankfurter.dev/v1/latest?base=" + da + "&symbols=" + a));
        return o.getJSONObject("rates").getDouble(a);
    }

    /** GET semplice, con un nome per Satori (Wikipedia lo chiede). */
    static String rete(String url) throws Exception {
        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent", "Satori/" + "1 (https://github.com/chobady/satori)");
        c.setRequestProperty("Accept", "application/json");
        int code = c.getResponseCode();
        if (code != 200) throw new java.io.IOException("HTTP " + code);
        try (java.io.InputStream in = c.getInputStream()) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }

    // --- chiamate ---

    private void chiama(Voce.Comando c) {
        if (c.numero != null) {
            // numero detto a voce: lo mostro e chiamo dopo un attimo (in tempo per controllarlo)
            Contatto k = new Contatto(c.numero);
            chiamaTra(k, c.numero);
            return;
        }
        List<Contatto> trovati = cercaLarga(c.chi, c.frase);
        if (trovati.isEmpty()) { di("Non trovo «" + c.chi + "» nei contatti."); return; }
        if (trovati.size() == 1) { scegliNumero(trovati.get(0), this::chiamaTra); return; }
        chiedi("Chi chiamo: " + elenco(nomi(trovati)) + "?", domandaContatti(trovati, k -> scegliNumero(k, this::chiamaTra)));
    }

    interface ConContatto { void fai(Contatto k); }

    private static String[] nomi(List<Contatto> l) {
        String[] n = new String[l.size()];
        for (int i = 0; i < n.length; i++) n[i] = l.get(i).nome;
        return n;
    }

    private Domanda domandaContatti(List<Contatto> l, ConContatto poi) {
        Domanda d = new Domanda();
        d.opzioni = nomi(l);
        d.azioni = new Runnable[l.size()];
        for (int i = 0; i < l.size(); i++) { final Contatto k = l.get(i); d.azioni[i] = () -> poi.fai(k); }
        return d;
    }

    interface ConNumero { void fai(Contatto k, String numero); }

    private void scegliNumero(Contatto k, ConNumero poi) {
        scelte.removeAllViews();
        if (k.numeri.size() <= 1) { poi.fai(k, k.numeri.isEmpty() ? "" : k.numeri.get(0)); return; }
        Domanda d = new Domanda();
        d.opzioni = k.numeri.toArray(new String[0]);
        d.azioni = new Runnable[d.opzioni.length];
        for (int i = 0; i < d.opzioni.length; i++) { final String n = d.opzioni[i]; d.azioni[i] = () -> poi.fai(k, n); }
        d.si = d.azioni[0]; // «sì» = il primo, quello preferito
        chiedi(k.nome + " ha " + d.opzioni.length + " numeri: il primo o " + (d.opzioni.length == 2 ? "il secondo" : "un altro") + "?", d);
    }

    /**
     * Chiama dopo un attimo, così se ho capito male fai in tempo ad annullare: a voce («no», «annulla»)
     * o col pulsante. «Sì» chiama subito.
     */
    private void chiamaTra(Contatto k, String numero) {
        scelte.removeAllViews();
        Domanda d = new Domanda();
        d.si = () -> { annullaChiamata(); fermaAscolto(); telefona(numero); };
        d.no = () -> { annullaChiamata(); fermaAscolto(); di("Chiamata annullata."); };
        d.testo = "Chiamo " + k.nome + "?";
        domanda = d;
        azione.setText("Chiamo " + k.nome + "…");
        scelte.addView(button("annulla", v -> { domanda = null; d.no.run(); scelte.removeAllViews(); }));
        scelte.addView(button("chiama subito", v -> { domanda = null; d.si.run(); }));
        chiamataInAttesa = () -> { chiamataInAttesa = null; domanda = null; fermaAscolto(); telefona(numero); };
        Parla.di(this, "Chiamo " + k.nome + ".", () -> {
            if (chiamataInAttesa == null || isFinishing()) return;
            main.postDelayed(chiamataInAttesa, ATTESA_CHIAMATA_MS);
            if (domanda == d) riascoltaRisposta(); // ascolto un «no» durante l'attesa
        });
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
            for (int k = Math.min(4, w.length); k >= 1; k--) { // anche solo il nome, senza testo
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
        trovati = cercaLarga(chi, c.frase);
        if (trovati.isEmpty()) { di("Non trovo «" + chi + "» nei contatti."); return; }
        final String canale = c.canale;
        if (testo == null || testo.trim().isEmpty()) {
            // solo il nome: chiedo cosa scrivere e ascolto la risposta
            final List<Contatto> chi2 = trovati;
            Domanda d = new Domanda();
            d.libera = risposta -> {
                String t = Voce.maiuscola(risposta.trim());
                if (chi2.size() == 1) scegliNumero(chi2.get(0), (k, n) -> invia(k, n, t, canale));
                else chiedi("A chi scrivo: " + elenco(nomi(chi2)) + "?", domandaContatti(chi2, k -> scegliNumero(k, (kk, n) -> invia(kk, n, t, canale))));
            };
            d.no = () -> di("Va bene, niente messaggio.");
            chiedi(chi2.size() == 1 ? "Cosa scrivo a " + chi2.get(0).nome + "?" : "Cosa scrivo?", d);
            return;
        }
        final String msg = Voce.maiuscola(testo);
        if (trovati.size() == 1) { scegliNumero(trovati.get(0), (k, n) -> invia(k, n, msg, canale)); return; }
        chiedi("A chi scrivo: " + elenco(nomi(trovati)) + "?",
                domandaContatti(trovati, k -> scegliNumero(k, (kk, n) -> invia(kk, n, msg, canale))));
    }

    private void invia(Contatto k, String numero, String testo, String canale) {
        boolean wa = Prefs.launchable(this, Prefs.WHATSAPP) || Prefs.launchable(this, Prefs.WHATSAPP_BIZ);
        if (Voce.SMS.equals(canale) || !wa) { sms(numero, testo); return; }
        if (Voce.WA.equals(canale)) { whatsapp(numero, testo); return; }
        Domanda d = new Domanda();
        d.opzioni = new String[]{"WhatsApp", "SMS"};
        d.azioni = new Runnable[]{() -> whatsapp(numero, testo), () -> sms(numero, testo)};
        d.si = d.azioni[0];
        detto.setText("A " + k.nome + ": «" + testo + "»");
        chiedi("Lo mando a " + k.nome + " su WhatsApp o per SMS?", d);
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
                String id = cur.getString(0), nome = Emoji.togli(cur.getString(1)), num = cur.getString(2);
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

    /**
     * Come cerca(), ma se non trova niente prova a unire al nome la parola che lo precede nella frase:
     * il riconoscimento a volte attacca o stacca la preposizione ("ad Aleccina" → "alla Cina").
     */
    private List<Contatto> cercaLarga(String chi, String frase) {
        List<Contatto> r = cerca(chi);
        if (!r.isEmpty() || frase == null || chi == null) return r;
        String n = " " + Voce.norm(frase) + " ";
        String nc = Voce.norm(chi);
        int i = n.indexOf(" " + nc + " ");
        if (i <= 0) return r;
        String[] prima = n.substring(0, i).trim().split(" ");
        String p = prima.length > 0 ? prima[prima.length - 1] : "";
        if (p.matches("a|ad|al|all|alla|allo|da|dal|dalla|della|del|d|e")) r = cerca(p + nc);
        return r;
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

    private void timer(int secondi, String promemoria) {
        Intent i = new Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, secondi)
                .putExtra(AlarmClock.EXTRA_MESSAGE, promemoria != null && !promemoria.isEmpty() ? Voce.maiuscola(promemoria) : "Satori")
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
            di(promemoria != null && !promemoria.isEmpty()
                    ? "Tra " + durataTesto(secondi) + " ti ricordo: " + promemoria + "."
                    : "Timer di " + durataTesto(secondi) + " avviato.");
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

    private void sveglia(int ora, int minuti, String promemoria) {
        Intent i = new Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, ora)
                .putExtra(AlarmClock.EXTRA_MINUTES, minuti)
                .putExtra(AlarmClock.EXTRA_MESSAGE, promemoria != null && !promemoria.isEmpty() ? Voce.maiuscola(promemoria) : "Satori")
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
            di(promemoria != null && !promemoria.isEmpty()
                    ? String.format(Locale.ITALIAN, "Alle %d:%02d ti ricordo: %s.", ora, minuti, promemoria)
                    : String.format(Locale.ITALIAN, "Sveglia alle %d:%02d.", ora, minuti));
            chiudiTra(1600);
        } catch (Exception e) {
            di("Non trovo un'app orologio per la sveglia.");
        }
    }

    private void fermaOrologio(boolean timer) {
        if (timer && TimerSatori.ferma(this)) { di("Timer fermato."); chiudiTra(1500); return; }
        try {
            if (timer) {
                if (android.os.Build.VERSION.SDK_INT < 28) { di("Su questo telefono il timer va fermato dall'orologio."); return; }
                startActivity(new Intent(AlarmClock.ACTION_DISMISS_TIMER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                di("Timer fermato.");
            } else {
                startActivity(new Intent(AlarmClock.ACTION_DISMISS_ALARM)
                        .putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_NEXT)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                di("Annullo la prossima sveglia.");
            }
            chiudiTra(1500);
        } catch (Exception e) {
            di("L'orologio non me lo permette: fallo dall'app Orologio.");
        }
    }

    // --- torcia, non disturbare, batteria ---

    private static Boolean torciaAccesa;
    private static boolean torciaAscolto;

    private void torcia(int voglio) {
        try {
            android.hardware.camera2.CameraManager cm = (android.hardware.camera2.CameraManager) getSystemService(CAMERA_SERVICE);
            String id = null;
            for (String x : cm.getCameraIdList()) {
                Boolean f = cm.getCameraCharacteristics(x).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (f != null && f) { id = x; break; }
            }
            if (id == null) { di("Questo telefono non ha la torcia."); return; }
            if (!torciaAscolto) {
                torciaAscolto = true;
                cm.registerTorchCallback(new android.hardware.camera2.CameraManager.TorchCallback() {
                    @Override public void onTorchModeChanged(String cameraId, boolean enabled) { torciaAccesa = enabled; }
                }, new Handler(Looper.getMainLooper()));
            }
            boolean accendi = voglio == 1 || (voglio == -1 && (torciaAccesa == null || !torciaAccesa));
            cm.setTorchMode(id, accendi);
            torciaAccesa = accendi;
            di(accendi ? "Torcia accesa." : "Torcia spenta.");
            chiudiTra(1000);
        } catch (Exception e) {
            di("Non riesco a usare la torcia.");
        }
    }

    private void nonDisturbare(int voglio) {
        int f = NotifService.filter();
        if (f < 0) { di("Per il non disturbare serve l'accesso alle notifiche di Satori."); return; }
        boolean attivo = f != android.service.notification.NotificationListenerService.INTERRUPTION_FILTER_ALL;
        boolean accendi = voglio == 1 || (voglio == -1 && !attivo);
        boolean ok = NotifService.setFilter(accendi ? android.service.notification.NotificationListenerService.INTERRUPTION_FILTER_PRIORITY
                : android.service.notification.NotificationListenerService.INTERRUPTION_FILTER_ALL);
        di(!ok ? "Non riesco a cambiarlo." : accendi ? "Non disturbare attivo." : "Non disturbare spento.");
        if (ok) chiudiTra(1200);
    }

    private void batteria() {
        android.os.BatteryManager bm = (android.os.BatteryManager) getSystemService(BATTERY_SERVICE);
        int pc = bm == null ? -1 : bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY);
        boolean carica = bm != null && bm.isCharging();
        if (pc < 0) { di("Non riesco a leggere la batteria."); return; }
        di("Batteria al " + pc + " per cento" + (carica ? ", in carica." : "."));
    }

    // --- messaggi in arrivo ---

    private void leggiMessaggi() {
        if (!NotifService.connected()) { di("Per leggere i messaggi serve l'accesso alle notifiche di Satori."); return; }
        List<android.service.notification.StatusBarNotification> l = Notifs.visible(this);
        if (l.isEmpty()) { di("Nessun messaggio nuovo."); return; }
        StringBuilder b = new StringBuilder();
        int n = 0;
        for (android.service.notification.StatusBarNotification sbn : l) {
            if (n >= 5) break;
            String chi = Notifs.who(sbn);
            List<String> righe = Notifs.lines(sbn.getNotification().extras, false, 2);
            String testo = righe.isEmpty() ? "" : String.join(". ", righe);
            if (chi.isEmpty() && testo.isEmpty()) continue;
            b.append(chi).append(testo.isEmpty() ? "" : ": " + testo).append(". ");
            n++;
        }
        String inizio = l.size() == 1 ? "Hai un messaggio. " : "Hai " + l.size() + " notifiche. ";
        di(inizio + b.toString().trim());
    }

    static String numeroBello(double v) {
        if (Math.abs(v - Math.rint(v)) < 1e-9) return String.valueOf((long) Math.rint(v));
        String t = String.format(Locale.ITALIAN, "%.2f", v);
        while (t.endsWith("0")) t = t.substring(0, t.length() - 1);
        if (t.endsWith(",")) t = t.substring(0, t.length() - 1);
        return t;
    }

    // --- mappe, foto, pomodoro, saluti ---

    private void naviga(String dove) {
        if (dove == null || dove.isEmpty()) { di("Dove vuoi andare?"); return; }
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(dove))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(i); di("Ti porto a " + dove + "."); chiudiTra(900); }
        catch (Exception e) { di("Non trovo un'app di mappe: installane una, per esempio Organic Maps."); }
    }

    private void foto() {
        String[] azioni = {android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA, android.provider.MediaStore.ACTION_IMAGE_CAPTURE};
        for (String a : azioni) {
            try { startActivity(new Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish(); return; }
            catch (Exception ignored) { }
        }
        di("Non trovo la fotocamera.");
    }

    private void pomodoro() {
        Pomodoro.start(this, false);
        di("Pomodoro di " + Pomodoro.minutes(this) + " minuti. Buona concentrazione.");
        chiudiTra(1800);
    }

    private static String saluto() {
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        String[] r = {h < 12 ? "Buongiorno! Dimmi pure." : h < 18 ? "Ciao! Dimmi pure." : "Buonasera! Dimmi pure.",
                "Sono qui. Cosa ti serve?", "Ciao! Cosa faccio?"};
        return r[new java.util.Random().nextInt(r.length)];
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
        int n = Math.min(4, punti.size());
        Domanda d = new Domanda();
        d.opzioni = new String[n];
        d.azioni = new Runnable[n];
        for (int i = 0; i < n; i++) {
            final String pkg = (String) punti.get(i)[1];
            d.opzioni[i] = (String) punti.get(i)[2];
            d.azioni[i] = () -> lancia(pkg);
        }
        chiedi("Quale app: " + elenco(d.opzioni) + "?", d);
    }

    private void lancia(String pkg) {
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
