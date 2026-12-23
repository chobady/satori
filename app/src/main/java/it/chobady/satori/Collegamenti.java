package it.chobady.satori;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * L'assistente vocale parla con le tue app (tutto in rete, da chiamare fuori dal thread principale):
 *  - Opifex: cose da fare oggi (api/widget) e «segna come fatto» (api/done), col codice di cattura che Satori ha già;
 *  - Dimmispensa: cosa sta per scadere (api/notify?satori=1), col codice creato in Dimmispensa › Impostazioni;
 *  - Salvadanaio: il riassunto del periodo che l'app scrive nel tuo profilo (login Firebase con nome e codice segreto;
 *    Satori tiene solo il "refresh token", non il codice);
 *  - Linguanki: le carte di una lingua, per la parola del giorno e il quiz (codice copiato da Linguanki › Impostazioni).
 */
final class Collegamenti {

    private Collegamenti() { }

    static final class Risposta {
        final int codice;
        final String testo;
        Risposta(int codice, String testo) { this.codice = codice; this.testo = testo; }
    }

    private static SharedPreferences sp(Context c) { return Prefs.sp(c); }

    // ------------------------------------------------------------------ rete

    static Risposta http(String metodo, String url, String corpo, String tipo, String... intestazioni) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(12000);
            c.setReadTimeout(25000);
            c.setRequestMethod(metodo);
            for (int i = 0; i + 1 < intestazioni.length; i += 2) c.setRequestProperty(intestazioni[i], intestazioni[i + 1]);
            if (corpo != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", tipo);
                try (OutputStream os = c.getOutputStream()) { os.write(corpo.getBytes("UTF-8")); }
            }
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            return new Risposta(code, in == null ? "" : leggi(in));
        } catch (Exception e) {
            return new Risposta(-1, "");
        }
    }

    private static String leggi(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toString("UTF-8").trim();
    }

    private static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; }
    }

    private static String erroreDi(Risposta r, String app) {
        if (r.codice == -1) return "Niente rete: non riesco a sentire " + app + ".";
        try { String e = new JSONObject(r.testo).optString("error", ""); if (!e.isEmpty()) return e; } catch (Exception ignored) { }
        if (!r.testo.isEmpty() && r.testo.length() < 200 && !r.testo.startsWith("<")) return r.testo;
        return app + " non ha risposto (" + r.codice + ").";
    }

    // ------------------------------------------------------------------ Opifex

    private static String opifexApi(String nome) { return Integrations.OPIFEX_CAPTURE.replace("/capture", "/" + nome); }

    /** «Oggi in Opifex: focus …; da fare …; abitudini 1 su 3.» */
    static String opifexOggi(Context ctx) {
        String token = Integrations.opifexToken(ctx);
        if (token.isEmpty()) return "Manca il codice di Opifex: inseriscilo nelle impostazioni di Satori.";
        Risposta r = http("GET", opifexApi("widget"), null, null, "x-opifex-token", token);
        if (r.codice != 200) return erroreDi(r, "Opifex");
        try {
            JSONObject j = new JSONObject(r.testo);
            List<String> focus = titoli(j.optJSONArray("focus"));
            List<String> poi = titoli(j.optJSONArray("next"));
            JSONObject h = j.optJSONObject("habits");
            StringBuilder b = new StringBuilder();
            if (focus.isEmpty() && poi.isEmpty()) b.append("In Opifex non hai niente da fare per oggi. ");
            if (!focus.isEmpty()) b.append("Il focus di oggi: ").append(elenco(focus)).append(". ");
            if (!poi.isEmpty()) b.append(focus.isEmpty() ? "Da fare oggi: " : "Poi: ").append(elenco(poi)).append(". ");
            if (h != null && h.optInt("total") > 0) {
                b.append("Abitudini: ").append(h.optInt("done")).append(" su ").append(h.optInt("total")).append(".");
            }
            return b.toString().trim();
        } catch (Exception e) {
            return "Opifex ha risposto in modo strano.";
        }
    }

    private static List<String> titoli(JSONArray a) {
        List<String> l = new ArrayList<>();
        if (a == null) return l;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            String t = o.optString("title", "").trim();
            String ora = o.optString("time", "");
            if (o.isNull("time")) ora = "";
            if (!t.isEmpty()) l.add((ora.isEmpty() ? "" : "alle " + ora + " ") + t + (o.optBoolean("late") ? ", in ritardo" : ""));
        }
        return l;
    }

    static String elenco(List<String> l) {
        int n = Math.min(l.size(), 6);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) b.append(i == 0 ? "" : i == n - 1 ? " e " : "; ").append(l.get(i));
        if (l.size() > n) b.append(", e altre ").append(l.size() - n);
        return b.toString();
    }

    /** Segna fatto in Opifex. codice 300 = più di uno simile (il testo li elenca dopo i due punti). */
    static Risposta opifexFatto(Context ctx, String cosa, boolean primo) {
        String token = Integrations.opifexToken(ctx);
        if (token.isEmpty()) return new Risposta(401, "Manca il codice di Opifex: inseriscilo nelle impostazioni di Satori.");
        try {
            JSONObject body = new JSONObject().put("text", cosa).put("first", primo);
            Risposta r = http("POST", opifexApi("done"), body.toString(), "application/json; charset=utf-8", "x-opifex-token", token);
            if (r.codice == 200 || r.codice == 300 || r.codice == 404) return r;
            return new Risposta(r.codice, erroreDi(r, "Opifex"));
        } catch (Exception e) {
            return new Risposta(-1, "Non sono riuscito a parlare con Opifex.");
        }
    }

    /** Segna fatto proprio quell'impegno (dal riquadro in home). */
    static Risposta opifexFattoId(Context ctx, String id) {
        try {
            Risposta r = http("POST", opifexApi("done"), new JSONObject().put("id", id).toString(), "application/json; charset=utf-8",
                    "x-opifex-token", Integrations.opifexToken(ctx));
            return r.codice == 200 || r.codice == 404 ? r : new Risposta(r.codice, erroreDi(r, "Opifex"));
        } catch (Exception e) {
            return new Risposta(-1, "Non sono riuscito a parlare con Opifex.");
        }
    }

    // ------------------------------------------------------------------ Dimmispensa

    /** Dalle icone in home: [azione] = "finito" (via dalla dispensa) o "uno" (uno in meno). */
    static Risposta dimmispensaAzione(Context ctx, String azione, String id) {
        try {
            Risposta r = http("POST", Integrations.DIMMISPENSA_URL + "api/notify?satori=1",
                    new JSONObject().put("azione", azione).put("id", id).toString(), "application/json; charset=utf-8",
                    "x-satori-key", dimmispensaCodice(ctx));
            JSONObject j = r.testo.startsWith("{") ? new JSONObject(r.testo) : new JSONObject();
            if (r.codice == 200 && j.optBoolean("ok")) return new Risposta(200, j.optString("text"));
            return new Risposta(r.codice == 200 ? -1 : r.codice, j.optString("error", "Dimmispensa non ha risposto: controlla la rete."));
        } catch (Exception e) {
            return new Risposta(-1, "Non sono riuscito a parlare con Dimmispensa.");
        }
    }

    static String dimmispensaCodice(Context c) { return sp(c).getString("dimmiKey", ""); }

    static void setDimmispensaCodice(Context c, String k) { sp(c).edit().putString("dimmiKey", k.trim()).apply(); }

    /** Cosa scade nei prossimi giorni; [dove] = "frigo", "freezer", "dispensa" o null per tutto. */
    static String scadenze(Context ctx, String dove) {
        String key = dimmispensaCodice(ctx);
        if (key.isEmpty()) return "Manca il codice di Dimmispensa: crealo in Dimmispensa, Impostazioni, e incollalo in Satori.";
        Risposta r = http("GET", Integrations.DIMMISPENSA_URL + "api/notify?satori=1", null, null, "x-satori-key", key);
        if (r.codice != 200) return erroreDi(r, "Dimmispensa");
        try {
            JSONArray a = new JSONObject(r.testo).optJSONArray("items");
            List<String> scaduti = new ArrayList<>(), oggi = new ArrayList<>(), domani = new ArrayList<>(), presto = new ArrayList<>();
            for (int i = 0; a != null && i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (dove != null && !dove.equals(o.optString("loc"))) continue;
                int g = o.optInt("days");
                String n = o.optString("name", "").trim();
                if (n.isEmpty()) continue;
                if (g < 0) scaduti.add(n); else if (g == 0) oggi.add(n); else if (g == 1) domani.add(n); else if (g <= 4) presto.add(n);
            }
            String dov = dove == null ? "" : dove.equals("dispensa") ? " in dispensa" : " in " + dove;
            if (scaduti.isEmpty() && oggi.isEmpty() && domani.isEmpty() && presto.isEmpty()) {
                return "Niente" + dov + " in scadenza nei prossimi giorni.";
            }
            StringBuilder b = new StringBuilder();
            if (!oggi.isEmpty()) b.append("Scade oggi").append(dov).append(": ").append(elenco(oggi)).append(". ");
            if (!domani.isEmpty()) b.append("Domani: ").append(elenco(domani)).append(". ");
            if (!presto.isEmpty()) b.append("Entro pochi giorni: ").append(elenco(presto)).append(". ");
            if (!scaduti.isEmpty()) b.append("Già scaduti: ").append(elenco(scaduti)).append(".");
            return b.toString().trim();
        } catch (Exception e) {
            return "Dimmispensa ha risposto in modo strano.";
        }
    }

    // ------------------------------------------------------------------ Firebase (REST)

    private static final String SALV_KEY = "AIzaSyCksd-gSLwbo8fJDNmpQGRkUrwBGDvsKYA";
    private static final String SALV_DB = "https://salvadanaiofamily-default-rtdb.europe-west1.firebasedatabase.app/";
    private static final String LK_KEY = "AIzaSyC1iFMAzETYr3uyf4SnISV3ISItuvznIZo";

    /** Scambia il refresh token con un token di accesso; {idToken, nuovoRefresh} oppure null. */
    private static String[] rinnova(String apiKey, String refresh) {
        Risposta r = http("POST", "https://securetoken.googleapis.com/v1/token?key=" + apiKey,
                "grant_type=refresh_token&refresh_token=" + enc(refresh), "application/x-www-form-urlencoded");
        if (r.codice != 200) return r.codice == -1 ? new String[]{null, "rete"} : null;
        try {
            JSONObject j = new JSONObject(r.testo);
            return new String[]{j.getString("id_token"), j.optString("refresh_token", refresh)};
        } catch (Exception e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ Salvadanaio

    static boolean salvadanaioCollegato(Context c) { return !sp(c).getString("salvRefresh", "").isEmpty(); }

    /** Login con nome e codice segreto (come in Salvadanaio). Ritorna null se va bene, altrimenti l'errore. */
    static String salvadanaioLogin(Context ctx, String nome, String codice) {
        String email = nome.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "") + "@salvadanaiofamily.app";
        try {
            JSONObject body = new JSONObject().put("email", email).put("password", codice).put("returnSecureToken", true);
            Risposta r = http("POST", "https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=" + SALV_KEY,
                    body.toString(), "application/json; charset=utf-8");
            if (r.codice == -1) return "Niente rete.";
            if (r.codice != 200) return "Nome o codice sbagliati.";
            JSONObject j = new JSONObject(r.testo);
            sp(ctx).edit().putString("salvUid", j.getString("localId")).putString("salvRefresh", j.getString("refreshToken")).apply();
            return null;
        } catch (Exception e) {
            return "Non sono riuscito ad accedere.";
        }
    }

    static void salvadanaioScollega(Context c) { sp(c).edit().remove("salvUid").remove("salvRefresh").apply(); }

    /** Il riassunto del periodo scritto da Salvadanaio (satori_v1), oppure un messaggio d'errore in "errore". */
    static JSONObject salvadanaio(Context ctx) {
        JSONObject err = new JSONObject();
        try {
            String uid = sp(ctx).getString("salvUid", ""), ref = sp(ctx).getString("salvRefresh", "");
            if (ref.isEmpty()) return err.put("errore", "Salvadanaio non è collegato: inserisci nome e codice nelle impostazioni di Satori.");
            String[] t = rinnova(SALV_KEY, ref);
            if (t == null) { salvadanaioScollega(ctx); return err.put("errore", "L'accesso a Salvadanaio è scaduto: ricollegalo nelle impostazioni di Satori."); }
            if (t[0] == null) return err.put("errore", "Niente rete: non riesco a sentire Salvadanaio.");
            sp(ctx).edit().putString("salvRefresh", t[1]).apply();
            Risposta r = http("GET", SALV_DB + "salvadanaio/profiles/" + uid + "/satori_v1.json?auth=" + enc(t[0]), null, null);
            if (r.codice != 200) return err.put("errore", erroreDi(r, "Salvadanaio"));
            if (r.testo.equals("null")) return err.put("errore", "Apri Salvadanaio una volta: deve preparare il riassunto per Satori.");
            Object v = new org.json.JSONTokener(r.testo).nextValue();
            return v instanceof JSONObject ? (JSONObject) v : new JSONObject(String.valueOf(v));
        } catch (Exception e) {
            try { return err.put("errore", "Salvadanaio ha risposto in modo strano."); } catch (Exception x) { return err; }
        }
    }

    // ------------------------------------------------------------------ Linguanki

    static boolean linguankiCollegato(Context c) { return !sp(c).getString("lkRefresh", "").isEmpty(); }

    /** Codice copiato da Linguanki: "LK1." + base64 di {"u": uid, "r": refresh}. */
    static boolean setLinguankiCodice(Context c, String codice) {
        try {
            String s = codice.trim();
            if (!s.startsWith("LK1.")) return false;
            JSONObject j = new JSONObject(new String(Base64.decode(s.substring(4), Base64.DEFAULT), "UTF-8"));
            sp(c).edit().putString("lkUid", j.getString("u")).putString("lkRefresh", j.getString("r")).apply();
            for (File f : cacheFiles(c)) f.delete();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static final class Carta {
        final String parola, lettura, significato;
        Carta(String p, String l, String s) { parola = p; lettura = l; significato = s; }
    }

    static final class Lingua {
        String nome = "";
        String tag;          // lingua per la voce (zh-CN, ja-JP…), null se non la conosco
        List<Carta> carte = new ArrayList<>();
        String errore;
    }

    private static File[] cacheFiles(Context c) {
        File[] l = c.getFilesDir().listFiles((d, n) -> n.startsWith("linguanki_"));
        return l == null ? new File[0] : l;
    }

    /** Le carte della lingua detta ("cinese" se vuota). Tenute in un file per un giorno. */
    static Lingua linguanki(Context ctx, String quale) {
        Lingua out = new Lingua();
        String chiave = Voce.norm(quale == null || quale.isEmpty() ? "cinese" : quale);
        String oggi = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date());
        File cache = new File(ctx.getFilesDir(), "linguanki_" + chiave.replace(' ', '_') + ".json");
        try {
            if (cache.exists()) {
                JSONObject j = new JSONObject(leggi(new FileInputStream(cache)));
                if (oggi.equals(j.optString("giorno"))) return daJson(j);
            }
        } catch (Exception ignored) { }
        try {
            String uid = sp(ctx).getString("lkUid", ""), ref = sp(ctx).getString("lkRefresh", "");
            if (ref.isEmpty()) { out.errore = "Linguanki non è collegato: copia il codice da Linguanki, Impostazioni, in Satori."; return vecchia(cache, out); }
            String[] t = rinnova(LK_KEY, ref);
            if (t == null) { out.errore = "L'accesso a Linguanki è scaduto: copia di nuovo il codice da Linguanki."; return vecchia(cache, out); }
            if (t[0] == null) { out.errore = "Niente rete: non riesco a sentire Linguanki."; return vecchia(cache, out); }
            sp(ctx).edit().putString("lkRefresh", t[1]).apply();
            String base = "https://firestore.googleapis.com/v1/projects/linguanki/databases/(default)/documents/users/" + uid + "/";
            String auth = "Bearer " + t[0];

            // lingua
            String langId = null;
            int migliore = 0;
            for (JSONObject d : lista(base + "langs?pageSize=100", auth)) {
                String nome = campo(d, "name");
                int s = Voce.somiglianza(chiave, Voce.norm(nome));
                if (Voce.norm(nome).startsWith(chiave.length() > 4 ? chiave.substring(0, chiave.length() - 1) : chiave)) s = 100;
                if (s > migliore) { migliore = s; langId = campo(d, "id"); out.nome = nome; }
            }
            if (langId == null || migliore < 70) { out.errore = "In Linguanki non trovo la lingua «" + chiave + "»."; return out; }
            out.tag = tag(out.nome);
            // mazzi di quella lingua
            List<String> mazzi = new ArrayList<>();
            for (JSONObject d : lista(base + "decks?pageSize=300&mask.fieldPaths=id&mask.fieldPaths=lang", auth)) {
                if (langId.equals(campo(d, "lang"))) mazzi.add(campo(d, "id"));
            }
            // carte
            for (JSONObject d : lista(base + "cards?pageSize=300&mask.fieldPaths=deck&mask.fieldPaths=f&mask.fieldPaths=r&mask.fieldPaths=b", auth)) {
                if (!mazzi.contains(campo(d, "deck"))) continue;
                String f = pulito(campo(d, "f")), b = pulito(campo(d, "b"));
                if (f.isEmpty() || b.isEmpty()) continue;
                out.carte.add(new Carta(f, pulito(campo(d, "r")), b));
            }
            if (out.carte.isEmpty()) { out.errore = "Non ci sono carte di " + out.nome + " in Linguanki."; return out; }
            JSONObject j = new JSONObject().put("giorno", oggi).put("nome", out.nome).put("tag", out.tag == null ? "" : out.tag);
            JSONArray a = new JSONArray();
            for (Carta c : out.carte) a.put(new JSONArray().put(c.parola).put(c.lettura).put(c.significato));
            j.put("carte", a);
            try (FileOutputStream fo = new FileOutputStream(cache)) { fo.write(j.toString().getBytes("UTF-8")); }
            return out;
        } catch (Exception e) {
            out.errore = "Linguanki ha risposto in modo strano.";
            return vecchia(cache, out);
        }
    }

    private static Lingua vecchia(File cache, Lingua out) {
        try { if (cache.exists()) return daJson(new JSONObject(leggi(new FileInputStream(cache)))); } catch (Exception ignored) { }
        return out;
    }

    private static Lingua daJson(JSONObject j) {
        Lingua l = new Lingua();
        l.nome = j.optString("nome");
        l.tag = j.optString("tag").isEmpty() ? null : j.optString("tag");
        JSONArray a = j.optJSONArray("carte");
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONArray c = a.optJSONArray(i);
            if (c != null) l.carte.add(new Carta(c.optString(0), c.optString(1), c.optString(2)));
        }
        return l;
    }

    private static List<JSONObject> lista(String url, String auth) throws Exception {
        List<JSONObject> out = new ArrayList<>();
        String token = null;
        for (int pagina = 0; pagina < 30; pagina++) {
            Risposta r = http("GET", url + (token == null ? "" : "&pageToken=" + enc(token)), null, null, "Authorization", auth);
            if (r.codice != 200) throw new Exception("firestore " + r.codice);
            JSONObject j = new JSONObject(r.testo);
            JSONArray d = j.optJSONArray("documents");
            for (int i = 0; d != null && i < d.length(); i++) out.add(d.getJSONObject(i));
            token = j.optString("nextPageToken", "");
            if (token.isEmpty()) break;
        }
        return out;
    }

    private static String campo(JSONObject doc, String nome) {
        JSONObject f = doc.optJSONObject("fields");
        JSONObject v = f == null ? null : f.optJSONObject(nome);
        if (v == null) return "";
        if (v.has("stringValue")) return v.optString("stringValue");
        if (v.has("integerValue")) return v.optString("integerValue");
        return "";
    }

    static String pulito(String s) {
        return s.replaceAll("<[^>]*>", " ").replace("&nbsp;", " ").replace("&amp;", "&").replaceAll("\\s+", " ").trim();
    }

    /** Lingua della voce dal nome della lingua in Linguanki. */
    static String tag(String nome) {
        String n = Voce.norm(nome);
        String[][] t = {{"cines", "zh-CN"}, {"mandarin", "zh-CN"}, {"chinese", "zh-CN"}, {"giappon", "ja-JP"}, {"japan", "ja-JP"},
                {"tedesc", "de-DE"}, {"german", "de-DE"}, {"ingles", "en-US"}, {"english", "en-US"}, {"frances", "fr-FR"},
                {"french", "fr-FR"}, {"spagn", "es-ES"}, {"spanish", "es-ES"}, {"corean", "ko-KR"}, {"korean", "ko-KR"},
                {"russ", "ru-RU"}, {"portogh", "pt-PT"}, {"olandes", "nl-NL"}, {"svedes", "sv-SE"}, {"polacc", "pl-PL"}};
        for (String[] x : t) if (n.contains(x[0])) return x[1];
        return null;
    }
}
