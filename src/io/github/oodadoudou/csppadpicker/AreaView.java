package io.github.oodadoudou.csppadpicker;
import static io.github.oodadoudou.csppadpicker.Look.dp;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.function.Consumer;

/** Drag an edge or a corner to set where the canvas is; a tap outside the edges ends it. */
final class AreaView extends View {
    private static final int LEAST = 120, REACH = 28;
    private final Rect area;
    private final Consumer<Rect> changed;
    private final Runnable done;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean left, right, top, bottom;

    AreaView(Context c, Rect area, Consumer<Rect> changed, Runnable done) { super(c); this.area = new Rect(area); this.changed = changed; this.done = done; }

    @Override protected void onDraw(Canvas c) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(4)); paint.setColor(0x99000000); c.drawRect(area, paint);
        paint.setStrokeWidth(dp(2)); paint.setColor(Color.WHITE); c.drawRect(area, paint);
        paint.setStyle(Paint.Style.FILL);
        float r = dp(7);
        for (int x : new int[] {area.left, area.centerX(), area.right}) for (int y : new int[] {area.top, area.centerY(), area.bottom}) {
            if (x == area.centerX() && y == area.centerY()) continue;
            paint.setColor(0x99000000); c.drawRect(x - r - 2, y - r - 2, x + r + 2, y + r + 2, paint);
            paint.setColor(Color.WHITE); c.drawRect(x - r, y - r, x + r, y + r, paint);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY(), reach = dp(REACH);
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            boolean across = x > area.left - reach && x < area.right + reach, along = y > area.top - reach && y < area.bottom + reach;
            left = along && Math.abs(x - area.left) < reach; right = !left && along && Math.abs(x - area.right) < reach;
            top = across && Math.abs(y - area.top) < reach; bottom = !top && across && Math.abs(y - area.bottom) < reach;
        } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
            if (left) area.left = Math.max(0, Math.min((int) x, area.right - LEAST));
            if (right) area.right = Math.min(getWidth(), Math.max((int) x, area.left + LEAST));
            if (top) area.top = Math.max(0, Math.min((int) y, area.bottom - LEAST));
            if (bottom) area.bottom = Math.min(getHeight(), Math.max((int) y, area.top + LEAST));
            if (left || right || top || bottom) changed.accept(new Rect(area));
            invalidate();
        } else if (e.getActionMasked() == MotionEvent.ACTION_UP && !(left || right || top || bottom)) done.run();
        return true;
    }
}
