package it.chobady.satori;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class OpifexOroTest {
    private static boolean oro(String json) throws Exception { return OpifexWidget.completa(new JSONObject(json), "2026-12-29"); }

    @Test public void doroComeInOpifex() throws Exception {
        assertTrue(oro("{\"today\":\"2026-12-29\",\"total\":3,\"done\":3,\"focus\":[],\"next\":[]}"));
        // un "prima possibile" ancora aperto non spegne l'oro
        assertTrue(oro("{\"today\":\"2026-12-29\",\"total\":3,\"done\":3,\"next\":[{\"title\":\"Comprare il tubo\"}]}"));
        assertFalse(oro("{\"today\":\"2026-12-29\",\"total\":3,\"done\":2,\"next\":[]}"));
        assertFalse(oro("{\"today\":\"2026-12-29\",\"total\":0,\"done\":0,\"next\":[]}"));
        assertFalse(oro("{\"today\":\"2026-12-28\",\"total\":3,\"done\":3,\"next\":[]}")); // è di ieri
    }
}
