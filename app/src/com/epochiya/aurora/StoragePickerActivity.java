package com.epochiya.aurora;

import android.Manifest;
import android.app.Activity;
import android.content.ContentUris;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.DisplayMetrics;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Pick a background from pictures already on the TV (Downloads, Pictures, camera folders, anything LocalSend
 * received). Asks once for permission to read photos; only the picture you pick is copied into Aurora.
 */
public class StoragePickerActivity extends Activity {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    private static final int ASK = 7;
    private static final int MAX_PICTURES = 120;

    private Prefs prefs;
    private Ui ui;
    private FrameLayout root;
    private LinearLayout grid;
    private TextView status;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        ui = new Ui(this, prefs);
        DisplayMetrics dm = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(dm);
        ui.wallpaper = Wallpaper.current(this, prefs, ui, dm.widthPixels, dm.heightPixels);

        root = new FrameLayout(this);
        LauncherActivity.Backdrop b = new LauncherActivity.Backdrop(this);
        b.set(ui.wallpaper);
        root.addView(b, MATCH, MATCH);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(ui.panel(panel, "pictures on this tv"));
        int p = ui.dp(40);
        panel.setPadding(p, p + (ui.s.glass ? 0 : ui.dp(6)), p, 0);
        TextView title = ui.heading(34);
        title.setText(ui.s.mono ? "pictures on this tv" : "Pictures on this TV");
        panel.addView(title);
        status = ui.label("Looking for pictures");
        status.setPadding(0, ui.dp(10), 0, ui.dp(6));
        panel.addView(status);
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipChildren(false);
        grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setClipChildren(false);
        grid.setClipToPadding(false);
        grid.setPadding(ui.dp(8), ui.dp(10), ui.dp(8), ui.dp(60));
        scroll.addView(grid, new FrameLayout.LayoutParams(MATCH, WRAP));
        panel.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(MATCH, MATCH);
        lp.setMargins(ui.dp(72), ui.dp(56), ui.dp(72), -ui.dp(20));
        root.addView(panel, lp);
        setContentView(root);

        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            status.setText("Aurora needs permission to see the photos on this TV.");
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, ASK);
        } else {
            load();
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (code != ASK) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) load();
        else status.setText("Without photo access Aurora can't list pictures. You can still send one from your phone.");
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    private void load() {
        worker.execute(() -> {
            List<Uri> uris = new ArrayList<>();
            String[] cols = {MediaStore.Images.Media._ID};
            try (Cursor c = getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cols, null, null,
                    MediaStore.Images.Media.DATE_MODIFIED + " DESC")) {
                while (c != null && c.moveToNext() && uris.size() < MAX_PICTURES) {
                    uris.add(ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(0)));
                }
            } catch (RuntimeException ignored) {
            }
            main.post(() -> show(uris));
        });
    }

    private void show(List<Uri> uris) {
        if (uris.isEmpty()) {
            status.setText("No pictures found. Save one to Downloads or Pictures, or send one from your phone.");
            return;
        }
        status.setText(uris.size() + (uris.size() == 1 ? " picture" : " pictures") + ", newest first. OK sets it as your background.");
        int columns = 4;
        int cellW = ui.dp(330), cellH = Math.round(cellW * 9f / 16f);
        LinearLayout row = null;
        View first = null;
        for (int i = 0; i < uris.size(); i++) {
            if (i % columns == 0) {
                row = new LinearLayout(this);
                row.setClipChildren(false);
                row.setPadding(0, ui.dp(14), 0, ui.dp(14));
                grid.addView(row);
            }
            final Uri uri = uris.get(i);
            FrameLayout tile = new FrameLayout(this);
            tile.setFocusable(true);
            tile.setClickable(true);
            Ui.noDefaultHighlight(tile);
            tile.setClipToOutline(true);
            tile.setBackground(ui.surface(ui.s.control, ui.s.rCard, ui.s.glass ? 0 : ui.s.panelBorder));
            final ImageView img = new ImageView(this);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            tile.addView(img, MATCH, MATCH);
            Ui.Ring ring = new Ui.Ring(ui.accent, ui.px(3), ui.px(ui.s.rCard), 0, 0);
            tile.setOnFocusChangeListener((v, f) -> {
                tile.setForeground(f ? ring : null);
                Ui.focusScale(v, f, 1.06f, ui.reduceMotion);
            });
            tile.setOnClickListener(v -> pick(uri));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cellW, cellH);
            lp.rightMargin = ui.dp(22);
            row.addView(tile, lp);
            if (first == null) first = tile;
            worker.execute(() -> {
                Bitmap thumb = thumbnail(uri, cellW, cellH);
                if (thumb != null) main.post(() -> img.setImageBitmap(thumb));
            });
        }
        if (first != null) first.requestFocus();
    }

    private Bitmap thumbnail(Uri uri, int w, int h) {
        try {
            if (Build.VERSION.SDK_INT >= 29) return getContentResolver().loadThumbnail(uri, new Size(w, h), null);
            return MediaStore.Images.Thumbnails.getThumbnail(getContentResolver(), ContentUris.parseId(uri),
                    MediaStore.Images.Thumbnails.MINI_KIND, null);
        } catch (Exception e) {
            return null;
        }
    }

    private void pick(Uri uri) {
        status.setText("Setting your background");
        worker.execute(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new java.io.IOException("Couldn't open that picture.");
                String name = Wallpaper.importImage(this, in);
                main.post(() -> {
                    prefs.setWallpaper(Wallpaper.IMAGE, name);
                    Toast.makeText(this, "Background set", Toast.LENGTH_SHORT).show();
                    finish();
                });
            } catch (Exception e) {
                main.post(() -> status.setText(e.getMessage() != null ? e.getMessage() : "Couldn't use that picture."));
            }
        });
    }
}
