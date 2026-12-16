package it.chobady.satori;

import android.app.Activity;
import android.app.Notification;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pagamenti con Curve Pay → Salvadanaio. Satori legge la notifica di Curve quando paghi,
 * la tiene in coda e alla prossima apertura di Salvadanaio da Satori apre "Nuova spesa"
 * con solo l'importo già scritto: il resto lo completi tu.
 */
final class Curve {

    private Curve() { }

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("curve", Context.MODE_PRIVATE); }

    static boolean isCurve(String pkg) { return pkg != null && pkg.toLowerCase(Locale.ROOT).contains("curve"); }

    // 12,50 €  ·  €12.50  ·  EUR 12,50  ·  1.234,56 €
    private static final Pattern AMOUNT = Pattern.compile(
            "(?:€|eur)\\s?(\\d{1,3}(?:[.,\\s]\\d{3})*(?:[.,]\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)"
                    + "|(\\d{1,3}(?:[.,\\s]\\d{3})*(?:[.,]\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)\\s?(?:€|eur\\b)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern MERCHANT = Pattern.compile(
            "\\b(?:at|presso|da|a|su|in|to|@)\\s+([^\\n.,!]{2,60})", Pattern.CASE_INSENSITIVE);

    /** Chiamato per ogni notifica: se è un pagamento Curve lo mette in coda. */
    static void capture(Context c, StatusBarNotification sbn) {
        try {
            if (!isCurve(sbn.getPackageName())) return;
            Notification n = sbn.getNotification();
            if (n == null || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
            Bundle ex = n.extras;
            String title = str(ex.getCharSequence(Notification.EXTRA_TITLE));
            String text = str(ex.getCharSequence(Notification.EXTRA_BIG_TEXT));
            if (text.isEmpty()) text = str(ex.getCharSequence(Notification.EXTRA_TEXT));
            String all = (title + "\n" + text).trim();
            sp(c).edit().putString("lastRaw", all).apply(); // per sistemare il riconoscimento se serve
            String low = all.toLowerCase(Locale.ROOT);
            if (low.contains("rifiutat") || low.contains("declined") || low.contains("non riuscit") || low.contains("failed")) return;

            Matcher m = AMOUNT.matcher(all);
            if (!m.find()) return;
            String num = m.group(1) != null ? m.group(1) : m.group(2);
            double amount = parseAmount(num);
            if (amount <= 0) return;

            boolean refund = low.contains("rimbors") || low.contains("refund") || low.contains("accredit");
            String merchant = "";
            Matcher mm = MERCHANT.matcher(all.substring(m.end()));
            if (mm.find()) merchant = mm.group(1).trim();
            if (merchant.isEmpty()) {
                mm = MERCHANT.matcher(all);
                while (mm.find()) {
                    String g = mm.group(1).trim();
                    if (!AMOUNT.matcher(g).find()) { merchant = g; break; }
                }
            }
            if (merchant.isEmpty()) merchant = title.isEmpty() ? "Curve" : title;
            merchant = merchant.replaceAll("\\s+", " ").trim();

            long when = sbn.getPostTime();
            String id = Long.toString(Math.abs((sbn.getKey() + "|" + num + "|" + (when / 60_000)).hashCode()), 36);
            JSONArray q = queue(c);
            for (int i = 0; i < q.length(); i++) if (id.equals(q.getJSONObject(i).optString("id"))) return;
            String seen = sp(c).getString("seen", "");
            if (seen.contains("|" + id + "|")) return;

            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("amount", Math.round(amount * 100) / 100.0);
            o.put("merchant", merchant);
            o.put("date", new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(when)));
            o.put("time", new SimpleDateFormat("HH:mm", Locale.US).format(new Date(when)));
            o.put("dir", refund ? "in" : "out");
            o.put("raw", all.length() > 200 ? all.substring(0, 200) : all);
            q.put(o);
            String s2 = seen + "|" + id + "|";
            if (s2.length() > 4000) s2 = s2.substring(s2.length() - 4000);
            sp(c).edit().putString("queue", q.toString()).putString("seen", s2).apply();
        } catch (Exception ignored) { }
    }

    static JSONArray queue(Context c) {
        try { return new JSONArray(sp(c).getString("queue", "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    static int pending(Context c) { return queue(c).length(); }

    /** "2 pagamenti Curve · 37,50 €" per la home. */
    static String summary(Context c) {
        JSONArray q = queue(c);
        double tot = 0;
        for (int i = 0; i < q.length(); i++) {
            JSONObject o = q.optJSONObject(i);
            if (o != null && "out".equals(o.optString("dir"))) tot += o.optDouble("amount", 0);
        }
        String n = q.length() == 1 ? "1 pagamento Curve" : q.length() + " pagamenti Curve";
        return n + " · " + String.format(Locale.ITALIAN, "%.2f €", tot);
    }

    /**
     * Apre Salvadanaio sulla "Nuova spesa" con solo l'importo (e la data) del primo pagamento in coda:
     * cosa, categoria e il resto li scegli tu. Se ce n'è più di uno, il prossimo arriva al tocco successivo.
     */
    static boolean sendToSalvadanaio(Activity a) {
        JSONArray q = queue(a);
        JSONObject first = null;
        JSONArray rest = new JSONArray();
        for (int i = 0; i < q.length(); i++) {
            JSONObject o = q.optJSONObject(i);
            if (o == null || !"out".equals(o.optString("dir"))) continue; // i rimborsi non diventano spese
            if (first == null) first = o; else rest.put(o);
        }
        sp(a).edit().putString("queue", rest.toString()).apply();
        if (first == null) return false;
        String importo = String.format(Locale.US, "%.2f", first.optDouble("amount", 0));
        String url = Integrations.SALVADANAIO_URL + "?nuova=1&importo=" + importo
                + (first.optString("date").isEmpty() ? "" : "&data=" + first.optString("date"))
                + "&da=Curve&t=" + Long.toString(System.currentTimeMillis(), 36);
        Integrations.openWithUrl(a, Prefs.SALVADANAIO, url);
        return true;
    }

    static String lastRaw(Context c) { return sp(c).getString("lastRaw", ""); }

    private static double parseAmount(String s) {
        s = s.replace(" ", "");
        int lc = s.lastIndexOf(','), ld = s.lastIndexOf('.');
        if (lc > ld) s = s.replace(".", "").replace(',', '.');      // 1.234,56
        else if (ld > lc && lc >= 0) s = s.replace(",", "");          // 1,234.56
        else if (ld >= 0 && s.length() - ld - 1 == 3) s = s.replace(".", ""); // 1.234
        try { return Double.parseDouble(s); } catch (Exception e) { return 0; }
    }

    private static String str(CharSequence cs) { return cs == null ? "" : cs.toString().trim(); }
}
