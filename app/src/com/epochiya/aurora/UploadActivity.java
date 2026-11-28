package com.epochiya.aurora;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;

/**
 * "From your phone": shows an address and a 4-digit code. The upload page only exists while this screen is open.
 */
public class UploadActivity extends Activity implements UploadServer.Listener {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private Prefs prefs;
    private Ui ui;
    private UploadServer server;
    private TextView address, code, status;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        ui = new Ui(this, prefs);
        DisplayMetrics dm = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(dm);
        ui.wallpaper = Wallpaper.current(this, prefs, ui, dm.widthPixels, dm.heightPixels);

        FrameLayout root = new FrameLayout(this);
        LauncherActivity.Backdrop b = new LauncherActivity.Backdrop(this);
        b.set(ui.wallpaper);
        root.addView(b, MATCH, MATCH);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(ui.overlayPanel(panel, "from your phone"));
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        int p = ui.dp(48);
        panel.setPadding(p, p + (ui.s.glass ? 0 : ui.dp(6)), p, ui.dp(40));

        TextView title = ui.heading(34);
        title.setText(ui.s.mono ? "send a picture from your phone" : "Send a picture from your phone");
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        panel.addView(title, centered());

        // Three steps side by side, each centered in its own column.
        LinearLayout steps = new LinearLayout(this);
        steps.setPadding(0, ui.dp(34), 0, 0);
        steps.addView(step("1", "Connect your phone to the same Wi-Fi as this TV"), column());
        steps.addView(step("2", "Open the address below in its browser"), column());
        steps.addView(step("3", "Choose a photo and enter the code"), column());
        panel.addView(steps, new LinearLayout.LayoutParams(MATCH, WRAP));

        // The two things to type, side by side and large.
        LinearLayout values = new LinearLayout(this);
        values.setPadding(0, ui.dp(36), 0, 0);
        address = ui.heading(40);
        address.setTypeface(android.graphics.Typeface.MONOSPACE);
        address.setSingleLine();
        values.addView(valueBox("Address", address), new LinearLayout.LayoutParams(0, WRAP, 1.7f));
        code = ui.heading(56);
        code.setTextColor(ui.accent);
        code.setTypeface(android.graphics.Typeface.MONOSPACE);
        code.setLetterSpacing(0.2f);
        code.setSingleLine();
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, WRAP, 1f);
        cl.leftMargin = ui.dp(24);
        values.addView(valueBox("Code", code), cl);
        panel.addView(values, new LinearLayout.LayoutParams(MATCH, WRAP));

        status = ui.label("Waiting for your phone");
        status.setGravity(Gravity.CENTER_HORIZONTAL);
        status.setPadding(0, ui.dp(30), 0, 0);
        panel.addView(status, centered());

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Math.round(dm.widthPixels * 0.8f), WRAP, Gravity.CENTER);
        root.addView(panel, lp);
        setContentView(root);
        Ui.enter(panel, 0, ui.dp(30), ui.reduceMotion);
    }

    private LinearLayout.LayoutParams centered() {
        return new LinearLayout.LayoutParams(MATCH, WRAP);
    }

    private LinearLayout.LayoutParams column() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        lp.setMargins(ui.dp(12), 0, ui.dp(12), 0);
        return lp;
    }

    /** A numbered step: the number centered above a short line of text. */
    private LinearLayout step(String n, String text) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView num = ui.text(17, ui.s.onAccent, true);
        num.setText(n);
        num.setGravity(Gravity.CENTER);
        num.setBackground(ui.surface(ui.accent, ui.s.glass ? 999 : 0, 0));
        col.addView(num, new LinearLayout.LayoutParams(ui.dp(38), ui.dp(38)));
        TextView t = ui.text(19, ui.s.body, false);
        t.setText(text);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setLineSpacing(0, 1.15f);
        t.setPadding(0, ui.dp(14), 0, 0);
        col.addView(t, new LinearLayout.LayoutParams(MATCH, WRAP));
        return col;
    }

    /** A labelled box holding one value to type on the phone, centered. */
    private LinearLayout valueBox(String label, TextView value) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setBackground(ui.surface(ui.s.glass ? Ui.withAlpha(ui.s.fg, 0x10) : ui.s.control, ui.s.rCard, ui.s.panelBorder));
        box.setPadding(ui.dp(20), ui.dp(18), ui.dp(20), ui.dp(22));
        TextView l = ui.label(ui.s.mono ? label.toLowerCase() : label);
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        box.addView(l, new LinearLayout.LayoutParams(MATCH, WRAP));
        value.setGravity(Gravity.CENTER_HORIZONTAL);
        value.setPadding(0, ui.dp(12), 0, 0);
        box.addView(value, new LinearLayout.LayoutParams(MATCH, WRAP));
        return box;
    }

    @Override
    protected void onResume() {
        super.onResume();
        try {
            server = new UploadServer(this, this);
            server.start();
            address.setText(server.address.replace("http://", ""));
            code.setText(server.code);
            status.setText("Waiting for your phone");
        } catch (IOException e) {
            address.setText("Not available");
            code.setText("");
            status.setText(e.getMessage() != null ? e.getMessage() : "Couldn't start. Check that the TV is on Wi-Fi or Ethernet.");
        }
    }

    @Override
    protected void onPause() {
        if (server != null) server.stop();
        server = null;
        super.onPause();
    }

    @Override
    public void onStatus(String text) {
        main.post(() -> status.setText(text));
    }

    @Override
    public void onReceived(String wallpaperName) {
        main.post(() -> {
            prefs.setWallpaper(Wallpaper.IMAGE, wallpaperName);
            status.setText("Background set");
            main.postDelayed(this::finish, 1200);
        });
    }

    @Override
    public void onLocked() {
        main.post(() -> {
            code.setText("");
            status.setText("Locked after too many wrong codes. Close this screen and open it again for a new code.");
        });
    }
}
