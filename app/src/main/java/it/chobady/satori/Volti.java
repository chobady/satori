package it.chobady.satori;

import android.content.ContentProviderOperation;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.provider.ContactsContract;
import android.provider.ContactsContract.CommonDataKinds.Photo;
import android.provider.ContactsContract.Data;

import java.io.ByteArrayOutputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Disegni geometrici in bianco e nero per i contatti senza foto (le forme sono in {@link Forme}).
 * Si vedono nella rubrica di Satori e, se l'interruttore è acceso, Satori li salva anche come
 * foto dei contatti, così compaiono nell'app Telefono e in Contatti. Ricorda quali foto ha messo
 * lui, per poterle togliere senza toccare quelle vere.
 */
final class Volti {
    private Volti() { }

    static final int CHIARO = 0xFFECECEC;

    /** Il disegno da mostrare (in un cerchio, con un bordino grigio se {@code bordo}). */
    static final class Disegno extends Drawable {
        private final List<Forme.F> forme;
        private final boolean bordo;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        private final Drawable icona; // dal pacchetto di icone scelto per i contatti, se c'è

        Disegno(String nome, boolean bordo) { this(null, nome, bordo); }

        Disegno(Context c, String nome, boolean bordo) {
            this.forme = Forme.per(nome);
            this.bordo = bordo;
            this.icona = c == null ? null : IconPack.perContatto(c, nome);
        }

        @Override public void draw(Canvas c) {
            android.graphics.Rect b = getBounds();
            float s = Math.min(b.width(), b.height());
            if (icona != null) disegnaIcona(c, icona, b.left, b.top, s, bordo, p);
            else disegna(c, forme, b.left, b.top, s, bordo, p);
        }
        @Override public void setAlpha(int a) { p.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Disegna in un quadrato di lato {@code s}; col bordo ritaglia a cerchio, senza resta un quadrato nero pieno (per le foto). */
    static void disegna(Canvas c, List<Forme.F> forme, float x0, float y0, float s, boolean cerchio, Paint p) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF000000);
        int salva = c.save();
        if (cerchio) {
            android.graphics.Path clip = new android.graphics.Path();
            clip.addCircle(x0 + s / 2, y0 + s / 2, s / 2, android.graphics.Path.Direction.CW);
            c.clipPath(clip);
            c.drawCircle(x0 + s / 2, y0 + s / 2, s / 2, p);
        } else {
            c.drawRect(x0, y0, x0 + s, y0 + s, p);
        }
        p.setStrokeCap(Paint.Cap.ROUND);
        for (Forme.F f : forme) {
            float[] v = f.v;
            p.setColor(f.chiara ? CHIARO : 0xFF000000);
            switch (f.tipo) {
                case Forme.PUNTO:
                    p.setStyle(Paint.Style.FILL);
                    c.drawCircle(x0 + v[0] * s, y0 + v[1] * s, v[2] * s, p);
                    break;
                case Forme.ANELLO:
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(v[3] * s);
                    c.drawCircle(x0 + v[0] * s, y0 + v[1] * s, v[2] * s, p);
                    break;
                case Forme.ARCO:
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(v[3] * s);
                    c.drawArc(new RectF(x0 + (v[0] - v[2]) * s, y0 + (v[1] - v[2]) * s, x0 + (v[0] + v[2]) * s, y0 + (v[1] + v[2]) * s),
                            v[4], v[5], false, p);
                    break;
                case Forme.LINEA:
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(v[4] * s);
                    c.drawLine(x0 + v[0] * s, y0 + v[1] * s, x0 + v[2] * s, y0 + v[3] * s, p);
                    break;
                case Forme.RETT:
                    p.setStyle(Paint.Style.FILL);
                    c.drawRect(x0 + v[0] * s, y0 + v[1] * s, x0 + v[2] * s, y0 + v[3] * s, p);
                    break;
                default: break;
            }
        }
        c.restoreToCount(salva);
        if (cerchio) {
            p.setStyle(Paint.Style.STROKE);
            p.setColor(0xFF2A2A2A);
            float w = Math.max(1f, s / 60f);
            p.setStrokeWidth(w);
            c.drawCircle(x0 + s / 2, y0 + s / 2, s / 2 - w / 2, p);
        }
    }

    static Bitmap bitmap(Context ctx, String nome, int lato) {
        Bitmap b = Bitmap.createBitmap(lato, lato, Bitmap.Config.ARGB_8888);
        Drawable icona = ctx == null ? null : IconPack.perContatto(ctx, nome);
        if (icona != null) disegnaIcona(new Canvas(b), icona, 0, 0, lato, false, new Paint(Paint.ANTI_ALIAS_FLAG));
        else disegna(new Canvas(b), Forme.per(nome), 0, 0, lato, false, new Paint(Paint.ANTI_ALIAS_FLAG));
        return b;
    }

    /** Un'icona del pacchetto su fondo nero, un po' più piccola del cerchio, così la sua forma non viene tagliata. */
    static void disegnaIcona(Canvas c, Drawable icona, float x0, float y0, float s, boolean cerchio, Paint p) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF000000);
        if (cerchio) c.drawCircle(x0 + s / 2, y0 + s / 2, s / 2, p);
        else c.drawRect(x0, y0, x0 + s, y0 + s, p);
        int m = Math.round(s * 0.12f);
        icona.setBounds(Math.round(x0) + m, Math.round(y0) + m, Math.round(x0 + s) - m, Math.round(y0 + s) - m);
        icona.draw(c);
        if (cerchio) {
            p.setStyle(Paint.Style.STROKE);
            p.setColor(0xFF2A2A2A);
            float w = Math.max(1f, s / 60f);
            p.setStrokeWidth(w);
            c.drawCircle(x0 + s / 2, y0 + s / 2, s / 2 - w / 2, p);
        }
    }

    // ------------------------------------------------------------------ foto nella rubrica del telefono

    static boolean attivo(Context c) { return Prefs.sp(c).getBoolean("volti", false); }
    static void setAttivo(Context c, boolean v) { Prefs.sp(c).edit().putBoolean("volti", v).apply(); }

    static boolean permesso(Context c) {
        return Build.VERSION.SDK_INT < 23
                || (c.checkSelfPermission(android.Manifest.permission.WRITE_CONTACTS) == PackageManager.PERMISSION_GRANTED
                && c.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED);
    }

    /** Le foto messe da Satori, come "idRiga:versione". */
    private static Set<String> messe(Context c) { return new HashSet<>(Prefs.sp(c).getStringSet("voltiMessi", new HashSet<>())); }

    /** Dà un disegno a tutti i contatti con un numero e senza foto. Restituisce quanti ne ha disegnati. */
    static synchronized int applica(Context c) {
        if (!permesso(c)) return 0;
        Set<String> messe = messe(c);
        int fatti = 0;
        String[] cols = {ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME};
        String sel = ContactsContract.Contacts.HAS_PHONE_NUMBER + "=1 AND (" + ContactsContract.Contacts.PHOTO_ID + " IS NULL OR "
                + ContactsContract.Contacts.PHOTO_ID + "=0)";
        try (Cursor k = c.getContentResolver().query(ContactsContract.Contacts.CONTENT_URI, cols, sel, null, null)) {
            while (k != null && k.moveToNext()) {
                long id = k.getLong(0);
                String nome = Emoji.togli(k.getString(1) == null ? "" : k.getString(1));
                long raw = rawDi(c, id);
                if (raw < 0) continue;
                try {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    Bitmap b = bitmap(c, nome, 512);
                    b.compress(Bitmap.CompressFormat.JPEG, 92, out);
                    b.recycle();
                    ContentValues v = new ContentValues();
                    v.put(Data.RAW_CONTACT_ID, raw);
                    v.put(Data.MIMETYPE, Photo.CONTENT_ITEM_TYPE);
                    v.put(Data.IS_SUPER_PRIMARY, 1);
                    v.put(Photo.PHOTO, out.toByteArray());
                    // se il contatto ha già una riga foto vuota, la riuso
                    long vecchia = rigaFoto(c, raw);
                    Uri u;
                    if (vecchia >= 0) {
                        c.getContentResolver().update(Data.CONTENT_URI, v, Data._ID + "=?", new String[]{String.valueOf(vecchia)});
                        u = Uri.withAppendedPath(Data.CONTENT_URI, String.valueOf(vecchia));
                    } else {
                        u = c.getContentResolver().insert(Data.CONTENT_URI, v);
                    }
                    if (u == null) continue;
                    long riga = Long.parseLong(u.getLastPathSegment());
                    messe.add(riga + ":" + versione(c, riga));
                    fatti++;
                } catch (Exception ignored) { } // contatti di sola lettura (es. SIM): salto
            }
        } catch (Exception ignored) { }
        Prefs.sp(c).edit().putStringSet("voltiMessi", messe).putLong("voltiUltimo", System.currentTimeMillis()).apply();
        return fatti;
    }

    /** Toglie le foto messe da Satori, ma solo quelle che nessuno ha cambiato nel frattempo. */
    static synchronized int togli(Context c) {
        if (!permesso(c)) return 0;
        int tolte = 0;
        java.util.ArrayList<ContentProviderOperation> ops = new java.util.ArrayList<>();
        for (String s : messe(c)) {
            String[] p = s.split(":");
            if (p.length != 2) continue;
            ops.add(ContentProviderOperation.newDelete(Data.CONTENT_URI)
                    .withSelection(Data._ID + "=? AND " + Data.DATA_VERSION + "=? AND " + Data.MIMETYPE + "=?",
                            new String[]{p[0], p[1], Photo.CONTENT_ITEM_TYPE}).build());
        }
        try {
            for (android.content.ContentProviderResult r : c.getContentResolver().applyBatch(ContactsContract.AUTHORITY, ops)) {
                if (r.count != null) tolte += r.count;
            }
        } catch (Exception ignored) { }
        Prefs.sp(c).edit().remove("voltiMessi").apply();
        return tolte;
    }

    /** Ogni tanto, all'apertura di Satori, disegna anche i contatti nuovi. */
    static void forseApplica(Context c) {
        if (!attivo(c) || !permesso(c)) return;
        if (System.currentTimeMillis() - Prefs.sp(c).getLong("voltiUltimo", 0) < 6 * 3600_000L) return;
        Context app = c.getApplicationContext();
        new Thread(() -> applica(app)).start();
    }

    private static long rawDi(Context c, long contatto) {
        try (Cursor r = c.getContentResolver().query(ContactsContract.RawContacts.CONTENT_URI,
                new String[]{ContactsContract.RawContacts._ID},
                ContactsContract.RawContacts.CONTACT_ID + "=? AND " + ContactsContract.RawContacts.DELETED + "=0",
                new String[]{String.valueOf(contatto)}, null)) {
            if (r != null && r.moveToFirst()) return r.getLong(0);
        } catch (Exception ignored) { }
        return -1;
    }

    private static long rigaFoto(Context c, long raw) {
        try (Cursor r = c.getContentResolver().query(Data.CONTENT_URI, new String[]{Data._ID},
                Data.RAW_CONTACT_ID + "=? AND " + Data.MIMETYPE + "=?",
                new String[]{String.valueOf(raw), Photo.CONTENT_ITEM_TYPE}, null)) {
            if (r != null && r.moveToFirst()) return r.getLong(0);
        } catch (Exception ignored) { }
        return -1;
    }

    private static long versione(Context c, long riga) {
        try (Cursor r = c.getContentResolver().query(Data.CONTENT_URI, new String[]{Data.DATA_VERSION},
                Data._ID + "=?", new String[]{String.valueOf(riga)}, null)) {
            if (r != null && r.moveToFirst()) return r.getLong(0);
        } catch (Exception ignored) { }
        return 0;
    }
}
