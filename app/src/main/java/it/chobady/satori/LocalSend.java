package it.chobady.satori;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.MulticastSocket;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * Un piccolo LocalSend dentro Satori (protocollo pubblico v2: github.com/localsend/protocol).
 * Si fa trovare dagli altri LocalSend della stessa rete Wi-Fi (Mac, PC, telefoni),
 * riceve file e testi e li invia. Solo rete locale: niente passa da internet.
 *
 * Satori parla in HTTP semplice (fingerprint casuale); verso chi usa HTTPS (il LocalSend
 * del Mac di solito) si collega accettando il suo certificato autofirmato, come fa LocalSend.
 */
final class LocalSend {

    static final int PORT = 53317;
    static final String GROUP = "224.0.0.167";
    private static final String API = "/api/localsend/v2/";

    interface Listener {
        /** Qualcuno vuole mandare dei file: true = accetta. Chiamato fuori dal thread UI, può bloccare. */
        boolean onOffer(Device from, List<Incoming> files);
        /** Messaggio di testo ricevuto (niente file). */
        void onText(Device from, String text);
        void onReceived(String name, Uri uri);
        void onDevicesChanged();
        void onStatus(String s);
    }

    /** Dove finiscono i file ricevuti (nei test: una cartella qualsiasi). */
    interface Sink {
        Uri save(String name, String mime, InputStream in) throws IOException;
    }

    static final class Device {
        String alias = "", model = "", type = "", fingerprint = "", ip = "", protocol = "https";
        int port = PORT;
        long seen;

        String label() {
            String m = model == null || model.isEmpty() || "null".equals(model) ? "" : "  ·  " + model;
            return alias + m;
        }
    }

    static final class Incoming {
        String id, name, type, preview, token;
        long size;
        boolean done;
    }

    static final class Outgoing {
        String id = UUID.randomUUID().toString(), name, mime = "application/octet-stream", preview;
        long size = -1;
        Uri uri;
        byte[] bytes;
    }

    private final Context ctx;
    private final Listener listener;
    private final Sink sink;
    final String fingerprint, alias;
    final Map<String, Device> devices = new ConcurrentHashMap<>();

    private volatile boolean running;
    /** true quando il server è davvero in ascolto sulla porta. */
    volatile boolean listening;
    private ServerSocket server;
    private MulticastSocket mcast;
    private WifiManager.MulticastLock lock;

    private volatile String sessionId, sessionIp;
    private final Map<String, Incoming> session = new ConcurrentHashMap<>();

    LocalSend(Context ctx, Listener listener, Sink sink) {
        this.ctx = ctx.getApplicationContext();
        this.listener = listener;
        this.sink = sink != null ? sink : this::saveToDownloads;
        android.content.SharedPreferences sp = this.ctx.getSharedPreferences("localsend", Context.MODE_PRIVATE);
        String fp = sp.getString("fingerprint", "");
        if (fp.isEmpty()) {
            fp = UUID.randomUUID().toString().replace("-", "");
            sp.edit().putString("fingerprint", fp).apply();
        }
        fingerprint = fp;
        alias = "Satori";
    }

    // ------------------------------------------------------------------ avvio / stop

    void start() {
        if (running) return;
        running = true;
        Thread s = new Thread(this::serverLoop, "localsend-server");
        s.setDaemon(true);
        s.start();
        Thread m = new Thread(this::multicastLoop, "localsend-multicast");
        m.setDaemon(true);
        m.start();
        new Thread(() -> {
            sleep(400);
            search();
        }).start();
    }

    void stop() {
        running = false;
        try { if (server != null) server.close(); } catch (Exception ignored) { }
        try { if (mcast != null) mcast.close(); } catch (Exception ignored) { }
        try { if (lock != null && lock.isHeld()) lock.release(); } catch (Exception ignored) { }
    }

    /** Annuncio sulla rete e, se nessuno risponde, giro di tutti gli indirizzi del Wi-Fi. */
    void search() {
        new Thread(() -> {
            for (int i = 0; i < 3 && running; i++) {
                announce();
                sleep(700);
            }
            sleep(1200);
            if (running && devices.isEmpty()) scanSubnet();
        }, "localsend-search").start();
    }

    private void announce() {
        try {
            byte[] b = info(true).toString().getBytes(StandardCharsets.UTF_8);
            DatagramPacket p = new DatagramPacket(b, b.length, InetAddress.getByName(GROUP), PORT);
            List<java.net.NetworkInterface> nis = localInterfaces();
            try (MulticastSocket t = new MulticastSocket()) {
                if (nis.isEmpty()) t.send(p);
                // un annuncio per ogni rete (Wi-Fi, hotspot…): altrimenti uscirebbe solo da una
                for (java.net.NetworkInterface ni : nis) {
                    try { t.setNetworkInterface(ni); t.send(p); } catch (Exception ignored) { }
                }
            }
        } catch (Exception ignored) { }
    }

    /** Metodo "di riserva" del protocollo: chiede /register a ogni indirizzo delle reti locali. */
    private void scanSubnet() {
        List<String> bases = subnetBases();
        if (bases.isEmpty()) { listener.onStatus("nessuna rete locale: accendi il Wi-Fi o l'hotspot"); return; }
        listener.onStatus("cerco nella rete…");
        ExecutorService pool = Executors.newFixedThreadPool(48);
        byte[] body = info(null).toString().getBytes(StandardCharsets.UTF_8);
        for (String base : bases) for (int i = 1; i < 255; i++) {
            final String ip = base + i;
            pool.execute(() -> {
                for (String proto : new String[]{"https", "http"}) {
                    if (!running) return;
                    try {
                        HttpURLConnection c = open(proto, ip, PORT, API + "register");
                        c.setConnectTimeout(600);
                        c.setReadTimeout(1500);
                        String r = post(c, body);
                        if (r != null) {
                            JSONObject o = new JSONObject(r);
                            o.put("protocol", proto);
                            if (!o.has("port")) o.put("port", PORT);
                            addDevice(o, ip);
                            return;
                        }
                    } catch (Exception ignored) { }
                }
            });
        }
        pool.shutdown();
        try { pool.awaitTermination(20, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
        listener.onStatus(devices.isEmpty() ? "nessun dispositivo: apri LocalSend sul Mac" : "");
    }

    /**
     * Le reti locali del telefono: il Wi-Fi a cui è collegato, ma anche l'hotspot che crea lui
     * (in quel caso il Mac è collegato al telefono) e il tethering USB. Solo indirizzi privati.
     */
    static List<java.net.NetworkInterface> localInterfaces() {
        List<java.net.NetworkInterface> out = new ArrayList<>();
        try {
            for (java.util.Enumeration<java.net.NetworkInterface> e = java.net.NetworkInterface.getNetworkInterfaces(); e != null && e.hasMoreElements(); ) {
                java.net.NetworkInterface ni = e.nextElement();
                if (!ni.isUp() || ni.isLoopback() || ni.isPointToPoint()) continue;
                String n = ni.getName().toLowerCase(Locale.ROOT);
                if (n.startsWith("rmnet") || n.startsWith("ccmni") || n.startsWith("tun") || n.startsWith("dummy")) continue; // dati mobili, VPN
                for (java.net.InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    InetAddress a = ia.getAddress();
                    if (a instanceof java.net.Inet4Address && a.isSiteLocalAddress()) { out.add(ni); break; }
                }
            }
        } catch (Exception ignored) { }
        return out;
    }

    private List<String> subnetBases() {
        List<String> out = new ArrayList<>();
        for (java.net.NetworkInterface ni : localInterfaces()) {
            for (java.net.InterfaceAddress ia : ni.getInterfaceAddresses()) {
                InetAddress a = ia.getAddress();
                if (!(a instanceof java.net.Inet4Address) || !a.isSiteLocalAddress()) continue;
                byte[] b = a.getAddress();
                String base = (b[0] & 0xff) + "." + (b[1] & 0xff) + "." + (b[2] & 0xff) + ".";
                if (!out.contains(base)) out.add(base);
            }
        }
        return out;
    }

    JSONObject info(Boolean announce) {
        JSONObject o = new JSONObject();
        try {
            o.put("alias", alias);
            o.put("version", "2.0");
            o.put("deviceModel", Build.MODEL == null ? "Android" : Build.MODEL);
            o.put("deviceType", "mobile");
            o.put("fingerprint", fingerprint);
            o.put("port", PORT);
            o.put("protocol", "http");
            o.put("download", false);
            if (announce != null) o.put("announce", announce);
        } catch (Exception ignored) { }
        return o;
    }

    private Device addDevice(JSONObject o, String ip) {
        String fp = o.optString("fingerprint", "");
        if (fingerprint.equals(fp)) return null;
        String key = fp.isEmpty() ? ip : fp;
        Device d = devices.get(key);
        boolean isNew = d == null;
        if (d == null) d = new Device();
        d.alias = o.optString("alias", ip);
        d.model = o.optString("deviceModel", "");
        d.type = o.optString("deviceType", "");
        d.fingerprint = fp;
        d.ip = ip;
        d.port = o.optInt("port", PORT);
        d.protocol = o.optString("protocol", "https");
        d.seen = System.currentTimeMillis();
        devices.put(key, d);
        if (isNew) listener.onDevicesChanged();
        return d;
    }

    // ------------------------------------------------------------------ multicast

    private void multicastLoop() {
        try {
            WifiManager wm = (WifiManager) ctx.getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                lock = wm.createMulticastLock("satori-localsend");
                lock.setReferenceCounted(false);
                lock.acquire();
            }
            mcast = new MulticastSocket(null);
            mcast.setReuseAddress(true);
            mcast.bind(new InetSocketAddress(PORT));
            InetSocketAddress group = new InetSocketAddress(InetAddress.getByName(GROUP), PORT);
            int joined = 0;
            for (java.net.NetworkInterface ni : localInterfaces()) {
                try { mcast.joinGroup(group, ni); joined++; } catch (Exception ignored) { }
            }
            if (joined == 0) mcast.joinGroup(InetAddress.getByName(GROUP));
            byte[] buf = new byte[16384];
            while (running) {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                mcast.receive(p);
                try {
                    JSONObject o = new JSONObject(new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8));
                    Device d = addDevice(o, p.getAddress().getHostAddress());
                    if (d != null && o.optBoolean("announce", false)) {
                        final Device dev = d;
                        new Thread(() -> replyTo(dev)).start();
                    }
                } catch (Exception ignored) { }
            }
        } catch (Exception e) {
            if (running) listener.onStatus("ricerca automatica non disponibile, uso il giro della rete");
        }
    }

    /** Risposta a un annuncio: prima via HTTP (/register), altrimenti con un messaggio multicast. */
    private void replyTo(Device d) {
        try {
            HttpURLConnection c = open(d.protocol, d.ip, d.port, API + "register");
            c.setConnectTimeout(2000);
            c.setReadTimeout(3000);
            if (post(c, info(null).toString().getBytes(StandardCharsets.UTF_8)) != null) return;
        } catch (Exception ignored) { }
        try {
            byte[] b = info(false).toString().getBytes(StandardCharsets.UTF_8);
            MulticastSocket m = mcast;
            if (m != null) m.send(new DatagramPacket(b, b.length, InetAddress.getByName(GROUP), PORT));
        } catch (Exception ignored) { }
    }

    // ------------------------------------------------------------------ server HTTP

    /** Avvia solo il server (usato anche dai test, senza multicast). */
    void startServerOnly() {
        running = true;
        Thread s = new Thread(this::serverLoop, "localsend-server");
        s.setDaemon(true);
        s.start();
    }

    private void serverLoop() {
        try {
            server = new ServerSocket();
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(PORT));
            listening = true;
            while (running) {
                Socket s = server.accept();
                Thread t = new Thread(() -> handle(s), "localsend-conn");
                t.setDaemon(true);
                t.start();
            }
        } catch (Exception e) {
            if (running) listener.onStatus("porta " + PORT + " occupata: chiudi l'app LocalSend sul telefono");
        } finally {
            listening = false;
        }
    }

    private void handle(Socket sock) {
        try (Socket s = sock) {
            s.setSoTimeout(120_000);
            InputStream in = new BufferedInputStream(s.getInputStream());
            OutputStream out = s.getOutputStream();
            String line = readLine(in);
            if (line == null) return;
            String[] parts = line.split(" ");
            if (parts.length < 2) return;
            String method = parts[0], target = parts[1];
            Map<String, String> headers = new HashMap<>();
            String h;
            while ((h = readLine(in)) != null && !h.isEmpty()) {
                int i = h.indexOf(':');
                if (i > 0) headers.put(h.substring(0, i).trim().toLowerCase(Locale.ROOT), h.substring(i + 1).trim());
            }
            String path = target, query = "";
            int q = target.indexOf('?');
            if (q >= 0) { path = target.substring(0, q); query = target.substring(q + 1); }
            Map<String, String> params = parseQuery(query);
            InputStream body = "chunked".equalsIgnoreCase(headers.get("transfer-encoding"))
                    ? new Chunked(in) : new Limited(in, parseLong(headers.get("content-length")));
            String ip = s.getInetAddress().getHostAddress();
            route(method, path.replace("/api/localsend/v1/", API), params, body, ip, out);
        } catch (Exception ignored) { }
    }

    private void route(String method, String path, Map<String, String> params, InputStream body, String ip, OutputStream out) throws Exception {
        switch (path) {
            case API + "info":
                drain(body);
                respond(out, 200, info(null).toString());
                return;
            case API + "register": {
                try {
                    JSONObject o = new JSONObject(readAll(body));
                    addDevice(o, ip);
                } catch (Exception ignored) { }
                respond(out, 200, info(null).toString());
                return;
            }
            case API + "prepare-upload":
                prepareUpload(body, ip, out);
                return;
            case API + "upload":
                upload(params, body, ip, out);
                return;
            case API + "cancel":
                drain(body);
                if (params.get("sessionId") != null && params.get("sessionId").equals(sessionId)) endSession();
                respond(out, 200, null);
                return;
            default:
                drain(body);
                respond(out, 404, null);
        }
    }

    private void prepareUpload(InputStream body, String ip, OutputStream out) throws Exception {
        JSONObject o;
        try { o = new JSONObject(readAll(body)); } catch (Exception e) { respond(out, 400, null); return; }
        JSONObject infoJ = o.optJSONObject("info");
        Device from = infoJ != null ? addDevice(infoJ, ip) : null;
        if (from == null) { from = new Device(); from.alias = ip; from.ip = ip; }
        JSONObject files = o.optJSONObject("files");
        if (files == null || files.length() == 0) { respond(out, 400, null); return; }
        List<Incoming> list = new ArrayList<>();
        boolean onlyText = true;
        for (Iterator<String> it = files.keys(); it.hasNext(); ) {
            JSONObject f = files.getJSONObject(it.next());
            Incoming inc = new Incoming();
            inc.id = f.optString("id");
            inc.name = cleanName(f.optString("fileName", "file"));
            inc.type = f.optString("fileType", "application/octet-stream");
            inc.size = f.optLong("size", -1);
            inc.preview = f.isNull("preview") ? null : f.optString("preview", null);
            if (!(inc.type.startsWith("text/") && inc.preview != null)) onlyText = false;
            list.add(inc);
        }
        if (onlyText) {
            // un messaggio di testo: niente trasferimento, come fa LocalSend
            StringBuilder t = new StringBuilder();
            for (Incoming i : list) { if (t.length() > 0) t.append("\n"); t.append(i.preview); }
            listener.onText(from, t.toString());
            respond(out, 204, null);
            return;
        }
        if (sessionId != null) { respond(out, 409, null); return; }
        if (!listener.onOffer(from, list)) { respond(out, 403, null); return; }
        sessionId = UUID.randomUUID().toString();
        sessionIp = ip;
        session.clear();
        JSONObject tokens = new JSONObject();
        for (Incoming i : list) {
            i.token = UUID.randomUUID().toString();
            session.put(i.id, i);
            tokens.put(i.id, i.token);
        }
        JSONObject r = new JSONObject();
        r.put("sessionId", sessionId);
        r.put("files", tokens);
        listener.onStatus("ricevo da " + from.alias + "…");
        respond(out, 200, r.toString());
    }

    private void upload(Map<String, String> p, InputStream body, String ip, OutputStream out) throws Exception {
        String sid = p.get("sessionId"), fid = p.get("fileId"), tok = p.get("token");
        if (sid == null || fid == null || tok == null) { drain(body); respond(out, 400, null); return; }
        Incoming inc = session.get(fid);
        if (!sid.equals(sessionId) || inc == null || !tok.equals(inc.token) || (sessionIp != null && !sessionIp.equals(ip))) {
            drain(body);
            respond(out, 403, null);
            return;
        }
        Uri uri;
        try {
            uri = sink.save(inc.name, inc.type, body);
        } catch (Exception e) {
            respond(out, 500, null);
            return;
        }
        inc.done = true;
        listener.onReceived(inc.name, uri);
        respond(out, 200, null);
        boolean all = true;
        for (Incoming i : session.values()) if (!i.done) { all = false; break; }
        if (all) { endSession(); listener.onStatus(""); }
    }

    private void endSession() {
        sessionId = null;
        sessionIp = null;
        session.clear();
    }

    private static void respond(OutputStream out, int code, String json) throws IOException {
        byte[] b = json == null ? new byte[0] : json.getBytes(StandardCharsets.UTF_8);
        String reason = code == 200 ? "OK" : code == 204 ? "No Content" : code == 400 ? "Bad Request"
                : code == 403 ? "Forbidden" : code == 404 ? "Not Found" : code == 409 ? "Conflict" : "Error";
        String head = "HTTP/1.1 " + code + " " + reason + "\r\n"
                + (json != null ? "Content-Type: application/json\r\n" : "")
                + "Content-Length: " + b.length + "\r\nConnection: close\r\n\r\n";
        out.write(head.getBytes(StandardCharsets.ISO_8859_1));
        out.write(b);
        out.flush();
    }

    // ------------------------------------------------------------------ invio

    /** Manda file o testi a [d]. Restituisce un messaggio per l'utente. Fuori dal thread UI. */
    String send(Device d, List<Outgoing> files) {
        try {
            JSONObject req = new JSONObject();
            req.put("info", info(null));
            JSONObject fj = new JSONObject();
            for (Outgoing f : files) {
                JSONObject o = new JSONObject();
                o.put("id", f.id);
                o.put("fileName", f.name);
                o.put("size", f.size);
                o.put("fileType", f.mime);
                if (f.preview != null) o.put("preview", f.preview);
                fj.put(f.id, o);
            }
            req.put("files", fj);
            listener.onStatus("in attesa che " + d.alias + " accetti…");
            HttpURLConnection c = open(d.protocol, d.ip, d.port, API + "prepare-upload");
            c.setConnectTimeout(4000);
            c.setReadTimeout(120_000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            byte[] b = req.toString().getBytes(StandardCharsets.UTF_8);
            c.setFixedLengthStreamingMode(b.length);
            try (OutputStream o = c.getOutputStream()) { o.write(b); }
            int code = c.getResponseCode();
            if (code == 204) return "consegnato a " + d.alias;
            if (code == 403) return d.alias + " ha rifiutato";
            if (code == 409) return d.alias + " sta già ricevendo altro";
            if (code == 401) return d.alias + " chiede un PIN: disattivalo nelle impostazioni di LocalSend";
            if (code != 200) return "errore " + code + " da " + d.alias;
            JSONObject r = new JSONObject(readAll(c.getInputStream()));
            String sid = r.getString("sessionId");
            JSONObject tokens = r.optJSONObject("files");
            int sent = 0;
            for (Outgoing f : files) {
                String tok = tokens != null ? tokens.optString(f.id, null) : null;
                if (tok == null) continue;
                listener.onStatus("invio " + f.name + "…");
                HttpURLConnection u = open(d.protocol, d.ip, d.port, API + "upload?sessionId=" + enc(sid)
                        + "&fileId=" + enc(f.id) + "&token=" + enc(tok));
                u.setConnectTimeout(4000);
                u.setReadTimeout(120_000);
                u.setRequestMethod("POST");
                u.setDoOutput(true);
                u.setRequestProperty("Content-Type", "application/octet-stream");
                if (f.size >= 0) u.setFixedLengthStreamingMode(f.size);
                else u.setChunkedStreamingMode(64 * 1024);
                try (InputStream src = f.bytes != null ? new ByteArrayInputStream(f.bytes)
                        : ctx.getContentResolver().openInputStream(f.uri);
                     OutputStream o = u.getOutputStream()) {
                    copy(src, o);
                }
                if (u.getResponseCode() / 100 == 2) sent++;
            }
            return sent == files.size() ? "inviato a " + d.alias : "inviati " + sent + " di " + files.size();
        } catch (Exception e) {
            return "invio non riuscito: " + d.alias + " non risponde";
        } finally {
            listener.onStatus("");
        }
    }

    /** Descrive un file scelto dall'utente (nome, dimensione, tipo). */
    static Outgoing describe(Context ctx, Uri uri) {
        Outgoing f = new Outgoing();
        f.uri = uri;
        ContentResolver cr = ctx.getContentResolver();
        try (Cursor c = cr.query(uri, new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                f.name = c.getString(0);
                if (!c.isNull(1)) f.size = c.getLong(1);
            }
        } catch (Exception ignored) { }
        if (f.name == null) f.name = uri.getLastPathSegment() != null ? uri.getLastPathSegment() : "file";
        String t = cr.getType(uri);
        if (t != null) f.mime = t;
        return f;
    }

    static Outgoing text(String text) {
        Outgoing f = new Outgoing();
        f.bytes = text.getBytes(StandardCharsets.UTF_8);
        f.size = f.bytes.length;
        f.name = f.id + ".txt";
        f.mime = "text/plain";
        f.preview = text;
        return f;
    }

    // ------------------------------------------------------------------ salvataggio

    private Uri saveToDownloads(String name, String mime, InputStream in) throws IOException {
        if (Build.VERSION.SDK_INT >= 29) {
            ContentResolver cr = ctx.getContentResolver();
            ContentValues v = new ContentValues();
            v.put(MediaStore.Downloads.DISPLAY_NAME, name);
            v.put(MediaStore.Downloads.MIME_TYPE, mime);
            v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Satori");
            v.put(MediaStore.Downloads.IS_PENDING, 1);
            Uri u = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (u == null) throw new IOException("no uri");
            try (OutputStream o = cr.openOutputStream(u)) {
                if (o == null) throw new IOException("no stream");
                copy(in, o);
            } catch (IOException e) {
                cr.delete(u, null, null);
                throw e;
            }
            v.clear();
            v.put(MediaStore.Downloads.IS_PENDING, 0);
            cr.update(u, v, null, null);
            return u;
        }
        File dir = new File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "Satori");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        File f = new File(dir, name);
        try (OutputStream o = new FileOutputStream(f)) { copy(in, o); }
        return Uri.fromFile(f);
    }

    // ------------------------------------------------------------------ utilità

    private static HttpURLConnection open(String proto, String ip, int port, String pathQuery) throws Exception {
        String host = ip.contains(":") ? "[" + ip + "]" : ip;
        HttpURLConnection c = (HttpURLConnection) new URL(proto + "://" + host + ":" + port + pathQuery).openConnection();
        if (c instanceof HttpsURLConnection) {
            // LocalSend usa certificati autofirmati: in rete locale si accettano, come fa l'app stessa
            ((HttpsURLConnection) c).setSSLSocketFactory(trustAll());
            ((HttpsURLConnection) c).setHostnameVerifier((h, s) -> true);
        }
        return c;
    }

    private static String post(HttpURLConnection c, byte[] body) throws Exception {
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setFixedLengthStreamingMode(body.length);
        try (OutputStream o = c.getOutputStream()) { o.write(body); }
        if (c.getResponseCode() != 200) return null;
        return readAll(c.getInputStream());
    }

    private static SSLSocketFactory trustAllFactory;

    private static synchronized SSLSocketFactory trustAll() throws Exception {
        if (trustAllFactory == null) {
            TrustManager[] tm = {new X509TrustManager() {
                @Override public void checkClientTrusted(X509Certificate[] c, String a) { }
                @Override public void checkServerTrusted(X509Certificate[] c, String a) { }
                @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
            }};
            SSLContext sc = SSLContext.getInstance("TLS");
            sc.init(null, tm, new SecureRandom());
            trustAllFactory = sc.getSocketFactory();
        }
        return trustAllFactory;
    }

    private static String cleanName(String n) {
        n = n.replace('\\', '/');
        int i = n.lastIndexOf('/');
        if (i >= 0) n = n.substring(i + 1);
        n = n.replaceAll("[\\u0000-\\u001f:*?\"<>|]", "_").trim();
        return n.isEmpty() || n.equals(".") || n.equals("..") ? "file" : n;
    }

    private static Map<String, String> parseQuery(String q) {
        Map<String, String> m = new HashMap<>();
        if (q == null || q.isEmpty()) return m;
        for (String kv : q.split("&")) {
            int i = kv.indexOf('=');
            try {
                if (i > 0) m.put(URLDecoder.decode(kv.substring(0, i), "UTF-8"), URLDecoder.decode(kv.substring(i + 1), "UTF-8"));
            } catch (Exception ignored) { }
        }
        return m;
    }

    private static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; }
    }

    private static long parseLong(String s) {
        try { return s == null ? 0 : Long.parseLong(s.trim()); } catch (Exception e) { return 0; }
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') break;
            if (c != '\r') b.write(c);
            if (b.size() > 16384) throw new IOException("line too long");
        }
        if (c == -1 && b.size() == 0) return null;
        return new String(b.toByteArray(), StandardCharsets.ISO_8859_1);
    }

    static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        copy(in, b);
        return new String(b.toByteArray(), StandardCharsets.UTF_8);
    }

    private static void drain(InputStream in) {
        try { byte[] buf = new byte[8192]; while (in.read(buf) > 0) { /* scarto */ } } catch (Exception ignored) { }
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[64 * 1024];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignored) { }
    }

    /** Corpo con Content-Length. */
    private static final class Limited extends InputStream {
        private final InputStream in;
        private long left;

        Limited(InputStream in, long len) { this.in = in; this.left = Math.max(0, len); }

        @Override public int read() throws IOException {
            if (left <= 0) return -1;
            int c = in.read();
            if (c >= 0) left--;
            return c;
        }

        @Override public int read(byte[] b, int off, int len) throws IOException {
            if (left <= 0) return -1;
            int n = in.read(b, off, (int) Math.min(len, left));
            if (n > 0) left -= n;
            return n;
        }
    }

    /** Corpo "Transfer-Encoding: chunked". */
    private static final class Chunked extends InputStream {
        private final InputStream in;
        private long left = 0;
        private boolean eof = false;

        Chunked(InputStream in) { this.in = in; }

        private boolean next() throws IOException {
            if (eof) return false;
            if (left == 0) {
                String size = readLine(in);
                if (size != null && size.isEmpty()) size = readLine(in); // CRLF dopo il blocco precedente
                if (size == null) { eof = true; return false; }
                int semi = size.indexOf(';');
                if (semi >= 0) size = size.substring(0, semi);
                left = Long.parseLong(size.trim(), 16);
                if (left == 0) {
                    String t;
                    while ((t = readLine(in)) != null && !t.isEmpty()) { /* trailer */ }
                    eof = true;
                    return false;
                }
            }
            return true;
        }

        @Override public int read() throws IOException {
            if (!next()) return -1;
            int c = in.read();
            if (c >= 0) left--;
            return c;
        }

        @Override public int read(byte[] b, int off, int len) throws IOException {
            if (!next()) return -1;
            int n = in.read(b, off, (int) Math.min(len, left));
            if (n > 0) left -= n;
            return n;
        }
    }
}
