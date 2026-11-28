package com.epochiya.aurora;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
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
 * Full-screen backdrop made from the focused app's own artwork. The banner is shrunk to a tiny bitmap and
 * stretched back up, which blurs it for almost nothing; switching apps cross-fades between two images.
 */
final class ArtView extends View {
    private static final int W = 48, H = 27;
    private static final long FADE_MS = 450;

    private final Map<String, Bitmap> cache = new HashMap<>();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint shade = new Paint();
    private final Paint side = new Paint();
    private final Rect src = new Rect(0, 0, W, H);
    private final RectF dst = new RectF();
    private Bitmap current, previous;
    private long fadeStart;
    private boolean enabled = true;

    ArtView(Context c) {
        super(c);
    }

    void setEnabledArt(boolean on) {
        enabled = on;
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
        fadeStart = SystemClock.uptimeMillis();
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        // Enlarged so the soft edges sit off screen; darker at the bottom and left for readable text.
        dst.set(-w * 0.1f, -h * 0.15f, w * 1.1f, h * 1.15f);
        shade.setShader(new LinearGradient(0, 0, 0, h, 0x660A0D16, 0xF20A0D16, Shader.TileMode.CLAMP));
        side.setShader(new LinearGradient(0, 0, w, 0, 0x990A0D16, 0x000A0D16, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (current == null) return;
        float t = Math.min(1f, (SystemClock.uptimeMillis() - fadeStart) / (float) FADE_MS);
        if (previous != null && t < 1f) {
            paint.setAlpha(Math.round(150 * (1 - t)));
            canvas.drawBitmap(previous, src, dst, paint);
        }
        paint.setAlpha(Math.round(150 * t));
        canvas.drawBitmap(current, src, dst, paint);
        canvas.drawPaint(shade);
        canvas.drawPaint(side);
        if (t < 1f) postInvalidateOnAnimation();
    }
}
