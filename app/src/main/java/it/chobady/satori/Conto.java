package it.chobady.satori;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Un conto alla rovescia verso un giorno (viaggio, compleanno, Natale…), con la sua emoji.
 * Qui c'è solo la logica, senza Android: giorni che mancano, ricorrenze annuali, feste,
 * e le date dette a voce ("il 3 gennaio", "tra due settimane", "sabato"). Il salvataggio è in {@link Conti}.
 */
final class Conto {

    final String id;
    String emoji, nome;
    LocalDate data;        // il giorno (per quelli che si ripetono: il primo, o uno qualsiasi, conta mese e giorno)
    boolean ogniAnno;      // compleanni, anniversari, feste
    boolean blocco = true; // si vede sulla schermata di blocco
    LocalDate creato;      // da quando conta (per l'anello che si riempie)
    int ora = -1, minuto;  // a che ora (-1: tutto il giorno)

    Conto(String id, String emoji, String nome, LocalDate data, boolean ogniAnno, boolean blocco, LocalDate creato) {
        this.id = id == null || id.isEmpty() ? UUID.randomUUID().toString().substring(0, 8) : id;
        this.emoji = sistemaEmoji(emoji, nome);
        this.nome = nome == null ? "" : nome.trim();
        this.data = data;
        this.ogniAnno = ogniAnno;
        this.blocco = blocco;
        this.creato = creato == null ? LocalDate.now() : creato;
    }

    /** Un'emoji vera: se al suo posto c'è una parola ("natale"), cerca l'emoji di quella parola, poi quella del nome. */
    static String sistemaEmoji(String e, String nome) {
        String x = e == null ? "" : e.trim();
        if (haEmoji(x)) return x;
        if (!x.isEmpty()) {
            String daParola = emojiDi(x);
            if (daParola != null) return daParola;
        }
        return emojiPer(nome);
    }

    /** C'è almeno un'emoji (o un simbolo colorato) nel testo? */
    static boolean haEmoji(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            if ((cp >= 0x1F000 && cp <= 0x1FAFF) || (cp >= 0x2600 && cp <= 0x27BF) || (cp >= 0x2300 && cp <= 0x23FF)
                    || (cp >= 0x2B05 && cp <= 0x2B55) || (cp >= 0x2190 && cp <= 0x21FF) || cp == 0x2764 || cp == 0x00A9 || cp == 0x00AE) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ giorni

    /** Il prossimo giorno in cui cade (oggi compreso). */
    LocalDate prossima(LocalDate oggi) {
        if (!ogniAnno) return data;
        LocalDate d = nellAnno(data, oggi.getYear());
        return d.isBefore(oggi) ? nellAnno(data, oggi.getYear() + 1) : d;
    }

    private static LocalDate nellAnno(LocalDate d, int anno) {
        // 29 febbraio negli anni non bisestili: 28
        int giorno = Math.min(d.getDayOfMonth(), java.time.YearMonth.of(anno, d.getMonth()).lengthOfMonth());
        return LocalDate.of(anno, d.getMonth(), giorno);
    }

    /** Giorni che mancano: 0 oggi, 1 domani, negativo se è passato (solo per quelli che non si ripetono). */
    long giorni(LocalDate oggi) { return ChronoUnit.DAYS.between(oggi, prossima(oggi)); }

    boolean passato(LocalDate oggi) { return !ogniAnno && data.isBefore(oggi); }

    /** Quanto del tempo d'attesa è già passato, da 0 a 1 (l'anello intorno all'emoji). */
    float avanzamento(LocalDate oggi) {
        LocalDate fine = prossima(oggi);
        LocalDate inizio;
        if (ogniAnno) inizio = nellAnno(data, fine.getYear() - 1);
        else inizio = creato.isBefore(fine) ? creato : fine.minusDays(30);
        if (ogniAnno && creato.isAfter(inizio) && creato.isBefore(fine)) inizio = creato;
        long tot = ChronoUnit.DAYS.between(inizio, fine), fatti = ChronoUnit.DAYS.between(inizio, oggi);
        if (tot <= 0) return 1f;
        return Math.max(0f, Math.min(1f, fatti / (float) tot));
    }

    /** "oggi", "domani", "dopodomani", "tra 12 giorni", "ieri", "5 giorni fa". */
    static String quando(long g) {
        if (g == 0) return "oggi";
        if (g == 1) return "domani";
        if (g == 2) return "dopodomani";
        if (g == -1) return "ieri";
        if (g < 0) return (-g) + " giorni fa";
        return "tra " + g + " giorni";
    }

    /** Il momento esatto della prossima volta: il giorno all'ora scelta, o a mezzanotte se è "tutto il giorno". */
    java.time.LocalDateTime momento(LocalDate oggi) {
        LocalDate d = prossima(oggi);
        return ora < 0 ? d.atStartOfDay() : d.atTime(ora, minuto);
    }

    /** "18:30", o "" se è tutto il giorno. */
    String orario() { return ora < 0 ? "" : String.format(Locale.ROOT, "%d:%02d", ora, minuto); }

    /**
     * Per la schermata di blocco: "7g"; nelle ultime 24 ore "8h"; nell'ultima ora "45m";
     * il giorno stesso "oggi" (con l'ora: fino a quell'ora si contano ore e minuti).
     */
    String breve(java.time.LocalDateTime adesso) {
        LocalDate oggi = adesso.toLocalDate();
        long g = giorni(oggi);
        if (g < 0) return (-g) + "g fa";
        long minuti = java.time.Duration.between(adesso, momento(oggi)).toMinutes();
        if (g == 0 && (ora < 0 || minuti <= 0)) return "oggi";
        if (minuti < 60) return Math.max(1, minuti) + "m";
        if (minuti < 24 * 60) return (minuti + 59) / 60 + "h";
        return g + "g";
    }

    /** "sabato 3 gennaio" (con l'anno se non è quest'anno o il prossimo entro pochi mesi). */
    static String giorno(LocalDate d, LocalDate oggi) {
        String s = d.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ITALIAN) + " " + d.getDayOfMonth() + " "
                + d.getMonth().getDisplayName(TextStyle.FULL, Locale.ITALIAN);
        if (d.getYear() != oggi.getYear() && ChronoUnit.DAYS.between(oggi, d) > 300) s += " " + d.getYear();
        if (d.getYear() < oggi.getYear()) s += " " + d.getYear();
        return s;
    }

    /** La frase detta dall'assistente: "Londra è tra 12 giorni, sabato 3 gennaio." */
    String frase(LocalDate oggi) {
        long g = giorni(oggi);
        LocalDate d = prossima(oggi);
        String n = nome.isEmpty() ? "Il giorno" : nome;
        String alle = ora < 0 ? "" : " alle " + orario();
        if (g == 0) return n + " è oggi" + alle + "!";
        if (g < 0) return n + " era " + quando(g) + ".";
        return n + " è " + quando(g) + ", " + giorno(d, oggi) + alle + ".";
    }

    // ------------------------------------------------------------------ ordine

    /** Prima i prossimi, poi quelli passati. */
    static void ordina(List<Conto> l, LocalDate oggi) {
        Collections.sort(l, (a, b) -> {
            long ga = a.giorni(oggi), gb = b.giorni(oggi);
            if ((ga < 0) != (gb < 0)) return ga < 0 ? 1 : -1;
            return ga < 0 ? Long.compare(gb, ga) : Long.compare(ga, gb);
        });
    }

    // ------------------------------------------------------------------ salvataggio (testo semplice)

    private static final char CAMPO = '\u001f';

    String riga() {
        return id + CAMPO + emoji.replace(CAMPO, ' ').replace('\n', ' ') + CAMPO + nome.replace(CAMPO, ' ').replace('\n', ' ')
                + CAMPO + data + CAMPO + (ogniAnno ? 1 : 0) + CAMPO + (blocco ? 1 : 0) + CAMPO + creato
                + CAMPO + (ora < 0 ? "" : String.format(Locale.ROOT, "%02d:%02d", ora, minuto));
    }

    static Conto daRiga(String r) {
        try {
            String[] p = r.split(String.valueOf(CAMPO), -1);
            if (p.length < 7) return null;
            Conto c = new Conto(p[0], p[1], p[2], LocalDate.parse(p[3]), p[4].equals("1"), p[5].equals("1"), LocalDate.parse(p[6]));
            if (p.length >= 8 && p[7].matches("\\d{1,2}:\\d{2}")) {
                String[] hm = p[7].split(":");
                c.ora = Integer.parseInt(hm[0]);
                c.minuto = Integer.parseInt(hm[1]);
            }
            return c;
        } catch (Exception e) {
            return null;
        }
    }

    static String testo(List<Conto> l) {
        StringBuilder b = new StringBuilder();
        for (Conto c : l) b.append(c.riga()).append('\n');
        return b.toString();
    }

    static List<Conto> lista(String s) {
        List<Conto> l = new ArrayList<>();
        if (s == null) return l;
        for (String r : s.split("\n")) {
            Conto c = daRiga(r);
            if (c != null) l.add(c);
        }
        return l;
    }

    // ------------------------------------------------------------------ emoji

    private static final String[][] EMOJI = {
            {"compleann", "🎂"}, {"natale", "🎄"}, {"vigilia", "🎄"}, {"capodanno", "🎆"}, {"san silvestro", "🎆"},
            {"befana", "🧦"}, {"epifania", "🧦"}, {"san valentino", "❤️"}, {"anniversari", "❤️"}, {"pasqua", "🐣"},
            {"pasquetta", "🧺"}, {"halloween", "🎃"}, {"carnevale", "🎭"}, {"matrimoni", "💍"}, {"nozze", "💍"},
            {"laurea", "🎓"}, {"esame", "📚"}, {"esami", "📚"}, {"scuola", "🎒"}, {"concerto", "🎵"}, {"festival", "🎵"},
            {"partita", "⚽"}, {"derby", "⚽"}, {"maratona", "🏃"}, {"gara", "🏁"}, {"viaggio", "✈️"}, {"volo", "✈️"},
            {"aereo", "✈️"}, {"partenza", "🧳"}, {"vacanz", "🏖️"}, {"mare", "🏖️"}, {"spiaggia", "🏖️"}, {"montagna", "🏔️"},
            {"sci", "⛷️"}, {"neve", "⛷️"}, {"trasloco", "📦"}, {"casa", "🏠"}, {"festa", "🎉"}, {"cena", "🍽️"},
            {"pizza", "🍕"}, {"cinema", "🎬"}, {"film", "🎬"}, {"teatro", "🎭"}, {"lavoro", "💼"}, {"colloquio", "💼"},
            {"ferie", "🌴"}, {"weekend", "🌴"}, {"bambin", "👶"}, {"nascita", "👶"}, {"cane", "🐶"}, {"gatto", "🐱"},
            {"libro", "📖"}, {"palestra", "💪"}, {"ferragosto", "☀️"}, {"estate", "☀️"}, {"inverno", "❄️"},
            {"primavera", "🌸"}, {"autunno", "🍂"}, {"londra", "🇬🇧"}, {"parigi", "🇫🇷"}, {"new york", "🗽"},
            {"giappone", "🗾"}, {"tokyo", "🗾"}, {"spagna", "🇪🇸"}, {"barcellona", "🇪🇸"}, {"madrid", "🇪🇸"}};

    private static final String[][] PAROLE = {
            {"regal", "🎁"}, {"amore", "❤️"}, {"cuore", "❤️"}, {"gita", "🚗"}, {"macchina", "🚗"}, {"auto", "🚗"}, {"treno", "🚆"},
            {"nave", "🛳️"}, {"crociera", "🛳️"}, {"musica", "🎵"}, {"calcio", "⚽"}, {"tennis", "🎾"}, {"basket", "🏀"},
            {"corsa", "🏃"}, {"mamma", "👩"}, {"papa", "👨"}, {"nonna", "👵"}, {"nonno", "👴"}, {"bimb", "👶"}, {"sole", "☀️"},
            {"luna", "🌙"}, {"stella", "⭐"}, {"fiore", "🌸"}, {"albero", "🎄"}, {"torta", "🎂"}, {"babbo", "🎅"}, {"pupazzo", "⛄"},
            {"fuochi", "🎆"}, {"uovo", "🥚"}, {"zucca", "🎃"}, {"anello", "💍"}, {"sposi", "💒"}, {"chiesa", "⛪"}, {"soldi", "💰"},
            {"stipendio", "💰"}, {"valigia", "🧳"}, {"isola", "🏝️"}, {"campeggio", "🏕️"}, {"sushi", "🍣"}, {"vino", "🍷"},
            {"birra", "🍺"}, {"caffe", "☕"}, {"cavallo", "🐴"}, {"gioco", "🎮"}, {"videogioc", "🎮"}, {"chitarra", "🎸"},
            {"foto", "📷"}, {"bici", "🚲"}, {"moto", "🏍️"}, {"orologio", "⏰"}, {"tempo", "⏳"}, {"clessidra", "⏳"},
            {"razzo", "🚀"}, {"spazio", "🚀"}, {"pianeta", "🪐"}, {"mondo", "🌍"}, {"terra", "🌍"}, {"tramonto", "🌅"},
            {"pioggia", "🌧️"}, {"fuoco", "🔥"}, {"stelle", "✨"}, {"magia", "✨"}, {"coppa", "🏆"}, {"vittoria", "🏆"},
            {"medaglia", "🏅"}, {"ballo", "💃"}, {"discoteca", "🪩"}, {"dentista", "🦷"}, {"dottor", "🩺"}, {"ospedale", "🏥"},
            {"bambola", "🧸"}, {"orsetto", "🧸"}, {"palloncin", "🎈"}, {"party", "🥳"}, {"brindisi", "🥂"}, {"champagne", "🍾"}};

    /** L'emoji di una parola detta o scritta ("natale" → 🎄), o null. */
    static String emojiDi(String parola) {
        String n = Voce.norm(parola);
        if (n.isEmpty()) return null;
        for (String[] e : EMOJI) if ((" " + n).contains(" " + e[0])) return e[1];
        for (String[] e : PAROLE) if ((" " + n).contains(" " + e[0])) return e[1];
        return null;
    }

    /** Un'emoji adatta al nome ("Compleanno di mamma" → 🎂); ⏳ se non c'è niente di meglio. */
    static String emojiPer(String nome) {
        String e = emojiDi(nome == null ? "" : nome);
        return e == null ? "⏳" : e;
    }

    // ------------------------------------------------------------------ feste

    /** Il prossimo giorno di una festa che si conosce ("natale", "ferragosto", "pasqua"…), o null. */
    static LocalDate festa(String nome, LocalDate oggi) {
        String n = Voce.norm(nome).replaceAll("^(la |il |lo |l |a |al |alla |ad |per )+", "").trim();
        int[] md = null;
        switch (n) {
            case "natale": case "natale 2026": md = new int[]{12, 25}; break;
            case "vigilia": case "vigilia di natale": md = new int[]{12, 24}; break;
            case "santo stefano": md = new int[]{12, 26}; break;
            case "capodanno": case "anno nuovo": case "l anno nuovo": case "primo dell anno": md = new int[]{1, 1}; break;
            case "san silvestro": case "ultimo dell anno": md = new int[]{12, 31}; break;
            case "befana": case "epifania": md = new int[]{1, 6}; break;
            case "san valentino": md = new int[]{2, 14}; break;
            case "festa della donna": md = new int[]{3, 8}; break;
            case "festa del papa": case "san giuseppe": md = new int[]{3, 19}; break;
            case "festa della liberazione": case "25 aprile": case "venticinque aprile": md = new int[]{4, 25}; break;
            case "primo maggio": case "festa dei lavoratori": md = new int[]{5, 1}; break;
            case "festa della repubblica": case "2 giugno": case "due giugno": md = new int[]{6, 2}; break;
            case "ferragosto": md = new int[]{8, 15}; break;
            case "halloween": md = new int[]{10, 31}; break;
            case "ognissanti": case "tutti i santi": md = new int[]{11, 1}; break;
            case "immacolata": md = new int[]{12, 8}; break;
            case "estate": md = new int[]{6, 21}; break;
            case "inverno": md = new int[]{12, 21}; break;
            case "primavera": md = new int[]{3, 20}; break;
            case "autunno": md = new int[]{9, 22}; break;
            case "christmas": md = new int[]{12, 25}; break;
            case "new year": case "new years": case "new year s day": md = new int[]{1, 1}; break;
            case "valentine s day": case "valentines day": md = new int[]{2, 14}; break;
            default: break;
        }
        if (md != null) {
            LocalDate d = LocalDate.of(oggi.getYear(), md[0], md[1]);
            return d.isBefore(oggi) ? d.plusYears(1) : d;
        }
        if (n.equals("pasqua") || n.equals("pasquetta") || n.equals("easter") || n.equals("carnevale") || n.equals("martedi grasso")) {
            int add = n.equals("pasquetta") ? 1 : n.equals("carnevale") || n.equals("martedi grasso") ? -47 : 0;
            LocalDate d = pasqua(oggi.getYear()).plusDays(add);
            return d.isBefore(oggi) ? pasqua(oggi.getYear() + 1).plusDays(add) : d;
        }
        return null;
    }

    /** Domenica di Pasqua (calendario gregoriano). */
    static LocalDate pasqua(int y) {
        int a = y % 19, b = y / 100, c = y % 100, d = b / 4, e = b % 4, f = (b + 8) / 25, g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30, i = c / 4, k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int mese = (h + l - 7 * m + 114) / 31, giorno = (h + l - 7 * m + 114) % 31 + 1;
        return LocalDate.of(y, mese, giorno);
    }

    // ------------------------------------------------------------------ date dette a voce

    /** Una data trovata in una frase, e il resto della frase senza la data. */
    static final class Trovata {
        final LocalDate data;
        final String resto;
        final boolean conAnno;
        Trovata(LocalDate data, String resto, boolean conAnno) { this.data = data; this.resto = resto; this.conAnno = conAnno; }
    }

    static final String[] MESI = {"gennaio", "febbraio", "marzo", "aprile", "maggio", "giugno", "luglio", "agosto",
            "settembre", "ottobre", "novembre", "dicembre"};
    static final String[] MONTHS = {"january", "february", "march", "april", "may", "june", "july", "august",
            "september", "october", "november", "december"};
    private static final String[] GIORNI = {"lunedi", "martedi", "mercoledi", "giovedi", "venerdi", "sabato", "domenica"};
    private static final String[] ARTICOLI = {"per il", "entro il", "fino al", "il", "l", "al", "del", "dal", "a", "per", "di", "on", "the", "on the", "for"};

    private static int mese(String w) {
        for (int i = 0; i < 12; i++) if (MESI[i].equals(w) || MONTHS[i].equals(w)) return i + 1;
        return -1;
    }

    private static int giornoDelMese(String w) {
        if (w.equals("primo") || w.equals("first") || w.equals("1st")) return 1;
        w = w.replaceAll("^(\\d{1,2})(st|nd|rd|th)$", "$1");
        int n = Voce.numero(w);
        if (n < 0) n = ordinaleEn(w);
        return n >= 1 && n <= 31 ? n : -1;
    }

    private static final String[] ORD_EN = {"", "first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth",
            "eleventh", "twelfth", "thirteenth", "fourteenth", "fifteenth", "sixteenth", "seventeenth", "eighteenth", "nineteenth", "twentieth"};

    private static int ordinaleEn(String w) {
        for (int i = 1; i < ORD_EN.length; i++) if (ORD_EN[i].equals(w)) return i;
        if (w.equals("thirtieth")) return 30;
        if (w.startsWith("twenty ")) { int r = ordinaleEn(w.substring(7)); return r > 0 && r < 10 ? 20 + r : -1; }
        if (w.startsWith("thirty ")) { int r = ordinaleEn(w.substring(7)); return r == 1 ? 31 : -1; }
        return -1;
    }

    /**
     * Cerca una data nella frase (già normalizzata con {@link Voce#norm}): "3 gennaio", "il tre gennaio 2027",
     * "primo maggio", "january 3", "domani", "dopodomani", "tra 10 giorni", "fra due settimane", "tra un mese",
     * "sabato", "sabato prossimo". Restituisce null se non c'è.
     */
    static Trovata trova(String s, LocalDate oggi) {
        String[] w = s.split(" ");
        // giorno + mese (+ anno), oppure mese + giorno (inglese)
        for (int i = 0; i < w.length; i++) {
            int m = mese(w[i]);
            if (m < 0) continue;
            int da = -1, a = i, g = -1;
            if (i >= 1) {
                if (i >= 2 && (g = giornoDelMese(w[i - 2] + " " + w[i - 1])) > 0 && !w[i - 2].matches("\\d+")) da = i - 2;
                else if ((g = giornoDelMese(w[i - 1])) > 0) da = i - 1;
            }
            if (da < 0 && i + 1 < w.length) {
                int j = i + 1;
                if (w[j].equals("the") && j + 1 < w.length) j++;
                if (j + 1 < w.length && (g = giornoDelMese(w[j] + " " + w[j + 1])) > 0 && !w[j].matches("\\d+")) { da = i; a = j + 1; }
                else if ((g = giornoDelMese(w[j])) > 0) { da = i; a = j; }
            }
            if (da < 0) continue;
            // "the 3rd of january": tolgo "of" e "the"
            if (da == i - 1 || da == i - 2) {
                if (da >= 1 && w[da - 1].equals("the")) da--;
            }
            if (i >= 1 && w[i - 1].equals("of") && da == i - 1) continue;
            int anno = -1;
            int dopo = a + 1;
            if (dopo < w.length && w[dopo].equals("del")) dopo++;
            if (dopo < w.length) {
                int y = Voce.numero(w[dopo]);
                if (y >= 2000 && y <= 2200) { anno = y; a = dopo; }
            }
            try {
                LocalDate d;
                if (anno > 0) d = LocalDate.of(anno, m, g);
                else {
                    d = LocalDate.of(oggi.getYear(), m, Math.min(g, java.time.YearMonth.of(oggi.getYear(), m).lengthOfMonth()));
                    if (d.isBefore(oggi)) d = LocalDate.of(oggi.getYear() + 1, m, Math.min(g, java.time.YearMonth.of(oggi.getYear() + 1, m).lengthOfMonth()));
                }
                return new Trovata(d, togli(w, da, a), anno > 0);
            } catch (Exception ignored) { }
        }
        // "the 3rd of january" non preso sopra
        for (int i = 2; i < w.length; i++) {
            int m = mese(w[i]);
            if (m < 0 || !w[i - 1].equals("of")) continue;
            int g = giornoDelMese(w[i - 2]);
            if (g < 0) continue;
            int da = i - 2;
            if (da >= 1 && w[da - 1].equals("the")) da--;
            LocalDate d = LocalDate.of(oggi.getYear(), m, Math.min(g, java.time.YearMonth.of(oggi.getYear(), m).lengthOfMonth()));
            if (d.isBefore(oggi)) d = d.plusYears(1);
            return new Trovata(d, togli(w, da, i), false);
        }
        // domani, dopodomani
        for (int i = 0; i < w.length; i++) {
            if (w[i].equals("dopodomani")) return new Trovata(oggi.plusDays(2), togli(w, i, i), false);
            if (w[i].equals("domani") || w[i].equals("tomorrow")) return new Trovata(oggi.plusDays(1), togli(w, i, i), false);
        }
        // tra / fra N giorni, settimane, mesi (in N days/weeks/months)
        for (int i = 0; i + 2 < w.length; i++) {
            if (!w[i].equals("tra") && !w[i].equals("fra") && !w[i].equals("in")) continue;
            for (int k = i + 2; k < Math.min(w.length, i + 5); k++) {
                String u = w[k];
                int n = Voce.numero(String.join(" ", java.util.Arrays.copyOfRange(w, i + 1, k)));
                if (n < 0 && (w[i + 1].equals("a") || w[i + 1].equals("an")) && k == i + 2) n = 1;
                if (n <= 0) continue;
                LocalDate d = null;
                if (u.equals("giorni") || u.equals("giorno") || u.equals("days") || u.equals("day")) d = oggi.plusDays(n);
                else if (u.startsWith("settiman") || u.startsWith("week")) d = oggi.plusWeeks(n);
                else if (u.equals("mesi") || u.equals("mese") || u.startsWith("month")) d = oggi.plusMonths(n);
                else if (u.equals("anni") || u.equals("anno") || u.startsWith("year")) d = oggi.plusYears(n);
                if (d != null) return new Trovata(d, togli(w, i, k), false);
            }
        }
        // giorni della settimana: "sabato", "sabato prossimo", "il prossimo sabato"
        for (int i = 0; i < w.length; i++) {
            for (int g = 0; g < 7; g++) {
                if (!w[i].equals(GIORNI[g])) continue;
                DayOfWeek dw = DayOfWeek.of(g + 1);
                LocalDate d = oggi.with(TemporalAdjusters.next(dw));
                int da = i, a = i;
                if (i + 1 < w.length && (w[i + 1].equals("prossimo") || w[i + 1].equals("prossima"))) a = i + 1;
                if (i >= 1 && (w[i - 1].equals("prossimo") || w[i - 1].equals("prossima"))) da = i - 1;
                return new Trovata(d, togli(w, da, a), false);
            }
        }
        return null;
    }

    /** Un'ora trovata in una frase ("alle 7 e 30", "alle sei di sera", "a mezzogiorno", "at 7 pm") e il resto. */
    static final class Orario {
        final int ora, minuto;
        final String resto;
        Orario(int ora, int minuto, String resto) { this.ora = ora; this.minuto = minuto; this.resto = resto; }
    }

    static Orario trovaOra(String s) {
        String[] w = s.trim().split(" +");
        for (int i = 0; i < w.length; i++) {
            String x = w[i];
            boolean it = x.equals("alle") || x.equals("all") || x.equals("alla") || x.equals("ore") || x.equals("a")
                    || (x.equals("le") && i > 0 && w[i - 1].equals("per"));
            boolean en = x.equals("at");
            if (!it && !en) continue;
            int da = i;
            if (x.equals("le")) da = i - 1;
            int inizio = i + 1;
            if (inizio < w.length && w[inizio].equals("ore")) inizio++;
            for (int k = Math.min(w.length, inizio + 6); k > inizio; k--) {
                String pezzo = String.join(" ", java.util.Arrays.copyOfRange(w, inizio, k));
                if (x.equals("a") && !pezzo.equals("mezzogiorno") && !pezzo.equals("mezzanotte")) continue;
                int[] hm = it ? Voce.orario(pezzo) : null;
                if (hm == null) hm = VoceEn.orario(pezzo);
                if (hm == null || hm[0] < 0 || hm[0] > 23 || hm[1] < 0 || hm[1] > 59) continue;
                StringBuilder r = new StringBuilder();
                for (int j = 0; j < da; j++) r.append(w[j]).append(' ');
                for (int j = k; j < w.length; j++) r.append(w[j]).append(' ');
                return new Orario(hm[0], hm[1], r.toString().trim());
            }
        }
        return null;
    }

    /** Le parole da [da] a [a] tolte, e anche l'articolo o la preposizione subito prima ("il", "al", "per il"…). */
    private static String togli(String[] w, int da, int a) {
        StringBuilder prima = new StringBuilder(), dopo = new StringBuilder();
        for (int i = 0; i < da; i++) prima.append(w[i]).append(' ');
        for (int i = a + 1; i < w.length; i++) dopo.append(w[i]).append(' ');
        String p = prima.toString().trim();
        boolean cambia = true;
        while (cambia && !p.isEmpty()) {
            cambia = false;
            for (String art : ARTICOLI) {
                if (p.equals(art)) { p = ""; cambia = true; break; }
                if (p.endsWith(" " + art)) { p = p.substring(0, p.length() - art.length() - 1).trim(); cambia = true; break; }
            }
        }
        return (p + " " + dopo.toString().trim()).trim();
    }

    // ------------------------------------------------------------------ il nome detto a voce

    private static final String[] COLLEGAMENTI = {"per", "a", "ad", "al", "alla", "allo", "ai", "agli", "alle", "all", "di", "del", "della",
            "dello", "dei", "degli", "delle", "dell", "il", "la", "lo", "l", "i", "gli", "le", "un", "una", "uno", "verso", "fino",
            "to", "for", "until", "till", "the", "my"};
    private static final String[] MINUSCOLE = {"di", "a", "da", "in", "con", "su", "per", "tra", "fra", "e", "il", "la", "lo", "i", "gli",
            "le", "del", "della", "dello", "dei", "degli", "delle", "al", "alla", "allo", "ai", "agli", "alle", "of", "the", "to", "and"};

    /** Toglie preposizioni e articoli all'inizio e alla fine: "per il matrimonio di luca il" → "matrimonio di luca". */
    static String pulisciNome(String s) {
        String[] w = s.trim().split(" +");
        int da = 0, a = w.length - 1;
        while (da <= a && contiene(COLLEGAMENTI, w[da])) da++;
        while (a >= da && contiene(COLLEGAMENTI, w[a])) a--;
        StringBuilder b = new StringBuilder();
        for (int i = da; i <= a; i++) b.append(i == da ? "" : " ").append(w[i]);
        return b.toString();
    }

    /** "matrimonio di luca" → "Matrimonio di Luca": maiuscola la prima parola e quelle dopo una preposizione. */
    static String bello(String s) {
        String[] w = s.trim().split(" +");
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < w.length; i++) {
            String x = w[i];
            if (x.isEmpty()) continue;
            boolean su = i == 0 || (contiene(MINUSCOLE, w[i - 1]) && !contiene(MINUSCOLE, x));
            if (su) x = Character.toUpperCase(x.charAt(0)) + x.substring(1);
            b.append(i == 0 ? "" : " ").append(x);
        }
        return b.toString();
    }

    private static boolean contiene(String[] a, String x) {
        for (String s : a) if (s.equals(x)) return true;
        return false;
    }
}
