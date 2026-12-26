package io.github.oodadoudou.csppadpicker;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.View;
import android.widget.ImageView;

/** CSP's own greys, sizes and words. */
final class Look {
    private Look() {}
    static final int PANEL = 0xff404040, TITLE = 0xff333333, WELL = 0xff343434, EDGE = 0xff707070, TEXT = 0xffe4e4e4, LIT = 0xff606b83, PRESSED = 0xff555555;
    static final float RADIUS = 3;

    static float dp(double v) { return (float) (v * Resources.getSystem().getDisplayMetrics().density); }
    static int px(double v) { return Math.round(dp(v)); }

    private static boolean chinese;

    /** The language chosen for this app in the system settings, else Chinese wherever the pad knows Chinese. */
    static void readLanguage(Context c) {
        var all = c.getSystemService(android.app.LocaleManager.class).getApplicationLocales();
        if (all.isEmpty()) all = Resources.getSystem().getConfiguration().getLocales();
        chinese = false;
        for (int i = 0; i < all.size(); ++i) chinese |= all.get(i).getLanguage().equals("zh");
    }
    static boolean chinese() { return chinese; }
    static String say(String zh, String en) { return chinese() ? zh : en; }

    /** A picture without words; its name shows on hover and on a long press. */
    static ImageView icon(Context c, int picture, String name, Runnable tap) {
        ImageView v = new ImageView(c);
        v.setScaleType(ImageView.ScaleType.CENTER);
        v.setOnClickListener(x -> tap.run());
        show(v, picture, name);
        lit(v, false);
        return v;
    }
    static void show(ImageView v, int picture, String name) {
        v.setImageResource(picture);
        v.setImageTintList(android.content.res.ColorStateList.valueOf(TEXT));
        v.setTooltipText(name);
        v.setContentDescription(name);
    }
    static void lit(View v, boolean on) {
        StateListDrawable back = new StateListDrawable();
        back.addState(new int[] {android.R.attr.state_pressed}, plate(on ? LIT : PRESSED));
        back.addState(new int[] {}, plate(on ? LIT : Color.TRANSPARENT));
        v.setBackground(back);
    }
    /** Rings the colour in use. */
    static void mark(Canvas c, Paint paint, float x, float y, Colour.Rgb inside) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(inside.pack());
        c.drawCircle(x, y, dp(8), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(4));
        paint.setColor(0x99000000);
        c.drawCircle(x, y, dp(8), paint);
        paint.setStrokeWidth(dp(2));
        paint.setColor(Color.WHITE);
        c.drawCircle(x, y, dp(8), paint);
    }
    private static Drawable plate(int colour) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(colour);
        d.setCornerRadius(dp(RADIUS));
        return new InsetDrawable(d, px(4));
    }
}
