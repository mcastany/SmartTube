package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import android.app.Activity;
import android.provider.Settings;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.Toast;

final class TabletGestures {
    private final PlaybackFragment player;
    private final View root;
    private float x, y, speed, initial;
    private boolean adjusting, brightness, eligible, centerSwipe;
    private Toast feedback;

    TabletGestures(PlaybackFragment player, View root) {
        this.player = player;
        this.root = root;
    }

    private final Runnable boost = this::startBoost;

    private void startBoost() {
        if (eligible && player.isResumed() && player.isPlaying()) {
            speed = player.getSpeed();
            player.setSpeed(2f);
            show("2×");
        }
    }

    private void show(String message) {
        if (feedback != null) feedback.cancel();
        feedback = Toast.makeText(root.getContext(), message, Toast.LENGTH_SHORT);
        feedback.show();
    }

    void reset() {
        root.removeCallbacks(boost);
        if (speed > 0) player.setSpeed(speed);
        speed = 0;
        eligible = adjusting = centerSwipe = false;
    }

    boolean handle(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            reset();
            x = event.getX();
            y = event.getY();
            eligible = true;
            root.postDelayed(boost, ViewConfiguration.getLongPressTimeout());
            return false;
        }
        if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_UP || event.getPointerCount() > 1) {
            boolean openRows = action == MotionEvent.ACTION_UP && centerSwipe && event.getPointerCount() == 1
                    && y - event.getY() >= 48 * root.getResources().getDisplayMetrics().density
                    && y - event.getY() > 1.5f * Math.abs(x - event.getX());
            boolean handled = adjusting || speed > 0 || centerSwipe;
            reset();
            if (openRows && player.isResumed()) player.showSuggestions(true);
            return handled;
        }
        if (action != MotionEvent.ACTION_MOVE) return false;
        float dy = y - event.getY(), dx = x - event.getX();
        Activity activity = player.getActivity();
        if (activity == null) return false;
        WindowManager.LayoutParams params = activity.getWindow().getAttributes();
        if (eligible && Math.hypot(dx, dy) > ViewConfiguration.get(activity).getScaledTouchSlop()) {
            eligible = false;
            root.removeCallbacks(boost);
            if (speed > 0 || Math.abs(dy) < 1.5f * Math.abs(dx)) return speed > 0;
            if (x > root.getWidth() * .32f && x < root.getWidth() * .68f) {
                centerSwipe = dy > 0;
                return centerSwipe;
            }
            brightness = x < root.getWidth() / 2f;
            initial = brightness ? params.screenBrightness : player.getVolume();
            if (brightness && initial < 0) initial = Settings.System.getInt(activity.getContentResolver(),
                    Settings.System.SCREEN_BRIGHTNESS, 128) / 255f;
            adjusting = true;
        }
        if (adjusting) {
            float level = Math.max(brightness ? .02f : 0f, Math.min(1f, initial + dy * 1.6f / root.getHeight()));
            if (brightness) {
                params.screenBrightness = level;
                activity.getWindow().setAttributes(params);
            } else {
                player.setVolume(level);
            }
        }
        return adjusting || speed > 0 || centerSwipe;
    }
}
