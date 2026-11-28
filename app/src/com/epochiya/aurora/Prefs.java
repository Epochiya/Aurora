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
    static final String STYLE = "style";
    static final String LAYOUT = "layout";
    static final String CLOCK_DESIGN = "clockDesign";
    static final String CLOCK_POS = "clockPos";
    static final String FONT = "font";
    static final String ACCENT = "accent";
    static final String CARD_SIZE = "cardSize";
    static final String TEXT_SIZE = "textSize";
    static final String BACKGROUND = "wallpaper";
    static final String BG_BLUR = "bgBlur";
    static final String BG_DIM = "bgDim";
    static final String CLOCK = "clock";
    static final String LABELS = "labels";
    static final String MOTION = "reduceMotion";
    static final String NL_ON = "nightLight";
    static final String NL_WARMTH = "nlWarmth";
    static final String NL_STRENGTH = "nlStrength";
    static final String NL_DIM = "nlDim";
    static final String NL_SCHEDULE = "nlSchedule";
    static final String[] INT_KEYS = {STYLE, FONT, LAYOUT, CLOCK_DESIGN, CLOCK_POS, ACCENT, CARD_SIZE, TEXT_SIZE, BACKGROUND,
            BG_BLUR, BG_DIM, CLOCK, LABELS, MOTION, NL_ON, NL_WARMTH, NL_STRENGTH, NL_DIM, NL_SCHEDULE};

    static final int CAROUSEL = 0, DOCK = 1, TILES = 2, GRID = 3, MINIMAL = 4, HUD = 5;
    static final String[] LAYOUT_NAMES = {"Carousel", "Dock", "Tiles", "Grid", "Minimal", "HUD"};
    static final String[] CLOCK_DESIGN_NAMES = {"Thin", "Stacked", "Minimal", "Terminal", "Analog", "Words", "Ring", "Flip"};
    static final String[] CLOCK_POS_NAMES = {"Left", "Center", "Right"};
    static final String[] CARD_SIZE_NAMES = {"Compact", "Comfortable", "Large"};
    static final String[] TEXT_SIZE_NAMES = {"Default", "Large", "Extra large"};
    static final String[] BG_BLUR_NAMES = {"None", "Soft", "Strong"};
    static final int[] BG_DIM_STEPS = {0, 20, 40, 60};
    static final String[] SCHEDULE_NAMES = {"Always on", "8 PM to 7 AM", "10 PM to 7 AM", "Midnight to 7 AM"};
    static final int[][] SCHEDULE_HOURS = {null, {20, 7}, {22, 7}, {0, 7}};
    static final String[] CLOCK_NAMES = {"System", "12-hour", "24-hour"};
    static final String[] LABEL_NAMES = {"Always", "On focus"};
    static final String[] MOTION_NAMES = {"Off", "On"};

    private static final float[] CARD_SCALES = {0.85f, 1f, 1.18f};
    private static final float[] TEXT_SCALES = {1f, 1.15f, 1.3f};

    private final SharedPreferences sp;

    Prefs(Context c) {
        sp = c.getSharedPreferences("launcher", Context.MODE_PRIVATE);
        // Aurora 4 kept its background as "background": 0 Dynamic, 1 Aurora, 2 Dark, 3 Pure black. Translate once.
        if (!sp.contains(BACKGROUND) && sp.contains("background")) {
            int old = sp.getInt("background", 0);
            int now = old == 3 ? Wallpaper.BLACK : old == 2 ? Wallpaper.SOLID : Wallpaper.NEBULA;
            sp.edit().putInt(BACKGROUND, now).remove("background").apply();
        }
    }

    int rev() {
        return sp.getInt(REV, 0);
    }

    int get(String key) {
        switch (key) {
            case CARD_SIZE:
            case LABELS:
            case BG_BLUR: return sp.getInt(key, 1);
            case BG_DIM: return sp.getInt(key, 1);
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

    /** The background in use: a picture that no longer exists counts as Nebula. */
    int background(Context c) {
        int b = get(BACKGROUND) % 4;
        return b == Wallpaper.IMAGE && !Wallpaper.file(c, wallpaperFile()).exists() ? Wallpaper.NEBULA : b;
    }

    /** The chosen custom wallpaper file name, or empty for a built-in background. */
    String wallpaperFile() {
        return sp.getString("wallpaperFile", "");
    }

    void setWallpaper(int background, String file) {
        save(sp.edit().putInt(BACKGROUND, background).putString("wallpaperFile", file == null ? "" : file));
    }

    float cardScale() {
        return CARD_SCALES[get(CARD_SIZE) % CARD_SCALES.length];
    }

    float textScale() {
        return TEXT_SCALES[get(TEXT_SIZE) % TEXT_SCALES.length];
    }

    int dimPercent() {
        return BG_DIM_STEPS[get(BG_DIM) % BG_DIM_STEPS.length];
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
