# Satori: guida per tenerla in vita

Il launcher Android minimale. Funzioni e uso sono nel [README](README.md), le regole per il codice in [CLAUDE.md](CLAUDE.md).

## Com'è fatta
- **App Android in Java** (`app/src/main/java/it/chobady/satori/`), senza server e senza Firebase propri.
- I collegamenti con Opifex, Dimmispensa, Salvadanaio e Linguanki sono in `Collegamenti.java`: se cambia l'indirizzo di una di quelle app, va cambiato anche in Satori.
- L'APK lo compila GitHub a ogni commit su `main` e lo pubblica nelle **Releases**; Satori lo trova da solo.

## I tuoi dati e il backup
Impostazioni di Satori → backup → **Salva un backup**. Fallo prima di cambiare telefono o di disinstallare. Il file è cifrato con una password che scegli tu: **se la perdi, il backup non si apre più.**

## Modificarla e pubblicarla
Modifica i file, **alza il numero nel file `VERSION`**, aggiungi una riga in cima a `CHANGELOG.md` e fai commit su `main`. Dopo qualche minuto controlla in **Actions** che «Build APK» sia verde: se è rosso non esce nessuna versione e sul telefono resta quella che funziona.

## Chiavi e variabili
Nessun secret su GitHub. Nel telefono: codice di cattura di Opifex, codice Satori di Dimmispensa, accessi di Salvadanaio e Linguanki.

## Se qualcosa non va
- **«Build APK» rosso senza che tu abbia cambiato niente:** la compilazione scarica sherpa-onnx e llama.cpp alle versioni scritte in `app/SHERPA_VERSION` e `app/src/main/cpp/LLAMA_VERSION`; rilancia, poi leggi quale passo fallisce.
- **Non trova gli aggiornamenti:** il repo deve restare **pubblico**.
- **Non legge più una delle tue app:** rimetti il codice o l'accesso nelle impostazioni di Satori.
- **Firma:** la chiave `app/satori-debug.jks` è nel repo. Non cancellarla: senza, gli aggiornamenti non si installano sopra.

## Tornare indietro se un aggiornamento rompe tutto
Android non accetta una versione più vecchia sopra una più nuova. Conviene annullare la modifica su GitHub (apri il commit → **Revert**), alzare `VERSION` e lasciare che esca una build nuova con il codice di prima.
Se Satori non si apre proprio, imposta il launcher di sistema da Impostazioni → App → App predefinite.

## Se chiedi aiuto a un'IA (Claude gratuito o altre)
Apri una chat nuova, allega questo file più i file che c'entrano col problema e scrivi, per esempio:

> Questa è la mia app Satori. Leggi MANUTENZIONE.md. Il problema è: … (cosa faccio, cosa succede, cosa mi aspettavo).
> Fai la modifica più piccola possibile e dammi il file completo da incollare, senza cambiare altro.

Poi su GitHub: apri il file → matita (✏️) → incolla → **Commit changes**. Dopo qualche minuto Satori propone l'aggiornamento.
Non incollare mai in chat password, file di chiavi o il contenuto delle variabili di Vercel.
