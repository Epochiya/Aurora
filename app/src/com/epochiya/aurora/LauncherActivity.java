package com.epochiya.aurora;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.format.DateFormat;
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
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class LauncherActivity extends Activity implements AppCard.FocusListener {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    private static final int MAX_SEEDED_FAVORITES = 6;
    /** Where the focused row of the app grid settles, as a fraction of the screen height. */
    private static final float FOCUS_LINE = 0.46f;

    private Prefs prefs;
    private Ui ui;
    private AuroraView aurora;
    private ArtView art;
    private ScrollView scroll;
    private LinearLayout content;
    private TextView greeting, clock, date, networkLabel, heroTitle, heroHint;
    private ImageView networkIcon, moonIcon;
    private View firstCard;
    private List<AppEntry> apps = new ArrayList<>();
    private int builtRev = -1;
    private String focusTag;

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
        if (Prefs.REV.equals(key)) content.post(() -> {
            if (prefs.rev() != builtRev) build();
        });
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0A0D16);
        aurora = new AuroraView(this);
        root.addView(aurora, MATCH, MATCH);
        art = new ArtView(this);
        root.addView(art, MATCH, MATCH);

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipChildren(false);
        scroll.setSmoothScrollingEnabled(true);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setClipChildren(false);
        content.setClipToPadding(false);
        scroll.addView(content, new FrameLayout.LayoutParams(MATCH, WRAP));
        root.addView(scroll, MATCH, MATCH);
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
        aurora.setRunning(true);
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        f.addAction(ConnectivityManager.CONNECTIVITY_ACTION);
        registerReceiver(statusReceiver, f);
        updateStatus();
        NightLight.sync(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        prefs.unlisten(prefListener);
        aurora.setRunning(false);
        unregisterReceiver(statusReceiver);
    }

    @Override
    protected void onDestroy() {
        unregisterReceiver(packageReceiver);
        super.onDestroy();
    }

    /** Home pressed while already home: jump back to the top. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        goTop();
    }

    @Override
    public void onBackPressed() {
        goTop();
    }

    private void goTop() {
        scroll.smoothScrollTo(0, 0);
        if (firstCard != null) firstCard.requestFocus();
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

    // ---------- layout ----------

    private void build() {
        builtRev = prefs.rev();
        ui = new Ui(this, prefs);
        int accent = prefs.accentColor();
        int background = prefs.get(Prefs.BACKGROUND) % Prefs.BACKGROUND_NAMES.length;
        aurora.configure(background <= 1 ? 0 : background - 1, accent, prefs.reduceMotion());
        art.setEnabledArt(background == 0);

        View focused = getCurrentFocus();
        if (focusTag == null && focused != null && focused.getTag() instanceof String) {
            focusTag = (String) focused.getTag();
        }

        content.removeAllViews();
        firstCard = null;
        int side = ui.dp(56);
        content.setPadding(side, ui.dp(28), side, ui.dp(200));
        content.addView(header(accent));

        heroTitle = ui.text(34, Color.WHITE, false);
        heroTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        heroTitle.setSingleLine();
        heroTitle.setPadding(0, ui.dp(26), 0, 0);
        content.addView(heroTitle);
        heroHint = ui.text(14, 0x99FFFFFF, false);
        heroHint.setText("OK to open · hold OK for options");
        content.addView(heroHint);

        Map<String, AppEntry> byKey = new HashMap<>();
        for (AppEntry a : apps) byKey.put(a.key, a);
        Set<String> hidden = prefs.hidden();
        List<AppEntry> favorites = new ArrayList<>();
        for (String k : prefs.favorites()) {
            AppEntry a = byKey.get(k);
            if (a != null && !hidden.contains(k)) favorites.add(a);
        }
        List<AppEntry> visible = new ArrayList<>();
        for (AppEntry a : apps) if (!hidden.contains(a.key)) visible.add(a);

        int cardWidth = ui.dp(prefs.cardWidthDp());
        int gap = ui.dp(11);

        if (favorites.isEmpty()) {
            content.addView(ui.sectionTitle("Favorites"));
            TextView hint = ui.text(15, 0x99FFFFFF, false);
            hint.setText("Hold OK on any app (or press Menu) to pin it here.");
            hint.setPadding(0, ui.dp(8), 0, ui.dp(16));
            content.addView(hint);
        } else {
            HorizontalScrollView strip = new HorizontalScrollView(this);
            strip.setHorizontalScrollBarEnabled(false);
            strip.setClipChildren(false);
            strip.setClipToPadding(false);
            strip.setPadding(0, ui.dp(22), 0, ui.dp(22));
            LinearLayout row = new LinearLayout(this);
            row.setClipChildren(false);
                row.setClipToPadding(false);
            int favoriteWidth = Math.round(cardWidth * 1.45f);
            for (AppEntry a : favorites) row.addView(card(a, favoriteWidth, accent, "fav:" + a.key), cardParams(gap));
            strip.addView(row);
            content.addView(strip);
        }

        content.addView(ui.sectionTitle("All apps"));
        int available = getResources().getDisplayMetrics().widthPixels - 2 * side;
        int columns = Math.max(1, available / (cardWidth + 2 * gap));
        gap = Math.max(gap, (available / columns - cardWidth) / 2); // spread columns across the full width
        LinearLayout row = null;
        for (int i = 0; i < visible.size(); i++) {
            if (i % columns == 0) {
                row = new LinearLayout(this);
                row.setClipChildren(false);
                row.setClipToPadding(false);
                row.setPadding(0, ui.dp(16), 0, ui.dp(8));
                content.addView(row);
            }
            AppEntry a = visible.get(i);
            row.addView(card(a, cardWidth, accent, "app:" + a.key), cardParams(gap));
        }

        updateStatus();
        restoreFocus();
    }

    private View header(int accent) {
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout time = new LinearLayout(this);
        time.setOrientation(LinearLayout.VERTICAL);
        greeting = ui.text(15, accent, true);
        clock = ui.text(46, Color.WHITE, false);
        clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        clock.setIncludeFontPadding(false);
        date = ui.text(15, 0xB3FFFFFF, false);
        time.addView(greeting);
        time.addView(clock);
        time.addView(date);
        header.addView(time, new LinearLayout.LayoutParams(0, WRAP, 1f));

        LinearLayout network = chip(R.drawable.ic_wifi, "Wi-Fi", v -> openNetworkSettings());
        networkIcon = (ImageView) network.getChildAt(0);
        networkLabel = (TextView) network.getChildAt(1);
        network.setTag("network");
        header.addView(network, chipParams());

        LinearLayout moon = chip(R.drawable.ic_moon, null, v -> toggleNightLight());
        moon.setOnLongClickListener(v -> {
            startActivity(new Intent(this, NightLightActivity.class));
            return true;
        });
        moon.setContentDescription("Night light. Hold OK for settings");
        moon.setTag("night");
        moonIcon = (ImageView) moon.getChildAt(0);
        header.addView(moon, chipParams());

        LinearLayout settings = chip(R.drawable.ic_gear, null, v -> startActivity(new Intent(this, SettingsActivity.class)));
        settings.setContentDescription("Customize");
        settings.setTag("customize");
        header.addView(settings, chipParams());
        return header;
    }

    /** Glass pill with an icon and optional text; turns solid accent when focused. */
    private LinearLayout chip(int icon, String label, View.OnClickListener click) {
        LinearLayout c = new LinearLayout(this);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setFocusable(true);
        c.setClickable(true);
        c.setBackground(ui.focusBackground(prefs.accentColor(), 26));
        int pad = ui.dp(label == null ? 13 : 18);
        c.setPadding(label == null ? pad : ui.dp(16), ui.dp(12), pad, ui.dp(12));
        ImageView i = new ImageView(this);
        i.setImageResource(icon);
        i.setDuplicateParentStateEnabled(true);
        i.setImageTintList(Ui.focusText(Color.WHITE));
        c.addView(i, new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)));
        if (label != null) {
            TextView t = ui.text(15, Color.WHITE, true);
            t.setText(label);
            t.setDuplicateParentStateEnabled(true);
            t.setTextColor(Ui.focusText(Color.WHITE));
            t.setPadding(ui.dp(10), 0, 0, 0);
            c.addView(t);
        }
        c.setOnClickListener(click);
        return c;
    }

    private LinearLayout.LayoutParams chipParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
        lp.leftMargin = ui.dp(12);
        return lp;
    }

    private static LinearLayout.LayoutParams cardParams(int gap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
        lp.leftMargin = gap;
        lp.rightMargin = gap;
        return lp;
    }

    private AppCard card(AppEntry app, int width, int accent, String tag) {
        AppCard card = new AppCard(this, ui, app, width, accent, prefs.labelsOnFocus(), prefs.reduceMotion(), this);
        card.setTag(tag);
        card.setOnClickListener(v -> launch(app));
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

    // ---------- focus ----------

    @Override
    public void onCardFocused(AppCard card) {
        heroTitle.setText(card.app.label);
        art.show(card.app.key, card.app.banner != null ? card.app.banner : card.app.icon);
        // Keep the focused row at a steady spot so nothing is ever clipped by the screen edge.
        View row = (View) card.getParent();
        View rowInContent = row.getParent() == content ? row : (View) row.getParent();
        int target = rowInContent.getParent() == content && rowInContent instanceof HorizontalScrollView
                ? 0
                : rowInContent.getTop() - Math.round(scroll.getHeight() * FOCUS_LINE);
        final int y = Math.max(0, target);
        scroll.post(() -> scroll.smoothScrollTo(0, y));
    }

    private void restoreFocus() {
        final String tag = focusTag;
        focusTag = null;
        content.post(() -> {
            View v = tag == null ? null : content.findViewWithTag(tag);
            if (v == null && tag != null && tag.startsWith("fav:")) {
                v = content.findViewWithTag("app:" + tag.substring(4));
            }
            if (v == null) v = firstCard;
            if (v != null) v.requestFocus();
        });
    }

    // ---------- actions ----------

    private void launch(AppEntry app) {
        try {
            startActivity(app.launchIntent());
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
        Toast.makeText(this, prefs.get(Prefs.NL_ON) == 1 ? "Night light on · hold OK for settings" : "Night light off",
                Toast.LENGTH_SHORT).show();
    }

    private void showOptions(AppEntry app, String tag) {
        final List<String> favorites = prefs.favorites();
        final int index = favorites.indexOf(app.key);
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();

        if (index < 0) {
            labels.add("Add to favorites");
            actions.add(() -> {
                favorites.add(app.key);
                focusTag = tag;
                prefs.setFavorites(favorites);
            });
        } else {
            labels.add("Remove from favorites");
            actions.add(() -> {
                favorites.remove(index);
                focusTag = tag;
                prefs.setFavorites(favorites);
            });
            if (index > 0) {
                labels.add("Move left");
                actions.add(() -> {
                    favorites.add(index - 1, favorites.remove(index));
                    focusTag = "fav:" + app.key;
                    prefs.setFavorites(favorites);
                });
            }
            if (index < favorites.size() - 1) {
                labels.add("Move right");
                actions.add(() -> {
                    favorites.add(index + 1, favorites.remove(index));
                    focusTag = "fav:" + app.key;
                    prefs.setFavorites(favorites);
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

        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(app.label)
                .setItems(labels.toArray(new String[0]), (d, which) -> actions.get(which).run())
                .show();
    }

    // ---------- status ----------

    private void updateStatus() {
        if (clock == null) return;
        Date now = new Date();
        int mode = prefs.get(Prefs.CLOCK);
        boolean twentyFour = mode == 2 || (mode == 0 && DateFormat.is24HourFormat(this));
        clock.setText(DateFormat.format(twentyFour ? "HH:mm" : "h:mm", now));
        date.setText(DateFormat.format("EEEE, MMMM d", now));
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        greeting.setText(hour < 5 ? "Good night" : hour < 12 ? "Good morning" : hour < 18 ? "Good afternoon" : "Good evening");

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
        networkLabel.setText(label);

        boolean night = prefs.get(Prefs.NL_ON) == 1;
        moonIcon.setImageTintList(night
                ? new ColorStateList(new int[][]{{android.R.attr.state_focused}, {}}, new int[]{Ui.INK, 0xFFFBBF24})
                : Ui.focusText(Color.WHITE));
    }
}
