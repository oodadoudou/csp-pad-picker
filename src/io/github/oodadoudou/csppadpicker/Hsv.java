package io.github.oodadoudou.csppadpicker;

/** The colours of CSP's own wheel: hue in turns, saturation and value 0..1. The same sums as the Mac picker. */
record Hsv(double h, double s, double v) {
    /** From the centre to a corner of the triangle; the ring lies outside. Positions are 0..1 from the lower left corner. */
    private static final double REACH = 0.385, HALF = REACH * Math.sqrt(3) / 2;
    static final double INSIDE = 0.41, OUTSIDE = 0.5;
    static final Colour.Spot FULL = new Colour.Spot(0.5 + REACH, 0.5), WHITE = new Colour.Spot(0.5 - REACH / 2, 0.5 + HALF), BLACK = new Colour.Spot(0.5 - REACH / 2, 0.5 - HALF);

    Colour.Rgb rgb() { return new Colour.Rgb(channel(5), channel(3), channel(1)); }
    private double channel(double n) {
        double k = (n + (h - Math.floor(h)) * 6) % 6;
        return v * (1 - s * Colour.clamp(Math.min(k, 4 - k), 0, 1));
    }

    /** Keeps the hue of a grey and the saturation of black, which have none of their own. */
    static Hsv of(Colour.Rgb c, Hsv before) {
        double most = Math.max(c.r(), Math.max(c.g(), c.b())), span = most - Math.min(c.r(), Math.min(c.g(), c.b()));
        if (most <= 0) return new Hsv(before.h, before.s, 0);
        if (span <= 0) return new Hsv(before.h, 0, most);
        double sixth = most == c.r() ? (c.g() - c.b()) / span : most == c.g() ? 2 + (c.b() - c.r()) / span : 4 + (c.r() - c.g()) / span;
        return new Hsv(sixth / 6 - Math.floor(sixth / 6), span / most, most);
    }

    /** Where the colour lies in the triangle. */
    Colour.Spot spot() {
        double full = v * s, white = v * (1 - s), black = 1 - v;
        return new Colour.Spot(full * FULL.x() + white * WHITE.x() + black * BLACK.x(), full * FULL.y() + white * WHITE.y() + black * BLACK.y());
    }

    /** The colour of this hue at a place in the triangle, or the nearest one. */
    static Hsv at(Colour.Spot p, double h) {
        double[] share = shares(p);
        if (Math.min(share[0], Math.min(share[1], 1 - share[0] - share[1])) < 0) share = shares(nearest(p));
        double full = Colour.clamp(share[0], 0, 1), white = Colour.clamp(share[1], 0, 1), v = Math.min(full + white, 1);
        return new Hsv(h, v > 0 ? Math.min(full / v, 1) : 0, v);
    }

    /** How much of the full colour and of white there is; black is the rest. */
    private static double[] shares(Colour.Spot p) {
        double full = (p.x() - WHITE.x()) / (FULL.x() - WHITE.x());
        return new double[] {full, (1 - full) / 2 + (p.y() - 0.5) / (2 * HALF)};
    }

    private static Colour.Spot nearest(Colour.Spot p) {
        Colour.Spot[] corner = {FULL, WHITE, BLACK};
        Colour.Spot best = FULL;
        for (int i = 0; i < 3; ++i) {
            Colour.Spot a = corner[i], b = corner[(i + 1) % 3];
            double dx = b.x() - a.x(), dy = b.y() - a.y(), t = Colour.clamp(((p.x() - a.x()) * dx + (p.y() - a.y()) * dy) / (dx * dx + dy * dy), 0, 1);
            Colour.Spot on = new Colour.Spot(a.x() + t * dx, a.y() + t * dy);
            if (i == 0 || distance(on, p) < distance(best, p)) best = on;
        }
        return best;
    }
    private static double distance(Colour.Spot a, Colour.Spot b) { return Math.hypot(a.x() - b.x(), a.y() - b.y()); }

    /** Red is on top, the hues follow clockwise. */
    static Colour.Spot onRing(double h) {
        double radius = (INSIDE + OUTSIDE) / 2;
        return new Colour.Spot(0.5 + radius * Math.sin(h * 2 * Math.PI), 0.5 + radius * Math.cos(h * 2 * Math.PI));
    }
    static double hueAt(Colour.Spot p) {
        double h = Math.atan2(p.x() - 0.5, p.y() - 0.5) / (2 * Math.PI);
        return h - Math.floor(h);
    }
    static boolean isOnRing(Colour.Spot p) { return Math.hypot(p.x() - 0.5, p.y() - 0.5) >= INSIDE; }
}
