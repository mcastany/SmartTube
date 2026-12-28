package com.liskovsoft.smartyoutubetv2.tv.util;

import android.view.MotionEvent;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Robolectric;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = android.app.Application.class)
public class TapGuardTest {
    private int clicks;

    private void touch(View view, int action, int x) {
        MotionEvent event = MotionEvent.obtain(0,50,action,x,30,0);
        view.dispatchTouchEvent(event);
        event.recycle();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    }

    @Test public void wideRowRejectsDragsEvenWhenReturningToOrigin() {
        android.app.Activity host = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        View row = new View(host);
        host.setContentView(row);
        row.layout(0,0,1200,100);
        row.setOnClickListener(v -> clicks++);
        TapGuard.install(row);
        for (int end : new int[]{100,1000}) {
            touch(row,MotionEvent.ACTION_DOWN,500);
            touch(row,MotionEvent.ACTION_MOVE,end);
            assertFalse(row.isPressed());
            touch(row,MotionEvent.ACTION_UP,500);
        }
        assertEquals(0,clicks);
        touch(row,MotionEvent.ACTION_DOWN,500);
        touch(row,MotionEvent.ACTION_UP,501);
        assertEquals(1,clicks);
        row.performClick();
        assertEquals(2,clicks);
    }
}
