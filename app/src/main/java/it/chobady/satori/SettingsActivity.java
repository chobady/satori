package it.chobady.satori;

import android.app.WallpaperManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Scegli le app della home, quali app possono mostrarti notifiche, e l'aspetto del telefono. */
public class SettingsActivity extends Base {

    private Set<String> home;
    private Set<String> notif;
    private Switch lockSwitch;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        home = Prefs.homeApps(this);
        notif = Prefs.notifApps(this);
        setContentView(buildUi());
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (ripristinato) return; // le scelte buone sono quelle del backup
        Prefs.setHomeApps(this, home);
        Prefs.setNotifApps(this, notif);
    }

    // ------------------------------------------------------------------ sezioni

    private static final String EXTRA = "sezione";
    private static final String TELEFONO = "telefono", BLOCCO = "blocco", APP = "app", CONCENTRAZIONE = "concentrazione",
            ASSISTENTE = "assistente", COLLEGAMENTI = "collegamenti";

    private View buildUi() {
        String sez = getIntent().getStringExtra(EXTRA);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Prefs.BG);
        LinearLayout col = column();
        scroll.addView(col);
        if (sez == null) menu(col);
        else {
            TextView indietro = text("‹  impostazioni", 14, Prefs.DIM, Prefs.LIGHT);
            indietro.setPadding(0, dp(4), 0, dp(10));
            indietro.setOnClickListener(v -> finish());
            col.addView(indietro);
            switch (sez) {
                case TELEFONO: telefono(col); break;
                case BLOCCO: blocco(col); break;
                case APP: app(col); break;
                case CONCENTRAZIONE: concentrazione(col); break;
                case ASSISTENTE: assistente(col); break;
                case COLLEGAMENTI: collegamenti(col); break;
                default: menu(col);
            }
        }
        return scroll;
    }

    /** La pagina principale: sei sezioni, ognuna con un riassunto di come è impostata. */
    private void menu(LinearLayout col) {
        col.addView(text("Impostazioni", 30, Prefs.FG, Prefs.THIN));
        col.addView(space(20));
        boolean tuttoOk = Prefs.listenerEnabled(this) && VolumeKeys.attivo(this);
        voce(col, TELEFONO, "Telefono", (tuttoOk ? "permessi ✓" : "manca qualche permesso") + " · versione " + Updater.currentName(this));
        String citta = Glance.city(this);
        voce(col, BLOCCO, "Schermata di blocco", (Prefs.lockScreen(this) ? "attiva" : "spenta") + (citta.isEmpty() ? "" : " · meteo di " + citta));
        voce(col, APP, "App", home.size() + " in home · " + Prefs.pinned(this).size() + " accanto all'orologio");
        voce(col, CONCENTRAZIONE, "Concentrazione", "pomodoro " + Pomodoro.minutes(this) + "′ · "
                + (Distrazioni.attivo(this) ? "avviso dopo " + Distrazioni.minuti(this) + "′" : "avviso spento"));
        voce(col, ASSISTENTE, "Assistente vocale", (Cervello.pronto(this) ? (Cervello.attivo(this) ? "con IA" : "IA spenta") : "senza IA")
                + (VoceModel.inglese(this) ? " · italiano e inglese" : " · italiano"));
        int collegate = (Integrations.opifexToken(this).isEmpty() ? 0 : 1) + (Collegamenti.dimmispensaCodice(this).isEmpty() ? 0 : 1)
                + (Collegamenti.salvadanaioCollegato(this) ? 1 : 0) + (Collegamenti.linguankiCollegato(this) ? 1 : 0);
        voce(col, COLLEGAMENTI, "Le tue app", "Opifex, Dimmispensa, Salvadanaio, Linguanki · " + collegate + " su 4 collegate");
    }

    private void voce(LinearLayout col, String sez, String titolo, String sotto) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setPadding(0, dp(14), 0, dp(14));
        r.addView(text(titolo + "  ›", 22, Prefs.FG, Prefs.LIGHT));
        TextView t = text(sotto, 13, Prefs.DIM, Prefs.LIGHT);
        t.setPadding(0, dp(3), 0, 0);
        r.addView(t);
        r.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class).putExtra(EXTRA, sez)));
        col.addView(r);
    }

    private void titolo(LinearLayout col, String t) {
        col.addView(text(t, 28, Prefs.FG, Prefs.THIN));
        col.addView(space(14));
    }

    private void nota(LinearLayout col, String t) {
        TextView h = text(t, 13, Prefs.DIM, Prefs.LIGHT);
        h.setPadding(dp(14), 0, 0, dp(10));
        col.addView(h);
    }

    private void gruppo(LinearLayout col, String t) {
        col.addView(space(14));
        TextView g = text(t.toUpperCase(Locale.ITALIAN), 11, Prefs.DIM, Prefs.MEDIUM);
        g.setLetterSpacing(0.12f);
        g.setPadding(dp(14), 0, 0, dp(4));
        col.addView(g);
    }

    private Switch interruttore(LinearLayout col, String testo, boolean on, android.widget.CompoundButton.OnCheckedChangeListener l) {
        Switch sw = new Switch(this);
        sw.setText(testo);
        styleSwitch(sw);
        sw.setChecked(on);
        sw.setOnCheckedChangeListener(l);
        col.addView(sw);
        return sw;
    }

    // ------------------------------------------------------------------ Telefono

    private void telefono(LinearLayout col) {
        titolo(col, "Telefono");
        gruppo(col, "permessi");
        col.addView(button("Accesso alle notifiche  " + (Prefs.listenerEnabled(this) ? "✓" : "— da attivare"), v -> {
            try { startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); }
            catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        }));
        col.addView(button("Usa Satori come schermata Home", v -> {
            try { startActivity(new Intent(Settings.ACTION_HOME_SETTINGS)); }
            catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        }));
        boolean vol = VolumeKeys.attivo(this);
        col.addView(button(vol ? "Servizio di Satori in Accessibilità ✓" : "Attiva il servizio di Satori in Accessibilità  ›", v -> {
            try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); } catch (Exception ignored) { }
        }));
        nota(col, "Serve per il doppio tocco su volume giù e per le app che distraggono. Se è grigio: Impostazioni › App › Satori › ⋮ › «Consenti impostazioni con limitazioni».");
        if (!Prefs.netBlocked(this).isEmpty() || NetBlock.running()) {
            col.addView(button("Ridai internet a tutte le app (spegni la VPN di Satori)", v -> {
                NetBlock.stopAll(this);
                toast("Internet di nuovo per tutte le app");
                recreate();
            }));
        }

        gruppo(col, "aspetto");
        interruttore(col, "Nascondi le barre di sistema", Prefs.hideBars(this), (sw, on) -> { Prefs.setHideBars(this, on); applyImmersive(); });
        interruttore(col, "Emoji monocromatiche", Prefs.monoEmoji(this), (sw, on) -> Prefs.setMonoEmoji(this, on));
        boolean mie = EmojiFont.attivo(this);
        col.addView(button(mie ? "Emoji dal tuo font: " + EmojiFont.nome(this) + "  ›" : "Usa le emoji di un altro font  ›", v -> {
            if (!mie) { scegliEmoji(); return; }
            Integrations.dialog(this).setTitle("Emoji").setItems(new String[]{"Scegli un altro font", "Torna alle emoji di prima"}, (d, w) -> {
                if (w == 0) { scegliEmoji(); return; }
                EmojiFont.togli(this);
                Prefs.caratteri(this);
                recreate();
            }).show();
        }));
        nota(col, "Scegli un file .ttc o .ttf con emoji a colori, per esempio «Apple Color Emoji.ttc» copiato dal tuo Mac. Vale solo dentro Satori, al posto delle emoji monocromatiche.");
        interruttore(col, "Carattere Inter (come l'iPhone)", Prefs.inter(this), (sw, on) -> {
            Prefs.setInter(this, on);
            recreate();
        });
        col.addView(button("Metti lo sfondo nero", v -> setBlackWallpaper()));

        gruppo(col, "contatti");
        final java.util.Map<String, String> pacchettiC = IconPack.installati(this);
        final java.util.List<String> sceltiC = new java.util.ArrayList<>(pacchettiC.keySet());
        sceltiC.add(0, "");
        String oraC = IconPack.perContatti(this);
        if (!sceltiC.contains(oraC)) oraC = "";
        final String attualeC = oraC;
        col.addView(button("Immagini dei contatti senza foto: " + (attualeC.isEmpty() ? "forme geometriche" : "icone di " + pacchettiC.get(attualeC))
                + (sceltiC.size() > 1 ? "  ⇄" : ""), v -> {
            if (sceltiC.size() <= 1) { toast("Non trovo pacchetti di icone installati"); return; }
            String prossimo = sceltiC.get((sceltiC.indexOf(attualeC) + 1) % sceltiC.size());
            IconPack.scegliPerContatti(this, prossimo);
            // scegliendo un pacchetto, le immagini vanno salvate anche nei contatti del telefono
            if (!prossimo.isEmpty() && !Volti.attivo(this)) Volti.setAttivo(this, true);
            if (Volti.attivo(this) && !Volti.permesso(this)) {
                if (Build.VERSION.SDK_INT >= 23) requestPermissions(new String[]{android.Manifest.permission.READ_CONTACTS, android.Manifest.permission.WRITE_CONTACTS}, 9);
                return;
            }
            if (Volti.attivo(this)) {
                // le foto già salvate nella rubrica vanno rifatte con le immagini nuove
                android.content.Context app = getApplicationContext();
                android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
                new Thread(() -> {
                    Volti.togli(app);
                    int n = Volti.applica(app);
                    h.post(() -> android.widget.Toast.makeText(app, n == 1 ? "1 contatto aggiornato" : n + " contatti aggiornati nella rubrica del telefono",
                            android.widget.Toast.LENGTH_SHORT).show());
                }).start();
            }
            recreate();
        }));
        voltiSwitch = interruttore(col, "Disegni per i contatti senza foto", Volti.attivo(this) && Volti.permesso(this), (sw, on) -> {
            Volti.setAttivo(this, on);
            if (on && !Volti.permesso(this)) {
                if (Build.VERSION.SDK_INT >= 23) requestPermissions(new String[]{android.Manifest.permission.READ_CONTACTS, android.Manifest.permission.WRITE_CONTACTS}, 9);
                return;
            }
            voltiCambia(on);
        });
        nota(col, "Un'immagine diversa per ogni persona, sempre la stessa: le forme geometriche di Satori, o un'icona a caso del pacchetto di icone scelto. Le salvo come foto dei contatti, così le vedi anche nell'app Telefono; chi ha già una foto non lo tocco. Spegnendo, tolgo solo le mie.");

        gruppo(col, "backup");
        col.addView(button("Salva un backup  ›", v -> chiediPassword(true)));
        col.addView(button("Ripristina da un backup  ›", v -> {
            try {
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), REQ_APRI);
            } catch (Exception e) { toast("Non trovo un'app per scegliere i file"); }
        }));
        nota(col, "App scelte, conti alla rovescia, codici delle tue app, preferenze e statistiche in un file cifrato con la tua password. La password non è salvata da nessuna parte: se la perdi, il backup non si apre più. I modelli vocali e l'IA si riscaricano.");

        gruppo(col, "aggiornamenti");
        TextView update = button("Cerca aggiornamenti  (versione " + Updater.currentName(this) + ")", null);
        update.setOnClickListener(v -> {
            update.setText("Cerco…");
            Updater.check(this, true, () -> {
                if (Updater.pendingUrl != null) {
                    update.setText("Installa la versione " + Updater.pendingName);
                    update.setOnClickListener(x -> Updater.install(this));
                } else {
                    update.setText("Sei già aggiornato (versione " + Updater.currentName(this) + ")");
                }
            });
        });
        col.addView(update);
    }

    // --- emoji da un font tuo ---

    private static final int REQ_EMOJI = 23;

    private void scegliEmoji() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), REQ_EMOJI);
        } catch (Exception e) { toast("Non trovo un'app per scegliere i file"); }
    }

    private void importaEmoji(android.net.Uri u) {
        String n = "";
        try (android.database.Cursor k = getContentResolver().query(u, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (k != null && k.moveToFirst() && k.getString(0) != null) n = k.getString(0);
        } catch (Exception ignored) { }
        final String nome = n.replaceAll("\\.[A-Za-z0-9]+$", "");
        toast("Copio e provo il font…");
        new Thread(() -> {
            String errore = null;
            try { EmojiFont.importa(getApplicationContext(), u, nome); }
            catch (EmojiFont.Errore e) { errore = e.getMessage(); }
            catch (Exception e) { errore = "Non riesco a leggere questo file."; }
            final String err = errore;
            runOnUiThread(() -> {
                toast(err == null ? "Emoji cambiate 🎉" : err);
                if (err != null) return;
                Prefs.caratteri(this);
                if (!isFinishing()) recreate();
            });
        }, "emoji").start();
    }

    // --- backup ---

    private static final int REQ_SALVA = 21, REQ_APRI = 22;
    private static final int PASSWORD_MINIMA = 8;
    private boolean ripristinato;
    private char[] passwordBackup;
    private android.net.Uri fileBackup;

    /** [salva]: scegli una password nuova (due volte) e poi dove metterlo; altrimenti la password del file scelto. */
    private void chiediPassword(boolean salva) {
        LinearLayout l = Integrations.box(this);
        int tipo = android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD;
        android.widget.EditText p = Integrations.field(this, "password", tipo), p2 = Integrations.field(this, "ripeti la password", tipo);
        l.addView(p);
        if (salva) l.addView(p2);
        android.app.AlertDialog d = Integrations.dialog(this).setTitle(salva ? "Password del backup" : "Ripristina il backup")
                .setMessage(salva ? "Almeno " + PASSWORD_MINIMA + " caratteri. Segnatela: senza, il backup non si apre."
                        : "Le impostazioni di adesso vengono sostituite da quelle del backup, e Satori si riavvia.")
                .setView(l)
                .setPositiveButton(salva ? "Continua" : "Ripristina", null)
                .setNegativeButton("Annulla", null)
                .create();
        // il pulsante non chiude la finestra se la password non va bene
        d.setOnShowListener(x -> d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String s = p.getText().toString();
            if (salva && s.length() < PASSWORD_MINIMA) { p.setError("almeno " + PASSWORD_MINIMA + " caratteri"); return; }
            if (salva && !s.equals(p2.getText().toString())) { p2.setError("non è uguale"); return; }
            if (s.isEmpty()) { p.setError("scrivi la password"); return; }
            if (!salva) { ripristina(fileBackup, s.toCharArray(), d, p); return; }
            d.dismiss();
            passwordBackup = s.toCharArray();
            String nome = "Satori " + new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new java.util.Date()) + ".satori";
            try {
                startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, nome), REQ_SALVA);
            } catch (Exception e) { toast("Non trovo un'app per salvare i file"); }
        }));
        d.show();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_EMOJI) {
            if (res == RESULT_OK && data != null && data.getData() != null) importaEmoji(data.getData());
            return;
        }
        if (req != REQ_SALVA && req != REQ_APRI) return;
        if (res != RESULT_OK || data == null || data.getData() == null) { passwordBackup = null; return; }
        if (req == REQ_APRI) { fileBackup = data.getData(); chiediPassword(false); return; }
        final char[] pw = passwordBackup;
        final android.net.Uri dove = data.getData();
        passwordBackup = null;
        if (pw == null) { toast("Backup non salvato: riprova"); return; }
        // le scelte fatte in questa pagina sono già salvate da onPause
        new Thread(() -> {
            String esito;
            try {
                byte[] f = Backup.file(this, pw);
                try (java.io.OutputStream o = getContentResolver().openOutputStream(dove, "wt")) { o.write(f); }
                // lo rileggo: un backup che non si apre è peggio di nessun backup
                Backup.leggi(leggiTutto(dove), pw);
                esito = "Backup salvato";
            } catch (Exception e) {
                esito = "Backup non riuscito: " + e.getMessage();
            }
            final String t = esito;
            runOnUiThread(() -> toast(t));
        }, "backup").start();
    }

    private byte[] leggiTutto(android.net.Uri u) throws Exception {
        try (java.io.InputStream in = getContentResolver().openInputStream(u)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) > 0) {
                out.write(b, 0, n);
                if (out.size() > 20_000_000) throw new Cassaforte.Errore("Questo non è un backup di Satori.");
            }
            return out.toByteArray();
        }
    }

    private void ripristina(android.net.Uri file, char[] pw, android.app.AlertDialog d, android.widget.EditText campo) {
        if (file == null) { d.dismiss(); return; }
        d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        new Thread(() -> {
            try {
                org.json.JSONObject j = Backup.leggi(leggiTutto(file), pw);
                ripristinato = true;
                Backup.ripristina(this, j);
                runOnUiThread(() -> {
                    d.dismiss();
                    // riparto da zero, così niente resta in memoria com'era prima
                    startActivity(Intent.makeRestartActivityTask(new android.content.ComponentName(this, MainActivity.class)));
                    Runtime.getRuntime().exit(0);
                });
            } catch (Exception e) {
                ripristinato = false;
                runOnUiThread(() -> {
                    if (isFinishing() || !d.isShowing()) return;
                    d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    campo.setError(e instanceof Cassaforte.Errore ? e.getMessage() : "Non riesco a leggere questo file.");
                });
            }
        }, "ripristino").start();
    }

    private Switch voltiSwitch;

    private void voltiCambia(boolean on) {
        android.content.Context app = getApplicationContext();
        new Thread(() -> {
            int n = on ? Volti.applica(app) : Volti.togli(app);
            runOnUiThread(() -> toast(on ? (n == 1 ? "Disegnato 1 contatto" : "Disegnati " + n + " contatti")
                    : (n == 1 ? "Tolto 1 disegno" : "Tolti " + n + " disegni")));
        }).start();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == REQ_SALUTE) {
            if (Salute.permessi(this) == 0) toast("Senza permesso le linee restano vuote");
            Salute.rileggi();
            recreate();
            return;
        }
        if (code == REQ_POLSO) {
            if (Polso.permesso(this)) Polso.setCalendario(this, true);
            else toast("Senza il permesso del calendario non posso scriverli");
            recreate();
            return;
        }
        if (code == 9) {
            boolean ok = Volti.permesso(this);
            Volti.setAttivo(this, ok);
            if (voltiSwitch != null) voltiSwitch.setChecked(ok);
            if (ok) voltiCambia(true);
        }
    }

    // ------------------------------------------------------------------ Schermata di blocco

    private void blocco(LinearLayout col) {
        titolo(col, "Schermata di blocco");
        lockSwitch = interruttore(col, "Schermata di blocco Satori", Prefs.lockScreen(this) && overlayOk(), (sw, on) -> {
            Prefs.setLockScreen(this, on);
            if (on && !overlayOk()) {
                toast("Attiva \"Mostra sopra altre app\" per Satori, poi torna qui");
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + getPackageName())));
                } catch (Exception ignored) { }
            }
        });
        nota(col, "Compare quando spegni lo schermo. Per non avere due blocchi uno sopra l'altro, imposta il blocco schermo di sistema su «Scorrimento» o «Nessuno».");
        String cityName = Glance.city(this);
        TextView city = button(cityName.isEmpty() ? "Meteo e sole: scegli la città  ›" : "Meteo e sole: " + cityName + "  ›", null);
        city.setOnClickListener(v -> askCity(city));
        col.addView(city);
        int nConti = Conti.tutti(this).size();
        col.addView(button("Conti alla rovescia" + (nConti == 0 ? "" : " (" + nConti + ")") + "  ›",
                v -> startActivity(new Intent(this, ContiActivity.class))));
        interruttore(col, "Prossimo impegno del calendario", Glance.eventOn(this) && Glance.calendarGranted(this), (sw, on) -> {
            Glance.setEventOn(this, on);
            if (on && !Glance.calendarGranted(this) && Build.VERSION.SDK_INT >= 23) {
                requestPermissions(new String[]{android.Manifest.permission.READ_CALENDAR}, 6);
            }
        });
        attivita(col);
    }

    // ------------------------------------------------------------------ Attività intorno all'ora

    private static final int REQ_SALUTE = 14;

    private void attivita(LinearLayout col) {
        gruppo(col, "attività di oggi");
        if (!Salute.disponibile(this)) {
            nota(col, "Le attività intorno all'ora richiedono Connessione Salute, che c'è da Android 14 in poi.");
            return;
        }
        interruttore(col, "Attività intorno all'ora", Salute.attivo(this), (sw, on) -> {
            Salute.setAttivo(this, on);
            if (on && Salute.permessi(this) < 4) requestPermissions(Salute.PERMESSI, REQ_SALUTE);
            else recreate();
        });
        nota(col, "Quattro linee colorate: passi, distanza, calorie attive e minuti di allenamento, da fuori a dentro. Le passeggiate di almeno 10 minuti contano da sole, senza avviarle sull'orologio. I dati arrivano da Connessione Salute: in Gadgetbridge accendi Impostazioni › Integrazioni esterne › Health Connect.");
        if (!Salute.attivo(this)) return;
        Salute.aggiorna(this, this::recreate);
        int ok = Salute.permessi(this);
        if (ok < 4) {
            col.addView(button("Permessi: " + ok + " su 4  ›", v -> {
                try {
                    startActivity(new Intent("android.health.connect.action.MANAGE_HEALTH_PERMISSIONS").putExtra(Intent.EXTRA_PACKAGE_NAME, getPackageName()));
                } catch (Exception e) { requestPermissions(Salute.PERMESSI, REQ_SALUTE); }
            }));
        }
        interruttore(col, "Mostra anche i numeri", Salute.numeri(this), (sw, on) -> Salute.setNumeri(this, on));
        nota(col, "Linee e numeri si vedono anche a telefono bloccato.");
        for (int i = 0; i < 4; i++) {
            final int k = i;
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(android.view.Gravity.CENTER_VERTICAL);
            r.setPadding(dp(14), dp(4), dp(4), dp(4));
            View colore = new View(this);
            colore.setBackground(tondo(Salute.colore(this, k)));
            colore.setContentDescription("Colore: " + Salute.NOMI[k]);
            colore.setOnClickListener(v -> scegliColore(k));
            r.addView(colore, new LinearLayout.LayoutParams(dp(34), dp(34)));
            TextView t = text(Salute.NOMI[k] + "\nobiettivo " + numero(k) + " " + Salute.UNITA[k] + " · oggi " + Salute.scrivi(k, Salute.valore(this, k)), 15, Prefs.FG, Prefs.LIGHT);
            t.setPadding(dp(14), dp(8), 0, dp(8));
            t.setOnClickListener(v -> scegliObiettivo(k));
            r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            col.addView(r);
        }
        nota(col, "Tocca il cerchio per il colore, il testo per l'obiettivo.");
    }

    private String numero(int k) {
        float o = Salute.obiettivo(this, k);
        return o == Math.rint(o) ? String.format(Locale.ITALIAN, "%,d", (int) o) : String.format(Locale.ITALIAN, "%.1f", o);
    }

    private android.graphics.drawable.GradientDrawable tondo(int colore) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        g.setColor(colore);
        return g;
    }

    private android.widget.EditText campo(String valore, int tipo) {
        android.widget.EditText e = new android.widget.EditText(this);
        e.setText(valore);
        e.setInputType(tipo);
        e.setTextColor(Prefs.FG);
        e.setHintTextColor(Prefs.DIM);
        return e;
    }

    private void scegliObiettivo(int k) {
        android.widget.EditText e = campo(numero(k), android.text.InputType.TYPE_CLASS_PHONE);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(e, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(Salute.NOMI[k] + ": obiettivo (" + Salute.UNITA[k] + ")")
                .setView(box)
                .setPositiveButton("Salva", (d, w) -> {
                    float v = Salute.leggi(k, e.getText().toString());
                    if (v == 0) { toast("Scrivi un numero"); return; }
                    Salute.setObiettivo(this, k, v);
                    recreate();
                })
                .setNegativeButton("Annulla", null).show();
    }

    private static final int[] TAVOLOZZA = {0xFFFF453A, 0xFFFF9F43, 0xFFFFD60A, 0xFFA3E635, 0xFF2ECC71, 0xFF2DD4BF,
            0xFF38BDF8, 0xFF3D8BFD, 0xFF6366F1, 0xFFA66BFF, 0xFFFF5CA8, 0xFFECECEC};

    private void scegliColore(int k) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(14), dp(20), 0);
        android.widget.EditText e = campo(String.format("#%06X", Salute.colore(this, k) & 0xFFFFFF),
                android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        android.app.AlertDialog[] d = new android.app.AlertDialog[1];
        for (int y = 0; y < 2; y++) {
            LinearLayout riga = new LinearLayout(this);
            for (int x = 0; x < 6; x++) {
                int col = TAVOLOZZA[y * 6 + x];
                View v = new View(this);
                v.setBackground(tondo(col));
                v.setContentDescription(String.format("#%06X", col & 0xFFFFFF));
                v.setOnClickListener(q -> { Salute.setColore(this, k, col); d[0].dismiss(); recreate(); });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(34), dp(34));
                lp.setMargins(0, 0, dp(9), dp(12));
                riga.addView(v, lp);
            }
            box.addView(riga);
        }
        box.addView(e);
        d[0] = new android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Colore: " + Salute.NOMI[k])
                .setView(box)
                .setPositiveButton("Usa il codice", (q, w) -> {
                    String s = e.getText().toString().trim();
                    if (!s.startsWith("#")) s = "#" + s;
                    if (!s.matches("#[0-9a-fA-F]{6}")) { toast("Il codice è del tipo #3D8BFD"); return; }
                    Salute.setColore(this, k, android.graphics.Color.parseColor(s));
                    recreate();
                })
                .setNegativeButton("Annulla", null).show();
    }

    // ------------------------------------------------------------------ Concentrazione

    private void concentrazione(LinearLayout col) {
        titolo(col, "Concentrazione");
        gruppo(col, "notifiche");
        col.addView(button("Notifiche a ondate: " + (Ondate.accese(this) ? "accese" : "spente") + "  ›", v -> startActivity(new Intent(this, OndateActivity.class))));
        nota(col, "Scegli a che ora arrivano le notifiche, e quali persone, gruppi e app passano sempre.");
        gruppo(col, "pomodoro");
        col.addView(button("Durata: " + Pomodoro.minutes(this) + " minuti  ⇄", v -> {
            int[] durate = {15, 20, 25, 30, 45, 50, 60, 90};
            int ora = Pomodoro.minutes(this), next = durate[0];
            for (int k = 0; k < durate.length; k++) if (durate[k] == ora) next = durate[(k + 1) % durate.length];
            Pomodoro.setMinutes(this, next);
            recreate();
        }));
        nota(col, "Si avvia dal pomodoro in basso a sinistra nella schermata di blocco: schermo nero con l'ora, Non disturbare, e le app che distraggono non si aprono. Tieni premuto lo schermo nero 2 secondi per uscire (il pomodoro continua).");

        gruppo(col, "app che distraggono");
        col.addView(button("Avviso: " + (Distrazioni.attivo(this) ? "sì" : "no") + "  ⇄", v -> {
            Distrazioni.setAttivo(this, !Distrazioni.attivo(this));
            recreate();
        }));
        col.addView(button("Quali app (" + Distrazioni.elenco(this).size() + ")  ›", v -> scegliDistrattive()));
        col.addView(button("Avviso dopo: " + Distrazioni.minuti(this) + " minuti di fila  ⇄", v -> {
            int ora = Distrazioni.minuti(this), next = Distrazioni.MINUTI[0];
            for (int k = 0; k < Distrazioni.MINUTI.length; k++) if (Distrazioni.MINUTI[k] == ora) next = Distrazioni.MINUTI[(k + 1) % Distrazioni.MINUTI.length];
            Distrazioni.setMinuti(this, next);
            recreate();
        }));
        nota(col, "Dopo questo tempo di fila su una di queste app compare un avviso (puoi chiederne altri 5). Serve il servizio di Satori in Accessibilità (Telefono).");
    }

    // ------------------------------------------------------------------ Assistente

    private static volatile boolean scaricandoParakeet;
    private static volatile int percentoParakeet;
    private static TextView bottoneParakeet;

    /** Scarica Parakeet in sottofondo: continua anche se esci dalle impostazioni; quando ha finito, lo attiva. */
    private void scaricaParakeet(TextView b) {
        if (scaricandoParakeet) return;
        scaricandoParakeet = true;
        percentoParakeet = 0;
        b.setText("Scarico Parakeet… 0%");
        final android.content.Context app = getApplicationContext();
        final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        new Thread(() -> {
            try {
                Parakeet.scarica(app, pc -> {
                    percentoParakeet = pc;
                    h.post(() -> { if (bottoneParakeet != null) bottoneParakeet.setText(pc >= 99 ? "Ultimo passo…" : "Scarico Parakeet… " + pc + "%"); });
                });
                Parakeet.setAttivo(app, true);
                h.post(() -> {
                    scaricandoParakeet = false;
                    android.widget.Toast.makeText(app, "Parakeet pronto: l'assistente ora usa lui", android.widget.Toast.LENGTH_LONG).show();
                    if (bottoneParakeet != null) bottoneParakeet.setText("Parakeet pronto ✓");
                });
            } catch (Exception e) {
                h.post(() -> {
                    scaricandoParakeet = false;
                    if (bottoneParakeet != null) bottoneParakeet.setText("Non scaricato (" + e.getMessage() + "): tocca per riprovare");
                });
            }
        }, "parakeet-scarica").start();
    }

    private void assistente(LinearLayout col) {
        titolo(col, "Assistente vocale");
        gruppo(col, "come si apre");
        boolean isAssistant = false;
        if (Build.VERSION.SDK_INT >= 29) {
            android.app.role.RoleManager rm = getSystemService(android.app.role.RoleManager.class);
            isAssistant = rm != null && rm.isRoleHeld(android.app.role.RoleManager.ROLE_ASSISTANT);
        }
        col.addView(button(isAssistant ? "Satori è l'assistente digitale ✓" : "Imposta Satori come assistente digitale  ›",
                v -> Assist.openSystemSetting(this)));
        final List<String> targets = Assist.targets(this);
        final String cur = Assist.target(this);
        if (targets.size() > 1) {
            col.addView(button("Tasto di accensione tenuto premuto: " + Assist.label(cur) + "  ⇄", v -> {
                int i = targets.indexOf(cur);
                Assist.setTarget(this, targets.get((i + 1) % targets.size()));
                recreate();
            }));
        }
        nota(col, "Si apre tenendo premuto il tasto di accensione (in Impostazioni › Sistema › Gesti scegli l'assistente digitale invece del menu di spegnimento), col tasto delle cuffie o con due tocchi su volume giù.");

        gruppo(col, "a telefono bloccato");
        interruttore(col, "Usa l'assistente senza sbloccare", Prefs.voceBlocco(this), (sw, on) -> Prefs.setVoceBlocco(this, on));
        interruttore(col, "Con le cuffie Bluetooth leggi anche messaggi e impegni", Prefs.voceBloccoCuffie(this), (sw, on) -> Prefs.setVoceBloccoCuffie(this, on));
        nota(col, "Senza sbloccare: timer, torcia, meteo, ora, calcoli, conversioni, musica, note per Opifex, scadenze. Per chiamare, scrivere, aprire app o vedere cose tue chiede l'impronta e poi lo fa. Con le cuffie Bluetooth il testo non compare sullo schermo.");

        gruppo(col, "voce");
        col.addView(button("Risposte a voce: " + (Parla.attiva(this) ? "sì" : "no") + "  ⇄", v -> {
            Parla.setAttiva(this, !Parla.attiva(this));
            recreate();
        }));
        col.addView(button("Capisce anche l'inglese: " + (VoceModel.inglese(this) ? "sì" : "no") + "  ⇄", v -> {
            VoceModel.setInglese(this, !VoceModel.inglese(this));
            recreate();
        }));
        col.addView(button("Leggi i messaggi nuovi quando hai le cuffie: " + (Cuffie.leggi(this) ? "sì" : "no") + "  ⇄", v -> {
            Cuffie.setLeggi(this, !Cuffie.leggi(this));
            recreate();
        }));

        gruppo(col, "riconoscimento della voce");
        if (Parakeet.pronto(this)) {
            col.addView(button("Riconoscimento: " + (Parakeet.attivo(this) ? "Parakeet (preciso)" : "Vosk (veloce, in diretta)") + "  ⇄", v -> {
                Parakeet.setAttivo(this, !Parakeet.attivo(this));
                recreate();
            }));
            TextView via = button("Elimina Parakeet (libera " + Parakeet.MB_SPAZIO + " MB)", v -> {
                Parakeet.setAttivo(this, false);
                Parakeet.elimina(this);
                recreate();
            });
            via.setTextColor(Prefs.DIM);
            col.addView(via);
        } else {
            final TextView scarica = button(scaricandoParakeet ? "Scarico Parakeet… " + percentoParakeet + "%"
                    : "Scarica Parakeet (" + Parakeet.MB_DOWNLOAD + " MB)  ›", null);
            scarica.setOnClickListener(v -> scaricaParakeet(scarica));
            bottoneParakeet = scarica;
            col.addView(scarica);
        }
        nota(col, "Vosk scrive mentre parli ed è leggerissimo. Parakeet (NVIDIA) ascolta la frase intera e poi la scrive in un attimo: "
                + "capisce molto meglio nomi e frasi lunghe, italiano e inglese insieme, ma occupa " + Parakeet.MB_SPAZIO + " MB. Tutto resta sul telefono.");

        if (!Cervello.disponibile()) return;
        gruppo(col, "intelligenza artificiale sul telefono");
        long[] av = Cervello.avanzamento(this);
        if (Cervello.vecchio(this) > 0) {
            col.addView(button("Elimina il modello vecchio (Q8, " + Cervello.dimensione(Cervello.vecchio(this)) + ")", v -> {
                Cervello.eliminaVecchio(this);
                recreate();
            }));
        }
        if (Cervello.pronto(this)) {
            col.addView(button("IA: " + (Cervello.attivo(this) ? "attiva" : "spenta") + "  ⇄", v -> {
                Cervello.setAttivo(this, !Cervello.attivo(this));
                if (!Cervello.attivo(this)) Cervello.libera();
                recreate();
            }));
            col.addView(button("Ricerca su internet: " + (Ricerca.attiva(this) ? Ricerca.motore(this) : "spenta") + "  ›",
                    v -> Integrations.askRicerca(this, this::recreate)));
            col.addView(button("Elimina il modello (libera " + Cervello.dimensione(Cervello.file(this).length()) + ")", v ->
                    new android.app.AlertDialog.Builder(this).setTitle("Eliminare il modello?")
                            .setMessage("L'assistente tornerà a capire solo le frasi che conosce. Puoi riscaricarlo quando vuoi.")
                            .setPositiveButton("Elimina", (d, w) -> { Cervello.elimina(this); recreate(); })
                            .setNegativeButton("Annulla", null).show()));
        } else if (av != null && av[2] != android.app.DownloadManager.STATUS_FAILED) {
            String st = av[2] == android.app.DownloadManager.STATUS_PAUSED ? " (in pausa: aspetta il Wi-Fi o la rete)"
                    : av[2] == android.app.DownloadManager.STATUS_PENDING ? " (in attesa)" : "";
            col.addView(button("Scarico l'IA: " + Cervello.dimensione(av[0]) + " di " + Cervello.dimensione(av[1]) + st + "  ↻", v -> recreate()));
            col.addView(button("Annulla lo scaricamento", v -> { Cervello.annullaScaricamento(this); recreate(); }));
        } else {
            if (av != null) Cervello.annullaScaricamento(this);
            col.addView(button((av != null ? "Scaricamento non riuscito: riprova. " : "") + "Scarica l'IA (" + Cervello.NOME + ", 2,5 GB)  ›", v ->
                    new android.app.AlertDialog.Builder(this).setTitle("Intelligenza artificiale sul telefono")
                            .setMessage(Cervello.NOME + " gira tutto sul telefono, senza internet e senza Google. "
                                    + "Pesa circa 2,5 GB e usa la memoria solo mentre la usi (poi la libera). "
                                    + "Aiuta l'assistente quando non capisce una frase e risponde alle domande libere («ehi IA, …»).\n\n"
                                    + "Lo scaricamento continua anche se chiudi Satori.")
                            .setPositiveButton("Solo col Wi-Fi", (d, w) -> { Cervello.scarica(this, true); recreate(); })
                            .setNeutralButton("Anche coi dati", (d, w) -> { Cervello.scarica(this, false); recreate(); })
                            .setNegativeButton("Annulla", null).show()));
        }
    }

    // ------------------------------------------------------------------ Le tue app

    private static final int REQ_POLSO = 15;

    /** L'orologio, tramite Gadgetbridge. */
    private void orologio(LinearLayout col) {
        if (Polso.gadgetbridge(this) == null) return;
        gruppo(col, "orologio");
        interruttore(col, "Aggiorna i dati da solo", Polso.sync(this), (sw, on) -> Polso.setSync(this, on));
        nota(col, "Quando accendi lo schermo, al massimo ogni 15 minuti. In Gadgetbridge serve una volta sola: Impostazioni › Opzioni sviluppatore › API Intenti › «Consenti sincronizzazione attività».");
        interruttore(col, "Meteo sull'orologio", Polso.meteo(this), (sw, on) -> {
            Polso.setMeteo(this, on);
            if (on) new Thread(() -> Polso.mandaMeteo(getApplicationContext())).start();
        });
        nota(col, Glance.city(this).isEmpty() ? "Prima scegli la città, in Schermata di blocco." : "Le previsioni di " + Glance.city(this) + ", ogni mezz'ora circa anche con il telefono in tasca."
                + (Polso.ultimoMeteo(this) == 0 ? "" : " Ultimo invio: " + new java.text.SimpleDateFormat("d/M HH:mm", java.util.Locale.ITALY).format(new java.util.Date(Polso.ultimoMeteo(this))) + "."));
        interruttore(col, "Conti e impegni sull'orologio", Polso.calendario(this), (sw, on) -> {
            if (on && !Polso.permesso(this)) requestPermissions(Polso.PERMESSI, REQ_POLSO);
            else Polso.setCalendario(this, on);
        });
        nota(col, "Satori scrive conti alla rovescia e impegni di Opifex in un calendario «Satori» del telefono. In Gadgetbridge apri le impostazioni dell'orologio e accendi «Sincronizza gli eventi del calendario».");
        col.addView(button("Manda tutto adesso  ›", v -> new Thread(() -> {
            android.content.Context app = getApplicationContext();
            boolean s = Polso.sync(app) && Polso.sincronizza(app, true), m = Polso.mandaMeteo(app), k = Polso.scrivi(app, true);
            runOnUiThread(() -> toast((s ? "Dati richiesti" : "Dati no") + " · " + (m ? "meteo mandato" : "meteo no") + " · " + (k ? "calendario scritto" : "calendario no")));
        }).start()));
    }

    private void collegamenti(LinearLayout col) {
        titolo(col, "Le tue app");
        orologio(col);
        gruppo(col, "opifex");
        col.addView(button(Integrations.opifexToken(this).isEmpty() ? "Codice di Opifex: da inserire  ›" : "Codice di Opifex ✓",
                v -> Integrations.askOpifexToken(this, this::recreate)));
        col.addView(button("Impegni di Opifex nel calendario  ›", v -> Integrations.subscribeOpifexCalendar(this)));
        interruttore(col, "Riquadro di Opifex in home (anelli e cose di oggi)", Prefs.opifexHome(this), (sw, on) -> Prefs.setOpifexHome(this, on));
        nota(col, "Il codice serve per i pensieri veloci, «cose da fare» e «segna come fatto» a voce. Nel riquadro in home tieni premuto un impegno per segnarlo fatto.");
        gruppo(col, "dimmispensa");
        col.addView(button(Collegamenti.dimmispensaCodice(this).isEmpty() ? "Codice di Dimmispensa: da inserire  ›" : "Codice di Dimmispensa ✓",
                v -> Integrations.askDimmispensaKey(this, this::recreate)));
        nota(col, "In home, tieni premuta un'icona accanto all'orologio per dire «finito» o «uno in meno».");
        gruppo(col, "salvadanaio");
        col.addView(button(Collegamenti.salvadanaioCollegato(this) ? "Salvadanaio collegato ✓" : "Collega Salvadanaio  ›",
                v -> Integrations.askSalvadanaio(this, this::recreate)));
        gruppo(col, "linguanki");
        col.addView(button(Collegamenti.linguankiCollegato(this) ? "Linguanki collegato ✓" : "Codice di Linguanki: da inserire  ›",
                v -> Integrations.askLinguanki(this, this::recreate)));
    }

    // ------------------------------------------------------------------ App

    private void app(LinearLayout col) {
        titolo(col, "App");
        String dbl = Prefs.clockDoubleTap(this);
        col.addView(button("Due tocchi sull'orologio: " + (dbl.isEmpty() ? "niente" : Prefs.label(this, dbl)) + "  ›", v -> pickDoubleTap()));
        col.addView(space(10));
        final java.util.Map<String, String> pacchetti = IconPack.installati(this);
        final java.util.List<String> scelte = new java.util.ArrayList<>(pacchetti.keySet());
        scelte.add(0, "");
        String ora = IconPack.scelto(this);
        if (!scelte.contains(ora)) ora = "";
        final String attuale = ora;
        col.addView(button("Pacchetto di icone: " + (attuale.isEmpty() ? "nessuno" : pacchetti.get(attuale))
                + (scelte.size() > 1 ? "  ⇄" : ""), v -> {
            if (scelte.size() <= 1) { toast("Non trovo pacchetti di icone installati"); return; }
            String prossimo = scelte.get((scelte.indexOf(attuale) + 1) % scelte.size());
            IconPack.scegli(this, prossimo);
            Icons.dimentica();
            recreate();
        }));
        nota(col, "Le icone del pacchetto si usano in home e sulla schermata di blocco; le app che il pacchetto non ha restano con la loro icona.");
        interruttore(col, "Icone della home a colori", Prefs.iconeColori(this), (sw, on) -> Prefs.setIconeColori(this, on));
        interruttore(col, "App della home in ordine di colore", Prefs.ordineColori(this), (sw, on) -> Prefs.setOrdineColori(this, on));
        nota(col, "In ordine di colore le icone vanno come un arcobaleno (rosso, arancione, giallo, verde, blu, viola), poi quelle bianche, grigie e nere. Spento: in ordine di nome.");
        col.addView(space(10));
        nota(col, "HOME = tra le icone della home (max " + Prefs.MAX_HOME_APPS + ") · AVVISI = le sue notifiche in home · "
                + "★ = icona sulla schermata di blocco (max " + Prefs.MAX_PINNED + "). Tieni premuta un'app nella home per toglierle internet.");

        LinearLayout header = row();
        header.addView(text("", 12, Prefs.DIM, Prefs.MEDIUM), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(colLabel("HOME"));
        header.addView(colLabel("AVVISI"));
        header.addView(colLabel("★"));
        col.addView(header);

        Map<String, String> webApps = Shortcuts.all(this);
        for (Map.Entry<String, String> w : webApps.entrySet()) addRow(col, w.getKey(), w.getValue() + "  · web", true);
        if (!webApps.isEmpty()) {
            TextView webHint = text("Tieni premuta una web app per toglierla.", 12, Prefs.DIM, Prefs.LIGHT);
            webHint.setPadding(0, 0, 0, dp(10));
            col.addView(webHint);
        }
        for (Map.Entry<String, String> app : launchableApps().entrySet()) addRow(col, app.getKey(), app.getValue(), false);
    }

    private void addRow(LinearLayout col, String key, String label, boolean web) {
        LinearLayout r = row();
        TextView name = text(label, 17, Prefs.FG, Prefs.LIGHT);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        CheckBox ch = checkbox(home.contains(key));
        ch.setOnCheckedChangeListener((cb, on) -> {
            if (on && !home.contains(key) && home.size() >= Prefs.MAX_HOME_APPS) {
                cb.setChecked(false);
                toast("Massimo " + Prefs.MAX_HOME_APPS + " app: è un detox 🙂");
                return;
            }
            if (on) home.add(key); else home.remove(key);
        });
        r.addView(ch, cellParams());

        if (web) {
            r.addView(new android.view.View(this), cellParams()); // le notifiche arrivano dal browser
            name.setOnLongClickListener(v -> {
                home.remove(key);
                Shortcuts.remove(this, key);
                col.removeView(r);
                toast("Tolta");
                return true;
            });
        } else {
            CheckBox cn = checkbox(notif.contains(key));
            cn.setOnCheckedChangeListener((cb, on) -> { if (on) notif.add(key); else notif.remove(key); });
            r.addView(cn, cellParams());
        }
        if (web) {
            r.addView(new android.view.View(this), cellParams());
        } else {
            CheckBox cp = checkbox(Prefs.isPinned(this, key));
            cp.setOnCheckedChangeListener((cb, on) -> {
                java.util.List<String> pins = Prefs.pinned(this);
                if (on && !pins.contains(key)) {
                    if (pins.size() >= Prefs.MAX_PINNED) {
                        cb.setChecked(false);
                        toast("Massimo " + Prefs.MAX_PINNED + " icone sulla schermata di blocco");
                        return;
                    }
                    pins.add(key);
                } else if (!on) {
                    pins.remove(key);
                }
                Prefs.setPinned(this, pins);
            });
            r.addView(cp, cellParams());
        }
        col.addView(r);
    }

    private void styleSwitch(Switch s) {
        s.setTextColor(Prefs.FG);
        s.setTextSize(Prefs.ts(16));
        s.setTypeface(Prefs.REGULAR);
        s.setPadding(dp(14), dp(10), dp(4), dp(10));
    }

    private void askCity(TextView label) {
        android.widget.EditText e = new android.widget.EditText(this);
        e.setHint("es. Milano");
        e.setText(Glance.city(this));
        e.setTextColor(Prefs.FG);
        e.setHintTextColor(Prefs.DIM);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(e, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Città per il meteo")
                .setView(box)
                .setPositiveButton("Cerca", (d, w) -> {
                    String q = e.getText().toString().trim();
                    if (q.isEmpty()) return;
                    new Thread(() -> {
                        String found = Glance.setCity(this, q);
                        runOnUiThread(() -> {
                            if (found == null) { toast("Città non trovata (serve internet)"); return; }
                            label.setText("Meteo: " + found + "  (tocca per cambiare)");
                            toast("Meteo di " + found + " sulla schermata di blocco");
                        });
                    }).start();
                })
                .setNegativeButton("Annulla", null)
                .show();
    }

    private boolean overlayOk() {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // un'altra pagina delle impostazioni può aver cambiato le app: rileggo prima di salvare di nuovo
        home = Prefs.homeApps(this);
        notif = Prefs.notifApps(this);
        if (getIntent().getStringExtra(EXTRA) == null) setContentView(buildUi()); // riassunti aggiornati
        if (lockSwitch != null) lockSwitch.setChecked(Prefs.lockScreen(this) && overlayOk());
    }

    private void setBlackWallpaper() {
        try {
            WallpaperManager wm = WallpaperManager.getInstance(this);
            Bitmap bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
            bmp.eraseColor(Color.BLACK);
            if (Build.VERSION.SDK_INT >= 24) {
                wm.setBitmap(bmp, null, true, WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK);
            } else {
                wm.setBitmap(bmp);
            }
            toast("Sfondo nero impostato");
        } catch (Exception e) {
            toast("Non sono riuscito a cambiare lo sfondo");
        }
    }

    private Map<String, String> launchableApps() {
        PackageManager pm = getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(i, 0);
        List<String[]> pairs = new ArrayList<>();
        for (ResolveInfo ri : list) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            boolean dup = false;
            for (String[] p : pairs) if (p[0].equals(pkg)) { dup = true; break; }
            if (!dup) pairs.add(new String[]{pkg, ri.loadLabel(pm).toString()});
        }
        Collections.sort(pairs, (a, b) -> a[1].toLowerCase(Locale.getDefault()).compareTo(b[1].toLowerCase(Locale.getDefault())));
        Map<String, String> out = new LinkedHashMap<>();
        for (String[] p : pairs) out.put(p[0], p[1]);
        return out;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(2), 0, dp(2));
        return r;
    }

    private TextView colLabel(String s) {
        TextView t = text(s, 11, Prefs.DIM, Prefs.MEDIUM);
        t.setGravity(Gravity.CENTER);
        t.setLayoutParams(cellParams());
        return t;
    }

    private LinearLayout.LayoutParams cellParams() {
        return new LinearLayout.LayoutParams(dp(52), ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private CheckBox checkbox(boolean on) {
        CheckBox c = new CheckBox(this);
        c.setChecked(on);
        c.setGravity(Gravity.CENTER);
        return c;
    }

    private void pickDoubleTap() {
        android.content.Intent main = new android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER);
        java.util.List<android.content.pm.ResolveInfo> all = getPackageManager().queryIntentActivities(main, 0);
        java.util.TreeMap<String, String> m = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (android.content.pm.ResolveInfo r : all) {
            String p = r.activityInfo.packageName;
            if (!p.equals(getPackageName())) m.put(r.loadLabel(getPackageManager()) + " " + p, p);
        }
        final String[] labels = new String[m.size() + 1];
        final String[] pkgs = new String[m.size() + 1];
        labels[0] = "niente";
        pkgs[0] = "";
        int i = 1;
        for (java.util.Map.Entry<String, String> e : m.entrySet()) {
            labels[i] = Prefs.label(this, e.getValue());
            pkgs[i] = e.getValue();
            i++;
        }
        new android.app.AlertDialog.Builder(this, android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Due tocchi sull'orologio aprono…")
                .setItems(labels, (d, w) -> { Prefs.setClockDoubleTap(this, pkgs[w]); recreate(); })
                .show();
    }

    /** Elenco delle app installate: spunta quelle che distraggono. */
    private void scegliDistrattive() {
        android.content.Intent main = new android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER);
        java.util.List<android.content.pm.ResolveInfo> all = getPackageManager().queryIntentActivities(main, 0);
        java.util.TreeMap<String, String> byLabel = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (android.content.pm.ResolveInfo r : all) {
            String p = r.activityInfo.packageName;
            if (p.equals(getPackageName())) continue;
            byLabel.put(String.valueOf(r.loadLabel(getPackageManager())) + "\u0000" + p, p);
        }
        final String[] labels = new String[byLabel.size()];
        final String[] pkgs = new String[byLabel.size()];
        final boolean[] checked = new boolean[byLabel.size()];
        java.util.Set<String> cur = Distrazioni.elenco(this);
        int i = 0;
        for (java.util.Map.Entry<String, String> e : byLabel.entrySet()) {
            labels[i] = e.getKey().substring(0, e.getKey().indexOf('\u0000'));
            pkgs[i] = e.getValue();
            checked[i] = cur.contains(pkgs[i]);
            i++;
        }
        new android.app.AlertDialog.Builder(this, android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("App che distraggono")
                .setMultiChoiceItems(labels, checked, (d, w, on) -> checked[w] = on)
                .setPositiveButton("Salva", (d, w) -> {
                    java.util.Set<String> s = new java.util.HashSet<>();
                    for (int k = 0; k < pkgs.length; k++) if (checked[k]) s.add(pkgs[k]);
                    Distrazioni.setElenco(this, s);
                    recreate();
                })
                .setNegativeButton("Annulla", null)
                .show();
    }
}
