package it.chobady.satori;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Le parole straniere nelle risposte dell'IA arrivano tra tag (<en>dog</en>): così la voce le dice
 * con la pronuncia giusta, se il motore vocale ha quella lingua. Niente Android: si prova coi test.
 */
final class Lingue {

    private Lingue() { }

    private static final Pattern TAG = Pattern.compile("<(en|de|fr|es|ja|zh|ko|ru|pt|nl)>(.*?)</\\1>", Pattern.DOTALL);

    static String voce(String codice) {
        switch (codice) {
            case "en": return "en-US";
            case "de": return "de-DE";
            case "fr": return "fr-FR";
            case "es": return "es-ES";
            case "ja": return "ja-JP";
            case "zh": return "zh-CN";
            case "ko": return "ko-KR";
            case "ru": return "ru-RU";
            case "pt": return "pt-PT";
            case "nl": return "nl-NL";
            default: return "it-IT";
        }
    }

    /** Pezzi {lingua della voce, testo, ripiego in italiano}. */
    static List<String[]> pezzi(String s) {
        List<String[]> out = new ArrayList<>();
        Matcher m = TAG.matcher(s);
        int da = 0;
        while (m.find()) {
            String prima = senzaTag(s.substring(da, m.start())).trim();
            if (!prima.isEmpty()) out.add(new String[]{"it", prima});
            String parola = senzaTag(m.group(2)).trim();
            if (!parola.isEmpty()) out.add(new String[]{voce(m.group(1)), parola, parola});
            da = m.end();
        }
        String resto = senzaTag(s.substring(da)).trim();
        if (!resto.isEmpty()) out.add(new String[]{"it", resto});
        return out;
    }

    /** Il testo da mostrare, senza tag. */
    static String testo(String s) {
        return senzaTag(s).replaceAll("\\s+([,.;:!?])", "$1").replaceAll("\\s+", " ").trim();
    }

    private static String senzaTag(String s) {
        return s.replaceAll("</?[a-z]{2}>", "");
    }
}
