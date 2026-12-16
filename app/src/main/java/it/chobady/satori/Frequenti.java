package it.chobady.satori;

import android.content.Context;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Le persone con cui parli di più (chi ti scrive su WhatsApp, chi chiami o a cui scrivi con l'assistente):
 * i loro nomi vanno per primi nel suggerimento a Whisper, così li capisce meglio.
 */
final class Frequenti {

    private Frequenti() { }

    private static final int MAX = 30;

    static List<String> nomi(Context c) {
        String s = Prefs.sp(c).getString("nomiFrequenti", "");
        return s.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(s.split("\n")));
    }

    static void usato(Context c, String nome) {
        if (nome == null) return;
        nome = Emoji.togli(nome).trim();
        if (nome.isEmpty() || nome.length() > 40 || nome.matches(".*\\d{4,}.*")) return; // niente numeri di telefono
        List<String> l = nomi(c);
        l.remove(nome);
        l.add(0, nome);
        while (l.size() > MAX) l.remove(l.size() - 1);
        Prefs.sp(c).edit().putString("nomiFrequenti", String.join("\n", l)).apply();
    }
}
