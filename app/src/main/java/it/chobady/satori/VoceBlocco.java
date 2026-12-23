package it.chobady.satori;

/**
 * Cosa può fare l'assistente a telefono bloccato. Chiunque può avere in mano il telefono:
 * passa solo quello che non mostra e non cambia niente di tuo. Un comando nuovo, se non è in elenco, chiede lo sblocco.
 */
final class VoceBlocco {

    enum Permesso { LIBERO, CUFFIE, SBLOCCO }

    private VoceBlocco() { }

    static Permesso di(Voce.Tipo t) {
        switch (t) {
            case TIMER: case TORCIA: case BATTERIA: case NON_DISTURBARE: case POMODORO:
            case ORA: case DATA: case METEO: case CALCOLO: case CONVERTI: case WIKI:
            case MONETA: case DADO: case CASUALE: case SALUTO: case GRAZIE:
            case PLAY: case PAUSA: case AVANTI: case INDIETRO: case VOLUME_SU: case VOLUME_GIU:
            case NOTA:       // aggiunge un pensiero a Opifex, non legge niente
            case SCADENZE:   // yogurt e banane
            case LINGUA_PAROLA: case LINGUA_QUIZ:
            case AI: case BOH: // l'IA non conosce i tuoi dati; se propone un'azione, ripassa da qui
                return Permesso.LIBERO;
            case LEGGI_MESSAGGI: case BRIEFING: case IMPEGNI: case DA_FARE:
                return Permesso.CUFFIE;
            default:
                return Permesso.SBLOCCO;
        }
    }
}
