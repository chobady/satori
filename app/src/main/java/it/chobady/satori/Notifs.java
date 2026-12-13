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

    static List<StatusBarNotification> visible(Context c) {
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
        // WhatsApp prima, poi le più recenti
        Collections.sort(out, (a, b) -> {
            int wa = Boolean.compare(isWhatsApp(b), isWhatsApp(a));
            if (wa != 0) return wa;
            return Long.compare(b.getPostTime(), a.getPostTime());
        });
        return out;
    }

    /** Nome della chat (gruppo) o del mittente. */
    static String who(StatusBarNotification s) {
        Bundle ex = s.getNotification().extras;
        CharSequence conv = Build.VERSION.SDK_INT >= 24 ? ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) : null;
        if (!TextUtils.isEmpty(conv)) return conv.toString();
        CharSequence title = ex.getCharSequence(Notification.EXTRA_TITLE);
        return title != null ? title.toString() : "";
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
}
