package it.chobady.satori;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/**
 * Le tue routine: una riga per routine, «nome: frase; frase; frase».
 * Es. «palestra: metti la musica; timer di 60 minuti; non disturbare».
 */
final class Routine {

    private Routine() { }

    static final class Una {
        final String nome;
        final List<String> frasi = new ArrayList<>();
        Una(String nome) { this.nome = nome; }
    }

    static String testo(Context c) {
        return Prefs.sp(c).getString("routine", "mattina: che tempo fa; cosa devo fare oggi; cose da fare\n"
                + "sera: cosa scade in frigo; quanto ho speso oggi; parola del giorno");
    }

    static void setTesto(Context c, String t) { Prefs.sp(c).edit().putString("routine", t).apply(); }

    static List<Una> tutte(String testo) {
        List<Una> out = new ArrayList<>();
        for (String riga : testo.split("\n")) {
            int k = riga.indexOf(':');
            if (k <= 0) continue;
            Una u = new Una(riga.substring(0, k).trim());
            for (String f : riga.substring(k + 1).split(";")) if (!f.trim().isEmpty()) u.frasi.add(f.trim());
            if (!u.nome.isEmpty() && !u.frasi.isEmpty()) out.add(u);
        }
        return out;
    }

    static List<String> nomi(Context c) {
        List<String> l = new ArrayList<>();
        for (Una u : tutte(testo(c))) l.add(u.nome);
        return l;
    }

    static Una trova(Context c, String nome) { return trova(tutte(testo(c)), nome); }

    static Una trova(List<Una> tutte, String nome) {
        String n = Voce.norm(nome);
        n = Voce.cut2(n, "routine", "la routine");
        n = Voce.cut2(n, "di", "del", "della", "per", "la", "il");
        if (n.isEmpty()) return null;
        Una best = null;
        int bs = 0;
        for (Una u : tutte) {
            int s = Voce.somiglianza(n, Voce.norm(u.nome));
            if (s > bs) { bs = s; best = u; }
        }
        return bs >= 85 ? best : null;
    }
}
