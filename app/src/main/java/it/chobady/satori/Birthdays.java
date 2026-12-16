package it.chobady.satori;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.os.Build;
import android.provider.ContactsContract;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Compleanni presi dalla rubrica del telefono (anche i contatti iCloud sincronizzati con DAVx5):
 * su iPhone erano il calendario "Compleanni", che iCloud ricava dai contatti.
 */
final class Birthdays {

    private Birthdays() { }

    /** Righe per la schermata di blocco: "🎂 oggi Mario (35)", "🎂 domani Lucia". */
    static List<String> soon(Context c) {
        List<String> out = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 23 && c.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return out;
        Calendar now = Calendar.getInstance();
        Calendar tom = Calendar.getInstance();
        tom.add(Calendar.DAY_OF_YEAR, 1);
        List<String> today = new ArrayList<>(), tomorrow = new ArrayList<>();
        String[] proj = {ContactsContract.Data.DISPLAY_NAME, ContactsContract.CommonDataKinds.Event.START_DATE};
        String sel = ContactsContract.Data.MIMETYPE + "=? AND " + ContactsContract.CommonDataKinds.Event.TYPE + "=?";
        String[] args = {ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE, String.valueOf(ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY)};
        try (Cursor cur = c.getContentResolver().query(ContactsContract.Data.CONTENT_URI, proj, sel, args, null)) {
            if (cur == null) return out;
            List<String> seen = new ArrayList<>();
            while (cur.moveToNext()) {
                String name = Emoji.togli(cur.getString(0)), date = cur.getString(1);
                if (name == null || date == null) continue;
                int[] ymd = parse(date);
                if (ymd == null) continue;
                String key = name + ymd[1] + "-" + ymd[2];
                if (seen.contains(key)) continue; // stesso contatto da più account
                seen.add(key);
                String first = name.trim();
                if (match(now, ymd)) today.add(first + age(now, ymd));
                else if (match(tom, ymd)) tomorrow.add(first + age(tom, ymd));
            }
        } catch (Exception ignored) { }
        for (String s : today) out.add("🎂  oggi " + s);
        for (String s : tomorrow) out.add("🎂  domani " + s);
        return out;
    }

    private static boolean match(Calendar d, int[] ymd) {
        return d.get(Calendar.MONTH) + 1 == ymd[1] && d.get(Calendar.DAY_OF_MONTH) == ymd[2];
    }

    private static String age(Calendar d, int[] ymd) {
        if (ymd[0] < 1900) return "";
        int a = d.get(Calendar.YEAR) - ymd[0];
        return a > 0 && a < 120 ? " (" + a + ")" : "";
    }

    /** "1990-05-14", "--05-14", "19900514", "14/05/1990" → {anno o 0, mese, giorno}. */
    static int[] parse(String s) {
        s = s.trim();
        try {
            if (s.startsWith("--")) {
                String[] p = s.substring(2).split("-");
                return new int[]{0, Integer.parseInt(p[0]), Integer.parseInt(p[1].substring(0, 2))};
            }
            if (s.matches("\\d{4}-\\d{2}-\\d{2}.*")) {
                return new int[]{Integer.parseInt(s.substring(0, 4)), Integer.parseInt(s.substring(5, 7)), Integer.parseInt(s.substring(8, 10))};
            }
            if (s.matches("\\d{8}")) {
                return new int[]{Integer.parseInt(s.substring(0, 4)), Integer.parseInt(s.substring(4, 6)), Integer.parseInt(s.substring(6, 8))};
            }
            if (s.matches("\\d{1,2}[/.]\\d{1,2}[/.]\\d{4}")) {
                String[] p = s.split("[/.]");
                return new int[]{Integer.parseInt(p[2]), Integer.parseInt(p[1]), Integer.parseInt(p[0])};
            }
        } catch (Exception ignored) { }
        return null;
    }

    static String lower(String s) { return s.toLowerCase(Locale.getDefault()); }
}
