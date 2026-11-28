package com.epochiya.aurora;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A 16:9 app tile with its name underneath. Grows, lifts and gets an accent ring on focus. */
final class AppCard extends LinearLayout {
    private static final Interpolator EASE = new DecelerateInterpolator(2f);
    private static final int LABEL_DIM = 0xB3FFFFFF;

    AppCard(Context c, Ui ui, AppEntry app, int width, int accent, boolean labelsOnFocus, boolean reduceMotion) {
        super(c);
        setOrientation(VERTICAL);
        setFocusable(true);
        setClickable(true);
        setClipChildren(false);
        setContentDescription(app.label);

        int height = Math.round(width * 9f / 16f);
        final FrameLayout tile = new FrameLayout(c);
        tile.setBackground(ui.round(Ui.GLASS, 14));
        tile.setClipToOutline(true);

        ImageView image = new ImageView(c);
        if (app.banner != null) {
            image.setImageDrawable(app.banner);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            tile.addView(image, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        } else {
            image.setImageDrawable(app.icon);
            int s = Math.round(height * 0.55f);
            tile.addView(image, new FrameLayout.LayoutParams(s, s, Gravity.CENTER));
        }
        addView(tile, new LayoutParams(width, height));

        final TextView label = ui.text(13, LABEL_DIM, false);
        label.setText(app.label);
        label.setSingleLine();
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setPadding(ui.dp(4), ui.dp(8), ui.dp(4), 0);
        if (labelsOnFocus) label.setVisibility(INVISIBLE);
        addView(label, new LayoutParams(width, LayoutParams.WRAP_CONTENT));

        final GradientDrawable ring = new GradientDrawable();
        ring.setCornerRadius(ui.dp(14));
        ring.setStroke(ui.dp(3), accent);
        final float lift = ui.dp(10);

        setOnFocusChangeListener((v, focused) -> {
            float scale = focused ? (reduceMotion ? 1.04f : 1.1f) : 1f;
            if (reduceMotion) {
                setScaleX(scale);
                setScaleY(scale);
            } else {
                animate().scaleX(scale).scaleY(scale).setDuration(170).setInterpolator(EASE).start();
            }
            setTranslationZ(focused ? lift : 0);
            tile.setElevation(focused ? lift : 0);
            tile.setForeground(focused ? ring : null);
            label.setTextColor(focused ? Color.WHITE : LABEL_DIM);
            if (labelsOnFocus) label.setVisibility(focused ? VISIBLE : INVISIBLE);
        });
    }
}
