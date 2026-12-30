# Satori — novità per versione

Numerazione `MAJOR.MINOR.PATCH`: correzioni → PATCH, funzioni nuove → MINOR. Il numero sta nel file `VERSION`.

## 1.39.0
- Tieni premuta l'icona di Salvadanaio: scegli «nuova spesa» oppure «carte fedeltà», che apre Salvadanaio direttamente sulle carte da mostrare alla cassa.

## 1.38.4
- Schermata di blocco: più spazio tra i conti alla rovescia (e tra le app, così le righe restano allineate).

## 1.38.3
- Home: il riquadro di Opifex diventa d'oro a giornata completa anche se restano impegni «prima possibile» (in Opifex non contano per gli anelli); quelli rimasti si vedono sotto.
- Tornando da Opifex il riquadro si aggiorna una seconda volta dopo qualche secondo, per prendere anche l'ultima spunta.

## 1.38.2
- Orologio: il meteo si aggiorna ogni mezz'ora circa anche con il telefono in tasca (prima solo guardando la schermata di blocco), e se un invio non riesce viene ripetuto. In Impostazioni › Le tue app si vede l'ora dell'ultimo invio.

## 1.38.1
- Schermata di blocco: le emoji dei conti alla rovescia sono grandi come le app, senza il cerchio dietro; resta la targhetta con quanto manca.

## 1.38.0
- Orologio (con Gadgetbridge), in Impostazioni › Le tue app:
  - i dati dell'orologio si aggiornano da soli quando accendi lo schermo, al massimo ogni 15 minuti;
  - il meteo di Satori arriva anche sull'orologio;
  - conti alla rovescia e impegni di Opifex in un calendario «Satori», che Gadgetbridge manda all'orologio.
- Le linee intorno all'ora si aggiornano anche mentre guardi la schermata di blocco.

## 1.37.1
- Schermata di blocco: i conti alla rovescia sono cerchi grandi come le app, senza l'anello che avanzava; quanto manca sta in una targhetta sotto l'emoji, bianca nelle ultime 24 ore.

## 1.37.0
- Attività intorno all'ora: la quarta linea ora sono i **minuti di allenamento** al posto del sonno (obiettivo iniziale 30 minuti). Le passeggiate di almeno 10 minuti vengono riconosciute dai passi, soste comprese, senza avviare niente sull'orologio; si sommano agli allenamenti registrati, senza contare due volte gli stessi minuti. Serve un nuovo permesso (Esercizio): Satori non chiede più quello del sonno.

## 1.36.1
- Schermata di blocco: a volte dell'ora si vedeva solo la prima cifra («0» invece di «08»). Corretto.

## 1.36.0
- **Attività intorno all'ora** (Impostazioni › Schermata di blocco): quattro linee colorate per passi, distanza, calorie attive e sonno, con obiettivi e colori scelti da te, e sotto il meteo i numeri (si possono nascondere). I dati arrivano da Connessione Salute, dove li scrive per esempio Gadgetbridge; Satori li legge soltanto, non li invia e non li mette nel backup. All'inizio è spento.
- Schermata di blocco: il lampo ⚡ accanto alla batteria quando il telefono è in carica.

## 1.35.0
- **Schermata di blocco nuova**: ora grande su due righe al centro, conti alla rovescia in colonna a sinistra e le tue app a destra (massimo 4 e 4). Alba e tramonto in alto, data, batteria e meteo sotto l'ora, così c'è più spazio per le notifiche: se ne vedono quante ce ne stanno, meno quando suona la musica. Via la scritta «scorri in su»: il gesto resta.

## 1.34.2
- Sicurezza: Satori non è più pubblicata in versione «di prova», quindi col debug USB o con Shizuku non si possono più leggere i suoi dati. Tolto il vecchio sistema delle scorciatoie (Android 7), che permetteva ad altre app di aggiungere icone in home; le scorciatoie normali restano.

## 1.34.1
- Schermata di blocco riportata com'era prima della 1.34.0. Le notifiche a ondate restano.

## 1.34.0
- **Notifiche a ondate** (Impostazioni › Concentrazione): scegli gli orari in cui arrivano le notifiche; fuori da quelli aspettano in silenzio e poi compaiono tutte insieme con un solo avviso. Persone dalla rubrica, gruppi e app che scegli passano sempre, le chiamate a scelta da tutti o solo dalla rubrica. In home «3 in attesa · alle 19:00»: un tocco le mostra subito. Niente viene cancellato: restano nella tendina di Android.
- **Schermata di blocco rifatta come la home**: data e ora nello stesso punto e con gli stessi caratteri, notifiche con foto o icona, nome in evidenza e linee sottili (sempre senza il testo dei messaggi), meteo e sole in una scheda in basso, lontano dalle notifiche.

## 1.33.0
- **Emoji di un altro font**: Impostazioni › Telefono › aspetto › «Usa le emoji di un altro font». Scegli un file .ttc o .ttf con emoji a colori (per esempio «Apple Color Emoji.ttc» copiato dal tuo Mac) e Satori lo usa in home, notifiche, risposte e conti alla rovescia. Il file resta solo sul telefono. Prima di accettarlo Satori lo prova, e se desse problemi all'avvio lo spegne da solo.

## 1.32.0
- **Backup**: Impostazioni › Telefono › backup. App scelte, conti alla rovescia, codici delle tue app, preferenze e statistiche in un file cifrato con la tua password (AES-256), da ripristinare quando vuoi. Senza password non si apre.
- **Riquadri che agiscono**: in home tieni premuto un impegno di Opifex per segnarlo fatto, o un'icona di Dimmispensa per «finito» o «uno in meno», senza aprire le app.
- **Assistente a telefono bloccato**: timer, torcia, meteo, ora, calcoli, conversioni, musica, note per Opifex e scadenze funzionano senza sbloccare. Per chiamare, scrivere, aprire app o vedere cose tue chiede lo sblocco e poi lo fa. Facoltativo (spento all'inizio): con le cuffie Bluetooth legge messaggi e impegni all'orecchio, senza scriverli. Impostazioni › Assistente vocale › a telefono bloccato.
- Il timer avviato a telefono bloccato lo fa Satori: conto alla rovescia nelle notifiche, poi suona come una sveglia finché non lo fermi (5 minuti al massimo).

## 1.31.0
- **Giornata completa in home**: quando hai fatto tutti gli impegni di oggi, il riquadro di Opifex non sparisce più ma diventa d'oro come in Opifex: anelli col gradiente dorato, «4/4» d'oro, «Giornata completa» e quanti impegni hai fatto. Senza impegni di oggi il riquadro resta nascosto.

## 1.30.6
- Le scadenze di Dimmispensa accanto all'orologio si aggiornano subito quando torni in home dopo aver aperto Dimmispensa (prima al massimo ogni 15 minuti). Lo stesso per il riquadro di Opifex dopo aver aperto Opifex.

## 1.30.5
- Schermata di blocco: orologio pieno come in home (Inter semibold, stessa grandezza).

## 1.30.4
- Home e schermata di blocco: l'ora sta a metà strada fra il bordo sinistro dello schermo e le icone a destra (senza icone, in home parte dove parte la data).

## 1.30.3
- Home: orologio più grande e più pieno (Inter semibold), più staccato dalla riga della data; le icone delle scadenze stanno al centro delle cifre.
- La riga data · batteria · statistiche ora si rimpicciolisce davvero invece di venire tagliata («52 acce…»).

## 1.30.2
- Schermata di blocco: le app accanto all'orologio ora sono disposte come le scadenze in home (2×2, cerchi da 42dp, a destra, staccate da orologio e bordo), a colori e con un bordo sottile, così si vedono anche le icone con lo sfondo nero. Margini laterali uguali alla home.
- Scadenze accanto all'orologio: mostra le 4 più vicine entro una settimana (prima solo entro 3 giorni); se manca l'icona pixel usa l'emoji del prodotto.

## 1.30.1
- Le icone delle scadenze accanto all'orologio non vengono più tagliate in basso e stanno centrate rispetto alle cifre.

## 1.30.0
- **Scadenze di Dimmispensa accanto all'orologio**: a destra dell'orologio, fino a 4 cose che stanno per scadere (scadute, oggi o entro 3 giorni), in una griglia 2×2 con le icone pixel di Dimmispensa. Bordo rosso se è scaduto o scade oggi, arancione se scade domani. Un tocco dice cos'è e quando scade, tenuto premuto apre Dimmispensa. Usa il codice di Dimmispensa già inserito in Satori.
- Le icone delle notifiche in home ora sono a colori, come quelle delle app in fondo.

## 1.29.3
- Il riquadro di Opifex in home si aggiorna ogni volta che torni in home (non più ogni 5 minuti), e subito quando torni da Opifex: quello che segni fatto in Opifex si vede appena rientri. Ora mostra anche gli impegni condivisi del gruppo di famiglia.

## 1.29.2
- Schermata di blocco: tolti gli impegni di Opifex (ora sono nel riquadro della home). Restano gli eventi del calendario e i compleanni; anche il calendario «Opifex» abbonato non compare più lì. L'assistente vocale continua a leggere gli impegni di Opifex.

## 1.29.1
- Il riquadro di Opifex in home compare solo se oggi c'è almeno un impegno ancora da fare: senza impegni di oggi, o quando li hai completati tutti, sparisce.

## 1.29.0
- **Riquadro di Opifex in home**, subito sopra le 12 app, come il widget di Scriptable sull'iPhone: anelli a spicchi (da fare, in corso, fatto) con «fatti/totale» e le prime 4 cose di oggi col pallino del colore dell'importanza e l'orario. Usa il codice di Opifex già inserito in Satori, si aggiorna da solo ogni 5 minuti quando torni in home, e toccandolo apre Opifex. Si spegne in Impostazioni › Le tue app.

## 1.28.2
- Home: data, batteria e statistiche ora stanno sulla stessa riga («sabato 19 dicembre · 86% · 23m · 64 accensioni»); se lo spazio non basta, le statistiche si rimpiccioliscono un po'.

## 1.28.1
- Scegliendo un pacchetto di icone per i contatti, le immagini vengono salvate subito anche nella rubrica del telefono (Satori chiede il permesso la prima volta) e un avviso dice quanti contatti ha aggiornato.

## 1.28.0
- **Icone di un pacchetto per i contatti**: ai contatti senza foto Satori può dare un'icona a caso del pacchetto di icone che scegli (per esempio Appstrack), sempre la stessa per la stessa persona, al posto delle forme geometriche. Impostazioni › Telefono › contatti › «Immagini dei contatti senza foto». Si vedono nella rubrica di Satori e, se è acceso «Disegni per i contatti senza foto», anche come foto dei contatti (vengono rifatte da sole quando cambi).

## 1.27.0
- **Pacchetti di icone**: Satori usa le icone di un pacchetto installato (quelli fatti per Nova, ADW, Lawnchair…) per le app della home e della schermata di blocco. Si sceglie in Impostazioni › App › «Pacchetto di icone». Le app che il pacchetto non ha restano con la loro icona; l'ordine di colore si ricalcola sulle icone nuove.

## 1.26.1
- Ordine di colore più naturale: conta il colore che occupa più spazio nell'icona, come la vede l'occhio. Un'icona bianca con un puntino rosso ora sta tra le bianche, una scura con un anello colorato tra le scure. Ordine: rosso, arancione, giallo, verde, azzurro, blu, viola, rosa, poi bianche, grigie e nere.
- Home: «rubrica · strumenti · chiedi» in fondo a tutto, al centro, sotto le icone.
- Data, statistiche e orologio partono tutti dallo stesso punto a sinistra (le cifre grandi avevano un po' di spazio vuoto), e le statistiche hanno la stessa grandezza della data.

## 1.26.0
- **Nuova home**: in cima la data (con la batteria) e le statistiche, sotto l'orologio da solo (le quattro icone accanto restano solo sulla schermata di blocco).
- **Le app della home diventano icone rotonde**: fino a 12, 6 sopra e 6 sotto, alla stessa distanza, in fondo allo schermo, così sopra c'è più spazio per le notifiche. Un puntino bianco segna le notifiche nuove; tenendone premuta una le togli internet, come prima.
- **In ordine di colore**, come un arcobaleno: rosso, arancione, giallo, verde, azzurro, blu, viola, rosa, poi le icone bianche, grigie e nere. Satori guarda il colore che si vede di più in ogni icona. In Impostazioni › App: icone a colori o bianche su nero, ordine di colore o di nome.

## 1.25.1
- Parakeet si scarica molto più in fretta. Prima il telefono doveva estrarre un archivio .tar.bz2 mentre lo scaricava, e la decompressione era più lenta della rete. Ora scarica i quattro file già pronti dalla copia di sherpa-onnx su Hugging Face (670 MB, alla velocità della rete) e controlla che siano arrivati interi; solo se Hugging Face non risponde torna all'archivio.

## 1.25.0
- **Parakeet nell'assistente vocale** (facoltativo): il riconoscimento della voce di NVIDIA (Parakeet TDT 0.6B v3), sul telefono con sherpa-onnx. Capisce molto meglio di Vosk nomi e frasi lunghe, italiano e inglese insieme, con punteggiatura. Ascolta la frase intera e la scrive in un attimo (meno di mezzo secondo per una frase normale).
  - Si scarica da Impostazioni › Assistente vocale › «Scarica Parakeet» (490 MB da scaricare, 680 MB sul telefono); quando ha finito l'assistente lo usa da solo. Si torna a Vosk con un tocco, e lo si può eliminare.
  - Il modello resta in memoria solo mentre usi l'assistente, e 5 minuti dopo.
  - L'app è più grande di circa 30 MB (il motore di sherpa-onnx).

## 1.24.2
- **Nomi delle app**: a volte, dopo un riavvio notturno o un aggiornamento, l'elenco mostrava i nomi tecnici («com.tplink.iot», «app.linguanki.app»). Android in quel momento non riusciva a leggere il nome e Satori se lo ricordava così fino al riavvio successivo. Ora prova anche con il nome dell'icona e, se non ci riesce, riprova al prossimo aggiornamento della home invece di ricordarsi il nome sbagliato.

## 1.24.1
- Ricerca delle emoji più pulita: niente risultati presi solo perché la parola sta dentro un'altra («mare» in «fumare»), e solo le emoji che il telefono sa disegnare.

## 1.24.0
- **Conti alla rovescia con l'ora**, non solo il giorno (facoltativa: «tutto il giorno» se non la metti). Nelle ultime 24 ore si contano le ore fino a quell'ora («8h»), nell'ultima ora i minuti («45m»). Anche a voce: «conto alla rovescia per il volo il 3 gennaio alle 7 e 30», «countdown to the concert on January 10 at 9 pm».
- **Cerca le emoji con una parola**, in italiano o in inglese, tra quasi 1900 emoji (parole di Unicode CLDR): «mare», «aereo», «regalo», «palloncini», «party», «italia»… Escono tutte quelle adatte, da toccare. Senza ricerca: le ultime usate e una scelta pronta.
- Schermata di blocco: i conti alla rovescia si aggiornano ogni minuto.

## 1.23.0
- Conti alla rovescia sulla schermata di blocco: sotto l'orologio, piccoli e senza capsula di vetro. Per ognuno l'emoji colorata nel suo anello sottile e solo quanto manca: «7g», nelle ultime 24 ore «8h», poi «oggi».
- Emoji dei conti alla rovescia: una griglia da toccare (non serve la tastiera delle emoji), e un campo dove scrivere una parola («natale» → 🎄) o incollare un'emoji. Se al posto dell'emoji era finita una parola, viene sostituita dall'emoji giusta.

## 1.22.0
- **Conti alla rovescia in una capsula di vetro, in cima alla schermata di blocco**: per ognuno l'emoji colorata dentro il suo anello e i giorni («tra 35 giorni» se è uno solo, «16g» se sono di più), senza nomi. Tocca un'emoji per vedere nome e data per qualche secondo; tienila premuta per cambiarli.
- **Nuovo carattere: Inter**, il più simile a quello dell'iPhone (San Francisco non si può usare fuori dai dispositivi Apple). Per i testi grandi usa la versione "display", come fa l'iPhone. Si torna a quello di Android da Impostazioni › Telefono › aspetto.

## 1.21.1
- Conti alla rovescia: nell'elenco il cerchio mostra solo l'emoji (i giorni sono già grandi a destra).

## 1.21.0
- **Conti alla rovescia**, come l'app Countdown per iPhone: un giorno (viaggio, compleanno, concerto, Natale…), un'emoji e quanti giorni mancano.
  - Sulla schermata di blocco, sotto il meteo: un cerchio con l'emoji e i giorni, e intorno un anello sottile che si chiude man mano che il giorno si avvicina. Con uno solo c'è accanto il nome e la data; con più (fino a 4) sono in fila col nome sotto, e toccandone uno compare la data. Pressione lunga: si aprono per cambiarli.
  - Elenco e modifica da Strumenti o da Impostazioni › Schermata di blocco: nome, emoji (scelta da Satori in base al nome, o una tua), giorno, «ogni anno» per compleanni e anniversari, e se mostrarlo sul blocco. Quelli passati restano 30 giorni in grigio, poi spariscono.
  - A voce: «conto alla rovescia per Londra il 3 gennaio», «countdown per il compleanno di mamma il 12 marzo» (si ripete ogni anno da solo), «conta i giorni che mancano alle vacanze», «quanto manca a Natale?» (conosce anche Pasqua, Ferragosto, Capodanno…), «quali conti alla rovescia ho», «togli il conto alla rovescia di Londra». In inglese: «countdown to London on January 3rd», «how many days until Christmas». «Conto alla rovescia di 10 minuti» resta un timer.
- L'assistente non legge più ad alta voce le emoji.

## 1.20.0
(Uscita per errore col numero 1.18.0.)
- **Disegni per i contatti senza foto**: forme geometriche in bianco e nero nello stile dell'icona di Satori (pietre, cerchi nell'acqua, sabbia rastrellata, ensō, luna, orizzonte, bambù…), sempre uguali per la stessa persona. Si vedono nella rubrica di Satori, accanto ai nomi.
- Impostazioni › Telefono › «Disegni per i contatti senza foto»: li salva come foto dei contatti, così compaiono anche nell'app Telefono e in Contatti (anche per i contatti nuovi). Chi ha già una foto non viene toccato; spegnendo, Satori toglie solo i suoi disegni.

## 1.19.0
- Home: le notifiche non stanno più in un unico riquadro che scorre con i bordi sfumati. Sono tutte visibili, una sotto l'altra, separate da una linea sottile; se sono tante, la home scorre e le app vengono spinte giù.

## 1.18.1
- Tenendo premuta una notifica di WhatsApp sparisce subito del tutto (prima restava una seconda notifica con l'icona di WhatsApp da togliere a parte).

## 1.18.0
- Schermata di blocco: accanto al meteo di oggi ci sono le icone di domani, dopodomani e del giorno dopo.

## 1.17.1
- Senza notifiche il riquadro in home sparisce del tutto (prima diceva «tutto letto ✓»).

## 1.17.0
Revisione e pulizia.
- **Pomodoro con schermo nero**: quando parte, si apre da solo lo schermo nero con l'ora e i minuti che mancano (anche sopra la schermata di blocco). Tieni premuto 2 secondi per uscire: il pomodoro continua. La durata si sceglie in Impostazioni › Concentrazione. Tolta la modalità IPERZEN (e il suo link in home).
- Tolti: riepilogo serale delle 21, profilo Svago, routine dell'assistente, Whisper (resta Vosk, più veloce: i 190 MB del modello vengono liberati), e dal pannello Strumenti torcia, assistente vocale, wi-fi, bluetooth e rete mobile.
- **Impostazioni riorganizzate**: una pagina con sei sezioni (Telefono, Schermata di blocco, App, Concentrazione, Assistente vocale, Le tue app), ognuna con il suo riassunto; dentro, voci raggruppate. Tolto il testo di prova di Curve.
- **Notifiche in home più belle**: un unico pannello scuro con bordo sottile, righe separate da una linea, foto rotonde o icona dell'app in bianco e nero, pillola col numero di messaggi, nome dell'app accanto all'ora, «tutto letto ✓» quando non c'è niente.
- **Assistente: circa 5600 frasi nuove** (italiano e inglese) capite: cortesie davanti e dietro («ti dispiace…», «fammi un favore…», «… adesso»), giri di parole («mettimi in contatto con…», «manda a Marco un messaggio che…», «puntami la sveglia…», «non farmi dimenticare di…», «domani mattina», «cronometrami…»), musica, ora e data, meteo, percentuali e radici, «get mom on the phone», «wake me at seven tomorrow»… In tutto 7649 frasi di prova, tutte capite.

## 1.16.1
- Schermata di blocco: la linea del sole sta accanto alla data, sulla stessa riga.
- Il meteo di domani è solo un'icona, accanto a quello di oggi.

## 1.16.0
- Schermata di blocco: alba e tramonto diventano una **linea orizzontale in alto a destra**, sopra la data. Va dal crepuscolo civile del mattino (inizia a far chiaro) alla fine del crepuscolo civile della sera (diventa buio): i crepuscoli sono tratteggiati, la luce piena continua, il pezzo già passato più chiaro e il sole è il punto di adesso. Sopra alba e tramonto, sotto (più piccoli) chiaro e buio; dopo il buio mostra domani.
- Gli orari del sole e dei crepuscoli sono calcolati sul telefono dalla posizione della città del meteo (niente rete).

## 1.15.1
- Arco del sole più largo e morbido; la nuvola del "poco nuvoloso" non viene più tagliata in basso.

## 1.15.0
- Schermata di blocco: la data (e la batteria) sopra l'orologio.
- Meteo con un piccolo disegno a linee (sole, luna di notte, nuvole, pioggia, neve, temporale, nebbia), anche per domani.
- Alba e tramonto come un arco: il sole si muove lungo l'arco durante il giorno; dopo il tramonto mostra gli orari di domani.
- Torcia: cerchio in basso a destra, si accende e spegne con un tocco senza sbloccare. Il pomodoro, quando c'è, passa in basso a sinistra.

## 1.14.1
- Nomi capiti meglio: confronto "come suona" (doppie, h, k/j/y…) e, se non trova il contatto, prova a unire la preposizione al nome («alla Cina» → Aleccina).
- Nel suggerimento a Whisper vanno per primi i nomi delle persone con cui parli di più (chi ti scrive su WhatsApp, chi chiami o a cui scrivi con l'assistente).
- «Manda un messaggio a Marco» senza testo: chiede «Cosa scrivo a Marco?» e ascolta (prima rispondeva «A chi lo mando?»).
- Risposte alle domande dell'assistente solo in italiano: «WhatsApp» non diventa più «what's up» (e capisce anche «uozzap», «watsap», «un messaggio normale», «esse emme esse»…).

## 1.14.0
- **L'IA cerca su internet** quando servono informazioni recenti (ultimi album, risultati, notizie, chi ricopre un ruolo adesso): scrive «CERCA: …», Satori cerca, l'IA legge i risultati e risponde lei sul telefono. Fuori va solo la ricerca. Senza chiavi usa Wikipedia; con una chiave Brave Search o Tavily (Impostazioni › Assistente › Ricerca su internet per l'IA) cerca su tutto il web. Si può spegnere.
- **Parole straniere con la pronuncia giusta**: l'IA mette le parole in altre lingue tra tag (<en>dog</en>) e la voce le dice in quella lingua, se il motore vocale ha una voce per quella lingua (altrimenti le legge in italiano). Le frasi dell'IA ora vanno in coda una dopo l'altra, senza interrompersi.

## 1.13.0
- IA più leggera: Qwen3 4B Instruct 2507 in **Q4_K_M** (circa 2,5 GB) al posto della Q8 da 4,3 GB, circa il doppio più veloce.
- I pesi vengono riordinati per le istruzioni int8 del processore (i8mm): risposte e lettura della domanda più rapide.
- Il modello vecchio si cancella da solo quando scarichi quello nuovo (o con «Elimina il modello vecchio» nelle Impostazioni).

## 1.12.2
- IA più veloce: le istruzioni fisse vengono calcolate una volta sola e salvate su file (la prima domanda dopo l'apertura non deve più ricalcolarle). Istruzioni più corte e più chiare; risposte più brevi e meno "creative".
- L'IA si carica solo quando serve, così non rallenta il riconoscimento della voce mentre parli.
- Whisper usa solo i 4 core veloci (prima 6, compresi quelli lenti che frenavano gli altri).
- Sotto la risposta compare quanto ci ha messo l'IA, per capire dove si perde tempo.

## 1.12.1
- Nomi puliti: le emoji nei nomi della rubrica non compaiono più in Satori (contatti, notifiche in home e sulla schermata di blocco, risposte, compleanni, assistente vocale). La rubrica del telefono resta com'è.

## 1.12.0
- **Intelligenza artificiale sul telefono**: Qwen3 4B Instruct 2507 (Q8_0, circa 4,3 GB) con llama.cpp, tutto offline. Si scarica da Impostazioni › Assistente (solo Wi-Fi o anche coi dati; continua anche a Satori chiuso).
  - Quando le regole non capiscono una frase, la passa all'IA: se è un'azione detta con parole diverse («fammi sapere tra mezz'ora di girare l'arrosto») la traduce in un comando di Satori; altrimenti risponde a voce in due o tre frasi, iniziando a parlare appena la prima frase è pronta.
  - Domanda diretta: «ehi IA, …», «chiedi all'intelligenza artificiale …», «ask the AI …». Ricorda le ultime 3 domande per qualche minuto («e perché?»).
  - Si prepara quando apri l'assistente e libera la memoria 5 minuti dopo che lo chiudi.
- whisper.cpp e llama.cpp ora usano la stessa ggml (quella di llama.cpp, versione in `app/src/main/cpp/LLAMA_VERSION`).
- Android minimo: 8.0 (serve a llama.cpp).

## 1.11.0
- Assistente collegato alle tue app:
  - **Opifex**: «cose da fare», «qual è il mio focus», «segna come fatta la lavatrice» (se ce n'è più d'uno simile chiede quale). Usa il codice di Opifex che Satori ha già.
  - **Dimmispensa**: «cosa scade in frigo?», «cosa sta per scadere?». Serve il codice creato in Dimmispensa › Impostazioni › Assistente vocale Satori.
  - **Salvadanaio**: «quanto ho speso?», «quanto mi resta?», «quanto posso spendere oggi?»; «segna 12 euro di pizza» apre Nuova spesa già compilata. Si collega con nome e codice segreto di Salvadanaio (Satori tiene solo l'accesso).
  - **Linguanki**: «parola del giorno» (anche «in tedesco», «in giapponese») e «fammi un quiz di cinese»: dice la parola con la voce della lingua, tu rispondi in italiano, 5 domande, «basta» per smettere. Serve il codice copiato da Linguanki › Impostazioni.
- **Routine**: in Impostazioni scrivi «nome: frase; frase» e di' «routine nome» (o solo il nome). Già pronte «mattina» e «sera».
- **Messaggi in cuffia** (da attivare in Impostazioni): con le cuffie collegate legge i messaggi nuovi abbassando la musica; non in chiamata né in Non disturbare.
- La voce può dire parole in altre lingue se il motore vocale ha quella lingua (altrimenti dice la lettura, es. il pinyin).

## 1.10.0
- Assistente: conversazione. Quando ti fa una domanda («Chi chiamo: Marco Rossi o Marco Bianchi?», «WhatsApp o SMS?», «Quale app?», «Quale numero?») la dice a voce e poi riascolta da solo una volta: rispondi «il secondo», «Bianchi», «SMS», «sì» o «no».
- Chiamate: dopo «Chiamo Marco» ascolta per un attimo: «no» / «annulla» la ferma, «sì» chiama subito, silenzio = chiama.
- Seguiti entro due minuti: «che tempo fa?» → «e domani?»; «cosa ho oggi?» → «e dopodomani?»; «100 euro in dollari» → «e in sterline?». Anche in inglese.
- Il microfono non resta mai acceso: riascolta solo subito dopo una domanda, finita la voce.

## 1.9.0
- **Whisper nell'assistente**: il riconoscimento vocale ora può usare Whisper (whisper.cpp, tutto sul telefono): molto più preciso su nomi e frasi lunghe, capisce **italiano e inglese con un solo modello** (sceglie da solo la lingua) e conosce i nomi dei tuoi contatti preferiti. Il modello (circa 190 MB) si scarica una volta sola dal link in basso nella schermata dell'assistente. Capisce da solo quando hai finito di parlare; mentre parli il «●» segue la voce, poi «sto capendo…» per un paio di secondi.
- Vosk resta come versione leggera: si sceglie in Impostazioni › «Riconoscimento vocale».
- Le regole capiscono anche il testo scritto da Whisper: «7:30», «12,5 €», «$50», «5 × 3», «+39 347…».
- L'APK è solo per telefoni a 64 bit (come il Pixel).

## 1.8.0
- **Fasce orarie nelle Statistiche**: nuova sezione «quando l'hai usato di più» con un grafico a 24 barrette (una per ora, le più usate in bianco pieno) e le fasce più intense della giornata, per esempio «tra le 21 e le 23 · 1h 5m». Le ore vengono salvate insieme alla copia del giorno, così restano anche per i giorni passati.
- **«Buonanotte»**: il briefing della sera ora dice anche in che fascia hai usato di più il telefono.

## 1.7.2
- **Assistente vocale**: un piccolo bip quando inizia ad ascoltare.
- **Pagamenti Curve → Salvadanaio**: aprendo Salvadanaio da Satori (o dalla notifica di Curve) si apre «Nuova spesa» con **solo l'importo** (e la data) già scritti; cosa, categoria e il resto li completi tu. Niente più movimenti "da confermare". Se ci sono più pagamenti, arrivano uno alla volta.

## 1.7.1
- **Tocco sul lettore musicale** (schermata di blocco): sblocca e apre l'app che sta suonando, direttamente sul brano se l'app lo permette. I comandi e la barra di avanzamento funzionano come prima.

## 1.7.0
- **Avviso sulle app che distraggono**: dopo 10 minuti di fila su Instagram, TikTok, YouTube e simili compare una schermata «Sei su … da 10 minuti» con «Basta, chiudi» (torna alla home) o «ancora 5 minuti». Durante un pomodoro o con IPERZEN quelle app non si aprono proprio. Le app si scelgono in Impostazioni › «Quali app» (la prima volta Satori propone quelle tipiche già installate); il tempo si cambia (5–45 minuti). Usa il servizio di accessibilità di Satori, lo stesso del doppio volume giù: vede solo il nome dell'app in primo piano, non legge lo schermo.
- **Lettore musicale**: più compatto (una riga con copertina, titolo e comandi; sotto la barra con i tempi), più vicino ai bordi, **in fondo alla schermata di blocco**. Tolto dalla home.
- **Schermata di blocco**: accanto alle notifiche c'è l'**icona dell'app in bianco e nero** al posto del nome.
- **Tolto il tema terminale**: Satori ha un solo tema, bianco e nero. Via anche i suoi caratteri (APK più leggero).

## 1.6.0
- **Lettore musicale nuovo, stile "glass"** (tema classico, home e schermata di blocco): vetro smerigliato con la copertina sfocata dietro, bordo e riflesso di luce, titolo che scorre se è lungo, **barra di avanzamento** con tempo trascorso e mancante (si trascina per spostarsi nel brano), tasto play in un disco di vetro. Si aggiorna da solo mentre la guardi. Il tema terminale tiene il suo riquadro.

## 1.5.0
- **Briefing del mattino**: «buongiorno» (o «riepilogo», «cosa mi aspetta oggi») → ora, meteo di oggi, impegni e chi ti ha scritto.
- **Briefing della sera**: «buonanotte» (o «vado a letto») → quanto hai usato il telefono oggi, a che ora suona la sveglia, meteo e impegni di domani; attiva il non disturbare.
- **Note dirette in Opifex**: «annota…», «segna…», «prendi nota che…», «aggiungi il latte alla lista della spesa», «ricordami di…» (senza un orario) vanno dritte in Opifex, che le ordina con Gemini. Usa lo stesso codice di Opifex già impostato in Satori.
- **Wikipedia a voce**: «chi era…», «cos'è…», «parlami di…», «quando è nato…», «cosa significa…» → le prime frasi della voce di Wikipedia, lette ad alta voce.
- **Cambi e conversioni**: «quanti dollari sono 50 euro», «quanto vale la sterlina» (tassi BCE da Frankfurter), «10 miglia in chilometri», «30 gradi in fahrenheit», «3 tazze in millilitri», «100 km orari in miglia orarie»… Anche in inglese.
- Test automatico ora su oltre 2000 frasi.

## 1.4.0
- **L'assistente capisce anche l'inglese**: un secondo modello vocale (circa 40 MB, si aggiunge con un tocco dalla schermata dell'assistente) ascolta insieme all'italiano; vince l'interpretazione più sensata. Le risposte restano in italiano. Si spegne da Impostazioni › «L'assistente capisce anche l'inglese».
- **Molte più frasi** (provate con un test automatico su oltre 1800 frasi, italiano e inglese): sinonimi per chiamate, messaggi, timer, sveglie, app e musica; si può dire il numero di telefono a voce.
- **Comandi nuovi**: «ricordami di comprare il latte alle 6» / «ricordami tra 10 minuti di girare la pasta», «ferma il timer», «annulla la sveglia», «accendi/spegni la torcia», «attiva il non disturbare», «quanta batteria ho», «leggi i messaggi», «quanto fa 12 per 3», «testa o croce», «tira un dado», «numero a caso tra 1 e 10», «portami alla stazione» (app di mappe), «scatta una foto», «avvia il pomodoro», saluti e «grazie».

## 1.3.1
- Il suggerimento per la voce ora indica solo SherpaTTS: RHVoice non ha voci italiane.

## 1.3.0
- **L'assistente risponde a voce**: dice cosa sta facendo («Chiamo Mario Rossi», «Timer di 5 minuti avviato», «Chi chiamo?»…). Usa la sintesi vocale del telefono: su GrapheneOS va installata una voce italiana (per esempio RHVoice o SherpaTTS); se manca, l'assistente lo spiega e porta alle impostazioni giuste. Si spegne da Impostazioni › «Risposte a voce dell'assistente».
- **Nuove domande**: «che ore sono», «che giorno è», «che tempo fa (domani)», «piove domani?», «che impegni ho oggi/domani» (calendario e Opifex).

## 1.2.1
- **Statistiche dei giorni passati non più a zero**: Android a volte non restituisce il dettaglio dei giorni precedenti. Ora Satori salva una copia di ogni giorno (a ogni spegnimento dello schermo) e, se manca, usa i totali giornalieri che Android conserva più a lungo e i suoi contatori di accensioni e sblocchi.
- **Contano solo i giorni da quando Satori è sul telefono**: niente più giorni a zero prima dell'installazione nel grafico e nella media. La media non include oggi (che non è finito).

## 1.2.0
- **Doppio tocco su volume giù** apre l'assistente vocale (a schermo acceso). Si attiva da Impostazioni di Satori › «Attiva il doppio tocco su volume giù» (è un servizio di accessibilità che guarda solo quel tasto). Il primo tocco abbassa il volume come sempre, il secondo no, e il volume torna com'era.
- Nelle Impostazioni, spiegato meglio come far aprire l'assistente al tasto di accensione tenuto premuto invece del menu di spegnimento.

## 1.1.0
- **Assistente vocale** (tieni premuto il tasto di accensione, oppure Strumenti › assistente vocale). Capisce l'italiano **senza internet e senza Google**: il modello vocale (circa 48 MB) si scarica una volta sola al primo uso.
  - «chiama mamma», «telefona a Mario Rossi» → chiama dopo 2 secondi e mezzo (in tempo per annullare); se ci sono più contatti o più numeri, li mostra.
  - «scrivi a Marco che arrivo tra dieci minuti», «manda un whatsapp a Giulia che…», «manda un sms a Luca dicendo…» → apre WhatsApp o gli SMS col testo già scritto, manca solo il tocco su invia.
  - «timer di 5 minuti», «avvisami tra un quarto d'ora», «sveglia alle 7 e mezza», «sveglia stasera alle dieci».
  - «apri Opifex», «apri Dimmispensa» (anche se la voce lo spezza in due parole).
  - Musica: «pausa», «continua», «prossima», «precedente», «alza/abbassa il volume». Se non c'è un lettore attivo, «continua» riprende l'ultima app che suonava.
- L'assistente vocale diventa la scelta predefinita del tasto assistente (si può tornare a Box, Dicio o "chiedi" dalle Impostazioni).

## 1.0.2
- **"apri app" e tocco sulle notifiche**: prima si usa la scorciatoia della conversazione (WhatsApp ne ha una per chat; Satori, come launcher, la può sempre aprire), poi il tocco normale della notifica, poi l'app. Prima su alcune chat si tornava in home.

## 1.0.1
- **"apri app" dalla risposta rapida** ora apre davvero la chat: da Android 14 l'apertura dalla notifica va permessa esplicitamente, altrimenti il sistema la blocca in silenzio.

## 1.0.0
- Prima versione con numero "vero" (prima le versioni erano solo il numero della build, fino alla 51).
- **Notifiche in home ridisegnate**: foto della persona che ti scrive (es. il contatto WhatsApp) con la piccola icona dell'app nell'angolo; se la notifica non ha una foto, l'icona dell'app su base nera. Nome e ora sulla stessa riga, numero di messaggi accanto all'ora, testo più leggero.
- Riassunto di quello che c'era già: launcher minimale con notifiche WhatsApp, schermata di blocco (meteo con modello italiano e settimana, alba e tramonto, compleanni, impegni di Opifex e calendario, musica, AirPods, pomodoro, 4 app accanto all'orologio), temi classico e terminale, IPERZEN, pausa, statistiche detox, app senza internet, "chiedi" con Google, LocalSend, assistente digitale, pagamenti Curve verso Salvadanaio.
