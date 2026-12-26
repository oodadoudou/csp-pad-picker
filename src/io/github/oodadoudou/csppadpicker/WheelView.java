package io.github.oodadoudou.csppadpicker;
import static io.github.oodadoudou.csppadpicker.Look.dp;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.function.Consumer;

/** A ring of hues around a triangle of tints and shades, in the middle of the space there is. */
final class WheelView extends View {
    // White and the full colour add up by their shares, which is what saturation and value amount to.
    private static final String TRIANGLE = """
        uniform float2 corner; uniform float side; uniform float2 white; uniform float width; uniform float height; uniform float3 full;
        half4 main(float2 p) {
            float2 at = float2((p.x - corner.x) / side, 1 - (p.y - corner.y) / side);
            float f = clamp((at.x - white.x) / width, 0.0, 1.0);
            float w = clamp((1 - f) / 2 + (at.y - 0.5) / height, 0.0, 1.0);
            return half4(half3(min(float3(w) + f * full, float3(1))), 1);
        }""";

    Consumer<Hsv> onPick;
    private Hsv colour = new Hsv(0, 0, 0);
    private boolean turning;
    private float left, top, side;
    private final RuntimeShader shader = new RuntimeShader(TRIANGLE);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), hues = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path tints = new Path();

    WheelView(Context c) { super(c); hues.setStyle(Paint.Style.STROKE); }

    void show(Hsv c) { colour = c; invalidate(); }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        side = Math.min(w, h) - dp(6);  // the mark on the ring is wider than a small ring
        left = (w - side) / 2;
        top = (h - side) / 2;
        int[] all = new int[7];
        for (int i = 0; i < 7; ++i) all[i] = new Hsv(i / 6.0, 1, 1).rgb().pack();
        SweepGradient sweep = new SweepGradient(w / 2f, h / 2f, all, null);
        Matrix up = new Matrix();
        up.setRotate(-90, w / 2f, h / 2f);
        sweep.setLocalMatrix(up);
        hues.setShader(sweep);
        hues.setStrokeWidth((float) (Hsv.OUTSIDE - Hsv.INSIDE) * side);
        tints.rewind();
        PointF full = point(Hsv.FULL), white = point(Hsv.WHITE), black = point(Hsv.BLACK);
        tints.moveTo(full.x, full.y);
        tints.lineTo(white.x, white.y);
        tints.lineTo(black.x, black.y);
        tints.close();
        shader.setFloatUniform("corner", left, top);
        shader.setFloatUniform("side", side);
        shader.setFloatUniform("white", (float) Hsv.WHITE.x(), (float) Hsv.WHITE.y());
        shader.setFloatUniform("width", (float) (Hsv.FULL.x() - Hsv.WHITE.x()));
        shader.setFloatUniform("height", (float) (Hsv.WHITE.y() - Hsv.BLACK.y()));
    }

    private PointF point(Colour.Spot s) { return new PointF(left + (float) s.x() * side, top + (1 - (float) s.y()) * side); }

    @Override protected void onDraw(Canvas c) {
        float x = getWidth() / 2f, y = getHeight() / 2f;
        c.drawCircle(x, y, (float) (Hsv.INSIDE + Hsv.OUTSIDE) / 2 * side, hues);
        Colour.Rgb full = new Hsv(colour.h(), 1, 1).rgb();
        shader.setFloatUniform("full", (float) full.r(), (float) full.g(), (float) full.b());
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.BLACK);
        paint.setShader(shader);
        c.drawPath(tints, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1));
        paint.setColor(Look.EDGE);
        c.drawPath(tints, paint);
        c.drawCircle(x, y, (float) Hsv.INSIDE * side, paint);
        c.drawCircle(x, y, (float) Hsv.OUTSIDE * side - dp(0.5), paint);
        PointF hue = point(Hsv.onRing(colour.h())), at = point(colour.spot());
        Look.mark(c, paint, hue.x, hue.y, full);
        Look.mark(c, paint, at.x, at.y, colour.rgb());
    }

    // A drag stays with the part it began on.
    @Override public boolean onTouchEvent(MotionEvent e) {
        int what = e.getActionMasked();
        if (what != MotionEvent.ACTION_DOWN && what != MotionEvent.ACTION_MOVE) return true;
        Colour.Spot p = new Colour.Spot((e.getX() - left) / side, 1 - (e.getY() - top) / side);
        if (what == MotionEvent.ACTION_DOWN) turning = Hsv.isOnRing(p);
        onPick.accept(turning ? new Hsv(Hsv.hueAt(p), colour.s(), colour.v()) : Hsv.at(p, colour.h()));
        return true;
    }
}
