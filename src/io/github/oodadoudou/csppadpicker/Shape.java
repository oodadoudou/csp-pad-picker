package io.github.oodadoudou.csppadpicker;

/**
 * Where the parts go in a picker of any size, in dp. The board lies above the sliders and the swatches, or beside
 * them where that makes it larger. Room to spare becomes more swatches, never an empty patch.
 */
record Shape(Box board, Box choice, Box sliders, double row, Box swatches, int columns, int swatchRows) {
    static final int MARGIN = 10, TITLE = 44, HEAD = 44, GRIP = 24, GAP = 4;
    static final int ROWS = 4;  // sliders below the plane; the wheel has a line to choose them, then HSV, RGB, both or none
    static final int LEFT = 1, RIGHT = 2, BOTTOM = 4;
    private static final int USUAL_ROWS = 3, LEAST_COLUMNS = 5;
    private static final double ROW = 38, MOST_ROW = 44, CELL = 38, MOST_GROWTH = 1.3, CORNER = 64, NEAR = MARGIN / 2.0;
    private static final double COLUMN = 240, LEAST_BOARD = 150;  // side by side
    private static final double SHARE = 0.45, SMALLEST = 120;  // of the width, for the board, before there are any swatches
    private static final double FILLS = 0.9, CLEARLY = 1.15;  // larger, to be worth a change of places
    private static final Box NONE = new Box(0, 0, 0, 0);

    record Size(double w, double h) {}
    record Box(double x, double y, double w, double h) {}

    // Small keeps the board and the lightness only.
    static Size usual(boolean large) { return large ? new Size(284, 661) : new Size(220, 325); }
    static double leastWidth(boolean large) { return large ? 240 : 180; }
    static double leastHeight(boolean large, double w, boolean wheel, int count) {
        double frame = TITLE + MARGIN + GRIP, block = block(wheel, count);
        return !large ? 235 : frame + (w >= MARGIN + LEAST_BOARD + COLUMN ? Math.max(block, LEAST_BOARD) : block + SMALLEST + NEAR);
    }
    private static double choice(boolean wheel) { return wheel ? ROW : 0; }
    private static double block(boolean wheel, int count) { return choice(wheel) + count * ROW; }

    /** A size as it can be used: not below the least, not beyond the room there is. */
    static Size fitted(Size wanted, boolean large, Size room, boolean wheel, int count) {
        Size s = wanted.w > 0 && wanted.h > 0 ? wanted : usual(large);
        double w = Math.max(Math.min(s.w, room.w), leastWidth(large));
        return new Size(w, Math.max(Math.min(s.h, room.h), leastHeight(large, w, wheel, count)));
    }

    static Shape of(Size s, boolean large, boolean wheel, int count) {
        double top = TITLE + MARGIN, high = s.h - top - GRIP;
        if (!large) return new Shape(new Box(MARGIN, top, s.w - 2 * MARGIN, high - ROW - NEAR), NONE, new Box(0, s.h - GRIP - ROW, s.w, ROW), ROW, NONE, 0, 0);
        Shape above = above(s, top, high, wheel, count);
        double side = Math.min(high, s.w - MARGIN - COLUMN), other = Math.min(above.board.w, above.board.h) * (above.swatchRows > 0 ? CLEARLY : 1);
        boolean fits = side >= LEAST_BOARD && high >= block(wheel, count), better = side >= FILLS * high && side >= other || above.board.h < SMALLEST;
        return fits && better ? beside(s, top, high, side, wheel, count) : above;
    }

    private static double inner(double width) { return width - 2 * MARGIN + GAP; }
    private static int columns(double width, double growth) { return (int) Math.max(LEAST_COLUMNS, Math.round(inner(width) / (CELL * growth))); }
    private static double swatches(int rows, double cell) { return rows > 0 ? HEAD + rows * cell : 0; }
    private static double row(int count, double spare) { return count > 0 && spare > 0 ? Math.min(ROW + spare / count, MOST_ROW) : ROW; }

    private static Shape above(Size s, double top, double high, boolean wheel, int count) {
        double wide = s.w - 2 * MARGIN, left = high - NEAR - block(wheel, count);
        int columns = columns(s.w, Colour.clamp(Math.min(s.w / usual(true).w, s.h / usual(true).h), 1, MOST_GROWTH));
        double cell = inner(s.w) / columns;
        int first = (int) Colour.clamp(Math.floor((left - HEAD - Math.max(SMALLEST, SHARE * wide)) / cell), 0, USUAL_ROWS);
        int rows = (int) Math.max(first, Math.floor((left - HEAD - wide) / cell));
        double swatches = swatches(rows, cell), row = row(count, left - swatches - wide), sliders = s.h - GRIP - swatches - count * row, choice = choice(wheel);
        return new Shape(new Box(MARGIN, top, wide, sliders - choice - top - NEAR), new Box(0, sliders - choice, s.w, choice), new Box(0, sliders, s.w, count * row), row,
            new Box(0, s.h - GRIP - swatches, s.w, swatches), columns, rows);
    }

    private static Shape beside(Size s, double top, double high, double side, boolean wheel, int count) {
        double x = MARGIN + side, width = s.w - x, choice = choice(wheel), left = high - block(wheel, count);
        int columns = columns(width, Colour.clamp(high / (ROWS * ROW + HEAD + USUAL_ROWS * CELL), 1, MOST_GROWTH));
        double cell = inner(width) / columns;
        int rows = (int) Math.max(0, Math.floor((left - HEAD) / cell));
        double swatches = swatches(rows, cell), row = row(count, left - swatches), sliders = top + choice;
        return new Shape(new Box(MARGIN, top, side, high), new Box(x, top, width, choice), new Box(x, sliders, width, count * row), row,
            new Box(x, sliders + count * row, width, swatches), columns, rows);
    }

    /** The edges a press takes hold of; the title bar moves the window instead. */
    static int edges(double x, double y, Size s) {
        if (y < TITLE) return 0;
        boolean low = y >= s.h - GRIP;
        double reach = low ? CORNER : MARGIN;
        return (x < reach ? LEFT : x >= s.w - reach ? RIGHT : 0) | (low ? BOTTOM : 0);
    }
}
