# Satori

> Per tenerla in vita (backup, aggiornamenti, guasti): **[MANUTENZIONE.md](MANUTENZIONE.md)**.

Launcher Android minimale per un telefono "detox": ora, data, batteria, i messaggi (soprattutto WhatsApp) e massimo 8 app, solo testo, bianco su nero.

## Come ottenere l'APK (senza installare niente sul PC)

1. Crea un repo vuoto su GitHub (es. `chobady/satori`) e carica questa cartella:
   ```
   git init && git add . && git commit -m "Satori"
   git branch -M main
   git remote add origin https://github.com/chobady/satori.git
   git push -u origin main
   ```
2. GitHub Actions compila da solo (circa 3–4 minuti). Ogni push crea una nuova **Release** con `Satori.apk`.
3. Sul vecchio Android apri `github.com/chobady/satori/releases`, scarica `Satori.apk` e installalo (consenti "installa app sconosciute" al browser).

In alternativa: apri la cartella con Android Studio → Run.

## Primo avvio

1. Premi il tasto Home → scegli **Satori** → "Sempre".
2. Tocca il riquadro in alto per dare l'**accesso alle notifiche**.
3. **Tieni premuto l'orologio** per aprire le impostazioni: scegli le app della home (HOME) e quali app possono mostrarti le notifiche (AVVISI). Di base: Telefono, Messaggi, WhatsApp e Fotocamera.

## Uso

- **rubrica** (in basso): cerca un contatto o scrivi un numero → chiama, WhatsApp o SMS. Chi non ha una foto ha un disegno geometrico in bianco e nero, sempre uguale; da Impostazioni › Telefono si può salvarlo come foto del contatto.
- **strumenti** (in basso): conti alla rovescia, LocalSend, meteo della settimana, non disturbare, luminosità, volume, sveglie.
- **conti alla rovescia**: un giorno, un'emoji e i giorni che mancano, in cerchio sulla schermata di blocco (fino a 4). Si creano da Strumenti o a voce («conto alla rovescia per Londra il 3 gennaio», «quanto manca a Natale?»).
- Le barre di sistema sono nascoste: scorri dal bordo per rivederle un attimo. Si può cambiare nelle impostazioni.
- Nelle impostazioni: "Sfondo nero" rende nera anche la schermata di blocco.

- Tocca un messaggio → si apre la chat su WhatsApp.
- Tieni premuto un messaggio → lo archivi.
- Un pallino `•` accanto a un'app vuol dire che ci sono notifiche.
- Il tasto Indietro in home non fa nulla, non c'è un elenco di tutte le app: è voluto.

## Rispondere ai messaggi e musica

- Tocca un messaggio in home: lo leggi per intero e puoi **rispondere** (o segnarlo come letto) senza aprire WhatsApp.
- Se stai ascoltando musica (Apple Music, Spotify…), in cima alla home compare un mini lettore: indietro, pausa/play, avanti. Tocca il titolo per aprire l'app.

## Statistiche

Sotto la data compare "oggi 1h 12m · 23 accensioni": toccala per le statistiche complete (tempo schermo, app più usate, ultimi 7 giorni, accensioni e sblocchi). Google Maps di base non viene contata; tieni premuta un'app nella lista per contarla o non contarla. Serve il permesso "Accesso ai dati di utilizzo". I dati restano sul telefono.

## Emoji monocromatiche

Satori disegna le emoji in bianco e grigio, come il testo, con il font Noto Emoji di Google (SIL Open Font License, scaricato durante la compilazione). Si può disattivare nelle impostazioni.

## Pausa da Satori

In *strumenti → metti in pausa satori*: ricopia una frase identica (niente incolla) e per 5 minuti il tasto Home apre il launcher di sistema. Ogni pausa della stessa giornata aggiunge una frase in più (fino a 5). Se esci a metà, si ricomincia. Allo scadere Satori torna da solo; dalla notifica puoi tornare subito. Le pause del giorno compaiono nelle statistiche.

## App fondamentali accanto all'orologio

Opifex, Dimmispensa e Salvadanaio compaiono come icone su base nera accanto all'orologio (il disegno dell'icona senza lo sfondo colorato). Le notifiche di Opifex sono attive di base e stanno in cima, subito dopo WhatsApp. Nelle impostazioni, la colonna ★ sceglie quali app mettere accanto all'orologio (max 4).

## Scorciatoie, meteo e calendario

- Tocca l'orologio per aprire il calendario (serve un'app calendario, es. Etar: GrapheneOS non ne include una); tienilo premuto per le impostazioni.

- Tieni premuta un'icona accanto all'orologio: **Opifex** → pensiero veloce (va all'indirizzo di cattura di Opifex, serve il codice CAPTURE_TOKEN una volta); **Dimmispensa** → aggiungi prodotti o aggiungi alla lista della spesa; **Salvadanaio** → si apre direttamente la sua finestra "nuova spesa".
- **Impegni di Opifex nel calendario**: impostazioni → "Impegni di Opifex nel calendario" apre l'abbonamento in ICSx5 (F-Droid). Il calendario è in sola lettura (`/api/feed` di Opifex, chiave derivata dal codice di cattura) e lo vedono Etar e la schermata di blocco.
- **Schermata di blocco**: meteo (Open-Meteo, gratuito, senza account; la città si sceglie nelle impostazioni) e prossimo impegno del calendario del telefono.

## Domanda veloce

"chiedi" nella barra in basso: una ricerca (DuckDuckGo lite, solo testo) in una finestra senza indirizzo, schede o cronologia. Al massimo 3 pagine e 5 minuti, poi si chiude e cancella tutto. Social, video e siti di notizie non si aprono.

## Pomodoro

Il pomodoro in basso a sinistra nella schermata di blocco: schermo nero con l'ora e i minuti che mancano, Non disturbare, e le app che distraggono non si aprono. Tieni premuto lo schermo nero 2 secondi per tornare alla schermata di blocco (il pomodoro continua). La durata si sceglie in Impostazioni › Concentrazione.

## Aggiornamenti automatici

Satori controlla da solo le Release di questo repo, al massimo ogni 3 ore. Quando c'è una versione nuova, in home compare "aggiornamento disponibile": basta un tocco. La prima volta Android chiede di permettere a Satori di installare app. Il repo deve essere **pubblico**, altrimenti Satori non lo vede.

## Schermata di blocco

Quando spegni lo schermo, Satori mette la sua schermata nera sopra quella di sistema: ora, data, batteria e chi ti ha scritto. Scorri in su per sbloccare. Serve il permesso "Mostra sopra altre app". Per evitare due blocchi uno sopra l'altro, imposta il blocco schermo di sistema su "Scorrimento" o "Nessuno". Durante le chiamate non compare.

## Perché i messaggi WhatsApp si vedano

- In WhatsApp → Impostazioni → Notifiche, lascia attive le notifiche dei messaggi (e dei gruppi se ti servono).
- In Android, le notifiche di WhatsApp non devono essere disattivate.
- Su alcuni telefoni (Xiaomi, Huawei, Samsung vecchi) escludi Satori dal risparmio energetico, altrimenti il sistema può staccare l'accesso alle notifiche.

## Per un detox più forte

- Opzioni sviluppatore → Simula spazio colore → **Monocromia** (schermo in scala di grigi).
- Disattiva o disinstalla le app che non vuoi più (Impostazioni → App → Disattiva).
