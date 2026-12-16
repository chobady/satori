package it.chobady.satori;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Più di mille frasi (italiano e inglese) generate da modelli: ognuna deve finire nel comando giusto.
 * Se una non passa, il messaggio dice quale.
 */
public class VoceFrasiTest {

    private final List<String> errori = new ArrayList<>();
    private int provate;

    private void it(Voce.Tipo atteso, String... frasi) {
        for (String f : frasi) {
            provate++;
            Voce.Comando c = Voce.capisci(f);
            if (c.tipo != atteso) errori.add("IT «" + f + "» → " + c.tipo + " (atteso " + atteso + ")");
        }
    }

    private void en(Voce.Tipo atteso, String... frasi) {
        for (String f : frasi) {
            provate++;
            Voce.Comando c = VoceEn.capisci(f);
            if (c.tipo != atteso) errori.add("EN «" + f + "» → " + c.tipo + " (atteso " + atteso + ")");
        }
    }

    private static String[] combina(String[] a, String[] b) {
        List<String> out = new ArrayList<>();
        for (String x : a) for (String y : b) out.add((x + " " + y).trim());
        return out.toArray(new String[0]);
    }

    private static final String[] NOMI = {"mamma", "papà", "Marco", "Giulia Rossi", "Luca", "nonna", "Francesca", "Andrea Bianchi"};
    private static final String[] TESTI_IT = {"arrivo tra dieci minuti", "sono in ritardo", "ci vediamo alle otto", "ti chiamo dopo", "compra il pane"};
    private static final String[] AVVII_IT = {"", "per favore", "ehi satori", "puoi", "potresti"};

    @Test public void milleFrasi() {
        Voce.Tipo T = null;

        // ---------------- ITALIANO ----------------
        String[] chiama = {"chiama", "telefona a", "fai una telefonata a", "fai una chiamata a", "chiamami", "componi il numero di",
                "fammi parlare con", "richiama", "avvia una chiamata con", "fai uno squillo a"};
        for (String av : AVVII_IT) for (String v : chiama) for (String n : NOMI) it(Voce.Tipo.CHIAMA, (av + " " + v + " " + n).trim());
        it(Voce.Tipo.CHIAMA, "chiama il 347 123 4567", "chiama tre quattro sette uno due tre", "chiama mamma sul cellulare", "chiama papà a casa");

        String[] msgIt = {"scrivi a %s che %s", "manda un messaggio a %s che %s", "manda un whatsapp a %s che %s",
                "manda un sms a %s dicendo %s", "di a %s che %s", "dici a %s che %s", "avvisa %s che %s", "scrivi a %s su whatsapp che %s",
                "manda un messaggio a %s con scritto %s", "manda un messaggino a %s che %s", "fai sapere a %s che %s"};
        for (String m : msgIt) for (String n : NOMI) for (String t : TESTI_IT) it(Voce.Tipo.MESSAGGIO, String.format(m, n, t));

        String[] durIt = {"cinque minuti", "10 minuti", "mezz'ora", "un'ora", "un quarto d'ora", "venti secondi", "due ore e mezza",
                "un minuto e trenta secondi", "quarantacinque minuti", "tre minuti"};
        String[] timerIt = {"timer di", "imposta un timer di", "metti un timer di", "avvia un timer di", "fai partire un timer di",
                "avvisami tra", "conto alla rovescia di", "metti il timer per", "imposta il timer per"};
        for (String t : timerIt) for (String d : durIt) it(Voce.Tipo.TIMER, t + " " + d);
        for (String d : durIt) it(Voce.Tipo.TIMER, d + " di timer");

        String[] oreIt = {"sette", "7 e mezza", "sei e un quarto", "otto meno un quarto", "le nove di sera", "6 e 45", "sette e trenta",
                "mezzanotte", "le dieci", "cinque e dieci"};
        String[] svegliaIt = {"sveglia alle", "svegliami alle", "metti la sveglia alle", "imposta una sveglia per le",
                "sveglia domani alle", "punta la sveglia alle", "mettimi la sveglia alle", "devo svegliarmi alle"};
        for (String sv : svegliaIt) for (String o : oreIt) it(Voce.Tipo.SVEGLIA, sv + " " + o.replace("le nove", "nove").replace("le dieci", "dieci"));

        String[] app = {"Opifex", "Dimmispensa", "Salvadanaio", "WhatsApp", "impostazioni", "calendario", "galleria", "orologio"};
        String[] apri = {"apri", "apri l'app", "avvia", "lancia", "vai su", "aprimi", "fammi vedere"};
        for (String a : apri) for (String x : app) {
            Voce.Comando c = Voce.capisci(a + " " + x);
            provate++;
            // "apri calendario" e "fammi vedere calendario" sono legittimamente anche "impegni": accetto entrambi
            if (c.tipo != Voce.Tipo.APRI && !(x.equals("calendario") && c.tipo == Voce.Tipo.IMPEGNI))
                errori.add("IT «" + a + " " + x + "» → " + c.tipo);
        }

        it(Voce.Tipo.PAUSA, "pausa", "metti in pausa", "ferma la musica", "stop", "stoppa", "basta musica", "spegni la musica",
                "fermati", "zitto", "metti in pausa la musica", "pausa per favore", "ehi satori pausa", "silenzio", "muto");
        it(Voce.Tipo.PLAY, "play", "continua", "continua riproduzione", "riprendi la musica", "metti la musica", "fai ripartire",
                "togli la pausa", "un po' di musica", "voglio ascoltare la musica", "riprendi", "musica", "metti un po' di musica",
                "continua la musica", "fai partire la musica", "riproduci");
        it(Voce.Tipo.AVANTI, "avanti", "prossima", "prossima canzone", "salta", "salta questa", "cambia canzone", "vai avanti",
                "passa alla prossima", "canzone successiva", "brano successivo", "questa non mi piace", "metti la prossima");
        it(Voce.Tipo.INDIETRO, "indietro", "torna indietro", "canzone precedente", "rimetti quella di prima", "vai indietro",
                "la precedente", "brano precedente", "ricomincia");
        it(Voce.Tipo.VOLUME_SU, "alza il volume", "più forte", "alza", "non sento", "aumenta il volume", "alza un po'", "alza la musica");
        it(Voce.Tipo.VOLUME_GIU, "abbassa il volume", "più piano", "abbassa", "troppo forte", "diminuisci il volume", "abbassa un po'");

        it(Voce.Tipo.ORA, "che ore sono", "che ora è", "dimmi l'ora", "ehi satori che ore sono", "che ore sono adesso");
        it(Voce.Tipo.DATA, "che giorno è", "che giorno è oggi", "quanti ne abbiamo oggi", "che data è oggi");
        it(Voce.Tipo.METEO, "che tempo fa", "che tempo fa domani", "piove domani", "com'è il tempo", "meteo", "meteo di domani",
                "serve l'ombrello", "quanti gradi ci sono", "previsioni del tempo", "domani piove?", "fa freddo fuori", "che temperatura c'è");
        it(Voce.Tipo.IMPEGNI, "che impegni ho oggi", "che impegni ho domani", "cosa ho oggi", "cosa devo fare domani",
                "appuntamenti di oggi", "agenda", "il mio prossimo impegno", "ho appuntamenti domani");

        it(Voce.Tipo.TORCIA, "accendi la torcia", "spegni la torcia", "torcia", "accendi la luce", "fammi luce", "accendi il flash");
        it(Voce.Tipo.NON_DISTURBARE, "attiva non disturbare", "disattiva non disturbare", "metti il silenzioso", "togli il silenzioso",
                "non disturbare", "modalità notte");
        it(Voce.Tipo.BATTERIA, "batteria", "quanta batteria ho", "quanta carica ho", "livello della batteria", "sto caricando");
        it(Voce.Tipo.LEGGI_MESSAGGI, "leggi i messaggi", "leggimi i messaggi", "ho messaggi nuovi", "ci sono messaggi",
                "chi mi ha scritto", "leggi le notifiche", "ci sono notifiche", "leggi i whatsapp");
        it(Voce.Tipo.CALCOLO, "quanto fa 12 per 3", "quanto fa sette più otto", "calcola 100 diviso 4", "venti meno sei",
                "quanto fa duecento per tre", "15 per 4", "quanto fa mille diviso otto");
        it(Voce.Tipo.MONETA, "lancia una moneta", "testa o croce", "tira una moneta");
        it(Voce.Tipo.DADO, "tira un dado", "lancia un dado", "lancia i dadi");
        it(Voce.Tipo.CASUALE, "dammi un numero a caso", "numero a caso tra 1 e 10", "scegli un numero tra uno e cento");
        it(Voce.Tipo.NAVIGA, "portami a casa", "portami alla stazione", "naviga verso Milano", "indicazioni per piazza Duomo",
                "come arrivo a Bologna", "andiamo al mare", "dov'è il Colosseo");
        it(Voce.Tipo.FOTO, "scatta una foto", "fai una foto", "apri la fotocamera", "fammi un selfie", "selfie", "fotocamera");
        it(Voce.Tipo.POMODORO, "avvia il pomodoro", "pomodoro", "fai partire un pomodoro", "devo concentrarmi", "voglio studiare");
        it(Voce.Tipo.RICORDA, "ricordami di comprare il latte alle sei", "ricordami tra dieci minuti di girare la pasta",
                "ricordami di chiamare mamma alle otto di sera", "ricordami di uscire tra mezz'ora", "promemoria alle cinque prendere le chiavi",
                "ricordami alle sette di portare fuori il cane");
        it(Voce.Tipo.FERMA_TIMER, "ferma il timer", "annulla il timer", "spegni il timer", "cancella il timer");
        it(Voce.Tipo.FERMA_SVEGLIA, "spegni la sveglia", "annulla la sveglia", "cancella la sveglia");
        it(Voce.Tipo.SALUTO, "ciao", "buonasera", "come stai", "ci sei", "ehi satori", "satori");
        it(Voce.Tipo.GRAZIE, "grazie", "grazie mille", "perfetto grazie", "bravo");

        // briefing, note, wikipedia, conversioni
        it(Voce.Tipo.BRIEFING, "buongiorno", "buongiorno satori", "dammi il riepilogo", "riepilogo della giornata", "aggiornami",
                "cosa mi aspetta oggi", "fammi il punto", "buonanotte", "vado a dormire", "vado a letto", "notte", "sto andando a letto");
        String[] notaIt = {"annota", "prendi nota che", "segna", "segnati", "appunta", "nota", "manda a opifex", "salva su opifex",
                "scrivi una nota", "idea", "ricordami di", "pensiero"};
        String[] cosaIt = {"comprare le pile", "chiamare il dentista", "un'app per i podcast", "rinnovare la patente", "cercare un regalo per Giulia"};
        for (String n : notaIt) for (String x : cosaIt) it(Voce.Tipo.NOTA, n + " " + x);
        it(Voce.Tipo.NOTA, "aggiungi il latte alla lista della spesa", "metti le pile tra le cose da comprare", "aggiungi a opifex sistemare la bici");
        String[] wikiIt = {"chi era", "chi è", "cos'è", "che cos'è", "parlami di", "dimmi qualcosa su", "cerca su wikipedia"};
        String[] temiIt = {"Leonardo da Vinci", "un buco nero", "la fotosintesi", "Napoleone", "il Colosseo", "Albert Einstein"};
        for (String w : wikiIt) for (String t : temiIt) it(Voce.Tipo.WIKI, w + " " + t);
        it(Voce.Tipo.WIKI, "quando è nato Mozart", "chi ha inventato il telefono", "qual è la capitale dell'Australia",
                "cosa significa serendipità", "chi ha scritto i promessi sposi", "chi ha dipinto la gioconda");
        it(Voce.Tipo.CONVERTI, "quanti dollari sono 50 euro", "converti 100 euro in dollari", "50 euro in sterline",
                "quanto fanno 20 dollari in euro", "quanto vale il dollaro", "cambio euro dollaro", "quanti chilometri sono 10 miglia",
                "10 miglia in chilometri", "converti 5 libbre in chili", "quanti grammi sono 3 once", "30 gradi in fahrenheit",
                "quanti gradi celsius sono 100 gradi fahrenheit", "2 litri in galloni", "quanti centimetri sono sei pollici",
                "converti cento chilometri orari in miglia orarie", "uno virgola cinque chili in libbre", "1000 yen in euro",
                "quanti franchi svizzeri sono 200 euro", "converti 3 tazze in millilitri", "quanti metri sono 50 piedi");

        // ---------------- ENGLISH ----------------
        String[] names = {"mom", "dad", "Marco", "Giulia", "John Smith", "Luca", "Sarah"};
        String[] call = {"call", "phone", "ring", "dial", "please call", "hey satori call", "can you call", "i want to call", "video call"};
        for (String v : call) for (String n : names) en(Voce.Tipo.CHIAMA, v + " " + n);
        for (String n : names) en(Voce.Tipo.CHIAMA, "give " + n + " a call");
        en(Voce.Tipo.CHIAMA, "call three four seven one two three four", "dial 347 123 4567");

        String[] textsEn = {"i'm running late", "see you at eight", "i'll call you later", "buy some bread"};
        String[] msgEn = {"text %s saying %s", "send a message to %s saying %s", "send a whatsapp to %s saying %s", "tell %s that %s",
                "message %s that %s", "send a text to %s saying %s", "text %s that %s", "let %s know that %s"};
        for (String m : msgEn) for (String n : names) for (String t : textsEn) en(Voce.Tipo.MESSAGGIO, String.format(m, n, t));

        String[] durEn = {"five minutes", "10 minutes", "half an hour", "an hour", "twenty seconds", "an hour and a half",
                "two hours and thirty minutes", "a quarter of an hour", "forty five minutes"};
        String[] timerEn = {"set a timer for", "timer for", "start a timer for", "set timer for", "remind me in", "countdown"};
        for (String t : timerEn) for (String d : durEn) {
            provate++;
            Voce.Comando c = VoceEn.capisci(t + " " + d);
            // "remind me in X" senza testo è un promemoria vuoto: per Satori va bene come timer o promemoria
            if (c.tipo != Voce.Tipo.TIMER && !(t.startsWith("remind") && c.tipo == Voce.Tipo.RICORDA))
                errori.add("EN «" + t + " " + d + "» → " + c.tipo);
        }
        en(Voce.Tipo.TIMER, "a five minute timer", "start a ten minute timer", "set a twenty minute timer");

        String[] timesEn = {"7 am", "seven thirty", "six forty five", "half past seven", "quarter to eight", "noon", "nine pm",
                "seven in the morning", "10 30", "six oh five"};
        String[] alarmEn = {"set an alarm for", "wake me up at", "alarm for", "set alarm for", "wake me up tomorrow at", "set my alarm for"};
        for (String a : alarmEn) for (String t : timesEn) en(Voce.Tipo.SVEGLIA, a + " " + t);

        String[] appsEn = {"Opifex", "WhatsApp", "settings", "the camera app", "Salvadanaio", "maps"};
        for (String a : new String[]{"open", "launch", "open up", "start", "go to"}) for (String x : appsEn) {
            Voce.Comando c = VoceEn.capisci(a + " " + x);
            provate++;
            if (c.tipo != Voce.Tipo.APRI && !(x.contains("camera") && c.tipo == Voce.Tipo.FOTO)) errori.add("EN «" + a + " " + x + "» → " + c.tipo);
        }

        en(Voce.Tipo.PAUSA, "pause", "stop", "stop the music", "pause the music", "stop playing", "be quiet", "mute", "please pause");
        en(Voce.Tipo.PLAY, "play", "resume", "continue", "play music", "resume the music", "keep playing", "unpause", "play some music");
        en(Voce.Tipo.AVANTI, "next", "next song", "skip", "skip this song", "next track", "play the next song", "skip it");
        en(Voce.Tipo.INDIETRO, "previous", "previous song", "go back", "play the previous song", "replay", "start over");
        en(Voce.Tipo.VOLUME_SU, "volume up", "louder", "turn it up", "turn up the volume", "i can't hear", "increase the volume");
        en(Voce.Tipo.VOLUME_GIU, "volume down", "quieter", "turn it down", "lower the volume", "too loud", "decrease the volume");
        en(Voce.Tipo.ORA, "what time is it", "what's the time", "tell me the time", "time");
        en(Voce.Tipo.DATA, "what's the date", "what day is it", "what's today", "what is the date today");
        en(Voce.Tipo.METEO, "what's the weather", "what's the weather tomorrow", "will it rain tomorrow", "is it going to rain",
                "weather forecast", "do i need an umbrella", "what's the temperature", "how's the weather");
        en(Voce.Tipo.IMPEGNI, "what's on my calendar", "what do i have today", "what do i have tomorrow", "my appointments",
                "what's my schedule", "any meetings today", "what's on today");
        en(Voce.Tipo.TORCIA, "turn on the flashlight", "flashlight off", "torch", "turn on the light", "flashlight");
        en(Voce.Tipo.NON_DISTURBARE, "turn on do not disturb", "do not disturb off", "silent mode on", "silence my phone");
        en(Voce.Tipo.BATTERIA, "battery", "how much battery do i have", "battery level", "what's my battery");
        en(Voce.Tipo.LEGGI_MESSAGGI, "read my messages", "read me my messages", "any new messages", "do i have messages",
                "who texted me", "read notifications", "check my messages");
        en(Voce.Tipo.CALCOLO, "what's 12 times 3", "what is seven plus eight", "calculate 100 divided by 4", "twenty minus six");
        en(Voce.Tipo.MONETA, "flip a coin", "heads or tails", "toss a coin");
        en(Voce.Tipo.DADO, "roll a die", "roll the dice", "roll dice");
        en(Voce.Tipo.CASUALE, "pick a random number", "random number between 1 and 10", "pick a number from one to fifty");
        en(Voce.Tipo.NAVIGA, "navigate to the station", "take me home", "directions to Milan", "how do i get to the airport", "where is the Colosseum");
        en(Voce.Tipo.FOTO, "take a picture", "take a selfie", "open the camera", "snap a photo");
        en(Voce.Tipo.POMODORO, "start a pomodoro", "pomodoro", "i need to focus");
        en(Voce.Tipo.RICORDA, "remind me to buy milk at six", "remind me in ten minutes to check the oven",
                "remind me to call mom at 8 pm", "set a reminder to leave at seven thirty");
        en(Voce.Tipo.FERMA_TIMER, "stop the timer", "cancel the timer", "cancel timer");
        en(Voce.Tipo.FERMA_SVEGLIA, "turn off the alarm", "cancel my alarm", "dismiss the alarm");
        en(Voce.Tipo.SALUTO, "hello", "hi", "good evening", "how are you", "hey satori");
        en(Voce.Tipo.GRAZIE, "thanks", "thank you", "thank you very much", "great");

        en(Voce.Tipo.BRIEFING, "good morning", "brief me", "daily briefing", "what's my day like", "good night", "i'm going to bed", "goodnight");
        String[] noteEn = {"take a note", "note that", "write down", "make a note", "remind me to", "add to opifex", "jot down"};
        String[] thingsEn = {"buy batteries", "call the dentist", "renew my passport", "fix the bike"};
        for (String n : noteEn) for (String x : thingsEn) en(Voce.Tipo.NOTA, n + " " + x);
        en(Voce.Tipo.NOTA, "add milk to my shopping list");
        String[] wikiEn = {"who was", "who is", "what is", "tell me about", "search wikipedia for", "look up"};
        String[] topicsEn = {"Leonardo da Vinci", "a black hole", "photosynthesis", "Napoleon", "the Colosseum"};
        for (String w : wikiEn) for (String t : topicsEn) en(Voce.Tipo.WIKI, w + " " + t);
        en(Voce.Tipo.WIKI, "who invented the telephone", "what does serendipity mean", "what's the capital of Australia");
        en(Voce.Tipo.CONVERTI, "how many dollars is 50 euros", "convert 100 euros to dollars", "50 euros in pounds",
                "how many kilometers is 10 miles", "convert 5 pounds to kilos", "30 celsius to fahrenheit", "how many grams in 3 ounces",
                "what's 20 dollars in euros", "convert one point five liters to gallons", "100 kilometers per hour in miles per hour");

        System.out.println("frasi provate: " + provate + ", sbagliate: " + errori.size());
        for (String e : errori) System.out.println("  " + e);
        assertTrue("servono almeno 1000 frasi, sono " + provate, provate >= 1000);
        assertEquals(String.join("\n", errori), 0, errori.size());
    }

    @Test public void dettagliInglese() {
        Voce.Comando c = VoceEn.capisci("set an alarm for seven thirty pm");
        assertEquals(19, c.ora);
        assertEquals(30, c.minuti);
        c = VoceEn.capisci("wake me up at half past six");
        assertEquals(6, c.ora);
        assertEquals(30, c.minuti);
        c = VoceEn.capisci("set an alarm for quarter to eight");
        assertEquals(7, c.ora);
        assertEquals(45, c.minuti);
        assertEquals(5400, VoceEn.capisci("set a timer for an hour and a half").secondi);
        assertEquals(300, VoceEn.capisci("a five minute timer").secondi);
        c = VoceEn.capisci("text marco saying i'm running late");
        assertEquals("marco", c.chi);
        assertEquals("i m running late", c.testo);
        assertEquals("mamma", VoceEn.capisci("call mom").chi);
        assertEquals(36.0, VoceEn.capisci("what's 12 times 3").risultato, 0.001);
        assertEquals("3471234", VoceEn.capisci("call three four seven one two three four").numero);
        assertEquals(Voce.Tipo.NOTA, VoceEn.capisci("remind me to buy milk").tipo);
        c = VoceEn.capisci("remind me to buy milk at six pm");
        assertEquals(18, c.ora);
        assertEquals("buy milk", c.testo);
    }

    @Test public void conversioni() {
        Voce.Comando c = Voce.capisci("quanti dollari sono 50 euro");
        assertEquals("EUR", c.unitaDa);
        assertEquals("USD", c.unitaA);
        assertEquals(50.0, c.valore, 0.001);
        c = Voce.capisci("10 miglia in chilometri");
        assertEquals(16.09, Conversioni.converti(c.valore, c.unitaDa, c.unitaA), 0.01);
        c = Voce.capisci("30 gradi in fahrenheit");
        assertEquals(86.0, Conversioni.converti(c.valore, c.unitaDa, c.unitaA), 0.01);
        c = Voce.capisci("uno virgola cinque chili in libbre");
        assertEquals(1.5, c.valore, 0.001);
        assertEquals(3.31, Conversioni.converti(c.valore, c.unitaDa, c.unitaA), 0.01);
        c = VoceEn.capisci("convert 100 euros to pounds");
        assertEquals("GBP", c.unitaA);
        c = VoceEn.capisci("convert 5 pounds to kilos");
        assertEquals("lb", c.unitaDa);
        c = Voce.capisci("quanto vale il dollaro");
        assertEquals("USD", c.unitaDa);
        assertEquals("EUR", c.unitaA);
        assertEquals("16,09 chilometri", Conversioni.descrivi(16.0934, "km"));
        assertEquals(Voce.Tipo.METEO, Voce.capisci("quanti gradi ci sono").tipo);
        assertEquals(Voce.Tipo.WIKI, Voce.capisci("chi era Leonardo da Vinci").tipo);
        assertEquals("leonardo da vinci", Voce.capisci("chi era Leonardo da Vinci").testo);
        assertEquals("buco nero", Voce.capisci("cos'è un buco nero").testo);
        assertEquals("comprare il latte", Voce.capisci("ricordami di comprare il latte").testo);
        assertEquals(Voce.Tipo.NOTA, Voce.capisci("ricordami di comprare il latte").tipo);
        assertEquals(Voce.Tipo.RICORDA, Voce.capisci("ricordami di comprare il latte alle sei").tipo);
    }

    @Test public void dettagliItaliano() {
        Voce.Comando c = Voce.capisci("ricordami di comprare il latte alle sei di sera");
        assertEquals(Voce.Tipo.RICORDA, c.tipo);
        assertEquals(18, c.ora);
        assertEquals("comprare il latte", c.testo);
        c = Voce.capisci("ricordami tra dieci minuti di girare la pasta");
        assertEquals(600, c.secondi);
        assertEquals("girare la pasta", c.testo);
        assertEquals(36.0, Voce.capisci("quanto fa 12 per 3").risultato, 0.001);
        assertEquals(17.0, Voce.capisci("quanto fa 2 più 3 per 5").risultato, 0.001);
        assertEquals(600.0, Voce.capisci("quanto fa duecento per tre").risultato, 0.001);
        assertEquals("3471234567", Voce.capisci("chiama il 347 123 4567").numero);
        assertEquals(1, Voce.capisci("accendi la torcia").acceso);
        assertEquals(0, Voce.capisci("spegni la torcia").acceso);
        assertEquals(-1, Voce.capisci("torcia").acceso);
        c = Voce.capisci("numero a caso tra 1 e 10");
        assertEquals(1, c.da);
        assertEquals(10, c.a);
        assertEquals("stazione", Voce.capisci("portami alla stazione").testo);
    }
}
