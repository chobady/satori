package it.chobady.satori;

import android.app.Notification;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Quali notifiche mostrare (home e schermata di blocco). */
final class Notifs {

    private Notifs() { }

    static boolean isWhatsApp(StatusBarNotification s) {
        String p = s.getPackageName();
        return Prefs.WHATSAPP.equals(p) || Prefs.WHATSAPP_BIZ.equals(p);
    }

    /** Quelle da mostrare adesso: senza quelle che aspettano la prossima ondata. */
    static List<StatusBarNotification> visible(Context c) {
        List<StatusBarNotification> l = tutte(c);
        long g = Ondate.soglia(c);
        if (g != Long.MAX_VALUE) l.removeIf(s -> s.getPostTime() > g && !Ondate.passa(c, s));
        return l;
    }

    static List<StatusBarNotification> tutte(Context c) {
        List<StatusBarNotification> out = new ArrayList<>();
        if (!NotifService.connected()) return out;
        Set<String> allowed = Prefs.notifApps(c);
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
            if (c.getPackageName().equals(s.getPackageName())) continue;
            Notification n = s.getNotification();
            if ((n.flags & Notification.FLAG_ONGOING_EVENT) != 0) continue;
            if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0 && groupsWithChildren.contains(s.getGroupKey())) continue;
            CharSequence title = n.extras.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence body = n.extras.getCharSequence(Notification.EXTRA_TEXT);
            if (TextUtils.isEmpty(title) && TextUtils.isEmpty(body)) continue;
            out.add(s);
        }
        // WhatsApp prima, poi le app fondamentali (es. promemoria Opifex), poi le più recenti
        final java.util.List<String> pinned = Prefs.pinned(c);
        Collections.sort(out, (a, b) -> {
            int wa = Boolean.compare(isWhatsApp(b), isWhatsApp(a));
            if (wa != 0) return wa;
            int pn = Boolean.compare(pinned.contains(b.getPackageName()), pinned.contains(a.getPackageName()));
            if (pn != 0) return pn;
            return Long.compare(b.getPostTime(), a.getPostTime());
        });
        return out;
    }

    /** Nome della chat (gruppo) o del mittente. */
    static String who(StatusBarNotification s) {
        Bundle ex = s.getNotification().extras;
        CharSequence conv = Build.VERSION.SDK_INT >= 24 ? ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) : null;
        if (!TextUtils.isEmpty(conv)) return Emoji.togli(conv.toString());
        CharSequence title = ex.getCharSequence(Notification.EXTRA_TITLE);
        return title != null ? Emoji.togli(title.toString()) : "";
    }

    /** Il testo: i singoli messaggi (WhatsApp), altrimenti il testo normale. Ultimi "max". */
    static List<String> lines(Bundle ex, boolean isGroupChat, int max) {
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
        if (out.size() > max) out = new ArrayList<>(out.subList(out.size() - max, out.size()));
        return out;
    }

    /** L'azione "Rispondi" della notifica, se c'è. */
    static Notification.Action replyAction(Notification n) {
        if (n.actions == null) return null;
        Notification.Action any = null;
        for (Notification.Action a : n.actions) {
            if (a == null || a.actionIntent == null) continue;
            android.app.RemoteInput[] ri = a.getRemoteInputs();
            if (ri == null || ri.length == 0) continue;
            if (Build.VERSION.SDK_INT >= 28 && a.getSemanticAction() == Notification.Action.SEMANTIC_ACTION_REPLY) return a;
            if (any == null) any = a;
        }
        return any;
    }

    /** L'azione "Segna come letto", se c'è. */
    static Notification.Action readAction(Notification n) {
        if (n.actions == null) return null;
        for (Notification.Action a : n.actions) {
            if (a == null || a.actionIntent == null) continue;
            if (Build.VERSION.SDK_INT >= 28 && a.getSemanticAction() == Notification.Action.SEMANTIC_ACTION_MARK_AS_READ) return a;
            String t = a.title != null ? a.title.toString().toLowerCase() : "";
            if (t.contains("letto") || t.contains("read")) return a;
        }
        return null;
    }

    /** Quanti messaggi contiene la notifica (almeno 1). */
    static int count(StatusBarNotification s) {
        if (Build.VERSION.SDK_INT >= 24) {
            try {
                Parcelable[] m = s.getNotification().extras.getParcelableArray(Notification.EXTRA_MESSAGES);
                if (m != null && m.length > 0) return m.length;
            } catch (Exception ignored) { }
        }
        return 1;
    }

    /**
     * Apre l'app sulla conversazione della notifica. Prima la "scorciatoia della conversazione"
     * (WhatsApp la mette in ogni chat; Satori, essendo il launcher, la può aprire sempre), poi il
     * tocco normale della notifica, poi l'app. true se qualcosa è partito.
     */
    static boolean open(android.app.Activity a, android.service.notification.StatusBarNotification sbn) {
        android.app.Notification n = sbn.getNotification();
        if (android.os.Build.VERSION.SDK_INT >= 26 && n.getShortcutId() != null) {
            try {
                android.content.pm.LauncherApps la = (android.content.pm.LauncherApps) a.getSystemService(android.content.Context.LAUNCHER_APPS_SERVICE);
                if (la != null && la.hasShortcutHostPermission()) {
                    la.startShortcut(sbn.getPackageName(), n.getShortcutId(), null, null, sbn.getUser());
                    return true;
                }
            } catch (Exception ignored) { }
        }
        android.app.PendingIntent pi = n.contentIntent;
        if (pi != null) {
            try {
                if (android.os.Build.VERSION.SDK_INT >= 34) {
                    android.app.ActivityOptions o = android.app.ActivityOptions.makeBasic();
                    o.setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                    pi.send(a, 0, null, null, null, null, o.toBundle());
                } else {
                    pi.send();
                }
                return true;
            } catch (Exception ignored) { }
        }
        android.content.Intent i = a.getPackageManager().getLaunchIntentForPackage(sbn.getPackageName());
        if (i == null) return false;
        a.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        return true;
    }
}
