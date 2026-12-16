package it.chobady.satori;

import android.app.DownloadManager;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * L'intelligenza artificiale sul telefono (llama.cpp): Qwen3 4B Instruct 2507 in Q8_0, circa 4,3 GB.
 * Niente rete dopo lo scaricamento. Serve quando le regole dell'assistente non capiscono:
 *  - se chiedi di fare qualcosa con parole diverse dal solito, la traduce in una frase che Satori conosce;
 *  - altrimenti risponde lei, in due o tre frasi da dire a voce.
 */
final class Cervello {

    private Cervello() { }

    static final String NOME = "Qwen3 4B Instruct (Q8)";
    static final String FILE = "qwen3-4b-instruct-2507-q8_0.gguf";
    static final String URL = "https://huggingface.co/ggml-org/Qwen3-4B-Instruct-2507-Q8_0-GGUF/resolve/main/" + FILE;
    static final long BYTE = 4_280_405_120L; // dimensione indicativa: va bene anche se cambia di poco
    static final int CONTESTO = 2048;

    private static boolean libreria;
    private static long h;
    private static long ultimoUso;

    static {
        try { System.loadLibrary("satori_voce"); libreria = true; } catch (Throwable t) { libreria = false; }
    }

    interface Pezzi { boolean pezzo(byte[] utf8); }

    private static native long nativeLoad(String path, int nCtx, int threads);
    private static native void nativeFree(long h);
    private static native int nativeGenerate(long h, byte[] prompt, int maxTokens, float temp, Pezzi pezzi);

    static boolean disponibile() { return libreria; }

    static File file(Context c) {
        File d = c.getExternalFilesDir("ai");
        return new File(d != null ? d : new File(c.getFilesDir(), "ai"), FILE);
    }

    static boolean pronto(Context c) { return libreria && file(c).length() > 3_500_000_000L; }

    /** Attiva come aiuto quando le regole non capiscono (si può spegnere dalle Impostazioni). */
    static boolean attivo(Context c) { return Prefs.sp(c).getBoolean("aiAttiva", true); }

    static void setAttivo(Context c, boolean on) { Prefs.sp(c).edit().putBoolean("aiAttiva", on).apply(); }

    static boolean usabile(Context c) { return attivo(c) && pronto(c); }

    // ------------------------------------------------------------------ scaricamento (Download Manager di Android)

    /** Avvia lo scaricamento: continua anche se chiudi Satori, riprende da solo, solo col Wi-Fi se [soloWifi]. */
    static long scarica(Context c, boolean soloWifi) {
        File f = file(c);
        File dir = f.getParentFile();
        if (dir != null) dir.mkdirs();
        File parziale = new File(dir, FILE + ".part");
        parziale.delete();
        DownloadManager dm = c.getSystemService(DownloadManager.class);
        DownloadManager.Request r = new DownloadManager.Request(Uri.parse(URL))
                .setTitle("Satori: intelligenza artificiale")
                .setDescription(NOME + ", circa 4,3 GB")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationInExternalFilesDir(c, "ai", FILE + ".part")
                .setAllowedOverMetered(!soloWifi)
                .setAllowedOverRoaming(false);
        long id = dm.enqueue(r);
        Prefs.sp(c).edit().putLong("aiDownload", id).apply();
        return id;
    }

    /** {scaricati, totali, stato del DownloadManager} oppure null se non sta scaricando. */
    static long[] avanzamento(Context c) {
        long id = Prefs.sp(c).getLong("aiDownload", -1);
        if (id < 0) return null;
        DownloadManager dm = c.getSystemService(DownloadManager.class);
        try (Cursor q = dm.query(new DownloadManager.Query().setFilterById(id))) {
            if (q == null || !q.moveToFirst()) { Prefs.sp(c).edit().remove("aiDownload").apply(); return null; }
            long fatti = q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
            long tot = q.getLong(q.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
            int stato = q.getInt(q.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
            if (stato == DownloadManager.STATUS_SUCCESSFUL) finito(c);
            return new long[]{fatti, tot > 0 ? tot : BYTE, stato};
        }
    }

    /** A scaricamento finito rinomina il file (così un file a metà non viene mai caricato). */
    static void finito(Context c) {
        File f = file(c);
        File p = new File(f.getParentFile(), FILE + ".part");
        if (p.exists() && p.length() > 3_500_000_000L) { f.delete(); p.renameTo(f); }
        Prefs.sp(c).edit().remove("aiDownload").apply();
    }

    static void annullaScaricamento(Context c) {
        long id = Prefs.sp(c).getLong("aiDownload", -1);
        if (id >= 0) c.getSystemService(DownloadManager.class).remove(id);
        Prefs.sp(c).edit().remove("aiDownload").apply();
    }

    static void elimina(Context c) {
        libera();
        annullaScaricamento(c);
        file(c).delete();
    }

    // ------------------------------------------------------------------ uso

    static synchronized boolean carica(Context c) {
        ultimoUso = System.currentTimeMillis();
        if (h != 0) return true;
        if (!pronto(c)) return false;
        // i core veloci del Tensor G4 sono 4 (1 + 3): di più rallenta
        int threads = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() / 2));
        h = nativeLoad(file(c).getAbsolutePath(), CONTESTO, threads);
        return h != 0;
    }

    static boolean caricato() { return h != 0; }

    static synchronized void libera() {
        if (h != 0) { nativeFree(h); h = 0; }
    }

    /** Libera la memoria se non la usi da un po' (chiamato quando si chiude l'assistente). */
    static void liberaSeFerma(long dopoMs) {
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            if (System.currentTimeMillis() - ultimoUso >= dopoMs) new Thread(Cervello::libera, "ai-libera").start();
        }, dopoMs + 1000);
    }

    /** Ultime domande e risposte, per i seguiti («e perché?»). Valgono qualche minuto. */
    private static final List<String[]> storia = new ArrayList<>();
    private static long storiaAlle;

    static synchronized void dimentica() { storia.clear(); }

    interface Frasi {
        /** Una frase intera pronta da dire; ritorna false per fermare. */
        boolean frase(String f);
    }

    static final String ISTRUZIONI =
            "Sei Satori, l'assistente vocale che gira offline su un telefono Android (GrapheneOS) in Italia. "
            + "Le tue risposte vengono lette ad alta voce: rispondi nella lingua della domanda (di solito italiano), "
            + "in due o tre frasi brevi, senza elenchi, senza markdown, senza emoji, senza link. "
            + "Se non sai una cosa o servono notizie recenti, dillo in una frase: non inventare. "
            + "Non hai internet e non puoi vedere lo schermo.\n"
            + "Se la richiesta è un'azione che il telefono sa fare, invece di rispondere scrivi solo una riga "
            + "«AZIONE: » seguita da una di queste frasi, con i dati presi dalla richiesta:\n"
            + "chiama NOME | scrivi a NOME che TESTO | timer di N minuti | sveglia alle H e M | "
            + "ricordami di COSA alle H | ricordami tra N minuti di COSA | annota COSA (idee e cose da fare per Opifex) | "
            + "apri NOMEAPP | metti la musica | pausa | prossima canzone | alza il volume | abbassa il volume | "
            + "accendi la torcia | spegni la torcia | non disturbare | che tempo fa | che tempo fa domani | "
            + "cosa devo fare oggi | cose da fare | segna come fatto COSA | cosa scade in frigo | quanto ho speso | "
            + "quanto mi resta | segna N euro di COSA | parola del giorno | fammi un quiz di cinese | "
            + "leggi i messaggi | batteria | portami a LUOGO | quanti EURO sono N DOLLARI | chi era PERSONA | buongiorno | buonanotte.\n"
            + "Esempi: «fammi sapere tra mezz'ora di girare l'arrosto» → AZIONE: ricordami tra 30 minuti di girare l'arrosto. "
            + "«ho bisogno di luce» → AZIONE: accendi la torcia. «quanto è alto l'Everest?» → L'Everest è alto circa 8.849 metri.";

    /**
     * Risponde alla domanda (bloccante, da chiamare fuori dal thread principale).
     * Le frasi arrivano a [frasi] appena pronte. Ritorna il testo completo, "" se non ha detto niente, null se non va.
     */
    static String chiedi(Context c, String domanda, Frasi frasi) {
        if (!carica(c)) return null;
        String quando = new SimpleDateFormat("EEEE d MMMM yyyy, 'ore' H:mm", Locale.ITALIAN).format(new Date());
        StringBuilder p = new StringBuilder("<|im_start|>system\n").append(ISTRUZIONI).append("<|im_end|>\n");
        synchronized (Cervello.class) {
            if (System.currentTimeMillis() - storiaAlle > 5 * 60_000) storia.clear();
            for (String[] t : storia) {
                p.append("<|im_start|>user\n").append(t[0]).append("<|im_end|>\n");
                p.append("<|im_start|>assistant\n").append(t[1]).append("<|im_end|>\n");
            }
        }
        p.append("<|im_start|>user\n(").append(quando).append(") ").append(domanda).append("<|im_end|>\n<|im_start|>assistant\n");

        final ByteArrayOutputStream tutto = new ByteArrayOutputStream();
        final int[] inviati = {0};
        final boolean[] azione = {false};
        final boolean[] fermo = {false};
        int n;
        synchronized (Cervello.class) {
            ultimoUso = System.currentTimeMillis();
            n = nativeGenerate(h, p.toString().getBytes(StandardCharsets.UTF_8), 200, 0.6f, b -> {
                tutto.write(b, 0, b.length);
                String s = new String(tutto.toByteArray(), StandardCharsets.UTF_8);
                if (s.trim().startsWith("AZIONE")) { azione[0] = true; return s.trim().indexOf('\n') < 0; } // basta la prima riga
                if (frasi == null) return true;
                // manda le frasi finite (punto, punto esclamativo o interrogativo seguito da spazio)
                int fine = ultimaFine(s, inviati[0]);
                if (fine > inviati[0]) {
                    String f = pulisci(s.substring(inviati[0], fine));
                    inviati[0] = fine;
                    if (!f.isEmpty() && !frasi.frase(f)) { fermo[0] = true; return false; }
                }
                return true;
            });
            ultimoUso = System.currentTimeMillis();
        }
        if (n < 0) return null;
        String s = new String(tutto.toByteArray(), StandardCharsets.UTF_8).trim();
        if (!azione[0] && !fermo[0] && frasi != null && inviati[0] < s.length()) {
            String f = pulisci(s.substring(Math.min(inviati[0], s.length())));
            if (!f.isEmpty()) frasi.frase(f);
        }
        String risposta = azione[0] ? s.split("\n")[0].trim() : pulisci(s);
        synchronized (Cervello.class) {
            storia.add(new String[]{domanda, risposta});
            while (storia.size() > 3) storia.remove(0);
            storiaAlle = System.currentTimeMillis();
        }
        return risposta;
    }

    /** La frase dopo «AZIONE:», oppure null se è una risposta normale. */
    static String azione(String risposta) {
        if (risposta == null) return null;
        String t = risposta.trim();
        if (!t.startsWith("AZIONE")) return null;
        t = t.substring(6).replaceFirst("^\\s*[:：]\\s*", "").trim();
        t = t.replace("«", "").replace("»", "").replaceAll("[.!]+$", "").trim();
        return t.isEmpty() ? null : t;
    }

    /** Fine dell'ultima frase completa dopo [da]: subito dopo . ! ? seguito da spazio o a capo. */
    static int ultimaFine(String s, int da) {
        int fine = -1;
        for (int i = Math.max(da, 0); i < s.length() - 1; i++) {
            char ch = s.charAt(i), dopo = s.charAt(i + 1);
            if ((ch == '.' || ch == '!' || ch == '?' || ch == '\n') && (dopo == ' ' || dopo == '\n')) {
                // non spezzo "3.5" né abbreviazioni brevi tipo "es."
                if (ch == '.' && i > 0 && Character.isDigit(s.charAt(i - 1)) && i + 2 < s.length() && Character.isDigit(s.charAt(i + 2))) continue;
                if (i - da >= 12) fine = i + 1;
            }
        }
        return fine;
    }

    /** Toglie il markdown che la voce leggerebbe male. */
    static String pulisci(String s) {
        return s.replaceAll("\\*\\*|__|`|#+ ", "").replaceAll("(?m)^\\s*[-*•]\\s+", "").replaceAll("\\[(.*?)\\]\\(.*?\\)", "$1")
                .replaceAll("\\s+", " ").trim();
    }

    static String dimensione(long byteN) {
        return String.format(Locale.ITALIAN, "%.1f GB", byteN / 1_000_000_000.0);
    }
}
