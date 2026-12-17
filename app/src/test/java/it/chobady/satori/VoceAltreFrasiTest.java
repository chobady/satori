package it.chobady.satori;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Altre ~5000 frasi, diverse da quelle di VoceFrasiTest: modi di dire più colloquiali, giri di parole,
 * cortesie davanti e dietro, numeri in lettere come li scrive il riconoscimento vocale (Vosk), inglese.
 * Ogni frase deve finire nel comando giusto.
 */
public class VoceAltreFrasiTest {

    private final List<String> errori = new ArrayList<>();
    private final Set<String> viste = new LinkedHashSet<>();
    private int provate;

    /** Davanti e dietro: come si parla davvero. */
    private static final String[] DAVANTI = {"", "ehi satori", "senti", "per favore", "mi puoi", "potresti", "riesci a", "dai",
            "scusa", "allora", "ok satori", "ti dispiace", "vorrei che tu", "fammi un favore", "ascolta", "satori"};
    private static final String[] DIETRO = {"", "per favore", "grazie", "per piacere", "subito", "adesso", "dai", "ora"};
    private static final String[] BEFORE = {"", "hey satori", "please", "can you", "could you", "ok satori", "would you", "hey", "i want you to"};
    private static final String[] AFTER = {"", "please", "thanks", "now", "right now", "for me"};

    private void it(Voce.Tipo atteso, String f) {
        if (!viste.add("it|" + f)) return;
        provate++;
        Voce.Comando c = Voce.capisci(f);
        if (c.tipo != atteso) errori.add("IT «" + f + "» → " + c.tipo + " (atteso " + atteso + ")");
    }

    private void en(Voce.Tipo atteso, String f) {
        if (!viste.add("en|" + f)) return;
        provate++;
        Voce.Comando c = VoceEn.capisci(f);
        if (c.tipo != atteso) errori.add("EN «" + f + "» → " + c.tipo + " (atteso " + atteso + ")");
    }

    /** Ogni frase con alcune cortesie davanti/dietro (non tutte: la combinazione cambia con la frase). */
    private void itVarie(Voce.Tipo t, String... frasi) {
        int k = 0;
        for (String f : frasi) {
            it(t, f);
            for (int j = 0; j < 3; j++) {
                String d = DAVANTI[(k * 7 + j * 5 + 1) % DAVANTI.length], p = DIETRO[(k * 3 + j * 2 + 1) % DIETRO.length];
                it(t, (d + " " + f + " " + p).trim());
            }
            k++;
        }
    }

    private void enVarie(Voce.Tipo t, String... frasi) {
        int k = 0;
        for (String f : frasi) {
            en(t, f);
            for (int j = 0; j < 2; j++) {
                String d = BEFORE[(k * 5 + j * 3 + 1) % BEFORE.length], p = AFTER[(k * 3 + j + 1) % AFTER.length];
                en(t, (d + " " + f + " " + p).trim());
            }
            k++;
        }
    }

    private static String[] x(String[] a, String[] b, String fmt) {
        List<String> out = new ArrayList<>();
        for (String p : a) for (String q : b) out.add(String.format(fmt, p, q).replaceAll("\\s+", " ").trim());
        return out.toArray(new String[0]);
    }

    private static final String[] PERSONE = {"mamma", "papà", "Marco", "Giulia", "Luca Bianchi", "la nonna", "il nonno", "Sara",
            "Paolo", "zia Anna", "Chiara", "Matteo"};
    private static final String[] PERSONE_EN = {"mom", "dad", "Marco", "Giulia", "Luca", "Sara", "Paolo", "Chiara"};
    private static final String[] DURATE = {"due minuti", "otto minuti", "dodici minuti", "venticinque minuti", "un'ora e mezza",
            "tre quarti d'ora", "novanta secondi", "quaranta minuti", "un'ora", "sei minuti", "trenta secondi", "un minuto"};
    private static final String[] DURATE_EN = {"two minutes", "eight minutes", "twelve minutes", "twenty five minutes",
            "an hour and a half", "ninety seconds", "forty minutes", "one hour", "six minutes", "thirty seconds"};
    private static final String[] ORE = {"sei e mezza", "sette meno dieci", "otto e venti", "cinque e quaranta", "sei e un quarto",
            "nove", "sette e cinque", "dieci e mezza", "sei", "otto"};
    private static final String[] ORE_EN = {"six thirty", "seven", "eight fifteen", "five forty five", "six am", "nine pm", "seven fifteen"};

    @Test public void altreFrasi() {
        // ---------------- chiamate ----------------
        String[] chiamaV = {"chiamami %s", "puoi chiamare %s", "fai una chiamata a %s", "telefona subito a %s", "mettimi in contatto con %s",
                "chiama %s al cellulare", "voglio parlare con %s", "devo chiamare %s", "chiamata a %s", "fai partire una chiamata a %s",
                "richiama %s", "fammi chiamare %s", "avvia la chiamata a %s", "prova a chiamare %s", "chiama di nuovo %s",
                "telefonami %s", "chiama per me %s", "fai uno squillo a %s", "chiama un attimo %s", "chiama velocemente %s"};
        for (String v : chiamaV) for (String p : PERSONE) itVarie(Voce.Tipo.CHIAMA, String.format(v, p));
        String[] callV = {"call %s", "phone %s", "give %s a call", "ring %s", "dial %s", "call %s on their mobile", "start a call with %s",
                "make a call to %s", "call %s back", "get %s on the phone"};
        for (String v : callV) for (String p : PERSONE_EN) enVarie(Voce.Tipo.CHIAMA, String.format(v, p));

        // ---------------- messaggi ----------------
        String[] testi = {"sto arrivando", "ho finito adesso", "ci sentiamo stasera", "porto io il vino", "buon compleanno",
                "parto adesso", "sono uscito ora", "a che ora ci vediamo", "ti voglio bene", "ho perso il treno"};
        String[] msgV = {"manda a %s un messaggio che %s", "scrivi un messaggio a %s che %s", "invia un whatsapp a %s con scritto %s",
                "manda un messaggio su whatsapp a %s dicendo %s", "rispondi a %s che %s", "manda due righe a %s che %s",
                "scrivigli a %s che %s", "messaggio a %s %s", "manda un sms a %s che %s", "scrivi su whatsapp a %s %s",
                "fai sapere a %s che %s", "avvisa %s che %s"};
        for (String v : msgV) for (String p : PERSONE) for (int i = 0; i < 2; i++) {
            String t = testi[(p.length() + v.length() + i * 3) % testi.length];
            it(Voce.Tipo.MESSAGGIO, String.format(v, p, t));
            it(Voce.Tipo.MESSAGGIO, ("ehi satori " + String.format(v, p, t)));
        }
        String[] textsEn = {"i'm on my way", "running late", "see you at eight", "call me back", "happy birthday", "i'll be there soon"};
        String[] msgEn = {"text %s %s", "send a message to %s saying %s", "tell %s that %s", "message %s %s",
                "send %s a whatsapp saying %s", "let %s know that %s", "send a text to %s saying %s", "reply to %s %s"};
        for (String v : msgEn) for (String p : PERSONE_EN) for (int i = 0; i < 2; i++)
            en(Voce.Tipo.MESSAGGIO, String.format(v, p, textsEn[(p.length() + i * 2 + v.length()) % textsEn.length]));

        // ---------------- timer ----------------
        String[] timerV = {"fammi un timer di %s", "un timer da %s", "timer %s", "cronometrami %s", "avvisami fra %s",
                "dimmi quando sono passati %s", "fai suonare tra %s", "imposta il conto alla rovescia di %s", "conta %s",
                "metti un timer da %s per la pasta", "timer per %s", "avviami un timer di %s", "parti con un timer di %s",
                "suona tra %s", "dammi un timer di %s"};
        for (String v : timerV) for (String d : DURATE) itVarie(Voce.Tipo.TIMER, String.format(v, d));
        String[] timerEn = {"set a timer for %s", "timer for %s", "start a %s timer", "countdown %s", "wake me in %s",
                "alert me in %s", "remind me in %s", "a timer of %s"};
        for (String v : timerEn) for (String d : DURATE_EN) {
            if (v.startsWith("start a %s") && d.startsWith("an ")) continue; // "start a an hour…" non lo dice nessuno
            enVarie(Voce.Tipo.TIMER, String.format(v, d));
        }

        // ---------------- sveglie ----------------
        String[] svV = {"metti una sveglia alle %s", "sveglia per le %s", "puntami la sveglia alle %s", "svegliami domani alle %s",
                "domani mattina svegliami alle %s", "imposta la sveglia alle %s", "sveglia alle %s di mattina", "voglio alzarmi alle %s",
                "domani devo alzarmi alle %s", "mettimi una sveglia per le %s", "aggiungi una sveglia alle %s", "sveglia domattina alle %s"};
        for (String v : svV) for (String o : ORE) itVarie(Voce.Tipo.SVEGLIA, String.format(v, o));
        String[] alEn = {"set an alarm for %s", "wake me up at %s", "alarm at %s", "set my alarm for %s", "wake me at %s tomorrow",
                "create an alarm for %s"};
        for (String v : alEn) for (String o : ORE_EN) enVarie(Voce.Tipo.SVEGLIA, String.format(v, o));

        // ---------------- promemoria ----------------
        String[] cose = {"comprare il latte", "chiamare il dentista", "pagare la bolletta", "prendere le chiavi", "stendere i panni",
                "portare fuori la spazzatura", "innaffiare le piante", "prenotare il ristorante"};
        String[] quando = {"tra mezz'ora", "tra un'ora", "alle sei", "domani alle nove", "stasera alle otto", "tra dieci minuti", "domani mattina"};
        String[] ricV = {"ricordami di %s %s", "ricordami %s di %s", "fammi ricordare di %s %s", "promemoria %s %s",
                "non farmi dimenticare di %s %s", "mettimi un promemoria per %s %s"};
        for (String v : ricV) for (String c : cose) for (String q : quando) {
            String f = v.indexOf("%s di %s") > 0 ? String.format(v, q, c) : String.format(v, c, q);
            it(Voce.Tipo.RICORDA, f);
        }
        String[] remEn = {"remind me to %s %s", "set a reminder to %s %s", "don't let me forget to %s %s"};
        String[] thingsEn = {"buy milk", "call the dentist", "pay the bill", "water the plants", "take out the trash"};
        String[] whenEn = {"in an hour", "in ten minutes", "at six", "tomorrow at nine", "tonight at eight"};
        for (String v : remEn) for (String c : thingsEn) for (String q : whenEn) en(Voce.Tipo.RICORDA, String.format(v, c, q));

        // ---------------- musica ----------------
        itVarie(Voce.Tipo.PLAY, "metti un po' di musica", "fai partire la musica", "riprendi la musica", "fai ripartire la canzone",
                "musica", "metti su qualcosa", "accendi la musica", "fammi sentire la musica", "continua la canzone", "rimetti la musica",
                "play", "riprendi la riproduzione", "fai andare la musica", "voglio un po' di musica", "parti con la musica");
        itVarie(Voce.Tipo.PAUSA, "metti in pausa la musica", "ferma la canzone", "stop alla musica", "spegni la musica", "basta musica",
                "silenzio", "zitto", "interrompi la musica", "pausa la canzone", "metti la musica in pausa", "stoppa la musica",
                "togli la musica", "fermati con la musica");
        itVarie(Voce.Tipo.AVANTI, "canzone successiva", "metti la prossima", "cambia canzone", "salta questa", "vai avanti di una canzone",
                "passa alla prossima", "skippa", "salta la canzone", "un'altra canzone", "brano successivo", "la prossima canzone",
                "questa non mi piace cambia", "avanti con la prossima");
        itVarie(Voce.Tipo.INDIETRO, "canzone precedente", "torna alla canzone di prima", "rimetti quella di prima", "brano precedente",
                "torna indietro di una canzone", "metti la precedente", "ricomincia la canzone", "la canzone di prima");
        itVarie(Voce.Tipo.VOLUME_SU, "più forte", "alza", "alza un po' il volume", "volume più alto", "aumenta il volume",
                "metti più alto", "alza la musica", "non sento niente alza", "volume su", "sentire più forte");
        itVarie(Voce.Tipo.VOLUME_GIU, "più piano", "abbassa", "abbassa un po' il volume", "volume più basso", "diminuisci il volume",
                "metti più basso", "abbassa la musica", "è troppo forte", "volume giù", "un po' più piano");
        enVarie(Voce.Tipo.PLAY, "play some music", "resume the music", "play music", "start the music", "put some music on", "resume playback");
        enVarie(Voce.Tipo.PAUSA, "pause the music", "stop the music", "pause", "stop playing", "pause playback", "hold the music");
        enVarie(Voce.Tipo.AVANTI, "next song", "skip this song", "skip", "next track", "play the next one", "skip this track");
        enVarie(Voce.Tipo.INDIETRO, "previous song", "go back a song", "previous track", "play the last song again");
        enVarie(Voce.Tipo.VOLUME_SU, "turn it up", "volume up", "louder", "turn up the volume", "increase the volume");
        enVarie(Voce.Tipo.VOLUME_GIU, "turn it down", "volume down", "quieter", "turn down the volume", "lower the volume");

        // ---------------- ora, data, meteo, impegni ----------------
        itVarie(Voce.Tipo.ORA, "che ore sono", "che ora è", "mi dici l'ora", "sai che ore sono", "dimmi l'ora", "che ore abbiamo",
                "quanto è tardi", "è tardi", "l'ora", "ora esatta", "a che ora siamo", "mi dici che ore sono");
        itVarie(Voce.Tipo.DATA, "che giorno è oggi", "quanti ne abbiamo oggi", "che data è", "oggi che giorno è", "dimmi la data",
                "in che giorno siamo", "che giorno della settimana è", "che mese è", "che data è oggi", "la data di oggi");
        itVarie(Voce.Tipo.METEO, "che tempo fa", "com'è il tempo", "piove", "pioverà oggi", "devo prendere l'ombrello",
                "che tempo farà domani", "fa freddo fuori", "quanti gradi ci sono", "che temperatura c'è", "previsioni del tempo",
                "il meteo", "meteo di domani", "farà bel tempo domani", "c'è il sole", "nevicherà", "com'è il meteo oggi",
                "servirà l'ombrello", "che tempo fa fuori", "meteo per domani", "temperatura di oggi");
        itVarie(Voce.Tipo.IMPEGNI, "cosa ho in calendario", "che impegni ho oggi", "ho appuntamenti oggi", "cosa ho domani",
                "che cosa ho in agenda", "la mia agenda di oggi", "impegni di domani", "ho qualcosa domani", "cosa c'è in calendario",
                "quali appuntamenti ho", "cosa devo fare domani", "il mio calendario");
        enVarie(Voce.Tipo.ORA, "what time is it", "what's the time", "tell me the time", "current time", "do you know the time");
        enVarie(Voce.Tipo.DATA, "what's the date", "what day is it", "what's today's date", "what day is today", "which day is it today");
        enVarie(Voce.Tipo.METEO, "what's the weather", "will it rain today", "do i need an umbrella", "how's the weather tomorrow",
                "is it cold outside", "weather forecast", "what's the temperature", "is it going to rain tomorrow");
        enVarie(Voce.Tipo.IMPEGNI, "what's on my calendar", "what do i have today", "my schedule for tomorrow",
                "do i have any appointments today", "what's on my agenda");

        // ---------------- telefono ----------------
        itVarie(Voce.Tipo.TORCIA, "accendi la torcia", "spegni la torcia", "torcia", "luce", "accendi la luce del telefono",
                "fammi luce", "non vedo niente accendi la torcia", "accendi il flash", "spegni il flash", "torcia accesa", "via la torcia");
        itVarie(Voce.Tipo.NON_DISTURBARE, "non disturbare", "attiva non disturbare", "togli non disturbare", "modalità silenziosa",
                "silenzia il telefono", "non voglio essere disturbato", "metti il silenzioso", "disattiva non disturbare",
                "modalità non disturbare", "niente notifiche");
        itVarie(Voce.Tipo.BATTERIA, "quanta batteria ho", "batteria", "a quanto è la batteria", "livello della batteria",
                "quanta carica ho", "sono carico", "quanto mi resta di batteria", "percentuale della batteria", "sto per scaricarmi");
        itVarie(Voce.Tipo.LEGGI_MESSAGGI, "leggimi i messaggi", "ci sono messaggi nuovi", "chi mi ha scritto", "leggi i messaggi",
                "ho messaggi", "nuovi messaggi", "leggimi le notifiche", "chi mi ha cercato", "mi ha scritto qualcuno", "messaggi non letti");
        itVarie(Voce.Tipo.FOTO, "scatta una foto", "fai una foto", "apri la fotocamera", "fotocamera", "fammi un selfie",
                "voglio fare una foto", "macchina fotografica");
        itVarie(Voce.Tipo.POMODORO, "avvia un pomodoro", "pomodoro", "inizia il pomodoro", "voglio concentrarmi", "modalità concentrazione",
                "fammi concentrare", "parti con un pomodoro", "devo studiare");
        enVarie(Voce.Tipo.TORCIA, "turn on the flashlight", "turn off the flashlight", "flashlight", "torch on", "turn on the torch");
        enVarie(Voce.Tipo.NON_DISTURBARE, "do not disturb", "turn on do not disturb", "silence my phone", "turn off do not disturb");
        enVarie(Voce.Tipo.BATTERIA, "battery level", "how much battery do i have", "what's my battery", "how much charge is left");
        enVarie(Voce.Tipo.LEGGI_MESSAGGI, "read my messages", "any new messages", "who texted me", "read my notifications");

        // ---------------- giochi e conti ----------------
        itVarie(Voce.Tipo.MONETA, "lancia una moneta", "testa o croce", "tira una moneta", "fai testa o croce", "lancia la monetina");
        itVarie(Voce.Tipo.DADO, "lancia un dado", "tira un dado", "tira i dadi", "lancia i dadi", "dammi un numero col dado");
        itVarie(Voce.Tipo.CASUALE, "dammi un numero a caso", "numero casuale tra uno e cento", "scegli un numero da uno a dieci",
                "pensa a un numero", "numero a caso tra uno e venti");
        itVarie(Voce.Tipo.CALCOLO, "quanto fa sette per otto", "quanto fa cento diviso quattro", "quanto fa dodici più trenta",
                "quanto fa novanta meno dodici", "calcola quindici per tre", "quanto è il venti per cento di ottanta",
                "quanto fa trecento diviso sei", "sette per sei", "quanto fa duecento più trecento", "radice quadrata di sessantaquattro");
        enVarie(Voce.Tipo.MONETA, "flip a coin", "heads or tails", "toss a coin");
        enVarie(Voce.Tipo.DADO, "roll a die", "roll the dice", "roll a dice");
        enVarie(Voce.Tipo.CALCOLO, "what's seven times eight", "what is one hundred divided by four", "twelve plus thirty",
                "what is ninety minus twelve", "what's twenty percent of eighty");

        // ---------------- navigazione ----------------
        String[] luoghi = {"stazione centrale", "casa", "piazza del duomo", "farmacia più vicina", "ospedale", "aeroporto di Linate",
                "via Roma dieci", "lavoro", "supermercato", "Milano"};
        String[] navV = {"portami a %s", "portami in %s", "come arrivo a %s", "naviga verso %s", "indicazioni per %s", "strada per %s",
                "voglio andare a %s", "mappa per %s", "come si va a %s", "dove si trova %s"};
        for (String v : navV) for (String l : luoghi) it(Voce.Tipo.NAVIGA, String.format(v, l));
        String[] navEn = {"take me to %s", "navigate to %s", "directions to %s", "how do i get to %s", "drive to %s"};
        String[] placesEn = {"the station", "home", "the airport", "the nearest pharmacy", "the hospital", "work"};
        for (String v : navEn) for (String l : placesEn) en(Voce.Tipo.NAVIGA, String.format(v, l));

        // ---------------- note per Opifex ----------------
        String[] idee = {"comprare un nuovo cuscino", "idea per il weekend al mare", "rivedere il budget di gennaio",
                "sistemare lo sportello della cucina", "regalo per Marco", "libro da leggere Dune"};
        String[] notaV = {"annota %s", "prendi nota %s", "segnati %s", "appunta %s", "scrivi una nota %s", "nota %s",
                "aggiungi a opifex %s", "salva questa idea %s", "metti in opifex %s", "manda a opifex %s"};
        for (String v : notaV) for (String i : idee) it(Voce.Tipo.NOTA, String.format(v, i));
        String[] noteEn = {"take a note %s", "note %s", "add to opifex %s", "write down %s"};
        String[] ideasEn = {"buy a new pillow", "idea for the weekend", "gift for Marco", "fix the kitchen door"};
        for (String v : noteEn) for (String i : ideasEn) en(Voce.Tipo.NOTA, String.format(v, i));

        // ---------------- Wikipedia ----------------
        String[] chi = {"Leonardo da Vinci", "Albert Einstein", "Giuseppe Verdi", "Marie Curie", "Napoleone", "Dante Alighieri"};
        String[] cosa = {"la fotosintesi", "un buco nero", "il Colosseo", "la Torre Eiffel", "l'Etna", "il Rinascimento"};
        for (String c : chi) for (String v : new String[]{"chi era %s", "chi è %s", "parlami di %s", "dimmi qualcosa su %s", "cerca su wikipedia %s"})
            it(Voce.Tipo.WIKI, String.format(v, c));
        for (String c : cosa) for (String v : new String[]{"cos'è %s", "che cos'è %s", "spiegami cos'è %s", "dimmi cos'è %s"})
            it(Voce.Tipo.WIKI, String.format(v, c));
        String[] whoEn = {"Leonardo da Vinci", "Albert Einstein", "Marie Curie", "Napoleon"};
        for (String c : whoEn) for (String v : new String[]{"who was %s", "who is %s", "tell me about %s", "what is %s"}) en(Voce.Tipo.WIKI, String.format(v, c));

        // ---------------- conversioni ----------------
        String[] conv = {"quanti dollari sono cinquanta euro", "converti cento euro in sterline", "venti euro in yen",
                "quanto fanno dieci dollari in euro", "quanti chilometri sono dieci miglia", "cinque libbre in chili",
                "quanti centimetri sono tre pollici", "trenta gradi fahrenheit in celsius", "quanti litri sono due galloni",
                "duecento grammi in once", "quanti metri sono cento piedi", "converti un chilometro in metri"};
        itVarie(Voce.Tipo.CONVERTI, conv);
        enVarie(Voce.Tipo.CONVERTI, "convert fifty euros to dollars", "how many kilometers is ten miles", "five pounds in kilos",
                "twenty dollars in euros", "how many centimeters in three inches", "thirty fahrenheit to celsius");

        // ---------------- ferma ----------------
        itVarie(Voce.Tipo.FERMA_TIMER, "ferma il timer", "spegni il timer", "togli il timer", "annulla il timer", "basta timer",
                "cancella il timer", "stop timer");
        itVarie(Voce.Tipo.FERMA_SVEGLIA, "spegni la sveglia", "togli la sveglia", "cancella la sveglia", "annulla la sveglia",
                "disattiva la sveglia", "niente sveglia domani");

        // ---------------- le tue app ----------------
        String[] fatte = {"la lavatrice", "la spesa", "palestra", "chiamare il dentista", "pagare l'affitto", "lo sportello della cucina"};
        for (String f : fatte) for (String v : new String[]{"segna come fatto %s", "ho fatto %s", "spunta %s", "segna fatta %s",
                "metti come fatto %s", "ho completato %s", "segna come completato %s"}) it(Voce.Tipo.FATTO, String.format(v, f));
        for (String f : new String[]{"the laundry", "gym", "call the dentist"})
            for (String v : new String[]{"mark %s as done", "check off %s", "i finished %s"}) en(Voce.Tipo.FATTO, String.format(v, f));
        itVarie(Voce.Tipo.DA_FARE, "cose da fare", "cosa mi resta da fare", "le cose da fare di oggi", "qual è il mio focus",
                "cosa c'è in opifex", "lista delle cose da fare", "dimmi le cose da fare", "cosa devo ancora fare oggi");
        itVarie(Voce.Tipo.SCADENZE, "cosa scade in frigo", "cosa sta per scadere", "c'è qualcosa di scaduto", "cosa scade questa settimana",
                "quali cibi scadono", "cosa scade in dispensa", "scadenze del frigo", "cosa sta scadendo in frigo");
        itVarie(Voce.Tipo.SPESO, "quanto ho speso", "quanto ho speso questo mese", "quanto mi resta", "quanto posso spendere oggi",
                "come sono messo col budget", "quanto ho speso oggi", "quanto mi rimane da spendere", "com'è il budget");
        String[] spese = {"dodici euro di pizza", "trenta euro al supermercato", "cinque euro per il caffè", "quaranta euro di benzina",
                "venti euro e cinquanta di farmacia", "otto euro per il parcheggio"};
        for (String sp : spese) for (String v : new String[]{"segna %s", "ho speso %s", "ho pagato %s", "aggiungi una spesa di %s",
                "registra %s", "segnami %s"}) it(Voce.Tipo.SPESA, String.format(v, sp));
        itVarie(Voce.Tipo.LINGUA_PAROLA, "parola del giorno", "dimmi la parola del giorno", "parola del giorno in cinese",
                "insegnami una parola in tedesco", "parola cinese del giorno", "dammi la parola del giorno in giapponese");
        itVarie(Voce.Tipo.LINGUA_QUIZ, "fammi un quiz", "fammi un quiz di cinese", "interrogami di tedesco", "ripassiamo il cinese",
                "facciamo un quiz di giapponese", "quiz di cinese", "allenami col cinese");

        // ---------------- saluti e briefing ----------------
        itVarie(Voce.Tipo.BRIEFING, "buongiorno", "buonanotte", "vado a dormire", "fammi il punto della giornata", "cosa mi aspetta oggi",
                "aggiornami", "vado a letto");
        for (String g : new String[]{"grazie mille", "ti ringrazio", "perfetto", "ottimo", "sei grande", "ok grazie", "perfetto grazie"})
            it(Voce.Tipo.GRAZIE, g);

        int sbagliate = errori.size();
        System.out.println("altre frasi provate: " + provate + ", sbagliate: " + sbagliate);
        for (int i = 0; i < Math.min(80, sbagliate); i++) System.out.println("  " + errori.get(i));
        try { java.nio.file.Files.write(java.nio.file.Paths.get(System.getProperty("java.io.tmpdir"), "satori-errori.txt"), errori); }
        catch (Exception ignored) { }
        assertTrue("almeno 5000 frasi (sono " + provate + ")", provate >= 5000);
        assertTrue(sbagliate + " frasi capite male, es. " + (sbagliate > 0 ? errori.get(0) : ""), sbagliate == 0);
    }
}
