package com.liskovsoft.smartyoutubetv2.tv.ui.common;

import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

public final class SidebarTouch {
    public interface Dispatch { boolean send(MotionEvent event); }
    private float x, y;
    private boolean outside, tracking, consumed, moved;
    private final Rect bounds = new Rect();

    public boolean handle(MotionEvent e, View root, View panel, boolean open, boolean left,
                          Runnable toggle, Dispatch normal) {
        float density = root.getResources().getDisplayMetrics().density;
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            x = e.getX();
            y = e.getY();
            consumed = moved = false;
            outside = open && panel != null && panel.getGlobalVisibleRect(bounds)
                    && !bounds.contains((int)x, (int)y);
            tracking = open || (left ? x : root.getWidth() - x) < 48 * density;
        }
        if (consumed) return true;
        float dx = e.getX() - x, dy = e.getY() - y;
        int slop = ViewConfiguration.get(root.getContext()).getScaledTouchSlop();
        if (Math.hypot(dx, dy) > slop) moved = true;
        if (e.getPointerCount() > 1 || (Math.abs(dy) > slop && Math.abs(dy) > Math.abs(dx))) {
            tracking = false;
            moved = true;
        }
        if (tracking && action == MotionEvent.ACTION_MOVE &&
                dx * (left != open ? 1 : -1) > 42 * density && Math.abs(dx) > 1.5 * Math.abs(dy)) {
            if (!outside) {
                MotionEvent cancel = MotionEvent.obtain(e);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                normal.send(cancel);
                cancel.recycle();
            }
            consumed = true;
            toggle.run();
            return true;
        }
        if (outside) {
            if (!moved && action == MotionEvent.ACTION_UP) toggle.run();
            return true;
        }
        return normal.send(e);
    }
}
