package io.github.oodadoudou.csppadpicker;
import android.content.SharedPreferences;
import android.os.*;
import android.util.Base64;
import android.util.Log;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import org.json.*;

/**
 * Reads and sets CSP's colour through its companion mode, the way a phone does.
 * The messages follow github.com/chocolatkey/clipremote (MIT).
 */
final class Link {
    /** Colours as 0xRRGGBB; index is 0 for main, 1 for sub, -1 for transparent. */
    record State(int main, int sub, int index) {}
    interface Listener {
        void linked(boolean on);
        void state(State state, boolean answer);  // answer: read right after a colour of ours was set
    }

    private static final String TAG = "CSPPadPicker", HOST = "companion.clip-studio.com";
    private static final byte[] CODE_KEY = {0x74, (byte) 0xB2, (byte) 0x92, 0x5B, 0x4A, 0x21, (byte) 0xDA};
    private static final byte[] LOGIN_KEY = {(byte) 0xB6, (byte) 0xD5, (byte) 0x92, (byte) 0xC4, (byte) 0xA7, (byte) 0x83, (byte) 0xE1};
    private static final byte[] AGAIN = "{{(([[reconnection request marker]]))}}\r\n".getBytes(StandardCharsets.US_ASCII);
    private static final double FULL = 4294967295.0;
    private static final int COMMAND = 1, DONE = 6, FAILED = 0x15, TIMEOUT = 3000;
    private static final long QUICK = 90, SLOW = 600, BEAT = 1000, RETRY = 2000, BUSY = 20_000;
    // CSP leaves out what has not changed; a state it cannot be in makes it send everything.
    private static final String STALE = "{\"IsManipulating\":false,\"HSVColorMainH\":0,\"HSVColorMainS\":0,\"HSVColorMainV\":0,\"CurrentColorIndex\":0,\"ColorSelectionModel\":\"HSV\"}";

    private final SharedPreferences store;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Object lock = new Object();
    private boolean running, refused;
    private Integer wanted;
    private String[] code;  // port, password, generation of a code just read
    private volatile long used;
    private Thread thread;

    private Socket socket;
    private InputStream in;
    private OutputStream out;
    private int serial;

    Link(SharedPreferences store, Listener listener) { this.store = store; this.listener = listener; }

    void start() {
        synchronized (lock) {
            if (running) return;
            running = true; refused = false; used = SystemClock.uptimeMillis();
            Thread before = thread;
            thread = new Thread(() -> {
                try { if (before != null) before.join(); } catch (InterruptedException stopped) { return; }
                run();
            }, "csp");
            thread.start();
        }
    }
    void stop() { synchronized (lock) { running = false; lock.notifyAll(); } }
    void touched() { used = SystemClock.uptimeMillis(); }
    void set(int rgb) { touched(); synchronized (lock) { wanted = rgb; lock.notifyAll(); } }

    /** True when the text was CSP's own code. */
    boolean offer(String text) {
        try {
            URI address = new URI(text);
            if (!HOST.equals(address.getHost()) || address.getQuery() == null) return false;
            for (String part : address.getQuery().split("&")) {
                if (!part.startsWith("s=")) continue;
                String[] piece = new String(mixed(bytes(part.substring(2)), CODE_KEY), StandardCharsets.UTF_8).split("\t");
                int port = piece.length == 4 ? Integer.parseInt(piece[1]) : 0;
                if (port < 1 || port > 65535) return false;
                synchronized (lock) { code = new String[] {piece[1], piece[2], piece[3]}; refused = false; lock.notifyAll(); }
                return true;
            }
        } catch (URISyntaxException | IllegalArgumentException other) { Log.i(TAG, "not CSP's code"); }
        return false;
    }

    private void run() {
        while (alive()) {
            try {
                if (open()) { tell(true); talk(); }
            } catch (IOException | JSONException lost) { Log.i(TAG, "CSP link: " + lost); }
            finally { close(); }
            if (alive()) tell(false);
            synchronized (lock) { if (running && code == null) pause(RETRY); }
        }
    }

    private boolean alive() { synchronized (lock) { return running && Thread.currentThread() == thread; } }
    private void pause(long time) { try { lock.wait(time); } catch (InterruptedException stopped) { running = false; } }
    private void tell(boolean on) { main.post(() -> listener.linked(on)); }

    private boolean open() throws IOException, JSONException {
        String[] fresh;
        synchronized (lock) { fresh = code; code = null; if (fresh == null && refused) return false; }
        int port = fresh != null ? Integer.parseInt(fresh[0]) : store.getInt("port", 0);
        String kind = fresh != null ? fresh[2] : store.getString("kind", ""), secret = store.getString("secret", "");
        if (port == 0) return false;
        if (fresh != null) {
            byte[] random = new byte[6];
            new SecureRandom().nextBytes(random);
            secret = Base64.encodeToString(random, Base64.NO_WRAP | Base64.NO_PADDING);
        }
        socket = new Socket();
        socket.connect(new InetSocketAddress(InetAddress.getByAddress(new byte[] {127, 0, 0, 1}), port), TIMEOUT);
        socket.setSoTimeout(TIMEOUT);
        socket.setTcpNoDelay(true);
        in = new BufferedInputStream(socket.getInputStream());
        out = socket.getOutputStream();
        serial = 0;
        byte[] now = fresh != null ? fresh[1].getBytes(StandardCharsets.UTF_8) : AGAIN;
        String answer = call("Authenticate", new JSONArray(List.of(kind, hex(mixed(now, LOGIN_KEY)), hex(mixed(secret.getBytes(StandardCharsets.UTF_8), LOGIN_KEY)))).toString());
        if (!answer.contains("\"AuthErrorReason\":\"Unknown\"")) {
            Log.i(TAG, "CSP refused the login");
            synchronized (lock) { refused = true; }
            return false;
        }
        if (fresh != null) store.edit().putInt("port", port).putString("kind", kind).putString("secret", secret).apply();
        return true;
    }

    private void talk() throws IOException, JSONException {
        long beaten = 0;
        JSONObject known = new JSONObject();
        while (alive()) {
            long now = SystemClock.uptimeMillis();
            boolean busy = now - used < BUSY;
            if (now - beaten > BEAT || beaten == 0) { call("TellHeartbeat", busy ? "{\"IdleTimerResetRequested\":true}" : ""); beaten = now; }
            Integer colour;
            synchronized (lock) { colour = wanted; wanted = null; }
            if (colour != null)
                call("SetCurrentColor", "{\"IsColorTransparent\":false,\"RGBColorR\":" + (colour >> 16 & 255) + ",\"RGBColorG\":" + (colour >> 8 & 255) + ",\"RGBColorB\":" + (colour & 255) + "}");
            String answer = call("SyncColorCircleUIState", STALE);
            if (!answer.isEmpty()) {
                JSONObject news = new JSONObject(answer);
                for (Iterator<String> k = news.keys(); k.hasNext(); ) { String key = k.next(); known.put(key, news.get(key)); }
            }
            synchronized (lock) {
                if (wanted != null) continue;
                if (known.has("HSVColorMainH") && known.has("HSVColorSubH")) {
                    State state = new State(colour(known, "Main"), colour(known, "Sub"), known.optBoolean("IsCurrentColorTransparent") ? -1 : known.optInt("CurrentColorIndex"));
                    main.post(() -> listener.state(state, colour != null));
                }
                if (running) pause(busy ? QUICK : SLOW);
            }
        }
    }

    private static int colour(JSONObject o, String which) {
        double h = o.optDouble("HSVColor" + which + "H") / FULL * 6, s = o.optDouble("HSVColor" + which + "S") / FULL, v = o.optDouble("HSVColor" + which + "V") / FULL;
        int part = (int) Math.floor(h) % 6;
        double f = h - Math.floor(h), p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
        double[] c = switch (part) {
            case 0 -> new double[] {v, t, p};
            case 1 -> new double[] {q, v, p};
            case 2 -> new double[] {p, v, t};
            case 3 -> new double[] {p, q, v};
            case 4 -> new double[] {t, p, v};
            default -> new double[] {v, p, q};
        };
        return (int) Math.round(c[0] * 255) << 16 | (int) Math.round(c[1] * 255) << 8 | (int) Math.round(c[2] * 255);
    }

    private String call(String command, String detail) throws IOException {
        int mine = serial++;
        send(COMMAND, command, mine, detail);
        while (true) {
            ByteArrayOutputStream raw = new ByteArrayOutputStream();
            for (int b; (b = in.read()) != 0; ) { if (b < 0) throw new EOFException("closed by CSP"); raw.write(b); }
            String[] part = raw.toString(StandardCharsets.UTF_8).split("\u001e\\$", 4);
            if (part.length != 4 || part[3].length() < 8) throw new IOException("unexpected message");
            int type = part[0].charAt(0), number = Integer.parseInt(part[2].substring(7));
            if (type == COMMAND) { send(DONE, part[1].substring(8), number, ""); continue; }  // CSP asks something itself
            if (number == mine) return part[3].substring(7, part[3].length() - 1);
        }
    }

    private void send(int type, String command, int number, String detail) throws IOException {
        out.write(((char) type + "$tcp_remote_command_protocol_version=1.0\u001e$command=" + command + "\u001e$serial=" + number + "\u001e$detail=" + detail + "\u001e\0").getBytes(StandardCharsets.UTF_8));
    }

    private void close() {
        if (socket == null) return;
        try { socket.close(); } catch (IOException gone) { Log.i(TAG, "closing: " + gone); }
        socket = null;
    }

    private static byte[] mixed(byte[] data, byte[] key) {
        byte[] r = new byte[data.length];
        for (int i = 0; i < r.length; ++i) r[i] = (byte) (data[i] ^ key[i % key.length]);
        return r;
    }
    private static String hex(byte[] data) {
        StringBuilder s = new StringBuilder();
        for (byte b : data) s.append(String.format("%02x", b & 255));
        return s.toString();
    }
    private static byte[] bytes(String hex) {
        byte[] r = new byte[hex.length() / 2];
        for (int i = 0; i < r.length; ++i) r[i] = (byte) Integer.parseInt(hex.substring(2 * i, 2 * i + 2), 16);
        return r;
    }
}
