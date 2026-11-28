package com.epochiya.aurora;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.HashSet;

/** One focusable row per option; OK cycles to the next value and the change applies instantly. */
public class SettingsActivity extends Activity {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private Prefs prefs;
    private AuroraView aurora;
    private LinearLayout list;
    private int rowCount;
    private int focusIndex;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.PAPER);
        aurora = new AuroraView(this);
        root.addView(aurora, MATCH, MATCH);
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list, new FrameLayout.LayoutParams(MATCH, WRAP));
        root.addView(scroll, MATCH, MATCH);
        setContentView(root);
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        aurora.setRunning(true);
    }

    @Override
    protected void onPause() {
        super.onPause();
        aurora.setRunning(false);
    }

    private void build() {
        Ui ui = new Ui(this, prefs);
        int accent = prefs.accentColor();
        aurora.configure(prefs.backdropMode(), accent, prefs.reduceMotion());
        list.removeAllViews();
        rowCount = 0;
        int side = ui.dp(160);
        list.setPadding(side, ui.dp(40), side, ui.dp(40));

        TextView title = ui.display(44);
        title.setText("Customize");
        list.addView(title);
        TextView subtitle = ui.text(16, Ui.MUTED, false);
        subtitle.setText("Changes apply instantly. On the home screen, hold OK on any app to pin, reorder or hide it.");
        subtitle.setPadding(0, ui.dp(12), 0, ui.dp(24));
        list.addView(subtitle);

        option(ui, accent, "Accent color", Prefs.ACCENT, Prefs.ACCENT_NAMES);
        option(ui, accent, "Card size", Prefs.CARD_SIZE, Prefs.CARD_SIZE_NAMES);
        option(ui, accent, "Text size", Prefs.TEXT_SIZE, Prefs.TEXT_SIZE_NAMES);
        option(ui, accent, "Background", Prefs.BACKGROUND, Prefs.BACKGROUND_NAMES);
        option(ui, accent, "Clock", Prefs.CLOCK, Prefs.CLOCK_NAMES);
        option(ui, accent, "App names", Prefs.LABELS, Prefs.LABEL_NAMES);
        option(ui, accent, "Reduce motion", Prefs.MOTION, Prefs.MOTION_NAMES);

        row(ui, accent, "Night light & brightness", prefs.get(Prefs.NL_ON) == 1 ? "On" : "Off",
                v -> startActivity(new Intent(this, NightLightActivity.class)));

        int hidden = prefs.hidden().size();
        row(ui, accent, "Hidden apps", hidden == 0 ? "None" : hidden + " hidden, OK shows them",
                v -> prefs.setHidden(new HashSet<String>()));
        row(ui, accent, "Android settings", "Open",
                v -> startActivity(new Intent(Settings.ACTION_SETTINGS)));

        final View target = list.findViewWithTag("row" + focusIndex);
        if (target != null) list.post(target::requestFocus);
    }

    private void option(Ui ui, int accent, String name, String key, String[] values) {
        row(ui, accent, name, values[prefs.get(key) % values.length], v -> prefs.cycle(key, values.length));
    }

    private void row(Ui ui, int accent, String name, String value, View.OnClickListener action) {
        final int index = rowCount++;
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(true);
        Ui.noDefaultHighlight(row);
        row.setClickable(true);
        row.setTag("row" + index);
        row.setBackground(ui.focusBackground(accent));
        row.setPadding(ui.dp(22), ui.dp(14), ui.dp(22), ui.dp(14));
        row.setContentDescription(name + ": " + value);

        TextView label = ui.text(18, Ui.INK, false);
        label.setText(name);
        label.setDuplicateParentStateEnabled(true);
        label.setTextColor(Ui.focusText(Ui.INK));
        row.addView(label, new LinearLayout.LayoutParams(0, WRAP, 1f));

        TextView current = ui.text(16, Ui.MUTED, true);
        current.setText(value);
        current.setDuplicateParentStateEnabled(true);
        current.setTextColor(Ui.focusText(Ui.MUTED));
        row.addView(current);

        row.setOnClickListener(v -> {
            focusIndex = index;
            action.onClick(v);
            build();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.bottomMargin = ui.dp(2);
        list.addView(row, lp);
    }
}
