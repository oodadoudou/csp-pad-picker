package io.github.oodadoudou.csppadpicker;
import android.util.Log;
import android.view.*;

/** Marks a window as shown on the pad's own screen only. Android has no public call for it. */
final class Apart {
    private Apart() {}
    static boolean set(View window) {
        try {
            Object root = View.class.getMethod("getViewRootImpl").invoke(window);
            SurfaceControl surface = (SurfaceControl) root.getClass().getMethod("getSurfaceControl").invoke(root);
            try (SurfaceControl.Transaction t = new SurfaceControl.Transaction()) {
                SurfaceControl.Transaction.class.getMethod("setSkipScreenshot", SurfaceControl.class, boolean.class).invoke(t, surface, true);
                t.apply();
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException notHere) { Log.i("CSPPadPicker", "windows stay in the shared picture: " + notHere); return false; }
    }
}
