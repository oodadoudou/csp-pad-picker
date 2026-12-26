package io.github.oodadoudou.csppadpicker;

/** The same colour sums as the Mac picker: CIE L* for lightness, Oklab for hue and chroma. */
final class Colour {
    private Colour() {}

    record Rgb(double r, double g, double b) {
        static Rgb of(int c) { return new Rgb((c >> 16 & 255) / 255.0, (c >> 8 & 255) / 255.0, (c & 255) / 255.0); }
        int pack() { return 0xff000000 | (int) Math.round(r * 255) << 16 | (int) Math.round(g * 255) << 8 | (int) Math.round(b * 255); }
    }
    /** light 0..100, chroma in Oklab, hue in radians */
    record Tone(double light, double chroma, double hue) {}
    record Spot(double x, double y) {}

    static final double[] A = {0.3963377774, -0.1055613458, -0.0894841775}, B = {0.2158037573, -0.0638541728, -1.2914855480};
    static final double[][] TO_LINEAR = {{4.0767416621, -3.3077115913, 0.2309699292}, {-1.2684380046, 2.6097574011, -0.3413193965}, {-0.0041960863, -0.7034186147, 1.7076147010}};
    private static final double[][] TO_CONE = {{0.4122214708, 0.5363325363, 0.0514459929}, {0.2119034982, 0.6806995451, 0.1073969566}, {0.0883024619, 0.2817188376, 0.6299787005}};
    private static final double[] LUMA = {0.2126, 0.7152, 0.0722};
    static final double[] LUMA_CONE = new double[3];
    static final double SPREAD = 0.6, FULL = 0.33, SPAN = 1.86, CENTRE_X = 0.045, CENTRE_Y = -0.115;

    static { for (int k = 0; k < 3; ++k) for (int i = 0; i < 3; ++i) LUMA_CONE[k] += LUMA[i] * TO_LINEAR[i][k]; }

    static double clamp(double v, double low, double high) { return Math.max(low, Math.min(high, v)); }
    static double decode(double v) { return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4); }
    static double encode(double v) { return v <= 0.0031308 ? v * 12.92 : 1.055 * Math.pow(v, 1 / 2.4) - 0.055; }
    static double luminance(double light) { return light > 8 ? Math.pow((light + 16) / 116, 3) : light * 27 / 24389; }
    static double lightness(double y) { return y > 216.0 / 24389 ? 116 * Math.cbrt(y) - 16 : y * 24389 / 27; }

    private static double[] toLab(Rgb c) {
        double r = decode(c.r), g = decode(c.g), b = decode(c.b);
        double[] q = new double[3];
        for (int i = 0; i < 3; ++i) q[i] = Math.cbrt(TO_CONE[i][0] * r + TO_CONE[i][1] * g + TO_CONE[i][2] * b);
        return new double[] {0.2104542553 * q[0] + 0.7936177850 * q[1] - 0.0040720468 * q[2],
            1.9779984951 * q[0] - 2.4285922050 * q[1] + 0.4505937099 * q[2], 0.0259040371 * q[0] + 0.7827717662 * q[1] - 0.8086757660 * q[2]};
    }

    private static double[] toLinear(double l, double a, double b) {
        double[] q = new double[3], v = new double[3];
        for (int i = 0; i < 3; ++i) { double s = l + A[i] * a + B[i] * b; q[i] = s * s * s; }
        for (int i = 0; i < 3; ++i) v[i] = TO_LINEAR[i][0] * q[0] + TO_LINEAR[i][1] * q[1] + TO_LINEAR[i][2] * q[2];
        return v;
    }

    private static Rgb clipped(double[] v) { return new Rgb(one(v[0]), one(v[1]), one(v[2])); }
    private static double one(double v) { return encode(clamp(v, 0.0, 1.0)); }

    /** Oklab lightness that gives luminance y for this a and b */
    private static double solve(double y, double start, double a, double b) {
        double l = start;
        for (int n = 0; n < 5; ++n) {
            double value = -y, slope = 1e-6;
            for (int i = 0; i < 3; ++i) {
                double q = l + A[i] * a + B[i] * b, part = LUMA_CONE[i] * q * q;
                value += part * q;
                slope += 3 * part;
            }
            l -= value / slope;
        }
        return l;
    }

    private static double[] linearOf(Tone t) {
        double y = luminance(t.light), a = t.chroma * Math.cos(t.hue), b = t.chroma * Math.sin(t.hue);
        return toLinear(solve(y, Math.cbrt(y), a, b), a, b);
    }

    static Tone toTone(Rgb c) {
        double[] lab = toLab(c);
        double y = LUMA[0] * decode(c.r) + LUMA[1] * decode(c.g) + LUMA[2] * decode(c.b);
        return new Tone(clamp(lightness(y), 0.0, 100.0), Math.hypot(lab[1], lab[2]), Math.atan2(lab[2], lab[1]));
    }

    static Rgb toRgb(Tone t) { return clipped(linearOf(t)); }

    static double maxChroma(double light, double hue) {
        if (light <= 0 || light >= 100) return 0;
        double low = 0, high = FULL, least = -0.0095 * luminance(light);
        for (int i = 0; i < 13; ++i) {
            double middle = (low + high) / 2;
            boolean fits = true;
            for (double v : linearOf(new Tone(light, middle, hue))) if (v < least || v > 1 + 1e-6) fits = false;
            if (fits) low = middle; else high = middle;
        }
        return low;
    }

    static Rgb mix(Rgb from, Rgb to, double t) {
        double[] p = toLab(from), q = toLab(to);
        return clipped(toLinear(p[0] + (q[0] - p[0]) * t, p[1] + (q[1] - p[1]) * t, p[2] + (q[2] - p[2]) * t));
    }

    static Spot spotOf(double chroma, double hue) {
        double far = Math.pow(chroma / FULL, SPREAD);
        return new Spot((far * Math.cos(hue) - CENTRE_X) / SPAN + 0.5, (far * Math.sin(hue) - CENTRE_Y) / SPAN + 0.5);
    }

    static Tone toneAt(Spot s, double light) {
        double x = (s.x - 0.5) * SPAN + CENTRE_X, y = (s.y - 0.5) * SPAN + CENTRE_Y;
        return new Tone(light, FULL * Math.pow(Math.hypot(x, y), 1 / SPREAD), Math.atan2(y, x));
    }
}
