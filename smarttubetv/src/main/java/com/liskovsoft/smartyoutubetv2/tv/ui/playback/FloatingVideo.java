package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import android.app.Activity;
import android.app.PictureInPictureParams;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.Rational;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.app.views.ViewManager;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.BrowseActivity;
import com.liskovsoft.smartyoutubetv2.tv.ui.channel.ChannelActivity;
import com.liskovsoft.smartyoutubetv2.tv.ui.channeluploads.ChannelUploadsActivity;
import com.liskovsoft.smartyoutubetv2.tv.ui.search.tags.SearchTagsActivity;
import java.lang.ref.WeakReference;

/** One playback session, with a video surface owned by the current browsing window. */
public final class FloatingVideo extends FrameLayout {
    private static WeakReference<PlaybackFragment> session = new WeakReference<>(null);
    private static WeakReference<FloatingVideo> current = new WeakReference<>(null);
    private static boolean right = true, bottom = true;
    private final Activity host;
    private final FrameLayout decor;
    private final SurfaceView surface;
    private final android.widget.ProgressBar progress;
    private final ImageButton queue;
    private final ImageButton play, close, previous, next;
    private static float scale = 1f;
    private float pinchDistance, pinchWidth;
    private boolean pinching;
    private long touched = android.os.SystemClock.uptimeMillis();
    private boolean faded, revealing;
    private int keyboard;
    private final android.widget.TextView count;
    private final android.widget.ProgressBar spinner;

    private void savePosition() {
        host.getSharedPreferences("floating",0).edit().putBoolean("right",right)
                .putBoolean("bottom",bottom).putFloat("scale",scale).apply();
    }

    private void fade(boolean hide) {
        if (faded == hide) return;
        faded = hide;
        for (android.view.View v : new android.view.View[]{play,close,next,previous,queue,count}) {
            v.animate().alpha(hide ? 0f : 1f).setDuration(160).start();
        }
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        touched = android.os.SystemClock.uptimeMillis();
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) revealing = faded;
        fade(false);
        if (revealing) {
            if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL)
                revealing = false;
            return true;
        }
        return super.dispatchTouchEvent(event);
    }
    private long downTime;
    private boolean tapPending, secondTap;
    private final Runnable expand = () -> {
        tapPending = false;
        performClick();
    };

    public static boolean contains(Activity activity, MotionEvent event) {
        FloatingVideo window = current.get();
        android.graphics.Rect bounds = new android.graphics.Rect();
        return window != null && window.host == activity && window.getGlobalVisibleRect(bounds)
                && bounds.contains((int) event.getRawX(), (int) event.getRawY());
    }
    private final OnLayoutChangeListener resize = (v,l,t,r,b,ol,ot,or,ob) -> position(false);
    private boolean pip, dragging;
    private float downX, downY, startX, startY;
    private int leftLimit, topLimit, rightLimit, bottomLimit;

    static void begin(PlaybackFragment player) {
        player.blockEngine(true);
        session = new WeakReference<>(player);
    }

    public static boolean isMinimized() {
        return session.get() != null;
    }

    static boolean active(PlaybackFragment player) {
        return player != null && session.get() == player;
    }

    public static void resume(Activity host) {
        PlaybackFragment player = session.get();
        if (player == null) return;
        FloatingVideo old = current.get();
        if (host == player.getActivity()) {
            if (old != null) old.detach();
            player.routeVideo(null);
            session.clear();
            return;
        }
        if (!(host instanceof BrowseActivity || host instanceof ChannelActivity ||
                host instanceof ChannelUploadsActivity || host instanceof SearchTagsActivity)) return;
        if (old != null && old.host == host) {
            old.setPip(false);
            return;
        }
        if (old != null) old.detach();
        FloatingVideo window = new FloatingVideo(host);
        current = new WeakReference<>(window);
        player.routeVideo(window.surface.getHolder());
        window.decor.addView(window, new LayoutParams(1, 1, Gravity.TOP | Gravity.LEFT));
        window.decor.addOnLayoutChangeListener(window.resize);
        window.position(false);
        window.sync();
    }

    private FloatingVideo(Activity host) {
        super(host);
        this.host = host;
        android.content.SharedPreferences prefs = host.getSharedPreferences("floating",0);
        right = prefs.getBoolean("right",true);
        bottom = prefs.getBoolean("bottom",true);
        scale = prefs.getFloat("scale",1f);
        decor = (FrameLayout) host.getWindow().getDecorView();
        setBackgroundColor(Color.BLACK);
        setElevation(dp(48));
        surface = new SurfaceView(host);
        surface.setZOrderMediaOverlay(true);
        addView(surface, new LayoutParams(-1, -1, Gravity.CENTER));
        progress = new android.widget.ProgressBar(host, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffff8279));
        addView(progress, new LayoutParams(-1, dp(5), Gravity.BOTTOM));
        queue = button(android.R.drawable.ic_menu_sort_by_size, R.string.pad_up_next, Gravity.TOP | Gravity.START);
        spinner = new android.widget.ProgressBar(host);
        addView(spinner,new LayoutParams(dp(32),dp(32),Gravity.CENTER));
        count = new android.widget.TextView(host);
        count.setTextColor(Color.WHITE);
        count.setBackgroundColor(0x99000000);
        LayoutParams badge = new LayoutParams(-2,-2,Gravity.TOP | Gravity.START);
        badge.setMarginStart(dp(44));
        badge.topMargin = dp(8);
        addView(count,badge);
        queue.setOnClickListener(v -> {
            PlaybackFragment player = session.get();
            if (player != null && player.isEngineInitialized()) PlayerPanel.open(host, player);
        });
        play = button(android.R.drawable.ic_media_pause, R.string.tablet_pause, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        previous = button(android.R.drawable.ic_media_previous, R.string.action_previous, Gravity.BOTTOM | Gravity.START);
        next = button(android.R.drawable.ic_media_next, R.string.action_next, Gravity.BOTTOM | Gravity.END);
        previous.setOnClickListener(v -> skip(false));
        next.setOnClickListener(v -> skip(true));
        close = button(android.R.drawable.ic_menu_close_clear_cancel, R.string.tablet_close_video, Gravity.TOP | Gravity.END);
        close.setOnClickListener(v -> dismiss());
        play.setOnClickListener(v -> {
            PlaybackFragment player = session.get();
            if (player != null && player.isEngineInitialized()) {
                player.setPlayWhenReady(!player.getPlayWhenReady());
                sync();
            }
        });
        setContentDescription(host.getString(R.string.tablet_expand));
        setOnClickListener(v -> ViewManager.instance(host).startView(PlaybackView.class));
    }

    private void skip(boolean forward) {
        PlaybackFragment player = session.get();
        if (player != null) player.skipFloating(forward);
    }

    private int defaultWidth() {
        return Math.min(dp(320), Math.max(dp(200), decor.getWidth() * 2 / 5));
    }

    private ImageButton button(int icon, int label, int gravity) {
        ImageButton button = new ImageButton(host);
        button.setImageResource(icon);
        button.setColorFilter(Color.WHITE);
        button.setContentDescription(host.getString(label));
        button.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(0xb3222222);
        button.setBackground(new android.graphics.drawable.InsetDrawable(bg, dp(5)));
        addView(button, new LayoutParams(dp(48), dp(48), gravity));
        return button;
    }

    private final Runnable tick = this::sync;

    private void sync() {
        removeCallbacks(tick);
        PlaybackFragment player = session.get();
        if (player == null || !player.isEngineInitialized()) {
            detach();
            return;
        }
        fitSurface();
        player.checkFloatingFrames(surface.getHolder());
        long duration = player.getDurationMs();
        progress.setVisibility(pip || duration <= 0 ? GONE : VISIBLE);
        if (duration > 0) progress.setProgress((int) (player.getPositionMs() * 1000L / duration));
        boolean playing = player.getPlayWhenReady();
        int ime = 0;
        if (Build.VERSION.SDK_INT >= 30 && decor.getRootWindowInsets() != null) {
            ime = decor.getRootWindowInsets().getInsets(android.view.WindowInsets.Type.ime()).bottom;
        } else {
            android.graphics.Rect visible = new android.graphics.Rect();
            decor.getWindowVisibleDisplayFrame(visible);
            if (decor.getHeight() - visible.bottom > dp(100)) ime = decor.getHeight() - visible.bottom;
        }
        if (keyboard != ime) { keyboard = ime; position(false); }
        android.view.accessibility.AccessibilityManager access = (android.view.accessibility.AccessibilityManager)
                host.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE);
        fade(playing && !pip && !dragging && !hasFocus() && !access.isTouchExplorationEnabled()
                && android.os.SystemClock.uptimeMillis() - touched > 3200);
        spinner.setVisibility(!pip && player.bufferingNow() ? VISIBLE : GONE);
        int size = PlayerPanel.queueSize();
        count.setVisibility(!pip && size > 0 ? VISIBLE : GONE);
        count.setText(String.valueOf(size));
        queue.setContentDescription(host.getString(R.string.pad_up_next) + " " + size);
        if (player.getVideo() != null) setContentDescription(host.getString(R.string.tablet_expand) + " · "
                + player.getVideo().getTitle() + " · " + android.text.format.DateUtils.formatElapsedTime(Math.max(0,player.getPositionMs()/1000)));
        if (play.getTag() == null || play.isSelected() != playing) {
            play.setTag(Boolean.TRUE);
            play.setSelected(playing);
            play.setImageResource(playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play);
            play.setContentDescription(host.getString(playing ? R.string.tablet_pause : R.string.tablet_play));
            setKeepScreenOn(playing);
        }
        postDelayed(tick, 500);
    }

    private void fitSurface() {
        PlaybackFragment player = session.get();
        if (player == null || getLayoutParams() == null) return;
        int w = getLayoutParams().width, h = getLayoutParams().height;
        float ratio = player.floatingAspect();
        int width = Math.min(w, Math.round(h * ratio));
        int height = Math.min(h, Math.round(w / ratio));
        LayoutParams params = (LayoutParams) surface.getLayoutParams();
        if (width > 0 && height > 0 && (params.width != width || params.height != height)) {
            params.width = width;
            params.height = height;
            surface.setLayoutParams(params);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void position(boolean animate) {
        int w = decor.getWidth(), h = decor.getHeight();
        if (w == 0 || h == 0) return;
        boolean browse = host instanceof com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletNavigationActivity;
        boolean rail = browse && w >= dp(740) && w > h && h >= dp(360);
        boolean rtl = decor.getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        leftLimit = dp(rail && !rtl ? 96 : 12);
        topLimit = dp(76);
        int end = w - dp(rail && rtl ? 96 : 12);
        int base = h - (keyboard > 0 ? keyboard + dp(8) : dp(browse && rail ? 12 : 76));
        int width = Math.min(Math.max(dp(176), Math.round(defaultWidth() * scale)),
                Math.min(end - leftLimit, Math.max(dp(96), base - topLimit) * 16 / 9));
        width = Math.max(1, width);
        int height = width * 9 / 16;
        PlaybackFragment player = session.get();
        if (player != null && player.floatingAspect() < 1f) {
            height = Math.min(width, Math.max(dp(96), base - topLimit));
            width = Math.min(width, Math.max(dp(176), Math.round(height * player.floatingAspect())));
        }
        rightLimit = Math.max(leftLimit, end - width);
        bottomLimit = Math.max(topLimit, base - height);
        LayoutParams params = (LayoutParams) getLayoutParams();
        if (params == null) return;
        params.width = pip ? w : width;
        params.height = pip ? h : height;
        if (getWidth() != params.width || getHeight() != params.height) setLayoutParams(params);
        fitSurface();
        float x = pip ? 0 : right ? rightLimit : leftLimit;
        float y = pip ? 0 : bottom ? bottomLimit : topLimit;
        animate().cancel();
        if (animate) animate().x(x).y(y).setDuration(160).start();
        else { setX(x); setY(y); }
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        return !pip && event.getPointerCount() > 1;
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (pip) return false;
        int action = event.getActionMasked();
        if (event.getPointerCount() >= 2 && action != MotionEvent.ACTION_CANCEL) {
            removeCallbacks(expand);
            tapPending = false;
            float span = (float) Math.hypot(event.getX(1) - event.getX(0), event.getY(1) - event.getY(0));
            if (!pinching) {
                pinchDistance = Math.max(1f, span);
                pinchWidth = getWidth();
                pinching = true;
            } else if (action == MotionEvent.ACTION_MOVE) {
                scale = Math.max((float) dp(176) / defaultWidth(),
                        Math.min(2f, pinchWidth * span / pinchDistance / defaultWidth()));
                position(false);
            }
            return true;
        }
        if (pinching && action != MotionEvent.ACTION_DOWN) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) { pinching = false; savePosition(); }
            return true;
        }
        float dx = event.getRawX() - downX, dy = event.getRawY() - downY;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                animate().cancel();
                startX = getX(); startY = getY();
                downX = event.getRawX(); downY = event.getRawY();
                secondTap = tapPending;
                tapPending = false;
                removeCallbacks(expand);
                pinching = dragging = false;
                downTime = event.getEventTime();
                break;
            case MotionEvent.ACTION_MOVE:
                if (Math.hypot(dx, dy) > ViewConfiguration.get(host).getScaledTouchSlop()) dragging = true;
                if (dragging) {
                    setX(Math.max(leftLimit, Math.min(rightLimit, startX + dx)));
                    setY(Math.max(topLimit, Math.min(bottomLimit, startY + dy)));
                }
                break;
            case MotionEvent.ACTION_UP:
                if (!dragging) {
                    if (secondTap) return performClick();
                    tapPending = true;
                    postDelayed(expand, ViewConfiguration.getDoubleTapTimeout());
                    return true;
                }
                // Require a quick outward fling beyond an edge, not an ordinary corner drag.
                float overshoot = Math.max(leftLimit - startX - dx, startX + dx - rightLimit);
                if (overshoot > dp(80) && Math.abs(dx) > Math.abs(dy) * 1.5f
                        && Math.abs(dx) * 1000 > dp(900) * (event.getEventTime() - downTime)) {
                    dismiss();
                    return true;
                }
                right = getX() >= (leftLimit + rightLimit) / 2f;
                bottom = getY() >= (topLimit + bottomLimit) / 2f;
                savePosition();
                position(true);
                break;
            case MotionEvent.ACTION_CANCEL:
                position(true);
                break;
        }
        return true;
    }

    private void setPip(boolean value) {
        removeCallbacks(expand);
        tapPending = false;
        pip = value;
        count.setVisibility(GONE);
        spinner.setVisibility(GONE);
        queue.setVisibility(value ? GONE : VISIBLE);
        progress.setVisibility(value ? GONE : VISIBLE);
        previous.setVisibility(value ? GONE : VISIBLE);
        next.setVisibility(value ? GONE : VISIBLE);
        close.setVisibility(value ? GONE : VISIBLE);
        play.setVisibility(value ? GONE : VISIBLE);
        position(false);
    }

    public static void leave(Activity host) {
        FloatingVideo window = current.get();
        if (window == null || window.host != host || window.pip || Build.VERSION.SDK_INT < 26 ||
                !host.getPackageManager().hasSystemFeature("android.software.picture_in_picture")) return;
        window.setPip(true);
        try {
            if (host.enterPictureInPictureMode(new PictureInPictureParams.Builder()
                    .setAspectRatio(new Rational(16, 9)).build())) return;
        } catch (IllegalStateException | IllegalArgumentException ignored) { }
        window.setPip(false);
    }

    public static void pictureMode(Activity host, boolean pip) {
        FloatingVideo window = current.get();
        if (window != null && window.host == host) window.setPip(pip);
    }

    public static void stopped(Activity host) {
        FloatingVideo window = current.get();
        if (window != null && window.host == host && window.pip) window.dismiss();
    }

    public static void destroy(Activity host) {
        FloatingVideo window = current.get();
        PlaybackFragment player = session.get();
        if (player != null && host instanceof PlaybackActivity) {
            session.clear();
            if (window != null) window.detach();
        } else if (window != null && window.host == host) window.detach();
    }

    private void detach() {
        removeCallbacks(expand);
        removeCallbacks(tick);
        decor.removeOnLayoutChangeListener(resize);
        decor.removeView(this);
        if (current.get() == this) current.clear();
    }

    private void dismiss() {
        PlaybackFragment player = session.get();
        session.clear();
        detach();
        if (player == null) return;
        player.blockEngine(false);
        player.routeVideo(null);
        player.onFinish();
        if (host instanceof BrowseActivity && !host.isFinishing()) {
            decor.post(() -> {
                if (!host.isDestroyed() && !host.isFinishing())
                    com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter.instance(host).refreshContinueWatching();
            });
        }
        if (player.getActivity() != null) player.getActivity().finishAndRemoveTask();
    }
}
