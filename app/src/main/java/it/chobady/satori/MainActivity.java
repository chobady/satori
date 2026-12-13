package it.chobady.satori;

import android.app.Activity;
import android.app.ActivityOptions;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.drawable.GradientDrawable;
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
import android.view.Window;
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
public class MainActivity extends Activity {

    private LinearLayout notifBox;
    private LinearLayout appsBox;
    private TextView battView;
    private final SimpleDateFormat hhmm = new SimpleDateFormat("HH:mm", Locale.getDefault());

    private final BroadcastReceiver battRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { showBattery(i); }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Window w = getWindow();
        w.setStatusBarColor(Prefs.BG);
        w.setNavigationBarColor(Prefs.BG);
        setContentView(buildUi());
    }

    @Override
    protected void onResume() {
        super.onResume();
        NotifService.setOnChange(this::refresh);
        Intent sticky = registerReceiver(battRx, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (sticky != null) showBattery(sticky);
        if (Prefs.listenerEnabled(this) && !NotifService.connected() && Build.VERSION.SDK_INT >= 24) {
            try { NotificationListenerService.requestRebind(new ComponentName(this, NotifService.class)); } catch (Exception ignored) { }
        }
        refresh();
    }

    @Override
    protected void onPause() {
        super.onPause();
        NotifService.setOnChange(null);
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
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("HH:mm");
        clock.setTextSize(72);
        clock.setTypeface(Prefs.THIN);
        clock.setTextColor(Prefs.FG);
        clock.setIncludeFontPadding(false);
        clock.setOnLongClickListener(v -> { startActivity(new Intent(this, SettingsActivity.class)); return true; });
        root.addView(clock);

        LinearLayout sub = new LinearLayout(this);
        sub.setOrientation(LinearLayout.HORIZONTAL);
        TextClock date = new TextClock(this);
        date.setFormat24Hour("EEEE d MMMM");
        date.setFormat12Hour("EEEE d MMMM");
        styleSmall(date, 15);
        sub.addView(date);
        battView = new TextView(this);
        styleSmall(battView, 15);
        sub.addView(battView);
        root.addView(sub);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        notifBox = new LinearLayout(this);
        notifBox.setOrientation(LinearLayout.VERTICAL);
        notifBox.setPadding(0, Prefs.dp(this, 28), 0, Prefs.dp(this, 12));
        scroll.addView(notifBox);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        appsBox = new LinearLayout(this);
        appsBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(appsBox);
        return root;
    }

    private void styleSmall(TextView t, float sp) {
        t.setTextSize(sp);
        t.setTypeface(Prefs.LIGHT);
        t.setTextColor(Prefs.DIM);
    }

    private TextView text(CharSequence s, float sp, int color, android.graphics.Typeface tf) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(tf);
        return t;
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
        List<StatusBarNotification> out = new ArrayList<>();
        if (!NotifService.connected()) return out;
        Set<String> allowed = Prefs.notifApps(this);
        StatusBarNotification[] all = NotifService.current();

        // i gruppi che hanno già notifiche singole: il "riassunto" del gruppo si salta
        Set<String> groupsWithChildren = new HashSet<>();
        for (StatusBarNotification s : all) {
            if ((s.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) == 0 && s.getGroupKey() != null) {
                groupsWithChildren.add(s.getGroupKey());
            }
        }
        for (StatusBarNotification s : all) {
            if (!allowed.contains(s.getPackageName())) continue;
            if (getPackageName().equals(s.getPackageName())) continue;
            Notification n = s.getNotification();
            if ((n.flags & Notification.FLAG_ONGOING_EVENT) != 0) continue;
            if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0 && groupsWithChildren.contains(s.getGroupKey())) continue;
            CharSequence title = n.extras.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence body = n.extras.getCharSequence(Notification.EXTRA_TEXT);
            if (TextUtils.isEmpty(title) && TextUtils.isEmpty(body)) continue;
            out.add(s);
        }
        // WhatsApp prima, poi le più recenti
        Collections.sort(out, (a, b) -> {
            int wa = Boolean.compare(isWhatsApp(b), isWhatsApp(a));
            if (wa != 0) return wa;
            return Long.compare(b.getPostTime(), a.getPostTime());
        });
        return out;
    }

    private static boolean isWhatsApp(StatusBarNotification s) {
        String p = s.getPackageName();
        return Prefs.WHATSAPP.equals(p) || Prefs.WHATSAPP_BIZ.equals(p);
    }

    private void renderNotifications(List<StatusBarNotification> list) {
        notifBox.removeAllViews();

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
        if (list.isEmpty()) {
            notifBox.addView(text("Niente di nuovo.", 16, Prefs.DIM, Prefs.LIGHT));
            return;
        }
        for (StatusBarNotification s : list) {
            View v = notificationView(s);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Prefs.dp(this, 10);
            notifBox.addView(v, lp);
        }
        TextView hint = text("tocca per aprire · tieni premuto per archiviare", 12, Prefs.DIM, Prefs.LIGHT);
        hint.setGravity(Gravity.CENTER_HORIZONTAL);
        hint.setPadding(0, Prefs.dp(this, 4), 0, 0);
        notifBox.addView(hint);
    }

    private GradientDrawable card(boolean highlight) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(highlight ? Prefs.CARD_HI : Prefs.CARD);
        g.setCornerRadius(Prefs.dp(this, 14));
        return g;
    }

    private View notificationView(StatusBarNotification s) {
        Notification n = s.getNotification();
        Bundle ex = n.extras;
        boolean wa = isWhatsApp(s);

        CharSequence title = ex.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence conv = Build.VERSION.SDK_INT >= 24 ? ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) : null;
        String who = !TextUtils.isEmpty(conv) ? conv.toString() : (title != null ? title.toString() : "");
        List<String> lines = extractLines(ex, !TextUtils.isEmpty(conv));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(card(wa));
        int p = Prefs.dp(this, 16);
        box.setPadding(p, Prefs.dp(this, 12), p, Prefs.dp(this, 14));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        TextView whoV = text(who, 17, Prefs.FG, Prefs.MEDIUM);
        whoV.setSingleLine(true);
        whoV.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(whoV, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        String meta = Prefs.label(this, s.getPackageName()) + "  " + hhmm.format(new Date(s.getPostTime()));
        TextView metaV = text(meta, 12, Prefs.DIM, Prefs.LIGHT);
        metaV.setPadding(Prefs.dp(this, 8), 0, 0, 0);
        head.addView(metaV);
        box.addView(head);

        for (String line : lines) {
            TextView l = text(line, 15, Prefs.FG, Prefs.LIGHT);
            l.setMaxLines(3);
            l.setEllipsize(TextUtils.TruncateAt.END);
            l.setPadding(0, Prefs.dp(this, 4), 0, 0);
            box.addView(l);
        }

        final String key = s.getKey();
        box.setOnClickListener(v -> openNotification(s));
        box.setOnLongClickListener(v -> {
            NotifService.dismiss(key);
            v.animate().alpha(0f).setDuration(180).withEndAction(this::refresh).start();
            return true;
        });
        return box;
    }

    /** Estrae il testo: i singoli messaggi per WhatsApp, altrimenti il testo normale. */
    private List<String> extractLines(Bundle ex, boolean isGroupChat) {
        List<String> out = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 24) {
            Parcelable[] msgs = null;
            try { msgs = ex.getParcelableArray(Notification.EXTRA_MESSAGES); } catch (Exception ignored) { }
            if (msgs != null) {
                for (Parcelable pa : msgs) {
                    if (!(pa instanceof Bundle)) continue;
                    Bundle m = (Bundle) pa;
                    CharSequence t = m.getCharSequence("text");
                    if (TextUtils.isEmpty(t)) continue;
                    CharSequence sender = m.getCharSequence("sender");
                    if (sender == null && Build.VERSION.SDK_INT >= 28) {
                        Object person = m.get("sender_person");
                        if (person instanceof android.app.Person) sender = ((android.app.Person) person).getName();
                    }
                    out.add(isGroupChat && !TextUtils.isEmpty(sender) ? sender + ": " + t : t.toString());
                }
            }
        }
        if (out.isEmpty()) {
            CharSequence[] tl = ex.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
            if (tl != null) for (CharSequence c : tl) if (!TextUtils.isEmpty(c)) out.add(c.toString());
        }
        if (out.isEmpty()) {
            CharSequence big = ex.getCharSequence(Notification.EXTRA_BIG_TEXT);
            CharSequence txt = ex.getCharSequence(Notification.EXTRA_TEXT);
            CharSequence use = !TextUtils.isEmpty(big) ? big : txt;
            if (!TextUtils.isEmpty(use)) out.add(use.toString());
        }
        // al massimo gli ultimi 4 messaggi
        if (out.size() > 4) out = new ArrayList<>(out.subList(out.size() - 4, out.size()));
        return out;
    }

    private void openNotification(StatusBarNotification s) {
        Notification n = s.getNotification();
        PendingIntent pi = n.contentIntent;
        if (pi != null) {
            try {
                if (Build.VERSION.SDK_INT >= 34) {
                    ActivityOptions o = ActivityOptions.makeBasic();
                    o.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                    pi.send(this, 0, null, null, null, null, o.toBundle());
                } else {
                    pi.send();
                }
                if ((n.flags & Notification.FLAG_AUTO_CANCEL) != 0) NotifService.dismiss(s.getKey());
                return;
            } catch (Exception ignored) { }
        }
        launch(s.getPackageName());
    }

    private void renderApps(Set<String> withNews) {
        appsBox.removeAllViews();
        List<String> apps = new ArrayList<>();
        for (String pkg : Prefs.homeApps(this)) if (Prefs.launchable(this, pkg)) apps.add(pkg);
        Collections.sort(apps, (a, b) -> Prefs.label(this, a).compareToIgnoreCase(Prefs.label(this, b)));

        if (apps.isEmpty()) {
            appsBox.addView(text("Tieni premuto l'orologio per scegliere le tue app.", 15, Prefs.DIM, Prefs.LIGHT));
            return;
        }
        for (String pkg : apps) {
            String label = Prefs.label(this, pkg).toLowerCase(Locale.getDefault());
            TextView t = text(label + (withNews.contains(pkg) ? "  •" : ""), 26, Prefs.FG, Prefs.LIGHT);
            int v = Prefs.dp(this, 7);
            t.setPadding(0, v, 0, v);
            t.setOnClickListener(x -> launch(pkg));
            appsBox.addView(t);
        }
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
