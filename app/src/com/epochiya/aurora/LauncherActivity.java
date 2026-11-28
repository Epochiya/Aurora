package com.epochiya.aurora;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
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

public class LauncherActivity extends Activity {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    private static final int MAX_SEEDED_FAVORITES = 6;

    private Prefs prefs;
    private AuroraView aurora;
    private ScrollView scroll;
    private LinearLayout content;
    private TextView greeting, clock, date, network;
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
        aurora = new AuroraView(this);
        root.addView(aurora, MATCH, MATCH);

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipChildren(false);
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

    private void build() {
        builtRev = prefs.rev();
        Ui ui = new Ui(this, prefs);
        int accent = prefs.accentColor();
        aurora.configure(prefs.get(Prefs.BACKGROUND), accent, prefs.reduceMotion());

        View focused = getCurrentFocus();
        if (focusTag == null && focused != null && focused.getTag() instanceof String) {
            focusTag = (String) focused.getTag();
        }

        content.removeAllViews();
        firstCard = null;
        int side = ui.dp(48);
        content.setPadding(side, ui.dp(24), side, ui.dp(56));
        content.addView(header(ui, accent));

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
        int gap = ui.dp(10);

        content.addView(ui.sectionTitle("Favorites"));
        if (favorites.isEmpty()) {
            TextView hint = ui.text(15, 0x99FFFFFF, false);
            hint.setText("Hold OK on any app (or press Menu) to pin it here.");
            hint.setPadding(0, ui.dp(8), 0, ui.dp(16));
            content.addView(hint);
        } else {
            HorizontalScrollView strip = new HorizontalScrollView(this);
            strip.setHorizontalScrollBarEnabled(false);
            strip.setClipChildren(false);
            strip.setClipToPadding(false);
            strip.setPadding(0, ui.dp(14), 0, ui.dp(14));
            LinearLayout row = new LinearLayout(this);
            row.setClipChildren(false);
            int favoriteWidth = Math.round(cardWidth * 1.4f);
            for (AppEntry a : favorites) row.addView(card(ui, a, favoriteWidth, accent, "fav:" + a.key), cardParams(gap));
            strip.addView(row);
            content.addView(strip);
        }

        content.addView(ui.sectionTitle("All apps"));
        int available = getResources().getDisplayMetrics().widthPixels - 2 * side;
        int columns = Math.max(1, available / (cardWidth + 2 * gap));
        LinearLayout row = null;
        for (int i = 0; i < visible.size(); i++) {
            if (i % columns == 0) {
                row = new LinearLayout(this);
                row.setClipChildren(false);
                row.setPadding(0, ui.dp(10), 0, ui.dp(10));
                content.addView(row);
            }
            AppEntry a = visible.get(i);
            row.addView(card(ui, a, cardWidth, accent, "app:" + a.key), cardParams(gap));
        }

        updateStatus();
        restoreFocus();
    }

    private View header(Ui ui, int accent) {
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, ui.dp(8));

        LinearLayout time = new LinearLayout(this);
        time.setOrientation(LinearLayout.VERTICAL);
        greeting = ui.text(14, accent, true);
        clock = ui.text(40, Color.WHITE, false);
        clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        date = ui.text(14, 0xCCFFFFFF, false);
        time.addView(greeting);
        time.addView(clock);
        time.addView(date);
        header.addView(time, new LinearLayout.LayoutParams(0, WRAP, 1f));

        network = ui.text(15, 0xCCFFFFFF, false);
        network.setBackground(ui.round(Ui.GLASS, 22));
        network.setPadding(ui.dp(18), ui.dp(10), ui.dp(18), ui.dp(10));
        header.addView(network);

        TextView customize = ui.button("Customize", accent);
        customize.setTag("customize");
        customize.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
        lp.leftMargin = ui.dp(12);
        header.addView(customize, lp);
        return header;
    }

    private static LinearLayout.LayoutParams cardParams(int gap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
        lp.leftMargin = gap;
        lp.rightMargin = gap;
        return lp;
    }

    private AppCard card(Ui ui, AppEntry app, int width, int accent, String tag) {
        AppCard card = new AppCard(this, ui, app, width, accent, prefs.labelsOnFocus(), prefs.reduceMotion());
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

    private void launch(AppEntry app) {
        try {
            startActivity(app.launchIntent());
        } catch (RuntimeException e) {
            Toast.makeText(this, "Can't open " + app.label, Toast.LENGTH_SHORT).show();
        }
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

    private void updateStatus() {
        if (clock == null) return;
        Date now = new Date();
        int mode = prefs.get(Prefs.CLOCK);
        boolean twentyFour = mode == 2 || (mode == 0 && DateFormat.is24HourFormat(this));
        clock.setText(DateFormat.format(twentyFour ? "HH:mm" : "h:mm", now));
        date.setText(DateFormat.format("EEEE, MMMM d", now));
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        greeting.setText(hour < 5 ? "Good night" : hour < 12 ? "Good morning" : hour < 18 ? "Good afternoon" : "Good evening");
        network.setText(networkLabel());
    }

    private String networkLabel() {
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        NetworkCapabilities caps = cm == null ? null : cm.getNetworkCapabilities(cm.getActiveNetwork());
        if (caps == null) return "Offline";
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return "VPN on";
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "Ethernet";
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "Wi-Fi";
        return "Online";
    }
}
