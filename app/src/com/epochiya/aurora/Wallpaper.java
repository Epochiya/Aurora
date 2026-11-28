package com.epochiya.aurora;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The room behind everything. Built-in backgrounds are painted at full screen resolution (so they are never
 * blocky); custom pictures are center-cropped to the screen, optionally blurred and dimmed. Every wallpaper also
 * carries a small, heavily blurred copy that Glass panels show through themselves.
 */
final class Wallpaper {
    static final int NEBULA = 0, SOLID = 1, BLACK = 2, IMAGE = 3;
    static final String[] BUILT_IN_NAMES = {"Nebula", "Solid", "Pure black"};
    private static final int MAX_IMPORT_EDGE = 2560;
    private static final long MAX_IMPORT_BYTES = 25L * 1024 * 1024;

    final Bitmap full;   // screen-sized picture, or null for a flat color
    final Bitmap blur;   // small blurred copy for glass panels, or null
    final int color;     // flat color under everything

    private static Wallpaper cached;
    private static String cachedKey;

    private Wallpaper(Bitmap full, Bitmap blur, int color) {
        this.full = full;
        this.blur = blur;
        this.color = color;
    }

    /** The wallpaper for the current settings, rendered once and reused until a setting changes. */
    static synchronized Wallpaper current(Context c, Prefs p, Ui ui, int w, int h) {
        int mode = p.get(Prefs.BACKGROUND);
        String file = p.wallpaperFile();
        if (mode == IMAGE && !file(c, file).exists()) mode = NEBULA;
        String key = mode + "|" + file + "|" + p.get(Prefs.BG_BLUR) + "|" + p.dimPercent() + "|" + ui.s.id + "|"
                + ui.accent + "|" + w + "x" + h;
        if (key.equals(cachedKey) && cached != null) return cached;
        cached = render(c, mode, file, p.get(Prefs.BG_BLUR), p.dimPercent(), ui, w, h);
        cachedKey = key;
        return cached;
    }

    static Wallpaper render(Context c, int mode, String file, int blurLevel, int dim, Ui ui, int w, int h) {
        if (mode == BLACK) return new Wallpaper(null, null, Color.BLACK);
        if (mode == SOLID) return new Wallpaper(null, ui.s.glass ? smallBlur(solid(ui.s.canvas)) : null, ui.s.canvas);
        Bitmap full = mode == IMAGE ? loadImage(file(c, file), w, h) : null;
        if (full == null) full = nebula(ui, w, h);
        if (mode == IMAGE && blurLevel > 0) {
            Bitmap small = Bitmap.createScaledBitmap(full, Math.max(1, w / 6), Math.max(1, h / 6), true);
            boxBlur(small, blurLevel == 1 ? 3 : 8);
            full = Bitmap.createScaledBitmap(small, w, h, true);
        }
        if (mode == IMAGE && dim > 0) {
            Canvas cv = new Canvas(full);
            cv.drawColor(Ui.withAlpha(Color.BLACK, Math.round(dim / 100f * 255)));
        }
        Bitmap blur = smallBlur(full);
        return new Wallpaper(full, blur, ui.s.canvas);
    }

    /** A small preview of a background, for Customize. */
    static Bitmap thumb(Context c, int mode, String file, Ui ui, int w, int h) {
        Wallpaper wp = render(c, mode, file, 0, 0, ui, w, h);
        if (wp.full != null) return wp.full;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        b.eraseColor(wp.color);
        return b;
    }

    private static Bitmap solid(int color) {
        Bitmap b = Bitmap.createBitmap(16, 9, Bitmap.Config.ARGB_8888);
        b.eraseColor(color);
        return b;
    }

    private static Bitmap smallBlur(Bitmap full) {
        Bitmap small = Bitmap.createScaledBitmap(full, Math.max(1, full.getWidth() / 8), Math.max(1, full.getHeight() / 8), true);
        if (small == full) small = full.copy(Bitmap.Config.ARGB_8888, true);
        boxBlur(small, 6);
        return small;
    }

    /**
     * Nebula: deep night color lit from two corners by the accent and a neighboring hue (never a purple-to-blue
     * sweep). Painted at full resolution with dithering so the gradient stays smooth on a big screen.
     */
    private static Bitmap nebula(Ui ui, int w, int h) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        cv.drawColor(ui.s.canvas);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        float strength = ui.s.light ? 0.5f : ui.s.glass ? 1f : 0.45f;
        int a = ui.accent, n = shiftHue(a, -38f), deep = shiftHue(a, 24f);
        glow(cv, p, w * 0.12f, h * 1.05f, w * 0.85f, a, Math.round(0.62f * 255 * strength));
        glow(cv, p, w * 0.95f, h * -0.12f, w * 0.75f, n, Math.round(0.46f * 255 * strength));
        glow(cv, p, w * 0.62f, h * 0.55f, w * 0.5f, deep, Math.round(0.16f * 255 * strength));
        return b;
    }

    private static void glow(Canvas cv, Paint p, float x, float y, float r, int color, int alpha) {
        int rgb = color & 0xFFFFFF;
        p.setShader(new RadialGradient(x, y, r, new int[]{(alpha << 24) | rgb, ((alpha / 3) << 24) | rgb, rgb},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        cv.drawCircle(x, y, r, p);
    }

    static int shiftHue(int color, float degrees) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hsv[0] = (hsv[0] + degrees + 360f) % 360f;
        return Color.HSVToColor(hsv);
    }

    /** Decodes a picture no larger than needed and center-crops it to fill the screen. */
    private static Bitmap loadImage(File f, int w, int h) {
        if (!f.exists()) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        if (o.outWidth <= 0 || o.outHeight <= 0) return null;
        o.inJustDecodeBounds = false;
        o.inSampleSize = sample(o.outWidth, o.outHeight, w, h);
        Bitmap src = BitmapFactory.decodeFile(f.getPath(), o);
        if (src == null) return null;
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        float scale = Math.max(w / (float) src.getWidth(), h / (float) src.getHeight());
        float dw = src.getWidth() * scale, dh = src.getHeight() * scale;
        RectF dst = new RectF((w - dw) / 2f, (h - dh) / 2f, (w + dw) / 2f, (h + dh) / 2f);
        new Canvas(out).drawBitmap(src, null, dst, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG));
        src.recycle();
        return out;
    }

    private static int sample(int sw, int sh, int w, int h) {
        int s = 1;
        while (sw / (s * 2) >= w && sh / (s * 2) >= h) s *= 2;
        return s;
    }

    /** Three passes of a box blur approximate a Gaussian; done once, on a small image. */
    static void boxBlur(Bitmap b, int radius) {
        int w = b.getWidth(), h = b.getHeight();
        int[] px = new int[w * h], tmp = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        for (int pass = 0; pass < 3; pass++) {
            blurLine(px, tmp, w, h, radius, true);
            blurLine(tmp, px, w, h, radius, false);
        }
        b.setPixels(px, 0, w, 0, 0, w, h);
    }

    private static void blurLine(int[] in, int[] out, int w, int h, int r, boolean horizontal) {
        int lines = horizontal ? h : w, len = horizontal ? w : h;
        int div = r * 2 + 1;
        for (int line = 0; line < lines; line++) {
            int sa = 0, sr = 0, sg = 0, sb = 0;
            for (int i = -r; i <= r; i++) {
                int c = in[index(line, Math.min(len - 1, Math.max(0, i)), w, horizontal)];
                sa += c >>> 24; sr += (c >> 16) & 0xFF; sg += (c >> 8) & 0xFF; sb += c & 0xFF;
            }
            for (int i = 0; i < len; i++) {
                out[index(line, i, w, horizontal)] = ((sa / div) << 24) | ((sr / div) << 16) | ((sg / div) << 8) | (sb / div);
                int add = in[index(line, Math.min(len - 1, i + r + 1), w, horizontal)];
                int rem = in[index(line, Math.max(0, i - r), w, horizontal)];
                sa += (add >>> 24) - (rem >>> 24);
                sr += ((add >> 16) & 0xFF) - ((rem >> 16) & 0xFF);
                sg += ((add >> 8) & 0xFF) - ((rem >> 8) & 0xFF);
                sb += (add & 0xFF) - (rem & 0xFF);
            }
        }
    }

    private static int index(int line, int i, int w, boolean horizontal) {
        return horizontal ? line * w + i : i * w + line;
    }

    // ---------- custom pictures ----------

    static File dir(Context c) {
        File d = new File(c.getFilesDir(), "wallpapers");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    static File file(Context c, String name) {
        return new File(dir(c), name == null ? "" : new File(name).getName());
    }

    /** Custom pictures, newest first. */
    static List<String> list(Context c) {
        String[] names = dir(c).list((d, n) -> n.endsWith(".jpg"));
        List<String> out = new ArrayList<>();
        if (names == null) return out;
        Arrays.sort(names);
        for (int i = names.length - 1; i >= 0; i--) out.add(names[i]);
        return out;
    }

    /**
     * Reads a picture from any stream, checks it really is an image, shrinks it to at most 2560 px on its long edge
     * and stores it as a fresh JPEG. The original bytes are never kept, so nothing but pixels is saved.
     */
    static String importImage(Context c, InputStream in) throws IOException {
        byte[] bytes = readLimited(in);
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
        if (o.outWidth <= 0 || o.outHeight <= 0) throw new IOException("That file isn't a picture Aurora can read.");
        int s = 1;
        while (Math.max(o.outWidth, o.outHeight) / s > MAX_IMPORT_EDGE * 2) s *= 2;
        o.inJustDecodeBounds = false;
        o.inSampleSize = s;
        Bitmap b = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
        if (b == null) throw new IOException("That file isn't a picture Aurora can read.");
        float k = Math.min(1f, MAX_IMPORT_EDGE / (float) Math.max(b.getWidth(), b.getHeight()));
        if (k < 1f) {
            Bitmap scaled = Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * k), Math.round(b.getHeight() * k), true);
            if (scaled != b) b.recycle();
            b = scaled;
        }
        String name = "wp_" + System.currentTimeMillis() + ".jpg";
        try (FileOutputStream out = new FileOutputStream(file(c, name))) {
            b.compress(Bitmap.CompressFormat.JPEG, 92, out);
        } finally {
            b.recycle();
        }
        return name;
    }

    static byte[] readLimited(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
        byte[] chunk = new byte[64 * 1024];
        long total = 0;
        int n;
        while ((n = in.read(chunk)) > 0) {
            total += n;
            if (total > MAX_IMPORT_BYTES) throw new IOException("That picture is larger than 25 MB.");
            buf.write(chunk, 0, n);
        }
        return buf.toByteArray();
    }

    static void delete(Context c, String name) {
        File f = file(c, name);
        if (f.exists()) f.delete();
        synchronized (Wallpaper.class) {
            cachedKey = null;
        }
    }

    /** Draws a wallpaper (or its flat color) to fill a canvas. */
    static void draw(Canvas cv, Wallpaper wp, int w, int h, Paint paint) {
        if (wp.full == null) {
            cv.drawColor(wp.color);
            return;
        }
        cv.drawBitmap(wp.full, null, new Rect(0, 0, w, h), paint);
    }
}
