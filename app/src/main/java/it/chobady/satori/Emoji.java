package it.chobady.satori;

import android.content.Context;
import android.graphics.Typeface;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.MetricAffectingSpan;

/**
 * Emoji monocromatiche: disegna le emoji con Noto Emoji (bianco/grigio, come il testo)
 * invece delle emoji colorate di sistema. Font: Noto Emoji, SIL Open Font License.
 */
final class Emoji {

    private static Typeface font;
    private static boolean tried;

    private Emoji() { }

    /** Le emoji scelte da te vincono su quelle monocromatiche; null = quelle di sistema. */
    private static Typeface font(Context c) {
        if (EmojiFont.typeface() != null) return EmojiFont.typeface();
        if (!Prefs.monoEmoji(c)) return null;
        if (!tried) {
            tried = true;
            try { font = Typeface.createFromAsset(c.getAssets(), "fonts/NotoEmoji.ttf"); }
            catch (Exception e) { font = null; } // font non incluso: si usano le emoji di sistema
        }
        return font;
    }

    /** Lo span che applica il font emoji a un pezzo di testo. */
    static final class Span extends MetricAffectingSpan {
        private final Typeface tf;
        Span(Typeface tf) { this.tf = tf; }
        @Override public void updateDrawState(TextPaint p) { p.setTypeface(tf); }
        @Override public void updateMeasureState(TextPaint p) { p.setTypeface(tf); }
    }

    static CharSequence apply(Context c, CharSequence s) {
        if (s == null || s.length() == 0) return s;
        Typeface tf = font(c);
        if (tf == null || !hasEmoji(s)) return s;
        Spannable out = s instanceof Spannable ? (Spannable) s : new SpannableString(s);
        mark(out, tf);
        return out;
    }

    /** Ricalcola gli span su un testo modificabile (es. il campo di risposta). */
    static void refresh(Context c, Spannable s) {
        for (Span sp : s.getSpans(0, s.length(), Span.class)) s.removeSpan(sp);
        Typeface tf = font(c);
        if (tf != null) mark(s, tf);
    }

    private static void mark(Spannable s, Typeface tf) {
        int i = 0, n = s.length();
        while (i < n) {
            int cp = Character.codePointAt(s, i);
            if (isEmoji(cp)) {
                int start = i;
                while (i < n) {
                    int c2 = Character.codePointAt(s, i);
                    if (!(isEmoji(c2) || isJoiner(c2))) break;
                    i += Character.charCount(c2);
                }
                s.setSpan(new Span(tf), start, i, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else {
                i += Character.charCount(cp);
            }
        }
    }

    /** Il nome senza emoji (es. «Mamma ❤️» → «Mamma»): per la rubrica e i mittenti. */
    static String togli(String s) {
        if (s == null || s.isEmpty()) return s == null ? "" : s;
        StringBuilder b = new StringBuilder(s.length());
        boolean tolto = false;
        for (int i = 0; i < s.length(); ) {
            int cp = Character.codePointAt(s, i);
            i += Character.charCount(cp);
            if (isEmoji(cp) || isJoiner(cp) || (cp >= 0x1F3FB && cp <= 0x1F3FF) || cp == 0xFE0E) { tolto = true; continue; }
            b.appendCodePoint(cp);
        }
        if (!tolto) return s;
        String t = b.toString().replaceAll("\\s+", " ").replaceAll("^[\\s\\-–|·•,.]+|[\\s\\-–|·•,.]+$", "").trim();
        return t.isEmpty() ? s.trim() : t;
    }

    private static boolean hasEmoji(CharSequence s) {
        for (int i = 0; i < s.length(); ) {
            int cp = Character.codePointAt(s, i);
            if (isEmoji(cp)) return true;
            i += Character.charCount(cp);
        }
        return false;
    }

    private static boolean isEmoji(int cp) {
        return (cp >= 0x1F000 && cp <= 0x1FAFF)   // emoji principali, bandiere, gesti, cibo…
                || (cp >= 0x2600 && cp <= 0x27BF) // simboli vari e dingbat (☀ ❤ ✈ …)
                || (cp >= 0x2300 && cp <= 0x23FF) // ⌚ ⏰ …
                || (cp >= 0x2B05 && cp <= 0x2B55); // ⬆ ⭐ ⭕ …
    }

    private static boolean isJoiner(int cp) {
        return cp == 0x200D || cp == 0xFE0F || cp == 0x20E3 || (cp >= 0xE0020 && cp <= 0xE007F);
    }
}
