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
        Prefs.setHomeApps(this, home);
        Prefs.setNotifApps(this, notif);
    }

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Prefs.BG);
        LinearLayout col = column();
        scroll.addView(col);

        col.addView(text("Impostazioni", 30, Prefs.FG, Prefs.THIN));
        col.addView(space(16));

        col.addView(button("Accesso alle notifiche  " + (Prefs.listenerEnabled(this) ? "✓" : "— da attivare"), v -> {
            try { startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); }
            catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        }));
        col.addView(button("Usa Satori come schermata Home", v -> {
            try { startActivity(new Intent(Settings.ACTION_HOME_SETTINGS)); }
            catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        }));
        col.addView(button("Sfondo nero (home e schermata di blocco)", v -> setBlackWallpaper()));


        if (!Prefs.netBlocked(this).isEmpty() || NetBlock.running()) {
            col.addView(button("Ridai internet a tutte le app (spegni la VPN di Satori)", v -> {
                NetBlock.stopAll(this);
                toast("Internet di nuovo per tutte le app");
                recreate();
            }));
        }

        Switch bars = new Switch(this);
        bars.setText("Nascondi le barre di sistema");
        bars.setTextColor(Prefs.FG);
        bars.setTextSize(Prefs.ts(16));
        bars.setTypeface(Prefs.REGULAR);
        bars.setChecked(Prefs.hideBars(this));
        bars.setPadding(dp(14), dp(10), dp(4), dp(10));
        bars.setOnCheckedChangeListener((s, on) -> { Prefs.setHideBars(this, on); applyImmersive(); });
        col.addView(bars);
        TextView barsHint = text("Per rivederle per un attimo, scorri dal bordo alto o basso.", 13, Prefs.DIM, Prefs.LIGHT);
        barsHint.setPadding(dp(14), 0, 0, dp(8));
        col.addView(barsHint);

        Switch emoji = new Switch(this);
        emoji.setText("Emoji monocromatiche");
        emoji.setTextColor(Prefs.FG);
        emoji.setTextSize(Prefs.ts(16));
        emoji.setTypeface(Prefs.REGULAR);
        emoji.setChecked(Prefs.monoEmoji(this));
        emoji.setPadding(dp(14), dp(10), dp(4), dp(10));
        emoji.setOnCheckedChangeListener((s, on) -> Prefs.setMonoEmoji(this, on));
        col.addView(emoji);

        if (Svago.active(this)) {
            TextView sv = button(svagoLabel(Svago.interval(this)), null);
            sv.setOnClickListener(v -> sv.setText(svagoLabel(Svago.cycleInterval(this))));
            col.addView(sv);
        }

        Switch lock = new Switch(this);
        lock.setText("Schermata di blocco Satori");
        lock.setTextColor(Prefs.FG);
        lock.setTextSize(Prefs.ts(16));
        lock.setTypeface(Prefs.REGULAR);
        lock.setChecked(Prefs.lockScreen(this) && overlayOk());
        lock.setPadding(dp(14), dp(10), dp(4), dp(10));
        lock.setOnCheckedChangeListener((s, on) -> {
            Prefs.setLockScreen(this, on);
            if (on && !overlayOk()) {
                toast("Attiva \"Mostra sopra altre app\" per Satori, poi torna qui");
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + getPackageName())));
                } catch (Exception ignored) { }
            }
        });
        col.addView(lock);
        lockSwitch = lock;
        TextView lockHint = text("Compare quando spegni lo schermo. Per non avere due blocchi uno sopra l'altro, imposta il blocco schermo di sistema su \"Scorrimento\" o \"Nessuno\".", 13, Prefs.DIM, Prefs.LIGHT);
        lockHint.setPadding(dp(14), 0, 0, dp(12));
        col.addView(lockHint);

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

        // --- schermata di blocco: meteo e prossimo impegno ---
        String cityName = Glance.city(this);
        TextView city = button(cityName.isEmpty() ? "Meteo sulla schermata di blocco: scegli la città" : "Meteo: " + cityName + "  (tocca per cambiare)", null);
        city.setOnClickListener(v -> askCity(city));
        col.addView(city);

        Switch event = new Switch(this);
        event.setText("Prossimo impegno sulla schermata di blocco");
        styleSwitch(event);
        event.setChecked(Glance.eventOn(this) && Glance.calendarGranted(this));
        event.setOnCheckedChangeListener((s, on) -> {
            Glance.setEventOn(this, on);
            if (on && !Glance.calendarGranted(this) && Build.VERSION.SDK_INT >= 23) {
                requestPermissions(new String[]{android.Manifest.permission.READ_CALENDAR}, 6);
            }
        });
        col.addView(event);

        Switch summary = new Switch(this);
        summary.setText("Riepilogo serale alle 21");
        styleSwitch(summary);
        summary.setChecked(Summary.enabled(this));
        summary.setOnCheckedChangeListener((s, on) -> Summary.setEnabled(this, on));
        col.addView(summary);

        col.addView(button(Integrations.opifexToken(this).isEmpty() ? "Codice di Opifex per i pensieri veloci: da inserire" : "Codice di Opifex per i pensieri veloci ✓",
                v -> Integrations.askOpifexToken(this, null)));
        col.addView(button("Impegni di Opifex nel calendario (Etar e schermata di blocco)",
                v -> Integrations.subscribeOpifexCalendar(this)));

        // ultimo pagamento Curve letto (per controllare che il riconoscimento funzioni)
        if (!Curve.lastRaw(this).isEmpty()) {
            TextView cr = text("ultima notifica Curve letta: " + Curve.lastRaw(this).replace('\n', ' '), 12, Prefs.DIM, Prefs.LIGHT);
            cr.setPadding(dp(14), dp(4), 0, dp(8));
            col.addView(cr);
        }

        // doppio tocco sull'orologio
        String dbl = Prefs.clockDoubleTap(this);
        col.addView(button("Doppio tocco sull'orologio: " + (dbl.isEmpty() ? "niente" : Prefs.label(this, dbl)) + "  ›", v -> pickDoubleTap()));

        // Satori come assistente digitale: tasto di accensione tenuto premuto
        boolean isAssistant = false;
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            android.app.role.RoleManager rm = getSystemService(android.app.role.RoleManager.class);
            isAssistant = rm != null && rm.isRoleHeld(android.app.role.RoleManager.ROLE_ASSISTANT);
        }
        col.addView(button(isAssistant ? "Satori è l'assistente digitale ✓" : "Imposta Satori come assistente digitale",
                v -> Assist.openSystemSetting(this)));
        final java.util.List<String> targets = Assist.targets(this);
        final String cur = Assist.target(this);
        col.addView(button("Tasto assistente: apre " + Assist.label(cur) + (targets.size() > 1 ? "  ⇄" : ""), v -> {
            int i = targets.indexOf(cur);
            Assist.setTarget(this, targets.get((i + 1) % targets.size()));
            recreate();
        }));
        col.addView(button("Risposte a voce dell'assistente: " + (Parla.attiva(this) ? "sì" : "no") + "  ⇄", v -> {
            Parla.setAttiva(this, !Parla.attiva(this));
            recreate();
        }));
        if (Whisper.disponibile()) {
            col.addView(button("Riconoscimento vocale: " + (Whisper.attivo(this) ? "Whisper (preciso)" : "Vosk (veloce)") + "  ⇄", v -> {
                Whisper.setAttivo(this, !Whisper.attivo(this));
                recreate();
            }));
        }
        col.addView(button("L'assistente capisce anche l'inglese: " + (VoceModel.inglese(this) ? "sì" : "no") + "  ⇄", v -> {
            VoceModel.setInglese(this, !VoceModel.inglese(this));
            recreate();
        }));
        // intelligenza artificiale sul telefono (llama.cpp)
        if (Cervello.disponibile()) {
            long[] av = Cervello.avanzamento(this);
            if (Cervello.vecchio(this) > 0) {
                col.addView(button("Elimina il modello vecchio (Q8, " + Cervello.dimensione(Cervello.vecchio(this)) + ")", v -> {
                    Cervello.eliminaVecchio(this);
                    recreate();
                }));
            }
            if (Cervello.pronto(this)) {
                col.addView(button("Ricerca su internet per l'IA: " + (Ricerca.attiva(this) ? Ricerca.motore(this) : "spenta") + "  ›",
                        v -> Integrations.askRicerca(this, this::recreate)));
                col.addView(button("Intelligenza artificiale sul telefono: " + (Cervello.attivo(this) ? "attiva" : "spenta") + "  ⇄", v -> {
                    Cervello.setAttivo(this, !Cervello.attivo(this));
                    if (!Cervello.attivo(this)) Cervello.libera();
                    recreate();
                }));
                col.addView(button("Elimina il modello " + Cervello.NOME + " (libera " + Cervello.dimensione(Cervello.file(this).length()) + ")", v ->
                        new android.app.AlertDialog.Builder(this).setTitle("Eliminare il modello?")
                                .setMessage("L'assistente tornerà a capire solo le frasi che conosce. Puoi riscaricarlo quando vuoi.")
                                .setPositiveButton("Elimina", (d, w) -> { Cervello.elimina(this); recreate(); })
                                .setNegativeButton("Annulla", null).show()));
            } else if (av != null && av[2] != android.app.DownloadManager.STATUS_FAILED) {
                String st = av[2] == android.app.DownloadManager.STATUS_PAUSED ? " (in pausa: aspetta il Wi-Fi o la rete)"
                        : av[2] == android.app.DownloadManager.STATUS_PENDING ? " (in attesa)" : "";
                col.addView(button("Scarico l'intelligenza artificiale: " + Cervello.dimensione(av[0]) + " di " + Cervello.dimensione(av[1]) + st
                        + "  ↻", v -> recreate()));
                col.addView(button("Annulla lo scaricamento", v -> { Cervello.annullaScaricamento(this); recreate(); }));
            } else {
                if (av != null) Cervello.annullaScaricamento(this);
                col.addView(button((av != null ? "Scaricamento non riuscito: riprova. " : "") + "Scarica l'intelligenza artificiale (" + Cervello.NOME + ", 2,5 GB)  ›", v ->
                        new android.app.AlertDialog.Builder(this).setTitle("Intelligenza artificiale sul telefono")
                                .setMessage(Cervello.NOME + " gira tutto sul telefono, senza internet e senza Google. "
                                        + "Pesa circa 2,5 GB e usa la memoria solo mentre la usi (poi la libera). "
                                        + "Aiuta l'assistente quando non capisce una frase e risponde alle domande libere («ehi IA, …»). "
                                        + "Risponde in qualche secondo; la prima volta dopo l'apertura un po' di più.\n\n"
                                        + "Lo scaricamento continua anche se chiudi Satori.")
                                .setPositiveButton("Solo col Wi-Fi", (d, w) -> { Cervello.scarica(this, true); recreate(); })
                                .setNeutralButton("Anche coi dati", (d, w) -> { Cervello.scarica(this, false); recreate(); })
                                .setNegativeButton("Annulla", null).show()));
            }
        }
        col.addView(button(Collegamenti.dimmispensaCodice(this).isEmpty() ? "Dimmispensa per l'assistente (scadenze): da collegare  ›" : "Dimmispensa per l'assistente ✓",
                v -> Integrations.askDimmispensaKey(this, this::recreate)));
        col.addView(button(Collegamenti.salvadanaioCollegato(this) ? "Salvadanaio per l'assistente ✓" : "Salvadanaio per l'assistente (quanto ho speso): da collegare  ›",
                v -> Integrations.askSalvadanaio(this, this::recreate)));
        col.addView(button(Collegamenti.linguankiCollegato(this) ? "Linguanki per l'assistente ✓" : "Linguanki per l'assistente (parola del giorno, quiz): da collegare  ›",
                v -> Integrations.askLinguanki(this, this::recreate)));
        col.addView(button("Routine dell'assistente: " + String.join(", ", Routine.nomi(this)) + "  ›", v -> Integrations.editRoutine(this)));
        col.addView(button("Leggi i messaggi nuovi quando hai le cuffie: " + (Cuffie.leggi(this) ? "sì" : "no") + "  ⇄", v -> {
            Cuffie.setLeggi(this, !Cuffie.leggi(this));
            recreate();
        }));
        boolean vol = VolumeKeys.attivo(this);
        col.addView(button(vol ? "Servizio di Satori attivo (volume giù e app che distraggono) ✓" : "Attiva il servizio di Satori (volume giù e app che distraggono)  ›", v -> {
            try { startActivity(new android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
            catch (Exception ignored) { }
        }));
        TextView assistHint = text("In Accessibilità attiva «Satori». Se è grigio, prima vai in "
                + "Impostazioni › App › Satori › ⋮ › «Consenti impostazioni con limitazioni». Funziona a schermo acceso.\n"
                + "Tasto di accensione: scegli Satori come «App assistente digitale», poi in Impostazioni › Sistema › Gesti › "
                + "«Tieni premuto il tasto di accensione» scegli l'assistente digitale invece del menu di spegnimento. "
                + "Funziona anche col tasto delle cuffie tenuto premuto.",
                13, Prefs.DIM, Prefs.LIGHT);
        assistHint.setPadding(dp(14), 0, 0, dp(8));
        col.addView(assistHint);

        // app che distraggono: avviso dopo N minuti, pausa totale con pomodoro e IPERZEN
        col.addView(space(16));
        col.addView(text("App che distraggono", 15, Prefs.DIM, Prefs.LIGHT));
        col.addView(space(6));
        col.addView(button("Avviso sulle app che distraggono: " + (Distrazioni.attivo(this) ? "sì" : "no") + "  ⇄", v -> {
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
        TextView distHint = text("Dopo questo tempo di fila su una di queste app compare un avviso (puoi chiederne altri 5). "
                + "Durante un pomodoro o con IPERZEN non si aprono proprio. Serve il servizio di Satori attivo in Accessibilità.",
                13, Prefs.DIM, Prefs.LIGHT);
        distHint.setPadding(dp(14), 0, 0, dp(8));
        col.addView(distHint);

        col.addView(button("Fatto", v -> finish()));

        col.addView(space(24));
        col.addView(text("Per ogni app scegli:", 15, Prefs.DIM, Prefs.LIGHT));
        col.addView(text("HOME = compare nella lista (max " + Prefs.MAX_HOME_APPS + ")", 15, Prefs.DIM, Prefs.LIGHT));
        col.addView(text("AVVISI = le sue notifiche compaiono in home", 15, Prefs.DIM, Prefs.LIGHT));
        col.addView(text("★ = icona accanto all'orologio (max " + Prefs.MAX_PINNED + ")", 15, Prefs.DIM, Prefs.LIGHT));
        col.addView(space(12));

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

        col.addView(space(28));
        col.addView(text("Consiglio: in Opzioni sviluppatore → \"Simula spazio colore\" → Monocromia, il telefono diventa in scala di grigi ed è molto meno attraente da usare.",
                13, Prefs.DIM, Prefs.LIGHT));
        return scroll;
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
                        toast("Massimo " + Prefs.MAX_PINNED + " icone accanto all'orologio");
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

    private static String svagoLabel(int min) {
        return min <= 0 ? "Promemoria svago: spento" : "Promemoria svago: ogni " + min + " min";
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
