package it.chobady.satori;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/**
 * Lettore musicale "glass": vetro smerigliato con la copertina sfocata dietro, bordo luminoso,
 * titolo e artista, barra di avanzamento trascinabile con i tempi e comandi ⏮ ⏯ ⏭.
 * Si aggiorna da solo (posizione e play/pausa) finché è sullo schermo.
 */
@SuppressLint("ViewConstructor")
final class GlassPlayer extends FrameLayout {

    private final MediaController mc;
    private final Runnable after;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Barra barra;
    private final TextView tempo, resto;
    private final ImageView playBtn;
    private boolean suonava;
    private final long durata;
    private View contenuto;
    private final Runnable tick = new Runnable() {
        @Override public void run() { aggiorna(); h.postDelayed(this, 500); }
    };

    GlassPlayer(Context c, MediaController mc, Runnable after, View.OnClickListener onInfo) {
        super(c);
        this.mc = mc;
        this.after = after;
        MediaMetadata md = mc.getMetadata();
        durata = md.getLong(MediaMetadata.METADATA_KEY_DURATION);
        final float r = dp(20);

        // forma: angoli tondi e ritaglio
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r); }
        });
        setClipToOutline(true);
        setElevation(dp(6));

        // 1) sfondo: la copertina enorme e sfocata
        Bitmap art = copertina(md);
        if (art != null) {
            ImageView bg = new ImageView(c);
            bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
            if (Build.VERSION.SDK_INT >= 31) {
                bg.setImageBitmap(art);
                bg.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(dp(28), dp(28), Shader.TileMode.CLAMP));
            } else {
                bg.setImageBitmap(Bitmap.createScaledBitmap(art, 12, 12, true)); // sfocatura "povera" ma efficace
            }
            bg.setScaleX(1.25f);
            bg.setScaleY(1.25f);
            addView(bg, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        // 2) velo scuro + riflesso in alto + bordo di luce
        View vetro = new View(c);
        GradientDrawable velo = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.argb(art != null ? 120 : 200, 22, 22, 26), Color.argb(art != null ? 165 : 215, 10, 10, 12),
                        Color.argb(art != null ? 200 : 230, 6, 6, 8)});
        velo.setCornerRadius(r);
        velo.setStroke(Math.max(1, dp(1)), Color.argb(60, 255, 255, 255));
        vetro.setBackground(velo);
        addView(vetro, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 3) contenuto, compatto: [copertina | titolo e artista | ⏮ ⏯ ⏭] e sotto [tempo ─── barra ─── resto]
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), dp(11), dp(10), dp(8));
        addView(col, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        contenuto = col;
        // riflesso di luce sul bordo alto del vetro
        View riflesso = new View(c);
        GradientDrawable luce = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.argb(34, 255, 255, 255), Color.argb(0, 255, 255, 255)});
        riflesso.setBackground(luce);
        addView(riflesso, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(28)));

        LinearLayout top = new LinearLayout(c);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        if (art != null) {
            ImageView img = new ImageView(c);
            img.setImageBitmap(art);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            final float ri = dp(10);
            img.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), ri); }
            });
            img.setClipToOutline(true);
            img.setElevation(dp(3));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(44), dp(44));
            lp.rightMargin = dp(12);
            top.addView(img, lp);
        }
        LinearLayout info = new LinearLayout(c);
        info.setOrientation(LinearLayout.VERTICAL);
        CharSequence title = md.getText(MediaMetadata.METADATA_KEY_TITLE);
        CharSequence artist = md.getText(MediaMetadata.METADATA_KEY_ARTIST);
        TextView t = testo(String.valueOf(title), 15, Color.WHITE, Prefs.MEDIUM);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        t.setMarqueeRepeatLimit(-1);
        t.setSelected(true); // titolo lungo: scorre piano
        info.addView(t);
        String sub = artist != null && artist.length() > 0 ? artist.toString()
                : Prefs.label(c, mc.getPackageName()).toLowerCase(Locale.getDefault());
        TextView a = testo(sub, 12, Color.argb(185, 255, 255, 255), Prefs.LIGHT);
        a.setSingleLine(true);
        a.setEllipsize(TextUtils.TruncateAt.END);
        a.setPadding(0, dp(1), 0, 0);
        info.addView(a);
        // tutto il riquadro (tranne comandi e barra) apre l'app che sta suonando
        if (onInfo != null) {
            setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                v.animate().scaleX(0.98f).scaleY(0.98f).setDuration(80)
                        .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(140).start()).start();
                onInfo.onClick(v);
            });
        }
        top.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final String pkg = mc.getPackageName();
        top.addView(bottone(MediaGlyph.PREV, "Brano precedente", pkg, Music.PREV, false));
        suonava = Music.isPlaying(mc);
        playBtn = bottone(suonava ? MediaGlyph.PAUSE : MediaGlyph.PLAY, suonava ? "Pausa" : "Riproduci", pkg, Music.TOGGLE, true);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(44), dp(44));
        plp.leftMargin = dp(2);
        plp.rightMargin = dp(2);
        top.addView(playBtn, plp);
        top.addView(bottone(MediaGlyph.NEXT, "Brano successivo", pkg, Music.NEXT, false));
        col.addView(top);

        // tempo · barra · resto, su una riga sola
        LinearLayout riga = new LinearLayout(c);
        riga.setOrientation(LinearLayout.HORIZONTAL);
        riga.setGravity(Gravity.CENTER_VERTICAL);
        riga.setPadding(0, dp(4), dp(2), 0);
        tempo = testo("0:00", 10.5f, Color.argb(170, 255, 255, 255), Prefs.REGULAR);
        tempo.setMinWidth(dp(34));
        resto = testo("", 10.5f, Color.argb(170, 255, 255, 255), Prefs.REGULAR);
        resto.setMinWidth(dp(38));
        resto.setGravity(Gravity.END);
        barra = new Barra(c);
        riga.addView(tempo);
        riga.addView(barra, new LinearLayout.LayoutParams(0, dp(22), 1f));
        riga.addView(resto);
        if (durata <= 0) riga.setVisibility(GONE); // radio e dirette: niente barra
        col.addView(riga);
        aggiorna();
    }

    /** L'altezza la decide il contenuto: sfondo e vetro si adattano (la copertina non allunga il riquadro). */
    @Override protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        contenuto.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        int hh = contenuto.getMeasuredHeight();
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            if (v == contenuto) continue;
            int ch = v.getLayoutParams().height > 0 ? v.getLayoutParams().height : hh;
            v.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(ch, MeasureSpec.EXACTLY));
        }
        setMeasuredDimension(w, hh);
    }

    // ------------------------------------------------------------------ aggiornamento

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); h.post(tick); }

    @Override protected void onDetachedFromWindow() { h.removeCallbacks(tick); super.onDetachedFromWindow(); }

    private long posizione() {
        PlaybackState st = mc.getPlaybackState();
        if (st == null) return 0;
        long p = st.getPosition();
        if (st.getState() == PlaybackState.STATE_PLAYING && st.getLastPositionUpdateTime() > 0) {
            p += (long) ((SystemClock.elapsedRealtime() - st.getLastPositionUpdateTime()) * st.getPlaybackSpeed());
        }
        return Math.max(0, durata > 0 ? Math.min(p, durata) : p);
    }

    private void aggiorna() {
        boolean ora = Music.isPlaying(mc);
        if (ora != suonava) {
            suonava = ora;
            playBtn.setImageDrawable(new MediaGlyph(ora ? MediaGlyph.PAUSE : MediaGlyph.PLAY, Color.WHITE, dp(2), dp(17)));
            playBtn.setContentDescription(ora ? "Pausa" : "Riproduci");
        }
        if (durata <= 0 || barra.trascino) return;
        long p = posizione();
        barra.setFrazione(p / (float) durata);
        tempo.setText(mmss(p));
        resto.setText("-" + mmss(durata - p));
    }

    private static String mmss(long ms) {
        long s = ms / 1000;
        return s >= 3600 ? String.format(Locale.ITALIAN, "%d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
                : String.format(Locale.ITALIAN, "%d:%02d", s / 60, s % 60);
    }

    private boolean puoSpostare() {
        PlaybackState st = mc.getPlaybackState();
        return st != null && (st.getActions() & PlaybackState.ACTION_SEEK_TO) != 0;
    }

    // ------------------------------------------------------------------ pezzi

    private ImageView bottone(int kind, String desc, String pkg, int cmd, boolean principale) {
        ImageView b = new ImageView(getContext());
        int size = principale ? dp(17) : dp(15);
        b.setImageDrawable(new MediaGlyph(kind, Color.WHITE, dp(2), size));
        b.setContentDescription(desc);
        b.setClickable(true);
        b.setFocusable(true);
        if (principale) {
            // il tasto play è un piccolo disco di vetro
            GradientDrawable disco = new GradientDrawable();
            disco.setShape(GradientDrawable.OVAL);
            disco.setColor(Color.argb(46, 255, 255, 255));
            disco.setStroke(Math.max(1, dp(1)), Color.argb(70, 255, 255, 255));
            b.setBackground(disco);
            int pad = (dp(44) - size) / 2;
            b.setPadding(pad, pad, pad, pad);
        } else {
            int pad = (dp(40) - size) / 2;
            b.setPadding(pad, pad, pad, pad);
            b.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
        }
        b.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            v.animate().scaleX(0.86f).scaleY(0.86f).setDuration(90)
                    .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(180).start()).start();
            Music.command(getContext(), pkg, cmd);
            h.postDelayed(this::aggiorna, 250);
            if (after != null && cmd != Music.TOGGLE) { v.postDelayed(after, 450); v.postDelayed(after, 1300); }
        });
        return b;
    }

    private TextView testo(String s, float sp, int color, android.graphics.Typeface tf) {
        TextView t = new TextView(getContext());
        t.setText(Emoji.apply(getContext(), s));
        t.setTextSize(Prefs.sz(sp));
        t.setTextColor(color);
        t.setTypeface(tf);
        t.setShadowLayer(dp(3), 0, dp(1), Color.argb(90, 0, 0, 0));
        return t;
    }

    private static Bitmap copertina(MediaMetadata md) {
        String[] keys = {MediaMetadata.METADATA_KEY_ALBUM_ART, MediaMetadata.METADATA_KEY_ART, MediaMetadata.METADATA_KEY_DISPLAY_ICON};
        for (String k : keys) {
            try { Bitmap b = md.getBitmap(k); if (b != null) return b; } catch (Exception ignored) { }
        }
        return null;
    }

    private int dp(float v) { return Prefs.dp(getContext(), v); }

    /** Barra sottile: si ingrossa quando la tocchi e la trascini per spostarti nel brano. */
    private final class Barra extends View {
        private float frazione;
        boolean trascino;
        private final Paint traccia = new Paint(Paint.ANTI_ALIAS_FLAG), pieno = new Paint(Paint.ANTI_ALIAS_FLAG),
                pallino = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rr = new RectF();

        Barra(Context c) {
            super(c);
            traccia.setColor(Color.argb(60, 255, 255, 255));
            pallino.setColor(Color.WHITE);
            pallino.setShadowLayer(dp(4), 0, 0, Color.argb(120, 255, 255, 255));
            setLayerType(LAYER_TYPE_SOFTWARE, pallino);
        }

        void setFrazione(float f) { frazione = Math.max(0, Math.min(1, f)); invalidate(); }

        @Override protected void onDraw(Canvas c) {
            float spessore = trascino ? dp(5) : dp(3);
            float cy = getHeight() / 2f, x0 = dp(8), x1 = getWidth() - dp(8);
            rr.set(x0, cy - spessore / 2, x1, cy + spessore / 2);
            c.drawRoundRect(rr, spessore, spessore, traccia);
            float xp = x0 + (x1 - x0) * frazione;
            pieno.setShader(new LinearGradient(x0, 0, Math.max(x0 + 1, xp), 0,
                    Color.argb(170, 255, 255, 255), Color.WHITE, Shader.TileMode.CLAMP));
            rr.set(x0, cy - spessore / 2, xp, cy + spessore / 2);
            c.drawRoundRect(rr, spessore, spessore, pieno);
            c.drawCircle(xp, cy, trascino ? dp(7) : dp(4.5f), pallino);
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (!puoSpostare() || durata <= 0) return false;
            float x0 = dp(8), x1 = getWidth() - dp(8);
            float f = (e.getX() - x0) / (x1 - x0);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    trascino = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    // fallthrough
                case MotionEvent.ACTION_MOVE:
                    setFrazione(f);
                    long p = (long) (frazione * durata);
                    tempo.setText(mmss(p));
                    resto.setText("-" + mmss(durata - p));
                    return true;
                case MotionEvent.ACTION_UP:
                    setFrazione(f);
                    try { mc.getTransportControls().seekTo((long) (frazione * durata)); } catch (Exception ignored) { }
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    trascino = false;
                    invalidate();
                    h.postDelayed(GlassPlayer.this::aggiorna, 300);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    trascino = false;
                    invalidate();
                    return true;
                default:
                    return true;
            }
        }
    }
}
