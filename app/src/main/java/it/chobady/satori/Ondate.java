package it.chobady.satori;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Notifiche a ondate: fuori dai blocchi orari scelti da te le notifiche arrivano in silenzio e aspettano;
 * quando comincia un blocco compaiono tutte insieme con un solo avviso. Persone, gruppi e app scelti passano sempre.
 *
 * Non cancella mai niente: le notifiche in attesa restano nella tendina di Android, Satori solo non le mostra.
 * Il silenzio è il "Non disturbare" di Android, con chiamate, sveglie e musica permesse; per chi passa sempre
 * il suono lo fa Satori. Se il Non disturbare l'hai acceso tu (o il pomodoro), non lo tocca.
 */
final class Ondate {

    static final String AZIONE = "it.chobady.satori.ONDATA";
    static final int TUTTI = 0, CONTATTI = 1;

    private Ondate() { }

    // ------------------------------------------------------------------ scelte

    private static SharedPreferences sp(Context c) { return Prefs.sp(c); }

    static boolean accese(Context c) { return sp(c).getBoolean("ondate", false); }

    static List<int[]> blocchi(Context c) { return OndateOre.leggi(sp(c).getString("ondateOre", "780-810,1140-1200")); }

    static void setBlocchi(Context c, List<int[]> l) { sp(c).edit().putString("ondateOre", OndateOre.scrivi(l)).apply(); cambiato(c); }

    static boolean attive(Context c) { return accese(c) && !blocchi(c).isEmpty(); }

    static void setAccese(Context c, boolean on) {
        SharedPreferences.Editor e = sp(c).edit().putBoolean("ondate", on);
        // quello che c'era già quando le accendi resta visibile
        if (on) e.putLong("ondateDa", System.currentTimeMillis()).remove("ondateSalta");
        e.apply();
        cambiato(c);
    }

    static Set<String> persone(Context c) { return new java.util.TreeSet<>(sp(c).getStringSet("ondateChi", new HashSet<>())); }
    static Set<String> gruppi(Context c) { return new java.util.TreeSet<>(sp(c).getStringSet("ondateGruppi", new HashSet<>())); }
    static void setPersone(Context c, Set<String> s) { sp(c).edit().putStringSet("ondateChi", new HashSet<>(s)).apply(); }
    static void setGruppi(Context c, Set<String> s) { sp(c).edit().putStringSet("ondateGruppi", new HashSet<>(s)).apply(); }

    static int chiamate(Context c) { return sp(c).getInt("ondateChiamate", TUTTI); }
    static void setChiamate(Context c, int v) {
        sp(c).edit().putInt("ondateChiamate", v).apply();
        if (nostro(c)) regole(c);
    }

    /** App che passano sempre. All'inizio: telefono, SMS (codici delle banche), sveglia e Opifex. */
    static Set<String> app(Context c) {
        Set<String> s = sp(c).getStringSet("ondateApp", null);
        if (s != null) return new HashSet<>(s);
        s = new HashSet<>();
        s.add(Prefs.OPIFEX);
        try {
            android.telecom.TelecomManager t = c.getSystemService(android.telecom.TelecomManager.class);
            if (t != null && t.getDefaultDialerPackage() != null) s.add(t.getDefaultDialerPackage());
        } catch (Exception ignored) { }
        try {
            String sms = android.provider.Telephony.Sms.getDefaultSmsPackage(c);
            if (sms != null) s.add(sms);
        } catch (Exception ignored) { }
        try {
            android.content.pm.ResolveInfo r = c.getPackageManager().resolveActivity(new Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS), 0);
            if (r != null && !"android".equals(r.activityInfo.packageName)) s.add(r.activityInfo.packageName);
        } catch (Exception ignored) { }
        return s;
    }
    static void setApp(Context c, Set<String> s) { sp(c).edit().putStringSet("ondateApp", new HashSet<>(s)).apply(); }

    /** I gruppi visti nelle notifiche, per poterli scegliere. */
    static Set<String> gruppiVisti(Context c) {
        Set<String> out = new LinkedHashSet<>();
        for (String x : sp(c).getString("ondateVisti", "").split("\n")) if (!x.isEmpty()) out.add(x);
        for (StatusBarNotification s : NotifService.current()) if (gruppo(s) && !Notifs.who(s).isEmpty()) out.add(pulito(Notifs.who(s)));
        return out;
    }

    private static String pulito(String s) { return s.replaceAll("\\s*\\(\\d+[^)]*\\)\\s*$", "").replace('\n', ' ').trim(); }

    // ------------------------------------------------------------------ chi passa e chi aspetta

    static boolean gruppo(StatusBarNotification s) {
        return s.getNotification().extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false);
    }

    /** Vero se questa notifica non deve mai aspettare. */
    static boolean passa(Context c, StatusBarNotification s) {
        Notification n = s.getNotification();
        if (c.getPackageName().equals(s.getPackageName())) return true;
        if ((n.flags & (Notification.FLAG_ONGOING_EVENT | Notification.FLAG_FOREGROUND_SERVICE)) != 0) return true;
        String k = n.category == null ? "" : n.category;
        if (k.equals(Notification.CATEGORY_CALL) || k.equals("missed_call") || k.equals(Notification.CATEGORY_ALARM)
                || k.equals(Notification.CATEGORY_EVENT) || k.equals(Notification.CATEGORY_NAVIGATION)) return true;
        if (app(c).contains(s.getPackageName())) return true;
        String chi = OndateOre.nome(Notifs.who(s));
        if (chi.isEmpty()) return false;
        // una persona scelta che scrive in un gruppo aspetta col gruppo
        for (String x : gruppo(s) ? gruppi(c) : persone(c)) if (OndateOre.nome(Emoji.togli(x)).equals(chi)) return true;
        return false;
    }

    private static volatile long mostraFino;

    /** "7 in attesa": per tre minuti le vedi tutte. */
    static void mostraAdesso() { mostraFino = System.currentTimeMillis() + 3 * 60_000L; }

    /** Tutto quello che è arrivato dopo questo momento aspetta; Long.MAX_VALUE = non aspetta niente. */
    static long soglia(Context c) {
        if (!attive(c) || System.currentTimeMillis() < mostraFino) return Long.MAX_VALUE;
        return soglia(c, ZonedDateTime.now());
    }

    private static long soglia(Context c, ZonedDateTime ora) {
        List<int[]> l = blocchi(c);
        if (OndateOre.dentro(l, ora)) return Long.MAX_VALUE;
        return Math.max(OndateOre.ultimaFine(l, ora), sp(c).getLong("ondateDa", 0));
    }

    static boolean aspetta(Context c, StatusBarNotification s) {
        long g = soglia(c);
        return g != Long.MAX_VALUE && s.getPostTime() > g && !passa(c, s);
    }

    static int inAttesa(Context c) {
        long g = soglia(c);
        if (g == Long.MAX_VALUE) return 0;
        int n = 0;
        for (StatusBarNotification s : Notifs.tutte(c)) if (s.getPostTime() > g && !passa(c, s)) n++;
        return n;
    }

    /** "19:00": quando comincia il prossimo blocco. */
    static String prossima(Context c) {
        long t = OndateOre.prossimoInizio(blocchi(c), ZonedDateTime.now());
        return t == 0 ? "" : new java.text.SimpleDateFormat("HH:mm", java.util.Locale.ROOT).format(new java.util.Date(t));
    }

    // ------------------------------------------------------------------ orari

    /** Dopo ogni modifica: sistema il silenzio, la prossima sveglia e la home. */
    static void cambiato(Context c) {
        applica(c);
        programma(c);
        NotifService.avvisa();
    }

    static void programma(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent pi = PendingIntent.getBroadcast(c, 95, new Intent(c, OndateReceiver.class).setAction(AZIONE),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (am == null) return;
        am.cancel(pi);
        if (!attive(c)) return;
        long t = OndateOre.prossimoConfine(blocchi(c), ZonedDateTime.now());
        if (t == 0) return;
        try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi); }
        catch (Exception e) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi); }
    }

    /** È scattato un inizio o una fine. */
    static void confine(Context c) {
        ZonedDateTime ora = ZonedDateTime.now();
        int arrivate = 0;
        if (attive(c) && OndateOre.dentro(blocchi(c), ora) && !OndateOre.dentro(blocchi(c), ora.minusMinutes(2))) {
            long g = soglia(c, ora.minusMinutes(2));
            for (StatusBarNotification s : Notifs.tutte(c)) if (s.getPostTime() > g && !passa(c, s)) arrivate++;
        }
        cambiato(c);
        boolean pomodoro = Pomodoro.endsAt(c) > System.currentTimeMillis();
        if (arrivate > 0 && !pomodoro) {
            // il Non disturbare si spegne un attimo dopo: se ne resta acceso uno tuo, sto zitto
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                if (NotifService.filter() == NotificationListenerService.INTERRUPTION_FILTER_ALL) suona(c);
            }, 1200);
        }
    }

    // ------------------------------------------------------------------ silenzio

    /** Il Non disturbare acceso adesso è quello delle ondate. */
    static boolean nostro(Context c) { return sp(c).getBoolean("ondateDnd", false); }

    static synchronized void applica(Context c) {
        int f = NotifService.filter();
        if (f <= 0) return; // servizio non collegato: ci ripenso quando si collega
        long ora = System.currentTimeMillis();
        boolean fuori = attive(c) && !OndateOre.dentro(blocchi(c), ZonedDateTime.now());
        boolean pomodoro = Pomodoro.endsAt(c) > ora && !Pomodoro.isBreak(c);
        if (nostro(c)) {
            if (f == NotificationListenerService.INTERRUPTION_FILTER_ALL) {
                if (ora - sp(c).getLong("ondateDndT", 0) < 5000) return; // Android non l'ha ancora acceso
                // l'hai spento tu: fino al prossimo blocco lascio il suono
                sp(c).edit().putBoolean("ondateDnd", false).putLong("ondateSalta", OndateOre.prossimoInizio(blocchi(c), ZonedDateTime.now())).apply();
                regoleDiPrima(c);
                return;
            }
            if (fuori || pomodoro) return;
            sp(c).edit().putBoolean("ondateDnd", false).apply();
            regoleDiPrima(c);
            if (f == NotificationListenerService.INTERRUPTION_FILTER_PRIORITY) NotifService.setFilter(NotificationListenerService.INTERRUPTION_FILTER_ALL);
            return;
        }
        if (!fuori || ora < sp(c).getLong("ondateSalta", 0) || f != NotificationListenerService.INTERRUPTION_FILTER_ALL) return;
        salvaRegole(c);
        sp(c).edit().putBoolean("ondateDnd", true).putLong("ondateDndT", ora).apply();
        regole(c);
        NotifService.setFilter(NotificationListenerService.INTERRUPTION_FILTER_PRIORITY);
    }

    /** Satori può decidere cosa lascia passare il Non disturbare? */
    static boolean puoRegole(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        return nm != null && nm.isNotificationPolicyAccessGranted();
    }

    private static void regole(Context c) {
        try {
            if (!puoRegole(c)) return;
            int cat = NotificationManager.Policy.PRIORITY_CATEGORY_CALLS | NotificationManager.Policy.PRIORITY_CATEGORY_REPEAT_CALLERS
                    | NotificationManager.Policy.PRIORITY_CATEGORY_EVENTS;
            if (Build.VERSION.SDK_INT >= 28) cat |= NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS | NotificationManager.Policy.PRIORITY_CATEGORY_MEDIA
                    | NotificationManager.Policy.PRIORITY_CATEGORY_SYSTEM;
            int chi = chiamate(c) == CONTATTI ? NotificationManager.Policy.PRIORITY_SENDERS_CONTACTS : NotificationManager.Policy.PRIORITY_SENDERS_ANY;
            // niente finestrelle in alto e schermo spento, ma nella tendina di Android restano
            int nascosto = Build.VERSION.SDK_INT >= 28 ? NotificationManager.Policy.SUPPRESSED_EFFECT_PEEK | NotificationManager.Policy.SUPPRESSED_EFFECT_LIGHTS
                    | NotificationManager.Policy.SUPPRESSED_EFFECT_AMBIENT | NotificationManager.Policy.SUPPRESSED_EFFECT_STATUS_BAR
                    | NotificationManager.Policy.SUPPRESSED_EFFECT_BADGE
                    : NotificationManager.Policy.SUPPRESSED_EFFECT_SCREEN_ON;
            c.getSystemService(NotificationManager.class).setNotificationPolicy(
                    new NotificationManager.Policy(cat, chi, NotificationManager.Policy.PRIORITY_SENDERS_ANY, nascosto));
        } catch (Exception ignored) { }
    }

    /** Le tue regole del Non disturbare, da rimettere com'erano. */
    private static void salvaRegole(Context c) {
        try {
            if (!puoRegole(c)) { sp(c).edit().remove("ondateRegole").apply(); return; }
            NotificationManager.Policy p = c.getSystemService(NotificationManager.class).getNotificationPolicy();
            sp(c).edit().putString("ondateRegole", p.priorityCategories + "," + p.priorityCallSenders + "," + p.priorityMessageSenders + ","
                    + p.suppressedVisualEffects + "," + (Build.VERSION.SDK_INT >= 30 ? p.priorityConversationSenders : 0)).apply();
        } catch (Exception ignored) { }
    }

    private static void regoleDiPrima(Context c) {
        try {
            String[] x = sp(c).getString("ondateRegole", "").split(",");
            if (x.length != 5 || !puoRegole(c)) return;
            int[] v = new int[5];
            for (int i = 0; i < 5; i++) v[i] = Integer.parseInt(x[i]);
            c.getSystemService(NotificationManager.class).setNotificationPolicy(Build.VERSION.SDK_INT >= 30
                    ? new NotificationManager.Policy(v[0], v[1], v[2], v[3], v[4])
                    : new NotificationManager.Policy(v[0], v[1], v[2], v[3]));
            sp(c).edit().remove("ondateRegole").apply();
        } catch (Exception ignored) { }
    }

    // ------------------------------------------------------------------ suono

    private static final Map<String, Long> suonate = new HashMap<>();

    /** Arriva una notifica: se è di chi passa sempre e il silenzio è il nostro, il suono lo faccio io. */
    static void arrivata(Context c, StatusBarNotification s) {
        try {
            if (gruppo(s) && Prefs.notifApps(c).contains(s.getPackageName())) ricorda(c, pulito(Notifs.who(s)));
            if (!attive(c) || !nostro(c) || NotifService.filter() != NotificationListenerService.INTERRUPTION_FILTER_PRIORITY) return;
            if (Pomodoro.endsAt(c) > System.currentTimeMillis()) return;
            Notification n = s.getNotification();
            if (c.getPackageName().equals(s.getPackageName()) || Notification.CATEGORY_CALL.equals(n.category)
                    || Notification.CATEGORY_ALARM.equals(n.category) || Notification.CATEGORY_TRANSPORT.equals(n.category)) return;
            if ((n.flags & (Notification.FLAG_GROUP_SUMMARY | Notification.FLAG_ONGOING_EVENT | Notification.FLAG_FOREGROUND_SERVICE)) != 0) return;
            if (!passa(c, s) || !NotifService.suonerebbe(s.getKey())) return;
            long ora = System.currentTimeMillis();
            Long prima = suonate.get(s.getKey());
            boolean aggiornamento = prima != null && ora - prima < 4000;
            if (suonate.size() > 100) suonate.clear();
            suonate.put(s.getKey(), ora);
            if (!aggiornamento) suona(c);
        } catch (Exception ignored) { }
    }

    private static void ricorda(Context c, String nome) {
        if (nome.isEmpty()) return;
        List<String> l = new ArrayList<>(java.util.Arrays.asList(sp(c).getString("ondateVisti", "").split("\n")));
        if (!l.isEmpty() && nome.equals(l.get(0))) return;
        l.remove(nome);
        l.remove("");
        l.add(0, nome);
        while (l.size() > 40) l.remove(l.size() - 1);
        sp(c).edit().putString("ondateVisti", String.join("\n", l)).apply();
    }

    private static Ringtone suoneria;

    /** Il suono di notifica del telefono, rispettando silenzioso e vibrazione. */
    static void suona(Context c) {
        AudioManager am = c.getSystemService(AudioManager.class);
        if (am == null || am.getRingerMode() == AudioManager.RINGER_MODE_SILENT) return;
        // come "sveglia", altrimenti il Non disturbare zittirebbe anche questo; il volume resta quello delle notifiche
        AudioAttributes at = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
        try {
            Vibrator v = c.getSystemService(Vibrator.class);
            if (v != null && v.hasVibrator()) v.vibrate(VibrationEffect.createWaveform(new long[]{0, 60, 90, 60}, -1), at);
        } catch (Exception ignored) { }
        if (am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL || am.getMode() != AudioManager.MODE_NORMAL) return;
        try {
            if (suoneria != null && suoneria.isPlaying()) suoneria.stop();
            Ringtone r = RingtoneManager.getRingtone(c.getApplicationContext(), RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION));
            if (r == null) return;
            r.setAudioAttributes(at);
            float not = am.getStreamVolume(AudioManager.STREAM_NOTIFICATION) / (float) Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_NOTIFICATION));
            if (not <= 0) return;
            float sv = am.getStreamVolume(AudioManager.STREAM_ALARM) / (float) Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_ALARM));
            if (Build.VERSION.SDK_INT >= 28) { r.setLooping(false); r.setVolume(Math.min(1f, sv <= 0 ? 1f : not / sv)); }
            suoneria = r;
            r.play();
        } catch (Exception ignored) { }
    }
}
