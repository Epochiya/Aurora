package com.epochiya.aurora;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/**
 * The ground behind everything. Midnight is a flat midnight blue to every edge; Pure black is black;
 * Aurora (opt-in) adds slowly drifting color painted into a tiny bitmap and stretched, so it costs almost nothing.
 */
final class AuroraView extends View {
    static final int AURORA = 0, MIDNIGHT = 1, BLACK = 2;
    private static final int W = 160, H = 90;
    private static final long FRAME_MS = 66;

    private final Bitmap buffer = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
    private final Canvas bufferCanvas = new Canvas(buffer);
    private final Paint blob = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stretch = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint shade = new Paint();
    private final Rect src = new Rect(0, 0, W, H);
    private final RectF dst = new RectF();
    private final int[] colors = new int[3];
    private final long start = SystemClock.uptimeMillis();

    private int mode = MIDNIGHT;
    private boolean animate;
    private boolean running;

    AuroraView(Context c) {
        super(c);
    }

    void configure(int mode, int accent, boolean reduceMotion) {
        this.mode = mode;
        this.animate = mode == AURORA && !reduceMotion;
        colors[0] = accent;
        colors[1] = shiftHue(accent, 70f);
        colors[2] = shiftHue(accent, -60f);
        invalidate();
    }

    void setRunning(boolean running) {
        this.running = running;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        dst.set(0, 0, w, h);
        int s = Ui.SHADOW & 0xFFFFFF;
        shade.setShader(new LinearGradient(0, 0, 0, h, 0x33000000 | s, 0xA6000000 | s, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (mode == BLACK) {
            canvas.drawColor(Color.BLACK);
            return;
        }
        if (mode == MIDNIGHT) {
            canvas.drawColor(Ui.PAPER);
            return;
        }
        float t = animate ? (SystemClock.uptimeMillis() - start) / 1000f : 12f;
        bufferCanvas.drawColor(Ui.PAPER);
        drawBlob(0.22f + 0.14f * sin(t, 0.07f), 0.30f + 0.16f * cos(t, 0.05f), 0.55f, colors[0], 0x99);
        drawBlob(0.80f + 0.10f * cos(t, 0.06f), 0.22f + 0.14f * sin(t, 0.08f), 0.48f, colors[1], 0x77);
        drawBlob(0.55f + 0.18f * sin(t, 0.045f), 0.95f + 0.08f * cos(t, 0.07f), 0.62f, colors[2], 0x66);
        canvas.drawBitmap(buffer, src, dst, stretch);
        canvas.drawRect(dst, shade);
        if (animate && running) postInvalidateDelayed(FRAME_MS);
    }

    private void drawBlob(float cx, float cy, float r, int color, int alpha) {
        float x = cx * W, y = cy * H, radius = r * W;
        int rgb = color & 0x00FFFFFF;
        blob.setShader(new RadialGradient(x, y, radius, rgb | (alpha << 24), rgb, Shader.TileMode.CLAMP));
        bufferCanvas.drawCircle(x, y, radius, blob);
    }

    private static float sin(float t, float speed) {
        return (float) Math.sin(t * speed * 2 * Math.PI);
    }

    private static float cos(float t, float speed) {
        return (float) Math.cos(t * speed * 2 * Math.PI);
    }

    private static int shiftHue(int color, float degrees) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hsv[0] = (hsv[0] + degrees + 360f) % 360f;
        return Color.HSVToColor(hsv);
    }
}
