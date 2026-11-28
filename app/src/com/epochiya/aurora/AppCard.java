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

/**
 * A 16:9 app tile. Unfocused tiles sit back slightly; the focused one grows, gets a white ring and an
 * accent-colored glow, and shows its name.
 */
final class AppCard extends LinearLayout {
    private static final Interpolator EASE = new DecelerateInterpolator(2.2f);
    private static final float RESTING_ALPHA = 0.82f;

    interface FocusListener {
        void onCardFocused(AppCard card);
    }

    final AppEntry app;

    AppCard(Context c, Ui ui, AppEntry app, int width, int accent, boolean labelsOnFocus, boolean reduceMotion,
            FocusListener listener) {
        super(c);
        this.app = app;
        setOrientation(VERTICAL);
        setFocusable(true);
        setClickable(true);
        setClipChildren(false);
        setClipToPadding(false);
        setContentDescription(app.label);
        setAlpha(RESTING_ALPHA);

        int height = Math.round(width * 9f / 16f);
        final FrameLayout tile = new FrameLayout(c);
        GradientDrawable bg = ui.round(0x26FFFFFF, 16);
        tile.setBackground(bg);
        tile.setClipToOutline(true);
        tile.setOutlineSpotShadowColor(accent);
        tile.setOutlineAmbientShadowColor(accent);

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

        final TextView label = ui.text(13, 0xCCFFFFFF, true);
        label.setText(app.label);
        label.setSingleLine();
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setGravity(Gravity.CENTER_HORIZONTAL);
        label.setPadding(ui.dp(4), ui.dp(10), ui.dp(4), 0);
        if (labelsOnFocus) label.setAlpha(0f);
        addView(label, new LayoutParams(width, LayoutParams.WRAP_CONTENT));

        // Thick accent ring with a thin white inner edge: visible on dark, white and colorful banners alike.
        GradientDrawable outer = new GradientDrawable();
        outer.setCornerRadius(ui.dp(16));
        outer.setStroke(ui.dp(5), accent);
        GradientDrawable inner = new GradientDrawable();
        inner.setCornerRadius(ui.dp(11));
        inner.setStroke(ui.dp(2), Color.WHITE);
        final android.graphics.drawable.LayerDrawable ring =
                new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{outer, inner});
        int inset = ui.dp(5);
        ring.setLayerInset(1, inset, inset, inset, inset);
        final float lift = ui.dp(18);

        // Pointing at a card (Synced's touchpad pointer, or a mouse) selects it, like moving there with the D-pad.
        setOnHoverListener((v, e) -> {
            if (e.getAction() == android.view.MotionEvent.ACTION_HOVER_ENTER && !isFocused()) requestFocus();
            return false;
        });

        setOnFocusChangeListener((v, focused) -> {
            float scale = focused ? (reduceMotion ? 1.06f : 1.13f) : 1f;
            if (reduceMotion) {
                setScaleX(scale);
                setScaleY(scale);
                setAlpha(focused ? 1f : RESTING_ALPHA);
                if (labelsOnFocus) label.setAlpha(focused ? 1f : 0f);
            } else {
                animate().scaleX(scale).scaleY(scale).alpha(focused ? 1f : RESTING_ALPHA)
                        .setDuration(200).setInterpolator(EASE).start();
                if (labelsOnFocus) label.animate().alpha(focused ? 1f : 0f).setDuration(160).start();
            }
            setTranslationZ(focused ? lift : 0);
            tile.setElevation(focused ? lift : 0);
            tile.setForeground(focused ? ring : null);
            label.setTextColor(focused ? Color.WHITE : 0xCCFFFFFF);
            if (focused && listener != null) listener.onCardFocused(this);
        });
    }
}
