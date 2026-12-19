package it.chobady.satori;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Rubrica minimale: cerca, chiama, scrivi su WhatsApp o SMS. Anche numeri non salvati. */
public class ContactsActivity extends Base {

    private static class Contact {
        String name, number, foto;
        boolean starred;
    }

    private EditText search;
    private LinearLayout list;
    private final List<Contact> all = new ArrayList<>();
    private String expanded; // numero del contatto aperto

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout col = column();

        col.addView(text("Rubrica", 30, Prefs.FG, Prefs.THIN));
        col.addView(space(14));

        search = new EditText(this);
        search.setHint("cerca o scrivi un numero");
        search.setHintTextColor(Prefs.DIM);
        search.setTextColor(Prefs.FG);
        search.setTextSize(Prefs.ts(18));
        search.setTypeface(Prefs.LIGHT);
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setBackground(card(false));
        int p = dp(14);
        search.setPadding(p, p, p, p);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) { }
            @Override public void afterTextChanged(Editable e) { expanded = null; render(); }
        });
        col.addView(search);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(14), 0, dp(14));
        scroll.addView(list);
        col.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(col);

        if (Build.VERSION.SDK_INT >= 23 && (!granted(Manifest.permission.READ_CONTACTS) || !granted(Manifest.permission.CALL_PHONE))) {
            requestPermissions(new String[]{Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE}, 1);
        } else {
            load();
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        load();
    }

    private boolean granted(String perm) {
        return Build.VERSION.SDK_INT < 23 || checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    private void load() {
        all.clear();
        if (granted(Manifest.permission.READ_CONTACTS)) {
            Set<Long> seen = new HashSet<>();
            String[] cols = {Phone.CONTACT_ID, Phone.DISPLAY_NAME, Phone.NUMBER, Phone.STARRED, Phone.PHOTO_THUMBNAIL_URI};
            try (Cursor c = getContentResolver().query(Phone.CONTENT_URI, cols, null, null, Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC")) {
                if (c != null) {
                    while (c.moveToNext()) {
                        long id = c.getLong(0);
                        if (!seen.add(id)) continue;
                        Contact k = new Contact();
                        k.name = c.getString(1) != null ? Emoji.togli(c.getString(1)) : "";
                        k.number = c.getString(2) != null ? c.getString(2) : "";
                        k.starred = c.getInt(3) == 1;
                        k.foto = c.getString(4);
                        all.add(k);
                    }
                }
            } catch (Exception ignored) { }
            // preferiti in cima
            List<Contact> starred = new ArrayList<>();
            List<Contact> rest = new ArrayList<>();
            for (Contact k : all) (k.starred ? starred : rest).add(k);
            all.clear();
            all.addAll(starred);
            all.addAll(rest);
        }
        render();
    }

    private void render() {
        list.removeAllViews();
        String q = search.getText().toString().trim();
        String ql = q.toLowerCase(Locale.getDefault());
        String digits = q.replaceAll("[^0-9]", "");
        boolean looksLikeNumber = q.matches("[0-9+ ()\\-]{3,}");

        if (looksLikeNumber) addEntry(q, q, false, null);

        if (!granted(Manifest.permission.READ_CONTACTS)) {
            TextView t = text("Per vedere i tuoi contatti, permetti a Satori di leggere la rubrica.", 15, Prefs.DIM, Prefs.LIGHT);
            t.setOnClickListener(v -> {
                if (Build.VERSION.SDK_INT >= 23) requestPermissions(new String[]{Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE}, 1);
            });
            list.addView(t);
            return;
        }

        int shown = 0;
        for (Contact k : all) {
            boolean match = q.isEmpty()
                    || k.name.toLowerCase(Locale.getDefault()).contains(ql)
                    || (digits.length() >= 3 && k.number.replaceAll("[^0-9]", "").contains(digits));
            if (!match) continue;
            addEntry(k.name, k.number, k.starred, k.foto);
            if (++shown >= 300) break;
        }
        if (shown == 0 && !looksLikeNumber) list.addView(text("Nessun contatto.", 15, Prefs.DIM, Prefs.LIGHT));
    }

    private void addEntry(String name, String number, boolean starred, String foto) {
        boolean open = number.equals(expanded);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(8), 0, dp(8));

        LinearLayout riga = new LinearLayout(this);
        riga.setOrientation(LinearLayout.HORIZONTAL);
        riga.setGravity(android.view.Gravity.CENTER_VERTICAL);
        boolean numero = name.equals(number);
        int lato = dp(38);
        if (!numero) {
            android.widget.ImageView av = new android.widget.ImageView(this);
            av.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            boolean ok = false;
            if (foto != null) {
                try { av.setImageURI(Uri.parse(foto)); ok = av.getDrawable() != null; } catch (Exception ignored) { }
            }
            if (!ok) av.setImageDrawable(new Volti.Disegno(this, name, true));
            av.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View v, android.graphics.Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); }
            });
            av.setClipToOutline(true);
            LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(lato, lato);
            ap.rightMargin = dp(14);
            riga.addView(av, ap);
        }
        String label = numero ? "chiama " + number : name;
        TextView t = text((starred ? "· " : "") + label, 21, Prefs.FG, Prefs.LIGHT);
        riga.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(riga);

        if (open) {
            LinearLayout dettagli = new LinearLayout(this);
            dettagli.setOrientation(LinearLayout.VERTICAL);
            dettagli.setPadding(numero ? 0 : lato + dp(14), 0, 0, 0);
            if (!numero) dettagli.addView(text(number, 14, Prefs.DIM, Prefs.LIGHT));
            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setPadding(0, dp(8), 0, 0);
            actions.addView(action("chiama", v -> call(number)));
            actions.addView(action("whatsapp", v -> whatsapp(number)));
            actions.addView(action("sms", v -> sms(number)));
            dettagli.addView(actions);
            box.addView(dettagli);
        }
        box.setOnClickListener(v -> { expanded = open ? null : number; render(); });
        list.addView(box);
    }

    private TextView action(String label, View.OnClickListener l) {
        TextView a = text(label, 15, Prefs.FG, Prefs.MEDIUM);
        a.setBackground(card(true));
        a.setPadding(dp(14), dp(9), dp(14), dp(9));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        a.setLayoutParams(lp);
        a.setOnClickListener(l);
        return a;
    }

    private void call(String number) {
        Uri u = Uri.parse("tel:" + Uri.encode(number));
        boolean direct = granted(Manifest.permission.CALL_PHONE);
        try {
            startActivity(new Intent(direct ? Intent.ACTION_CALL : Intent.ACTION_DIAL, u));
        } catch (Exception e) {
            toast("Non riesco a chiamare");
        }
    }

    private void whatsapp(String number) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=" + intl(number)));
        if (Prefs.launchable(this, Prefs.WHATSAPP)) i.setPackage(Prefs.WHATSAPP);
        else if (Prefs.launchable(this, Prefs.WHATSAPP_BIZ)) i.setPackage(Prefs.WHATSAPP_BIZ);
        try {
            startActivity(i);
        } catch (Exception e) {
            toast("WhatsApp non trovato");
        }
    }

    private void sms(String number) {
        try {
            startActivity(new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))));
        } catch (Exception e) {
            toast("Nessuna app per gli SMS");
        }
    }

    /** Numero in formato internazionale senza "+", come lo vuole WhatsApp (default Italia). */
    private static String intl(String n) {
        String d = n.replaceAll("[^0-9+]", "");
        if (d.startsWith("+")) return d.substring(1);
        if (d.startsWith("00")) return d.substring(2);
        return "39" + d;
    }
}
