package io.github.oodadoudou.csppadpicker;
import static io.github.oodadoudou.csppadpicker.Look.*;
import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;

/** The switch, the connection and the way into CSP. */
public class SetupActivity extends Activity {
    private static final int WIDE = 420, LINE = 64, SPACE = 24;
    private SwitchView on;
    private TextView link;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        readLanguage(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setGravity(Gravity.CENTER_HORIZONTAL);

        ImageView sign = new ImageView(this);
        sign.setImageResource(R.drawable.sign);
        list.addView(sign, px(112), px(112));
        TextView name = text(say("CSP 取色器", "CSP Picker"), 24);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, px(12), 0, px(SPACE));
        list.addView(name, -1, -2);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(plate(PANEL));
        on = new SwitchView(this);
        box.addView(line(R.drawable.picker, say("浮窗", "Floating window"), on, () -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
        View rule = new View(this);
        rule.setBackgroundColor(0xff555555);
        LinearLayout.LayoutParams thin = new LinearLayout.LayoutParams(-1, Math.max(1, px(0.5)));
        thin.setMargins(px(60), 0, px(20), 0);
        box.addView(rule, thin);
        link = text("", 16);
        link.setTextColor(0xffa8a8a8);
        box.addView(line(R.drawable.link, "CSP", link, null));
        list.addView(box, -1, -2);

        Button open = new Button(this, null, 0);
        open.setText(say("打开 CSP", "Open CSP"));
        open.setAllCaps(false);
        open.setTextColor(TEXT);
        open.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        open.setGravity(Gravity.CENTER);
        StateListDrawable back = new StateListDrawable();
        back.addState(new int[] {android.R.attr.state_pressed}, plate(0xff525c72));
        back.addState(new int[] {}, plate(LIT));
        open.setBackground(back);
        open.setOnClickListener(v -> openCsp());
        LinearLayout.LayoutParams under = new LinearLayout.LayoutParams(-1, px(52));
        under.topMargin = px(SPACE);
        list.addView(open, under);

        FrameLayout page = new FrameLayout(this);
        page.setBackgroundColor(0xff2b2b2b);
        page.setPadding(px(20), px(20), px(20), px(20));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        FrameLayout middle = new FrameLayout(this);
        int wide = Math.min(px(WIDE), getWindowManager().getCurrentWindowMetrics().getBounds().width() - px(40));
        middle.addView(list, new FrameLayout.LayoutParams(wide, -2, Gravity.CENTER));
        scroll.addView(middle);
        page.addView(scroll, -1, -1);
        setContentView(page);
    }

    @Override protected void onResume() {
        super.onResume();
        CoverService.onSwitch = () -> on.set(CoverService.live != null);
        CoverService.onSwitch.run();
        link.setText(getSharedPreferences("settings", MODE_PRIVATE).contains("port") ? say("已连接", "Connected") : say("未连接", "Not connected"));
    }

    @Override protected void onPause() { super.onPause(); CoverService.onSwitch = null; }

    private View line(int picture, String words, View end, Runnable tap) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(20), 0, px(20), 0);
        row.setMinimumHeight(px(LINE));
        ImageView icon = new ImageView(this);
        icon.setImageResource(picture);
        icon.setImageTintList(android.content.res.ColorStateList.valueOf(TEXT));
        row.addView(icon, px(24), px(24));
        TextView label = text(words, 17);
        label.setPadding(px(16), 0, px(16), 0);
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(end, -2, -2);
        if (tap != null) {
            StateListDrawable back = new StateListDrawable();
            back.addState(new int[] {android.R.attr.state_pressed}, plate(PRESSED));
            row.setBackground(back);
            row.setOnClickListener(v -> tap.run());
        }
        return row;
    }

    private TextView text(String words, int size) {
        TextView t = new TextView(this);
        t.setText(words);
        t.setTextColor(TEXT);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        return t;
    }
    private static Drawable plate(int colour) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(colour);
        d.setCornerRadius(dp(8));
        return d;
    }

    private void openCsp() {
        for (ApplicationInfo app : getPackageManager().getInstalledApplications(0)) {
            Intent open = app.packageName.startsWith("jp.co.celsys.clipstudiopaint") ? getPackageManager().getLaunchIntentForPackage(app.packageName) : null;
            if (open != null) { startActivity(open); return; }
        }
        Toast.makeText(this, say("没有找到 CLIP STUDIO PAINT", "CLIP STUDIO PAINT was not found"), Toast.LENGTH_LONG).show();
    }

    /** Shows whether the service runs; Android only lets the system settings change it. */
    private static final class SwitchView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean on;
        SwitchView(Context c) { super(c); }
        void set(boolean now) { on = now; setContentDescription(now ? say("已开", "On") : say("未开", "Off")); invalidate(); }
        @Override protected void onMeasure(int w, int h) { setMeasuredDimension(px(46), px(26)); }
        @Override protected void onDraw(Canvas c) {
            float h = getHeight(), r = h / 2;
            paint.setColor(on ? LIT : 0xff5a5a5a);
            c.drawRoundRect(0, 0, getWidth(), h, r, r, paint);
            paint.setColor(on ? 0xffededed : 0xffb0b0b0);
            c.drawCircle(on ? getWidth() - r : r, r, r - dp(3), paint);
        }
    }
}
