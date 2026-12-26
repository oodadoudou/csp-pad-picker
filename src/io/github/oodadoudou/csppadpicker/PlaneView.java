package io.github.oodadoudou.csppadpicker;
import static io.github.oodadoudou.csppadpicker.Look.dp;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.Arrays;

/** The colours of one lightness. Grey is at the dot, stronger colours lie further out. */
final class PlaneView extends View {
    interface Pick { void at(double chroma, double hue); }
    private static final int HUES = 240;
    private static final String PICTURE = """
        uniform float2 corner; uniform float side; uniform float y; uniform float start;
        const float3 A = float3(0.3963377774, -0.1055613458, -0.0894841775);
        const float3 B = float3(0.2158037573, -0.0638541728, -1.2914855480);
        const float3 R = float3(4.0767416621, -3.3077115913, 0.2309699292);
        const float3 G = float3(-1.2684380046, 2.6097574011, -0.3413193965);
        const float3 U = float3(-0.0041960863, -0.7034186147, 1.7076147010);
        half4 main(float2 p) {
            float2 at = (float2((p.x - corner.x) / side, 1 - (p.y - corner.y) / side) - 0.5) * 1.86 + float2(0.045, -0.115);
            float far = max(length(at), 1e-5);
            float2 ab = at / far * 0.33 * pow(far, 1 / 0.6);
            float3 luma = 0.2126 * R + 0.7152 * G + 0.0722 * U, s = A * ab.x + B * ab.y;
            float l = start;
            for (int i = 0; i < 5; ++i) {
                float3 q = l + s, part = luma * q * q;
                l -= (dot(part, q) - y) / (3 * (part.x + part.y + part.z) + 1e-6);
            }
            float3 q = l + s; q = q * q * q;
            float3 v = clamp(float3(dot(R, q), dot(G, q), dot(U, q)), 0.0, 1.0);
            float3 c = mix(v * 12.92, 1.055 * pow(max(v, float3(1e-6)), float3(1 / 2.4)) - 0.055, step(float3(0.0031308), v));
            return half4(half3(c), 1);
        }""";

    Pick onPick;
    private Colour.Tone tone = new Colour.Tone(50, 0, 0);
    private final RuntimeShader shader = new RuntimeShader(PICTURE);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path outline = new Path();
    private final double[] most = new double[HUES];
    private double drawn = -1;
    private float left, top, side;  // the largest square in the middle

    PlaneView(Context c) { super(c); }

    void show(Colour.Tone t) { tone = t; invalidate(); }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        side = Math.min(w, h);
        left = (w - side) / 2;
        top = (h - side) / 2;
        shader.setFloatUniform("corner", left, top);
        shader.setFloatUniform("side", side);
    }

    private PointF point(double chroma, double hue) {
        Colour.Spot s = Colour.spotOf(chroma, hue);
        return new PointF(left + (float) s.x() * side, top + (1 - (float) s.y()) * side);
    }

    private void prepare() {
        if (drawn != tone.light()) for (int i = 0; i < HUES; ++i) most[i] = Colour.maxChroma(tone.light(), i * 2 * Math.PI / HUES);
        drawn = tone.light();
        outline.rewind();
        for (int i = 0; i < HUES; ++i) {
            PointF p = point(most[i], i * 2 * Math.PI / HUES);
            if (i == 0) outline.moveTo(p.x, p.y); else outline.lineTo(p.x, p.y);
        }
        outline.close();
        double y = Colour.luminance(tone.light());
        shader.setFloatUniform("y", (float) y);
        shader.setFloatUniform("start", (float) Math.cbrt(y));
    }

    @Override protected void onDraw(Canvas c) {
        prepare();
        float r = dp(Look.RADIUS), half = dp(0.5), w = getWidth(), h = getHeight();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Look.WELL);
        c.drawRoundRect(0, 0, w, h, r, r, paint);
        paint.setColor(Color.BLACK);
        paint.setShader(shader);
        c.drawPath(outline, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1));
        paint.setColor(Look.EDGE);
        c.drawRoundRect(half, half, w - half, h - half, r, r, paint);

        PointF grey = point(0, 0), at = point(tone.chroma(), tone.hue());
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(tone.light() > 55 ? 0xb3000000 : 0xb3ffffff);
        c.drawCircle(grey.x, grey.y, dp(2), paint);
        Look.mark(c, paint, at.x, at.y, Colour.toRgb(tone));
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() != MotionEvent.ACTION_DOWN && e.getActionMasked() != MotionEvent.ACTION_MOVE) return true;
        Colour.Tone t = Colour.toneAt(new Colour.Spot((e.getX() - left) / side, 1 - (e.getY() - top) / side), tone.light());
        onPick.at(Math.min(t.chroma(), Colour.maxChroma(t.light(), t.hue())), t.hue());
        return true;
    }
}
