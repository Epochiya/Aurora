package com.epochiya.aurora;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.WindowManager;

import java.util.Calendar;

/**
 * System-wide night light and extra dimming. Android TV boxes have no built-in night light and HDMI output
 * ignores the brightness setting, so this draws a warm, see-through layer over every app (like Twilight
 * or f.lux). The layer never takes focus or input.
 */
public class NightLight extends Service {
    private static final long CHECK_EVERY_MS = 60_000;

    /** While the Night light screen is open, the preview shows the effect instead of the whole screen. */
    static volatile boolean suspended;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager windows;
    private FilterView layer;
    private boolean attached;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, CHECK_EVERY_MS);
        }
    };

    // ---------- control from the app ----------

    /** Starts or stops the service to match the current settings. */
    static void sync(Context c) {
        Prefs p = new Prefs(c);
        Intent i = new Intent(c, NightLight.class);
        if (p.get(Prefs.NL_ON) == 1 || p.get(Prefs.NL_DIM) > 0) {
            if (!Settings.canDrawOverlays(c)) return;
            try {
                c.startForegroundService(i);
            } catch (RuntimeException ignored) {
                // Not allowed right now (rare on TV); the launcher will try again next time it opens.
            }
        } else {
            c.stopService(i);
        }
    }

    static boolean scheduledNow(Prefs p) {
        int[] hours = Prefs.SCHEDULE_HOURS[p.get(Prefs.NL_SCHEDULE) % Prefs.SCHEDULE_HOURS.length];
        if (hours == null) return true;
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return hours[0] <= hours[1] ? (h >= hours[0] && h < hours[1]) : (h >= hours[0] || h < hours[1]);
    }

    /** Warmth 0..100 maps to roughly 4500 K down to 1200 K (deep amber), like Windows / One UI at full. */
    static int warmColor(int warmth) {
        double kelvin = 4500 - warmth * 33;
        double t = kelvin / 100;
        double r = 255, g, b;
        g = t <= 66 ? 99.4708025861 * Math.log(t) - 161.1195681661 : 288.1221695283 * Math.pow(t - 60, -0.0755148492);
        if (t >= 66) b = 255;
        else if (t <= 19) b = 0;
        else b = 138.5177312231 * Math.log(t - 10) - 305.0447927307;
        return Color.rgb((int) r, clamp(g), clamp(b));
    }

    /** The tint and dimming layers as alpha values (0..255). */
    static int tintAlpha(int strength) {
        return Math.round(strength / 100f * 0.62f * 255);
    }

    static int dimAlpha(int dim) {
        return Math.round(dim / 100f * 0.8f * 255);
    }

    private static int clamp(double v) {
        return (int) Math.max(0, Math.min(255, v));
    }

    // ---------- service ----------

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("nightlight", "Night light", NotificationManager.IMPORTANCE_MIN));
        startForeground(2, new Notification.Builder(this, "nightlight")
                .setSmallIcon(R.drawable.ic_moon)
                .setContentTitle("Night light")
                .build());
        windows = getSystemService(WindowManager.class);
        layer = new FilterView(this);
        handler.post(tick);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        refresh();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(tick);
        detach();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void refresh() {
        Prefs p = new Prefs(this);
        boolean tint = p.get(Prefs.NL_ON) == 1 && scheduledNow(p);
        int dim = p.get(Prefs.NL_DIM);
        if (p.get(Prefs.NL_ON) == 0 && dim == 0) {
            stopSelf();
            return;
        }
        layer.set(tint ? warmColor(p.get(Prefs.NL_WARMTH)) : 0, tint ? tintAlpha(p.get(Prefs.NL_STRENGTH)) : 0, dimAlpha(dim));
        boolean visible = !suspended && (tint || dim > 0);
        if (visible && !attached) attach();
        else if (!visible && attached) detach();
    }

    /** Called by the Night light screen when it opens or closes. */
    static void setSuspended(Context c, boolean value) {
        suspended = value;
        if (Settings.canDrawOverlays(c)) sync(c);
    }

    private void attach() {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        try {
            windows.addView(layer, lp);
            attached = true;
        } catch (RuntimeException ignored) {
            // Overlay permission revoked.
        }
    }

    private void detach() {
        if (!attached) return;
        windows.removeView(layer);
        attached = false;
    }

    /** Warm tint, then black for dimming. */
    static final class FilterView extends View {
        private int tint, tintAlpha, dimAlpha;

        FilterView(Context c) {
            super(c);
        }

        void set(int tint, int tintAlpha, int dimAlpha) {
            this.tint = tint;
            this.tintAlpha = tintAlpha;
            this.dimAlpha = dimAlpha;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (tintAlpha > 0) canvas.drawColor((tintAlpha << 24) | (tint & 0xFFFFFF));
            if (dimAlpha > 0) canvas.drawColor(dimAlpha << 24);
        }
    }
}
