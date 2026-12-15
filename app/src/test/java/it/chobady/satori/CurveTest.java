package it.chobady.satori;

import android.app.Notification;
import android.content.Context;
import android.os.Process;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileWriter;

/** Riconoscimento dei pagamenti nelle notifiche di Curve (frasi possibili, in italiano e inglese). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class CurveTest {

    private static StatusBarNotification sbn(Context c, int id, String title, String text) {
        Notification n = new Notification.Builder(c, "x").setContentTitle(title).setContentText(text)
                .setSmallIcon(android.R.drawable.ic_dialog_info).build();
        return new StatusBarNotification("com.imaginecurve.curve.prd", "com.imaginecurve.curve.prd", id, null, 0, 0, 0, n,
                Process.myUserHandle(), System.currentTimeMillis() + id * 120_000L);
    }

    @Test
    public void parse() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        String[][] cases = {
                {"Curve", "Hai speso 12,50 € da Esselunga"},
                {"Pagamento effettuato", "€8.40 at TESCO EXPRESS"},
                {"Curve Pay", "You spent €1,234.56 at Apple Store"},
                {"Curve", "Pagamento di 7,20 EUR presso BAR SPORT"},
                {"Esselunga", "12,00 € · Carta MPS"},
                {"Curve", "Rimborso di 5,00 € da Amazon"},
                {"Curve", "Pagamento rifiutato: 30,00 € da Zara"},
        };
        for (int i = 0; i < cases.length; i++) Curve.capture(c, sbn(c, i + 1, cases[i][0], cases[i][1]));
        JSONArray q = Curve.queue(c);
        File dir = new File("build/screens");
        dir.mkdirs();
        try (FileWriter w = new FileWriter(new File(dir, "curve-test.txt"))) { w.write(q.toString(2)); }
        org.junit.Assert.assertEquals(6, q.length());
        org.junit.Assert.assertEquals(12.5, q.getJSONObject(0).getDouble("amount"), 0.001);
        org.junit.Assert.assertEquals(1234.56, q.getJSONObject(2).getDouble("amount"), 0.001);
        org.junit.Assert.assertEquals("in", q.getJSONObject(5).getString("dir"));
    }
}
