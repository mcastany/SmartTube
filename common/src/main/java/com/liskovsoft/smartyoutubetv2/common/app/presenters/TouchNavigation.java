package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.app.Activity;
import android.os.Build;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager.LayoutParams;

/** Keep Android's navigation area outside the app, including in landscape playback. */
public final class TouchNavigation {
    private TouchNavigation() {}

    // Fit the keyboard and Android buttons normally. Only reclaim a top-only camera inset.
    @android.annotation.TargetApi(28)
    private static WindowInsets withoutTopCutout(WindowInsets insets) {
        android.view.DisplayCutout cutout = insets.getDisplayCutout();
        if (cutout == null || cutout.getSafeInsetTop() == 0 || cutout.getSafeInsetLeft() != 0
                || cutout.getSafeInsetRight() != 0 || cutout.getSafeInsetBottom() != 0) return insets;
        if (Build.VERSION.SDK_INT < 30) {
            return insets.consumeDisplayCutout().replaceSystemWindowInsets(insets.getSystemWindowInsetLeft(),
                    0,insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
        }
        return new WindowInsets.Builder(insets)
                .setDisplayCutout(null)
                .setInsets(WindowInsets.Type.displayCutout(),android.graphics.Insets.NONE)
                .setInsetsIgnoringVisibility(WindowInsets.Type.displayCutout(),android.graphics.Insets.NONE)
                .build();
    }

    public static void apply(Activity activity, boolean fullscreen) {
        Window window = activity.getWindow();
        window.clearFlags(LayoutParams.FLAG_TRANSLUCENT_NAVIGATION | LayoutParams.FLAG_LAYOUT_IN_OVERSCAN);
        if (fullscreen) {
            window.addFlags(LayoutParams.FLAG_FULLSCREEN);
            if (Build.VERSION.SDK_INT >= 28) {
                LayoutParams params = window.getAttributes();
                if (params.layoutInDisplayCutoutMode != LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES) {
                    params.layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                    window.setAttributes(params);
                }
                android.view.View decor = window.getDecorView();
                decor.setOnApplyWindowInsetsListener((view,insets) ->
                        view.onApplyWindowInsets(withoutTopCutout(insets)));
                decor.requestApplyInsets();
            }
        }
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(true);
            // PhoneWindow needs its decor even when called before setContentView.
            window.getDecorView();
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) controller.show(WindowInsets.Type.navigationBars());
        }
    }
}
