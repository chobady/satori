package it.chobady.satori;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * Backup di tutto quello che hai impostato in Satori: app scelte, conti alla rovescia, codici delle tue app,
 * preferenze, statistiche. Diventa un file cifrato con la tua password (vedi Cassaforte).
 * Restano fuori le cose che valgono solo per questo telefono o per questo momento (cache, pomodoro in corso,
 * foto messe nella rubrica, app senza internet: la VPN va riattivata a mano) e i modelli scaricati.
 */
final class Backup {

    private Backup() { }

    static final String[] FILE = {"satori", "integrations", "glance", "stats", "pomodoro", "quickask", "shortcuts", "localsend"};

    private static final Set<String> FUORI = new HashSet<>(Arrays.asList(
            "satori/opifexWidget", "satori/opifexWidgetT", "satori/dispensaIcone", "satori/dispensaIconeT",
            "satori/voltiMessi", "satori/voltiUltimo", "satori/aiDownload", "satori/netBlocked", "satori/timer",
            "satori/ondateDnd", "satori/ondateDndT", "satori/ondateSalta", "satori/ondateRegole", "satori/ondateVisti", "satori/ondateDa",
            "satori/emojiFont", "satori/emojiFontNome", "satori/emojiFontAvvii",
            "glance/opifexNext", "glance/weather", "glance/weatherAt", "glance/week",
            "pomodoro/endsAt", "pomodoro/break", "pomodoro/dndByUs", "pomodoro/nero", "pomodoro/startedAt", "pomodoro/finishedAt",
            "localsend/fingerprint"));

    private static SharedPreferences sp(Context c, String file) { return c.getSharedPreferences(file, Context.MODE_PRIVATE); }

    static JSONObject esporta(Context c) throws Exception {
        JSONObject dati = new JSONObject();
        for (String f : FILE) {
            JSONObject o = new JSONObject();
            for (Map.Entry<String, ?> e : sp(c, f).getAll().entrySet()) {
                if (FUORI.contains(f + "/" + e.getKey()) || e.getValue() == null) continue;
                Object v = e.getValue();
                JSONArray x = new JSONArray();
                if (v instanceof Boolean) x.put("b").put(v);
                else if (v instanceof Integer) x.put("i").put(v);
                else if (v instanceof Long) x.put("l").put(String.valueOf(v));
                else if (v instanceof Float) x.put("f").put(String.valueOf(v));
                else if (v instanceof String) x.put("s").put(v);
                else if (v instanceof Set) {
                    JSONArray a = new JSONArray();
                    for (Object s : (Set<?>) v) a.put(String.valueOf(s));
                    x.put("ss").put(a);
                } else continue;
                o.put(e.getKey(), x);
            }
            dati.put(f, o);
        }
        return new JSONObject().put("formato", 1).put("quando", System.currentTimeMillis()).put("dati", dati);
    }

    /** Rimette tutto com'era nel backup. Prima legge l'intero file: se qualcosa non torna, non cambia niente. */
    static void ripristina(Context c, JSONObject j) throws Exception {
        if (j.optInt("formato") != 1) throw new Cassaforte.Errore("Questo backup viene da una versione più nuova di Satori: aggiornala e riprova.");
        JSONObject dati = j.getJSONObject("dati");
        SharedPreferences.Editor[] pronti = new SharedPreferences.Editor[FILE.length];
        for (int n = 0; n < FILE.length; n++) {
            String f = FILE[n];
            JSONObject o = dati.optJSONObject(f);
            if (o == null) continue;
            SharedPreferences.Editor e = sp(c, f).edit();
            for (String k : sp(c, f).getAll().keySet()) if (!FUORI.contains(f + "/" + k)) e.remove(k);
            for (Iterator<String> it = o.keys(); it.hasNext(); ) {
                String k = it.next();
                if (FUORI.contains(f + "/" + k)) continue;
                JSONArray x = o.getJSONArray(k);
                switch (x.getString(0)) {
                    case "b": e.putBoolean(k, x.getBoolean(1)); break;
                    case "i": e.putInt(k, x.getInt(1)); break;
                    case "l": e.putLong(k, Long.parseLong(x.getString(1))); break;
                    case "f": e.putFloat(k, Float.parseFloat(x.getString(1))); break;
                    case "s": e.putString(k, x.getString(1)); break;
                    case "ss": {
                        Set<String> s = new HashSet<>();
                        JSONArray a = x.getJSONArray(1);
                        for (int i = 0; i < a.length(); i++) s.add(a.getString(i));
                        e.putStringSet(k, s);
                        break;
                    }
                    default:
                }
            }
            pronti[n] = e;
        }
        for (SharedPreferences.Editor e : pronti) if (e != null && !e.commit()) throw new Cassaforte.Errore("Non riesco a salvare: forse manca spazio.");
    }

    static byte[] file(Context c, char[] password) throws Exception {
        return Cassaforte.chiudi(esporta(c).toString().getBytes("UTF-8"), password);
    }

    static JSONObject leggi(byte[] file, char[] password) throws Exception {
        return new JSONObject(new String(Cassaforte.apri(file, password), "UTF-8"));
    }
}
