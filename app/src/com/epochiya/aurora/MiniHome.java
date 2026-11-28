package com.epochiya.aurora;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * A miniature of the home screen for Customize: the chosen style, layout, clock position, accent and wallpaper,
 * drawn as a schematic so each option shows what it will look like before you pick it.
 */
final class MiniHome extends View {
    private final Ui.Style s;
    private final int layout, clockPos, accent;
    private final Bitmap wallpaper;
    private final int wallpaperColor;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF r = new RectF();
    private float u;

    MiniHome(Context c, Ui.Style s, int layout, int clockPos, int accent, Bitmap wallpaper, int wallpaperColor) {
        super(c);
        this.s = s;
        this.layout = layout;
        this.clockPos = clockPos;
        this.accent = accent;
        this.wallpaper = wallpaper;
        this.wallpaperColor = wallpaperColor;
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        u = w / 100f;
        if (wallpaper != null) {
            r.set(0, 0, w, h);
            c.drawBitmap(wallpaper, null, r, p);
        } else {
            c.drawColor(wallpaperColor);
        }
        if (layout == Prefs.DOCK) dock(c, w, h);
        else if (layout == Prefs.TILES) tiles(c, w, h);
        else if (layout == Prefs.GRID) grid(c, w, h);
        else if (layout == Prefs.MINIMAL) minimal(c, w, h);
        else if (layout == Prefs.HUD) hud(c, w, h);
        else carousel(c, w, h);
    }

    private void grid(Canvas c, float w, float h) {
        clock(c, clockX(w, 6, 18), 4.5f * u, 6f, false);
        chips(c, clockPos == 2 ? 6 * u : w - 6 * u - 15 * u, 5 * u);
        RectF fav = new RectF(6 * u, h * 0.3f, w - 6 * u, h * 0.52f);
        panel(c, fav, "favorites");
        RectF all = new RectF(6 * u, h * 0.57f, w - 6 * u, h + 4 * u);
        panel(c, all, "all apps");
        float cw = (fav.width() - 8 * u) / 6f;
        for (int row = 0; row < 3; row++) {
            RectF box = row == 0 ? fav : all;
            float y = row == 0 ? fav.top + 3.2f * u : all.top + 3.2f * u + (row - 1) * (cw * 0.62f + 2.2f * u);
            for (int i = 0; i < 6; i++) {
                RectF t = new RectF(box.left + 2 * u + i * (cw + 0.8f * u), y, box.left + 2 * u + i * (cw + 0.8f * u) + cw,
                        y + cw * 0.56f);
                card(c, t, Ui.PREVIEW_TILES[(i + row) % Ui.PREVIEW_TILES.length], row == 0 && i == 0, 255);
            }
        }
    }

    private void minimal(Canvas c, float w, float h) {
        chips(c, clockPos == 2 ? 6 * u : w - 6 * u - 15 * u, 5 * u);
        clock(c, clockX(w, 10, 42), h * 0.26f, 17f, true);
        float s = 7 * u, total = 5 * s + 4 * 2.2f * u + 12 * u, x = (w - total) / 2, y = h - 15 * u;
        for (int i = 0; i < 5; i++) {
            RectF t = new RectF(x, y, x + s, y + s);
            card(c, t, Ui.PREVIEW_TILES[i % Ui.PREVIEW_TILES.length], i == 0, 255);
            x += s + 2.2f * u;
        }
        r.set(x + 0.8f * u, y + 1.6f * u, x + 12 * u, y + s - 1.6f * u);
        control(c, r);
    }

    private void hud(Canvas c, float w, float h) {
        float cx = w / 2, cy = h / 2, rr = h * 0.25f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, 0.25f * u));
        p.setColor(Ui.withAlpha(s.fg, 0x55));
        c.drawCircle(cx, cy, rr, p);
        p.setColor(accent);
        p.setStrokeWidth(0.6f * u);
        RectF ring = new RectF(cx - rr * 1.22f, cy - rr * 1.22f, cx + rr * 1.22f, cy + rr * 1.22f);
        for (int k = 0; k < 3; k++) c.drawArc(ring, 20 + k * 120, 54, false, p);
        float m = 4 * u, len = 7 * u;
        c.drawLine(m, m, m + len, m, p);
        c.drawLine(m, m, m, m + len, p);
        c.drawLine(w - m, h - m, w - m - len, h - m, p);
        c.drawLine(w - m, h - m, w - m, h - m - len, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(s.fg);
        p.setTypeface(s.mono ? s.regular : s.display);
        p.setTextSize(6.5f * u);
        p.setTextAlign(Paint.Align.CENTER);
        c.drawText("13:25", cx, cy + 2.2f * u, p);
        p.setTextAlign(Paint.Align.LEFT);
        for (int i = 0; i < 6; i++) {
            double a = Math.PI / 2 - i * Math.PI / 3;
            float depth = (float) ((Math.sin(a) + 1) / 2), k = 0.6f + 0.5f * depth;
            float x = cx + w * 0.37f * (float) Math.cos(a), y = cy + h * 0.36f * (float) Math.sin(a);
            float cw = 11 * u * k, ch = cw * 9 / 16f;
            RectF t = new RectF(x - cw / 2, y - ch / 2, x + cw / 2, y + ch / 2);
            card(c, t, Ui.PREVIEW_TILES[i], i == 0, Math.round(80 + 175 * depth * depth));
        }
    }

    private void carousel(Canvas c, float w, float h) {
        clock(c, clockX(w, 6, 22), 6 * u, 7.5f, false);
        chips(c, clockPos == 2 ? 6 * u : w - 6 * u - 15 * u, 6.5f * u);
        float cy = h * 0.52f, bw = 27 * u, bh = bw * 9 / 16f;
        for (int i = -2; i <= 2; i++) {
            float k = i == 0 ? 1f : 0.74f, cw = bw * k, ch = bh * k;
            float cx = w / 2 + i * (bw * 0.86f);
            r.set(cx - cw / 2, cy - ch / 2, cx + cw / 2, cy + ch / 2);
            card(c, r, Ui.PREVIEW_TILES[(i + 5) % Ui.PREVIEW_TILES.length], i == 0, i == 0 ? 255 : Math.abs(i) == 1 ? 140 : 70);
        }
        bar(c, w / 2 - 9 * u, cy + bh / 2 + 4 * u, 18 * u, 2.2f * u, s.fg);
        bar(c, w / 2 - 6 * u, cy + bh / 2 + 7.6f * u, 12 * u, 1.3f * u, s.muted);
        r.set(w / 2 - 7 * u, h - 9 * u, w / 2 + 7 * u, h - 5 * u);
        control(c, r);
    }

    private void dock(Canvas c, float w, float h) {
        chips(c, clockPos == 2 ? 6 * u : w - 6 * u - 15 * u, 5 * u);
        clock(c, clockX(w, 8, 36), h * 0.2f, 14f, true);
        float dw = 74 * u, dh = 14 * u;
        r.set((w - dw) / 2, h - dh - 6 * u, (w + dw) / 2, h - 6 * u);
        panel(c, r, "dock");
        float cw = 8 * u, ch = cw * 9 / 16f, x = r.left + 3 * u, y = r.centerY() - ch / 2 + (s.glass ? 0 : 0.8f * u);
        for (int i = 0; i < 7; i++) {
            RectF t = new RectF(x, y, x + cw, y + ch);
            card(c, t, Ui.PREVIEW_TILES[i % Ui.PREVIEW_TILES.length], i == 0, 255);
            x += cw + 1.4f * u;
        }
        RectF b = new RectF(x + 0.6f * u, y + ch * 0.15f, x + 9 * u, y + ch * 0.85f);
        control(c, b);
    }

    private void tiles(Canvas c, float w, float h) {
        float g = 2.2f * u, top = 4 * u;
        RectF left = new RectF(4 * u, top, 30 * u, h - 4 * u);
        panel(c, left, "apps");
        float y = left.top + 5 * u;
        for (int i = 0; i < 9 && y < left.bottom - 3 * u; i++) {
            if (i == 1) {
                r.set(left.left + 1.5f * u, y - 1.4f * u, left.right - 1.5f * u, y + 2 * u);
                p.setColor(accent);
                c.drawRoundRect(r, s.glass ? u : 0, s.glass ? u : 0, p);
            }
            bar(c, left.left + 3 * u, y, (i % 3 == 0 ? 15 : 11) * u, 0.9f * u, i == 1 ? s.onAccent : s.body);
            y += 4.2f * u;
        }
        RectF now = new RectF(left.right + g, top, w - 4 * u, h * 0.66f);
        panel(c, now, "now");
        RectF art = new RectF(now.left + 3 * u, now.top + 4 * u, now.right - 3 * u, now.bottom - 9 * u);
        card(c, art, Ui.PREVIEW_TILES[0], false, 255);
        bar(c, now.left + 3 * u, now.bottom - 6 * u, 16 * u, 2 * u, s.fg);
        RectF clk = new RectF(now.left, now.bottom + g, now.left + (now.width() - g) * 0.56f, h - 4 * u);
        panel(c, clk, "clock");
        float cx = clockPos == 1 ? clk.centerX() - 7 * u : clockPos == 2 ? clk.right - 17 * u : clk.left + 3 * u;
        clock(c, cx, clk.top + 3.5f * u, 7f, false);
        RectF sys = new RectF(clk.right + g, clk.top, now.right, clk.bottom);
        panel(c, sys, "system");
        for (int i = 0; i < 3; i++) {
            r.set(sys.left + 3 * u, sys.top + 3.5f * u + i * 4.2f * u, sys.right - 3 * u, sys.top + 6.4f * u + i * 4.2f * u);
            control(c, r);
        }
    }

    private float clockX(float w, float edge, float width) {
        return clockPos == 1 ? (w - width * u) / 2 : clockPos == 2 ? w - edge * u - width * u : edge * u;
    }

    private void clock(Canvas c, float x, float y, float size, boolean big) {
        p.setColor(s.fg);
        p.setTypeface(s.mono ? s.regular : big ? s.clockThin : s.display);
        p.setTextSize(size * u);
        c.drawText("13:25", x, y + size * u * 0.85f, p);
        bar(c, x + 0.3f * u, y + size * u + 1.5f * u, size * 1.4f * u, 0.9f * u, s.muted);
    }

    private void chips(Canvas c, float x, float y) {
        for (int i = 0; i < 3; i++) {
            float cw = i == 0 ? 7 * u : 3.4f * u;
            r.set(x, y, x + cw, y + 3.4f * u);
            control(c, r);
            x += cw + 1.2f * u;
        }
    }

    private void control(Canvas c, RectF b) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(s.glass ? Ui.withAlpha(s.fg, 0x26) : s.control);
        float rad = s.glass ? b.height() / 2 : 0;
        c.drawRoundRect(b, rad, rad, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, u * 0.18f));
        p.setColor(s.panelBorder);
        c.drawRoundRect(b, rad, rad, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void panel(Canvas c, RectF b, String label) {
        float rad = s.glass ? 2.4f * u : 0;
        p.setStyle(Paint.Style.FILL);
        p.setColor(s.glass ? Ui.withAlpha(s.fg, 0x1A) : Ui.withAlpha(s.canvas, 0xE6));
        c.drawRoundRect(b, rad, rad, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(s.glass ? Math.max(1f, 0.15f * u) : 0.35f * u);
        p.setColor(s.panelBorder);
        c.drawRoundRect(b, rad, rad, p);
        p.setStyle(Paint.Style.FILL);
        if (!s.glass) {
            p.setTextSize(1.8f * u);
            p.setTypeface(s.regular);
            float tw = p.measureText(label);
            p.setColor(s.canvas);
            c.drawRect(b.left + 2 * u, b.top - 1 * u, b.left + 3.4f * u + tw, b.top + 1 * u, p);
            p.setColor(s.muted);
            c.drawText(label, b.left + 2.7f * u, b.top + 0.6f * u, p);
        }
    }

    private void card(Canvas c, RectF b, int color, boolean focused, int alpha) {
        float rad = s.glass ? 1.6f * u : 0;
        p.setStyle(Paint.Style.FILL);
        p.setColor(Ui.withAlpha(color, alpha));
        c.drawRoundRect(b, rad, rad, p);
        if (!s.glass) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(0.3f * u);
            p.setColor(s.panelBorder);
            c.drawRect(b, p);
        }
        if (focused) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(0.55f * u);
            p.setColor(accent);
            RectF o = new RectF(b);
            o.inset(-0.6f * u, -0.6f * u);
            c.drawRoundRect(o, rad + 0.6f * u, rad + 0.6f * u, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private void bar(Canvas c, float x, float y, float w, float h, int color) {
        p.setColor(color);
        r.set(x, y, x + w, y + h);
        c.drawRoundRect(r, h / 2, h / 2, p);
    }
}
