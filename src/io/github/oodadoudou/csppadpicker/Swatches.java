package io.github.oodadoudou.csppadpicker;
import static io.github.oodadoudou.csppadpicker.Look.*;
import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.IntConsumer;
import java.util.stream.*;

/** The colours the user keeps, or the last ones painted with. Both outlive the app. Colours are 0xRRGGBB. */
final class Swatches extends LinearLayout {
    private static final int MOST = 120, GAP = Shape.GAP;
    private static final String KEPT = "kept", PAINTED = "painted", RECENT = "recent";

    IntConsumer onPick;
    private final SharedPreferences store;
    private final TextView keptTab, paintedTab;
    private final ImageView keep;
    private final Grid grid;
    private List<Integer> kept, painted;
    private int colour, columns = 1, rows = 1;

    Swatches(Context c, SharedPreferences store) {
        super(c);
        this.store = store;
        setOrientation(VERTICAL);
        kept = load(KEPT);
        painted = load(PAINTED);
        LinearLayout head = new LinearLayout(c);
        keptTab = tab(say("色板", "Palette"), false);
        paintedTab = tab(say("历史", "Recent"), true);
        head.addView(keptTab, -2, -1);
        head.addView(paintedTab, -2, -1);
        head.addView(new View(c), new LayoutParams(0, 1, 1));
        keep = icon(c, R.drawable.plus, "", this::keepOrRemove);
        head.addView(keep, px(PickerView.BUTTON), -1);
        addView(head, -1, px(PickerView.BUTTON));
        grid = new Grid(c);
        LayoutParams at = new LayoutParams(-1, 0, 1);
        at.setMargins(px(PickerView.MARGIN), 0, px(PickerView.MARGIN - GAP), 0);
        addView(grid, at);
        choose(recent());
    }

    /** As many as there is room for; the rest comes back in a larger window. */
    void shape(int columns, int rows) {
        if (this.columns == columns && this.rows == rows) return;
        this.columns = Math.max(1, columns);
        this.rows = rows;
        update();
    }

    private TextView tab(String word, boolean recent) {
        TextView t = new TextView(getContext()) {
            private final Paint line = new Paint();
            @Override protected void onDraw(Canvas c) {
                super.onDraw(c);
                if (!isSelected()) return;
                line.setColor(TEXT);
                c.drawRect(getPaddingLeft(), getHeight() - dp(9), getWidth() - getPaddingRight(), getHeight() - dp(7), line);
            }
        };
        t.setText(word);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 14);
        t.setTextColor(TEXT);
        t.setGravity(Gravity.CENTER);
        t.setPadding(px(PickerView.MARGIN), 0, px(PickerView.MARGIN), 0);
        t.setMinimumWidth(px(PickerView.BUTTON));
        t.setOnClickListener(v -> choose(recent));
        return t;
    }

    @Override public void setEnabled(boolean on) { super.setEnabled(on); update(); }

    private boolean recent() { return store.getBoolean(RECENT, false); }

    private void choose(boolean recent) {
        store.edit().putBoolean(RECENT, recent).apply();
        keptTab.setSelected(!recent);
        paintedTab.setSelected(recent);
        keptTab.setAlpha(recent ? 0.55f : 1);
        paintedTab.setAlpha(recent ? 1 : 0.55f);
        update();
    }

    void show(Colour.Rgb c) {
        int now = c.pack() & 0xffffff;
        if (now == colour) return;
        colour = now;
        update();
    }

    // The button takes away the kept colour in use, and keeps any other.
    private void update() {
        boolean known = kept.contains(colour), removes = known && !recent(), able = isEnabled() && (removes || !known && kept.size() < Math.min(MOST, rows * columns));
        Look.show(keep, removes ? R.drawable.minus : R.drawable.plus, removes ? say("从色板删掉", "Remove from palette") : say("存到色板", "Add to palette"));
        keep.setEnabled(able);
        keep.setAlpha(able ? 1 : 0.35f);
        grid.invalidate();
    }

    private void keepOrRemove() {
        boolean removes = kept.contains(colour);
        kept = removes ? without(kept, colour) : Stream.concat(kept.stream(), Stream.of(colour)).toList();
        save(kept, KEPT);
        choose(false);
    }

    /** The latest comes first. */
    void painted(int with) {
        if (!painted.isEmpty() && painted.get(0) == with) return;
        painted = Stream.concat(Stream.of(with), without(painted, with).stream()).limit(MOST).toList();
        save(painted, PAINTED);
        grid.invalidate();
    }

    private static List<Integer> without(List<Integer> colours, int unwanted) { return colours.stream().filter(c -> c != unwanted).toList(); }

    private List<Integer> load(String key) {
        String saved = store.getString(key, "");
        try { return saved.isEmpty() ? List.of() : Arrays.stream(saved.split(",")).map(c -> Integer.parseInt(c, 16) & 0xffffff).limit(MOST).toList(); }
        catch (NumberFormatException damaged) { android.util.Log.w("CSPPadPicker", "colours unreadable: " + key); return List.of(); }
    }
    private void save(List<Integer> colours, String key) {
        store.edit().putString(key, colours.stream().map(Integer::toHexString).collect(Collectors.joining(","))).apply();
    }

    private final class Grid extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int pressed = -1;
        Grid(Context c) { super(c); }

        private List<Integer> colours() { return recent() ? painted : kept; }

        private RectF cell(int i) {
            float w = getWidth() / (float) columns, h = getHeight() / (float) rows, x = i % columns * w, y = i / columns * h;
            return new RectF(x, y, x + w - dp(GAP), y + h - dp(GAP));
        }

        @Override protected void onDraw(Canvas c) {
            List<Integer> all = colours();
            float r = dp(RADIUS);
            for (int i = 0; i < Math.min(MOST, rows * columns); ++i) {
                RectF box = cell(i);
                boolean used = i < all.size();
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(used ? 0xff000000 | all.get(i) : WELL);
                c.drawRoundRect(box, r, r, paint);
                if (!used) continue;
                boolean chosen = all.get(i) == colour || i == pressed;
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(chosen ? 2 : 1));
                paint.setColor(chosen ? TEXT : EDGE);
                float half = paint.getStrokeWidth() / 2;
                box.inset(half, half);
                c.drawRoundRect(box, r, r, paint);
            }
        }

        private int at(MotionEvent e) {
            int column = (int) Math.floor(e.getX() * columns / getWidth()), row = (int) Math.floor(e.getY() * rows / getHeight());
            int i = row * columns + column;
            return column < 0 || column >= columns || row < 0 || row >= rows || i >= colours().size() ? -1 : i;
        }

        // Shown on the way down, used on the way up; leaving the colour takes it back.
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (!Swatches.this.isEnabled()) return true;
            int now = at(e);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> pressed = now;
                case MotionEvent.ACTION_MOVE -> { if (now != pressed) pressed = -1; }
                case MotionEvent.ACTION_UP -> { if (pressed >= 0 && now == pressed) onPick.accept(colours().get(now)); pressed = -1; }
                case MotionEvent.ACTION_CANCEL -> pressed = -1;
                default -> { return true; }
            }
            invalidate();
            return true;
        }
    }
}
