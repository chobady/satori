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
 * L'intelligenza artificiale sul telefono (llama.cpp): Qwen3 4B Instruct 2507 in Q4_K_M, circa 2,5 GB
 * (la versione Q8_0 da 4,3 GB era troppo lenta sul processore del telefono).
 * Niente rete dopo lo scaricamento. Serve quando le regole dell'assistente non capiscono:
 *  - se chiedi di fare qualcosa con parole diverse dal solito, la traduce in una frase che Satori conosce;
 *  - altrimenti risponde lei, in due o tre frasi da dire a voce.
 */
final class Cervello {

    private Cervello() { }

    static final String NOME = "Qwen3 4B Instruct (Q4)";
    static final String FILE = "Qwen3-4B-Instruct-2507-Q4_K_M.gguf";
    static final String URL = "https://huggingface.co/unsloth/Qwen3-4B-Instruct-2507-GGUF/resolve/main/" + FILE;
    static final long BYTE = 2_500_000_000L; // dimensione indicativa: va bene anche se cambia di poco
    private static final long MINIMO = 2_200_000_000L; // sotto questa misura il file è incompleto
    /** Il modello di prima (Q8, 4,3 GB): si cancella da solo quando scarichi quello nuovo. */
    private static final String VECCHIO = "qwen3-4b-instruct-2507-q8_0.gguf";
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
    private static native int nativeWarm(long h, byte[] prefisso, String fileStato);

    static boolean disponibile() { return libreria; }

    static File file(Context c) {
        File d = c.getExternalFilesDir("ai");
        return new File(d != null ? d : new File(c.getFilesDir(), "ai"), FILE);
    }

    static boolean pronto(Context c) { return libreria && file(c).length() > MINIMO; }

    /** Spazio occupato dal modello vecchio (Q8), 0 se non c'è più. */
    static long vecchio(Context c) {
        File d = file(c).getParentFile();
        return d == null ? 0 : new File(d, VECCHIO).length();
    }

    static void eliminaVecchio(Context c) {
        libera();
        File d = file(c).getParentFile();
        if (d != null) new File(d, VECCHIO).delete();
    }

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
        new File(dir, VECCHIO).delete();
        new File(dir, VECCHIO + ".part").delete();
        DownloadManager dm = c.getSystemService(DownloadManager.class);
        DownloadManager.Request r = new DownloadManager.Request(Uri.parse(URL))
                .setTitle("Satori: intelligenza artificiale")
                .setDescription(NOME + ", circa 2,5 GB")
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
        if (p.exists() && p.length() > MINIMO) { f.delete(); p.renameTo(f); }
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
        if (h == 0) return false;
        // le istruzioni fisse: lette dal file salvato (subito) o calcolate una volta sola
        String nome = "ai-istruzioni-" + Integer.toHexString((FILE + prefisso()).hashCode()) + ".bin";
        File[] vecchi = c.getFilesDir().listFiles((d, n) -> n.startsWith("ai-istruzioni-") && !n.equals(nome));
        if (vecchi != null) for (File f : vecchi) f.delete();
        nativeWarm(h, prefisso().getBytes(StandardCharsets.UTF_8), new File(c.getFilesDir(), nome).getAbsolutePath());
        return true;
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
            "Sei Satori, l'assistente vocale offline di un telefono. Rispondi in italiano (in inglese se ti parlano in inglese) "
            + "con una o due frasi brevi e semplici, da leggere ad alta voce: niente elenchi, markdown o emoji. "
            + "Le parole o frasi in un'altra lingua scrivile tra tag con la lingua, per esempio <en>dog</en>, <de>Hund</de>, <fr>chien</fr>, <es>perro</es>.\n"
            + "Se per rispondere servono informazioni recenti o che non conosci con sicurezza (uscite, ultimi album o film, risultati, "
            + "notizie, prezzi, chi ricopre un ruolo adesso), scrivi solo «CERCA: » e la ricerca in poche parole.\n"
            + "Se la richiesta è un comando per il telefono, scrivi solo «AZIONE: » e il comando, in una di queste forme: "
            + "chiama X; scrivi a X che Y; timer di N minuti; sveglia alle H e M; ricordami tra N minuti di X; ricordami di X alle H; "
            + "annota X; apri X; metti la musica; pausa; prossima canzone; alza il volume; abbassa il volume; accendi la torcia; "
            + "spegni la torcia; che tempo fa; cosa devo fare oggi; segna come fatto X; cosa scade in frigo; quanto ho speso; "
            + "segna N euro di X; leggi i messaggi; portami a X.\n"
            + "Esempi.\nDomanda: fammi sapere tra mezz'ora di girare l'arrosto\nRisposta: AZIONE: ricordami tra 30 minuti di girare l'arrosto\n"
            + "Domanda: qual è l'ultimo film di Nolan?\nRisposta: CERCA: ultimo film Christopher Nolan\n"
            + "Domanda: come si dice gatto in inglese?\nRisposta: Si dice <en>cat</en>.\n"
            + "Domanda: quanto è alto l'Everest?\nRisposta: È alto circa 8849 metri.";

    static String prefisso() { return "<|im_start|>system\n" + ISTRUZIONI + "<|im_end|>\n"; }

    /**
     * Risponde alla domanda (bloccante, da chiamare fuori dal thread principale).
     * Le frasi arrivano a [frasi] appena pronte. Ritorna il testo completo, "" se non ha detto niente, null se non va.
     */
    static String chiedi(Context c, String domanda, Frasi frasi) { return chiedi(c, domanda, null, frasi); }

    /** Come sopra; [risultati] = testo di una ricerca su internet da usare per rispondere (oppure null). */
    static String chiedi(Context c, String domanda, String risultati, Frasi frasi) {
        if (!carica(c)) return null;
        StringBuilder p = new StringBuilder(prefisso());
        synchronized (Cervello.class) {
            if (System.currentTimeMillis() - storiaAlle > 5 * 60_000) storia.clear();
            for (String[] t : storia) {
                p.append("<|im_start|>user\n").append(t[0]).append("<|im_end|>\n");
                p.append("<|im_start|>assistant\n").append(t[1]).append("<|im_end|>\n");
            }
        }
        String n0 = Voce.norm(domanda);
        boolean tempo = (" " + n0 + " ").matches(".* (oggi|domani|ieri|giorno|giorni|data|ora|ore|anno|mese|settimana|quando|quanto manca|today|tomorrow|date|time|year) .*");
        p.append("<|im_start|>user\n").append(domanda);
        if (risultati != null) {
            p.append("\n\nRisultati di una ricerca su internet fatta adesso (")
                    .append(new SimpleDateFormat("d MMMM yyyy", Locale.ITALIAN).format(new Date())).append("):\n")
                    .append(risultati)
                    .append("\nRispondi alla domanda usando questi risultati, in una o due frasi. Se non bastano, dillo.");
        } else if (tempo) p.append("\n(Adesso: ").append(new SimpleDateFormat("EEEE d MMMM yyyy, H:mm", Locale.ITALIAN).format(new Date())).append(")");
        p.append("<|im_end|>\n<|im_start|>assistant\n");

        final ByteArrayOutputStream tutto = new ByteArrayOutputStream();
        final int[] inviati = {0};
        final boolean[] azione = {false};
        final boolean[] fermo = {false};
        int n;
        synchronized (Cervello.class) {
            ultimoUso = System.currentTimeMillis();
            n = nativeGenerate(h, p.toString().getBytes(StandardCharsets.UTF_8), 120, 0.3f, b -> {
                tutto.write(b, 0, b.length);
                String s = senzaEtichetta(new String(tutto.toByteArray(), StandardCharsets.UTF_8));
                if (s.trim().startsWith("AZIONE") || s.trim().startsWith("CERCA")) { azione[0] = true; return s.trim().indexOf('\n') < 0; } // basta la prima riga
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
        String s = senzaEtichetta(new String(tutto.toByteArray(), StandardCharsets.UTF_8)).trim();
        if (!azione[0] && !fermo[0] && frasi != null && inviati[0] < s.length()) {
            String f = pulisci(s.substring(Math.min(inviati[0], s.length())));
            if (!f.isEmpty()) frasi.frase(f);
        }
        String risposta = azione[0] ? s.split("\n")[0].trim() : pulisci(s);
        if (risposta.startsWith("CERCA")) return risposta; // la risposta vera arriva dopo la ricerca
        synchronized (Cervello.class) {
            storia.add(new String[]{domanda, risposta});
            while (storia.size() > 3) storia.remove(0);
            storiaAlle = System.currentTimeMillis();
        }
        return risposta;
    }

    /** Toglie un eventuale «Risposta:» / «Satori:» iniziale copiato dagli esempi. */
    static String senzaEtichetta(String s) {
        return s.replaceFirst("^\\s*(Risposta|Satori|Assistente|Answer)\\s*:\\s*", "");
    }

    /** La ricerca dopo «CERCA:», oppure null. */
    static String ricerca(String risposta) {
        if (risposta == null) return null;
        String t = risposta.trim();
        if (!t.startsWith("CERCA")) return null;
        t = t.substring(5).replaceFirst("^\\s*[:：]\\s*", "").replace("«", "").replace("»", "").trim();
        return t.isEmpty() ? null : t;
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
