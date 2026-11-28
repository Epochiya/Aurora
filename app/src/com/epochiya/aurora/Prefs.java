package com.epochiya.aurora;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** All customization lives here. Every write bumps "rev" so open screens know to rebuild. */
final class Prefs {
    static final String REV = "rev";
    static final String ACCENT = "accent";
    static final String CARD_SIZE = "cardSize";
    static final String TEXT_SIZE = "textSize";
    static final String BACKGROUND = "background";
    static final String CLOCK = "clock";
    static final String LABELS = "labels";
    static final String MOTION = "reduceMotion";
    static final String NL_ON = "nightLight";
    static final String NL_WARMTH = "nlWarmth";
    static final String NL_STRENGTH = "nlStrength";
    static final String NL_DIM = "nlDim";
    static final String NL_SCHEDULE = "nlSchedule";
    static final String[] INT_KEYS = {ACCENT, CARD_SIZE, TEXT_SIZE, BACKGROUND, CLOCK, LABELS, MOTION,
            NL_ON, NL_WARMTH, NL_STRENGTH, NL_DIM, NL_SCHEDULE};

    static final int[] ACCENT_COLORS = {Ui.AZURE, Ui.TEAL, Ui.VIOLET, Ui.ROSE, Ui.AMBER, Ui.LIME};
    static final String[] ACCENT_NAMES = {"Azure", "Teal", "Violet", "Rose", "Amber", "Lime"};
    static final String[] CARD_SIZE_NAMES = {"Compact", "Comfortable", "Large"};
    static final String[] TEXT_SIZE_NAMES = {"Default", "Large", "Extra large"};
    static final String[] BACKGROUND_NAMES = {"Dynamic", "Aurora", "Midnight", "Pure black"};
    static final String[] SCHEDULE_NAMES = {"Always on", "8 PM to 7 AM", "10 PM to 7 AM", "Midnight to 7 AM"};
    static final int[][] SCHEDULE_HOURS = {null, {20, 7}, {22, 7}, {0, 7}};
    static final String[] CLOCK_NAMES = {"System", "12-hour", "24-hour"};
    static final String[] LABEL_NAMES = {"Always", "On focus"};
    static final String[] MOTION_NAMES = {"Off", "On"};

    private static final float[] CARD_WIDTHS_DP = {112, 128, 152};
    private static final float[] TEXT_SCALES = {1f, 1.15f, 1.3f};

    private final SharedPreferences sp;

    Prefs(Context c) {
        sp = c.getSharedPreferences("launcher", Context.MODE_PRIVATE);
    }

    int rev() {
        return sp.getInt(REV, 0);
    }

    int get(String key) {
        switch (key) {
            case CARD_SIZE:
            case LABELS: return sp.getInt(key, 1);
            case NL_WARMTH:
            case NL_STRENGTH: return sp.getInt(key, 50);
            default: return sp.getInt(key, 0);
        }
    }

    void set(String key, int value) {
        save(sp.edit().putInt(key, value));
    }

    void cycle(String key, int count) {
        set(key, (get(key) + 1) % count);
    }

    int accentColor() {
        return ACCENT_COLORS[get(ACCENT) % ACCENT_COLORS.length];
    }

    float cardWidthDp() {
        return CARD_WIDTHS_DP[get(CARD_SIZE) % CARD_WIDTHS_DP.length];
    }

    float textScale() {
        return TEXT_SCALES[get(TEXT_SIZE) % TEXT_SCALES.length];
    }

    /** AuroraView mode for the chosen background: Dynamic and Midnight are flat midnight, Aurora drifts, Pure black. */
    int backdropMode() {
        int b = get(BACKGROUND) % BACKGROUND_NAMES.length;
        return b == 1 ? AuroraView.AURORA : b == 3 ? AuroraView.BLACK : AuroraView.MIDNIGHT;
    }

    boolean dynamicArt() {
        return get(BACKGROUND) % BACKGROUND_NAMES.length == 0;
    }

    boolean reduceMotion() {
        return get(MOTION) == 1;
    }

    boolean labelsOnFocus() {
        return get(LABELS) == 1;
    }

    List<String> favorites() {
        String s = sp.getString("favorites", "");
        return s.isEmpty() ? new ArrayList<String>() : new ArrayList<>(Arrays.asList(s.split("\n")));
    }

    void setFavorites(List<String> keys) {
        save(sp.edit().putString("favorites", TextUtils.join("\n", keys)));
    }

    Set<String> hidden() {
        return new HashSet<>(sp.getStringSet("hidden", Collections.<String>emptySet()));
    }

    void setHidden(Set<String> keys) {
        save(sp.edit().putStringSet("hidden", keys));
    }

    boolean seeded() {
        return sp.getBoolean("seeded", false);
    }

    void markSeeded() {
        sp.edit().putBoolean("seeded", true).apply();
    }

    void listen(SharedPreferences.OnSharedPreferenceChangeListener l) {
        sp.registerOnSharedPreferenceChangeListener(l);
    }

    void unlisten(SharedPreferences.OnSharedPreferenceChangeListener l) {
        sp.unregisterOnSharedPreferenceChangeListener(l);
    }

    private void save(SharedPreferences.Editor e) {
        e.putInt(REV, rev() + 1).apply();
    }
}
