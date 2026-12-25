package io.github.oodadoudou.csppadpicker;
import static io.github.oodadoudou.csppadpicker.Look.*;
import android.content.*;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;

/** The picker window's contents: title bar, plane and sliders. Shows a phone instead while CSP is not connected. */
final class PickerView extends LinearLayout {
    static final int MARGIN = 10, SIDE = 264, SMALL = 176, ROW = 38, BUTTON = 44;
    private static final double NEUTRAL = 0.002;  // below this chroma a colour has no hue of its own

    private final Link link;
    private final SharedPreferences store;
    private final Runnable resized;
    private final PlaneView plane;
    private final FrameLayout well;
    private final LinearLayout waiting;
    private final TrackView[] tracks = new TrackView[4];
    private final TextView[] numbers = new TextView[3], names = new TextView[4];
    private final LinearLayout[] rows = new LinearLayout[4];
    private final ImageView size;
    final ImageView grey, area;
    final View title;

    private Colour.Tone wanted = new Colour.Tone(50, 0, 0);  // keeps the chroma asked for while lightness passes values that cannot show it
    private Colour.Rgb mixFrom = new Colour.Rgb(0, 0, 0), mixTo = new Colour.Rgb(1, 1, 1);
    private double mixAt = -1;
    private Link.State seen;
    private boolean linked;

    PickerView(Context c, Link link, SharedPreferences store, Runnable close, Runnable toggleGrey, Runnable setArea, Runnable resized) {
        super(c);
        this.link = link;
        this.store = store;
        this.resized = resized;
        setOrientation(VERTICAL);
        setBackgroundColor(PANEL);

        LinearLayout bar = new LinearLayout(c);
        bar.setBackgroundColor(TITLE);
        ImageView shut = icon(c, R.drawable.close, say("收起", "Close"), close);
        View space = new View(c);
        area = icon(c, R.drawable.area, say("灰度范围", "Grey area"), setArea);
        grey = icon(c, R.drawable.grey, "", toggleGrey);
        size = icon(c, R.drawable.larger, "", this::toggleSize);
        bar.addView(shut, px(BUTTON), px(BUTTON));
        bar.addView(space, new LayoutParams(0, px(BUTTON), 1));
        for (View v : new View[] {area, grey, size}) bar.addView(v, px(BUTTON), px(BUTTON));
        addView(bar);
        title = bar;

        plane = new PlaneView(c);
        waiting = new LinearLayout(c);
        waiting.setOrientation(VERTICAL);
        waiting.setGravity(Gravity.CENTER);
        ImageView phone = new ImageView(c);
        show(phone, R.drawable.phone, null);
        waiting.addView(phone, px(40), px(40));
        TextView what = text(say("点 CSP 的手机图标", "Tap CSP's phone icon"), 14);
        what.setPadding(0, px(8), 0, 0);
        what.setGravity(Gravity.CENTER);
        waiting.addView(what, -1, -2);
        well = new FrameLayout(c);
        well.addView(plane, -1, -1);
        well.addView(waiting, -1, -1);
        addView(well);

        String[] words = {say("明度", "Light"), say("饱和度", "Saturation"), say("色相", "Hue"), say("混合", "Mix")};
        for (int i = 0; i < 4; ++i) {
            rows[i] = new LinearLayout(c);
            rows[i].setGravity(Gravity.CENTER_VERTICAL);
            rows[i].setPadding(px(MARGIN), 0, px(MARGIN), 0);
            names[i] = text(words[i], 14);
            rows[i].addView(names[i], px(chinese() ? 48 : 72), -2);
            tracks[i] = new TrackView(c, i == 0);
            tracks[i].setContentDescription(words[i]);
            rows[i].addView(tracks[i], new LayoutParams(0, -1, 1));
            if (i < 3) {
                numbers[i] = text("", 13);
                numbers[i].setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
                numbers[i].setFontFeatureSettings("tnum");
                numbers[i].setGravity(Gravity.END);
                rows[i].addView(numbers[i], px(32), -2);
            }
            addView(rows[i], -1, px(ROW));
        }
        connect();
        applySize();
        setGrey(false);
        setLinked(false);
        redraw();
    }

    private TextView text(String words, int size) {
        TextView t = new TextView(getContext());
        t.setText(words);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, size);
        t.setTextColor(TEXT);
        return t;
    }

    private void connect() {
        plane.onPick = (chroma, hue) -> choose(new Colour.Tone(wanted.light(), chroma, hue));
        tracks[0].colourAt = t -> Colour.toRgb(within(t * 100, wanted.chroma(), wanted.hue()));
        tracks[0].onPick = t -> choose(new Colour.Tone(t * 100, wanted.chroma(), wanted.hue()));
        tracks[1].colourAt = t -> Colour.toRgb(new Colour.Tone(wanted.light(), t * Colour.maxChroma(wanted.light(), wanted.hue()), wanted.hue()));
        tracks[1].onPick = t -> choose(new Colour.Tone(wanted.light(), t * Colour.maxChroma(wanted.light(), wanted.hue()), wanted.hue()));
        tracks[2].colourAt = t -> Colour.toRgb(within(wanted.light(), wanted.chroma(), t * 2 * Math.PI));
        tracks[2].onPick = t -> choose(new Colour.Tone(wanted.light(), wanted.chroma(), t * 2 * Math.PI));
        tracks[3].colourAt = t -> Colour.mix(mixFrom, mixTo, t);
        tracks[3].onPick = this::chooseMix;
    }

    private static Colour.Tone within(double light, double chroma, double hue) { return new Colour.Tone(light, Math.min(chroma, Colour.maxChroma(light, hue)), hue); }

    private void toggleSize() { store.edit().putBoolean("large", !store.getBoolean("large", false)).apply(); applySize(); resized.run(); }

    // Small keeps the plane and the lightness slider only.
    private void applySize() {
        boolean large = store.getBoolean("large", false);
        int side = px(large ? SIDE : SMALL);
        LayoutParams at = new LayoutParams(side, side);
        at.setMargins(px(MARGIN), px(MARGIN), px(MARGIN), px(MARGIN / 2.0));
        well.setLayoutParams(at);
        for (int i = 0; i < 4; ++i) {
            rows[i].setVisibility(large || i == 0 ? VISIBLE : GONE);
            names[i].setVisibility(large ? VISIBLE : GONE);
            if (i < 3) numbers[i].setVisibility(large ? VISIBLE : GONE);
        }
        setPadding(0, 0, 0, px(MARGIN / 2.0));
        show(size, large ? R.drawable.smaller : R.drawable.larger, large ? say("缩小", "Shrink") : say("展开", "Expand"));
    }

    void setGrey(boolean on) {
        lit(grey, on);
        show(grey, R.drawable.grey, on ? say("看彩色", "Show colours") : say("看灰度", "Show greys"));
        area.setVisibility(on ? VISIBLE : GONE);
    }

    boolean isLinked() { return linked; }
    void setLinked(boolean on) {
        linked = on;
        plane.setVisibility(on ? VISIBLE : INVISIBLE);
        waiting.setVisibility(on ? GONE : VISIBLE);
        for (LinearLayout r : rows) r.setAlpha(on ? 1 : 0.35f);
        for (TrackView t : tracks) t.setEnabled(on);
        if (!on) seen = null;
    }

    private void choose(Colour.Tone t) {
        if (!linked) return;
        wanted = t;
        send(Colour.toRgb(shown()));
        mixAt = -1;
        redraw();
    }

    // The two ends stay put while mixing, although the colour in use is one of them.
    private void chooseMix(double t) {
        if (!linked) return;
        Colour.Rgb c = Colour.mix(mixFrom, mixTo, t);
        send(c);
        take(c);
        mixAt = t;
        redraw();
    }

    private void send(Colour.Rgb c) { link.set(c.pack() & 0xffffff); }
    private Colour.Tone shown() { return within(wanted.light(), wanted.chroma(), wanted.hue()); }
    private void take(Colour.Rgb c) {
        Colour.Tone t = Colour.toTone(c);
        wanted = new Colour.Tone(t.light(), t.chroma(), t.chroma() < NEUTRAL ? wanted.hue() : t.hue());
    }

    void state(Link.State now, boolean answer) {
        if (now.equals(seen)) return;
        seen = now;
        boolean mixing = mixAt >= 0 && answer;
        if (!mixing) { mixFrom = Colour.Rgb.of(now.main()); mixTo = Colour.Rgb.of(now.sub()); }
        if (!answer) {
            mixAt = -1;
            if (now.index() >= 0) take(now.index() == 1 ? mixTo : mixFrom);
        }
        redraw();
    }

    private void redraw() {
        Colour.Tone s = shown();
        double most = Colour.maxChroma(s.light(), s.hue()), chroma = most > 0 ? s.chroma() / most : 0, hue = s.hue() / (2 * Math.PI) - Math.floor(s.hue() / (2 * Math.PI));
        plane.show(s);
        double[] at = {s.light() / 100, chroma, hue, mixAt}, shows = {s.light(), chroma * 100, hue * 360};
        for (int i = 0; i < 4; ++i) tracks[i].show(at[i]);
        for (int i = 0; i < 3; ++i) numbers[i].setText(String.valueOf(Math.round(shows[i])));
    }
}
