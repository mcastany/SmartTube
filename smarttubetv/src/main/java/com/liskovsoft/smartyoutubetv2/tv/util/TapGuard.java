package com.liskovsoft.smartyoutubetv2.tv.util;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/** Cancel native presses inside wide targets without intercepting parent scrolling. */
public final class TapGuard implements View.OnTouchListener {
    private final int slop;
    private float x, y;
    private boolean cancelled;

    private TapGuard(View view) {
        slop = ViewConfiguration.get(view.getContext()).getScaledTouchSlop();
    }

    public static void install(View view) {
        view.setOnTouchListener(new TapGuard(view));
    }

    @Override public boolean onTouch(View view, MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            x = event.getX();
            y = event.getY();
            cancelled = false;
        } else if (!cancelled && action != MotionEvent.ACTION_CANCEL &&
                (event.getPointerCount() > 1 || Math.abs(event.getX()-x) > slop || Math.abs(event.getY()-y) > slop)) {
            cancelled = true;
            MotionEvent cancel = MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            view.onTouchEvent(cancel);
            cancel.recycle();
        }
        // Keep clicks, long presses and accessibility on the standard View path.
        return cancelled;
    }
}
