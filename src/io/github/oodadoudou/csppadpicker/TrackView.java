package io.github.oodadoudou.csppadpicker;
import static io.github.oodadoudou.csppadpicker.Look.dp;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.function.*;

/** A slider whose track shows the colour each position gives. */
final class TrackView extends View {
    private static final int SAMPLES = 128;
    private static final float THICK = 10, GREY = 3.5f, KNOB_WIDE = 6, KNOB_HIGH = 18;  // the row around it takes the finger
    DoubleFunction<Colour.Rgb> colourAt;
    DoubleConsumer onPick;
    private final boolean showsGrey;  // adds the grey of the same lightness below
    private double position = -1;     // negative when nothing is chosen
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Bitmap colours = Bitmap.createBitmap(SAMPLES, 1, Bitmap.Config.ARGB_8888), greys = Bitmap.createBitmap(SAMPLES, 1, Bitmap.Config.ARGB_8888);

    TrackView(Context c, boolean showsGrey) { super(c); this.showsGrey = showsGrey; paint.setFilterBitmap(true); }

    void show(double at) {
        position = at;
        for (int i = 0; i < SAMPLES; ++i) {
            double t = (i + 0.5) / SAMPLES;
            colours.setPixel(i, 0, colourAt.apply(t).pack());
            if (showsGrey) greys.setPixel(i, 0, Colour.toRgb(new Colour.Tone(t * 100, 0, 0)).pack());
        }
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        float inset = dp(4), middle = getHeight() / 2f, top = middle - dp(THICK / 2), r = dp(2), half = dp(0.5);
        RectF box = new RectF(inset, top, getWidth() - inset, getHeight() - top);
        c.save();
        Path round = new Path();
        round.addRoundRect(box, r, r, Path.Direction.CW);
        c.clipPath(round);
        c.drawBitmap(colours, null, box, paint);
        if (showsGrey) c.drawBitmap(greys, null, new RectF(box.left, box.bottom - dp(GREY), box.right, box.bottom), paint);
        c.restore();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1));
        paint.setColor(Look.EDGE);
        c.drawRoundRect(box.left + half, box.top + half, box.right - half, box.bottom - half, r, r, paint);
        if (position < 0) return;
        float x = box.left + (float) position * box.width();
        RectF knob = new RectF(x - dp(KNOB_WIDE / 2), middle - dp(KNOB_HIGH / 2), x + dp(KNOB_WIDE / 2), middle + dp(KNOB_HIGH / 2));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xffededed);
        c.drawRoundRect(knob, r, r, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(0xff262626);
        c.drawRoundRect(knob, r, r, paint);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN || e.getActionMasked() == MotionEvent.ACTION_MOVE)
            onPick.accept(Colour.clamp((e.getX() - dp(4)) / (getWidth() - dp(8)), 0, 1));
        return true;
    }
}
