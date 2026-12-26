package io.github.oodadoudou.csppadpicker;
import static io.github.oodadoudou.csppadpicker.Look.*;
import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;

/** The picker window's contents: title bar, plane or wheel, sliders and kept colours. Shows a phone instead while CSP is not connected. */
final class PickerView extends ViewGroup {
    static final int MARGIN = Shape.MARGIN, BUTTON = 44;
    private static final double NEUTRAL = 0.002;  // below this chroma a colour has no hue of its own

    private static final String[] GROUPS = {"HSV", "RGB"};

    private final Link link;
    private final SharedPreferences store;
    private final Runnable resized;
    private final PlaneView plane;
    private final FrameLayout well;
    private final LinearLayout waiting;
    private final WheelView wheel;
    private final Row[] rows = new Row[4], wheelRows = new Row[6];
    private final Swatches swatches;
    private final ImageView size, paint, board;
    private final LinearLayout choice;  // which sliders the wheel has
    private final TextView[] groups = new TextView[2];
    final ImageView grey, area;
    final View title;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Shape.Size wide = Shape.usual(false);
    private Shape shape = Shape.of(wide, false, false, 1);

    private Colour.Tone wanted = new Colour.Tone(50, 0, 0);  // keeps the chroma asked for while lightness passes values that cannot show it
    private Colour.Rgb mixFrom = new Colour.Rgb(0, 0, 0), mixTo = new Colour.Rgb(1, 1, 1);
    private double mixAt = -1;
    private Colour.Rgb current = Colour.toRgb(wanted);
    private Hsv hsv = new Hsv(0, 0, 0);  // keeps the hue and saturation a grey or black has lost in CSP
    private Link.State seen;
    private boolean linked, greys;

    PickerView(Context c, Link link, SharedPreferences store, Runnable close, Runnable toggleGrey, Runnable setArea, Runnable resized) {
        super(c);
        this.link = link;
        this.store = store;
        this.resized = resized;
        setBackgroundColor(PANEL);

        LinearLayout bar = new LinearLayout(c);
        bar.setBackgroundColor(TITLE);
        ImageView shut = icon(c, R.drawable.close, say("收起", "Close"), close);
        View space = new View(c);
        area = icon(c, R.drawable.area, say("灰度范围", "Grey area"), setArea);
        grey = icon(c, R.drawable.grey, "", toggleGrey);
        size = icon(c, R.drawable.larger, "", this::toggleSize);
        board = icon(c, R.drawable.wheel, "", this::toggleBoard);
        bar.addView(shut, px(BUTTON), px(BUTTON));
        bar.addView(space, new LinearLayout.LayoutParams(0, px(BUTTON), 1));
        for (View v : new View[] {board, area, grey, size}) bar.addView(v, px(BUTTON), px(BUTTON));
        addView(bar);
        title = bar;

        plane = new PlaneView(c);
        wheel = new WheelView(c);
        waiting = new LinearLayout(c);
        waiting.setOrientation(LinearLayout.VERTICAL);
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
        well.addView(wheel, -1, -1);
        well.addView(waiting, -1, -1);
        addView(well);

        String[] words = {say("明度", "Light"), say("饱和度", "Saturation"), say("色相", "Hue"), say("混合", "Mix")};
        for (int i = 0; i < 4; ++i) rows[i] = row(words[i], chinese() ? 48 : 72, i == 0, i < 3);
        for (int i = 0; i < 6; ++i) wheelRows[i] = row("HSVRGB".substring(i, i + 1), 20, false, true);
        choice = new LinearLayout(c);
        choice.setPadding(px(MARGIN - 4), 0, 0, 0);
        for (int i = 0; i < 2; ++i) {
            String key = GROUPS[i];
            groups[i] = text(key, 13);
            groups[i].setGravity(Gravity.CENTER);
            groups[i].setOnClickListener(v -> toggleGroup(key));
            choice.addView(groups[i], px(56), -1);
        }
        addView(choice);
        // Takes the place of a number and the margin beside it, so that a finger hits it.
        paint = icon(c, R.drawable.paint, "", this::togglePaint);
        rows[3].box.setPadding(px(MARGIN), 0, 0, 0);
        rows[3].box.addView(paint, px(32 + MARGIN), -1);
        swatches = new Swatches(c, store);
        addView(swatches);
        setWillNotDraw(false);
        connect();
        applySize();
        applyPaint();
        setGrey(false);
        setLinked(false);
        redraw();
    }

    private record Row(LinearLayout box, TextView name, TrackView track, TextView number) {}

    private Row row(String word, int width, boolean showsGrey, boolean counts) {
        LinearLayout box = new LinearLayout(getContext());
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(px(MARGIN), 0, px(MARGIN), 0);
        TextView name = text(word, 14), number = text("", 13);
        box.addView(name, px(width), -2);
        TrackView track = new TrackView(getContext(), showsGrey);
        track.setContentDescription(word);
        box.addView(track, new LinearLayout.LayoutParams(0, -1, 1));
        number.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        number.setFontFeatureSettings("tnum");
        number.setGravity(Gravity.END);
        if (counts) box.addView(number, px(32), -2);
        addView(box);
        return new Row(box, name, track, number);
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
        rows[0].track.colourAt = t -> Colour.toRgb(within(t * 100, wanted.chroma(), wanted.hue()));
        rows[0].track.onPick = t -> choose(new Colour.Tone(t * 100, wanted.chroma(), wanted.hue()));
        rows[1].track.colourAt = t -> Colour.toRgb(new Colour.Tone(wanted.light(), t * Colour.maxChroma(wanted.light(), wanted.hue()), wanted.hue()));
        rows[1].track.onPick = t -> choose(new Colour.Tone(wanted.light(), t * Colour.maxChroma(wanted.light(), wanted.hue()), wanted.hue()));
        rows[2].track.colourAt = t -> Colour.toRgb(within(wanted.light(), wanted.chroma(), t * 2 * Math.PI));
        rows[2].track.onPick = t -> choose(new Colour.Tone(wanted.light(), wanted.chroma(), t * 2 * Math.PI));
        rows[3].track.colourAt = this::mixed;
        rows[3].track.onPick = this::chooseMix;
        wheel.onPick = this::chooseHsv;
        for (int i = 0; i < 3; ++i) {
            int at = i;
            wheelRows[i].track.colourAt = t -> hsvWith(at, t).rgb();
            wheelRows[i].track.onPick = t -> chooseHsv(hsvWith(at, t));
            wheelRows[i + 3].track.colourAt = t -> rgbWith(at, t);
            wheelRows[i + 3].track.onPick = t -> chooseRgb(rgbWith(at, t));
        }
        swatches.onPick = c -> chooseRgb(Colour.Rgb.of(c));
    }

    private static Colour.Tone within(double light, double chroma, double hue) { return new Colour.Tone(light, Math.min(chroma, Colour.maxChroma(light, hue)), hue); }

    private Hsv hsvWith(int part, double t) { return new Hsv(part == 0 ? t : hsv.h(), part == 1 ? t : hsv.s(), part == 2 ? t : hsv.v()); }
    private Colour.Rgb rgbWith(int part, double t) { return new Colour.Rgb(part == 0 ? t : current.r(), part == 1 ? t : current.g(), part == 2 ? t : current.b()); }

    private boolean large() { return store.getBoolean("large", false); }
    private boolean usesWheel() { return store.getBoolean("wheel", false); }
    private boolean has(String group) { return store.getBoolean(group, group.equals(GROUPS[0])); }
    private boolean has(int wheelRow) { return has(GROUPS[wheelRow / 3]); }
    private int count() { return !usesWheel() ? rows.length : (has(GROUPS[0]) ? 3 : 0) + (has(GROUPS[1]) ? 3 : 0); }

    private void toggleGroup(String group) {
        store.edit().putBoolean(group, !has(group)).apply();
        resized.run();
        redraw();
    }

    private String sizeKey(String side) { return side + (large() ? " large" : " small"); }

    /** The window's size, as last chosen for the small or the large picker, within the room there is. All in dp. */
    Shape.Size fit(Shape.Size room) {
        wide = Shape.fitted(new Shape.Size(store.getFloat(sizeKey("w"), 0), store.getFloat(sizeKey("h"), 0)), large(), room, usesWheel(), count());
        applySize();
        return wide;
    }

    void resize(Shape.Size s) { wide = s; reshape(); }
    void keepSize() { store.edit().putFloat(sizeKey("w"), (float) wide.w()).putFloat(sizeKey("h"), (float) wide.h()).apply(); }
    double leastWidth() { return Shape.leastWidth(large()); }
    double leastHeight(double width) { return Shape.leastHeight(large(), width, usesWheel(), count()); }

    // The places are worked out by Shape; the parts only have to fill them.
    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(px(wide.w()), px(wide.h()));
        place((view, x, y, right, bottom) -> view.measure(MeasureSpec.makeMeasureSpec(right - x, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(bottom - y, MeasureSpec.EXACTLY)));
    }
    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) { place(View::layout); }

    private interface Placing { void put(View view, int left, int top, int right, int bottom); }
    private void place(Placing how) {
        put(how, title, new Shape.Box(0, 0, wide.w(), Shape.TITLE));
        put(how, well, shape.board());
        Shape.Box s = shape.sliders();
        if (choice.getVisibility() != GONE) put(how, choice, shape.choice());
        int at = 0;
        for (Row r : large() && usesWheel() ? wheelRows : rows) if (r.box.getVisibility() != GONE) put(how, r.box, new Shape.Box(s.x(), s.y() + at++ * shape.row(), s.w(), shape.row()));
        if (swatches.getVisibility() != GONE) put(how, swatches, shape.swatches());
    }
    private static void put(Placing how, View v, Shape.Box b) { how.put(v, px(b.x()), px(b.y()), px(b.x() + b.w()), px(b.y() + b.h())); }

    /** The edges held by a press here, 0 for none. */
    int edges(MotionEvent e) { return Shape.edges(e.getX() / dp(1), e.getY() / dp(1), wide); }
    @Override public boolean onInterceptTouchEvent(MotionEvent e) { return e.getActionMasked() == MotionEvent.ACTION_DOWN && edges(e) != 0; }

    // Two strokes across each lower corner.
    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        line.setColor(EDGE);
        line.setStrokeWidth(dp(1.5));
        line.setStrokeCap(Paint.Cap.ROUND);
        float w = getWidth(), h = getHeight(), in = dp(5);
        for (float far : new float[] {dp(9), dp(16)}) {
            c.drawLine(in, h - far, far, h - in, line);
            c.drawLine(w - in, h - far, w - far, h - in, line);
        }
    }

    private void toggleBoard() {
        store.edit().putBoolean("wheel", !usesWheel()).apply();
        resized.run();
        redraw();
    }

    private void toggleSize() { store.edit().putBoolean("large", !large()).apply(); resized.run(); redraw(); }

    private Colour.Rgb mixed(double t) { return store.getBoolean("paint", false) ? Pigment.mix(mixFrom, mixTo, t) : Colour.mix(mixFrom, mixTo, t); }

    private void togglePaint() {
        store.edit().putBoolean("paint", !store.getBoolean("paint", false)).apply();
        applyPaint();
        if (linked && mixAt >= 0) chooseMix(mixAt); else redraw();
    }

    private void applyPaint() {
        boolean on = store.getBoolean("paint", false);
        lit(paint, on);
        show(paint, R.drawable.paint, on ? say("恢复普通混合", "Mix evenly") : say("像颜料一样混合", "Mix like paint"));
    }

    private void applySize() {
        boolean large = large(), turns = usesWheel();
        for (int i = 0; i < rows.length; ++i) {
            rows[i].box.setVisibility(large ? turns ? GONE : VISIBLE : i == 0 ? VISIBLE : GONE);
            rows[i].name.setVisibility(large ? VISIBLE : GONE);
            rows[i].number.setVisibility(large ? VISIBLE : GONE);
        }
        choice.setVisibility(large && turns ? VISIBLE : GONE);
        for (int i = 0; i < wheelRows.length; ++i) wheelRows[i].box.setVisibility(large && turns && has(i) ? VISIBLE : GONE);
        for (int i = 0; i < groups.length; ++i) {
            boolean on = has(GROUPS[i]);
            lit(groups[i], on);
            groups[i].setSelected(on);
            groups[i].setAlpha(on ? 1 : 0.55f);
        }
        reshape();
        show(size, large ? R.drawable.smaller : R.drawable.larger, large ? say("缩小", "Shrink") : say("展开", "Expand"));
        show(board, turns ? R.drawable.plane : R.drawable.wheel, turns ? say("换成明度色盘", "Same-light colours") : say("换成色环", "Colour wheel"));
        showBoard();
    }

    // On its own while the window is dragged, since it runs for every frame.
    private void reshape() {
        shape = Shape.of(wide, large(), usesWheel(), count());
        swatches.setVisibility(shape.swatchRows() > 0 ? VISIBLE : GONE);
        swatches.shape(shape.columns(), shape.swatchRows());
        showArea();
        requestLayout();
    }

    private void showBoard() {
        plane.setVisibility(linked && !usesWheel() ? VISIBLE : INVISIBLE);
        wheel.setVisibility(linked && usesWheel() ? VISIBLE : INVISIBLE);
    }

    void setGrey(boolean on) {
        lit(grey, on);
        show(grey, R.drawable.grey, on ? say("看彩色", "Show colours") : say("看灰度", "Show greys"));
        greys = on;
        showArea();
    }
    private void showArea() { area.setVisibility(greys && wide.w() >= 5 * BUTTON ? VISIBLE : GONE); }

    boolean isLinked() { return linked; }
    void setLinked(boolean on) {
        linked = on;
        showBoard();
        waiting.setVisibility(on ? GONE : VISIBLE);
        for (Row[] group : new Row[][] {rows, wheelRows}) for (Row r : group) { r.box.setAlpha(on ? 1 : 0.35f); r.track.setEnabled(on); }
        swatches.setAlpha(on ? 1 : 0.35f);
        swatches.setEnabled(on);
        if (!on) seen = null;
    }

    private void choose(Colour.Tone t) {
        if (!linked) return;
        wanted = t;
        current = Colour.toRgb(shown());
        send(current);
        mixAt = -1;
        redraw();
    }

    private void chooseHsv(Hsv c) {
        if (linked) hsv = c;
        chooseRgb(c.rgb());
    }

    private void chooseRgb(Colour.Rgb c) {
        if (!linked) return;
        send(c);
        take(c);
        mixAt = -1;
        redraw();
    }

    /** A press outside this window is taken as painting with the colour in use. */
    void pressedOutside() {
        if (linked && seen != null && seen.index() >= 0) swatches.painted(seen.index() == 1 ? seen.sub() : seen.main());
    }

    // The two ends stay put while mixing, although the colour in use is one of them.
    private void chooseMix(double t) {
        if (!linked) return;
        Colour.Rgb c = mixed(t);
        send(c);
        take(c);
        mixAt = t;
        redraw();
    }

    private void send(Colour.Rgb c) { link.set(c.pack() & 0xffffff); }
    private Colour.Tone shown() { return within(wanted.light(), wanted.chroma(), wanted.hue()); }
    private void take(Colour.Rgb c) {
        current = c;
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

    // Only what can be seen is worked out.
    private void redraw() {
        if (hsv.rgb().pack() != current.pack()) hsv = Hsv.of(current, hsv);
        boolean turns = usesWheel();
        swatches.show(current);
        if (turns) wheel.show(hsv);
        if (turns && large()) {
            double[] at = {hsv.h(), hsv.s(), hsv.v(), current.r(), current.g(), current.b()}, scale = {360, 100, 100, 255, 255, 255};
            for (int i = 0; i < 6; ++i) if (has(i)) fill(wheelRows[i], at[i], at[i] * scale[i]);
            return;
        }
        Colour.Tone s = shown();
        double most = Colour.maxChroma(s.light(), s.hue()), chroma = most > 0 ? s.chroma() / most : 0, hue = s.hue() / (2 * Math.PI) - Math.floor(s.hue() / (2 * Math.PI));
        if (!turns) plane.show(s);
        double[] at = {s.light() / 100, chroma, hue, mixAt}, shows = {s.light(), chroma * 100, hue * 360, 0};
        for (int i = 0; i < (large() ? 4 : 1); ++i) fill(rows[i], at[i], shows[i]);
    }

    private static void fill(Row r, double at, double number) {
        r.track.show(at);
        r.number.setText(String.valueOf(Math.round(number)));
    }
}
