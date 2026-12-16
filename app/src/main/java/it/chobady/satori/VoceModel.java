package it.chobady.satori;

import android.content.Context;

import org.vosk.Model;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Il "cervello" che capisce l'italiano parlato: un modello Vosk (circa 50 MB) scaricato una volta sola
 * e poi usato sempre sul telefono, senza internet.
 */
final class VoceModel {

    private VoceModel() { }

    static final String IT = "it", EN = "en";

    static String url(String lingua) {
        return EN.equals(lingua) ? "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"
                : "https://alphacephei.com/vosk/models/vosk-model-small-it-0.22.zip";
    }

    static int mb(String lingua) { return EN.equals(lingua) ? 40 : 48; }

    static final int MB_CIRCA = 48;

    private static final java.util.Map<String, Model> loaded = new java.util.HashMap<>();

    interface Progresso { void su(int percento); }

    static File dir(Context c, String lingua) { return new File(c.getFilesDir(), "vosk-" + lingua); }

    static File dir(Context c) { return dir(c, IT); }

    static boolean pronto(Context c, String lingua) { return new File(dir(c, lingua), ".ok").exists(); }

    static boolean pronto(Context c) { return pronto(c, IT); }

    /** L'inglese è attivo (si può spegnere dalle Impostazioni). */
    static boolean inglese(Context c) { return Prefs.sp(c).getBoolean("voceInglese", true); }

    static void setInglese(Context c, boolean on) { Prefs.sp(c).edit().putBoolean("voceInglese", on).apply(); }

    /** Carica il modello (lento la prima volta, poi resta in memoria finché Satori è vivo). */
    static synchronized Model carica(Context c, String lingua) throws IOException {
        Model m = loaded.get(lingua);
        if (m != null) return m;
        m = new Model(dir(c, lingua).getAbsolutePath());
        loaded.put(lingua, m);
        return m;
    }

    static Model carica(Context c) throws IOException { return carica(c, IT); }

    static void scarica(Context c, Progresso p) throws IOException { scarica(c, IT, p); }

    /** Scarica ed estrae il modello di una lingua. Da chiamare fuori dal thread principale. */
    static void scarica(Context c, String lingua, Progresso p) throws IOException {
        File out = dir(c, lingua);
        File tmp = new File(c.getCacheDir(), "vosk-" + lingua + ".zip");
        HttpURLConnection conn = null;
        String url = url(lingua);
        for (int hop = 0; hop < 5; hop++) { // segue i reindirizzamenti (anche da http a https)
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setInstanceFollowRedirects(false);
            int code = conn.getResponseCode();
            if (code >= 300 && code < 400 && conn.getHeaderField("Location") != null) {
                url = new URL(new URL(url), conn.getHeaderField("Location")).toString();
                conn.disconnect();
                continue;
            }
            if (code != 200) throw new IOException("server: " + code);
            break;
        }
        long total = conn.getContentLengthLong();
        if (total <= 0) total = mb(lingua) * 1024L * 1024L;
        try (InputStream in = new BufferedInputStream(conn.getInputStream()); OutputStream os = new FileOutputStream(tmp)) {
            byte[] buf = new byte[64 * 1024];
            long done = 0;
            int n, last = -1;
            while ((n = in.read(buf)) > 0) {
                os.write(buf, 0, n);
                done += n;
                int pc = (int) Math.min(99, done * 100 / total);
                if (pc != last) { last = pc; if (p != null) p.su(pc); }
            }
        } finally {
            conn.disconnect();
        }
        // estrazione: tolgo la cartella principale dello zip ("vosk-model-small-it-0.22/")
        deleteAll(out);
        if (!out.mkdirs() && !out.isDirectory()) throw new IOException("cartella");
        String outPath = out.getCanonicalPath() + File.separator;
        try (ZipInputStream zin = new ZipInputStream(new BufferedInputStream(new java.io.FileInputStream(tmp)))) {
            ZipEntry e;
            byte[] buf = new byte[64 * 1024];
            while ((e = zin.getNextEntry()) != null) {
                String name = e.getName();
                int slash = name.indexOf('/');
                if (slash < 0) continue;
                name = name.substring(slash + 1);
                if (name.isEmpty()) continue;
                File f = new File(out, name);
                if (!f.getCanonicalPath().startsWith(outPath)) continue; // niente percorsi strani
                if (e.isDirectory()) { f.mkdirs(); continue; }
                File parent = f.getParentFile();
                if (parent != null) parent.mkdirs();
                try (OutputStream os = new FileOutputStream(f)) {
                    int n;
                    while ((n = zin.read(buf)) > 0) os.write(buf, 0, n);
                }
            }
        } finally {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
        if (!new File(out, "am").exists() && !new File(out, "conf").exists()) throw new IOException("modello incompleto");
        //noinspection ResultOfMethodCallIgnored
        new File(out, ".ok").createNewFile();
        if (p != null) p.su(100);
    }

    static void elimina(Context c, String lingua) {
        synchronized (VoceModel.class) {
            Model m = loaded.remove(lingua);
            if (m != null) { try { m.close(); } catch (Exception ignored) { } }
        }
        deleteAll(dir(c, lingua));
    }

    static void elimina(Context c) { elimina(c, IT); }

    private static void deleteAll(File f) {
        if (f == null || !f.exists()) return;
        File[] k = f.listFiles();
        if (k != null) for (File x : k) deleteAll(x);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
