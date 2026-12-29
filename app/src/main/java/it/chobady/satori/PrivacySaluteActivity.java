package it.chobady.satori;

import android.os.Bundle;
import android.widget.LinearLayout;

/** Android la apre quando chiedi perché Satori vuole leggere i dati di attività. */
public class PrivacySaluteActivity extends Base {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout col = column();
        col.addView(text("Dati di attività", 28, Prefs.FG, Prefs.THIN));
        col.addView(space(14));
        col.addView(text("Satori legge passi, distanza, calorie attive e allenamenti solo per disegnare le quattro linee intorno all'ora nella schermata di blocco.\n\nI dati restano su questo telefono: non vengono inviati a nessuno, non finiscono nel backup e Satori non li modifica. Puoi togliere il permesso quando vuoi.", 16, Prefs.FG, Prefs.LIGHT));
        setContentView(col);
    }
}
