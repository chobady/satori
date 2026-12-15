package it.chobady.satori;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Controlla le Release su GitHub e installa la versione nuova. Parla solo con github.com. */
final class Updater {

    private static final String API = "https://api.github.com/repos/chobady/satori/releases/latest";
    private static final long EVERY_MS = 3 * 60 * 60 * 1000L; // ogni 3 ore al massimo

    static volatile String pendingUrl;
    static volatile long pendingVersion;
    /** Versione leggibile dell'aggiornamento trovato (es. "1.2.0"). */
    static volatile String pendingName = "";
    private static long lastCheck;
    private static volatile boolean installing;

    private Updater() { }

    /** Versione leggibile installata (es. "1.2.0"). */
    static String currentName(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; }
        catch (Exception e) { return "?"; }
    }

    static long currentVersion(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception e) {
            return Long.MAX_VALUE;
        }
    }

    /** Cerca un aggiornamento in sottofondo. onDone gira sul thread UI. */
    static void check(Activity a, boolean force, Runnable onDone) {
        long now = System.currentTimeMillis();
        if (!force && now - lastCheck < EVERY_MS) return;
        lastCheck = now;
        final Context app = a.getApplicationContext();
        new Thread(() -> {
            try {
                JSONObject rel = new JSONObject(new String(get(API), "UTF-8"));
                // tag "v1.2.0-57": il numero dopo l'ultimo trattino è la build; i vecchi tag erano "v51"
                String tag = rel.optString("tag_name", "v0");
                String build = tag.contains("-") ? tag.substring(tag.lastIndexOf('-') + 1) : tag;
                long remote = Long.parseLong("0" + build.replaceAll("[^0-9]", ""));
                String relName = rel.optString("name", tag).replace("Satori", "").trim();
                String url = null;
                JSONArray assets = rel.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject as = assets.getJSONObject(i);
                        if (as.optString("name").endsWith(".apk")) { url = as.optString("browser_download_url"); break; }
                    }
                }
                if (url != null && remote > currentVersion(app)) {
                    pendingUrl = url;
                    pendingVersion = remote;
                    pendingName = relName;
                } else {
                    pendingUrl = null;
                }
            } catch (Exception e) {
                // niente rete o repo non raggiungibile: si riprova più tardi
            }
            if (onDone != null) a.runOnUiThread(onDone);
        }).start();
    }

    static void install(Activity a) {
        final String url = pendingUrl;
        if (url == null || installing) return;
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(a, "Permetti a Satori di installare app, poi tocca di nuovo", Toast.LENGTH_LONG).show();
            try {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
            } catch (Exception ignored) { }
            return;
        }
        installing = true;
        Toast.makeText(a, "Scarico l'aggiornamento…", Toast.LENGTH_SHORT).show();
        final Context app = a.getApplicationContext();
        new Thread(() -> {
            try {
                PackageInstaller pi = app.getPackageManager().getPackageInstaller();
                PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
                int id = pi.createSession(params);
                try (PackageInstaller.Session session = pi.openSession(id)) {
                    HttpURLConnection c = connect(url);
                    try (InputStream in = c.getInputStream(); OutputStream out = session.openWrite("satori.apk", 0, -1)) {
                        byte[] buf = new byte[16384];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                        session.fsync(out);
                    }
                    Intent done = new Intent(app, UpdateReceiver.class);
                    int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                    PendingIntent pend = PendingIntent.getBroadcast(app, id, done, flags);
                    session.commit(pend.getIntentSender());
                }
            } catch (Exception e) {
                a.runOnUiThread(() -> Toast.makeText(a, "Aggiornamento non riuscito, riprova più tardi", Toast.LENGTH_LONG).show());
            } finally {
                installing = false;
            }
        }).start();
    }

    private static HttpURLConnection connect(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "Satori");
        c.setRequestProperty("Accept", "application/vnd.github+json, application/octet-stream");
        if (c.getResponseCode() >= 400) throw new Exception("HTTP " + c.getResponseCode());
        return c;
    }

    private static byte[] get(String url) throws Exception {
        HttpURLConnection c = connect(url);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }
}
