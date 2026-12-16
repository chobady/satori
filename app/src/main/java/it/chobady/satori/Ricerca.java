package it.chobady.satori;

import android.content.Context;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Ricerca su internet per l'IA del telefono: Satori cerca, l'IA legge i risultati e risponde.
 * Il ragionamento resta sul telefono: fuori va solo la ricerca (poche parole).
 *  - Brave Search (con la tua chiave) oppure Tavily (con la tua chiave);
 *  - Wikipedia sempre, senza chiave, anche come ripiego.
 */
final class Ricerca {

    private Ricerca() { }

    static String braveKey(Context c) { return Prefs.sp(c).getString("braveKey", ""); }

    static void setBraveKey(Context c, String k) { Prefs.sp(c).edit().putString("braveKey", k.trim()).apply(); }

    static String tavilyKey(Context c) { return Prefs.sp(c).getString("tavilyKey", ""); }

    static void setTavilyKey(Context c, String k) { Prefs.sp(c).edit().putString("tavilyKey", k.trim()).apply(); }

    static boolean attiva(Context c) { return Prefs.sp(c).getBoolean("aiRicerca", true); }

    static void setAttiva(Context c, boolean on) { Prefs.sp(c).edit().putBoolean("aiRicerca", on).apply(); }

    static String motore(Context c) {
        return !braveKey(c).isEmpty() ? "Brave" : !tavilyKey(c).isEmpty() ? "Tavily" : "Wikipedia";
    }

    /** Testo dei risultati (al massimo ~1500 caratteri), oppure null se non trova niente o manca la rete. */
    static String cerca(Context c, String domanda) {
        String r = null;
        if (!braveKey(c).isEmpty()) r = brave(braveKey(c), domanda);
        else if (!tavilyKey(c).isEmpty()) r = tavily(tavilyKey(c), domanda);
        String w = wikipedia(domanda);
        if (r == null) r = w;
        else if (w != null && r.length() < 900) r = r + "\n" + w;
        if (r == null) return null;
        r = r.replaceAll("\\s+\\n", "\n").trim();
        return r.length() > 1500 ? r.substring(0, 1500) : r;
    }

    private static String pulito(String s) {
        return Collegamenti.pulito(s == null ? "" : s).replace("&#x27;", "'").replace("&quot;", "\"");
    }

    static String brave(String key, String q) {
        Collegamenti.Risposta r = Collegamenti.http("GET", "https://api.search.brave.com/res/v1/web/search?count=5&extra_snippets=true&q="
                + Uri.encode(q), null, null, "Accept", "application/json", "X-Subscription-Token", key);
        if (r.codice != 200) return null;
        try {
            JSONObject j = new JSONObject(r.testo);
            StringBuilder b = new StringBuilder();
            JSONObject web = j.optJSONObject("web");
            JSONArray res = web == null ? null : web.optJSONArray("results");
            for (int i = 0; res != null && i < res.length() && b.length() < 1400; i++) {
                JSONObject o = res.getJSONObject(i);
                b.append("- ").append(pulito(o.optString("title"))).append(": ").append(pulito(o.optString("description")));
                if (!o.optString("age").isEmpty()) b.append(" (").append(o.optString("age")).append(")");
                JSONArray ex = o.optJSONArray("extra_snippets");
                for (int k = 0; ex != null && k < Math.min(2, ex.length()); k++) b.append(" ").append(pulito(ex.optString(k)));
                b.append("\n");
            }
            return b.length() == 0 ? null : b.toString();
        } catch (Exception e) {
            return null;
        }
    }

    static String tavily(String key, String q) {
        try {
            JSONObject body = new JSONObject().put("query", q).put("max_results", 5).put("include_answer", true);
            Collegamenti.Risposta r = Collegamenti.http("POST", "https://api.tavily.com/search", body.toString(),
                    "application/json", "Authorization", "Bearer " + key);
            if (r.codice != 200) return null;
            JSONObject j = new JSONObject(r.testo);
            StringBuilder b = new StringBuilder();
            if (!j.optString("answer").isEmpty() && !j.isNull("answer")) b.append("Sintesi: ").append(j.optString("answer")).append("\n");
            JSONArray res = j.optJSONArray("results");
            for (int i = 0; res != null && i < res.length() && b.length() < 1400; i++) {
                JSONObject o = res.getJSONObject(i);
                String t = pulito(o.optString("content"));
                if (t.length() > 350) t = t.substring(0, 350);
                b.append("- ").append(pulito(o.optString("title"))).append(": ").append(t).append("\n");
            }
            return b.length() == 0 ? null : b.toString();
        } catch (Exception e) {
            return null;
        }
    }

    static String wikipedia(String q) {
        try {
            String t = VoceActivity.riassuntoWikipedia(q);
            return t == null ? null : "- Wikipedia: " + t;
        } catch (Exception e) {
            return null;
        }
    }
}
