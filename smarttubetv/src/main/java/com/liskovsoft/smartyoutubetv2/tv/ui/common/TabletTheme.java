package com.liskovsoft.smartyoutubetv2.tv.ui.common;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.view.View;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.util.TabletUi;

/** Chrome and reading surfaces. Keep video controls on a dark scrim. */
public final class TabletTheme {
    public static int duration(View view, int millis) {
        if (Build.VERSION.SDK_INT >= 26 && !android.animation.ValueAnimator.areAnimatorsEnabled()) return 0;
        return view.getContext().getSharedPreferences("tablet_ui",0).getBoolean("reduceMotion",false) ? 0 : millis;
    }

    public static final int CLASSIC = 0, BLACK = 1, LIGHT = 2, SYSTEM = 3;
    private static final TabletTheme DARK = new TabletTheme(false,false);
    private static final TabletTheme OLED = new TabletTheme(false,true);
    private static final TabletTheme DAY = new TabletTheme(true,false);
    public final boolean light, black;
    public final int background, surface, rail, text, muted, accent, selected, focused, ripple, warning, purple;

    private TabletTheme(boolean light,boolean black) {
        this.light = light;
        this.black = black;
        background = light ? 0xfff7f7fa : black ? 0xff000000 : 0xff0c0c10;
        surface = light ? 0xffffffff : black ? 0xff101012 : 0xff19191e;
        rail = light ? 0xffebeaf0 : black ? 0xff000000 : 0xff151517;
        text = light ? 0xff1a1920 : 0xffffffff;
        muted = light ? 0xff575660 : 0xffb5b5c0;
        accent = light ? 0xffa02920 : 0xffff948a;
        selected = light ? 0xffffdcd7 : 0xff44282a;
        focused = light ? 0xffffc5be : 0xff683837;
        ripple = light ? 0x221a1920 : 0x33ffffff;
        warning = light ? 0xff804800 : 0xffffcc83;
        purple = light ? 0xff6336a0 : 0xffc7baff;
    }

    public static int mode(Context context) {
        return context.getSharedPreferences("tablet_ui",0).getInt("appearanceMode",CLASSIC);
    }

    public static TabletTheme of(Context context) {
        if (!TabletUi.enabled(context)) return DARK;
        int choice = mode(context);
        if (choice == SYSTEM) choice = (context.getResources().getConfiguration().uiMode &
                Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES ? BLACK : LIGHT;
        return choice == LIGHT ? DAY : choice == BLACK ? OLED : DARK;
    }

    /** The whole row is the touch and accessibility target, including the switch. */
    public void switchRow(View row, android.widget.Switch control) {
        styleSwitch(control);
        control.setClickable(false);
        control.setFocusable(false);
        control.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        androidx.core.view.ViewCompat.setScreenReaderFocusable(row,true);
        row.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View view,android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(view,info);
                info.setClassName(android.widget.Switch.class.getName());
                info.setCheckable(true);
                info.setChecked(control.isChecked());
            }
        });
    }

    public void styleSwitch(android.widget.Switch control) {
        int[][] states = {{android.R.attr.state_checked},{}};
        control.setThumbTintList(new android.content.res.ColorStateList(states,new int[]{accent,muted}));
        control.setTrackTintList(new android.content.res.ColorStateList(states,new int[]{
                light ? 0xfff0a8a0 : 0xff79443f,light ? 0xffc7c7cf : 0xff47474e}));
    }

    public void apply(Activity host) {
        if (light || black) host.getTheme().applyStyle(light ? R.style.TabletLight : R.style.TabletBlack,true);
        host.getWindow().setStatusBarColor(background);
        host.getWindow().setNavigationBarColor(background);
        if (light && Build.VERSION.SDK_INT >= 23) {
            View decor = host.getWindow().getDecorView();
            int flags = decor.getSystemUiVisibility() | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            decor.setSystemUiVisibility(flags);
        }
    }
}
