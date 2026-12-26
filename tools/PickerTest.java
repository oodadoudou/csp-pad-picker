package io.github.oodadoudou.csppadpicker;

/** Checks the colour sums and the picker's layout. Run by tools/test.sh. */
final class PickerTest {
    private static int failures;
    private static void check(boolean ok, String what, double value) { System.out.printf("%s  %s (%.4g)%n", ok ? "PASS" : "FAIL", what, value); if (!ok) ++failures; }
    private static int apart(Colour.Rgb a, Colour.Rgb b) {
        int p = a.pack(), q = b.pack(), most = 0;
        for (int shift : new int[] {0, 8, 16}) most = Math.max(most, Math.abs((p >> shift & 255) - (q >> shift & 255)));
        return most;
    }

    private static void layout() {
        double board = 1e9, over = 0, square = 0, empty = 0, row = 1e9;
        boolean clear = true;
        int sizes = 0, beside = 0;
        for (boolean large : new boolean[] {false, true}) for (int count : new int[] {-1, 0, 3, 6}) for (double w = Shape.leastWidth(large); w <= 1600; w += 13) for (double h = Shape.leastHeight(large, w, count >= 0, count < 0 ? Shape.ROWS : count); h <= 1100; h += 7) {
            Shape s = Shape.of(new Shape.Size(w, h), large, count >= 0, count < 0 ? Shape.ROWS : count);
            Shape.Box b = s.board(), o = s.choice(), t = s.sliders(), p = s.swatches();
            ++sizes;
            board = Math.min(board, Math.min(b.w(), b.h()));
            row = Math.min(row, s.row());
            for (Shape.Box x : new Shape.Box[] {b, o, t, p}) over = Math.max(over, Math.max(x.x() + x.w() - w, x.y() + x.h() - (h - Shape.GRIP)));
            boolean aside = b.x() + b.w() <= t.x() + 1e-9;
            clear &= aside || b.y() + b.h() <= t.y() + 1e-9;
            if (large && count >= 0) clear &= o.y() + o.h() <= t.y() + 1e-9 && (aside || b.y() + b.h() <= o.y() + 1e-9);
            if (s.swatchRows() > 0) {
                clear &= t.y() + t.h() <= p.y() + 1e-9;
                square = Math.max(square, Math.abs((p.w() - 2 * Shape.MARGIN + Shape.GAP) / s.columns() - (p.h() - Shape.HEAD) / s.swatchRows()));
            }
            if (aside) ++beside; else if (large) empty = Math.max(empty, (b.h() - b.w()) / ((w - 2 * Shape.MARGIN + Shape.GAP) / s.columns()));
        }
        check(board >= 100, "the board keeps a useful size in every window, dp", board);
        check(row >= 38, "the sliders stay high enough for a finger, dp", row);
        check(over < 1e-6, "nothing leaves the window, dp over", over);
        check(clear, "no part covers another, sizes tried", sizes);
        check(square < 1e-6, "swatches are square, dp off", square);
        check(empty < 1, "a high window leaves less than a row of swatches empty, rows", empty);
        check(beside > 0, "a wide window puts the board beside the sliders", beside);
        Shape usual = Shape.of(Shape.usual(true), true, false, 4), turned = Shape.of(Shape.usual(true), true, true, 3);
        check(usual.columns() == 7 && usual.swatchRows() == 3 && usual.board().equals(turned.board()) && usual.swatches().equals(turned.swatches()), "the usual large picker shows 21 swatches with either board", usual.board().h());
        Shape.Size room = new Shape.Size(1600, 1000), none = Shape.fitted(new Shape.Size(0, 0), true, room, false, 4), tiny = Shape.fitted(new Shape.Size(1, 1), true, room, false, 4), huge = Shape.fitted(new Shape.Size(9e3, 9e3), true, room, false, 4);
        check(none.equals(Shape.usual(true)) && tiny.equals(new Shape.Size(Shape.leastWidth(true), Shape.leastHeight(true, 0, false, 4))) && huge.equals(room), "a saved size is brought into the room there is", huge.w());
        Shape.Size s = new Shape.Size(300, 600);
        check(Shape.edges(5, 595, s) == (Shape.LEFT | Shape.BOTTOM) && Shape.edges(295, 595, s) == (Shape.RIGHT | Shape.BOTTOM) && Shape.edges(150, 595, s) == Shape.BOTTOM && Shape.edges(5, 300, s) == Shape.LEFT
            && Shape.edges(150, 300, s) == 0 && Shape.edges(5, 20, s) == 0, "edges and corners are told apart", Shape.BOTTOM);
    }

    public static void main(String[] none) {
        int there = 0, wheel = 0, tone = 0;
        double hue = 0;
        for (int r = 0; r <= 255; r += 15) for (int g = 0; g <= 255; g += 15) for (int b = 0; b <= 255; b += 15) {
            Colour.Rgb c = new Colour.Rgb(r / 255.0, g / 255.0, b / 255.0);
            Hsv v = Hsv.of(c, new Hsv(0.3, 0.6, 0));
            there = Math.max(there, apart(v.rgb(), c));
            wheel = Math.max(wheel, apart(Hsv.at(v.spot(), v.h()).rgb(), c));
            tone = Math.max(tone, apart(Colour.toRgb(Colour.toTone(c)), c));
            hue = Math.max(hue, Math.abs(Math.IEEEremainder(Hsv.hueAt(Hsv.onRing(v.h())) - v.h(), 1)));
        }
        check(there == 0, "HSV gives every colour back, worst difference", there);
        check(wheel == 0, "the triangle gives back the colour it marks, worst difference", wheel);
        check(hue < 1e-9, "the ring gives back the hue it marks, turns", hue);
        check(tone == 0, "lightness, chroma and hue give every colour back, worst difference", tone);
        Hsv grey = Hsv.of(new Colour.Rgb(0.5, 0.5, 0.5), new Hsv(0.3, 0.6, 1)), black = Hsv.of(new Colour.Rgb(0, 0, 0), new Hsv(0.3, 0.6, 1));
        check(grey.h() == 0.3 && black.h() == 0.3 && black.s() == 0.6, "black and grey keep the hue chosen before", grey.h());
        Hsv past = Hsv.at(new Colour.Spot(2, 0.5), 0.3);
        check(past.s() == 1 && past.v() == 1, "a drag past a corner stays on the corner", past.s());
        boolean inside = true;
        for (double x = -0.5; x <= 1.5; x += 0.05) for (double y = -0.5; y <= 1.5; y += 0.05) {
            Hsv c = Hsv.at(new Colour.Spot(x, y), 0.7);
            inside &= c.s() >= 0 && c.s() <= 1 && c.v() >= 0 && c.v() <= 1 && c.h() == 0.7;
        }
        check(inside, "every place gives a colour of the same hue", 0.7);
        check(!Hsv.isOnRing(Hsv.FULL) && !Hsv.isOnRing(Hsv.WHITE) && Hsv.isOnRing(Hsv.onRing(0.4)), "ring and triangle are told apart", Hsv.INSIDE);
        Colour.Rgb red = new Colour.Rgb(0, 0, 1), yellow = new Colour.Rgb(1, 0.9, 0), mixed = Pigment.mix(red, yellow, 0.5);
        check(mixed.g() > mixed.r() && mixed.g() > mixed.b(), "blue and yellow paint give green", mixed.g());
        layout();
        System.exit(failures == 0 ? 0 : 1);
    }
}
