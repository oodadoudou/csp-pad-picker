package io.github.oodadoudou.csppadpicker;
import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;

/** Android asks which app may be seen; the answer goes to CaptureService. */
public class AskActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0);
        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0);
        if (state == null) startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(), 1);
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (result == RESULT_OK && data != null) startForegroundService(new Intent(this, CaptureService.class).putExtra("answer", data));
        finish();
    }
}
