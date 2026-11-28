package com.epochiya.aurora;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * A square-cut 16:9 app tile. Unfocused tiles sit back slightly; the focused one grows, lifts on a shadow in the
 * ground's own dark, and gets an accent ring with a light inner edge the instant focus arrives.
 */
final class AppCard extends LinearLayout {
    private static final Interpolator EASE = new DecelerateInterpolator(2.2f);
    private static final float RESTING_ALPHA = 0.8f;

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
        Ui.noDefaultHighlight(this);
        setAlpha(RESTING_ALPHA);

        int height = Math.round(width * 9f / 16f);
        final FrameLayout tile = new FrameLayout(c);
        tile.setBackground(ui.surface(Ui.PAPER_3));
        tile.setClipToOutline(true);
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            tile.setOutlineSpotShadowColor(Ui.SHADOW);
            tile.setOutlineAmbientShadowColor(Ui.SHADOW);
        }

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

        final TextView label = ui.text(14, Ui.MUTED, true);
        label.setText(app.label);
        label.setSingleLine();
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setGravity(Gravity.START);
        label.setPadding(0, ui.dp(10), ui.dp(4), 0);
        if (labelsOnFocus) label.setAlpha(0f);
        addView(label, new LayoutParams(width, LayoutParams.WRAP_CONTENT));

        // Accent ring with a light inner edge: readable on dark, white and colorful banners alike.
        GradientDrawable outer = new GradientDrawable();
        outer.setCornerRadius(Ui.RADIUS);
        outer.setStroke(ui.dp(4), accent);
        GradientDrawable inner = new GradientDrawable();
        inner.setCornerRadius(Ui.RADIUS);
        inner.setStroke(ui.dp(2), Ui.FOCUS_EDGE);
        final LayerDrawable ring = new LayerDrawable(new Drawable[]{outer, inner});
        int inset = ui.dp(4);
        ring.setLayerInset(1, inset, inset, inset, inset);
        final float lift = ui.dp(16);

        // Pointing at a card (Synced's touchpad pointer, or a mouse) selects it, like moving there with the D-pad.
        setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER && !isFocused()) requestFocus();
            return false;
        });

        setOnFocusChangeListener((v, focused) -> {
            // The ring, the lift and the label color change at once; only the scale eases.
            tile.setForeground(focused ? ring : null);
            setTranslationZ(focused ? lift : 0);
            tile.setElevation(focused ? lift : 0);
            label.setTextColor(focused ? Ui.INK : Ui.MUTED);
            float scale = focused ? (reduceMotion ? 1f : 1.1f) : 1f;
            if (reduceMotion) {
                setScaleX(scale);
                setScaleY(scale);
                setAlpha(focused ? 1f : RESTING_ALPHA);
                if (labelsOnFocus) label.setAlpha(focused ? 1f : 0f);
            } else {
                animate().scaleX(scale).scaleY(scale).alpha(focused ? 1f : RESTING_ALPHA)
                        .setDuration(180).setInterpolator(EASE).start();
                if (labelsOnFocus) label.animate().alpha(focused ? 1f : 0f).setDuration(140).start();
            }
            if (focused && listener != null) listener.onCardFocused(this);
        });
    }
}
