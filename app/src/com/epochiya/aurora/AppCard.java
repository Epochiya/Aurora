package com.epochiya.aurora;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * An app tile. Glass: rounded, glowing in the accent when focused, with a sweep of light. Terminal: square, a 2px
 * frame that turns accent, the name prefixed with a prompt. Artwork is never blown up past what it can hold.
 */
final class AppCard extends LinearLayout {
    interface FocusListener {
        void onCardFocused(AppCard card);
    }

    final AppEntry app;
    final FrameLayout tile;
    private final Ui ui;
    private final boolean selfScale;
    private final float focusScale;

    /**
     * @param selfScale false when a parent (the carousel) sizes cards itself
     * @param labelMode 0 never, 1 on focus, 2 always
     */
    AppCard(Context c, Ui ui, AppEntry app, int width, boolean wideArt, int labelMode, boolean selfScale,
            FocusListener listener) {
        super(c);
        this.app = app;
        this.ui = ui;
        this.selfScale = selfScale;
        this.focusScale = ui.s.glass ? 1.1f : 1.04f;
        Ui.Style s = ui.s;
        setOrientation(VERTICAL);
        setFocusable(true);
        setClickable(true);
        setClipChildren(false);
        setClipToPadding(false);
        setContentDescription(app.label);
        Ui.noDefaultHighlight(this);

        int height = Math.round(width * (wideArt ? 9f / 16f : 1f));
        tile = new FrameLayout(c);
        tile.setBackground(ui.surface(s.glass ? Ui.withAlpha(s.fg, 0x12) : s.control, s.rCard, s.glass ? 0 : s.panelBorder));
        tile.setClipToOutline(true);
        if (Build.VERSION.SDK_INT >= 28 && s.glow) {
            tile.setOutlineSpotShadowColor(ui.accent);
            tile.setOutlineAmbientShadowColor(ui.accent);
        }
        tile.addView(new Artwork(c, ui, app, wideArt), new FrameLayout.LayoutParams(-1, -1));

        final View sheen = new View(c);
        final int sheenWidth = Math.round(width * 0.42f);
        if (s.glass) {
            sheen.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0, Ui.SHEEN, 0}));
            sheen.setRotation(18f);
            tile.addView(sheen, new FrameLayout.LayoutParams(sheenWidth, Math.round(height * 1.8f), Gravity.CENTER_VERTICAL));
            sheen.setTranslationX(-sheenWidth * 1.5f);
        }
        addView(tile, new LayoutParams(width, height));

        final TextView label = ui.text(15, s.muted, true);
        label.setText(app.label);
        label.setSingleLine();
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setPadding(ui.dp(2), ui.dp(12), ui.dp(4), 0);
        label.setGravity(wideArt ? Gravity.START : Gravity.CENTER_HORIZONTAL);
        if (labelMode == 1) label.setAlpha(0f);
        if (labelMode > 0) addView(label, new LayoutParams(width, LayoutParams.WRAP_CONTENT));

        // The focus ring appears the instant focus lands. It is a solid band whose outer edge is exactly the tile's
        // rounded edge, so artwork can never peek out at the corners; glass styles add a thin light inner edge.
        final Drawable focusRing = new Ui.Ring(ui.accent, ui.px(s.glass ? 4 : 3), ui.px(s.rCard),
                s.glass ? Ui.EDGE_LIGHT : 0, s.glass ? ui.px(1) : 0);
        final float lift = ui.dp(s.glow ? 24 : 0);

        // Pointing at a card (Synced's touchpad pointer, or a mouse) selects it, like moving there with the D-pad.
        setOnHoverListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_HOVER_ENTER && !isFocused()) requestFocus();
            return false;
        });

        setOnFocusChangeListener((v, focused) -> {
            tile.setForeground(focused ? focusRing : null);
            setTranslationZ(focused ? lift : 0);
            tile.setElevation(focused ? lift : 0);
            label.setTextColor(focused ? s.fg : s.muted);
            label.setText(s.mono && focused ? "> " + app.label : app.label);
            if (this.selfScale) Ui.focusScale(this, focused, ui.reduceMotion ? 1.04f : focusScale, ui.reduceMotion);
            if (labelMode == 1) {
                if (ui.reduceMotion) label.setAlpha(focused ? 1f : 0f);
                else label.animate().alpha(focused ? 1f : 0f).setDuration(Ui.DUR).setInterpolator(Ui.EMPHASIZED).start();
            }
            if (s.glass && !ui.reduceMotion) {
                sheen.animate().cancel();
                sheen.setTranslationX(-sheenWidth * 1.5f);
                if (focused) {
                    sheen.animate().translationX(width + sheenWidth * 0.5f).setStartDelay(90).setDuration(720)
                            .setInterpolator(Ui.DECEL).start();
                }
            }
            if (focused && listener != null) listener.onCardFocused(this);
        });
    }

    /** OK down dips the card in; OK up lets it spring back as the app opens. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        if (selfScale && !ui.reduceMotion && (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER)) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                animate().scaleX(focusScale * 0.94f).scaleY(focusScale * 0.94f).setDuration(Ui.DUR_FAST)
                        .setInterpolator(Ui.EMPHASIZED).start();
            } else if (e.getAction() == KeyEvent.ACTION_UP) {
                Ui.focusScale(this, isFocused(), focusScale, false);
            }
        }
        return super.dispatchKeyEvent(e);
    }

    /**
     * Draws an app's artwork as sharp as it can be. A banner fills the tile when it has enough pixels; when it is
     * small, the tile takes the banner's own edge color and the banner sits in the middle at a size it can hold.
     * Apps without a banner show their (high-density) icon on the tile.
     */
    static final class Artwork extends View {
        private static final float MAX_UPSCALE = 1.35f;
        private final Drawable art;
        private final boolean banner;
        private final int edge;
        private final int pixelWidth;

        Artwork(Context c, Ui ui, AppEntry app, boolean wide) {
            super(c);
            banner = wide && app.banner != null;
            art = banner ? app.banner : app.icon;
            Bitmap bmp = art instanceof BitmapDrawable ? ((BitmapDrawable) art).getBitmap() : null;
            pixelWidth = bmp == null ? Integer.MAX_VALUE : bmp.getWidth();
            edge = banner ? edgeColor(small(art)) : 0;
        }

        /** A tiny rendering of any drawable (bitmap or vector), to read its edge color. */
        private static Bitmap small(Drawable d) {
            Bitmap b = Bitmap.createBitmap(32, 18, Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, 32, 18);
            d.draw(new Canvas(b));
            return b;
        }

        private static int edgeColor(Bitmap b) {
            int w = b.getWidth(), h = b.getHeight();
            int[] pts = {b.getPixel(1, 1), b.getPixel(w - 2, 1), b.getPixel(1, h - 2), b.getPixel(w - 2, h - 2),
                    b.getPixel(w / 2, 1), b.getPixel(w / 2, h - 2)};
            int r = 0, g = 0, bl = 0;
            for (int p : pts) {
                r += (p >> 16) & 0xFF;
                g += (p >> 8) & 0xFF;
                bl += p & 0xFF;
            }
            return 0xFF000000 | ((r / pts.length) << 16) | ((g / pts.length) << 8) | (bl / pts.length);
        }

        @Override
        protected void onDraw(Canvas c) {
            if (art == null) return;
            int w = getWidth(), h = getHeight();
            if (banner) {
                // Keep the banner's 16:9 shape, never stretch it, and never enlarge it past what its pixels hold;
                // any space around it takes the banner's own edge color.
                c.drawColor(edge);
                float dw = Math.min(w, h * 16f / 9f);
                if (pixelWidth != Integer.MAX_VALUE) dw = Math.min(dw, pixelWidth * MAX_UPSCALE);
                float dh = dw * 9f / 16f;
                art.setBounds(Math.round((w - dw) / 2), Math.round((h - dh) / 2), Math.round((w + dw) / 2),
                        Math.round((h + dh) / 2));
            } else {
                int s = Math.round(Math.min(w, h) * 0.5f);
                art.setBounds((w - s) / 2, (h - s) / 2, (w + s) / 2, (h + s) / 2);
            }
            art.draw(c);
        }
    }
}
