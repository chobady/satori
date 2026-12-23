package it.chobady.satori;

import android.app.Application;

/** All'avvio di Satori: carica i caratteri prima di qualsiasi schermata. */
public class SatoriApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        EmojiFont.avvio(this);
        Prefs.caratteri(this);
    }
}
