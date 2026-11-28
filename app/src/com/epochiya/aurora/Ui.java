package com.epochiya.aurora;

/*
 * Hallmark · v2.0.0 · redesign: full · scope: app · theme: Midnight (deal: manual)
 * critique: a cold, calm night instrument; the focused app's art is the only picture, printed as moonlight.
 * answered: the night-light preview scene is a drawn picture, kept because the owner asked for a visual preview.
 */

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.widget.TextView;

/** The token block: every color, face and size the app draws with comes from here. */
final class Ui {
    // ---- color tokens (Midnight, converted from OKLCH) ----
    static final int PAPER = 0xFF02071D;      // the ground, to every edge
    static final int PAPER_2 = 0xFF071129;    // one step lighter: resting controls and tiles
    static final int PAPER_3 = 0xFF0F1C37;    // two steps: raised surfaces
    static final int INK = 0xFFE7F0F9;        // titles and values
    static final int INK_2 = 0xFFBDDCF7;      // moonlight highlights in the backdrop
    static final int MUTED = 0xFF98A9C1;      // labels, meta, hints
    static final int RULE = 0xFF1C2A48;       // hairlines and slider tracks
    static final int RULE_2 = 0xFF364868;
    static final int ACCENT_INK = 0xFF040C22; // text on an accent fill
    static final int FOCUS_EDGE = 0xFFFFFFFF; // inner edge of the focus ring, readable on any banner
    static final int SHADOW = 0xFF000007;     // shadows in the ground's own dark

    // Accent choices (Settings → Accent color). Azure is Midnight's own signal.
    static final int AZURE = 0xFF6BCBF7, TEAL = 0xFF4CD7C8, VIOLET = 0xFFAA9DF1,
            ROSE = 0xFFF08698, AMBER = 0xFFF7C15F, LIME = 0xFFADE173;

    // Night-light preview scene: a daylight picture so warmth is easy to judge.
    static final int SCENE_SKY_TOP = 0xFF3B82F6, SCENE_SKY_BOTTOM = 0xFFBFDBFE, SCENE_SUN = 0xFFFDE68A,
            SCENE_FAR = 0xFF2563EB, SCENE_NEAR = 0xFF16A34A, SCENE_PAGE = 0xFFFFFFFF, SCENE_LINES = 0xFF94A3B8;

    // ---- type tokens: one family, three weights ----
    static final Typeface FACE_DISPLAY = Typeface.create("sans-serif-light", Typeface.NORMAL);
    static final Typeface FACE_BODY = Typeface.create("sans-serif", Typeface.NORMAL);
    static final Typeface FACE_TITLE = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    static final float TRACKING_DISPLAY = -0.015f;

    // ---- shape tokens: Midnight is square end to end ----
    static final float RADIUS = 0;

    private final Context context;
    private final float density;
    private final float textScale;

    Ui(Context context, Prefs prefs) {
        this.context = context;
        this.density = context.getResources().getDisplayMetrics().density;
        this.textScale = prefs.textScale();
    }

    int dp(float v) {
        return Math.round(v * density);
    }

    TextView text(float sp, int color, boolean medium) {
        TextView t = new TextView(context);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp * textScale);
        t.setTextColor(color);
        t.setTypeface(medium ? FACE_TITLE : FACE_BODY);
        return t;
    }

    /** Light display cut for titles and the clock. */
    TextView display(float sp) {
        TextView t = text(sp, INK, false);
        t.setTypeface(FACE_DISPLAY);
        t.setLetterSpacing(TRACKING_DISPLAY);
        t.setIncludeFontPadding(false);
        return t;
    }

    /** Labels, section names, hints: a step smaller, sentence case, untracked, muted. */
    TextView label(String s) {
        TextView t = text(15, MUTED, true);
        t.setText(s);
        return t;
    }

    GradientDrawable surface(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(RADIUS);
        return d;
    }

    /** A paper-2 surface that fills with the accent the instant it is focused. */
    StateListDrawable focusBackground(int accent) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, surface(accent));
        s.addState(new int[0], surface(PAPER_2));
        s.setEnterFadeDuration(0);
        s.setExitFadeDuration(0);
        return s;
    }

    static ColorStateList focusText(int normal) {
        return new ColorStateList(new int[][]{{android.R.attr.state_focused}, {}}, new int[]{ACCENT_INK, normal});
    }

    /** Controls here draw their own focus state; Android 8+ would add a grey wash on top. */
    static void noDefaultHighlight(android.view.View v) {
        if (android.os.Build.VERSION.SDK_INT >= 26) v.setDefaultFocusHighlightEnabled(false);
    }

    TextView button(String label, int accent) {
        TextView b = text(16, INK, true);
        b.setText(label);
        b.setFocusable(true);
        Ui.noDefaultHighlight(b);
        b.setClickable(true);
        b.setPadding(dp(20), dp(10), dp(20), dp(10));
        b.setBackground(focusBackground(accent));
        b.setTextColor(focusText(INK));
        return b;
    }

    TextView sectionTitle(String title) {
        TextView t = label(title);
        t.setPadding(0, dp(20), 0, dp(2));
        return t;
    }
}
