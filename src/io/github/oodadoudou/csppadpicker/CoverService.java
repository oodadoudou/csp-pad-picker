package io.github.oodadoudou.csppadpicker;
import static io.github.oodadoudou.csppadpicker.Look.*;
import android.accessibilityservice.AccessibilityService;
import android.annotation.SuppressLint;
import android.app.KeyguardManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.util.Log;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;

/** The windows above CSP: two small buttons or the picker, and the grey cover. */
public class CoverService extends AccessibilityService {
    static CoverService live;
    static Runnable onSwitch;  // the open app page follows the switch in the system settings
    private static final String CSP = "jp.co.celsys.clipstudiopaint", TAG = "CSPPadPicker";
    private static final int LOOK = 1000, NOT_FOCUSABLE = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, OUTSIDE = WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;

    private WindowManager windows;
    private SharedPreferences store;
    private Handler main;
    private Link link;
    private LinearLayout bar;
    private ImageView barGrey;
    private PickerView picker;
    private View shown;  // the bar or the picker
    private FrameLayout sheet;  // holds the grey picture, below the other windows
    private GreyCover grey;
    private AreaView area;
    private boolean inFront = true, looking;
    private final ContentObserver night = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override public void onChange(boolean self) { for (int wait : new int[] {500, 4000, 9000}) main.postDelayed(() -> { if (grey != null) grey.check(); }, wait); }
    };

    private final BroadcastReceiver lock = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { arrange(); }
    };

    @Override protected void onServiceConnected() {
        live = this;
        readLanguage(this);
        main = new Handler(Looper.getMainLooper());
        windows = getSystemService(WindowManager.class);
        store = getSharedPreferences("settings", MODE_PRIVATE);
        link = new Link(store, new Link.Listener() {
            public void linked(boolean on) { if (picker.isLinked() != on) picker.setLinked(on); if (!on) lookForCode(); }
            public void state(Link.State s, boolean answer) { picker.state(s, answer); }
        });
        bar = new LinearLayout(this);
        bar.setBackgroundColor(PANEL);
        bar.addView(icon(this, R.drawable.picker, say("取色器", "Picker"), () -> usePicker(true)), px(PickerView.BUTTON), px(PickerView.BUTTON));
        barGrey = icon(this, R.drawable.grey, say("灰度", "Greys"), this::toggleGrey);
        bar.addView(barGrey, px(PickerView.BUTTON), px(PickerView.BUTTON));
        picker = new PickerView(this, link, store, () -> usePicker(false), this::toggleGrey, this::toggleArea, this::pickerResized);
        movable(bar, bar);
        movable(picker.title, picker);
        picker.setOnTouchListener((v, e) -> { link.touched(); return e.getActionMasked() != MotionEvent.ACTION_OUTSIDE; });
        getContentResolver().registerContentObserver(Settings.Secure.getUriFor("night_display_activated"), false, night);
        IntentFilter locking = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        locking.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(lock, locking, RECEIVER_NOT_EXPORTED);
        sheet = new FrameLayout(this);
        sheet.setVisibility(View.GONE);
        windows.addView(sheet, params(1, 1, NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE));
        arrange();
        if (onSwitch != null) onSwitch.run();
    }

    // ---- windows

    WindowManager.LayoutParams params(int w, int h, int flags) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        p.setFitInsetsTypes(0);
        return p;
    }

    private Rect screen() { return windows.getMaximumWindowMetrics().getBounds(); }

    // Puts the wanted window up, always above the cover.
    private void arrange() {
        boolean locked = getSystemService(KeyguardManager.class).isKeyguardLocked() || !getSystemService(PowerManager.class).isInteractive();
        View next = !inFront || locked ? null : store.getBoolean("picker", false) ? picker : bar;
        if (shown != null) windows.removeViewImmediate(shown);
        shown = next;
        if (next == picker) link.start(); else link.stop();
        if (next == null) return;
        WindowManager.LayoutParams at = params(-2, -2, NOT_FOCUSABLE | OUTSIDE);
        place(next, at);
        windows.addView(next, at);
        if (grey != null) setApart(next);
        if (next == picker) lookForCode();
    }

    // The place is kept as the top right corner, so the window grows to the left, away from the palettes.
    private void place(View window, WindowManager.LayoutParams at) {
        window.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        Rect canvas = canvas();
        at.x = store.getInt("right", canvas.right - px(16)) - window.getMeasuredWidth();
        at.y = store.getInt("top", canvas.top + px(16));
        keepInside(at, window.getMeasuredWidth(), window.getMeasuredHeight());
    }

    private void pickerResized() {
        if (shown != picker) return;
        WindowManager.LayoutParams at = (WindowManager.LayoutParams) picker.getLayoutParams();
        place(picker, at);
        windows.updateViewLayout(picker, at);
    }

    private void keepInside(WindowManager.LayoutParams at, int w, int h) {
        Rect all = screen();
        at.x = Math.max(0, Math.min(at.x, all.width() - w));
        at.y = Math.max(0, Math.min(at.y, all.height() - h));
    }

    // Drags the window by this view; its buttons still get their taps.
    @SuppressLint("ClickableViewAccessibility")
    private void movable(View handle, View window) {
        View.OnTouchListener drag = new View.OnTouchListener() {
            private float x, y;
            @Override public boolean onTouch(View v, MotionEvent e) {
                WindowManager.LayoutParams at = (WindowManager.LayoutParams) window.getLayoutParams();
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN -> { x = at.x - e.getRawX(); y = at.y - e.getRawY(); }
                    case MotionEvent.ACTION_MOVE -> {
                        at.x = Math.round(x + e.getRawX()); at.y = Math.round(y + e.getRawY());
                        keepInside(at, window.getWidth(), window.getHeight());
                        windows.updateViewLayout(window, at);
                    }
                    case MotionEvent.ACTION_UP -> store.edit().putInt("right", at.x + window.getWidth()).putInt("top", at.y).apply();
                    default -> { return e.getActionMasked() != MotionEvent.ACTION_OUTSIDE; }
                }
                return true;
            }
        };
        handle.setOnTouchListener(drag);
        if (handle == bar) for (int i = 0; i < bar.getChildCount(); ++i) dragButton(bar.getChildAt(i), drag);
    }

    // The small buttons are all handle: beyond 10 dp a press becomes a drag.
    @SuppressLint("ClickableViewAccessibility")
    private void dragButton(View button, View.OnTouchListener drag) {
        button.setOnTouchListener(new View.OnTouchListener() {
            private float x, y;
            private boolean moving;
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { x = e.getRawX(); y = e.getRawY(); moving = false; drag.onTouch(v, e); return false; }
                if (!moving && e.getActionMasked() == MotionEvent.ACTION_MOVE && Math.hypot(e.getRawX() - x, e.getRawY() - y) > dp(10)) {
                    moving = true;
                    MotionEvent stop = MotionEvent.obtain(e);
                    stop.setAction(MotionEvent.ACTION_CANCEL);
                    v.onTouchEvent(stop);
                    stop.recycle();
                }
                return moving && drag.onTouch(v, e);
            }
        });
    }

    List<Rect> ownWindows() {
        List<Rect> all = new ArrayList<>();
        if (shown != null && shown.isAttachedToWindow()) {
            int[] at = new int[2];
            shown.getLocationOnScreen(at);
            all.add(new Rect(at[0], at[1], at[0] + shown.getWidth(), at[1] + shown.getHeight()));
        }
        return all;
    }

    // ---- picker

    private void usePicker(boolean on) { store.edit().putBoolean("picker", on).apply(); arrange(); }

    // While the picker waits for CSP it looks for the code CSP shows after its phone button is tapped.
    private void lookForCode() {
        if (looking || shown != picker || picker.isLinked()) return;
        looking = true;
        main.postDelayed(() -> screenshot(image -> {
            if (image == null || shown != picker || picker.isLinked()) { looking = false; lookForCode(); return; }
            int w = image.getWidth(), h = image.getHeight();
            int[] pixels = new int[w * h];
            image.getPixels(pixels, 0, w, 0, 0, w, h);
            new Thread(() -> {
                String text = Qr.read(pixels, w, h);
                boolean taken = text != null && link.offer(text);
                main.postDelayed(() -> { looking = false; lookForCode(); }, taken ? 3 * LOOK : 0);
            }, "code").start();
        }), LOOK);
    }

    void screenshot(Consumer<Bitmap> then) {
        takeScreenshot(Display.DEFAULT_DISPLAY, getMainExecutor(), new TakeScreenshotCallback() {
            public void onSuccess(ScreenshotResult r) {
                Bitmap hard = Bitmap.wrapHardwareBuffer(r.getHardwareBuffer(), r.getColorSpace());
                Bitmap soft = hard == null ? null : hard.copy(Bitmap.Config.ARGB_8888, false);
                r.getHardwareBuffer().close();
                then.accept(soft);
            }
            public void onFailure(int error) { Log.i(TAG, "screenshot failed: " + error); then.accept(null); }
        });
    }

    // ---- grey

    // Where the canvas is: set by hand, or the usual place between the palettes.
    private Rect canvas() {
        Rect all = screen();
        Rect saved = Rect.unflattenFromString(store.getString("canvas " + all.width(), ""));
        return saved != null ? saved : new Rect(all.width() * 230 / 1400, all.height() * 86 / 875, all.width() * 1186 / 1400, all.height());
    }

    private void toggleGrey() {
        if (grey != null) endGrey();
        else if (CaptureService.live != null) showGrey();
        else startActivity(new Intent(this, AskActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
    }

    void showGrey() {
        if (grey != null || CaptureService.live == null) return;
        grey = new GreyCover(this, windows, sheet, canvas(), good -> {
            if (good) return;
            stopService(new Intent(this, CaptureService.class));
            endGrey();
            Toast.makeText(this, say("请选“单个应用”，再选 CLIP STUDIO PAINT", "Choose “A single app”, then CLIP STUDIO PAINT"), Toast.LENGTH_LONG).show();
        });
        greyIs(true);
        grey.open();
    }

    /** Whole-screen sharing would show the cover inside itself, so our windows are left out of what is shared. */
    boolean hideFromCapture() {
        boolean all = Apart.set(sheet);
        if (shown != null) all &= Apart.set(shown);
        return all;
    }

    // A new window has its surface only after it was laid out.
    private void setApart(View window) { window.post(() -> { if (window.isAttachedToWindow()) Apart.set(window); }); }

    // Night Light changes the shared picture, so its correction is kept once for on and once for off.
    private String undoKey() { return "undo " + Settings.Secure.getInt(getContentResolver(), "night_display_activated", 0); }
    float[] savedUndo() {
        String[] part = store.getString(undoKey(), "").split(" ");
        return part.length != 3 ? null : new float[] {Float.parseFloat(part[0]), Float.parseFloat(part[1]), Float.parseFloat(part[2])};
    }
    void saveUndo(float[] undo) { store.edit().putString(undoKey(), undo[0] + " " + undo[1] + " " + undo[2]).apply(); }

    private void greyIs(boolean on) { picker.setGrey(on); lit(barGrey, on); }
    void contentVisible(boolean on) { if (grey != null) grey.visible(on); }
    void endGrey() {
        if (area != null) toggleArea();
        if (grey != null) { grey.close(); grey = null; }
        greyIs(false);
    }

    private void toggleArea() {
        if (area != null) { windows.removeView(area); area = null; return; }
        Rect all = screen();
        area = new AreaView(this, canvas(), to -> {
            store.edit().putString("canvas " + all.width(), to.flattenToString()).apply();
            if (grey != null) grey.move(to);
        }, this::toggleArea);
        windows.addView(area, params(all.width(), all.height(), NOT_FOCUSABLE));
        setApart(area);
        arrange();
    }

    // ---- which app is in front

    // Only an app's own page counts; keyboards, floating pictures and the lock screen come and go above CSP.
    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        CharSequence from = event.getPackageName(), page = event.getClassName();
        if (from == null || page == null || page.toString().equals(AskActivity.class.getName()) || getSystemService(KeyguardManager.class).isKeyguardLocked()) return;
        boolean now = from.toString().startsWith(CSP);
        if (!now && !isPage(from.toString(), page.toString())) return;
        if (now == inFront) return;
        Log.i(TAG, "in front: " + from);
        inFront = now;
        if (!now && area != null) toggleArea();
        if (grey != null) grey.visible(now);
        arrange();
    }
    private boolean isPage(String from, String page) {
        try { return getPackageManager().getActivityInfo(new ComponentName(from, page), 0) != null; }
        catch (PackageManager.NameNotFoundException aSmallWindow) { return false; }
    }
    @Override public void onInterrupt() {}

    @Override public boolean onUnbind(Intent intent) {
        endGrey();
        if (shown != null) windows.removeView(shown);
        shown = null;
        windows.removeView(sheet);
        link.stop();
        getContentResolver().unregisterContentObserver(night);
        unregisterReceiver(lock);
        live = null;
        stopService(new Intent(this, CaptureService.class));
        if (onSwitch != null) onSwitch.run();
        return false;
    }
}
