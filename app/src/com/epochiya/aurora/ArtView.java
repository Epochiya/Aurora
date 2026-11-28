package com.epochiya.aurora;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;

import java.util.HashMap;
import java.util.Map;

/**
 * Full-screen backdrop made from the focused app's own artwork, printed as moonlight: a duotone from the
 * midnight ground (shadows) to pale blue ink (highlights). The banner is shrunk to a tiny bitmap and stretched
 * back up, which blurs it for almost nothing; switching apps cross-fades between two images.
 */
final class ArtView extends View {
    private static final int W = 48, H = 27;
    private static final long FADE_MS = 450;
    private static final int ART_ALPHA = 120;

    private final Map<String, Bitmap> cache = new HashMap<>();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint shade = new Paint();
    private final Paint side = new Paint();
    private final Rect src = new Rect(0, 0, W, H);
    private final RectF dst = new RectF();
    private Bitmap current, previous;
    private long fadeStart;
    private boolean enabled = true;
    private boolean reduceMotion;

    ArtView(Context c) {
        super(c);
        paint.setColorFilter(new ColorMatrixColorFilter(duotone(Ui.PAPER, Ui.INK_2)));
    }

    /** Maps each pixel's luminance onto the line from {@code dark} to {@code light}. */
    private static ColorMatrix duotone(int dark, int light) {
        float[] d = {(dark >> 16) & 0xFF, (dark >> 8) & 0xFF, dark & 0xFF};
        float[] l = {(light >> 16) & 0xFF, (light >> 8) & 0xFF, light & 0xFF};
        float[] m = new float[20];
        for (int i = 0; i < 3; i++) {
            float span = (l[i] - d[i]) / 255f;
            m[i * 5] = 0.2126f * span;
            m[i * 5 + 1] = 0.7152f * span;
            m[i * 5 + 2] = 0.0722f * span;
            m[i * 5 + 4] = d[i];
        }
        m[18] = 1f;
        return new ColorMatrix(m);
    }

    void setEnabledArt(boolean on, boolean reduceMotion) {
        enabled = on;
        this.reduceMotion = reduceMotion;
        if (!on) current = previous = null;
        invalidate();
    }

    void show(String key, Drawable art) {
        if (!enabled || art == null) return;
        Bitmap b = cache.get(key);
        if (b == null) {
            b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
            art.setBounds(0, 0, W, H);
            art.draw(new Canvas(b));
            if (cache.size() > 40) cache.clear();
            cache.put(key, b);
        }
        if (b == current) return;
        previous = current;
        current = b;
        fadeStart = reduceMotion ? 0 : SystemClock.uptimeMillis();
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        // Enlarged so the soft edges sit off screen; deeper at the bottom and left so text stays readable.
        dst.set(-w * 0.1f, -h * 0.15f, w * 1.1f, h * 1.15f);
        int p = Ui.PAPER & 0xFFFFFF;
        shade.setShader(new LinearGradient(0, 0, 0, h, 0x55000000 | p, 0xF5000000 | p, Shader.TileMode.CLAMP));
        side.setShader(new LinearGradient(0, 0, w, 0, 0xB3000000 | p, p, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (current == null) return;
        float t = Math.min(1f, (SystemClock.uptimeMillis() - fadeStart) / (float) FADE_MS);
        if (previous != null && t < 1f) {
            paint.setAlpha(Math.round(ART_ALPHA * (1 - t)));
            canvas.drawBitmap(previous, src, dst, paint);
        }
        paint.setAlpha(Math.round(ART_ALPHA * t));
        canvas.drawBitmap(current, src, dst, paint);
        canvas.drawPaint(shade);
        canvas.drawPaint(side);
        if (t < 1f) postInvalidateOnAnimation();
    }
}
