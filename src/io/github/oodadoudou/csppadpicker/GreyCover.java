package io.github.oodadoudou.csppadpicker;
import android.graphics.*;
import android.util.Log;
import android.view.*;
import android.widget.FrameLayout;
import java.util.*;
import java.util.function.*;

/**
 * The grey picture that lies on the canvas and lets the pen through. The system hands out the app's picture with
 * Night Light already in it, so the picture is first compared with a plain screenshot and set right.
 */
final class GreyCover {
    // sRGB to light, the luminance, and back: the same sums as on the Mac.
    private static final String GREY = """
        uniform shader content;
        uniform float3 undo;
        half4 main(float2 p) {
            float3 c = min(float3(content.eval(p).rgb) * undo, float3(1));
            float3 l = mix(c / 12.92, pow((c + 0.055) / 1.055, float3(2.4)), step(float3(0.04045), c));
            float y = dot(l, float3(0.2126, 0.7152, 0.0722));
            float g = y <= 0.0031308 ? y * 12.92 : 1.055 * pow(y, 1.0 / 2.4) - 0.055;
            return half4(half3(half(g)), 1);
        }""";
    private static final int SETTLE = 350, WATCH = 300, ATTEMPTS = 8, STEP = 12, NEAR = 10;
    private static final float HIDDEN = 0.004f;  // drawn but not seen

    private final CoverService service;
    private final WindowManager windows;
    private final Consumer<Boolean> done;  // false when the shared picture is not CSP's alone
    private final Rect all;
    private Rect canvas;
    private FrameLayout cover;
    private TextureView picture;
    private int attempts;
    private Surface surface;
    private boolean settled, begun, away, watching;
    private static CaptureService trusted;  // this sharing was found to be right before
    private boolean apart;  // our own windows are kept out of the shared picture
    private float[] undo = {1, 1, 1};
    private long frames, since;
    private double late, worst;

    GreyCover(CoverService service, WindowManager windows, FrameLayout cover, Rect canvas, Consumer<Boolean> done) {
        this.cover = cover; this.service = service; this.windows = windows; this.canvas = canvas; this.done = done;
        all = windows.getMaximumWindowMetrics().getBounds();
    }

    void open() {
        picture = new TextureView(service);
        picture.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            public void onSurfaceTextureAvailable(SurfaceTexture t, int w, int h) {
                t.setDefaultBufferSize(all.width(), all.height());
                surface = new Surface(t);
                apart = service.hideFromCapture();
                if (CaptureService.live != null) share();
                picture.postDelayed(GreyCover.this::begin, SETTLE);  // in case no picture comes
            }
            public void onSurfaceTextureSizeChanged(SurfaceTexture t, int w, int h) {}
            public boolean onSurfaceTextureDestroyed(SurfaceTexture t) { if (CaptureService.live != null) CaptureService.live.pause(); surface.release(); surface = null; return true; }
            public void onSurfaceTextureUpdated(SurfaceTexture t) { begin(); watch(); count(t); }
        });
        cover.addView(picture, place());
        cover.setAlpha(HIDDEN);
        shade();
        windows.updateViewLayout(cover, window());
        cover.setVisibility(View.VISIBLE);
    }

    void move(Rect to) { canvas = to; picture.setLayoutParams(place()); windows.updateViewLayout(cover, window()); }
    // Clear instead of gone: a window that goes away loses its mark from Apart.
    void visible(boolean on) {
        if (away == !on) return;
        away = !on;
        hide();
        if (CaptureService.live == null || surface == null) return;
        if (!on) { CaptureService.live.pause(); return; }
        share();
        picture.postDelayed(this::begin, SETTLE);
    }
    // Until a new picture has proved right.
    private void hide() { settled = begun = false; attempts = 0; cover.setAlpha(away ? 0 : HIDDEN); }

    // Android shares black instead of a password or a protected page. Black must never lie on the screen.
    private void watch() {
        if (watching) return;
        watching = true;
        picture.postDelayed(() -> {
            watching = false;
            if (cover != null && settled && dark()) { Log.i("CSPPadPicker", "black picture, cover hidden"); hide(); }
        }, WATCH);
    }
    private void share() { CaptureService.live.sendTo(surface, all.width(), all.height(), service.getResources().getDisplayMetrics().densityDpi); }
    void close() { cover.setVisibility(View.GONE); cover.removeAllViews(); cover = null; }

    private FrameLayout.LayoutParams place() {
        FrameLayout.LayoutParams whole = new FrameLayout.LayoutParams(all.width(), all.height());
        whole.leftMargin = -canvas.left; whole.topMargin = -canvas.top;
        return whole;
    }
    private WindowManager.LayoutParams window() {
        WindowManager.LayoutParams at = service.params(canvas.width(), canvas.height(), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        at.x = canvas.left; at.y = canvas.top;
        return at;
    }
    private void shade() {
        RuntimeShader grey = new RuntimeShader(GREY);
        grey.setFloatUniform("undo", undo);
        picture.setRenderEffect(RenderEffect.createRuntimeShaderEffect(grey, "content"));
    }

    // With the first picture: shown at once if the correction is known, and compared in any case.
    private void begin() {
        if (begun || away || cover == null) return;
        begun = true;
        float[] saved = service.savedUndo();
        if (saved != null && (apart || trusted != null && trusted == CaptureService.live) && !dark()) { undo = saved; reveal(); }
        check();
    }
    private void reveal() { shade(); settled = true; cover.setAlpha(away ? 0 : 1); }
    private boolean dark() {
        Bitmap small = picture.getBitmap(16, 10);
        if (small == null) return true;
        for (int y = 0; y < 10; ++y) for (int x = 0; x < 16; ++x) if ((small.getPixel(x, y) & 0xffffff) != 0) return false;
        return true;
    }

    /** Compares the shared picture with a screenshot; shows the cover once they agree. */
    void check() {
        if (cover == null || away) return;
        service.screenshot(plain -> {
            if (cover == null || away) return;
            Bitmap shared = plain == null ? null : picture.getBitmap(plain.getWidth(), plain.getHeight());
            Boolean good = shared == null ? null : compare(plain, shared);
            if (good == null) {
                if (++attempts < ATTEMPTS) picture.postDelayed(this::check, SETTLE);
                else if (apart || trusted != null && trusted == CaptureService.live) begun = settled;  // protected or not there yet: the next picture tries again
                else if (!settled) done.accept(false);
                return;
            }
            attempts = 0;
            if (good) { trusted = CaptureService.live; service.saveUndo(undo); reveal(); }
            done.accept(good);
        });
    }

    // Only CSP's palettes are compared: the canvas may lie under the cover, and our own windows are not in CSP's picture.
    private Boolean compare(Bitmap plain, Bitmap shared) {
        int w = plain.getWidth(), h = plain.getHeight();
        int[] a = new int[w * h], b = new int[w * h];
        plain.getPixels(a, 0, w, 0, 0, w, h);
        shared.getPixels(b, 0, w, 0, 0, w, h);
        List<Rect> own = service.ownWindows();
        float[] fit = new float[3];
        IntPredicate palette = i -> !canvas.contains(i % w, i / w) && i / w > h / 20 && own.stream().noneMatch(r -> r.contains(i % w, i / w));
        for (int k = 0; k < 3; ++k) {
            List<Float> part = new ArrayList<>();
            for (int y = 0; y < h; y += STEP) for (int x = 0; x < w; x += STEP) {
                int i = y * w + x, p = a[i] >> 16 - 8 * k & 255, q = b[i] >> 16 - 8 * k & 255;
                if (p > 60 && palette.test(i)) part.add((float) q / p);
            }
            if (part.size() < 50) return null;
            Collections.sort(part);
            float middle = part.get(part.size() / 2);
            if (middle < 0.05f) return null;  // no picture yet
            fit[k] = 1 / middle;
        }
        int same = 0, count = 0, ours = 0, oursCount = 0;
        for (int y = 0; y < h; y += STEP) for (int x = 0; x < w; x += STEP) {
            int i = y * w + x;
            if (!palette.test(i)) continue;
            count++;
            if (near(a[i], b[i], fit)) same++;
        }
        for (Rect r : own) for (int y = r.top + 6; y < r.bottom - 6; y += 5) for (int x = r.left + 6; x < r.right - 6; x += 5) {
            if (x < 0 || y < 0 || x >= w || y >= h) continue;
            oursCount++;
            if (near(a[y * w + x], b[y * w + x], fit)) ours++;
        }
        Log.i("CSPPadPicker", String.format("undo %.3f %.3f %.3f, same %d of %d, own windows %d of %d", fit[0], fit[1], fit[2], same, count, ours, oursCount));
        if (!apart && oursCount == 0) return null;
        if (!apart && ours > oursCount * 8 / 10) return false;  // our own windows are in it: the whole screen is shared
        if (same < count * 6 / 10) return null;
        undo = fit;
        return true;
    }

    private static boolean near(int plain, int shared, float[] fit) {
        for (int k = 0; k < 3; ++k) if (Math.abs((plain >> 16 - 8 * k & 255) - Math.min(255, (shared >> 16 - 8 * k & 255) * fit[k])) > NEAR) return false;
        return true;
    }

    // How late the picture is, once a second.
    private void count(SurfaceTexture t) {
        if (t.getTimestamp() == 0) return;
        double ms = (System.nanoTime() - t.getTimestamp()) / 1e6;
        if (ms > 5000) return;
        late += ms; worst = Math.max(worst, ms); frames++;
        long now = System.nanoTime();
        if (now - since < 1_000_000_000L) return;
        Log.i("CSPPadPicker", String.format("%d frames, %.1f ms late, worst %.1f", frames, late / frames, worst));
        since = now; frames = 0; late = worst = 0;
    }
}
