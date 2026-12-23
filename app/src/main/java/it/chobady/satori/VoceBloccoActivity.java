package it.chobady.satori;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

/**
 * L'assistente sopra la schermata di blocco. È una schermata a parte (non VoceActivity) così una conversazione
 * fatta a telefono sbloccato non può mai ricomparire quando lo blocchi. Quando non si vede più, si chiude.
 */
public class VoceBloccoActivity extends VoceActivity {

    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable chiudi = () -> { if (!isFinishing()) finish(); };

    @Override protected void onCreate(Bundle b) { super.onCreate(b); }

    @Override protected void onStart() { super.onStart(); h.removeCallbacks(chiudi); }

    // un attimo di tolleranza: accendendo lo schermo Android può fermare e riavviare la schermata
    @Override protected void onStop() { super.onStop(); h.postDelayed(chiudi, 1200); }
}
