package com.epochiya.aurora;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Night light and brightness, laid out like Windows / One UI: sliders on the left, a before/after preview
 * on the right. While this screen is open the real filter pauses so the preview is a fair comparison.
 */
public class NightLightActivity extends Activity {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private Prefs prefs;
    private Ui ui;
    private PreviewView preview;
    private TextView onValue, scheduleValue, warning;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        ui = new Ui(this, prefs);
        int accent = ui.accent;

        FrameLayout root = new FrameLayout(this);
        LauncherActivity.Backdrop bg = new LauncherActivity.Backdrop(this);
        android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(dm);
        ui.wallpaper = Wallpaper.current(this, prefs, ui, dm.widthPixels, dm.heightPixels);
        bg.set(ui.wallpaper);
        root.addView(bg, MATCH, MATCH);
        root.setBackgroundColor(ui.s.canvas);

        LinearLayout columns = new LinearLayout(this);
        columns.setPadding(ui.dp(56), ui.dp(32), ui.dp(56), ui.dp(24));
        root.addView(columns, MATCH, MATCH);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        android.widget.ScrollView leftScroll = new android.widget.ScrollView(this);
        leftScroll.setVerticalScrollBarEnabled(false);
        leftScroll.addView(left);
        columns.addView(leftScroll, new LinearLayout.LayoutParams(0, MATCH, 1.05f));

        TextView title = ui.heading(40);
        title.setText("Night light & brightness");
        left.addView(title);
        TextView sub = ui.text(16, ui.s.muted, false);
        sub.setText("Warms the whole screen to cut blue light, and dims it further than the TV can.");
        sub.setPadding(0, ui.dp(12), 0, ui.dp(22));
        left.addView(sub);

        warning = ui.text(16, Ui.WARN_INK, true);
        warning.setBackground(ui.surface(Ui.NIGHT_ON, ui.s.rControl >= 999 ? 16 : 0, 0));
        warning.setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(10));
        warning.setText("Aurora needs \"Display over other apps\". Press OK here to open that setting.");
        warning.setFocusable(true);
        Ui.noDefaultHighlight(warning);
        warning.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            } catch (RuntimeException e) {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            }
        });
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(MATCH, WRAP);
        wlp.bottomMargin = ui.dp(12);
        left.addView(warning, wlp);

        onValue = valueRow(left, "Night light", () -> {
            prefs.cycle(Prefs.NL_ON, 2);
            changed();
        });
        slider(left, "Warmth", Prefs.NL_WARMTH, accent);
        slider(left, "Strength", Prefs.NL_STRENGTH, accent);
        slider(left, "Dim screen", Prefs.NL_DIM, accent);
        scheduleValue = valueRow(left, "Schedule", () -> {
            prefs.cycle(Prefs.NL_SCHEDULE, Prefs.SCHEDULE_NAMES.length);
            changed();
        });

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, MATCH, 1f);
        rlp.leftMargin = ui.dp(40);
        columns.addView(right, rlp);
        preview = new PreviewView(this);
        right.addView(preview, new LinearLayout.LayoutParams(MATCH, ui.dp(250)));
        TextView caption = ui.label("Left half as it is, right half with your settings");
        caption.setPadding(0, ui.dp(12), 0, 0);
        right.addView(caption);

        setContentView(root);
        changed();
    }

    @Override
    protected void onResume() {
        super.onResume();
        NightLight.setSuspended(this, true);
        warning.setVisibility(Settings.canDrawOverlays(this) ? View.GONE : View.VISIBLE);
        onValue.getRootView().post(() -> ((View) onValue.getParent()).requestFocus());
    }

    @Override
    protected void onPause() {
        NightLight.setSuspended(this, false);
        super.onPause();
    }

    private void changed() {
        boolean on = prefs.get(Prefs.NL_ON) == 1;
        onValue.setText(on ? "On" : "Off");
        scheduleValue.setText(Prefs.SCHEDULE_NAMES[prefs.get(Prefs.NL_SCHEDULE) % Prefs.SCHEDULE_NAMES.length]);
        preview.set(on ? NightLight.warmColor(prefs.get(Prefs.NL_WARMTH)) : 0,
                on ? NightLight.tintAlpha(prefs.get(Prefs.NL_STRENGTH)) : 0,
                NightLight.dimAlpha(prefs.get(Prefs.NL_DIM)));
    }

    private TextView valueRow(LinearLayout parent, String name, Runnable onClick) {
        LinearLayout row = row(parent);
        TextView label = ui.text(18, ui.s.fg, false);
        label.setText(name);
        label.setDuplicateParentStateEnabled(true);
        label.setTextColor(ui.focusText(ui.s.fg));
        row.addView(label, new LinearLayout.LayoutParams(0, WRAP, 1f));
        TextView value = ui.text(16, ui.s.muted, true);
        value.setDuplicateParentStateEnabled(true);
        value.setTextColor(ui.focusText(ui.s.muted));
        row.addView(value);
        row.setOnClickListener(v -> onClick.run());
        return value;
    }

    private void slider(LinearLayout parent, String name, String key, int accent) {
        LinearLayout row = row(parent);
        row.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top = new LinearLayout(this);
        TextView label = ui.text(18, ui.s.fg, false);
        label.setText(name);
        label.setDuplicateParentStateEnabled(true);
        label.setTextColor(ui.focusText(ui.s.fg));
        top.addView(label, new LinearLayout.LayoutParams(0, WRAP, 1f));
        TextView value = ui.text(16, ui.s.muted, true);
        value.setDuplicateParentStateEnabled(true);
        value.setTextColor(ui.focusText(ui.s.muted));
        top.addView(value);
        top.setDuplicateParentStateEnabled(true);
        row.addView(top);
        SliderView bar = new SliderView(this, ui);
        bar.setDuplicateParentStateEnabled(true);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(MATCH, ui.dp(16));
        blp.topMargin = ui.dp(8);
        row.addView(bar, blp);
        Runnable show = () -> {
            int v = prefs.get(key);
            value.setText(v + "%");
            bar.setValue(v);
        };
        show.run();
        row.setContentDescription(name + ", use left and right to adjust");
        row.setOnKeyListener((v, code, e) -> {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
            int delta = code == KeyEvent.KEYCODE_DPAD_LEFT ? -5 : code == KeyEvent.KEYCODE_DPAD_RIGHT ? 5 : 0;
            if (delta == 0) return false;
            prefs.set(key, Math.max(0, Math.min(100, prefs.get(key) + delta)));
            show.run();
            changed();
            return true;
        });
    }

    private LinearLayout row(LinearLayout parent) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(true);
        Ui.noDefaultHighlight(row);
        row.setClickable(true);
        row.setBackground(ui.focusBackground(ui.s.glass ? 18 : 0));
        row.setPadding(ui.dp(22), ui.dp(11), ui.dp(22), ui.dp(11));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.bottomMargin = ui.dp(2);
        parent.addView(row, lp);
        return row;
    }

    /** A rounded track with a filled part and a round knob. Turns dark when its row is focused (accent background). */
    static final class SliderView extends View {
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Ui ui;
        private final int accent;
        private int value;

        SliderView(Context c, Ui ui) {
            super(c);
            this.ui = ui;
            this.accent = ui.accent;
        }

        void setValue(int v) {
            value = v;
            invalidate();
        }

        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            boolean focused = isFocused() || ((View) getParent()).isFocused();
            float h = getHeight(), w = getWidth(), r = h / 2f, th = h * 0.38f;
            track.setColor(focused ? Ui.withAlpha(ui.s.onAccent, 0x55) : ui.s.panelBorder);
            fill.setColor(focused ? ui.s.onAccent : accent);
            knob.setColor(focused ? ui.s.onAccent : ui.s.fg);
            float cy = h / 2f;
            float x = r + (w - 2 * r) * value / 100f;
            canvas.drawRoundRect(new RectF(r, cy - th / 2, w - r, cy + th / 2), th, th, track);
            canvas.drawRoundRect(new RectF(r, cy - th / 2, x, cy + th / 2), th, th, fill);
            canvas.drawCircle(x, cy, r * 0.85f, knob);
        }
    }

    /** A little scene (sky, sun, hills, a white page) shown plain on the left and filtered on the right. */
    static final class PreviewView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path hills = new Path(), far = new Path();
        private final RectF rect = new RectF();
        private int tint, tintAlpha, dimAlpha;

        PreviewView(Context c) {
            super(c);
            setLayerType(LAYER_TYPE_HARDWARE, null);
        }

        void set(int tint, int tintAlpha, int dimAlpha) {
            this.tint = tint;
            this.tintAlpha = tintAlpha;
            this.dimAlpha = dimAlpha;
            invalidate();
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            far.reset();
            far.moveTo(0, h * 0.62f);
            far.cubicTo(w * 0.25f, h * 0.45f, w * 0.45f, h * 0.7f, w * 0.7f, h * 0.52f);
            far.cubicTo(w * 0.85f, h * 0.42f, w, h * 0.6f, w, h * 0.6f);
            far.lineTo(w, h);
            far.lineTo(0, h);
            far.close();
            hills.reset();
            hills.moveTo(0, h * 0.78f);
            hills.cubicTo(w * 0.3f, h * 0.62f, w * 0.6f, h * 0.9f, w, h * 0.7f);
            hills.lineTo(w, h);
            hills.lineTo(0, h);
            hills.close();
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), r = 16f * getResources().getDisplayMetrics().density;
            Path clip = new Path();
            rect.set(0, 0, w, h);
            clip.addRoundRect(rect, r, r, Path.Direction.CW);
            c.save();
            c.clipPath(clip);
            paint.setShader(new LinearGradient(0, 0, 0, h, Ui.SCENE_SKY_TOP, Ui.SCENE_SKY_BOTTOM, Shader.TileMode.CLAMP));
            c.drawRect(rect, paint);
            paint.setShader(null);
            paint.setColor(Ui.SCENE_SUN);
            c.drawCircle(w * 0.86f, h * 0.22f, h * 0.09f, paint);
            paint.setColor(Ui.SCENE_FAR);
            c.drawPath(far, paint);
            paint.setColor(Ui.SCENE_NEAR);
            c.drawPath(hills, paint);
            // a white "page" with text lines, where warmth is easiest to judge
            paint.setColor(Ui.SCENE_PAGE);
            rect.set(w * 0.27f, h * 0.12f, w * 0.73f, h * 0.6f);
            c.drawRoundRect(rect, r * 0.5f, r * 0.5f, paint);
            paint.setColor(Ui.SCENE_LINES);
            for (int i = 0; i < 5; i++) {
                float y = h * (0.2f + i * 0.075f);
                c.drawRoundRect(w * 0.31f, y, w * (i == 4 ? 0.5f : 0.69f), y + h * 0.025f, h * 0.0125f, h * 0.0125f, paint);
            }
            // filtered right half
            c.save();
            c.clipRect(w / 2f, 0, w, h);
            if (tintAlpha > 0) c.drawColor((tintAlpha << 24) | (tint & 0xFFFFFF));
            if (dimAlpha > 0) c.drawColor(dimAlpha << 24);
            c.restore();
            paint.setColor(Ui.SCENE_PAGE);
            c.drawRect(w / 2f - 1.5f, 0, w / 2f + 1.5f, h, paint);
            c.restore();
        }
    }
}
