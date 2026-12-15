package it.chobady.satori;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * LocalSend dentro Satori (Strumenti › localsend). Finché è aperta, il telefono è visibile
 * come "Satori" agli altri LocalSend della stessa rete: riceve file (in Download/Satori)
 * e testi, e invia file o testo a un dispositivo trovato. Si può anche condividere un file
 * verso Satori da qualsiasi app.
 */
public class LocalSendActivity extends Base implements LocalSend.Listener {

    private static final int REQ_PICK = 51;

    private LocalSend ls() { return LocalSendService.ls; }
    private LinearLayout deviceBox, logBox;
    private TextView status;
    private final List<LocalSend.Outgoing> pending = new ArrayList<>();
    private LocalSend.Device pickFor;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LocalSendService.start(this); // il ricevitore vive nel servizio: resta acceso anche a schermo spento

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Prefs.BG);
        scroll.setFillViewport(true);
        LinearLayout col = column();
        scroll.addView(col);

        col.addView(text("LocalSend", 30, Prefs.FG, Prefs.THIN));
        TextView sub = text("Il telefono si chiama «Satori» per LocalSend sul Mac (stessa rete Wi-Fi o hotspot del telefono) "
                + "e resta visibile per 15 minuti, anche a schermo spento. I file ricevuti vanno in Download/Satori.", 13, Prefs.DIM, Prefs.LIGHT);
        sub.setPadding(0, dp(6), 0, 0);
        col.addView(sub);

        status = text("", 14, Prefs.FG, Prefs.LIGHT);
        status.setPadding(0, dp(12), 0, 0);
        col.addView(status);
        col.addView(space(14));

        Switch auto = new Switch(this);
        auto.setText("accetta senza chiedere");
        auto.setTextColor(Prefs.FG);
        auto.setTextSize(Prefs.sz(15));
        auto.setTypeface(Prefs.LIGHT);
        auto.setChecked(autoAccept());
        auto.setOnCheckedChangeListener((v, on) -> getSharedPreferences("localsend", MODE_PRIVATE).edit().putBoolean("auto", on).apply());
        col.addView(auto);
        col.addView(space(16));

        col.addView(text("dispositivi", 15, Prefs.DIM, Prefs.LIGHT));
        TextView how = text("tocca: invia file  ·  tieni premuto: invia testo", 12, Prefs.DIM, Prefs.LIGHT);
        how.setPadding(0, dp(2), 0, dp(8));
        col.addView(how);
        deviceBox = new LinearLayout(this);
        deviceBox.setOrientation(LinearLayout.VERTICAL);
        col.addView(deviceBox);
        col.addView(button("cerca di nuovo", v -> { if (ls() != null) ls().search(); else LocalSendService.start(this); setStatus("cerco…"); }));
        addrs = text("", 12, Prefs.DIM, Prefs.LIGHT);
        addrs.setPadding(0, dp(4), 0, 0);
        col.addView(addrs);
        col.addView(space(18));

        col.addView(text("ricevuti", 15, Prefs.DIM, Prefs.LIGHT));
        logBox = new LinearLayout(this);
        logBox.setOrientation(LinearLayout.VERTICAL);
        logBox.setPadding(0, dp(6), 0, 0);
        col.addView(logBox);
        col.addView(space(18));
        col.addView(button("chiudi", v -> finish()));

        setContentView(scroll);
        renderDevices();
        takeShared(getIntent());
        setStatus("cerco dispositivi…");
    }

    private TextView addrs;

    private java.util.Map<String, LocalSend.Device> devices() {
        LocalSend l = ls();
        return l == null ? new java.util.HashMap<>() : l.devices;
    }

    @Override
    protected void onResume() {
        super.onResume();
        LocalSendService.ui = this;
        LocalSendService.start(this); // rinnova i 15 minuti
        status.postDelayed(this::renderDevices, 600);
        showAddresses();
        LocalSendService.Offer o = LocalSendService.pendingOffer;
        if (o != null) {
            LocalSendService.pendingOffer = null;
            new Thread(() -> {
                o.accepted = onOffer(o.from, o.files);
                o.latch.countDown();
            }).start();
        }
    }

    @Override
    protected void onPause() {
        if (LocalSendService.ui == this) LocalSendService.ui = null;
        super.onPause();
    }

    /** Indirizzi su cui Satori ascolta: utile per capire se il Mac sta chiamando quello giusto. */
    private void showAddresses() {
        StringBuilder b = new StringBuilder();
        for (java.net.NetworkInterface ni : LocalSend.localInterfaces()) {
            for (java.net.InterfaceAddress ia : ni.getInterfaceAddresses()) {
                if (ia.getAddress() instanceof java.net.Inet4Address) {
                    if (b.length() > 0) b.append("  ·  ");
                    b.append(ia.getAddress().getHostAddress()).append(" (").append(ni.getName()).append(")");
                }
            }
        }
        LocalSend l = ls();
        boolean on = l != null && l.listening;
        addrs.setText(b.length() == 0 ? "nessuna rete locale"
                : (on ? "in ascolto su " : "NON in ascolto (riapri la pagina) · ") + b + "  · porta " + LocalSend.PORT);
        addrs.postDelayed(this::showAddresses, 3000);
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        takeShared(i);
    }



    private boolean autoAccept() {
        return getSharedPreferences("localsend", MODE_PRIVATE).getBoolean("auto", false);
    }

    /** File condivisi verso Satori da un'altra app: si mandano al primo tocco su un dispositivo. */
    private void takeShared(Intent i) {
        if (i == null) return;
        List<Uri> uris = new ArrayList<>();
        if (Intent.ACTION_SEND.equals(i.getAction())) {
            Uri u = i.getParcelableExtra(Intent.EXTRA_STREAM);
            if (u != null) uris.add(u);
            else {
                CharSequence t = i.getCharSequenceExtra(Intent.EXTRA_TEXT);
                if (!TextUtils.isEmpty(t)) pending.add(LocalSend.text(t.toString()));
            }
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(i.getAction())) {
            ArrayList<Uri> list = i.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (list != null) uris.addAll(list);
        }
        for (Uri u : uris) pending.add(LocalSend.describe(this, u));
        if (!pending.isEmpty()) setStatus(pending.size() == 1 ? "pronto da inviare: " + pending.get(0).name + " — tocca un dispositivo"
                : "pronti da inviare: " + pending.size() + " file — tocca un dispositivo");
    }

    // ------------------------------------------------------------------ interfaccia

    private void setStatus(String s) {
        runOnUiThread(() -> {
            status.setText(s);
            status.setVisibility(TextUtils.isEmpty(s) ? View.GONE : View.VISIBLE);
        });
    }

    private void renderDevices() {
        deviceBox.removeAllViews();
        if (devices().isEmpty()) {
            deviceBox.addView(text("nessuno ancora: apri LocalSend sul Mac", 14, Prefs.DIM, Prefs.LIGHT));
            return;
        }
        for (LocalSend.Device d : devices().values()) {
            TextView t = text(d.label(), 17, Prefs.FG, Prefs.LIGHT);
            t.setBackground(card(false));
            t.setPadding(dp(16), dp(14), dp(16), dp(14));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            t.setOnClickListener(v -> {
                if (!pending.isEmpty()) {
                    List<LocalSend.Outgoing> files = new ArrayList<>(pending);
                    pending.clear();
                    sendTo(d, files);
                } else {
                    pickFor = d;
                    Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    try { startActivityForResult(pick, REQ_PICK); } catch (Exception e) { toast("nessuna app per scegliere i file"); }
                }
            });
            t.setOnLongClickListener(v -> { askText(d); return true; });
            deviceBox.addView(t, lp);
        }
    }

    private void askText(LocalSend.Device d) {
        EditText in = new EditText(this);
        in.setHint("testo o link");
        in.setMinLines(2);
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence c = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
                if (!TextUtils.isEmpty(c)) in.setText(c);
            }
        } catch (Exception ignored) { }
        new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Testo per " + d.alias)
                .setView(in)
                .setPositiveButton("invia", (x, y) -> {
                    String t = in.getText().toString().trim();
                    if (!t.isEmpty()) {
                        List<LocalSend.Outgoing> one = new ArrayList<>();
                        one.add(LocalSend.text(t));
                        sendTo(d, one);
                    }
                })
                .setNegativeButton("annulla", null)
                .show();
    }

    private void sendTo(LocalSend.Device d, List<LocalSend.Outgoing> files) {
        new Thread(() -> {
            String r = ls() == null ? "LocalSend non è attivo" : ls().send(d, files);
            runOnUiThread(() -> toast(r));
        }).start();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK || res != RESULT_OK || data == null || pickFor == null) return;
        List<LocalSend.Outgoing> files = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) files.add(LocalSend.describe(this, data.getClipData().getItemAt(i).getUri()));
        } else if (data.getData() != null) {
            files.add(LocalSend.describe(this, data.getData()));
        }
        if (!files.isEmpty()) sendTo(pickFor, files);
        pickFor = null;
    }

    private void addLog(String name, Uri uri) {
        TextView t = text("↓ " + name, 15, Prefs.FG, Prefs.LIGHT);
        t.setPadding(0, dp(6), 0, dp(6));
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        if (uri != null) t.setOnClickListener(v -> {
            Intent view = new Intent(Intent.ACTION_VIEW).setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try { startActivity(view); } catch (Exception e) { toast("nessuna app per aprirlo"); }
        });
        logBox.addView(t, 0);
    }

    // ------------------------------------------------------------------ LocalSend.Listener

    @Override
    public boolean onOffer(LocalSend.Device from, List<LocalSend.Incoming> files) {
        if (autoAccept()) return true;
        long total = 0;
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < files.size(); i++) {
            LocalSend.Incoming f = files.get(i);
            if (f.size > 0) total += f.size;
            if (i < 4) names.append(i == 0 ? "" : "\n").append("• ").append(f.name);
        }
        if (files.size() > 4) names.append("\n… e altri ").append(files.size() - 4);
        String size = android.text.format.Formatter.formatShortFileSize(this, total);
        String msg = names + "\n\n" + files.size() + (files.size() == 1 ? " file" : " file") + " · " + size;
        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean ok = new AtomicBoolean(false);
        runOnUiThread(() -> new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle(from.alias + " vuole inviarti")
                .setMessage(msg)
                .setPositiveButton("accetta", (x, y) -> { ok.set(true); latch.countDown(); })
                .setNegativeButton("rifiuta", (x, y) -> latch.countDown())
                .setOnCancelListener(x -> latch.countDown())
                .show());
        try { latch.await(60, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
        return ok.get();
    }

    @Override
    public void onText(LocalSend.Device from, String text) {
        runOnUiThread(() -> new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Testo da " + from.alias)
                .setMessage(text)
                .setPositiveButton("copia", (x, y) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("LocalSend", text));
                    toast("copiato");
                })
                .setNegativeButton("chiudi", null)
                .show());
    }

    @Override
    public void onReceived(String name, Uri uri) {
        runOnUiThread(() -> addLog(name, uri));
    }

    @Override
    public void onDevicesChanged() {
        runOnUiThread(() -> {
            renderDevices();
            if (status.getText().toString().startsWith("cerco")) setStatus("");
        });
    }

    @Override
    public void onStatus(String s) {
        setStatus(s);
    }
}
