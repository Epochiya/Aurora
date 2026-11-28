package com.epochiya.aurora;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Bundle;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/**
 * Customize. Settings with a few values cycle on OK; settings with a look (style, layout, clock, accent, background)
 * open a picker that shows each option as a live preview.
 */
public class SettingsActivity extends Activity {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private Prefs prefs;
    private Ui ui;
    private FrameLayout root;
    private LauncherActivity.Backdrop backdrop;
    private LinearLayout list;
    private int rowCount, focusIndex, screenW, screenH;
    private boolean firstBuild = true;
    private FrameLayout picker;
    private LinearLayout pickerRow;
    private int builtRev = -1;

    /** One option in a picker. */
    private static final class Choice {
        final String name;
        final View preview;
        final boolean current;
        final Runnable pick;
        Runnable remove;

        Choice(String name, View preview, boolean current, Runnable pick) {
            this.name = name;
            this.preview = preview;
            this.current = current;
            this.pick = pick;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        DisplayMetrics dm = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(dm);
        screenW = dm.widthPixels;
        screenH = dm.heightPixels;
        root = new FrameLayout(this);
        backdrop = new LauncherActivity.Backdrop(this);
        root.addView(backdrop, MATCH, MATCH);
        setContentView(root);
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (prefs.rev() != builtRev) build();
    }

    @Override
    public void onBackPressed() {
        if (picker != null) closePicker();
        else super.onBackPressed();
    }

    private void build() {
        builtRev = prefs.rev();
        ui = new Ui(this, prefs);
        ui.wallpaper = Wallpaper.current(this, prefs, ui, screenW, screenH);
        backdrop.set(ui.wallpaper);
        boolean intro = firstBuild && !ui.reduceMotion;
        firstBuild = false;
        while (root.getChildCount() > 1) root.removeViewAt(1);
        picker = null;

        LinearLayout columns = new LinearLayout(this);
        columns.setPadding(ui.dp(96), ui.dp(64), ui.dp(96), 0);
        root.addView(columns, MATCH, MATCH);

        LinearLayout intro0 = new LinearLayout(this);
        intro0.setOrientation(LinearLayout.VERTICAL);
        TextView title = ui.heading(46);
        title.setText(ui.s.mono ? "customize" : "Customize");
        intro0.addView(title);
        TextView sub = ui.text(17, ui.s.muted, false);
        sub.setText("Pick a style, a layout, a clock and a background. Changes apply instantly.");
        sub.setLineSpacing(0, 1.25f);
        sub.setPadding(0, ui.dp(16), 0, 0);
        intro0.addView(sub);
        columns.addView(intro0, new LinearLayout.LayoutParams(0, WRAP, 0.34f));
        if (intro) Ui.enter(intro0, 0, ui.dp(16), false);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setClipChildren(false);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setClipChildren(false);
        list.setClipToPadding(false);
        list.setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(96));
        scroll.addView(list, new FrameLayout.LayoutParams(MATCH, WRAP));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, MATCH, 0.66f);
        slp.leftMargin = ui.dp(64);
        columns.addView(scroll, slp);
        rowCount = 0;

        LinearLayout look = group("Look", intro, 60);
        row(look, "Style", Ui.STYLE_NAMES[ui.s.id], v -> pickStyle());
        row(look, "Font", Ui.FONT_NAMES[prefs.get(Prefs.FONT) % Ui.FONT_NAMES.length], v -> pickFont());
        row(look, "Layout", Prefs.LAYOUT_NAMES[prefs.get(Prefs.LAYOUT) % Prefs.LAYOUT_NAMES.length], v -> pickLayout());
        row(look, "Accent color", ui.s.accentNames[prefs.get(Prefs.ACCENT) % 6], v -> pickAccent());

        LinearLayout clockBox = group("Clock", intro, 110);
        row(clockBox, "Clock design", Prefs.CLOCK_DESIGN_NAMES[prefs.get(Prefs.CLOCK_DESIGN) % Prefs.CLOCK_DESIGN_NAMES.length], v -> pickClock());
        row(clockBox, "Clock position", Prefs.CLOCK_POS_NAMES[prefs.get(Prefs.CLOCK_POS) % 3], v -> pickClockPos());
        cycle(clockBox, "Time format", Prefs.CLOCK, Prefs.CLOCK_NAMES);

        LinearLayout bg = group("Background", intro, 160);
        row(bg, "Background", backgroundName(), v -> pickBackground());
        cycle(bg, "Blur pictures", Prefs.BG_BLUR, Prefs.BG_BLUR_NAMES);
        String[] dims = new String[Prefs.BG_DIM_STEPS.length];
        for (int i = 0; i < dims.length; i++) dims[i] = Prefs.BG_DIM_STEPS[i] == 0 ? "Off" : Prefs.BG_DIM_STEPS[i] + "%";
        cycle(bg, "Dim pictures", Prefs.BG_DIM, dims);

        LinearLayout appsBox = group("Apps", intro, 200);
        cycle(appsBox, "Card size", Prefs.CARD_SIZE, Prefs.CARD_SIZE_NAMES);
        cycle(appsBox, "Text size", Prefs.TEXT_SIZE, Prefs.TEXT_SIZE_NAMES);
        cycle(appsBox, "App names in the list", Prefs.LABELS, Prefs.LABEL_NAMES);
        cycle(appsBox, "Reduce motion", Prefs.MOTION, Prefs.MOTION_NAMES);

        LinearLayout system = group("Screen and system", intro, 240);
        row(system, "Night light and brightness", prefs.get(Prefs.NL_ON) == 1 ? "On" : "Off",
                v -> startActivity(new Intent(this, NightLightActivity.class)));
        int hidden = prefs.hidden().size();
        row(system, "Hidden apps", hidden == 0 ? "None" : hidden + " hidden, OK shows them", v -> {
            prefs.setHidden(new HashSet<String>());
            build();
        });
        row(system, "Android settings", "Open", v -> startActivity(new Intent(Settings.ACTION_SETTINGS)));

        final View target = list.findViewWithTag("row" + focusIndex);
        if (target != null) list.post(target::requestFocus);
    }

    private String backgroundName() {
        int b = prefs.background(this);
        return b == Wallpaper.IMAGE ? "Your picture" : Wallpaper.BUILT_IN_NAMES[Math.min(b, 2)];
    }

    // ---------- rows ----------

    private LinearLayout group(String title, boolean intro, long delay) {
        TextView t = ui.sectionTitle(ui.s.mono ? title.toLowerCase() : title);
        t.setPadding(ui.dp(4), list.getChildCount() == 0 ? 0 : ui.dp(30), 0, ui.dp(12));
        list.addView(t);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(ui.panel(box, null));
        int p = ui.dp(5);
        box.setPadding(p, p + (ui.s.glass ? 0 : ui.dp(9)), p, p);
        box.setClipChildren(false);
        box.setClipToPadding(false);
        list.addView(box, new LinearLayout.LayoutParams(MATCH, WRAP));
        if (intro) {
            Ui.enter(t, delay, ui.dp(20), false);
            Ui.enter(box, delay + 40, ui.dp(24), false);
        }
        return box;
    }

    private void cycle(LinearLayout box, String name, String key, String[] values) {
        row(box, name, values[prefs.get(key) % values.length], v -> {
            prefs.cycle(key, values.length);
            build();
        });
    }

    private void row(LinearLayout box, String name, String value, View.OnClickListener action) {
        final int index = rowCount++;
        if (box.getChildCount() > 0) {
            View rule = new View(this);
            rule.setBackgroundColor(ui.s.glass ? Ui.withAlpha(ui.s.fg, 0x1A) : ui.s.panelBorder);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(MATCH, Math.max(1, ui.dp(1)));
            rlp.setMargins(ui.dp(16), 0, ui.dp(16), 0);
            box.addView(rule, rlp);
        }
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(true);
        row.setClickable(true);
        Ui.noDefaultHighlight(row);
        row.setTag("row" + index);
        android.graphics.drawable.StateListDrawable bg = new android.graphics.drawable.StateListDrawable();
        float r = ui.s.glass ? ui.s.rPanel - 6 : 0;
        bg.addState(new int[]{android.R.attr.state_focused}, ui.surface(ui.accent, r, 0));
        bg.addState(new int[0], ui.surface(0, r, 0));
        bg.setEnterFadeDuration(0);
        bg.setExitFadeDuration(0);
        row.setBackground(bg);
        row.setPadding(ui.dp(20), ui.dp(16), ui.dp(20), ui.dp(16));
        row.setContentDescription(name + ": " + value);
        TextView label = ui.text(18, ui.s.fg, false);
        label.setText(name);
        label.setDuplicateParentStateEnabled(true);
        label.setTextColor(ui.focusText(ui.s.fg));
        row.addView(label, new LinearLayout.LayoutParams(0, WRAP, 1f));
        TextView current = ui.text(16, ui.s.muted, true);
        current.setText(value);
        current.setDuplicateParentStateEnabled(true);
        current.setTextColor(ui.focusText(ui.s.muted));
        row.addView(current);
        row.setOnFocusChangeListener((v, focused) -> Ui.focusScale(v, focused, 1.02f, ui.reduceMotion));
        row.setOnClickListener(v -> {
            focusIndex = index;
            action.onClick(v);
        });
        box.addView(row, new LinearLayout.LayoutParams(MATCH, WRAP));
    }

    // ---------- pickers ----------

    private int tileW() {
        return ui.dp(300);
    }

    private int tileH() {
        return Math.round(tileW() * 9f / 16f);
    }

    private Bitmap currentThumb() {
        Wallpaper wp = ui.wallpaper;
        if (wp.full == null) return null;
        return Bitmap.createScaledBitmap(wp.full, tileW() / 2, tileH() / 2, true);
    }

    private void pickStyle() {
        List<Choice> c = new ArrayList<>();
        int layout = prefs.get(Prefs.LAYOUT) % Prefs.LAYOUT_NAMES.length, pos = prefs.get(Prefs.CLOCK_POS) % 3, acc = prefs.get(Prefs.ACCENT) % 6;
        for (int i = 0; i < Ui.STYLE_NAMES.length; i++) {
            final int id = i;
            Ui.Style st = Ui.style(i);
            Ui tmp = styled(i);
            Bitmap thumb = Wallpaper.thumb(this, prefs.background(this), prefs.wallpaperFile(), tmp, tileW() / 2, tileH() / 2);
            c.add(new Choice(Ui.STYLE_NAMES[i], new MiniHome(this, st, layout, pos, st.accents[acc], thumb, st.canvas),
                    ui.s.id == i, () -> prefs.set(Prefs.STYLE, id)));
        }
        openPicker("Style", c);
    }

    private void pickFont() {
        List<Choice> c = new ArrayList<>();
        for (int i = 0; i < Ui.FONT_NAMES.length; i++) {
            final int id = i;
            Ui f = new Ui(this, prefs, ui.s.id, i);
            FrameLayout frame = new FrameLayout(this);
            LauncherActivity.Backdrop b = new LauncherActivity.Backdrop(this);
            b.set(ui.wallpaper);
            frame.addView(b, MATCH, MATCH);
            LinearLayout sample = new LinearLayout(this);
            sample.setOrientation(LinearLayout.VERTICAL);
            sample.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView big = new TextView(this);
            big.setText("13:25");
            big.setTypeface(f.s.clockThin);
            big.setTextColor(f.s.fg);
            big.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 46);
            big.setIncludeFontPadding(false);
            sample.addView(big);
            TextView line = new TextView(this);
            line.setText("Verse  Spotify  Twitch");
            line.setTypeface(f.s.strong);
            line.setTextColor(f.s.body);
            line.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16);
            line.setPadding(0, ui.dp(10), 0, 0);
            sample.addView(line);
            frame.addView(sample, new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER));
            c.add(new Choice(Ui.FONT_NAMES[i], frame, prefs.get(Prefs.FONT) % Ui.FONT_NAMES.length == i,
                    () -> prefs.set(Prefs.FONT, id)));
        }
        openPicker("Font", c);
    }

    /** A Ui as it would look in another style, for previews. */
    private Ui styled(int style) {
        return style == ui.s.id ? ui : new Ui(this, prefs, style);
    }

    private void pickLayout() {
        List<Choice> c = new ArrayList<>();
        Bitmap thumb = currentThumb();
        for (int i = 0; i < Prefs.LAYOUT_NAMES.length; i++) {
            final int id = i;
            c.add(new Choice(Prefs.LAYOUT_NAMES[i], new MiniHome(this, ui.s, i, prefs.get(Prefs.CLOCK_POS) % 3, ui.accent,
                    thumb, ui.wallpaper.color), prefs.get(Prefs.LAYOUT) % Prefs.LAYOUT_NAMES.length == i, () -> prefs.set(Prefs.LAYOUT, id)));
        }
        openPicker("Layout", c);
    }

    private void pickAccent() {
        List<Choice> c = new ArrayList<>();
        Bitmap thumb = currentThumb();
        for (int i = 0; i < ui.s.accentNames.length; i++) {
            final int id = i;
            c.add(new Choice(ui.s.accentNames[i], new MiniHome(this, ui.s, prefs.get(Prefs.LAYOUT) % Prefs.LAYOUT_NAMES.length,
                    prefs.get(Prefs.CLOCK_POS) % 3, ui.s.accents[i], thumb, ui.wallpaper.color),
                    prefs.get(Prefs.ACCENT) % 6 == i, () -> prefs.set(Prefs.ACCENT, id)));
        }
        openPicker("Accent color", c);
    }

    private void pickClock() {
        List<Choice> c = new ArrayList<>();
        Bitmap thumb = currentThumb();
        int mode = prefs.get(Prefs.CLOCK);
        boolean h24 = mode == 2 || (mode == 0 && DateFormat.is24HourFormat(this));
        for (int i = 0; i < Prefs.CLOCK_DESIGN_NAMES.length; i++) {
            final int id = i;
            FrameLayout frame = new FrameLayout(this);
            LauncherActivity.Backdrop b = new LauncherActivity.Backdrop(this);
            b.set(ui.wallpaper);
            frame.addView(b, MATCH, MATCH);
            float scale = i == ClockView.MINIMAL ? 0.8f : i == ClockView.ANALOG ? 0.5f : i == ClockView.STACKED ? 0.42f : 0.5f;
            ClockView clock = new ClockView(this, ui, i, scale, Gravity.CENTER_HORIZONTAL, h24);
            frame.addView(clock, new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER));
            c.add(new Choice(Prefs.CLOCK_DESIGN_NAMES[i], frame, prefs.get(Prefs.CLOCK_DESIGN) % Prefs.CLOCK_DESIGN_NAMES.length == i,
                    () -> prefs.set(Prefs.CLOCK_DESIGN, id)));
        }
        openPicker("Clock design", c);
    }

    private void pickClockPos() {
        List<Choice> c = new ArrayList<>();
        Bitmap thumb = currentThumb();
        for (int i = 0; i < Prefs.CLOCK_POS_NAMES.length; i++) {
            final int id = i;
            c.add(new Choice(Prefs.CLOCK_POS_NAMES[i], new MiniHome(this, ui.s, prefs.get(Prefs.LAYOUT) % Prefs.LAYOUT_NAMES.length, i, ui.accent,
                    thumb, ui.wallpaper.color), prefs.get(Prefs.CLOCK_POS) % 3 == i, () -> prefs.set(Prefs.CLOCK_POS, id)));
        }
        openPicker("Clock position", c);
    }

    private void pickBackground() {
        List<Choice> c = new ArrayList<>();
        int current = prefs.background(this);
        String file = prefs.wallpaperFile();
        for (int i = 0; i < Wallpaper.BUILT_IN_NAMES.length; i++) {
            final int id = i;
            c.add(new Choice(Wallpaper.BUILT_IN_NAMES[i], image(Wallpaper.thumb(this, i, null, ui, tileW() / 2, tileH() / 2)),
                    current == i, () -> prefs.setWallpaper(id, "")));
        }
        for (String name : Wallpaper.list(this)) {
            Choice ch = new Choice("Your picture", image(Wallpaper.thumb(this, Wallpaper.IMAGE, name, ui, tileW() / 2, tileH() / 2)),
                    current == Wallpaper.IMAGE && name.equals(file), () -> prefs.setWallpaper(Wallpaper.IMAGE, name));
            ch.remove = () -> new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Delete this picture?")
                    .setMessage("It's removed from Aurora. The original on your TV or phone isn't touched.")
                    .setPositiveButton("Delete", (d, w) -> {
                        Wallpaper.delete(this, name);
                        if (name.equals(prefs.wallpaperFile())) prefs.setWallpaper(Wallpaper.NEBULA, "");
                        closePicker();
                        build();
                    })
                    .setNegativeButton("Keep", null)
                    .show();
            c.add(ch);
        }
        c.add(new Choice("From TV storage", addTile(R.drawable.ic_image, "Pictures saved on this TV"), false,
                () -> startActivity(new Intent(this, StoragePickerActivity.class))));
        c.add(new Choice("From your phone", addTile(R.drawable.ic_phone, "Upload over your home Wi-Fi"), false,
                () -> startActivity(new Intent(this, UploadActivity.class))));
        openPicker("Background", c);
    }

    private View image(Bitmap b) {
        ImageView v = new ImageView(this);
        v.setScaleType(ImageView.ScaleType.CENTER_CROP);
        v.setImageBitmap(b);
        return v;
    }

    private View addTile(int icon, String line) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER);
        t.setBackgroundColor(ui.s.glass ? Ui.withAlpha(ui.s.fg, 0x14) : ui.s.control);
        ImageView i = new ImageView(this);
        i.setImageResource(icon);
        i.setImageTintList(android.content.res.ColorStateList.valueOf(ui.s.fg));
        t.addView(i, new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)));
        TextView l = ui.text(15, ui.s.muted, false);
        l.setText(line);
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        l.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), 0);
        t.addView(l, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return t;
    }

    /** A strip of previews over the screen. Left and right browse, OK picks, Back closes. */
    private void openPicker(String title, List<Choice> choices) {
        picker = new FrameLayout(this);
        View scrim = new View(this);
        scrim.setBackgroundColor(Ui.SCRIM);
        picker.addView(scrim, MATCH, MATCH);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(ui.overlayPanel(panel, title.toLowerCase()));
        int p = ui.dp(40);
        panel.setPadding(p, p + (ui.s.glass ? 0 : ui.dp(6)), p, ui.dp(34));
        TextView head = ui.heading(30);
        head.setText(ui.s.mono ? title.toLowerCase() : title);
        panel.addView(head);
        TextView hint = ui.label(choicesRemovable(choices) ? "OK to pick. Hold OK on one of your pictures to delete it." : "OK to pick.");
        hint.setPadding(0, ui.dp(8), 0, ui.dp(8));
        panel.addView(hint);

        final HorizontalScrollView strip = new HorizontalScrollView(this) {
            @Override
            protected int computeScrollDeltaToGetChildRectOnScreen(Rect rect) {
                return 0;
            }
        };
        strip.setHorizontalScrollBarEnabled(false);
        strip.setOverScrollMode(View.OVER_SCROLL_NEVER);
        strip.setClipChildren(false);
        strip.setClipToPadding(false);
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        row.setPadding(ui.dp(14), ui.dp(26), ui.dp(14), ui.dp(16));
        View focusFirst = null;
        for (Choice ch : choices) {
            View tile = tile(ch, strip);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
            lp.rightMargin = ui.dp(28);
            row.addView(tile, lp);
            if (focusFirst == null || ch.current) focusFirst = tile;
        }
        strip.addView(row);
        pickerRow = row;
        panel.addView(strip, new LinearLayout.LayoutParams(MATCH, WRAP));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM);
        lp.setMargins(ui.dp(64), 0, ui.dp(64), ui.dp(56));
        picker.addView(panel, lp);
        root.addView(picker, MATCH, MATCH);
        if (!ui.reduceMotion) {
            scrim.setAlpha(0f);
            scrim.animate().alpha(1f).setDuration(Ui.DUR).start();
            panel.setTranslationY(ui.dp(60));
            panel.setAlpha(0f);
            panel.animate().translationY(0).alpha(1f).setDuration(Ui.DUR_SLOW).setInterpolator(Ui.EMPHASIZED)
                    .setUpdateListener(a -> panel.invalidate()).start();
        }
        final View first = focusFirst;
        if (first != null) row.post(first::requestFocus);
    }

    private static boolean choicesRemovable(List<Choice> c) {
        for (Choice ch : c) if (ch.remove != null) return true;
        return false;
    }

    private View tile(Choice ch, HorizontalScrollView strip) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setFocusable(true);
        t.setClickable(true);
        t.setClipChildren(false);
        Ui.noDefaultHighlight(t);
        t.setContentDescription(ch.name + (ch.current ? ", current" : ""));

        FrameLayout frame = new FrameLayout(this);
        frame.setClipToOutline(true);
        frame.setBackground(ui.surface(ui.s.control, ui.s.rCard, ui.s.glass ? 0 : ui.s.panelBorder));
        frame.addView(ch.preview, MATCH, MATCH);
        t.addView(frame, new LinearLayout.LayoutParams(tileW(), tileH()));

        Ui.Ring ring = new Ui.Ring(ui.accent, ui.px(3), ui.px(ui.s.rCard), 0, 0);

        LinearLayout caption = new LinearLayout(this);
        caption.setGravity(Gravity.CENTER_VERTICAL);
        caption.setPadding(ui.dp(2), ui.dp(14), 0, 0);
        TextView name = ui.text(17, ui.s.body, true);
        name.setText(ch.name);
        caption.addView(name);
        if (ch.current) {
            TextView cur = ui.text(14, ui.accent, true);
            cur.setText(ui.s.mono ? "[current]" : "Current");
            cur.setPadding(ui.dp(12), 0, 0, 0);
            caption.addView(cur);
        }
        t.addView(caption);

        t.setOnFocusChangeListener((v, focused) -> {
            frame.setForeground(focused ? ring : null);
            name.setTextColor(focused ? ui.s.fg : ui.s.body);
            Ui.focusScale(v, focused, 1.06f, ui.reduceMotion);
            if (focused) {
                // The focused tile leads at the strip's left edge, so no tile is ever cut in half on that side.
                View row = (View) v.getParent();
                int max = Math.max(0, row.getWidth() - strip.getWidth());
                int x = Math.min(max, Math.max(0, v.getLeft() - row.getPaddingLeft()));
                if (ui.reduceMotion) strip.scrollTo(x, 0);
                else {
                    ObjectAnimator a = ObjectAnimator.ofInt(strip, "scrollX", x).setDuration(420);
                    a.setInterpolator(Ui.EMPHASIZED);
                    a.start();
                }
            }
        });
        t.setOnClickListener(v -> {
            ch.pick.run();
            closePicker();
            build();
        });
        if (ch.remove != null) {
            t.setOnLongClickListener(v -> {
                ch.remove.run();
                return true;
            });
        }
        return t;
    }

    private void closePicker() {
        if (picker == null) return;
        final View p = picker;
        picker = null;
        if (ui.reduceMotion) root.removeView(p);
        else p.animate().alpha(0f).setDuration(Ui.DUR).withEndAction(() -> root.removeView(p)).start();
        View target = list.findViewWithTag("row" + focusIndex);
        if (target != null) target.requestFocus();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        // While a picker is open, arrows only move between its tiles; the rows behind it can't take focus.
        int code = e.getKeyCode();
        boolean arrow = code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN
                || code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT;
        if (picker != null && pickerRow != null && arrow) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                View current = getCurrentFocus();
                int dir = code == KeyEvent.KEYCODE_DPAD_LEFT ? View.FOCUS_LEFT
                        : code == KeyEvent.KEYCODE_DPAD_RIGHT ? View.FOCUS_RIGHT : 0;
                if (dir != 0 && current != null) {
                    View next = android.view.FocusFinder.getInstance().findNextFocus(pickerRow, current, dir);
                    if (next != null) next.requestFocus(dir);
                } else if (current == null || current.getParent() != pickerRow) {
                    if (pickerRow.getChildCount() > 0) pickerRow.getChildAt(0).requestFocus();
                }
            }
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
}
