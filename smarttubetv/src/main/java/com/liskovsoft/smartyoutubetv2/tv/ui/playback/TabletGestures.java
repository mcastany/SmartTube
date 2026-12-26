package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme;
import android.app.Activity;
import android.provider.Settings;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.tv.R;

final class TabletGestures {
    private final PlaybackFragment player;
    private final View root;
    private float x, y, speed, initial;
    private boolean adjusting, brightness, eligible, centerSwipe;
    private TextView feedback;
    private long seekStart, seekTo;
    private android.widget.ImageView thumbnail;
    private int previewIndex = -1;
    private void preview(long time) {
        androidx.leanback.widget.PlaybackSeekDataProvider source = player.touchPreviews();
        long[] times = source == null ? null : source.getSeekPositions();
        if (times == null || times.length == 0) return;
        int found = java.util.Arrays.binarySearch(times,time);
        int target = found < 0 ? Math.max(0,-found-2) : found;
        if (target == previewIndex) return;
        previewIndex = target;
        if (thumbnail == null && player.getActivity() != null) {
            thumbnail = new android.widget.ImageView(root.getContext());
            int unit = Math.round(root.getResources().getDisplayMetrics().density*8);
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(unit*20,unit*12,Gravity.CENTER);
            thumbnail.setTranslationY(-unit*11);
            player.getActivity().addContentView(thumbnail,params);
        }
        source.getThumbnail(target,new androidx.leanback.widget.PlaybackSeekDataProvider.ResultCallback() {
            @Override public void onThumbnailLoaded(android.graphics.Bitmap bitmap,int index) {
                if (!seeking || thumbnail == null || index != previewIndex || bitmap == null || bitmap.isRecycled()) return;
                thumbnail.setImageBitmap(bitmap);
                thumbnail.setVisibility(View.VISIBLE);
            }
        });
    }

    private boolean seeking;
    private float sensitivity;
    private final Runnable hide = () -> {
        if (feedback != null) feedback.animate().alpha(0).setDuration(TabletTheme.duration(feedback,150)).start();
    };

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
        if (feedback == null) {
            if (player.getActivity() == null) return;
            feedback = new TextView(root.getContext());
            feedback.setTextColor(0xffffffff);
            feedback.setTextSize(20);
            int pad = Math.round(root.getResources().getDisplayMetrics().density * 14);
            feedback.setPadding(pad*2,pad,pad*2,pad);
            android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
            pill.setColor(0xe6202025);
            pill.setCornerRadius(pad*3);
            feedback.setBackground(pill);
            feedback.setAlpha(0f);
            player.getActivity().addContentView(feedback,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        }
        feedback.removeCallbacks(hide);
        feedback.animate().cancel();
        if (feedback.getAlpha() == 0) feedback.animate().alpha(1).setDuration(TabletTheme.duration(feedback,100)).start();
        else feedback.setAlpha(1);
        feedback.setText(message);
        feedback.postDelayed(hide,900);
    }

    void reset() {
        root.removeCallbacks(boost);
        previewIndex = -1;
        if (thumbnail != null) {
            thumbnail.setImageDrawable(null);
            thumbnail.setVisibility(View.GONE);
        }
        if (speed > 0) player.setSpeed(speed);
        speed = 0;
        eligible = adjusting = centerSwipe = seeking = false;
    }

    void release() {
        reset();
        if (thumbnail != null && thumbnail.getParent() instanceof android.view.ViewGroup)
            ((android.view.ViewGroup)thumbnail.getParent()).removeView(thumbnail);
        thumbnail = null;
        if (feedback != null) {
            feedback.removeCallbacks(hide);
            if (feedback.getParent() instanceof android.view.ViewGroup)
                ((android.view.ViewGroup)feedback.getParent()).removeView(feedback);
            feedback = null;
        }
    }

    boolean handle(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            reset();
            x = event.getX();
            y = event.getY();
            eligible = true;
            sensitivity = TouchControls.sensitivity(root.getContext());
            if (TouchControls.enabled(root.getContext(),"boost")) root.postDelayed(boost, ViewConfiguration.getLongPressTimeout());
            return false;
        }
        if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_UP || event.getPointerCount() > 1) {
            boolean openRows = action == MotionEvent.ACTION_UP && centerSwipe && event.getPointerCount() == 1
                    && y - event.getY() >= 48 * root.getResources().getDisplayMetrics().density
                    && y - event.getY() > 1.5f * Math.abs(x - event.getX());
            boolean handled = seeking || adjusting || speed > 0 || centerSwipe;
            if (seeking && action == MotionEvent.ACTION_UP && event.getPointerCount() == 1) player.setPositionMs(seekTo);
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
            if (speed > 0) return true;
            if (TouchControls.enabled(activity,"swipeSeek") && Math.abs(dx) > 1.5f*Math.abs(dy) && x > root.getWidth()*.06f && player.getDurationMs() > 0
                    && player.getVideo() != null && !player.getVideo().isLive) {
                seekStart = player.getPositionMs();
                seeking = true;
            } else if (Math.abs(dy) < 1.5f * Math.abs(dx)) return false;
            if (!seeking) {
            if (x > root.getWidth() * .32f && x < root.getWidth() * .68f) {
                centerSwipe = dy > 0 && TouchControls.enabled(activity,"showRows");
                return centerSwipe;
            }
            brightness = x < root.getWidth() / 2f;
            if (!TouchControls.enabled(activity,brightness ? "lightSwipe" : "soundSwipe")) return false;
            initial = brightness ? params.screenBrightness : player.getVolume();
            if (brightness && initial < 0) initial = Settings.System.getInt(activity.getContentResolver(),
                    Settings.System.SCREEN_BRIGHTNESS, 128) / 255f;
            adjusting = true;
            }
        }
        if (seeking) {
            long duration = player.getDurationMs();
            long span = Math.min(300000L,duration);
            seekTo = Math.max(0,Math.min(duration,seekStart - Math.round(dx*span*sensitivity/root.getWidth())));
            preview(seekTo);
            show(android.text.format.DateUtils.formatElapsedTime(seekTo/1000) + "   " +
                    (seekTo >= seekStart ? "+" : "−") + android.text.format.DateUtils.formatElapsedTime(Math.abs(seekTo-seekStart)/1000));
            return true;
        }
        if (adjusting) {
            float level = Math.max(brightness ? .02f : 0f, Math.min(1f, initial + dy * 1.6f * sensitivity / root.getHeight()));
            show(root.getContext().getString(brightness ? R.string.pad_light : R.string.pad_loudness,Math.round(level*100)));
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
