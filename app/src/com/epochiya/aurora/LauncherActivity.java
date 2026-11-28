package com.epochiya.aurora;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.app.ActivityOptions;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.util.DisplayMetrics;
import android.view.FocusFinder;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The home screen. Three layouts share one set of parts:
 * Carousel: a console-style shelf, the focused app large in the middle, neighbors receding; all apps slide up in a sheet.
 * Dock: the wallpaper and a big clock own the screen; favorites sit in a dock along the bottom.
 * Tiles: a tiling dashboard; an app list panel, a large preview panel, and clock and system panels.
 */
public class LauncherActivity extends Activity implements AppCard.FocusListener {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    private static final int MAX_SEEDED_FAVORITES = 8;
    private static final long GLIDE_MS = 460;

    private Prefs prefs;
    private Ui ui;
    private Backdrop backdrop;
    private FrameLayout root, stage;
    private int screenW, screenH, layout;
    private List<AppEntry> apps = new ArrayList<>();
    private List<AppEntry> favorites = new ArrayList<>(), visible = new ArrayList<>();
    private int builtRev = -1;
    private String focusTag;
    private boolean firstBuild = true;

    // status
    private ClockView clock;
    private TextView networkLabel;
    private ImageView networkIcon, moonIcon;
    private final Handler ticker = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (clock != null) clock.update(new Date());
            if (clock != null && clock.everySecond()) ticker.postDelayed(this, 1000 - System.currentTimeMillis() % 1000);
        }
    };

    // carousel
    private LinearLayout shelf;
    private View lastShelfCard, firstCard;
    private TextView shelfName, shelfHint;
    // tiles
    private Glide list;
    private AppCard.Artwork nowArt;
    private FrameLayout nowArtFrame;
    private TextView nowName;
    // sheet (all apps)
    private FrameLayout sheetLayer;
    private View sheet, sheetScrim;
    private Glide sheetScroll;
    private LinearLayout sheetGrid;
    private View sheetOpener;
    private boolean sheetOpen;
    private ObjectAnimator glide;

    /** A ScrollView that never jumps on its own; Aurora glides it to the focused item instead. */
    static final class Glide extends ScrollView {
        Glide(Context c) {
            super(c);
            setVerticalScrollBarEnabled(false);
            setOverScrollMode(OVER_SCROLL_NEVER);
            setClipChildren(false);
        }

        @Override
        protected int computeScrollDeltaToGetChildRectOnScreen(Rect rect) {
            return 0;
        }
    }

    /** Draws the wallpaper. */
    static final class Backdrop extends View {
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        private Wallpaper wp;

        Backdrop(Context c) {
            super(c);
        }

        void set(Wallpaper wp) {
            this.wp = wp;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            if (wp != null) Wallpaper.draw(c, wp, getWidth(), getHeight(), paint);
        }
    }

    private final BroadcastReceiver statusReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            updateStatus();
        }
    };

    private final BroadcastReceiver packageReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            reload();
        }
    };

    private final SharedPreferences.OnSharedPreferenceChangeListener prefListener = (sp, key) -> {
        if (Prefs.REV.equals(key)) root.post(() -> {
            if (prefs.rev() != builtRev) build();
        });
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        DisplayMetrics dm = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(dm);
        screenW = dm.widthPixels;
        screenH = dm.heightPixels;

        root = new FrameLayout(this);
        backdrop = new Backdrop(this);
        root.addView(backdrop, MATCH, MATCH);
        stage = new FrameLayout(this);
        stage.setClipChildren(false);
        root.addView(stage, MATCH, MATCH);
        setContentView(root);

        IntentFilter pf = new IntentFilter();
        pf.addAction(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pf.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pf.addDataScheme("package");
        registerReceiver(packageReceiver, pf);
        reload();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (prefs.rev() != builtRev) build();
        prefs.listen(prefListener);
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        f.addAction(ConnectivityManager.CONNECTIVITY_ACTION);
        registerReceiver(statusReceiver, f);
        updateStatus();
        ticker.removeCallbacks(tick);
        ticker.post(tick);
        NightLight.sync(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        prefs.unlisten(prefListener);
        unregisterReceiver(statusReceiver);
        ticker.removeCallbacks(tick);
    }

    @Override
    protected void onDestroy() {
        unregisterReceiver(packageReceiver);
        super.onDestroy();
    }

    /** Home pressed while already home: close the sheet and go back to the start. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (sheetOpen) closeSheet();
        goStart();
    }

    @Override
    public void onBackPressed() {
        if (sheetOpen) closeSheet();
        else goStart();
    }

    private void goStart() {
        if (list != null) glideTo(list, 0);
        if (firstCard != null) firstCard.requestFocus();
    }

    /**
     * Arrow keys move focus to the nearest control in that direction; the screen then glides to follow. Coming back
     * into the carousel always lands on the app you left there. While the sheet is open, focus stays inside it.
     */
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        int dir = code == KeyEvent.KEYCODE_DPAD_UP ? View.FOCUS_UP
                : code == KeyEvent.KEYCODE_DPAD_DOWN ? View.FOCUS_DOWN
                : code == KeyEvent.KEYCODE_DPAD_LEFT ? View.FOCUS_LEFT
                : code == KeyEvent.KEYCODE_DPAD_RIGHT ? View.FOCUS_RIGHT : 0;
        View current = getCurrentFocus();
        if (!sheetOpen && orbit != null && dir != 0 && current != null) {
            // HUD: left and right spin the orbit; up goes to the status buttons, down to All apps.
            if (current.getParent() == orbit) {
                if (e.getAction() == KeyEvent.ACTION_DOWN) {
                    int n = orbitCards.size();
                    if (dir == View.FOCUS_LEFT || dir == View.FOCUS_RIGHT) {
                        int i = (orbitIndex + (dir == View.FOCUS_RIGHT ? 1 : -1) + n) % n;
                        orbitCards.get(i).requestFocus();
                    } else if (dir == View.FOCUS_UP && hudStatus != null) {
                        View first = firstFocusable((ViewGroup) hudStatus);
                        if (first != null) first.requestFocus();
                    } else if (dir == View.FOCUS_DOWN && hudAll != null) {
                        hudAll.requestFocus();
                    }
                }
                return true;
            }
            if ((dir == View.FOCUS_DOWN && isInside(current, hudStatus)) || (dir == View.FOCUS_UP && current == hudAll)) {
                if (e.getAction() == KeyEvent.ACTION_DOWN && !orbitCards.isEmpty()) orbitCards.get(orbitIndex).requestFocus();
                return true;
            }
        }
        ViewGroup scope = sheetOpen ? sheetGrid : stage;
        if (dir != 0 && current != null && isInside(current, scope)) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                View next = FocusFinder.getInstance().findNextFocus(scope, current, dir);
                if (!sheetOpen && lastShelfCard != null && next != null && next.getParent() == shelf
                        && current.getParent() != shelf) {
                    next = lastShelfCard;
                }
                if (next != null) next.requestFocus(dir);
            }
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    private static boolean isInside(View v, View ancestor) {
        for (Object p = v; p instanceof View; p = ((View) p).getParent()) if (p == ancestor) return true;
        return false;
    }

    private void reload() {
        apps = AppEntry.query(this);
        if (!prefs.seeded()) {
            List<String> seed = new ArrayList<>();
            for (AppEntry a : apps) {
                if (a.banner != null && !a.system && seed.size() < MAX_SEEDED_FAVORITES) seed.add(a.key);
            }
            prefs.markSeeded();
            prefs.setFavorites(seed);
        }
        build();
    }

    // ---------- build ----------

    private void build() {
        builtRev = prefs.rev();
        ui = new Ui(this, prefs);
        ui.wallpaper = Wallpaper.current(this, prefs, ui, screenW, screenH);
        backdrop.set(ui.wallpaper);
        layout = prefs.get(Prefs.LAYOUT) % Prefs.LAYOUT_NAMES.length;
        boolean intro = firstBuild && !ui.reduceMotion;
        firstBuild = false;

        View focused = getCurrentFocus();
        if (focusTag == null && focused != null && focused.getTag() instanceof String) focusTag = (String) focused.getTag();

        Map<String, AppEntry> byKey = new HashMap<>();
        for (AppEntry a : apps) byKey.put(a.key, a);
        Set<String> hidden = prefs.hidden();
        favorites = new ArrayList<>();
        for (String k : prefs.favorites()) {
            AppEntry a = byKey.get(k);
            if (a != null && !hidden.contains(k)) favorites.add(a);
        }
        visible = new ArrayList<>();
        for (AppEntry a : apps) if (!hidden.contains(a.key)) visible.add(a);

        stage.removeAllViews();
        if (sheetLayer != null) root.removeView(sheetLayer);
        sheetLayer = null;
        sheetOpen = false;
        shelf = null;
        list = null;
        lastShelfCard = firstCard = null;

        orbit = null;
        hud = null;
        orbitCards.clear();
        if (layout == Prefs.DOCK) buildDock(intro);
        else if (layout == Prefs.TILES) buildTiles(intro);
        else if (layout == Prefs.GRID) buildGrid(intro);
        else if (layout == Prefs.MINIMAL) buildMinimal(intro);
        else if (layout == Prefs.HUD) buildHud(intro);
        else buildCarousel(intro);

        ticker.removeCallbacks(tick);
        ticker.post(tick);
        updateStatus();
        restoreFocus();
    }

    private int clockGravity() {
        int pos = prefs.get(Prefs.CLOCK_POS) % 3;
        return pos == 1 ? Gravity.CENTER_HORIZONTAL : pos == 2 ? Gravity.END : Gravity.START;
    }

    private ClockView makeClock(float scale) {
        int mode = prefs.get(Prefs.CLOCK);
        boolean h24 = mode == 2 || (mode == 0 && DateFormat.is24HourFormat(this));
        return new ClockView(this, ui, prefs.get(Prefs.CLOCK_DESIGN) % Prefs.CLOCK_DESIGN_NAMES.length, scale,
                clockGravity(), h24);
    }

    private float clockScale(float big) {
        int d = prefs.get(Prefs.CLOCK_DESIGN) % Prefs.CLOCK_DESIGN_NAMES.length;
        return d == ClockView.MINIMAL ? Math.max(1f, big * 1.2f) : d == ClockView.ANALOG || d == ClockView.RING ? big * 0.85f
                : d == ClockView.FLIP ? big * 0.8f : d == ClockView.WORDS ? big * 0.75f : big;
    }

    /** Clock on one side of the top, status buttons on the other (or right, when the clock is centered). */
    private View topBar(float clockScale, boolean withClock) {
        FrameLayout bar = new FrameLayout(this);
        bar.setClipChildren(false);
        int g = clockGravity();
        if (withClock) {
            clock = makeClock(clockScale);
            bar.addView(clock, new FrameLayout.LayoutParams(WRAP, WRAP, g | Gravity.TOP));
        }
        View status = statusButtons(LinearLayout.HORIZONTAL);
        bar.addView(status, new FrameLayout.LayoutParams(WRAP, WRAP, (g == Gravity.END ? Gravity.START : Gravity.END) | Gravity.TOP));
        return bar;
    }

    // ---------- Carousel ----------

    private void buildCarousel(boolean intro) {
        int side = ui.dp(64);
        View bar = topBar(clockScale(0.62f), true);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP);
        blp.setMargins(side, ui.dp(44), side, 0);
        stage.addView(bar, blp);
        if (intro) Ui.enter(bar, 0, -ui.dp(14), false);

        List<AppEntry> items = favorites.isEmpty() ? visible : favorites;
        int cardW = Math.round(screenW * 0.25f * prefs.cardScale());
        int cardH = Math.round(cardW * 9f / 16f);
        FrameLayout track = new FrameLayout(this);
        track.setClipChildren(false);
        shelf = new LinearLayout(this);
        shelf.setClipChildren(false);
        shelf.setClipToPadding(false);
        int gap = ui.dp(10);
        for (int i = 0; i < items.size(); i++) {
            AppEntry a = items.get(i);
            AppCard c = card(a, cardW, true, 0, false, "fav:" + a.key);
            c.setScaleX(0.78f);
            c.setScaleY(0.78f);
            c.setAlpha(0.5f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
            lp.setMargins(gap, 0, gap, 0);
            shelf.addView(c, lp);
        }
        track.addView(shelf, new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER_VERTICAL | Gravity.START));
        int trackTop = Math.round(screenH * 0.29f), trackH = cardH + ui.dp(40);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(MATCH, trackH, Gravity.TOP);
        tlp.topMargin = trackTop;
        stage.addView(track, tlp);
        if (intro) Ui.enter(track, 120, ui.dp(40), false);

        LinearLayout caption = new LinearLayout(this);
        caption.setOrientation(LinearLayout.VERTICAL);
        caption.setGravity(Gravity.CENTER_HORIZONTAL);
        shelfName = ui.heading(36);
        shelfName.setSingleLine();
        shelfName.setEllipsize(TextUtils.TruncateAt.END);
        caption.addView(shelfName, new LinearLayout.LayoutParams(WRAP, WRAP));
        shelfHint = ui.label("Hold OK for options");
        shelfHint.setGravity(Gravity.CENTER_HORIZONTAL);
        shelfHint.setPadding(0, ui.dp(10), 0, 0);
        caption.addView(shelfHint, new LinearLayout.LayoutParams(WRAP, WRAP));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP);
        clp.topMargin = trackTop + trackH / 2 + cardH / 2 + ui.dp(30);
        stage.addView(caption, clp);
        if (intro) Ui.enter(caption, 220, ui.dp(16), false);

        View allApps = allAppsButton();
        FrameLayout.LayoutParams alp = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        alp.bottomMargin = ui.dp(44);
        stage.addView(allApps, alp);
        if (intro) Ui.enter(allApps, 320, ui.dp(16), false);
    }

    /** Centers the focused card and lets its neighbors recede. */
    private void centerShelf(AppCard card) {
        lastShelfCard = card;
        float target = screenW / 2f - (card.getLeft() + card.getWidth() / 2f);
        if (ui.reduceMotion || shelf.getWidth() == 0) shelf.setTranslationX(target);
        else shelf.animate().translationX(target).setDuration(GLIDE_MS).setInterpolator(Ui.EMPHASIZED).start();
        for (int i = 0; i < shelf.getChildCount(); i++) {
            View v = shelf.getChildAt(i);
            boolean on = v == card;
            float s = on ? 1f : 0.78f, a = on ? 1f : Math.max(0.18f, 0.55f - 0.12f * Math.abs(i - shelf.indexOfChild(card)));
            if (ui.reduceMotion) {
                v.setScaleX(s);
                v.setScaleY(s);
                v.setAlpha(a);
            } else {
                v.animate().scaleX(s).scaleY(s).alpha(a).setDuration(GLIDE_MS).setInterpolator(on ? Ui.SPRING : Ui.EMPHASIZED).start();
            }
        }
        rise(shelfName, card.app.label);
    }

    // ---------- Grid ----------

    /** Every app at once: a favorites panel and an all-apps panel, both as grids, gliding as you move. */
    private void buildGrid(boolean intro) {
        int side = ui.dp(64);
        View bar = topBar(clockScale(0.46f), true);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP);
        blp.setMargins(side, ui.dp(40), side, 0);
        stage.addView(bar, blp);
        if (intro) Ui.enter(bar, 0, -ui.dp(14), false);

        list = new Glide(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        col.setPadding(side, ui.dp(16), side, ui.dp(260));
        int labels = prefs.labelsOnFocus() ? 1 : 2;
        if (!favorites.isEmpty()) {
            col.addView(gridPanel("favorites", ui.s.mono ? "favorites" : "Favorites", favorites, "fav:", labels));
        }
        View all = gridPanel("all apps", ui.s.mono ? "all apps" : "All apps", visible, "app:", labels);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(MATCH, WRAP);
        alp.topMargin = favorites.isEmpty() ? 0 : ui.dp(28);
        col.addView(all, alp);
        list.addView(col, new FrameLayout.LayoutParams(MATCH, WRAP));
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(MATCH, MATCH);
        slp.topMargin = ui.dp(170);
        stage.addView(list, slp);
        if (intro) Ui.enter(list, 120, ui.dp(30), false);
    }

    private View gridPanel(String label, String title, List<AppEntry> items, String tagPrefix, int labels) {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setClipChildren(false);
        panel.setClipToPadding(false);
        panel.setBackground(ui.panel(panel, label));
        int p = ui.dp(28);
        panel.setPadding(p, p + (ui.s.glass ? 0 : ui.dp(6)), p, ui.dp(18));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(ui.sectionTitle(title));
        TextView n = ui.counter(items.size());
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(WRAP, WRAP);
        nl.leftMargin = ui.dp(12);
        head.addView(n, nl);
        panel.addView(head);
        int columns = 6;
        int inner = screenW - 2 * ui.dp(64) - 2 * p;
        int cell = inner / columns;
        int cardW = Math.min(Math.round(cell * 0.84f * prefs.cardScale()), cell - ui.dp(10));
        LinearLayout row = null;
        for (int i = 0; i < items.size(); i++) {
            if (i % columns == 0) {
                row = new LinearLayout(this);
                row.setClipChildren(false);
                row.setClipToPadding(false);
                row.setPadding(0, ui.dp(20), 0, ui.dp(4));
                panel.addView(row);
            }
            AppEntry a = items.get(i);
            AppCard c = card(a, cardW, true, labels, true, tagPrefix + a.key);
            FrameLayout holder = new FrameLayout(this);
            holder.setClipChildren(false);
            holder.addView(c, new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER_HORIZONTAL));
            row.addView(holder, new LinearLayout.LayoutParams(cell, WRAP));
        }
        return panel;
    }

    // ---------- Minimal ----------

    /** Almost nothing: a big clock and a short row of favorites. Everything else is one press away. */
    private void buildMinimal(boolean intro) {
        int side = ui.dp(80);
        View bar = topBar(0, false);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP);
        blp.setMargins(side, ui.dp(44), side, 0);
        stage.addView(bar, blp);

        clock = makeClock(clockScale(1.5f));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(WRAP, WRAP, clockGravity() | Gravity.CENTER_VERTICAL);
        clp.setMargins(side, 0, side, ui.dp(120));
        stage.addView(clock, clp);
        if (intro) Ui.enter(clock, 0, ui.dp(24), false);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        column.setClipChildren(false);
        shelfName = ui.text(18, ui.s.muted, true);
        shelfName.setPadding(0, 0, 0, ui.dp(18));
        column.addView(shelfName, new LinearLayout.LayoutParams(WRAP, WRAP));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClipChildren(false);
        List<AppEntry> items = favorites.isEmpty() ? visible : favorites;
        int size = Math.round(ui.dp(92) * prefs.cardScale());
        for (int i = 0; i < Math.min(5, items.size()); i++) {
            AppEntry a = items.get(i);
            AppCard c = card(a, size, false, 0, true, "fav:" + a.key);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
            lp.setMargins(ui.dp(14), 0, ui.dp(14), 0);
            row.addView(c, lp);
        }
        View all = allAppsButton();
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(WRAP, WRAP);
        alp.leftMargin = ui.dp(26);
        row.addView(all, alp);
        column.addView(row);
        FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        rlp.bottomMargin = ui.dp(64);
        stage.addView(column, rlp);
        if (intro) Ui.enter(column, 160, ui.dp(30), false);
    }

    // ---------- HUD ----------

    private FrameLayout orbit;
    private HudBackdrop hud;
    private final List<AppCard> orbitCards = new ArrayList<>();
    private int orbitIndex;
    private float orbitOffset;
    private android.animation.ValueAnimator spin;
    private View hudStatus, hudAll;

    /**
     * A heads-up display: the clock sits inside a dial of turning rings, favorites orbit around it, and left/right
     * spins the orbit so the chosen app swings to the front. Corner brackets and readouts frame the screen.
     */
    private void buildHud(boolean intro) {
        hud = new HudBackdrop(this, ui);
        stage.addView(hud, MATCH, MATCH);

        hudStatus = statusButtons(LinearLayout.HORIZONTAL);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP | Gravity.END);
        slp.setMargins(0, ui.dp(52), ui.dp(80), 0);
        stage.addView(hudStatus, slp);

        LinearLayout core = new LinearLayout(this);
        core.setOrientation(LinearLayout.VERTICAL);
        core.setGravity(Gravity.CENTER_HORIZONTAL);
        int d = prefs.get(Prefs.CLOCK_DESIGN) % Prefs.CLOCK_DESIGN_NAMES.length;
        int mode = prefs.get(Prefs.CLOCK);
        boolean h24 = mode == 2 || (mode == 0 && DateFormat.is24HourFormat(this));
        float sc = d == ClockView.ANALOG || d == ClockView.RING ? 0.62f : d == ClockView.STACKED ? 0.42f
                : d == ClockView.MINIMAL ? 1f : d == ClockView.WORDS ? 0.5f : d == ClockView.FLIP ? 0.5f : 0.62f;
        clock = new ClockView(this, ui, d, sc, Gravity.CENTER_HORIZONTAL, h24);
        core.addView(clock, new LinearLayout.LayoutParams(WRAP, WRAP));
        shelfName = ui.text(18, ui.accent, true);
        shelfName.setTypeface(android.graphics.Typeface.MONOSPACE);
        shelfName.setPadding(0, ui.dp(10), 0, 0);
        core.addView(shelfName, new LinearLayout.LayoutParams(WRAP, WRAP));
        stage.addView(core, new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER));
        if (intro) Ui.enter(core, 80, ui.dp(16), false);

        orbit = new FrameLayout(this);
        orbit.setClipChildren(false);
        List<AppEntry> items = favorites.isEmpty() ? visible : favorites;
        int count = Math.min(items.size(), 12);
        int cardW = Math.round(screenW * 0.11f * prefs.cardScale());
        for (int i = 0; i < count; i++) {
            AppEntry a = items.get(i);
            AppCard c = card(a, cardW, true, 0, false, "fav:" + a.key);
            orbit.addView(c, new FrameLayout.LayoutParams(WRAP, WRAP));
            orbitCards.add(c);
        }
        stage.addView(orbit, MATCH, MATCH);
        orbitIndex = 0;
        orbitOffset = 0;
        orbit.post(this::placeOrbit);
        if (intro) Ui.enter(orbit, 160, ui.dp(30), false);

        hudAll = allAppsButton();
        FrameLayout.LayoutParams alp = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM | Gravity.END);
        alp.setMargins(0, 0, ui.dp(80), ui.dp(56));
        stage.addView(hudAll, alp);
    }

    /** Places every orbit card on an ellipse around the dial; the focused one comes to the front, at the bottom. */
    private void placeOrbit() {
        if (orbit == null || orbitCards.isEmpty()) return;
        int n = orbitCards.size();
        float cx = screenW / 2f, cy = screenH * 0.5f, rx = screenW * 0.37f, ry = screenH * 0.36f;
        float step = (float) (Math.PI * 2 / Math.max(n, 6));
        for (int i = 0; i < n; i++) {
            AppCard c = orbitCards.get(i);
            float rel = i - orbitOffset;
            if (rel > n / 2f) rel -= n;
            if (rel < -n / 2f) rel += n;
            double angle = Math.PI / 2 - rel * step;
            float x = cx + rx * (float) Math.cos(angle), y = cy + ry * (float) Math.sin(angle);
            float depth = (float) ((Math.sin(angle) + 1) / 2);
            float s = 0.62f + 0.5f * depth;
            c.setTranslationX(x - c.getWidth() / 2f);
            c.setTranslationY(y - c.getHeight() / 2f);
            c.setScaleX(s);
            c.setScaleY(s);
            c.setAlpha(0.28f + 0.72f * depth * depth);
            c.setTranslationZ(depth * ui.dp(20));
        }
    }

    private void spinTo(int index) {
        if (index < 0) return;
        int n = orbitCards.size();
        orbitIndex = index;
        float from = orbitOffset, to = index;
        float diff = to - from;
        while (diff > n / 2f) diff -= n;
        while (diff < -n / 2f) diff += n;
        final float start = from, delta = diff;
        if (spin != null) spin.cancel();
        rise(shelfName, (ui.s.mono ? "> " : "") + orbitCards.get(index).app.label);
        if (ui.reduceMotion) {
            orbitOffset = ((start + delta) % n + n) % n;
            placeOrbit();
            return;
        }
        spin = android.animation.ValueAnimator.ofFloat(0f, 1f);
        spin.setDuration(520);
        spin.setInterpolator(Ui.EMPHASIZED);
        spin.addUpdateListener(a -> {
            orbitOffset = ((start + delta * (float) a.getAnimatedValue()) % n + n) % n;
            placeOrbit();
            if (hud != null) hud.nudge(delta * (float) a.getAnimatedValue());
        });
        spin.start();
    }

    /** The HUD frame: a dial with turning rings around the center, corner brackets, and readouts. */
    static final class HudBackdrop extends View {
        private final Ui ui;
        private final Paint thin = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint accent = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dashed = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF box = new android.graphics.RectF();
        private final long start = android.os.SystemClock.uptimeMillis();
        private float nudge;
        private String left = "", right = "";

        HudBackdrop(Context c, Ui ui) {
            super(c);
            this.ui = ui;
            thin.setStyle(Paint.Style.STROKE);
            thin.setColor(Ui.withAlpha(ui.s.fg, 0x3A));
            accent.setStyle(Paint.Style.STROKE);
            accent.setColor(ui.accent);
            accent.setStrokeCap(Paint.Cap.ROUND);
            dashed.setStyle(Paint.Style.STROKE);
            dashed.setColor(Ui.withAlpha(ui.s.fg, 0x2A));
            text.setColor(ui.s.muted);
            text.setTypeface(android.graphics.Typeface.MONOSPACE);
        }

        void readouts(String left, String right) {
            this.left = left;
            this.right = right;
            invalidate();
        }

        void nudge(float turns) {
            nudge = turns;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h * 0.5f, r = Math.min(w, h) * 0.25f;
            float t = ui.reduceMotion ? 0 : (android.os.SystemClock.uptimeMillis() - start) / 1000f;
            float px = ui.px(1);
            thin.setStrokeWidth(1.5f * px);
            c.drawCircle(cx, cy, r, thin);
            for (int i = 0; i < 60; i++) {
                double a = Math.PI * 2 * i / 60;
                float in = i % 5 == 0 ? r * 1.06f : r * 1.08f, out = r * 1.12f;
                thin.setStrokeWidth((i % 5 == 0 ? 2f : 1f) * px);
                c.drawLine(cx + (float) Math.sin(a) * in, cy - (float) Math.cos(a) * in,
                        cx + (float) Math.sin(a) * out, cy - (float) Math.cos(a) * out, thin);
            }
            accent.setStrokeWidth(3f * px);
            float rot = t * 14f + nudge * 30f;
            box.set(cx - r * 1.22f, cy - r * 1.22f, cx + r * 1.22f, cy + r * 1.22f);
            for (int k = 0; k < 3; k++) c.drawArc(box, rot + k * 120f, 54f, false, accent);
            dashed.setStrokeWidth(1.5f * px);
            dashed.setPathEffect(new android.graphics.DashPathEffect(new float[]{6 * px, 10 * px}, -t * 18f));
            c.drawCircle(cx, cy, r * 1.34f, dashed);
            float m = ui.px(36), len = ui.px(70);
            accent.setStrokeWidth(2.5f * px);
            bracket(c, m, m, len, 1, 1);
            bracket(c, w - m, m, len, -1, 1);
            bracket(c, m, h - m, len, 1, -1);
            bracket(c, w - m, h - m, len, -1, -1);
            text.setTextSize(ui.px(15));
            c.drawText("aurora / home", m + ui.px(16), m + ui.px(40), text);
            c.drawText(left, m + ui.px(16), h - m - ui.px(28), text);
            c.drawText(right, m + ui.px(16), h - m - ui.px(8), text);
            if (!ui.reduceMotion) postInvalidateDelayed(40);
        }

        private void bracket(Canvas c, float x, float y, float len, int dx, int dy) {
            c.drawLine(x, y, x + dx * len, y, accent);
            c.drawLine(x, y, x, y + dy * len, accent);
        }
    }

    // ---------- Dock ----------

    private void buildDock(boolean intro) {
        int side = ui.dp(72);
        View bar = topBar(0, false);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP);
        blp.setMargins(side, ui.dp(44), side, 0);
        stage.addView(bar, blp);

        clock = makeClock(clockScale(1.35f));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(WRAP, WRAP, clockGravity() | Gravity.TOP);
        clp.setMargins(side, Math.round(screenH * 0.2f), side, 0);
        stage.addView(clock, clp);
        if (intro) Ui.enter(clock, 0, ui.dp(24), false);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        column.setClipChildren(false);
        shelfName = ui.text(18, ui.s.fg, true);
        shelfName.setPadding(0, 0, 0, ui.dp(16));
        column.addView(shelfName, new LinearLayout.LayoutParams(WRAP, WRAP));

        LinearLayout dock = new LinearLayout(this);
        dock.setGravity(Gravity.CENTER_VERTICAL);
        dock.setClipChildren(false);
        dock.setClipToPadding(false);
        int pad = ui.dp(22);
        dock.setPadding(pad, pad + (ui.s.glass ? 0 : ui.dp(8)), pad, pad);
        dock.setBackground(ui.panel(dock, "dock"));
        List<AppEntry> items = favorites.isEmpty() ? visible : favorites;
        int count = Math.min(items.size(), 8);
        int cardW = Math.round(screenW * 0.095f * prefs.cardScale());
        for (int i = 0; i < count; i++) {
            AppEntry a = items.get(i);
            AppCard c = card(a, cardW, true, 0, true, "fav:" + a.key);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
            lp.setMargins(ui.dp(8), 0, ui.dp(8), 0);
            dock.addView(c, lp);
        }
        View all = allAppsButton();
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(WRAP, WRAP);
        alp.leftMargin = ui.dp(14);
        dock.addView(all, alp);
        column.addView(dock, new LinearLayout.LayoutParams(WRAP, WRAP));

        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        dlp.bottomMargin = ui.dp(48);
        stage.addView(column, dlp);
        if (intro) Ui.enter(column, 160, ui.dp(40), false);
    }

    // ---------- Tiles ----------

    private void buildTiles(boolean intro) {
        int gap = ui.dp(ui.s.glass ? 22 : 14);
        int outer = ui.dp(48);
        LinearLayout cols = new LinearLayout(this);
        cols.setPadding(outer, outer - ui.dp(8), outer, outer);

        // left: the app list
        FrameLayout left = new FrameLayout(this);
        left.setBackground(ui.panel(left, "apps"));
        left.setPadding(ui.dp(12), ui.dp(ui.s.glass ? 14 : 26), ui.dp(12), ui.dp(14));
        list = new Glide(this);
        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setClipChildren(false);
        if (!favorites.isEmpty()) {
            rows.addView(listHeading("Pinned"));
            for (AppEntry a : favorites) rows.addView(listRow(a, "fav:" + a.key));
            rows.addView(listHeading("All apps"));
        }
        for (AppEntry a : visible) rows.addView(listRow(a, "app:" + a.key));
        rows.setPadding(0, 0, 0, ui.dp(240));
        list.addView(rows, new FrameLayout.LayoutParams(MATCH, WRAP));
        left.addView(list, MATCH, MATCH);
        cols.addView(left, new LinearLayout.LayoutParams(Math.round(screenW * 0.27f), MATCH));

        // right: preview on top, clock and system below
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, MATCH, 1f);
        rlp.leftMargin = gap;
        cols.addView(right, rlp);

        LinearLayout now = new LinearLayout(this);
        now.setOrientation(LinearLayout.VERTICAL);
        now.setBackground(ui.panel(now, "now"));
        int np = ui.dp(32);
        now.setPadding(np, np + (ui.s.glass ? 0 : ui.dp(6)), np, np);
        nowArtFrame = new FrameLayout(this);
        nowArtFrame.setClipToOutline(true);
        nowArtFrame.setBackground(ui.surface(ui.s.control, ui.s.rCard, ui.s.glass ? 0 : ui.s.panelBorder));
        now.addView(nowArtFrame, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        nowName = ui.heading(40);
        nowName.setSingleLine();
        nowName.setEllipsize(TextUtils.TruncateAt.END);
        nowName.setPadding(0, ui.dp(22), 0, 0);
        now.addView(nowName);
        TextView hint = ui.label("Hold OK for options");
        hint.setPadding(0, ui.dp(8), 0, 0);
        now.addView(hint);
        right.addView(now, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        LinearLayout bottom = new LinearLayout(this);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(MATCH, Math.round(screenH * 0.27f));
        bl.topMargin = gap;
        right.addView(bottom, bl);

        FrameLayout clockPanel = new FrameLayout(this);
        clockPanel.setBackground(ui.panel(clockPanel, "clock"));
        clockPanel.setPadding(ui.dp(30), ui.dp(24), ui.dp(30), ui.dp(20));
        int design = prefs.get(Prefs.CLOCK_DESIGN) % Prefs.CLOCK_DESIGN_NAMES.length;
        clock = makeClock(design == ClockView.ANALOG || design == ClockView.RING ? 0.36f : design == ClockView.STACKED ? 0.3f
                : design == ClockView.FLIP ? 0.36f : design == ClockView.WORDS ? 0.42f
                : design == ClockView.MINIMAL ? 1f : 0.52f);
        clockPanel.addView(clock, new FrameLayout.LayoutParams(WRAP, WRAP, clockGravity() | Gravity.CENTER_VERTICAL));
        bottom.addView(clockPanel, new LinearLayout.LayoutParams(0, MATCH, 1f));

        FrameLayout system = new FrameLayout(this);
        system.setBackground(ui.panel(system, "system"));
        system.setPadding(ui.dp(14), ui.dp(24), ui.dp(14), ui.dp(16));
        system.setClipChildren(false);
        system.setClipToPadding(false);
        system.addView(statusButtons(LinearLayout.HORIZONTAL), new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, MATCH, 1f);
        sl.leftMargin = gap;
        bottom.addView(system, sl);

        stage.addView(cols, MATCH, MATCH);
        if (intro) {
            Ui.enter(left, 0, ui.dp(24), false);
            Ui.enter(now, 90, ui.dp(24), false);
            Ui.enter(bottom, 170, ui.dp(24), false);
        }
    }

    private View listHeading(String text) {
        TextView t = ui.label(ui.s.mono ? text.toLowerCase() : text);
        t.setPadding(ui.dp(14), ui.dp(18), 0, ui.dp(8));
        return t;
    }

    private View listRow(AppEntry a, String tag) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(true);
        row.setClickable(true);
        row.setTag(tag);
        Ui.noDefaultHighlight(row);
        row.setBackground(rowBackground());
        row.setPadding(ui.dp(12), ui.dp(9), ui.dp(12), ui.dp(9));
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(a.icon);
        row.addView(icon, new LinearLayout.LayoutParams(ui.dp(30), ui.dp(30)));
        TextView name = ui.text(17, ui.s.body, false);
        name.setText(a.label);
        name.setSingleLine();
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setDuplicateParentStateEnabled(true);
        name.setTextColor(ui.focusText(ui.s.body));
        name.setPadding(ui.dp(14), 0, 0, 0);
        row.addView(name, new LinearLayout.LayoutParams(0, WRAP, 1f));
        row.setOnClickListener(v -> launch(a, row));
        row.setOnLongClickListener(v -> {
            showOptions(a, tag);
            return true;
        });
        row.setOnKeyListener((v, code, ev) -> {
            if (code != KeyEvent.KEYCODE_MENU) return false;
            if (ev.getAction() == KeyEvent.ACTION_UP) showOptions(a, tag);
            return true;
        });
        row.setOnFocusChangeListener((v, has) -> {
            if (!has) return;
            showNow(a);
            glideTo(list, Math.max(0, v.getTop() - Math.round(list.getHeight() * 0.35f)));
        });
        if (firstCard == null) firstCard = row;
        return row;
    }

    private android.graphics.drawable.StateListDrawable rowBackground() {
        android.graphics.drawable.StateListDrawable d = new android.graphics.drawable.StateListDrawable();
        d.addState(new int[]{android.R.attr.state_focused}, ui.surface(ui.accent, ui.s.glass ? 14 : 0, 0));
        d.addState(new int[0], ui.surface(0, ui.s.glass ? 14 : 0, 0));
        d.setEnterFadeDuration(0);
        d.setExitFadeDuration(0);
        return d;
    }

    private void showNow(AppEntry a) {
        if (nowArtFrame == null) return;
        nowArtFrame.removeAllViews();
        nowArt = new AppCard.Artwork(this, ui, a, true);
        nowArtFrame.addView(nowArt, MATCH, MATCH);
        if (!ui.reduceMotion) {
            nowArt.setAlpha(0f);
            nowArt.setScaleX(1.04f);
            nowArt.setScaleY(1.04f);
            nowArt.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(Ui.DUR_SLOW).setInterpolator(Ui.EMPHASIZED).start();
        }
        rise(nowName, a.label);
    }

    // ---------- the all-apps sheet ----------

    private View allAppsButton() {
        LinearLayout b = new LinearLayout(this);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setFocusable(true);
        b.setClickable(true);
        b.setTag("allApps");
        Ui.noDefaultHighlight(b);
        b.setBackground(ui.focusBackground(ui.s.rControl));
        b.setPadding(ui.dp(22), ui.dp(12), ui.dp(16), ui.dp(12));
        TextView t = ui.text(17, ui.s.fg, true);
        t.setText(ui.s.mono ? "all apps" : "All apps");
        t.setDuplicateParentStateEnabled(true);
        t.setTextColor(ui.focusText(ui.s.fg));
        b.addView(t);
        TextView n = ui.counter(visible.size());
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(WRAP, WRAP);
        nl.leftMargin = ui.dp(12);
        b.addView(n, nl);
        b.setOnFocusChangeListener((v, has) -> Ui.focusScale(v, has, 1.06f, ui.reduceMotion));
        b.setOnClickListener(v -> openSheet(v));
        b.setContentDescription("All apps, " + visible.size());
        return b;
    }

    private void buildSheet() {
        sheetLayer = new FrameLayout(this);
        sheetScrim = new View(this);
        sheetScrim.setBackgroundColor(Ui.SCRIM);
        sheetLayer.addView(sheetScrim, MATCH, MATCH);

        LinearLayout panel = new LinearLayout(this);
        sheet = panel;
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(ui.overlayPanel(panel, "all apps"));
        int p = ui.dp(36);
        panel.setPadding(p, p + (ui.s.glass ? 0 : ui.dp(6)), p, 0);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = ui.heading(32);
        title.setText(ui.s.mono ? "all apps" : "All apps");
        head.addView(title);
        TextView count = ui.counter(visible.size());
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(WRAP, WRAP);
        cl.leftMargin = ui.dp(14);
        head.addView(count, cl);
        panel.addView(head);

        sheetScroll = new Glide(this);
        sheetGrid = new LinearLayout(this);
        sheetGrid.setOrientation(LinearLayout.VERTICAL);
        sheetGrid.setClipChildren(false);
        sheetGrid.setClipToPadding(false);
        sheetGrid.setPadding(0, ui.dp(10), 0, ui.dp(200));
        int columns = 6;
        int inner = screenW - 2 * ui.dp(56) - 2 * p;
        int cell = inner / columns;
        int cardW = Math.round(cell * 0.82f * prefs.cardScale());
        cardW = Math.min(cardW, cell - ui.dp(8));
        LinearLayout row = null;
        for (int i = 0; i < visible.size(); i++) {
            if (i % columns == 0) {
                row = new LinearLayout(this);
                row.setClipChildren(false);
                row.setClipToPadding(false);
                row.setPadding(0, ui.dp(22), 0, ui.dp(4));
                sheetGrid.addView(row);
            }
            AppEntry a = visible.get(i);
            AppCard c = card(a, cardW, true, prefs.labelsOnFocus() ? 1 : 2, true, "app:" + a.key);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cell, WRAP);
            lp.gravity = Gravity.CENTER_HORIZONTAL;
            FrameLayout holder = new FrameLayout(this);
            holder.setClipChildren(false);
            holder.addView(c, new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER_HORIZONTAL));
            row.addView(holder, lp);
        }
        sheetScroll.addView(sheetGrid, new FrameLayout.LayoutParams(MATCH, WRAP));
        panel.addView(sheetScroll, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(MATCH, Math.round(screenH * 0.86f), Gravity.BOTTOM);
        sp.setMargins(ui.dp(56), 0, ui.dp(56), -ui.dp(30));
        sheetLayer.addView(panel, sp);
        root.addView(sheetLayer, MATCH, MATCH);
    }

    private void openSheet(View opener) {
        if (sheetLayer == null) buildSheet();
        sheetOpener = opener;
        sheetOpen = true;
        sheetLayer.setVisibility(View.VISIBLE);
        float from = screenH * 0.86f;
        if (ui.reduceMotion) {
            sheet.setTranslationY(0);
            sheetScrim.setAlpha(1f);
        } else {
            sheet.setTranslationY(from);
            sheetScrim.setAlpha(0f);
            sheetScrim.animate().alpha(1f).setDuration(Ui.DUR_SLOW).start();
            sheet.animate().translationY(0).setDuration(Ui.DUR_SLOW).setInterpolator(Ui.EMPHASIZED)
                    .setUpdateListener(a -> sheet.invalidate()).start();
        }
        sheetGrid.post(() -> {
            View first = sheetGrid.findFocus() != null ? sheetGrid.findFocus() : firstFocusable(sheetGrid);
            if (first != null) first.requestFocus();
        });
    }

    private void closeSheet() {
        sheetOpen = false;
        Runnable done = () -> {
            if (sheetLayer != null) sheetLayer.setVisibility(View.GONE);
        };
        if (ui.reduceMotion) done.run();
        else {
            sheetScrim.animate().alpha(0f).setDuration(Ui.DUR).start();
            sheet.animate().translationY(screenH * 0.86f).setDuration(Ui.DUR + 60).setInterpolator(Ui.EMPHASIZED)
                    .setUpdateListener(a -> sheet.invalidate()).withEndAction(done).start();
        }
        if (sheetOpener != null) sheetOpener.requestFocus();
    }

    private static View firstFocusable(ViewGroup g) {
        ArrayList<View> out = new ArrayList<>();
        g.addFocusables(out, View.FOCUS_DOWN);
        return out.isEmpty() ? null : out.get(0);
    }

    // ---------- shared parts ----------

    private AppCard card(AppEntry app, int width, boolean wide, int labelMode, boolean selfScale, String tag) {
        AppCard card = new AppCard(this, ui, app, width, wide, labelMode, selfScale, this);
        card.setTag(tag);
        card.setOnClickListener(v -> launch(app, card.tile));
        card.setOnLongClickListener(v -> {
            showOptions(app, tag);
            return true;
        });
        card.setOnKeyListener((v, code, event) -> {
            if (code != KeyEvent.KEYCODE_MENU) return false;
            if (event.getAction() == KeyEvent.ACTION_UP) showOptions(app, tag);
            return true;
        });
        if (firstCard == null) firstCard = card;
        return card;
    }

    @Override
    public void onCardFocused(AppCard card) {
        if (shelf != null && card.getParent() == shelf) {
            centerShelf(card);
        } else if (orbit != null && card.getParent() == orbit) {
            spinTo(orbitCards.indexOf(card));
        } else if ((layout == Prefs.DOCK || layout == Prefs.MINIMAL) && !sheetOpen) {
            rise(shelfName, card.app.label);
        } else if (layout == Prefs.GRID && !sheetOpen && list != null) {
            View row = (View) card.getParent().getParent();
            int top = row.getTop();
            for (View p = (View) row.getParent(); p != null && p != list.getChildAt(0); p = (View) p.getParent()) top += p.getTop();
            glideTo(list, Math.max(0, top - Math.round(list.getHeight() * 0.3f)));
        }
        if (sheetOpen && sheetScroll != null) {
            View row = (View) card.getParent().getParent();
            glideTo(sheetScroll, Math.max(0, row.getTop() - Math.round(sheetScroll.getHeight() * 0.3f)));
        }
    }

    private void glideTo(ScrollView scroll, int y) {
        View child = scroll.getChildAt(0);
        int max = child == null ? 0 : Math.max(0, child.getHeight() - scroll.getHeight());
        y = Math.min(y, max);
        if (glide != null) glide.cancel();
        if (scroll.getScrollY() == y) return;
        if (ui.reduceMotion) {
            scroll.scrollTo(0, y);
            return;
        }
        glide = ObjectAnimator.ofInt(scroll, "scrollY", y).setDuration(GLIDE_MS);
        glide.setInterpolator(Ui.EMPHASIZED);
        glide.start();
    }

    /** A title follows focus: the new text rises into place. */
    private void rise(TextView t, CharSequence text) {
        if (t == null || TextUtils.equals(t.getText(), text)) return;
        t.setText(text);
        if (ui.reduceMotion) return;
        t.animate().cancel();
        t.setAlpha(0f);
        t.setTranslationY(ui.dp(14));
        t.animate().alpha(1f).translationY(0f).setStartDelay(0).setDuration(Ui.DUR + 60).setInterpolator(Ui.EMPHASIZED).start();
    }

    /** Wi-Fi, night light and Customize, as round buttons (Glass) or square ones (Terminal). */
    private View statusButtons(int orientation) {
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(orientation);
        g.setGravity(Gravity.CENTER);
        g.setClipChildren(false);
        LinearLayout network = chip(R.drawable.ic_wifi, "Wi-Fi", v -> openNetworkSettings());
        networkIcon = (ImageView) network.getChildAt(0);
        networkLabel = (TextView) network.getChildAt(1);
        network.setTag("network");
        g.addView(network, chipParams(orientation, false));
        LinearLayout moon = chip(R.drawable.ic_moon, orientation == LinearLayout.VERTICAL ? "Night light" : null, v -> toggleNightLight());
        moon.setOnLongClickListener(v -> {
            startActivity(new Intent(this, NightLightActivity.class));
            return true;
        });
        moon.setContentDescription("Night light. Hold OK for settings");
        moon.setTag("night");
        moonIcon = (ImageView) moon.getChildAt(0);
        g.addView(moon, chipParams(orientation, true));
        LinearLayout settings = chip(R.drawable.ic_gear, orientation == LinearLayout.VERTICAL ? "Customize" : null,
                v -> startActivity(new Intent(this, SettingsActivity.class)));
        settings.setContentDescription("Customize");
        settings.setTag("customize");
        g.addView(settings, chipParams(orientation, true));
        return g;
    }

    private LinearLayout.LayoutParams chipParams(int orientation, boolean spaced) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(orientation == LinearLayout.VERTICAL ? MATCH : WRAP, WRAP);
        if (spaced) {
            if (orientation == LinearLayout.VERTICAL) lp.topMargin = ui.dp(10);
            else lp.leftMargin = ui.dp(12);
        }
        return lp;
    }

    private LinearLayout chip(int icon, String label, View.OnClickListener click) {
        LinearLayout c = new LinearLayout(this);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setFocusable(true);
        c.setClickable(true);
        Ui.noDefaultHighlight(c);
        c.setBackground(ui.focusBackground(ui.s.rControl));
        int pad = ui.dp(label == null ? 14 : 20);
        c.setPadding(label == null ? pad : ui.dp(18), ui.dp(12), pad, ui.dp(12));
        ImageView i = new ImageView(this);
        i.setImageResource(icon);
        i.setDuplicateParentStateEnabled(true);
        i.setImageTintList(ui.focusText(ui.s.fg));
        c.addView(i, new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)));
        if (label != null) {
            TextView t = ui.text(16, ui.s.fg, true);
            t.setText(ui.s.mono ? label.toLowerCase() : label);
            t.setDuplicateParentStateEnabled(true);
            t.setTextColor(ui.focusText(ui.s.fg));
            t.setPadding(ui.dp(10), 0, 0, 0);
            c.addView(t);
        }
        c.setOnFocusChangeListener((v, focused) -> Ui.focusScale(v, focused, 1.08f, ui.reduceMotion));
        c.setOnClickListener(click);
        return c;
    }

    private void restoreFocus() {
        final String tag = focusTag;
        focusTag = null;
        stage.post(() -> {
            View v = tag == null ? null : stage.findViewWithTag(tag);
            if (v == null && tag != null && tag.startsWith("fav:")) v = stage.findViewWithTag("app:" + tag.substring(4));
            if (v == null) v = firstCard;
            if (v == null) v = firstFocusable(stage);
            if (v != null) v.requestFocus();
        });
    }

    // ---------- actions ----------

    /** Opens the app with a zoom that grows out of its card. */
    private void launch(AppEntry app, View from) {
        try {
            Bundle zoom = ui.reduceMotion ? null
                    : ActivityOptions.makeScaleUpAnimation(from, 0, 0, from.getWidth(), from.getHeight()).toBundle();
            startActivity(app.launchIntent(), zoom);
        } catch (RuntimeException e) {
            Toast.makeText(this, "Can't open " + app.label, Toast.LENGTH_SHORT).show();
        }
    }

    private void openNetworkSettings() {
        for (String action : new String[]{Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS, Settings.ACTION_SETTINGS}) {
            try {
                startActivity(new Intent(action));
                return;
            } catch (RuntimeException ignored) {
            }
        }
    }

    private void toggleNightLight() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(new Intent(this, NightLightActivity.class));
            return;
        }
        prefs.set(Prefs.NL_ON, prefs.get(Prefs.NL_ON) == 1 ? 0 : 1);
        NightLight.sync(this);
        Toast.makeText(this, prefs.get(Prefs.NL_ON) == 1 ? "Night light on. Hold OK for settings." : "Night light off",
                Toast.LENGTH_SHORT).show();
    }

    private void showOptions(AppEntry app, String tag) {
        final List<String> favs = prefs.favorites();
        final int index = favs.indexOf(app.key);
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (index < 0) {
            labels.add("Add to favorites");
            actions.add(() -> {
                favs.add(app.key);
                focusTag = tag;
                prefs.setFavorites(favs);
            });
        } else {
            labels.add("Remove from favorites");
            actions.add(() -> {
                favs.remove(index);
                focusTag = tag;
                prefs.setFavorites(favs);
            });
            if (index > 0) {
                labels.add("Move left");
                actions.add(() -> {
                    favs.add(index - 1, favs.remove(index));
                    focusTag = "fav:" + app.key;
                    prefs.setFavorites(favs);
                });
            }
            if (index < favs.size() - 1) {
                labels.add("Move right");
                actions.add(() -> {
                    favs.add(index + 1, favs.remove(index));
                    focusTag = "fav:" + app.key;
                    prefs.setFavorites(favs);
                });
            }
        }
        labels.add("Hide from home");
        actions.add(() -> {
            Set<String> hidden = prefs.hidden();
            hidden.add(app.key);
            prefs.setHidden(hidden);
        });
        labels.add("App info");
        actions.add(() -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", app.packageName, null))));
        AlertDialog d = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(app.label)
                .setItems(labels.toArray(new String[0]), (dialog, which) -> actions.get(which).run())
                .create();
        d.show();
        if (d.getWindow() != null) {
            d.getWindow().setBackgroundDrawable(ui.surface(Ui.withAlpha(ui.s.canvas, 0xF2), ui.s.rPanel, ui.s.panelBorder));
        }
    }

    // ---------- status ----------

    private void updateStatus() {
        if (clock != null) clock.update(new Date());
        if (networkIcon == null) return;
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        NetworkCapabilities caps = cm == null ? null : cm.getNetworkCapabilities(cm.getActiveNetwork());
        int icon = R.drawable.ic_wifi;
        String label;
        if (caps == null) {
            icon = R.drawable.ic_offline;
            label = "Offline";
        } else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
            label = "VPN";
        } else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
            icon = R.drawable.ic_ethernet;
            label = "Ethernet";
        } else {
            label = "Wi-Fi";
        }
        networkIcon.setImageResource(icon);
        networkLabel.setText(ui.s.mono ? label.toLowerCase() : label);
        if (hud != null) hud.readouts("net   " + label.toLowerCase(), "apps  " + visible.size());
        boolean night = prefs.get(Prefs.NL_ON) == 1;
        moonIcon.setImageTintList(night
                ? new ColorStateList(new int[][]{{android.R.attr.state_focused}, {}}, new int[]{ui.s.onAccent, Ui.NIGHT_ON})
                : ui.focusText(ui.s.fg));
    }
}
