package io.github.oodadoudou.csppadpicker;
import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.hardware.display.*;
import android.media.projection.*;
import android.os.*;
import android.util.Log;
import android.view.Surface;

/** Keeps the picture of the chosen app coming while the grey view is on. */
public class CaptureService extends Service {
    static CaptureService live;
    MediaProjection projection;
    VirtualDisplay display;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        NotificationManager notes = getSystemService(NotificationManager.class);
        notes.createNotificationChannel(new NotificationChannel("on", Look.say("灰度", "Greys"), NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, "on").setSmallIcon(R.drawable.grey).setContentTitle(Look.say("灰度", "Greys")).build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        projection = getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK, intent.getParcelableExtra("answer", Intent.class));
        projection.registerCallback(new MediaProjection.Callback() {
            @Override public void onStop() { stopSelf(); }
            @Override public void onCapturedContentResize(int w, int h) { Log.i("CSPPadPicker", "content " + w + "x" + h); }
            @Override public void onCapturedContentVisibilityChanged(boolean visible) { Log.i("CSPPadPicker", "content visible " + visible); if (CoverService.live != null) CoverService.live.contentVisible(visible); }
        }, new Handler(Looper.getMainLooper()));
        live = this;
        if (CoverService.live != null) CoverService.live.showGrey();
        return START_NOT_STICKY;
    }

    void sendTo(Surface surface, int width, int height, int dpi) {
        if (display == null) display = projection.createVirtualDisplay("grey", width, height, dpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, surface, null, null);
        else { display.resize(width, height, dpi); display.setSurface(surface); }
    }
    void pause() { if (display != null) display.setSurface(null); }

    @Override public void onDestroy() {
        live = null;
        if (display != null) display.release();
        if (projection != null) projection.stop();
        if (CoverService.live != null) CoverService.live.endGrey();
    }
}
