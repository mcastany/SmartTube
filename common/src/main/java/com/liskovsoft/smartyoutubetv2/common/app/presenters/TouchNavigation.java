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

    public static void apply(Activity activity, boolean fullscreen) {
        Window window = activity.getWindow();
        window.clearFlags(LayoutParams.FLAG_TRANSLUCENT_NAVIGATION | LayoutParams.FLAG_LAYOUT_IN_OVERSCAN);
        if (fullscreen) window.addFlags(LayoutParams.FLAG_FULLSCREEN);
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(true);
            // PhoneWindow needs its decor even when called before setContentView.
            window.getDecorView();
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) controller.show(WindowInsets.Type.navigationBars());
        }
    }
}
