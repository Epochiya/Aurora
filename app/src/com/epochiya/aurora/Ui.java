package com.epochiya.aurora;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.widget.TextView;

/** Small view factory so every screen shares the same sizes, colors and focus styling. */
final class Ui {
    static final int INK = 0xFF0B1020;
    static final int GLASS = 0x1FFFFFFF;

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
        if (medium) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    GradientDrawable round(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    /** Glass background that turns solid accent when focused. */
    StateListDrawable focusBackground(int accent, float radiusDp) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, round(accent, radiusDp));
        s.addState(new int[0], round(GLASS, radiusDp));
        return s;
    }

    static ColorStateList focusText(int normal) {
        return new ColorStateList(new int[][]{{android.R.attr.state_focused}, {}}, new int[]{INK, normal});
    }

    TextView button(String label, int accent) {
        TextView b = text(16, Color.WHITE, true);
        b.setText(label);
        b.setFocusable(true);
        b.setClickable(true);
        b.setPadding(dp(20), dp(10), dp(20), dp(10));
        b.setBackground(focusBackground(accent, 22));
        b.setTextColor(focusText(Color.WHITE));
        return b;
    }

    TextView sectionTitle(String title) {
        TextView t = text(14, 0x99FFFFFF, true);
        t.setText(title.toUpperCase());
        t.setLetterSpacing(0.12f);
        t.setPadding(0, dp(16), 0, dp(2));
        return t;
    }
}
