package com.epochiya.aurora;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Every clock design in one view, so the home screen and the previews in Customize draw the same thing.
 * Thin: huge light digits. Stacked: hours over minutes, heavy, minutes in the accent. Minimal: one quiet line.
 * Terminal: monospace with seconds and a blinking cursor. Analog: a drawn face with an accent second hand.
 */
final class ClockView extends LinearLayout {
    static final int THIN = 0, STACKED = 1, MINIMAL = 2, TERMINAL = 3, ANALOG = 4, WORDS = 5, RING = 6, FLIP = 7;

    private final Ui ui;
    private final int design;
    private final boolean twentyFour;
    private TextView time, hours, minutes, date;
    private Face face;
    private RingFace ringFace;
    private FlipCard[] flips;
    private float scale;
    private boolean cursor = true;

    ClockView(Context c, Ui ui, int design, float scale, int gravity, boolean twentyFour) {
        super(c);
        this.ui = ui;
        this.design = design;
        this.twentyFour = twentyFour;
        this.scale = scale;
        setOrientation(design == MINIMAL ? HORIZONTAL : VERTICAL);
        setGravity(design == MINIMAL ? Gravity.BOTTOM | gravity : gravity);
        Ui.Style s = ui.s;
        switch (design) {
            case STACKED:
                hours = big(s.mono ? s.strong : s.clockBold, 104 * scale, s.fg);
                minutes = big(s.mono ? s.strong : s.clockBold, 104 * scale, ui.accent);
                minutes.setPadding(0, -Math.round(ui.px(30 * scale)), 0, 0);
                addView(hours, wrap());
                addView(minutes, wrap());
                date = small(17 * scale);
                date.setPadding(ui.dp(4 * scale), ui.dp(4 * scale), 0, 0);
                addView(date, wrap());
                break;
            case MINIMAL:
                time = big(s.strong, 34 * scale, s.fg);
                addView(time, wrap());
                date = small(18 * scale);
                date.setPadding(ui.dp(14 * scale), 0, 0, ui.dp(3 * scale));
                addView(date, wrap());
                break;
            case TERMINAL:
                time = big(s.mono ? s.regular : android.graphics.Typeface.MONOSPACE, 64 * scale, s.fg);
                addView(time, wrap());
                date = small(17 * scale);
                date.setTypeface(android.graphics.Typeface.MONOSPACE);
                date.setPadding(ui.dp(4 * scale), ui.dp(6 * scale), 0, 0);
                addView(date, wrap());
                break;
            case ANALOG:
                face = new Face(c, ui);
                int size = Math.round(ui.px(190 * scale));
                addView(face, new LayoutParams(size, size));
                date = small(17 * scale);
                date.setGravity(Gravity.CENTER_HORIZONTAL);
                date.setPadding(0, ui.dp(12 * scale), 0, 0);
                LayoutParams dl = new LayoutParams(size, LayoutParams.WRAP_CONTENT);
                addView(date, dl);
                break;
            case WORDS:
                time = big(s.display, 50 * scale, s.fg);
                time.setLineSpacing(0, 1.05f);
                if (gravity == Gravity.CENTER_HORIZONTAL) time.setGravity(Gravity.CENTER_HORIZONTAL);
                if (gravity == Gravity.END) time.setGravity(Gravity.END);
                addView(time, wrap());
                date = small(17 * scale);
                date.setPadding(ui.dp(4 * scale), ui.dp(14 * scale), 0, 0);
                addView(date, wrap());
                break;
            case RING:
                ringFace = new RingFace(c, ui);
                int rs = Math.round(ui.px(230 * scale));
                addView(ringFace, new LayoutParams(rs, rs));
                break;
            case FLIP:
                LinearLayout row = new LinearLayout(c);
                row.setGravity(Gravity.CENTER_VERTICAL);
                flips = new FlipCard[4];
                for (int i = 0; i < 4; i++) {
                    flips[i] = new FlipCard(c, ui, scale);
                    LayoutParams fl = new LayoutParams(Math.round(ui.px(78 * scale)), Math.round(ui.px(112 * scale)));
                    fl.rightMargin = Math.round(ui.px(i == 1 ? 4 : 8) * scale);
                    if (i == 2) fl.leftMargin = Math.round(ui.px(4 * scale));
                    row.addView(flips[i], fl);
                    if (i == 1) {
                        TextView colon = big(s.clockBold, 64 * scale, s.muted);
                        colon.setText(":");
                        row.addView(colon, wrap());
                    }
                }
                addView(row, wrap());
                date = small(17 * scale);
                date.setPadding(ui.dp(4 * scale), ui.dp(14 * scale), 0, 0);
                addView(date, wrap());
                break;
            default:
                time = big(s.mono ? s.regular : s.clockThin, 96 * scale, s.fg);
                addView(time, wrap());
                date = small(19 * scale);
                date.setPadding(ui.dp(6 * scale), 0, 0, 0);
                addView(date, wrap());
        }
        update(new Date());
    }

    /** Whether this design shows seconds and needs a tick every second. */
    boolean everySecond() {
        return design == TERMINAL || design == ANALOG || design == RING;
    }

    void update(Date now) {
        Calendar cal = Calendar.getInstance();
        cal.setTime(now);
        String hm = DateFormat.format(twentyFour ? "HH:mm" : "h:mm", now).toString();
        switch (design) {
            case STACKED:
                hours.setText(DateFormat.format(twentyFour ? "HH" : "hh", now));
                minutes.setText(DateFormat.format("mm", now));
                date.setText(DateFormat.format("EEEE, MMM d", now));
                break;
            case MINIMAL:
                time.setText(hm);
                date.setText(DateFormat.format("EEE, MMMM d", now));
                break;
            case TERMINAL:
                cursor = !cursor;
                time.setText(DateFormat.format(twentyFour ? "HH:mm:ss" : "hh:mm:ss", now) + (cursor ? "_" : " "));
                date.setText(DateFormat.format("EEE dd MMM yyyy", now).toString().toLowerCase(Locale.getDefault()));
                break;
            case ANALOG:
                face.set(cal.get(Calendar.HOUR), cal.get(Calendar.MINUTE), cal.get(Calendar.SECOND));
                date.setText(DateFormat.format("EEE d MMM", now));
                break;
            case WORDS:
                time.setText(words(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE)));
                date.setText(DateFormat.format("EEEE, MMMM d", now));
                break;
            case RING:
                ringFace.set(hm, DateFormat.format("EEE d MMM", now).toString(), cal.get(Calendar.MINUTE),
                        cal.get(Calendar.SECOND));
                break;
            case FLIP:
                String digits = DateFormat.format(twentyFour ? "HHmm" : "hhmm", now).toString();
                for (int i = 0; i < 4 && i < digits.length(); i++) flips[i].show(String.valueOf(digits.charAt(i)));
                date.setText(DateFormat.format("EEEE, MMMM d", now));
                break;
            default:
                time.setText(hm);
                date.setText(DateFormat.format("EEEE, MMMM d", now));
        }
    }

    private TextView big(android.graphics.Typeface face, float sp, int color) {
        TextView t = new TextView(getContext());
        t.setTypeface(face);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setFontFeatureSettings("tnum");
        t.setLetterSpacing(ui.s.mono ? -0.04f : -0.02f);
        return t;
    }

    private TextView small(float sp) {
        TextView t = new TextView(getContext());
        t.setTypeface(ui.s.regular);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(ui.s.muted);
        return t;
    }

    private static LayoutParams wrap() {
        return new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
    }

    /** An analog face: a soft disc, twelve hour marks, rounded hands and an accent second hand. */
    static final class Face extends View {
        private final Ui ui;
        private final Paint disc = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint hand = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sec = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float h, m, sAngle;

        Face(Context c, Ui ui) {
            super(c);
            this.ui = ui;
            disc.setColor(ui.s.glass ? Ui.withAlpha(ui.s.fg, 0x14) : ui.s.control);
            ring.setStyle(Paint.Style.STROKE);
            ring.setColor(ui.s.panelBorder);
            hand.setColor(ui.s.fg);
            hand.setStrokeCap(ui.s.mono ? Paint.Cap.SQUARE : Paint.Cap.ROUND);
            sec.setColor(ui.accent);
            sec.setStrokeCap(Paint.Cap.ROUND);
        }

        void set(int hour, int minute, int second) {
            m = minute + second / 60f;
            h = hour + m / 60f;
            sAngle = second;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), cx = w / 2f, cy = getHeight() / 2f, r = Math.min(w, getHeight()) / 2f - 2;
            ring.setStrokeWidth(Math.max(1f, r * 0.02f));
            c.drawCircle(cx, cy, r, disc);
            c.drawCircle(cx, cy, r, ring);
            for (int i = 0; i < 12; i++) {
                double a = Math.PI * 2 * i / 12;
                float in = i % 3 == 0 ? r * 0.78f : r * 0.86f;
                hand.setStrokeWidth(i % 3 == 0 ? r * 0.035f : r * 0.02f);
                c.drawLine(cx + (float) Math.sin(a) * in, cy - (float) Math.cos(a) * in,
                        cx + (float) Math.sin(a) * r * 0.92f, cy - (float) Math.cos(a) * r * 0.92f, hand);
            }
            line(c, cx, cy, h / 12f, r * 0.5f, r * 0.07f, hand);
            line(c, cx, cy, m / 60f, r * 0.74f, r * 0.045f, hand);
            sec.setStrokeWidth(r * 0.018f);
            line(c, cx, cy, sAngle / 60f, r * 0.82f, r * 0.018f, sec);
            c.drawCircle(cx, cy, r * 0.045f, sec);
        }

        private static void line(Canvas c, float cx, float cy, float turns, float len, float width, Paint p) {
            double a = Math.PI * 2 * turns;
            p.setStrokeWidth(width);
            c.drawLine(cx, cy, cx + (float) Math.sin(a) * len, cy - (float) Math.cos(a) * len, p);
        }
    }

    private static final String[] HOURS = {"twelve", "one", "two", "three", "four", "five", "six", "seven", "eight",
            "nine", "ten", "eleven"};
    private static final String[] PAST = {"", "five past", "ten past", "quarter past", "twenty past",
            "twenty-five past", "half past", "twenty-five to", "twenty to", "quarter to", "ten to", "five to"};

    /** "It's quarter past one", to the nearest five minutes, with the phrase that changes in the accent. */
    private CharSequence words(int hour24, int minute) {
        int rounded = Math.round(minute / 5f);          // 0..12
        int step = rounded % 12;
        int h = hour24 + (rounded >= 7 ? 1 : 0);        // "twenty-five to" and later name the next hour
        String hourWord = HOURS[h % 12];
        String lead = ui.s.mono ? "it's " : "It's ";
        android.text.SpannableStringBuilder b = new android.text.SpannableStringBuilder(lead);
        String key = step == 0 ? hourWord : PAST[step];
        int start = b.length();
        b.append(key);
        b.setSpan(new android.text.style.ForegroundColorSpan(ui.accent), start, b.length(), 0);
        b.append('\n').append(step == 0 ? "o'clock" : hourWord);
        return b;
    }

    /** A ring that fills with the minutes; a dot runs around the outside with the seconds; the time in the middle. */
    static final class RingFace extends View {
        private final Ui ui;
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint big = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint small = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF box = new android.graphics.RectF();
        private String time = "", date = "";
        private float minute, second;

        RingFace(Context c, Ui ui) {
            super(c);
            this.ui = ui;
            track.setStyle(Paint.Style.STROKE);
            track.setColor(Ui.withAlpha(ui.s.fg, 0x26));
            arc.setStyle(Paint.Style.STROKE);
            arc.setColor(ui.accent);
            arc.setStrokeCap(ui.s.rCard == 0 ? Paint.Cap.BUTT : Paint.Cap.ROUND);
            dot.setColor(ui.s.fg);
            big.setColor(ui.s.fg);
            big.setTypeface(ui.s.display);
            big.setTextAlign(Paint.Align.CENTER);
            small.setColor(ui.s.muted);
            small.setTypeface(ui.s.regular);
            small.setTextAlign(Paint.Align.CENTER);
        }

        void set(String time, String date, int minute, int second) {
            this.time = time;
            this.date = date;
            this.minute = minute + second / 60f;
            this.second = second;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), cx = w / 2f, cy = getHeight() / 2f, r = Math.min(w, getHeight()) / 2f;
            float stroke = r * 0.07f, ringR = r - stroke * 1.6f;
            track.setStrokeWidth(stroke);
            arc.setStrokeWidth(stroke);
            box.set(cx - ringR, cy - ringR, cx + ringR, cy + ringR);
            c.drawArc(box, 0, 360, false, track);
            c.drawArc(box, -90, Math.max(1f, minute / 60f * 360f), false, arc);
            double a = Math.PI * 2 * second / 60f;
            float dr = r - stroke * 0.4f;
            c.drawCircle(cx + (float) Math.sin(a) * dr, cy - (float) Math.cos(a) * dr, stroke * 0.32f, dot);
            big.setTextSize(r * 0.42f);
            c.drawText(time, cx, cy + r * 0.12f, big);
            small.setTextSize(r * 0.14f);
            c.drawText(date, cx, cy + r * 0.38f, small);
        }
    }

    /** One split-flap card. When its digit changes it flips over, top half folding away. */
    static final class FlipCard extends android.widget.FrameLayout {
        private final TextView digit;
        private final View seam;
        private final boolean reduceMotion;
        private String value = "";

        FlipCard(Context c, Ui ui, float scale) {
            super(c);
            reduceMotion = ui.reduceMotion;
            setBackground(ui.surface(ui.s.glass ? Ui.withAlpha(ui.s.fg, 0x1F) : ui.s.control,
                    Math.min(ui.s.rCard, 12) * scale, ui.s.glass ? 0 : ui.s.panelBorder));
            setClipToOutline(true);
            digit = new TextView(c);
            digit.setTypeface(ui.s.clockBold);
            digit.setTextColor(ui.s.fg);
            digit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 74 * scale);
            digit.setIncludeFontPadding(false);
            digit.setGravity(Gravity.CENTER);
            addView(digit, new LayoutParams(-1, -1));
            seam = new View(c);
            seam.setBackgroundColor(Ui.withAlpha(ui.s.canvas, 0xB3));
            addView(seam, new LayoutParams(-1, Math.max(1, Math.round(ui.px(2 * scale))), Gravity.CENTER_VERTICAL));
            setCameraDistance(ui.px(4000));
        }

        void show(String v) {
            if (v.equals(value)) return;
            boolean first = value.isEmpty();
            value = v;
            if (first || reduceMotion) {
                digit.setText(v);
                return;
            }
            animate().cancel();
            animate().rotationX(-90f).setDuration(150).setInterpolator(Ui.EMPHASIZED).withEndAction(() -> {
                digit.setText(value);
                setRotationX(90f);
                animate().rotationX(0f).setDuration(220).setInterpolator(Ui.DECEL).start();
            }).start();
        }
    }
}
