package it.chobady.satori;

import android.app.ActivityOptions;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcelable;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** La home: ora, notifiche essenziali, poche app. Nient'altro. */
public class MainActivity extends Base {

    private LinearLayout notifBox;
    private LinearLayout appsBox;
    private OpifexWidget opifex;
    private DispensaIcone dispensa;
    private TextView battView;
    private TextView statsLine;
    private LinearLayout dock;
    private static boolean askedNotif;
    private final Runnable refresher = this::refresh;
    private final SimpleDateFormat hhmm = new SimpleDateFormat("HH:mm", Locale.getDefault());

    private final BroadcastReceiver battRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { showBattery(i); }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(buildUi());
        handleDockIntent(getIntent());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Pause.active(this) && Pause.openSystemHome(this)) {
            // in pausa: il tasto Home porta al launcher di sistema
            return;
        }
        // IPERZEN non c'è più: se era rimasto acceso col suo Non disturbare, lo spengo
        if (Prefs.sp(this).getBoolean("iperzen", false)) {
            if (Prefs.sp(this).getBoolean("iperzenDnd", false)) NotifService.setFilter(android.service.notification.NotificationListenerService.INTERRUPTION_FILTER_ALL);
            Prefs.sp(this).edit().remove("iperzen").remove("iperzenDnd").apply();
        }
        NotifService.addListener(refresher);
        if (opifex != null) opifex.aggiorna(false);
        if (dispensa != null) dispensa.aggiorna();
        Intent sticky = registerReceiver(battRx, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (sticky != null) showBattery(sticky);
        if (Prefs.listenerEnabled(this) && !NotifService.connected() && Build.VERSION.SDK_INT >= 24) {
            try { NotificationListenerService.requestRebind(new ComponentName(this, NotifService.class)); } catch (Exception ignored) { }
        }
        // dopo un riavvio la VPN delle app senza internet si riaccende da sola
        if (!Prefs.netBlocked(this).isEmpty() && !NetBlock.running() && android.net.VpnService.prepare(this) == null) {
            NetBlock.apply(this);
            notifBox.postDelayed(this::refresh, 500);
        }
        refresh();
        Updater.check(this, false, this::refresh);
        Volti.forseApplica(this);
        // notifiche di Satori (fine del pomodoro, aggiornamenti): chiedo il permesso una volta
        if (Build.VERSION.SDK_INT >= 33 && !askedNotif
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            askedNotif = true;
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 5);
        }
        updateStatsLine();
        renderDock();
    }

    @Override
    protected void onPause() {
        super.onPause();
        NotifService.removeListener(refresher);
        try { unregisterReceiver(battRx); } catch (Exception ignored) { }
    }

    @Override public void onBackPressed() { /* sei già a casa */ }

    // ---------- UI ----------

    private View buildUi() {
        int pad = Prefs.dp(this, 24);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Prefs.BG);
        root.setPadding(pad, Prefs.dp(this, 36), pad, Prefs.dp(this, 20));

        TextClock clock = new TextClock(this);
        View clockView = bigClock(clock, 84);
        clock.setTypeface(Prefs.CLOCK_HOME); // più pieno, come il widget di Opifex
        clock.setLetterSpacing(-0.03f);
        // un tocco: calendario · due tocchi: l'app scelta (es. VaultX) · tenuto premuto: impostazioni
        android.view.GestureDetector clockGestures = new android.view.GestureDetector(this, new android.view.GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(android.view.MotionEvent e) { return true; }
            @Override public boolean onSingleTapConfirmed(android.view.MotionEvent e) { openCalendar(); return true; }
            @Override public boolean onDoubleTap(android.view.MotionEvent e) { openDoubleTapApp(); return true; }
            @Override public void onLongPress(android.view.MotionEvent e) {
                clock.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });
        clock.setOnTouchListener((v, e) -> clockGestures.onTouchEvent(e));
        // in cima: data (con batteria) e statistiche; sotto, l'orologio da solo
        LinearLayout sub = new LinearLayout(this);
        sub.setOrientation(LinearLayout.HORIZONTAL);
        TextClock date = new TextClock(this);
        String df = "EEEE d MMMM";
        date.setFormat24Hour(df);
        date.setFormat12Hour(df);
        styleSmall(date, 15);
        sub.addView(date);
        battView = new TextView(this);
        styleSmall(battView, 15);
        sub.addView(battView);
        // statistiche sulla stessa riga della data; se lo spazio non basta, il testo si rimpicciolisce un po'
        statsLine = new TextView(this);
        styleSmall(statsLine, 15);
        statsLine.setMaxLines(1); // con setSingleLine il testo non si rimpicciolisce e viene tagliato
        statsLine.setVisibility(View.GONE);
        statsLine.setOnClickListener(v -> startActivity(new Intent(this, StatsActivity.class)));
        if (Build.VERSION.SDK_INT >= 26) {
            int max = Math.round(Prefs.sz(15));
            statsLine.setAutoSizeTextTypeUniformWithConfiguration(Math.min(10, max), max, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        }
        sub.addView(statsLine, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(sub);

        // orologio a sinistra; a destra, staccate dal bordo, fino a 4 cose che scadono in Dimmispensa (2×2)
        LinearLayout rigaOra = new LinearLayout(this);
        rigaOra.setOrientation(LinearLayout.HORIZONTAL);
        rigaOra.setGravity(Gravity.CENTER_VERTICAL);
        rigaOra.setBaselineAligned(false); // altrimenti le icone si allineano alla base delle cifre e vengono tagliate
        rigaOra.addView(clockView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        rigaOra.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        dispensa = new DispensaIcone(this);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dl.leftMargin = dp(24);
        dl.rightMargin = dp(12);
        rigaOra.addView(dispensa, dl);
        // la griglia sta al centro delle cifre (il testo ha spazio vuoto sopra e sotto)
        alignToDigits(clock, clockView, dispensa);
        LinearLayout.LayoutParams rol = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rol.topMargin = dp(14);
        root.addView(rigaOra, rol);
        // le cifre grandi hanno un po' di spazio vuoto a sinistra: le sposto perché partano dove partono data e statistiche
        clock.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            CharSequence ora = clock.getText();
            if (ora == null || ora.length() == 0) return;
            android.graphics.Rect bordi = new android.graphics.Rect();
            clock.getPaint().getTextBounds(ora.toString(), 0, 1, bordi);
            float dataInizio = 0;
            if (date.getText() != null && date.getText().length() > 0) {
                android.graphics.Rect bd = new android.graphics.Rect();
                date.getPaint().getTextBounds(date.getText().toString(), 0, 1, bd);
                dataInizio = bd.left;
            }
            clockView.setTranslationX(dataInizio - bordi.left - clock.getPaddingLeft());
        });

        // tutte le notifiche visibili, una sotto l'altra: se sono tante, la home scorre tutta
        // e le app vengono spinte giù
        notifBox = new LinearLayout(this);
        notifBox.setOrientation(LinearLayout.VERTICAL);
        notifBox.setPadding(0, Prefs.dp(this, 28), 0, Prefs.dp(this, 12));
        root.addView(notifBox);
        // spazio elastico: con poche notifiche le app restano in fondo allo schermo
        root.addView(new View(this), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));


        // sopra le app: il riquadro di Opifex (anelli e cose di oggi)
        opifex = new OpifexWidget(this);
        LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        op.topMargin = dp(16);
        op.bottomMargin = dp(10);
        root.addView(opifex, op);

        // in fondo: le icone delle app, 6 sopra e 6 sotto
        appsBox = new LinearLayout(this);
        appsBox.setOrientation(LinearLayout.VERTICAL);
        appsBox.setPadding(0, dp(18), 0, 0);
        root.addView(appsBox);

        // e sotto tutto, al centro: rubrica · strumenti · chiedi
        LinearLayout links = new LinearLayout(this);
        links.setOrientation(LinearLayout.HORIZONTAL);
        links.setGravity(Gravity.CENTER_HORIZONTAL);
        links.setPadding(0, dp(18), 0, 0);
        String[] names = {"rubrica", "strumenti", "chiedi"};
        View.OnClickListener[] acts = {
                v -> startActivity(new Intent(this, ContactsActivity.class)),
                v -> startActivity(new Intent(this, ToolsActivity.class)),
                v -> startActivity(new Intent(this, QuickAskActivity.class))};
        for (int i = 0; i < names.length; i++) {
            TextView l = text(names[i], 15, Prefs.DIM, Prefs.LIGHT);
            l.setOnClickListener(acts[i]);
            l.setPadding(dp(16), dp(6), dp(16), dp(6));
            links.addView(l);
        }
        root.addView(links, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setBackgroundColor(Prefs.BG);
        scroll.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    /** Le app fondamentali accanto all'orologio, icone su base nera. */
    private void renderDock() {
        if (dock == null) return; // in home le icone accanto all'orologio non ci sono più (restano sulla schermata di blocco)
        fillDock(dock, pkg -> {
            // Salvadanaio con pagamenti Curve in coda: si apre su "Nuova spesa" con l'importo già scritto
            if (Prefs.SALVADANAIO.equals(pkg) && Curve.sendToSalvadanaio(this)) return;
            launch(pkg);
        }, pkg -> Integrations.longPress(this, pkg));
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        handleDockIntent(i);
    }

    /** Pressione lunga su un'icona della schermata di blocco: dopo lo sblocco la scorciatoia si apre qui. */
    private void handleDockIntent(Intent i) {
        String pkg = i == null ? null : i.getStringExtra(EXTRA_LONG_PRESS);
        if (pkg == null) return;
        i.removeExtra(EXTRA_LONG_PRESS);
        notifBox.post(() -> Integrations.longPress(this, pkg));
    }

    static final String EXTRA_LONG_PRESS = "dockLongPress";

    /** "oggi 1h 12m · 23 accensioni" sotto la data: tocca per le statistiche. */
    private void updateStatsLine() {
        if (!Stats.granted(this)) { statsLine.setVisibility(View.GONE); return; }
        new Thread(() -> {
            Stats.Day d = Stats.day(this, 0);
            String s = "  ·  " + Stats.fmt(d.screenMs) + (d.screenOns >= 0 ? "  ·  " + d.screenOns + " accensioni" : "");
            runOnUiThread(() -> { statsLine.setText(s); statsLine.setVisibility(View.VISIBLE); });
        }).start();
    }

    private void styleSmall(TextView t, float sp) {
        t.setTextSize(Prefs.sz(sp));
        glow(t);
        t.setTypeface(Prefs.LIGHT);
        t.setTextColor(Prefs.DIM);
    }

    private void showBattery(Intent i) {
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        if (level < 0 || battView == null) return;
        int pct = Math.round(level * 100f / scale);
        boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL;
        battView.setText("  ·  " + pct + "%" + (charging ? " ⚡" : ""));
    }

    // ---------- contenuto ----------

    private void refresh() {
        List<StatusBarNotification> shown = visibleNotifications();
        renderNotifications(shown);
        Set<String> withNews = new HashSet<>();
        for (StatusBarNotification s : shown) withNews.add(s.getPackageName());
        renderApps(withNews);
    }

    private List<StatusBarNotification> visibleNotifications() {
        return Notifs.visible(this);
    }

    private static boolean isWhatsApp(StatusBarNotification s) { return Notifs.isWhatsApp(s); }

    private void renderNotifications(List<StatusBarNotification> list) {
        notifBox.removeAllViews();


        if (Curve.pending(this) > 0 && Prefs.launchable(this, Prefs.SALVADANAIO)) {
            LinearLayout cv = new LinearLayout(this);
            cv.setOrientation(LinearLayout.VERTICAL);
            cv.setBackground(card(true));
            cv.setPadding(dp(16), dp(12), dp(16), dp(14));
            cv.addView(text(Curve.summary(this), 16, Prefs.FG, Prefs.MEDIUM));
            TextView h = text(Curve.pending(this) == 1 ? "tocca per segnarlo come spesa in Salvadanaio"
                    : "tocca per segnarli uno alla volta come spese in Salvadanaio", 12, Prefs.DIM, Prefs.LIGHT);
            h.setPadding(0, dp(3), 0, 0);
            cv.addView(h);
            cv.setOnClickListener(v -> Curve.sendToSalvadanaio(this));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.bottomMargin = dp(14);
            notifBox.addView(cv, clp);
        }

        if (Updater.pendingUrl != null) {
            TextView up = text("aggiornamento disponibile · tocca per installare", 14, Prefs.FG, Prefs.MEDIUM);
            up.setBackground(card(true));
            up.setPadding(dp(16), dp(12), dp(16), dp(12));
            up.setOnClickListener(v -> Updater.install(this));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(14);
            notifBox.addView(up, lp);
        }

        if (!Prefs.listenerEnabled(this)) {
            TextView t = text("Tocca qui per permettere a Satori di leggere le notifiche (serve per vedere i messaggi WhatsApp).",
                    16, Prefs.FG, Prefs.LIGHT);
            t.setBackground(card(false));
            int p = Prefs.dp(this, 16);
            t.setPadding(p, p, p, p);
            t.setOnClickListener(v -> openListenerSettings());
            notifBox.addView(t);
            return;
        }
        if (!NotifService.connected()) {
            notifBox.addView(text("Collegamento alle notifiche…", 15, Prefs.DIM, Prefs.LIGHT));
            return;
        }
        if (list.isEmpty()) return; // nessuna notifica: niente riquadro
        // niente blocco: righe libere, separate da una linea sottile
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(0, 0, 0, dp(6));
        TextView ht = text("NOTIFICHE  ·  " + list.size(), 11, Prefs.DIM, Prefs.MEDIUM);
        ht.setLetterSpacing(0.14f);
        head.addView(ht, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        panel.addView(head);

        for (int i = 0; i < list.size(); i++) {
            View sep = new View(this);
            sep.setBackgroundColor(0xFF2A2A2A);
            panel.addView(sep, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1) / 2 + 1)));
            panel.addView(notificationView(list.get(i)));
        }
        View fine = new View(this);
        fine.setBackgroundColor(0xFF2A2A2A);
        panel.addView(fine, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1) / 2 + 1)));
        notifBox.addView(panel);
        TextView hint = text("tocca per leggere e rispondere · tieni premuto per archiviare", 11, 0xFF5A5A5A, Prefs.LIGHT);
        hint.setGravity(Gravity.CENTER_HORIZONTAL);
        hint.setPadding(0, dp(8), 0, 0);
        notifBox.addView(hint);
    }

    private View notificationView(StatusBarNotification s) {
        Notification n = s.getNotification();
        Bundle ex = n.extras;
        boolean wa = isWhatsApp(s);

        CharSequence title = ex.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence conv = Build.VERSION.SDK_INT >= 24 ? ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) : null;
        String who = Emoji.togli(!TextUtils.isEmpty(conv) ? conv.toString() : (title != null ? title.toString() : ""));
        List<String> lines = Notifs.lines(ex, !TextUtils.isEmpty(conv), 4);

        // riga: foto (o icona dell'app) · nome, app e ora · messaggi
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setPadding(0, dp(12), 0, dp(13));
        // tocco: un velo chiaro che si accende sotto il dito
        android.graphics.drawable.GradientDrawable mask = new android.graphics.drawable.GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        box.setForeground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x22FFFFFF), null, mask));

        box.addView(avatar(s), new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(14), 0, 0, 0);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView whoV = text(who, 16, Prefs.FG, Prefs.MEDIUM);
        whoV.setSingleLine(true);
        whoV.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(whoV, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        int count = Notifs.count(s);
        if (count > 1) {
            // quanti messaggi: una pillola bianca col numero
            TextView pill = text(String.valueOf(count), 11, Prefs.BG, Prefs.MEDIUM);
            android.graphics.drawable.GradientDrawable pg = new android.graphics.drawable.GradientDrawable();
            pg.setColor(Prefs.FG);
            pg.setCornerRadius(dp(10));
            pill.setBackground(pg);
            pill.setGravity(Gravity.CENTER);
            pill.setMinWidth(dp(20));
            pill.setPadding(dp(6), dp(1), dp(6), dp(1));
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            plp.leftMargin = dp(8);
            head.addView(pill, plp);
        }
        String app = wa ? "" : Prefs.label(this, s.getPackageName()).toLowerCase(Locale.getDefault()) + "  ·  ";
        TextView metaV = text(app + hhmm.format(new Date(s.getPostTime())), 12, 0xFF6E6E6E, Prefs.LIGHT);
        metaV.setPadding(dp(8), 0, 0, 0);
        head.addView(metaV);
        body.addView(head);

        for (int i = 0; i < lines.size(); i++) {
            TextView l = text(lines.get(i), 14, i == lines.size() - 1 ? 0xFFC8C8C8 : 0xFF8F8F8F, Prefs.LIGHT);
            l.setMaxLines(2);
            l.setEllipsize(TextUtils.TruncateAt.END);
            l.setPadding(0, dp(3), 0, 0);
            body.addView(l);
        }
        box.addView(body, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final String key = s.getKey();
        box.setOnClickListener(v -> {
            if (Notifs.replyAction(n) != null || Notifs.readAction(n) != null) {
                startActivity(new Intent(this, ReplyActivity.class).putExtra(ReplyActivity.EXTRA_KEY, s.getKey()));
            } else {
                openNotification(s);
            }
        });
        box.setOnLongClickListener(v -> {
            NotifService.dismiss(key);
            v.animate().alpha(0f).setDuration(180).withEndAction(this::refresh).start();
            return true;
        });
        return box;
    }

    /**
     * Foto della persona (es. il contatto WhatsApp che ti scrive) con la piccola icona dell'app
     * nell'angolo; se la notifica non ha una foto, l'icona dell'app su base nera.
     */
    private View avatar(StatusBarNotification s) {
        android.widget.FrameLayout f = new android.widget.FrameLayout(this);
        android.graphics.drawable.Drawable photo = null;
        try {
            android.graphics.drawable.Icon li = s.getNotification().getLargeIcon();
            if (li != null) photo = li.loadDrawable(this);
        } catch (Exception ignored) { }
        android.widget.ImageView main = new android.widget.ImageView(this);
        main.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        if (photo != null) {
            main.setImageDrawable(photo);
            main.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View v, android.graphics.Outline o) {
                    o.setOval(0, 0, v.getWidth(), v.getHeight());
                }
            });
            main.setClipToOutline(true);
            f.addView(main, new android.widget.FrameLayout.LayoutParams(dp(44), dp(44)));
            android.graphics.drawable.Drawable badge = Icons.tonda(this, s.getPackageName(), dp(18), true);
            if (badge != null) {
                android.widget.ImageView b = new android.widget.ImageView(this);
                b.setImageDrawable(badge);
                f.addView(b, new android.widget.FrameLayout.LayoutParams(dp(18), dp(18), Gravity.END | Gravity.BOTTOM));
            }
        } else {
            android.graphics.drawable.Drawable app = Icons.tonda(this, s.getPackageName(), dp(44), true);
            if (app != null) {
                main.setImageDrawable(app);
                // icona dell'app a colori, come quelle in fondo alla home, dentro un cerchio con un bordo sottile
                android.graphics.drawable.GradientDrawable anello = new android.graphics.drawable.GradientDrawable();
                anello.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                anello.setStroke(Math.max(1, dp(1)), 0xFF2E2E2E);
                f.setForeground(anello);
            } else {
                // niente icona: un cerchio con l'iniziale dell'app
                String l = Prefs.label(this, s.getPackageName());
                TextView ini = text(l.isEmpty() ? "·" : l.substring(0, 1).toUpperCase(Locale.getDefault()), 18, Prefs.FG, Prefs.LIGHT);
                ini.setGravity(Gravity.CENTER);
                android.graphics.drawable.GradientDrawable c = new android.graphics.drawable.GradientDrawable();
                c.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                c.setColor(0xFF1E1E1E);
                c.setStroke(Math.max(1, dp(1)), 0xFF2E2E2E);
                ini.setBackground(c);
                f.addView(ini, new android.widget.FrameLayout.LayoutParams(dp(44), dp(44)));
                return f;
            }
            f.addView(main, new android.widget.FrameLayout.LayoutParams(dp(44), dp(44)));
        }
        return f;
    }

    private void openNotification(StatusBarNotification s) {
        Notification n = s.getNotification();
        if (Notifs.open(this, s)) {
            if ((n.flags & Notification.FLAG_AUTO_CANCEL) != 0) NotifService.dismiss(s.getKey());
            return;
        }
        launch(s.getPackageName());
    }

    /**
     * Le app della home: fino a 12 icone rotonde, 6 sopra e 6 sotto, alla stessa distanza, in fondo allo schermo
     * (così sopra resta spazio per le notifiche). In ordine di colore, come un arcobaleno, o di nome.
     */
    private void renderApps(Set<String> withNews) {
        appsBox.removeAllViews();
        List<String> apps = new ArrayList<>();
        for (String key : Prefs.homeApps(this)) if (entryOk(key)) apps.add(key);
        if (Prefs.ordineColori(this)) {
            java.util.Map<String, Float> tinte = new java.util.HashMap<>();
            for (String k : apps) {
                String pk = Shortcuts.isShortcut(k) ? Shortcuts.pkg(this, k) : k;
                tinte.put(k, pk == null ? 999f : Icons.tinta(this, pk));
            }
            Collections.sort(apps, (a, b) -> {
                int c = Float.compare(tinte.get(a), tinte.get(b));
                return c != 0 ? c : entryLabel(a).compareToIgnoreCase(entryLabel(b));
            });
        } else {
            Collections.sort(apps, (a, b) -> entryLabel(a).compareToIgnoreCase(entryLabel(b)));
        }

        if (apps.isEmpty()) {
            appsBox.addView(text("Tieni premuto l'orologio per scegliere le tue app.", 15, Prefs.DIM, Prefs.LIGHT));
            return;
        }
        Set<String> offline = NetBlock.running() ? Prefs.netBlocked(this) : new HashSet<>();
        boolean colori = Prefs.iconeColori(this);
        int lato = dp(46);
        LinearLayout fila = null;
        for (int i = 0; i < apps.size(); i++) {
            String key = apps.get(i);
            if (i % 6 == 0) {
                fila = new LinearLayout(this);
                fila.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) fp.topMargin = dp(16);
                appsBox.addView(fila, fp);
            }
            String pk = Shortcuts.isShortcut(key) ? Shortcuts.pkg(this, key) : key;
            android.graphics.drawable.Drawable d = pk == null ? null : Icons.tonda(this, pk, lato, colori);
            android.widget.FrameLayout cella = new android.widget.FrameLayout(this);
            View icona;
            if (d != null) {
                android.widget.ImageView iv = new android.widget.ImageView(this);
                iv.setImageDrawable(d);
                icona = iv;
            } else {
                TextView t = text(entryLabel(key).substring(0, 1).toUpperCase(Locale.getDefault()), 18, Prefs.FG, Prefs.LIGHT);
                t.setGravity(Gravity.CENTER);
                android.graphics.drawable.GradientDrawable cerchio = new android.graphics.drawable.GradientDrawable();
                cerchio.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                cerchio.setColor(0xFF161616);
                cerchio.setStroke(Math.max(1, dp(1)), Prefs.RING);
                t.setBackground(cerchio);
                icona = t;
            }
            icona.setContentDescription(entryLabel(key));
            cella.addView(icona, new android.widget.FrameLayout.LayoutParams(lato, lato, Gravity.CENTER));
            if (withNews.contains(key)) {
                // un puntino bianco: ci sono notifiche nuove
                View punto = new View(this);
                android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
                g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                g.setColor(Prefs.FG);
                g.setStroke(Math.max(1, dp(2)), Prefs.BG);
                punto.setBackground(g);
                android.widget.FrameLayout.LayoutParams pp = new android.widget.FrameLayout.LayoutParams(dp(13), dp(13), Gravity.CENTER);
                pp.leftMargin = lato / 2 - dp(4);
                pp.topMargin = -lato / 2 + dp(4);
                cella.addView(punto, pp);
            }
            if (offline.contains(key)) cella.setAlpha(0.4f);
            if (!Shortcuts.isShortcut(key)) cella.setOnLongClickListener(x -> { toggleNet(key); return true; });
            cella.setOnClickListener(x -> openEntry(key));
            fila.addView(cella, new LinearLayout.LayoutParams(0, lato + dp(4), 1f));
        }
        // l'ultima fila incompleta: celle vuote, così le icone restano in colonna
        if (fila != null) for (int k = apps.size() % 6; k > 0 && k < 6; k++) fila.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
    }

    private static final int REQ_VPN = 4711;
    private String pendingNetPkg;

    /** Tieni premuto sul nome: l'app resta senza internet finché non tieni premuto di nuovo. */
    private void toggleNet(String pkg) {
        Set<String> blocked = Prefs.netBlocked(this);
        String name = Prefs.label(this, pkg);
        boolean wasOff = blocked.contains(pkg) && NetBlock.running();
        if (wasOff) blocked.remove(pkg); else blocked.add(pkg);
        Prefs.setNetBlocked(this, blocked);
        if (!wasOff) {
            Intent consent = android.net.VpnService.prepare(this);
            if (consent != null) {
                // la prima volta Android chiede di permettere la "VPN" di Satori
                pendingNetPkg = pkg;
                try { startActivityForResult(consent, REQ_VPN); return; }
                catch (Exception e) {
                    blocked.remove(pkg);
                    Prefs.setNetBlocked(this, blocked);
                    toast("Android non permette a Satori di creare la VPN");
                    return;
                }
            }
        }
        NetBlock.apply(this);
        toast(wasOff ? name + " ha di nuovo internet" : name + " senza internet · tieni premuto di nuovo per ridarglielo");
        notifBox.postDelayed(this::refresh, 500);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_VPN) return;
        String pkg = pendingNetPkg;
        pendingNetPkg = null;
        if (res == RESULT_OK) {
            NetBlock.apply(this);
            if (pkg != null) toast(Prefs.label(this, pkg) + " senza internet · tieni premuto di nuovo per ridarglielo");
        } else if (pkg != null) {
            Set<String> blocked = Prefs.netBlocked(this);
            blocked.remove(pkg);
            Prefs.setNetBlocked(this, blocked);
            toast("Serve il permesso VPN per togliere internet alle app");
        }
        notifBox.postDelayed(this::refresh, 500);
    }

    // una voce della home è un'app (pacchetto) o una web app/scorciatoia ("sc:…")
    private boolean entryOk(String key) {
        return Shortcuts.isShortcut(key) ? Shortcuts.exists(this, key) : Prefs.launchable(this, key);
    }

    private String entryLabel(String key) {
        return Shortcuts.isShortcut(key) ? Shortcuts.label(this, key) : Prefs.label(this, key);
    }

    private void openEntry(String key) {
        if (Shortcuts.isShortcut(key)) Shortcuts.launch(this, key); else launch(key);
    }

    /**
     * Tocco sull'orologio: apre l'app calendario (oggi).
     * GrapheneOS ha solo il "motore" del calendario, senza un'app vera: serve installarne una (es. Etar).
     * Per questo scelgo solo app calendario con un'icona nel launcher, scartando quella nascosta di sistema.
     */
    private void openCalendar() {
        android.net.Uri today = android.provider.CalendarContract.CONTENT_URI.buildUpon()
                .appendPath("time").appendPath(Long.toString(System.currentTimeMillis())).build();
        Intent view = new Intent(Intent.ACTION_VIEW, today);
        String best = null;
        try {
            for (android.content.pm.ResolveInfo ri : getPackageManager().queryIntentActivities(view, 0)) {
                String pkg = ri.activityInfo.packageName;
                if (!Prefs.launchable(this, pkg)) continue; // calendario di sistema senza interfaccia: no
                if (best == null || "ws.xsoh.etar".equals(pkg)) best = pkg;
            }
        } catch (Exception ignored) { }
        if (best == null) {
            Toast.makeText(this, "Nessuna app calendario: installa Etar (F-Droid) o un altro calendario", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            startActivity(view.setPackage(best).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            launch(best);
        }
    }

    /** Due tocchi sull'orologio: l'app scelta nelle Impostazioni (di base VaultX, se c'è). */
    private void openDoubleTapApp() {
        String pkg = Prefs.clockDoubleTap(this);
        if (pkg.isEmpty()) return;
        if (!Prefs.launchable(this, pkg)) { toast("scegli l'app nelle Impostazioni › doppio tocco"); return; }
        launch(pkg);
    }

    private void launch(String pkg) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) { Toast.makeText(this, "App non trovata", Toast.LENGTH_SHORT).show(); return; }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
    }

    private void openListenerSettings() {
        try {
            startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }
}
