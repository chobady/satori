package it.chobady.satori;

import static it.chobady.satori.Voce.cut;
import static it.chobady.satori.Voce.cut2;
import static it.chobady.satori.Voce.norm;
import static it.chobady.satori.Voce.startsWithAny;
import static it.chobady.satori.Voce.taglia;

import it.chobady.satori.Voce.Comando;
import it.chobady.satori.Voce.Tipo;

/**
 * Gli stessi comandi, detti in inglese ("call mom", "set a timer for five minutes", "what's the weather tomorrow").
 * Le risposte restano in italiano. Il testo arriva dal modello vocale inglese: minuscolo, numeri spesso in lettere.
 */
final class VoceEn {

    private VoceEn() { }

    private static final String[] POLITE = {"please", "hey satori", "ok satori", "okay satori", "hi satori", "satori",
            "hey", "ok", "okay", "so", "um", "uh", "well", "could you", "can you", "would you", "will you", "i want to",
            "i d like to", "i would like to", "i need to", "i wanna", "let s", "lets", "go ahead and", "just", "quickly",
            "i want you to", "i need you to", "would you mind", "do me a favor and", "excuse me", "listen", "please could you"};

    /** Same as Voce.preparaIt, for English text written by Whisper ("$50", "7:30", "1,000", "1.5"). */
    static String prepara(String f) {
        if (f == null) return "";
        f = f.replaceAll("\\$\\s?(\\d[\\d.,]*)", "$1 dollars").replaceAll("€\\s?(\\d[\\d.,]*)", "$1 euros")
             .replaceAll("£\\s?(\\d[\\d.,]*)", "$1 pounds");
        f = f.replace("$", " dollars ").replace("€", " euros ").replace("£", " pounds ").replace("%", " percent ")
             .replace("°C", " celsius").replace("°F", " fahrenheit").replace("°", " degrees")
             .replace("×", " times ").replace("÷", " divided by ").replace("+", " plus ");
        f = f.replaceAll("\\b(\\d{1,2}):(\\d{2})\\b", "$1 $2");
        f = f.replaceAll("(\\d),(\\d{3})(?!\\d)", "$1$2");
        f = f.replaceAll("(\\d)\\.(\\d)", "$1 point $2");
        return f;
    }

    static Comando capisci(String frase) {
        frase = prepara(frase);
        String s = norm(frase).replace(" o clock", "").replace(" oclock", "");
        boolean changed = true;
        while (changed) {
            changed = false;
            for (String p : POLITE) {
                String r = cut(s, p);
                if (r != null) { s = r; changed = true; }
            }
            for (String p : new String[]{" thanks a lot", " thank you", " right now", " please", " thanks", " for me", " quickly",
                    " asap", " now"}) {
                if (s.endsWith(p)) { s = s.substring(0, s.length() - p.length()).trim(); changed = true; }
            }
        }
        if (s.isEmpty()) return new Comando(norm(frase).isEmpty() ? Tipo.BOH : Tipo.SALUTO, frase);
        Comando c;
        if ((c = cortesie(s, frase)) != null) return c;
        if ((c = VoceApp.en(s, frase)) != null) return c;
        if ((c = conto(s, frase)) != null) return c;
        if ((c = ricorda(s, frase)) != null) return c;
        if ((c = nota(s, frase)) != null) return c;
        if ((c = ferma(s, frase)) != null) return c;
        if ((c = extra(s, frase)) != null) return c;
        if ((c = converti(s, frase)) != null) return c;
        if ((c = calcolo(s, frase)) != null) return c;
        if ((c = domanda(s, frase)) != null) return c;
        if ((c = wiki(s, frase)) != null) return c;
        if ((c = musica(s, frase)) != null) return c;
        if ((c = sveglia(s, frase)) != null) return c;
        if ((c = timer(s, frase)) != null) return c;
        if ((c = messaggio(s, frase)) != null) return c;
        if ((c = chiama(s, frase)) != null) return c;
        if ((c = apri(s, frase)) != null) return c;
        return new Comando(Tipo.BOH, frase);
    }

    // --- countdowns to a day: "countdown to London on January 3", "how many days until Christmas" ---
    private static Comando conto(String s, String frase) {
        java.time.LocalDate oggi = Voce.oggiPerProve != null ? Voce.oggiPerProve : java.time.LocalDate.now();
        if (s.matches("(what|which) countdowns (do i have|are there)|(list|read|show) (me )?my countdowns|my countdowns|how long is left")) {
            Comando c = new Comando(Tipo.CONTO_QUANTO, frase);
            c.testo = "";
            return c;
        }
        java.util.regex.Matcher t = java.util.regex.Pattern.compile("^(delete|remove|cancel|clear) (the |my )?countdown (for|to|of|until) (.+)$").matcher(s);
        if (t.find()) {
            String nome = Conto.pulisciNome(t.group(4));
            if (!nome.isEmpty() && !nome.matches("(the )?(timer|pasta).*")) {
                Comando c = new Comando(Tipo.CONTO_TOGLI, frase);
                c.testo = nome;
                return c;
            }
        }
        java.util.regex.Matcher q = java.util.regex.Pattern.compile("^(?:how long|how many days|how many weeks|how much time) (?:is it |is left |are left |left |do i have |to go )?(?:until|till|til|before|to) (.+?)(?: is| comes)?$").matcher(s);
        if (q.find()) {
            String chi = q.group(1);
            if (chi.matches("(the )?(timer|alarm|pomodoro).*")) return null;
            Comando c = new Comando(Tipo.CONTO_QUANTO, frase);
            Conto.Trovata d = Conto.trova(chi, oggi);
            if (d != null && Conto.pulisciNome(d.resto).isEmpty()) c.data = d.data.toString();
            c.testo = Conto.pulisciNome(chi);
            return c;
        }
        String r = cut(s, "start a countdown to", "start a countdown for", "add a countdown to", "add a countdown for", "create a countdown to",
                "create a countdown for", "make a countdown to", "make a countdown for", "set a countdown to", "set a countdown for",
                "new countdown to", "new countdown for", "countdown to", "countdown for", "count down to", "count the days until",
                "count the days to");
        if (r == null) return null;
        boolean ogniAnno = false;
        for (String x : new String[]{" every year", " each year", " yearly"}) {
            if (r.endsWith(x)) { r = r.substring(0, r.length() - x.length()).trim(); ogniAnno = true; }
        }
        Conto.Orario oraDetta = Conto.trovaOra(r);
        if (oraDetta != null) r = oraDetta.resto;
        java.time.LocalDate quando;
        String nome;
        Conto.Trovata d = Conto.trova(r, oggi);
        if (d != null) { quando = d.data; nome = Conto.pulisciNome(d.resto); }
        else {
            nome = Conto.pulisciNome(r);
            quando = nome.isEmpty() ? null : Conto.festa(nome, oggi);
            if (quando != null) ogniAnno = true;
        }
        if (quando == null || nome.matches(".*\\b(minutes|minute|seconds|hours|hour)\\b.*")) return null;
        if ((" " + nome + " ").contains(" birthday ") || (" " + nome + " ").contains(" anniversary ")) ogniAnno = true;
        Comando c = new Comando(Tipo.CONTO, frase);
        c.testo = Conto.bello(nome);
        c.data = quando.toString();
        c.ogniAnno = ogniAnno;
        if (oraDetta != null) { c.ora = oraDetta.ora; c.minuti = oraDetta.minuto; }
        return c;
    }

    private static Comando cortesie(String s, String frase) {
        String[] morning = {"good morning", "morning", "brief me", "briefing", "my briefing", "daily briefing", "morning briefing",
                "what s my day like", "what does my day look like", "catch me up", "give me a summary", "summary", "what s new today"};
        String[] night = {"good night", "goodnight", "night", "night night", "i m going to bed", "going to bed", "i m going to sleep",
                "time for bed", "evening briefing", "bedtime"};
        for (String x : morning) if (s.equals(x)) { Comando c = new Comando(Tipo.BRIEFING, frase); c.giorno = 0; return c; }
        for (String x : night) if (s.equals(x)) { Comando c = new Comando(Tipo.BRIEFING, frase); c.giorno = 1; return c; }
        String[] hi = {"hello", "hi", "good evening", "how are you", "what s up", "are you there",
                "can you hear me", "who are you", "what s your name", "what is your name"};
        String[] thx = {"thanks", "thank you", "thank you very much", "thanks a lot", "great", "perfect", "awesome", "good job",
                "nice", "cool", "great thanks", "perfect thanks"};
        for (String x : thx) if (s.equals(x)) return new Comando(Tipo.GRAZIE, frase);
        for (String x : hi) if (s.equals(x)) return new Comando(Tipo.SALUTO, frase);
        return null;
    }

    // ------------------------------------------------------------------ calls and messages

    private static Comando chiama(String s, String frase) {
        String r = cut(s, "call", "phone", "ring", "dial", "give a call to", "make a call to", "place a call to", "start a call with",
                "video call", "facetime", "get me", "i need to talk to", "connect me to", "call up", "i want to talk to",
                "put me through to", "contact");
        if (r == null && s.startsWith("get ") && s.endsWith(" on the phone")) r = s.substring(4, s.length() - 13).trim();
        if (r == null) {
            String g = cut(s, "give");
            if (g != null && g.endsWith(" a call")) r = g.substring(0, g.length() - 7).trim();
            else if (g != null && g.endsWith(" a ring")) r = g.substring(0, g.length() - 7).trim();
            else return null;
        }
        r = cut2(r, "to", "the number", "number", "my");
        r = taglia(r, " on mobile", " on her mobile", " on his mobile", " on the mobile", " on cell", " at home", " on speaker", " on whatsapp", " back");
        if (r.isEmpty()) return null;
        Comando c = new Comando(Tipo.CHIAMA, frase);
        String n = Voce.cifre(r, VoceEn::numero);
        if (n != null && n.replace("+", "").length() >= 3) c.numero = n;
        else c.chi = r.equals("mom") || r.equals("mum") || r.equals("mommy") ? "mamma" : r.equals("dad") || r.equals("daddy") ? "papa" : r;
        return c;
    }

    private static final String[] SEP = {" saying that ", " saying ", " that says ", " which says ", " to say that ",
            " to say ", " telling him that ", " telling her that ", " telling them that ", " that ", " and say ", " and tell him ",
            " and tell her ", " with the text ", " with text ", " message "};

    private static Comando messaggio(String s, String frase) {
        String canale = null;
        String r = null;
        String[][] forme = {
                {"send a whatsapp message to", Voce.WA}, {"send a whatsapp to", Voce.WA}, {"whatsapp message to", Voce.WA},
                {"whatsapp", Voce.WA}, {"send an sms to", Voce.SMS}, {"send a sms to", Voce.SMS}, {"sms", Voce.SMS},
                {"send a text message to", Voce.SMS}, {"send a text to", null}, {"send a message to", null},
                {"write a message to", null}, {"write to", null}, {"message", null}, {"text", null}, {"tell", null},
                {"let", null}, {"reply to", null}, {"send", null}};
        for (String[] f : forme) {
            String x = cut(s, f[0]);
            if (x != null) { r = x; canale = f[1]; break; }
        }
        if (r == null) return null;
        if (s.startsWith("let ")) { // "let marco know that ..."
            int k = r.indexOf(" know");
            if (k < 0) return null;
            r = (r.substring(0, k) + " " + r.substring(k + 5)).trim();
        }
        for (String[] k : new String[][]{{" on whatsapp", Voce.WA}, {" via whatsapp", Voce.WA}, {" by whatsapp", Voce.WA},
                {" by sms", Voce.SMS}, {" via sms", Voce.SMS}, {" by text", Voce.SMS}}) {
            String p = " " + r + " ";
            int i = p.indexOf(k[0] + " ");
            if (i >= 0) { r = (p.substring(0, i) + " " + p.substring(i + k[0].length())).replaceAll("\\s+", " ").trim(); canale = k[1]; }
        }
        r = cut2(r, "to");
        if (r.isEmpty()) return null;
        Comando c = new Comando(Tipo.MESSAGGIO, frase);
        c.canale = canale;
        String p = " " + r + " ";
        for (String sep : SEP) {
            int i = p.indexOf(sep);
            if (i > 0) {
                String chi = p.substring(0, i).trim(), testo = p.substring(i + sep.length()).trim();
                if (!chi.isEmpty() && !testo.isEmpty() && chi.split(" ").length <= 3) { c.chi = chi; c.testo = testo; return c; }
            }
        }
        c.resto = r;
        return c;
    }

    // ------------------------------------------------------------------ apps

    private static Comando apri(String s, String frase) {
        String r = cut(s, "open up", "open", "launch", "start", "run", "go to", "show me", "switch to", "bring up", "pull up", "take me to");
        if (r == null) return null;
        r = cut2(r, "the app", "the", "app", "my");
        r = taglia(r, " app", " application");
        if (r.isEmpty()) return null;
        Comando c = new Comando(Tipo.APRI, frase);
        c.chi = r;
        return c;
    }

    // ------------------------------------------------------------------ music

    private static Comando musica(String s, String frase) {
        String[] pause = {"pause", "stop", "stop the music", "stop music", "pause the music", "pause music", "stop playing",
                "pause it", "stop it", "hold on", "be quiet", "quiet", "silence", "shut up", "mute", "turn off the music",
                "turn the music off", "music off", "enough", "pause the song", "stop the song", "stop playback", "pause playback",
                "hold the music", "hold it", "stop playing music", "pause for a second"};
        String[] play = {"play", "resume", "continue", "play music", "play some music", "resume music", "resume the music",
                "resume playback", "continue playing", "keep playing", "unpause", "start the music", "start music",
                "turn on the music", "turn the music on", "music on", "music", "play the music", "put on some music",
                "play something", "resume playing", "go on", "carry on", "play it", "continue the music", "continue playback",
                "put some music on", "put music on", "put on music", "start playing", "play some tunes", "music please"};
        String[] next = {"next", "next song", "next track", "skip", "skip this", "skip song", "skip this song", "skip track",
                "skip it", "play the next song", "play next", "next one", "change song", "change the song", "another song",
                "i don t like this song", "forward", "go forward", "play the next one", "skip this track", "next one please",
                "skip to the next song", "skip ahead"};
        String[] prev = {"previous", "previous song", "previous track", "go back", "back", "last song", "play the previous song",
                "play previous", "play that again", "replay", "restart the song", "start over", "the one before", "rewind",
                "go back a song", "go back one song", "play the last song again", "back one", "previous one"};
        String[] up = {"volume up", "louder", "turn it up", "turn up the volume", "turn the volume up", "raise the volume",
                "increase the volume", "increase volume", "more volume", "i can t hear", "make it louder", "pump it up", "crank it up"};
        String[] down = {"volume down", "quieter", "softer", "turn it down", "turn down the volume", "turn the volume down",
                "lower the volume", "decrease the volume", "decrease volume", "less volume", "too loud", "it s too loud",
                "make it quieter", "lower it"};
        if (in(s, pause)) return new Comando(Tipo.PAUSA, frase);
        if (in(s, play)) return new Comando(Tipo.PLAY, frase);
        if (in(s, next)) return new Comando(Tipo.AVANTI, frase);
        if (in(s, prev)) return new Comando(Tipo.INDIETRO, frase);
        if (in(s, up)) return new Comando(Tipo.VOLUME_SU, frase);
        if (in(s, down)) return new Comando(Tipo.VOLUME_GIU, frase);
        return null;
    }

    private static boolean in(String s, String[] l) {
        String x = taglia(s, " please", " the music", " music", " the song", " song");
        for (String w : l) if (s.equals(w) || x.equals(w)) return true;
        return false;
    }

    // ------------------------------------------------------------------ timer and alarm

    private static Comando timer(String s, String frase) {
        String r = cut(s, "set a timer for", "set a timer of", "set timer for", "set the timer for", "set a timer",
                "start a timer for", "start a timer", "timer for", "timer", "a timer for", "countdown", "count down from",
                "start a countdown for", "remind me in", "tell me when", "let me know in", "wake me up in", "wake me in",
                "alarm in", "set an alarm in", "alert me in", "ping me in", "notify me in", "a timer of", "beep in", "ring in");
        if (r == null) {
            // "a five minute timer", "start a ten minute timer"
            String t = cut2(cut2(s, "start", "set", "make", "create"), "a", "an");
            if (t.endsWith(" timer")) r = t.substring(0, t.length() - 6).replace(" minutes", " minute").replace(" seconds", " second")
                    .replace(" hours", " hour").replace(" minute", " minutes").replace(" second", " seconds").replace(" hour", " hours").trim();
        }
        if (r == null) return null;
        r = taglia(cut2(r, "for", "of", "in"), " from now", " passed", " have passed", " pass");
        int sec = durata(r, false);
        if (sec <= 0) return null;
        Comando c = new Comando(Tipo.TIMER, frase);
        c.secondi = sec;
        return c;
    }

    private static Comando sveglia(String s, String frase) {
        String r = cut(s, "set an alarm for", "set an alarm at", "set alarm for", "set the alarm for", "set an alarm",
                "set my alarm for", "set alarm", "alarm for", "alarm at", "wake me up at", "wake me at", "wake me up tomorrow at",
                "wake me up", "alarm", "i need to wake up at", "i want to wake up at", "i have to get up at", "get me up at",
                "create an alarm for", "create an alarm at", "add an alarm for", "add an alarm at", "make an alarm for", "new alarm for",
                "new alarm at", "put an alarm at", "put an alarm for");
        if (r == null) return null;
        if (startsWithAny(r, "in")) return null;
        String prima;
        do {
            prima = r;
            r = cut2(r, "tomorrow morning", "tomorrow", "for", "at", "to", "the");
            r = taglia(r, " tomorrow morning", " tomorrow", " in the morning");
        } while (!r.equals(prima));
        int[] hm = orario(r);
        if (hm == null) return null;
        Comando c = new Comando(Tipo.SVEGLIA, frase);
        c.ora = hm[0];
        c.minuti = hm[1];
        return c;
    }

    /** "seven thirty", "7 30", "six a m", "half past seven", "quarter to eight", "noon", "seven in the evening". */
    static int[] orario(String s) {
        s = " " + s.replace(" a m ", " am ").replace(" p m ", " pm ") + " ";
        boolean pm = false, am = false;
        String[][] marks = {{" pm ", "p"}, {" p m ", "p"}, {" in the evening ", "p"}, {" in the afternoon ", "p"}, {" tonight ", "p"},
                {" this evening ", "p"}, {" at night ", "p"}, {" am ", "a"}, {" a m ", "a"}, {" in the morning ", "a"},
                {" this morning ", "a"}, {" tomorrow morning ", "a"}};
        for (String[] m : marks) if (s.contains(m[0])) { s = s.replace(m[0], " "); if (m[1].equals("p")) pm = true; else am = true; }
        s = s.trim();
        if (s.endsWith(" am")) { s = s.substring(0, s.length() - 3); am = true; }
        if (s.endsWith(" pm")) { s = s.substring(0, s.length() - 3); pm = true; }
        if (s.matches("\\d{1,2}(am|pm)")) { if (s.endsWith("pm")) pm = true; else am = true; s = s.substring(0, s.length() - 2); }
        s = s.trim();
        int ora, min = 0;
        if (s.equals("noon") || s.equals("midday")) return new int[]{12, 0};
        if (s.equals("midnight")) return new int[]{0, 0};
        String[] w = s.split(" ");
        int past = indexOf(w, "past"), to = indexOf(w, "to");
        if (to < 0) to = indexOf(w, "till");
        if (past > 0 || to > 0) {
            int k = past > 0 ? past : to;
            String m = join(w, 0, k);
            int mm = m.equals("half") ? 30 : m.equals("quarter") || m.equals("a quarter") ? 15 : numero(taglia(m, " minutes", " minute"));
            ora = numero(join(w, k + 1, w.length));
            if (mm < 0 || mm >= 60 || ora < 0 || ora > 12) return null;
            if (past > 0) min = mm; else { ora = ora - 1; if (ora < 0) ora = 23; min = 60 - mm; }
        } else {
            ora = numero(w[0]);
            if (ora < 0 || ora > 24) return null;
            if (w.length > 1) {
                String rest = join(w, 1, w.length);
                if (rest.startsWith("oh ") || rest.startsWith("o ")) rest = rest.substring(rest.indexOf(' ') + 1); // "seven oh five"
                min = numero(rest);
                if (min < 0 || min >= 60) return null;
            }
        }
        if (pm && ora < 12) ora += 12;
        if (am && ora == 12) ora = 0;
        if (ora == 24) ora = 0;
        return new int[]{ora, min};
    }

    static int durata(String s, boolean esatta) {
        s = " " + s + " ";
        s = s.replace(" half an hour ", " 30 minutes ").replace(" half hour ", " 30 minutes ")
             .replace(" a quarter of an hour ", " 15 minutes ").replace(" quarter of an hour ", " 15 minutes ")
             .replace(" quarter hour ", " 15 minutes ").replace(" an hour and a half ", " 90 minutes ")
             .replace(" a minute and a half ", " 90 seconds ").replace(" one and a half hours ", " 90 minutes ")
             .replace(" a couple of minutes ", " 2 minutes ").replace(" a couple minutes ", " 2 minutes ")
             .replace(" a few minutes ", " 3 minutes ").replace("-", " ");
        String[] w = s.trim().split(" ");
        int tot = 0;
        StringBuilder num = new StringBuilder();
        for (String x : w) {
            int u = unit(x);
            if (u > 0) {
                int n = num.length() == 0 ? 1 : numero(num.toString().trim());
                if (n < 0) return -1;
                tot += n * u;
                num.setLength(0);
            } else if (x.equals("and") || x.isEmpty()) {
                // separator
            } else if (numero(x) >= 0 || x.equals("a") || x.equals("an")) {
                num.append(x).append(' ');
            } else if (num.length() > 0 || esatta) {
                return -1;
            }
        }
        if (esatta && num.length() > 0) return -1;
        if (num.length() > 0 && tot == 0) { int n = numero(num.toString().trim()); if (n > 0) tot = n * 60; }
        return tot;
    }

    private static int unit(String w) {
        switch (w) {
            case "second": case "seconds": case "sec": case "secs": return 1;
            case "minute": case "minutes": case "min": case "mins": return 60;
            case "hour": case "hours": case "hr": case "hrs": return 3600;
            default: return 0;
        }
    }

    // ------------------------------------------------------------------ reminders, stop, extras, math, questions

    private static Comando ricorda(String s, String frase) {
        String r = cut(s, "remind me to", "remind me about", "remind me that", "remind me", "set a reminder to", "set a reminder for",
                "set a reminder", "create a reminder to", "reminder to", "don t let me forget to", "make sure i remember to");
        if (r == null) return null;
        Comando c = new Comando(Tipo.RICORDA, frase);
        String[] p = r.split(" ");
        for (int i = 0; i < p.length; i++) {
            if (!p[i].equals("in")) continue;
            for (int j = p.length; j > i + 1; j--) {
                int sec = durata(join(p, i + 1, j), true);
                if (sec > 0) {
                    c.secondi = sec;
                    c.testo = cut2((join(p, 0, i) + " " + join(p, j, p.length)).trim(), "to", "that", "about");
                    return c.testo.isEmpty() ? null : c; // senza testo è un timer
                }
            }
        }
        boolean conOrario = false;
        for (int i = 0; i < p.length; i++) {
            if (!p[i].equals("at") && !p[i].equals("for")) continue;
            for (int j = p.length; j > i + 1; j--) {
                int[] hm = orario(join(p, i + 1, j));
                if (hm != null) {
                    c.ora = hm[0];
                    c.minuti = hm[1];
                    String t = (join(p, 0, i) + " " + join(p, j, p.length)).trim();
                    c.testo = cut2(taglia(t, " tomorrow", " tonight", " today"), "to", "that", "about", "tomorrow");
                    return c;
                }
            }
        }
        // "remind me to buy milk" without a time: a thought for Opifex
        if (!r.isEmpty()) {
            Comando n = new Comando(Tipo.NOTA, frase);
            n.testo = r;
            return n;
        }
        return null;
    }

    private static Comando nota(String s, String frase) {
        String r = cut(s, "take a note that", "take a note", "take note that", "take note", "make a note that", "make a note",
                "note that", "note down", "note", "write down", "jot down", "add a note", "new note", "save a note", "send to opifex",
                "add to opifex", "save to opifex", "opifex", "i have an idea", "idea", "remember that");
        if (r == null) {
            String x = " " + s + " ";
            if (startsWithAny(s, "add", "put") && (x.contains(" list ") || x.contains(" opifex ") || x.contains(" to do ")
                    || x.contains(" shopping "))) r = s;
            else return null;
        }
        r = cut2(r, "that", "to opifex", "about");
        r = taglia(r, " to opifex", " in opifex");
        if (r.isEmpty()) return null;
        Comando c = new Comando(Tipo.NOTA, frase);
        c.testo = r;
        return c;
    }

    private static Comando converti(String s, String frase) {
        Comando c = new Comando(Tipo.CONVERTI, frase);
        return Conversioni.capisci(s, true, c) ? c : null;
    }

    private static Comando wiki(String s, String frase) {
        String r = cut(s, "who is", "who was", "who are", "who were", "who s", "what is a", "what is an", "what is the", "what is",
                "what s a", "what s an", "what s the", "what s", "what are", "what were", "tell me about", "tell me something about",
                "search wikipedia for", "wikipedia", "look up", "what does", "define", "explain", "when was", "where was",
                "who invented", "who discovered", "who wrote", "who painted", "who founded", "what s the capital of",
                "what is the capital of", "capital of");
        if (r == null) return null;
        r = taglia(r, " mean", " born", " died", " founded", " invented");
        r = cut2(r, "the", "a", "an");
        if (r.isEmpty() || r.equals("this") || r.equals("that") || r.equals("it") || r.equals("you")) return null;
        Comando c = new Comando(Tipo.WIKI, frase);
        c.testo = r;
        return c;
    }

    private static Comando ferma(String s, String frase) {
        if (!startsWithAny(s, "stop", "cancel", "turn off", "dismiss", "delete", "remove", "kill", "end", "clear", "disable")) return null;
        String x = " " + s + " ";
        if (x.contains(" timer ") || x.contains(" countdown ")) return new Comando(Tipo.FERMA_TIMER, frase);
        if (x.contains(" alarm ") || x.contains(" alarms ")) return new Comando(Tipo.FERMA_SVEGLIA, frase);
        return null;
    }

    private static Comando extra(String s, String frase) {
        String x = " " + s + " ";
        int on = x.contains(" on ") || startsWithAny(s, "enable", "activate", "start") ? 1
                : x.contains(" off ") || startsWithAny(s, "disable", "deactivate", "stop") ? 0 : -1;
        if (x.contains(" flashlight ") || x.contains(" torch ") || x.contains(" flash light ")
                || s.matches("(turn|switch) (on|off) the light") || s.matches("(turn|switch) the light (on|off)") || s.equals("lights on")
                || s.equals("lights off") || s.equals("light")) {
            Comando c = new Comando(Tipo.TORCIA, frase);
            c.acceso = on;
            return c;
        }
        if (x.contains(" do not disturb ") || x.contains(" dnd ") || x.contains(" silent mode ") || x.contains(" sleep mode ")
                || x.contains(" focus mode ") || s.equals("silence my phone") || s.equals("go silent") || s.equals("silent")) {
            Comando c = new Comando(Tipo.NON_DISTURBARE, frase);
            c.acceso = s.equals("silence my phone") || s.equals("go silent") ? 1 : on;
            return c;
        }
        if (x.contains(" battery ") || s.equals("how much charge do i have") || s.equals("am i charging") || x.contains(" charge left ")
                || s.matches("how much charge (is left|do i have left|remains)")) {
            return new Comando(Tipo.BATTERIA, frase);
        }
        if (s.matches("(read|read me|tell me|show me|check)( my| the)? (messages|notifications|new messages|texts|whatsapp|whatsapp messages|latest messages)")
                || s.matches("(do i have|are there|any) (new |any |unread )?(messages|notifications|texts)")
                || s.matches("who (texted|messaged|wrote to|called) me") || s.equals("what did i miss") || s.equals("any news")) {
            return new Comando(Tipo.LEGGI_MESSAGGI, frase);
        }
        if (s.matches("(flip|toss) a coin") || s.equals("heads or tails") || s.equals("coin flip") || s.equals("flip a coin")) return new Comando(Tipo.MONETA, frase);
        if (s.matches("(roll|throw) (a |the )?(die|dice)") || s.equals("dice")) return new Comando(Tipo.DADO, frase);
        String rnd = cut(s, "pick a random number", "give me a random number", "random number", "pick a number", "choose a number");
        if (rnd != null) {
            Comando c = new Comando(Tipo.CASUALE, frase);
            String[] w = cut2(rnd, "between", "from").split(" and | to ");
            if (w.length == 2 && numero(w[0]) >= 0 && numero(w[1]) > numero(w[0])) { c.da = numero(w[0]); c.a = numero(w[1]); }
            return c;
        }
        String dest = cut(s, "navigate to", "navigate", "take me to", "directions to", "get directions to", "give me directions to",
                "how do i get to", "how do i get", "drive to", "let s go to", "take me", "go home", "show me the way to", "route to", "where is",
                "find on the map", "show on the map", "map of");
        if (dest != null && !dest.isEmpty()) {
            Comando c = new Comando(Tipo.NAVIGA, frase);
            c.testo = cut2(dest, "the");
            return c;
        }
        if (s.matches("(take|snap|shoot) (a |me a )?(picture|photo|selfie|pic)") || s.matches("(open|start|launch) (the )?camera")
                || s.equals("camera") || s.equals("selfie") || s.equals("cheese")) return new Comando(Tipo.FOTO, frase);
        if (x.contains(" pomodoro ") || x.contains(" focus timer ") || s.matches("((i need to|i want to|let me) )?(focus|study|concentrate)")) {
            return new Comando(Tipo.POMODORO, frase);
        }
        return null;
    }

    private static Comando calcolo(String s, String frase) {
        java.util.regex.Matcher pc = java.util.regex.Pattern.compile("^((what|how much) (is|s) |what s )?(.+?) percent of (.+)$").matcher(s);
        if (pc.matches()) {
            double a = Conversioni.leggi(pc.group(4), true), b = Conversioni.leggi(pc.group(5), true);
            if (!Double.isNaN(a) && !Double.isNaN(b)) {
                Comando c = new Comando(Tipo.CALCOLO, frase);
                c.risultato = a * b / 100.0;
                return c;
            }
        }
        String r = cut(s, "what is", "what s", "how much is", "calculate", "compute", "work out", "solve");
        if (r == null) r = s;
        r = (" " + r + " ").replace(" multiplied by ", " * ").replace(" times ", " * ").replace(" divided by ", " / ")
                .replace(" over ", " / ").replace(" plus ", " + ").replace(" minus ", " - ").replace(" x ", " * ").trim();
        if (!r.matches(".*[+*/-].*")) return null;
        double v = Voce.valuta(r, VoceEn::numero);
        if (Double.isNaN(v)) return null;
        Comando c = new Comando(Tipo.CALCOLO, frase);
        c.risultato = v;
        return c;
    }

    private static Comando domanda(String s, String frase) {
        String x = " " + s + " ";
        int day = x.contains(" tomorrow ") ? 1 : x.contains(" day after tomorrow ") ? 2 : 0;
        Tipo t = null;
        if (s.matches("(what|what s|what is) (the )?time( is it)?( now)?") || s.equals("what time is it") || s.equals("time")
                || s.equals("tell me the time") || s.equals("do you have the time") || s.equals("what time is it now")
                || s.matches("(the )?current time") || s.matches("(do you know|can you tell me|could you tell me) (the time|what time it is)")
                || s.equals("time please") || s.equals("is it late")) t = Tipo.ORA;
        else if (s.matches("(what|what s|what is) (the |today s )?(date|day)( is it)?( today)?") || s.equals("what day is it")
                || s.equals("what s today") || s.equals("what is today") || s.equals("what s the date today")
                || s.matches("(what|which) day is (it )?today") || s.matches("which day is it( today)?") || s.matches("what month is it")
                || s.matches("(today s )?date") || s.matches("what year is it")) t = Tipo.DATA;
        else if (x.contains(" weather ") || x.contains(" rain ") || x.contains(" raining ") || x.contains(" forecast ")
                || x.contains(" temperature ") || x.contains(" umbrella ") || x.contains(" cold outside ") || x.contains(" hot outside ")
                || x.contains(" sunny ") || x.contains(" snow ")) t = Tipo.METEO;
        else if (x.contains(" calendar ") || x.contains(" agenda ") || x.contains(" appointments ") || x.contains(" appointment ")
                || x.contains(" schedule ") || x.contains(" meetings ") || x.contains(" plans ")
                || s.matches("what do i have( on| to do)?( today| tomorrow)?") || s.matches("what s (on |up )?(today|tomorrow)")
                || x.contains(" events ") || x.contains(" next event ")) t = Tipo.IMPEGNI;
        if (t == null) return null;
        Comando c = new Comando(t, frase);
        c.giorno = day;
        return c;
    }

    // ------------------------------------------------------------------ numbers

    private static final String[] ONES = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
            "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"};
    private static final String[] TENS = {"", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"};

    /** "twenty five", "a hundred and ten", "3", "two thousand" → numero; -1 se non lo è. */
    static int numero(String s) {
        s = s.replace("-", " ").trim();
        if (s.isEmpty()) return -1;
        if (s.matches("\\d{1,6}")) return Integer.parseInt(s);
        if (s.equals("a") || s.equals("an") || s.equals("one")) return 1;
        if (s.equals("oh") || s.equals("o")) return 0;
        if (s.equals("a couple") || s.equals("couple")) return 2;
        int tot = 0, cur = 0;
        boolean any = false;
        for (String w : s.split(" ")) {
            if (w.equals("and")) continue;
            int v = -1;
            for (int i = 0; i < ONES.length; i++) if (ONES[i].equals(w)) v = i;
            for (int i = 2; i < TENS.length; i++) if (TENS[i].equals(w)) v = i * 10;
            if (w.equals("a") && !any) v = 1;
            if (w.matches("\\d{1,6}")) v = Integer.parseInt(w);
            if (w.equals("hundred")) { cur = (cur == 0 ? 1 : cur) * 100; any = true; continue; }
            if (w.equals("thousand")) { tot += (cur == 0 ? 1 : cur) * 1000; cur = 0; any = true; continue; }
            if (v < 0) return -1;
            cur += v;
            any = true;
        }
        return any ? tot + cur : -1;
    }

    private static int indexOf(String[] w, String x) { for (int i = 0; i < w.length; i++) if (w[i].equals(x)) return i; return -1; }

    private static String join(String[] w, int from, int to) {
        StringBuilder b = new StringBuilder();
        for (int i = Math.max(0, from); i < Math.min(w.length, to); i++) { if (b.length() > 0) b.append(' '); b.append(w[i]); }
        return b.toString();
    }
}
