package it.chobady.satori;

import static org.junit.Assert.*;

import android.app.Notification;
import android.content.Context;
import android.os.Bundle;
import android.os.Process;
import android.service.notification.StatusBarNotification;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.time.LocalTime;
import java.util.Arrays;
import java.util.HashSet;

/** Chi passa e chi aspetta, con notifiche finte. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class OndateTest {
    private final Context c = RuntimeEnvironment.getApplication();

    private StatusBarNotification n(String pkg, int id, String chi, boolean gruppo, String cat) {
        Bundle b = new Bundle();
        b.putBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, gruppo);
        if (gruppo) b.putCharSequence(Notification.EXTRA_CONVERSATION_TITLE, chi);
        Notification.Builder x = new Notification.Builder(c, "x").setContentTitle(chi).setContentText("ciao").addExtras(b);
        if (cat != null) x.setCategory(cat);
        return new StatusBarNotification(pkg, pkg, id, null, 1000, 0, 0, x.build(), Process.myUserHandle(), System.currentTimeMillis());
    }

    @After public void via() { NotifService.demo = null; }

    @Test public void chiPassa() {
        int m = LocalTime.now().toSecondOfDay() / 60;
        int a = (m + 300) % 1440, b = (m + 360) % 1440, prima = (m + 1200) % 1440, dopo = (m + 1230) % 1440;
        Prefs.sp(c).edit().putBoolean("init", true).putStringSet("notif", new HashSet<>(Arrays.asList("com.whatsapp", "app.banca", "app.giochi")))
                .putBoolean("ondate", true).putString("ondateOre", a + "-" + b + "," + prima + "-" + dopo)
                .putStringSet("ondateChi", new HashSet<>(Arrays.asList("Mamma ❤️")))
                .putStringSet("ondateGruppi", new HashSet<>(Arrays.asList("Famiglia")))
                .putStringSet("ondateApp", new HashSet<>(Arrays.asList("app.banca"))).commit();
        NotifService.demo = new StatusBarNotification[]{
                n("com.whatsapp", 1, "mamma", false, null), n("com.whatsapp", 2, "Mario", false, null),
                n("com.whatsapp", 3, "Famiglia (2 messaggi)", true, null), n("com.whatsapp", 4, "Mamma", true, null),
                n("com.whatsapp", 5, "Luca", false, Notification.CATEGORY_CALL),
                n("app.banca", 6, "Codice", false, null), n("app.giochi", 7, "Torna a giocare", false, null)};
        HashSet<Integer> v = new HashSet<>();
        for (StatusBarNotification s : Notifs.visible(c)) v.add(s.getId());
        assertEquals(new HashSet<>(Arrays.asList(1, 3, 5, 6)), v);
        assertEquals(3, Ondate.inAttesa(c));

        // comincia il blocco: si vede tutto
        Prefs.sp(c).edit().putString("ondateOre", ((m + 1430) % 1440) + "-" + ((m + 20) % 1440)).commit();
        assertEquals(7, Notifs.visible(c).size());
        assertEquals(0, Ondate.inAttesa(c));

        // spente, o senza orari: niente aspetta
        Prefs.sp(c).edit().putString("ondateOre", "").commit();
        assertEquals(7, Notifs.visible(c).size());
    }
}
