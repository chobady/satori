package it.chobady.satori;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;

import java.util.Set;

/**
 * App senza internet. GrapheneOS ha l'interruttore "Rete" per ogni app, ma solo il sistema può
 * cambiarlo. Qui si usa una VPN locale che non va da nessuna parte: il traffico delle app scelte
 * entra nella VPN e viene buttato via. Le altre app non passano dalla VPN e non cambiano nulla.
 */
public class NetBlock extends VpnService {

    private static final String STOP = "stop";
    private static volatile ParcelFileDescriptor tun;

    static boolean running() { return tun != null; }

    /** Ridà internet a tutte le app e spegne la VPN. */
    static void stopAll(Context c) {
        Prefs.setNetBlocked(c, new java.util.HashSet<>());
        try { c.startService(new Intent(c, NetBlock.class).setAction(STOP)); } catch (Exception ignored) { }
    }

    /** Applica l'elenco salvato: avvia, aggiorna o ferma la VPN. Serve il consenso già dato. */
    static void apply(Context c) {
        Intent i = new Intent(c, NetBlock.class);
        if (Prefs.netBlocked(c).isEmpty()) i.setAction(STOP);
        try { c.startService(i); } catch (Exception ignored) { }
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && STOP.equals(i.getAction())) {
            close();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (Prefs.netBlocked(this).isEmpty()) { close(); stopSelf(); return START_NOT_STICKY; }
        if (!establish()) { stopSelf(); return START_NOT_STICKY; }
        return START_STICKY;
    }

    private synchronized boolean establish() {
        Set<String> pkgs = Prefs.netBlocked(this);
        Builder b = new Builder()
                .setSession("Satori · app senza internet")
                .addAddress("10.215.173.1", 32)
                .addRoute("0.0.0.0", 0);
        try { b.addAddress("fd00:5a70:1::1", 128).addRoute("::", 0); } catch (Exception ignored) { }
        int n = 0;
        for (String p : pkgs) {
            if (p.equals(getPackageName())) continue;
            try { b.addAllowedApplication(p); n++; } catch (PackageManager.NameNotFoundException ignored) { }
        }
        if (n == 0) { close(); return false; }
        if (Build.VERSION.SDK_INT >= 29) b.setMetered(false);
        ParcelFileDescriptor fresh;
        try { fresh = b.establish(); } catch (Exception e) { fresh = null; }
        if (fresh == null) { close(); return false; } // consenso VPN non dato (o tolto)
        ParcelFileDescriptor old = tun;
        tun = fresh;
        if (old != null) try { old.close(); } catch (Exception ignored) { }
        // Nessuno legge i pacchetti: restano in coda e vengono scartati, le connessioni dell'app falliscono.
        // (Prima c'era un thread che li leggeva: teneva aperta la VPN anche dopo averla spenta.)
        return true;
    }

    private static synchronized void close() {
        ParcelFileDescriptor t = tun;
        tun = null;
        if (t != null) try { t.close(); } catch (Exception ignored) { }
    }

    @Override
    public void onRevoke() {
        // VPN tolta dalle impostazioni o presa da un'altra app: le app tornano online
        Prefs.setNetBlocked(this, new java.util.HashSet<>());
        close();
        stopSelf();
        super.onRevoke();
    }

    @Override
    public void onDestroy() {
        close();
        super.onDestroy();
    }
}
