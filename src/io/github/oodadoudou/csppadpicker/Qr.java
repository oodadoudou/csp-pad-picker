package io.github.oodadoudou.csppadpicker;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Reads a QR code that is drawn upright and undamaged on the screen, as CSP shows it. */
final class Qr {
    private static final int[][] ECC = {
        {7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30, 28, 28},
        {10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24, 28, 28, 26, 26, 26},
        {13, 22, 18, 26, 18, 24, 18, 22, 20, 24, 28, 26, 24, 20, 30, 24, 28, 28, 26, 30},
        {17, 28, 22, 16, 22, 28, 26, 26, 24, 28, 24, 28, 22, 24, 24, 30, 28, 28, 26, 28}};
    private static final int[][] BLOCKS = {
        {1, 1, 1, 1, 1, 2, 2, 2, 2, 4, 4, 4, 4, 4, 6, 6, 6, 6, 7, 8},
        {1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10, 10, 11, 13, 14, 16},
        {1, 1, 2, 2, 4, 4, 6, 6, 8, 8, 8, 10, 12, 16, 12, 17, 16, 18, 21, 20},
        {1, 1, 2, 4, 4, 4, 5, 6, 8, 8, 11, 11, 16, 16, 18, 16, 19, 21, 25, 25}};
    private static final int[] LEVEL = {1, 0, 3, 2};  // the two format bits to a row of the tables
    private static final int MOST = 20;

    private record Corner(double x, double y, double module) {}
    private final int[] pixels;
    private final int width, height;

    private Qr(int[] pixels, int width, int height) { this.pixels = pixels; this.width = width; this.height = height; }

    /** The text of the first code found, or null. */
    static String read(int[] pixels, int width, int height) {
        Qr q = new Qr(pixels, width, height);
        List<Corner> all = q.corners();
        for (Corner a : all) for (Corner b : all) for (Corner c : all) {
            double wide = b.x - a.x, tall = c.y - a.y, m = a.module;
            if (wide < 14 * m || Math.abs(wide - tall) > m || Math.abs(b.y - a.y) > m || Math.abs(c.x - a.x) > m) continue;
            int size = (int) Math.round(wide / m) + 7;
            for (int near = -2; near <= 2; ++near) {
                int n = size + near;
                if (n % 4 != 1 || n < 21 || (n - 17) / 4 > MOST) continue;
                try {
                    String text = decode(q.sample(a, wide / (n - 7), tall / (n - 7), n), n);
                    if (text != null) return text;
                } catch (IndexOutOfBoundsException notACode) { continue; }
            }
        }
        return null;
    }

    private boolean dark(int x, int y) {
        int p = pixels[y * width + x];
        return (p >> 16 & 255) + (p >> 8 & 255) + (p & 255) < 384;
    }

    // Dark and light in the shares 1:1:3:1:1, along a row and then down the same place.
    private List<Corner> corners() {
        List<Corner> found = new ArrayList<>();
        for (int y = 0; y < height; y += 2) {
            int[] run = new int[5];
            boolean was = false;
            for (int x = 0; x < width; ++x) {
                boolean now = dark(x, y);
                if (now == was) { run[4]++; continue; }
                if (was && even(run)) add(found, x - run[4] - run[3] - run[2] / 2.0, y);
                System.arraycopy(run, 1, run, 0, 4);
                run[4] = 1;
                was = now;
            }
        }
        return found;
    }

    private static boolean even(int[] run) {
        double m = (run[0] + run[1] + run[2] + run[3] + run[4]) / 7.0;
        if (m < 2 || run[0] == 0) return false;
        for (int i = 0; i < 5; ++i) if (Math.abs(run[i] - (i == 2 ? 3 * m : m)) > 0.4 * m) return false;
        return true;
    }

    private void add(List<Corner> found, double x, int y) {
        int[] run = new int[5];
        int up = y, down = y, at = (int) x;
        for (int k = 2; k >= 0; --k) while (up >= 0 && dark(at, up) == (k != 1)) { run[k]++; up--; }
        down++;
        for (int k = 2; k < 5; ++k) while (down < height && dark(at, down) == (k != 3)) { run[k]++; down++; }
        if (!even(run)) return;
        double centre = down - run[4] - run[3] - run[2] / 2.0, m = (run[0] + run[1] + run[2] + run[3] + run[4]) / 7.0;
        for (Corner c : found) if (Math.abs(c.x - x) < 2 * m && Math.abs(c.y - centre) < 2 * m) return;
        found.add(new Corner(x, centre, m));
    }

    private boolean[][] sample(Corner a, double dx, double dy, int n) {
        boolean[][] grid = new boolean[n][n];
        for (int r = 0; r < n; ++r) for (int c = 0; c < n; ++c) grid[r][c] = dark((int) (a.x + (c - 3) * dx), (int) (a.y + (r - 3) * dy));
        return grid;
    }

    private static String decode(boolean[][] grid, int n) {
        int version = (n - 17) / 4, format = 0;
        int[][] at = {{8, 0}, {8, 1}, {8, 2}, {8, 3}, {8, 4}, {8, 5}, {8, 7}, {8, 8}, {7, 8}, {5, 8}, {4, 8}, {3, 8}, {2, 8}, {1, 8}, {0, 8}};
        for (int[] p : at) format = format << 1 | (grid[p[0]][p[1]] ? 1 : 0);
        format ^= 0x5412;
        int mask = format >> 10 & 7, level = LEVEL[format >> 13 & 3];
        boolean[][] fixed = fixed(n, version);
        int total = 0;
        for (boolean[] row : fixed) for (boolean f : row) if (!f) total++;
        byte[] words = new byte[total / 8];
        int bit = 0;
        for (int right = n - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            boolean upward = (right + 1 & 2) == 0;
            for (int i = 0; i < n; ++i) for (int j = 0; j < 2; ++j) {
                int c = right - j, r = upward ? n - 1 - i : i;
                if (fixed[r][c] || bit >= words.length * 8) continue;
                if (grid[r][c] ^ masked(mask, r, c)) words[bit >> 3] |= (byte) (1 << 7 - (bit & 7));
                bit++;
            }
        }
        return text(data(words, ECC[level][version - 1], BLOCKS[level][version - 1]), version);
    }

    private static boolean masked(int mask, int r, int c) {
        return switch (mask) {
            case 0 -> (r + c) % 2 == 0;
            case 1 -> r % 2 == 0;
            case 2 -> c % 3 == 0;
            case 3 -> (r + c) % 3 == 0;
            case 4 -> (r / 2 + c / 3) % 2 == 0;
            case 5 -> r * c % 2 + r * c % 3 == 0;
            case 6 -> (r * c % 2 + r * c % 3) % 2 == 0;
            default -> ((r + c) % 2 + r * c % 3) % 2 == 0;
        };
    }

    // Everything that is not data: corners, timing lines, alignment squares, version.
    private static boolean[][] fixed(int n, int version) {
        boolean[][] f = new boolean[n][n];
        fill(f, 0, 0, 9, 9); fill(f, 0, n - 8, 9, 8); fill(f, n - 8, 0, 8, 9);
        fill(f, 6, 0, 1, n); fill(f, 0, 6, n, 1);
        if (version >= 7) { fill(f, 0, n - 11, 6, 3); fill(f, n - 11, 0, 3, 6); }
        if (version == 1) return f;
        int count = version / 7 + 2, step = (version * 4 + count * 2 + 1) / (count * 2 - 2) * 2;
        int[] line = new int[count];
        line[0] = 6;
        for (int i = count - 1, p = n - 7; i >= 1; --i, p -= step) line[i] = p;
        for (int r : line) for (int c : line)
            if (!(r == 6 && c == 6 || r == 6 && c == n - 7 || r == n - 7 && c == 6)) fill(f, r - 2, c - 2, 5, 5);
        return f;
    }

    private static void fill(boolean[][] f, int row, int column, int tall, int wide) {
        for (int r = row; r < row + tall; ++r) Arrays.fill(f[r], column, column + wide, true);
    }

    private static byte[] data(byte[] words, int ecc, int blocks) {
        int shorts = blocks - words.length % blocks, least = words.length / blocks - ecc, at = 0;
        byte[][] part = new byte[blocks][];
        for (int j = 0; j < blocks; ++j) part[j] = new byte[least + (j < shorts ? 0 : 1)];
        for (int i = 0; i <= least; ++i) for (byte[] p : part) if (i < p.length) p[i] = words[at++];
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : part) out.write(p, 0, p.length);
        return out.toByteArray();
    }

    private static String text(byte[] data, int version) {
        int[] at = {0};
        java.util.function.IntUnaryOperator bits = count -> {
            int v = 0;
            for (int i = 0; i < count; ++i, ++at[0]) v = v << 1 | data[at[0] >> 3] >> 7 - (at[0] & 7) & 1;
            return v;
        };
        StringBuilder out = new StringBuilder();
        while (data.length * 8 - at[0] >= 4) {
            int mode = bits.applyAsInt(4);
            if (mode == 0) break;
            if (mode == 4) {
                byte[] b = new byte[bits.applyAsInt(version < 10 ? 8 : 16)];
                for (int i = 0; i < b.length; ++i) b[i] = (byte) bits.applyAsInt(8);
                out.append(new String(b, StandardCharsets.UTF_8));
            } else if (mode == 2) {
                String set = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:";
                int left = bits.applyAsInt(version < 10 ? 9 : 11);
                for (; left >= 2; left -= 2) { int v = bits.applyAsInt(11); out.append(set.charAt(v / 45)).append(set.charAt(v % 45)); }
                if (left == 1) out.append(set.charAt(bits.applyAsInt(6)));
            } else if (mode == 1) {
                int left = bits.applyAsInt(version < 10 ? 10 : 12);
                for (; left >= 3; left -= 3) out.append(String.format("%03d", bits.applyAsInt(10)));
                if (left > 0) out.append(String.format("%0" + left + "d", bits.applyAsInt(left == 2 ? 7 : 4)));
            } else return null;
        }
        return out.isEmpty() ? null : out.toString();
    }
}
