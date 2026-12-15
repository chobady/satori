package it.chobady.satori;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.net.Uri;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Satori invia a sé stesso (127.0.0.1) con il protocollo LocalSend: file, file senza dimensione (chunked), testo. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class LocalSendTest {

    @Test
    public void loopback() throws Exception {
        final Map<String, byte[]> got = new ConcurrentHashMap<>();
        final List<String> texts = new ArrayList<>();
        LocalSend.Listener l = new LocalSend.Listener() {
            @Override public boolean onOffer(LocalSend.Device from, List<LocalSend.Incoming> files) { return true; }
            @Override public void onText(LocalSend.Device from, String text) { texts.add(text); }
            @Override public void onReceived(String name, Uri uri) { }
            @Override public void onDevicesChanged() { }
            @Override public void onStatus(String s) { }
        };
        LocalSend receiver = new LocalSend(RuntimeEnvironment.getApplication(), l, (name, mime, in) -> {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            got.put(name, b.toByteArray());
            return Uri.parse("file:///" + name);
        });
        receiver.startServerOnly();
        Thread.sleep(500);

        LocalSend sender = new LocalSend(RuntimeEnvironment.getApplication(), l, null);
        LocalSend.Device me = new LocalSend.Device();
        me.alias = "loopback";
        me.ip = "127.0.0.1";
        me.port = LocalSend.PORT;
        me.protocol = "http";

        StringBuilder log = new StringBuilder();
        // 1) file con dimensione nota
        byte[] big = new byte[300_000];
        for (int i = 0; i < big.length; i++) big[i] = (byte) (i * 31);
        LocalSend.Outgoing f1 = new LocalSend.Outgoing();
        f1.name = "../foto prova.jpg";
        f1.mime = "image/jpeg";
        f1.bytes = big;
        f1.size = big.length;
        // 2) file senza dimensione: invio "chunked"
        LocalSend.Outgoing f2 = new LocalSend.Outgoing();
        f2.name = "note.pdf";
        f2.mime = "application/pdf";
        f2.bytes = "ciao PDF".getBytes("UTF-8");
        f2.size = -1;
        List<LocalSend.Outgoing> files = new ArrayList<>();
        files.add(f1);
        files.add(f2);
        String r1 = sender.send(me, files);
        log.append("files: ").append(r1).append('\n');

        List<LocalSend.Outgoing> t = new ArrayList<>();
        t.add(LocalSend.text("https://esempio.it"));
        String r2 = sender.send(me, t);
        log.append("text: ").append(r2).append(" -> ").append(texts).append('\n');
        log.append("received: ").append(got.keySet()).append('\n');

        File dir = new File("build/screens");
        dir.mkdirs();
        try (FileWriter w = new FileWriter(new File(dir, "localsend-test.txt"))) { w.write(log.toString()); }

        assertEquals("inviato a loopback", r1);
        assertTrue(java.util.Arrays.equals(big, got.get("foto prova.jpg")));
        assertEquals("ciao PDF", new String(got.get("note.pdf"), "UTF-8"));
        assertEquals("consegnato a loopback", r2);
        assertEquals("https://esempio.it", texts.get(0));
        receiver.stop();
    }
}
