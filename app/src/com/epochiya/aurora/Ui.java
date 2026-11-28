package com.epochiya.aurora;

/*
 * Hallmark · v2.0.0 · redesign: full · scope: app · theme: custom, two styles from the owner's references
 * (Glass after FVUI, Terminal after system24)
 * critique: a TV home that feels like a console: the wallpaper is the room, panels float on it, one focus at a time.
 * answered: the night-light preview scene is a drawn picture, kept because the owner asked for a visual preview.
 */

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.TextView;

/** The token block. Every color, face, radius, border and motion curve comes from here, per style. */
final class Ui {
    static final int GLASS = 0, TERMINAL = 1, NEON = 2, DAYLIGHT = 3, PHOSPHOR = 4;
    static final String[] STYLE_NAMES = {"Glass", "Terminal", "Neon", "Daylight", "Phosphor"};
    static final String[] FONT_NAMES = {"Style default", "Sans", "Condensed", "Serif", "Mono", "Typewriter", "Casual"};

    /** One complete look. */
    static final class Style {
        final int id;
        final int canvas;       // the ground under everything
        final int panel;        // panel fill (translucent on glass styles)
        final int panelBorder;  // panel edge
        final int control;      // resting buttons and tiles
        final int fg, body, muted, subtle, onAccent;
        final float rCard, rPanel, rControl, borderDp;
        final Typeface display, regular, strong, clockThin, clockBold;
        final boolean glass, mono, glow, light;
        final int[] accents;
        final String[] accentNames;

        Style(int id, int canvas, int panel, int panelBorder, int control, int fg, int body, int muted, int subtle,
              int onAccent, float rCard, float rPanel, float rControl, float borderDp, Typeface[] faces,
              boolean glass, boolean mono, boolean glow, boolean light, int[] accents, String[] accentNames) {
            this.id = id;
            this.canvas = canvas;
            this.panel = panel;
            this.panelBorder = panelBorder;
            this.control = control;
            this.fg = fg;
            this.body = body;
            this.muted = muted;
            this.subtle = subtle;
            this.onAccent = onAccent;
            this.rCard = rCard;
            this.rPanel = rPanel;
            this.rControl = rControl;
            this.borderDp = borderDp;
            this.display = faces[0];
            this.regular = faces[1];
            this.strong = faces[2];
            this.clockThin = faces[3];
            this.clockBold = faces[4];
            this.glass = glass;
            this.mono = mono;
            this.glow = glow;
            this.light = light;
            this.accents = accents;
            this.accentNames = accentNames;
        }

        /** The same look with a different font family. */
        Style withFaces(Typeface[] faces, boolean monoFont) {
            return new Style(id, canvas, panel, panelBorder, control, fg, body, muted, subtle, onAccent, rCard, rPanel,
                    rControl, borderDp, faces, glass, monoFont, glow, light, accents, accentNames);
        }
    }

    private static Typeface f(String family) {
        return Typeface.create(family, Typeface.NORMAL);
    }

    private static Typeface bold(String family) {
        return Typeface.create(family, Typeface.BOLD);
    }

    private static final Typeface MONO = Typeface.MONOSPACE;
    private static final Typeface[] SANS = {f("sans-serif-light"), f("sans-serif"), f("sans-serif-medium"),
            f("sans-serif-thin"), f("sans-serif-black")};
    private static final Typeface[] CONDENSED = {f("sans-serif-condensed-light"), f("sans-serif-condensed"),
            f("sans-serif-condensed-medium"), f("sans-serif-condensed-light"), bold("sans-serif-condensed")};
    private static final Typeface[] SERIF = {f("serif"), f("serif"), bold("serif"), f("serif"), bold("serif")};
    private static final Typeface[] MONOS = {MONO, MONO, Typeface.create(MONO, Typeface.BOLD), MONO,
            Typeface.create(MONO, Typeface.BOLD)};
    private static final Typeface[] TYPEWRITER = {f("cutive-mono"), f("cutive-mono"), f("cutive-mono"),
            f("cutive-mono"), f("cutive-mono")};
    private static final Typeface[] CASUAL = {f("casual"), f("casual"), bold("casual"), f("casual"), bold("casual")};

    /** The font families offered in Customize, in FONT_NAMES order (index 0 keeps the style's own). */
    static Typeface[] fontSet(int font) {
        switch (font) {
            case 1: return SANS;
            case 2: return CONDENSED;
            case 3: return SERIF;
            case 4: return MONOS;
            case 5: return TYPEWRITER;
            case 6: return CASUAL;
            default: return null;
        }
    }

    private static final String[] VIVID = {"Blue", "Purple", "Cyan", "Green", "Pink", "Gold"};

    /** Glass, after FVUI: frosted panels floating on the wallpaper, soft round shapes, a glowing accent. */
    static final Style GLASS_STYLE = new Style(GLASS,
            0xFF091218, 0x8C0B1620, 0x33FFFFFF, 0x260B1620,
            0xFFF2F6FA, 0xFFD5DEE7, 0xFFA8B3BF, 0xFF6B7785, 0xFFFFFFFF,
            20, 26, 999, 1, SANS, true, false, true, false,
            new int[]{0xFF2378C8, 0xFF7A5CF0, 0xFF138FA3, 0xFF2E9A48, 0xFFD6457F, 0xFFC08410}, VIVID);

    /** Terminal, after system24: a tiling-window-manager look, monospace, square panels labelled in their borders. */
    static final Style TERMINAL_STYLE = new Style(TERMINAL,
            0xFF141414, 0xF2141414, 0xFF383838, 0xFF262626,
            0xFFEEEEEE, 0xFFAEAEAE, 0xFF808080, 0xFF484848, 0xFF141414,
            0, 0, 0, 2, MONOS, false, true, false, false,
            new int[]{0xFF35AFC9, 0xFFB589D6, 0xFF49B8B8, 0xFF3BB693, 0xFFDF7A9B, 0xFFCBAA4B}, VIVID);

    /** Neon: a dark arcade, thin bright edges, everything focused glows in electric color. */
    static final Style NEON_STYLE = new Style(NEON,
            0xFF06060B, 0xE60A0A14, 0xFF26263D, 0xFF12121D,
            0xFFF4F4FF, 0xFFC9C9E0, 0xFF8C8CAA, 0xFF4A4A66, 0xFF06060B,
            10, 14, 10, 1.5f, CONDENSED, false, false, true, false,
            new int[]{0xFF00E1FF, 0xFFB15CFF, 0xFF00FFC6, 0xFF7CFF4F, 0xFFFF2BD6, 0xFFFFD400},
            new String[]{"Electric", "Violet", "Aqua", "Lime", "Magenta", "Volt"});

    /** Daylight: a bright, frosted living-room look for daytime viewing. */
    static final Style DAYLIGHT_STYLE = new Style(DAYLIGHT,
            0xFFE9EEF4, 0xB8FFFFFF, 0x26000000, 0x14000000,
            0xFF10161D, 0xFF2D3642, 0xFF59636F, 0xFF8A94A0, 0xFFFFFFFF,
            20, 26, 999, 1, SANS, true, false, false, true,
            new int[]{0xFF1F6FEB, 0xFF7046E0, 0xFF0E8A9C, 0xFF1F883D, 0xFFC2366F, 0xFFB06A00}, VIVID);

    /** Phosphor: an old green-screen terminal, glowing text on black glass. */
    static final Style PHOSPHOR_STYLE = new Style(PHOSPHOR,
            0xFF040A05, 0xF2050C06, 0xFF1D4A25, 0xFF0A170C,
            0xFF9CFFAE, 0xFF6FE085, 0xFF3F9F52, 0xFF1D4A25, 0xFF040A05,
            0, 0, 0, 2, MONOS, false, true, true, false,
            new int[]{0xFF39FF6A, 0xFFFFB000, 0xFF3CF0E0, 0xFFD8FFE0, 0xFFFF5FA8, 0xFF4FA8FF},
            new String[]{"Green", "Amber", "Cyan", "White", "Pink", "Blue"});

    static Style style(int id) {
        switch (id) {
            case TERMINAL: return TERMINAL_STYLE;
            case NEON: return NEON_STYLE;
            case DAYLIGHT: return DAYLIGHT_STYLE;
            case PHOSPHOR: return PHOSPHOR_STYLE;
            default: return GLASS_STYLE;
        }
    }

    // ---- fixed tokens shared by every style ----
    static final int SHEEN = 0x2EFFFFFF;        // the light that sweeps across a card on focus
    static final int EDGE_LIGHT = 0x66FFFFFF;   // thin light inner edge on rings and swatches
    static final int NIGHT_ON = 0xFFF0B72F;     // the moon icon while night light is on, and its warning box
    static final int WARN_INK = 0xFF1A1206;     // text on the warning box
    static final int SCRIM = 0x99000000;        // behind sheets and pickers
    static final int SHADOW = 0xFF000000;
    // Night-light preview scene: a daylight picture so warmth is easy to judge.
    static final int SCENE_SKY_TOP = 0xFF3B82F6, SCENE_SKY_BOTTOM = 0xFFBFDBFE, SCENE_SUN = 0xFFFDE68A,
            SCENE_FAR = 0xFF2563EB, SCENE_NEAR = 0xFF16A34A, SCENE_PAGE = 0xFFFFFFFF, SCENE_LINES = 0xFF94A3B8;
    // Stand-in app colors for the small previews in Customize (schematic tiles, not real apps).
    static final int[] PREVIEW_TILES = {0xFFE0762F, 0xFF2BA39A, 0xFF8656C9, 0xFFD24B5A, 0xFF3B8ED6, 0xFF4BA35A};

    // ---- motion tokens: one curve for movement, one spring for focus ----
    static final long DUR_FAST = 140, DUR = 280, DUR_SLOW = 520;
    static final Interpolator EMPHASIZED = new PathInterpolator(0.2f, 0f, 0f, 1f);
    static final Interpolator SPRING = new OvershootInterpolator(1.2f);
    static final Interpolator DECEL = new DecelerateInterpolator(2f);

    final Style s;
    final int accent;
    final boolean reduceMotion;
    Wallpaper wallpaper;
    private final Context context;
    private final float density;
    private final float textScale;

    Ui(Context context, Prefs prefs) {
        this(context, prefs, prefs.get(Prefs.STYLE), prefs.get(Prefs.FONT));
    }

    /** A Ui in a given style, for previews of a style that isn't chosen yet. */
    Ui(Context context, Prefs prefs, int styleId) {
        this(context, prefs, styleId, prefs.get(Prefs.FONT));
    }

    /** A Ui in a given style and font family. */
    Ui(Context context, Prefs prefs, int styleId, int font) {
        this.context = context;
        this.density = context.getResources().getDisplayMetrics().density;
        this.textScale = prefs.textScale();
        Style base = style(styleId % STYLE_NAMES.length);
        Typeface[] faces = fontSet(font % FONT_NAMES.length);
        this.s = faces == null ? base : base.withFaces(faces, font == 4 || font == 5);
        this.accent = s.accents[prefs.get(Prefs.ACCENT) % s.accents.length];
        this.reduceMotion = prefs.reduceMotion();
    }

    /**
     * The focus ring as a solid band whose outer edge is exactly the card's rounded edge, so no artwork can show
     * outside it at the corners (a stroked outline leaves slivers there).
     */
    static final class Ring extends Drawable {
        private final Paint band = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF outer = new RectF(), inner = new RectF();
        private final float width, radius, edgeWidth;

        Ring(int color, float width, float radius, int edgeColor, float edgeWidth) {
            this.width = width;
            this.radius = radius;
            this.edgeWidth = edgeWidth;
            band.setColor(color);
            edge.setColor(edgeColor);
        }

        @Override
        public void draw(Canvas c) {
            outer.set(getBounds());
            inner.set(outer);
            inner.inset(width, width);
            float ri = Math.max(0, radius - width);
            path.reset();
            path.setFillType(Path.FillType.EVEN_ODD);
            path.addRoundRect(outer, radius, radius, Path.Direction.CW);
            path.addRoundRect(inner, ri, ri, Path.Direction.CW);
            c.drawPath(path, band);
            if (edgeWidth > 0 && Color.alpha(edge.getColor()) > 0) {
                RectF in2 = new RectF(inner);
                in2.inset(edgeWidth, edgeWidth);
                float r2 = Math.max(0, ri - edgeWidth);
                path.reset();
                path.setFillType(Path.FillType.EVEN_ODD);
                path.addRoundRect(inner, ri, ri, Path.Direction.CW);
                path.addRoundRect(in2, r2, r2, Path.Direction.CW);
                c.drawPath(path, edge);
            }
        }

        @Override
        public void setAlpha(int alpha) {
            band.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    int dp(float v) {
        return Math.round(v * density);
    }

    float px(float dp) {
        return dp * density;
    }

    TextView text(float sp, int color, boolean strong) {
        TextView t = new TextView(context);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp * textScale);
        t.setTextColor(color);
        t.setTypeface(strong ? s.strong : s.regular);
        if (s.mono) t.setLetterSpacing(-0.03f);
        return t;
    }

    /** Large titles. */
    TextView heading(float sp) {
        TextView t = text(sp, s.fg, !s.mono);
        if (!s.mono) t.setLetterSpacing(-0.015f);
        t.setIncludeFontPadding(false);
        return t;
    }

    /** Labels and hints: a step smaller, sentence case, untracked, muted. */
    TextView label(String str) {
        TextView t = text(15, s.muted, true);
        t.setText(str);
        return t;
    }

    TextView sectionTitle(String title) {
        TextView t = text(18, s.fg, true);
        t.setText(title);
        return t;
    }

    /** A small pill (Glass) or bracket box (Terminal) holding a real number. */
    TextView counter(int n) {
        TextView t = text(13, s.fg, true);
        t.setText(String.valueOf(n));
        t.setBackground(surface(s.control, s.glass ? 999 : 0, s.panelBorder));
        t.setPadding(dp(9), dp(2), dp(9), dp(2));
        return t;
    }

    GradientDrawable surface(int color, float radiusDp, int border) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radiusDp >= 999 ? dp(200) : dp(radiusDp));
        if (border != 0) d.setStroke(Math.max(1, dp(s.borderDp)), border);
        return d;
    }

    /** Buttons and rows: resting control surface, filled with the accent the instant they are focused. */
    StateListDrawable focusBackground(float radiusDp) {
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_focused}, surface(accent, radiusDp, 0));
        d.addState(new int[0], surface(s.control, radiusDp, s.panelBorder));
        d.setEnterFadeDuration(0);
        d.setExitFadeDuration(0);
        return d;
    }

    ColorStateList focusText(int normal) {
        return new ColorStateList(new int[][]{{android.R.attr.state_focused}, {}}, new int[]{s.onAccent, normal});
    }

    /** A panel: frosted glass showing the blurred wallpaper behind it, or a bordered box with its label in the border. */
    Drawable panel(View host, String label) {
        return s.glass ? new GlassPanel(host, this, s.panel) : new TermPanel(this, label);
    }

    /**
     * A panel that floats over other screens (pickers, the app sheet). Glass here can only blur the wallpaper, not
     * the screen beneath, so it is made nearly solid; otherwise the text underneath would show through.
     */
    Drawable overlayPanel(View host, String label) {
        return s.glass ? new GlassPanel(host, this, withAlpha(s.canvas, 0xEB)) : new TermPanel(this, label);
    }

    TextView button(String label) {
        TextView b = text(16, s.fg, true);
        b.setText(label);
        b.setFocusable(true);
        b.setClickable(true);
        noDefaultHighlight(b);
        b.setPadding(dp(20), dp(11), dp(20), dp(11));
        b.setBackground(focusBackground(s.rControl));
        b.setTextColor(focusText(s.fg));
        return b;
    }

    static int withAlpha(int color, int alpha) {
        return (alpha << 24) | (color & 0xFFFFFF);
    }

    /** Lift a focused control with the spring, or settle it back; instant when motion is reduced. */
    static void focusScale(View v, boolean focused, float scale, boolean reduceMotion) {
        float target = focused ? scale : 1f;
        if (reduceMotion) {
            v.setScaleX(target);
            v.setScaleY(target);
        } else {
            v.animate().scaleX(target).scaleY(target).setDuration(DUR).setInterpolator(focused ? SPRING : EMPHASIZED).start();
        }
    }

    /** Controls here draw their own focus state; Android 8+ would add a grey wash on top. */
    static void noDefaultHighlight(View v) {
        if (android.os.Build.VERSION.SDK_INT >= 26) v.setDefaultFocusHighlightEnabled(false);
    }

    /** Fade and rise into place, once, after {@code delay}. Skipped (already visible) when motion is reduced. */
    static void enter(View v, long delay, float rise, boolean reduceMotion) {
        if (reduceMotion) return;
        v.setAlpha(0f);
        v.setTranslationY(rise);
        v.animate().alpha(1f).translationY(0f).setStartDelay(delay).setDuration(DUR_SLOW)
                .setInterpolator(EMPHASIZED).start();
    }

    // ------------------------------------------------------------------------------------------------------

    /**
     * Frosted glass without live blur (Android 11 has none for views): the wallpaper is blurred once, and each
     * panel draws the part of that blurred image that sits behind it, then a tint and a hairline edge.
     */
    static final class GlassPanel extends Drawable {
        private final View host;
        private final Ui ui;
        private final Paint image = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF box = new RectF();
        private final Rect src = new Rect();
        private final RectF dst = new RectF();
        private final int[] loc = new int[2];

        GlassPanel(View host, Ui ui, int tint) {
            this.host = host;
            this.ui = ui;
            fill.setColor(tint);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(Math.max(1, ui.dp(1)));
            edge.setColor(ui.s.panelBorder);
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            float r = ui.px(ui.s.rPanel);
            box.set(b);
            clip.reset();
            clip.addRoundRect(box, r, r, Path.Direction.CW);
            c.save();
            c.clipPath(clip);
            Bitmap blur = ui.wallpaper == null ? null : ui.wallpaper.blur;
            if (blur != null) {
                host.getLocationInWindow(loc);
                View root = host.getRootView();
                src.set(0, 0, blur.getWidth(), blur.getHeight());
                dst.set(-loc[0], -loc[1], -loc[0] + root.getWidth(), -loc[1] + root.getHeight());
                dst.offset(b.left, b.top);
                c.drawBitmap(blur, src, dst, image);
            }
            c.drawRect(box, fill);
            c.restore();
            float h = edge.getStrokeWidth() / 2f;
            box.inset(h, h);
            c.drawRoundRect(box, r, r, edge);
        }

        @Override
        public void setAlpha(int alpha) {
            fill.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** A system24-style panel: a square border with its name cut into the top edge. */
    static final class TermPanel extends Drawable {
        private final Ui ui;
        private final String label;
        private final Paint fill = new Paint();
        private final Paint edge = new Paint();
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);

        TermPanel(Ui ui, String label) {
            this.ui = ui;
            this.label = label;
            fill.setColor(ui.s.panel);
            fill.setAntiAlias(true);
            edge.setAntiAlias(true);
            edge.setColor(ui.s.panelBorder);
            text.setColor(ui.s.muted);
            text.setTypeface(ui.s.strong);
            text.setTextSize(ui.px(14));
        }

        @Override
        @SuppressWarnings("deprecation")
        public void draw(Canvas c) {
            Rect b = getBounds();
            float w = Math.max(1, ui.px(ui.s.borderDp));
            float top = b.top + ui.px(9);
            float r = ui.px(ui.s.rPanel);
            RectF box = new RectF(b.left + w / 2, top + w / 2, b.right - w / 2, b.bottom - w / 2);
            c.drawRoundRect(box, r, r, fill);
            float gapStart = b.left + Math.max(ui.px(14), r), gapEnd = gapStart;
            if (label != null && !label.isEmpty()) gapEnd = gapStart + text.measureText(label) + ui.px(12);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(w);
            c.save();
            if (gapEnd > gapStart) c.clipRect(gapStart, top - w, gapEnd, top + w * 2, android.graphics.Region.Op.DIFFERENCE);
            c.drawRoundRect(box, r, r, edge);
            c.restore();
            if (gapEnd > gapStart) c.drawText(label, gapStart + ui.px(6), top + ui.px(5), text);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
