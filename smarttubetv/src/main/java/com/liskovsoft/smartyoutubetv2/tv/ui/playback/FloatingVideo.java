package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme;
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
    private static boolean audioOnly;
    private boolean docked;
    private int originalBottom = -1;
    private float scale = 1f;
    private String scaleKey;
    private boolean tucked, wasPortrait;
    private final ImageButton restore;
    private final android.widget.TextView audioTitle;
    private final ImageButton videoMode;
    private float pinchDistance, pinchWidth;
    private boolean pinching;
    private long touched = android.os.SystemClock.uptimeMillis();
    private boolean faded, revealing;
    private boolean wantsDock() {
        return !pip && (host instanceof BrowseActivity && ((BrowseActivity)host).prefersDock()
                || host instanceof com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletNavigationActivity
                && com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.phone(host));
    }

    private int keyboard;
    private boolean windowCovered;

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (windowCovered == !focused) return;
        windowCovered = !focused;
        if (isAttachedToWindow() && !pip && !tucked) position(false);
    }
    private final android.widget.TextView count;
    private final android.widget.ProgressBar spinner;

    private void savePosition() {
        host.getSharedPreferences("floating",0).edit().putBoolean("right",right)
                .putBoolean("bottom",bottom).putFloat(scaleKey == null ? "scale" : scaleKey,scale).apply();
    }

    private void fade(boolean hide) {
        if (faded == hide) return;
        faded = hide;
        for (android.view.View v : new android.view.View[]{play,close,next,previous,queue,count}) {
            v.animate().alpha(hide ? 0f : 1f).setDuration(TabletTheme.duration(v,160)).start();
        }
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        touched = android.os.SystemClock.uptimeMillis();
        if (docked) {
            if (event.getActionMasked()==MotionEvent.ACTION_DOWN) {
                downY = event.getRawY();
                downX = event.getRawX();
            }
            if (event.getActionMasked()==MotionEvent.ACTION_UP && downY-event.getRawY()>dp(35)
                    && downY-event.getRawY()>Math.abs(downX-event.getRawX())) {
                MotionEvent cancel=MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                performClick();
                return true;
            }
        }
        if (tucked && !pip) return super.dispatchTouchEvent(event);
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) revealing = faded;
        fade(false);
        if (revealing) {
            // A hidden control must never steal the first drag or pinch.
            boolean handled = onTouchEvent(event);
            if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                revealing = false;
                removeCallbacks(expand);
                // Keep the tap pending just long enough for a second tap to expand.
                if (tapPending) postDelayed(clearTap,ViewConfiguration.getDoubleTapTimeout());
            }
            return handled;
        }
        return super.dispatchTouchEvent(event);
    }
    private long downTime;
    private boolean tapPending, secondTap;
    private final Runnable clearTap = () -> tapPending = false;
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

    static void begin(PlaybackFragment player, boolean sound) {
        audioOnly = sound;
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
            if (old != null) {
                old.removeCallbacks(old.tick);
                old.removeCallbacks(old.expand);
                player.restoreFullVideo(old::detach);
            } else player.routeVideo(null);
            player.audioMini(false);
            audioOnly = false;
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
        player.audioMini(audioOnly);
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
        decor = host instanceof com.liskovsoft.smartyoutubetv2.tv.ui.common.LeanbackActivity
                ? ((com.liskovsoft.smartyoutubetv2.tv.ui.common.LeanbackActivity) host).touchOverlay()
                : (FrameLayout) host.getWindow().getDecorView();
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
        audioTitle = new android.widget.TextView(host);
        audioTitle.setTextColor(Color.WHITE);
        audioTitle.setSingleLine();
        audioTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        audioTitle.setGravity(Gravity.CENTER);
        LayoutParams title = new LayoutParams(-1,dp(48),Gravity.TOP);
        title.setMargins(dp(52),0,dp(52),0);
        addView(audioTitle,title);
        videoMode = button(android.R.drawable.ic_menu_slideshow,R.string.pad_restore_video,Gravity.BOTTOM | Gravity.START);
        videoMode.setOnClickListener(v -> {
            audioOnly = false;
            PlaybackFragment player = session.get();
            if (player != null) player.audioMini(false);
            position(false);
        });
        restore = button(android.R.drawable.ic_media_play,R.string.pad_restore_mini,Gravity.CENTER);
        restore.setOnClickListener(v -> {
            tucked = false;
            touched = android.os.SystemClock.uptimeMillis();
            position(false);
        });
        setContentDescription(host.getString(R.string.tablet_expand));
        setOnClickListener(v -> ViewManager.instance(host).startView(PlaybackView.class));
    }

    private void skip(boolean forward) {
        PlaybackFragment player = session.get();
        if (player != null) player.skipFloating(forward);
    }

    private int defaultWidth() {
        int width = decor.getWidth();
        if (width < dp(600)) return Math.max(dp(176), Math.min(dp(232),width/2));
        if (decor.getHeight() < dp(480)) return Math.min(dp(240), Math.max(dp(176),width/3));
        return Math.min(dp(320), Math.max(dp(200), width * 2 / 5));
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
        if (audioOnly) {
            player.audioMini(true);
            if (!docked && player.getVideo() != null) {
                String title = player.getVideo().getTitle();
                if (!android.text.TextUtils.equals(title,audioTitle.getText())) audioTitle.setText(title);
            }
        } else {
            if (!pip && !dragging && !pinching && !tucked && wasPortrait != (player.floatingAspect() < 1f)) position(false);
            fitSurface();
            if (!tucked || pip) player.checkFloatingFrames(surface.getHolder());
        }
        long duration = player.getDurationMs();
        progress.setVisibility(windowCovered || tucked || pip || duration <= 0 ? GONE : VISIBLE);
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
        if (keyboard != ime || docked != wantsDock()) { keyboard = ime; position(false); }
        android.view.accessibility.AccessibilityManager access = (android.view.accessibility.AccessibilityManager)
                host.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE);
        if (docked && player.getVideo()!=null) {
            String name = player.getVideo().getAuthor();
            String title = player.getVideo().getTitle();
            if (title != null && audioTitle.getWidth()>0) {
                CharSequence first = android.text.TextUtils.ellipsize(title,audioTitle.getPaint(),audioTitle.getWidth(),android.text.TextUtils.TruncateAt.END);
                String label = first + (name == null ? "" : "\n" + name);
                if (!android.text.TextUtils.equals(label,audioTitle.getText())) {
                    android.text.SpannableString styled = new android.text.SpannableString(label);
                    styled.setSpan(new android.text.style.ForegroundColorSpan(0xffb5b5c0),first.length(),label.length(),0);
                    audioTitle.setText(styled);
                }
            }
        }
        fade(!docked && !audioOnly && !tucked && playing && !pip && !dragging && !hasFocus() && !access.isTouchExplorationEnabled()
                && android.os.SystemClock.uptimeMillis() - touched > 3200);
        spinner.setVisibility(!(docked && keyboard > 0) && !windowCovered && !pip && !tucked && (player.bufferingNow() || player.awaitingFrame()) ? VISIBLE : GONE);
        int size = PlayerPanel.queueSize();
        count.setVisibility(!docked && !windowCovered && !tucked && !audioOnly && !pip && size > 0 ? VISIBLE : GONE);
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
        int w = docked ? dp(96) : getLayoutParams().width, h = docked ? dp(54) : getLayoutParams().height;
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
        String orientation = w > h ? "landscapeScale" : "portraitScale";
        if (!pip && !orientation.equals(scaleKey)) {
            scaleKey = orientation;
            android.content.SharedPreferences prefs = host.getSharedPreferences("floating",0);
            scale = prefs.getFloat(scaleKey,prefs.getFloat("scale",1f));
        }
        boolean browse = host instanceof com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletNavigationActivity;
        boolean dock = wantsDock();
        if (dock) {
            dock(w,h);
            return;
        }
        if (docked) {
            undock();
            LayoutParams title = new LayoutParams(-1,dp(48),Gravity.TOP);
            title.setMargins(dp(52),0,dp(52),0);
            audioTitle.setLayoutParams(title);
            audioTitle.setSingleLine();
            audioTitle.setGravity(Gravity.CENTER);
            surface.setLayoutParams(new LayoutParams(-1,-1,Gravity.CENTER));
            play.setLayoutParams(new LayoutParams(dp(48),dp(48),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL));
            close.setLayoutParams(new LayoutParams(dp(48),dp(48),Gravity.TOP|Gravity.END));
            spinner.setLayoutParams(new LayoutParams(dp(32),dp(32),Gravity.CENTER));
        }
        int railWidth = browse ? com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.railWidth(host,w,h) : 0;
        boolean rail = railWidth > 0;
        boolean rtl = decor.getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        leftLimit = dp(12) + (rtl ? 0 : railWidth);
        topLimit = dp(76);
        int end = w - dp(12) - (rtl ? railWidth : 0);
        int base = h - (keyboard > 0 ? keyboard + dp(8) : dp(browse && rail ? 12 : 76));
        int width = Math.min(Math.max(dp(176), Math.round(defaultWidth() * scale)),
                Math.min(end - leftLimit, Math.max(dp(96), base - topLimit) * 16 / 9));
        width = Math.max(1, width);
        int height = width * 9 / 16;
        PlaybackFragment player = session.get();
        wasPortrait = player != null && player.floatingAspect() < 1f;
        boolean tab = tucked && !pip;
        // Dialogs and popups have their own focused window. Temporarily reserve the center
        // without hiding the video surface or overwriting the user's saved size and corner.
        boolean compact = windowCovered && !pip && !tab && !audioOnly;
        boolean controls = !pip && !tab && !compact;
        restore.setVisibility(tab ? VISIBLE : GONE);
        restore.setRotation(right ? 180 : 0);
        surface.setVisibility(tab || audioOnly ? INVISIBLE : VISIBLE);
        videoMode.setVisibility(audioOnly && controls ? VISIBLE : GONE);
        audioTitle.setVisibility(audioOnly && !tab ? VISIBLE : GONE);
        queue.setVisibility(controls ? VISIBLE : GONE);
        close.setVisibility(controls ? VISIBLE : GONE);
        next.setVisibility(controls ? VISIBLE : GONE);
        play.setVisibility(controls ? VISIBLE : GONE);
        previous.setVisibility(controls && !audioOnly ? VISIBLE : GONE);
        if (!controls) {
            count.setVisibility(GONE);
            spinner.setVisibility(GONE);
            progress.setVisibility(GONE);
        }
        if (tab) {
            width = dp(48);
            height = dp(64);
        } else if (audioOnly) {
            height = dp(104);
            width = Math.min(end-leftLimit,Math.max(dp(240),width));
        } else if (wasPortrait) {
            height = Math.min(width, Math.max(dp(96), base - topLimit));
            width = Math.min(width, Math.max(dp(176), Math.round(height * player.floatingAspect())));
        }
        if (compact) {
            int sideSpace = w / 2 - dp(308) - (right ? w - end : leftLimit);
            int verticalSpace = h / 2 - dp(264) - (bottom ? h - base : topLimit);
            float fit = Math.max(sideSpace / (float)width, verticalSpace / (float)Math.max(1,height));
            float ratio = Math.min(1f,Math.max(fit,dp(96) / (float)Math.max(width,height)));
            width = Math.max(1,Math.round(width*ratio));
            height = Math.max(1,Math.round(height*ratio));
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
        if (animate) animate().x(x).y(y).setDuration(TabletTheme.duration(this,160)).start();
        else { setX(x); setY(y); }
    }

    private void dock(int w,int h) {
        docked = true;
        tucked = dragging = pinching = false;
        fade(false);
        boolean typing = keyboard > 0;
        int height = dp(typing ? 48 : 68);
        int rail = com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.railWidth(host,w,h);
        int bottomInset = rail > 0 ? 0 : dp(64);
        boolean compact = rail == 0 && w >= dp(520) && getResources().getConfiguration().screenHeightDp < 420
                && host instanceof com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletNavigationActivity;
        if (host instanceof com.liskovsoft.smartyoutubetv2.tv.ui.common.LeanbackActivity)
            ((com.liskovsoft.smartyoutubetv2.tv.ui.common.LeanbackActivity)host).reserveMiniControls(compact ? dp(208) : 0);
        if (compact) height = dp(64);
        originalBottom = compact && typing ? 0 : bottomInset;
        View content = host.findViewById(android.R.id.content);
        content.setPaddingRelative(content.getPaddingStart(),content.getPaddingTop(),content.getPaddingEnd(),compact ? originalBottom : bottomInset+height);
        setBackgroundColor(0xff212126);
        LayoutParams frame = (LayoutParams)getLayoutParams();
        if (frame == null) return;
        frame.width = compact ? dp(208) : w - rail;
        frame.height = height;
        setLayoutParams(frame);
        setX(decor.getLayoutDirection() == LAYOUT_DIRECTION_RTL ? 0 : compact ? w-frame.width : rail);
        // Share the navigation strip on short screens. Keep playback alive while typing.
        setY(compact ? (typing ? h : h-height) : h-height-bottomInset);
        for (View v : new View[]{previous,next,queue,restore,count,videoMode}) v.setVisibility(GONE);
        surface.setVisibility(audioOnly || typing ? INVISIBLE : VISIBLE);
        LayoutParams thumb = new LayoutParams(dp(96),dp(54),Gravity.START|Gravity.CENTER_VERTICAL);
        thumb.setMarginStart(dp(8));
        surface.setLayoutParams(thumb);
        LayoutParams waiting = new LayoutParams(dp(24),dp(24),Gravity.START|Gravity.CENTER_VERTICAL);
        waiting.setMarginStart(dp(44));
        spinner.setLayoutParams(waiting);
        LayoutParams label = new LayoutParams(-1,-1);
        label.setMarginStart(dp(audioOnly || typing ? 16 : 114));
        label.setMarginEnd(dp(100));
        audioTitle.setLayoutParams(label);
        audioTitle.setSingleLine(false);
        audioTitle.setMaxLines(typing ? 1 : 2);
        audioTitle.setTextSize(14);
        audioTitle.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        audioTitle.setVisibility(compact && !audioOnly ? GONE : VISIBLE);
        LayoutParams toggle = new LayoutParams(dp(48),dp(48),Gravity.END|Gravity.CENTER_VERTICAL);
        toggle.setMarginEnd(dp(48));
        play.setLayoutParams(toggle);
        close.setLayoutParams(new LayoutParams(dp(48),dp(48),Gravity.END|Gravity.CENTER_VERTICAL));
        play.setVisibility(VISIBLE);
        close.setVisibility(VISIBLE);
        fitSurface();
    }

    private void undock() {
        if (!docked) return;
        docked = false;
        if (host instanceof com.liskovsoft.smartyoutubetv2.tv.ui.common.LeanbackActivity)
            ((com.liskovsoft.smartyoutubetv2.tv.ui.common.LeanbackActivity)host).reserveMiniControls(0);
        View content = host.findViewById(android.R.id.content);
        content.setPaddingRelative(content.getPaddingStart(),content.getPaddingTop(),content.getPaddingEnd(),originalBottom);
        originalBottom = -1;
        setBackgroundColor(Color.BLACK);
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        return !pip && event.getPointerCount() > 1;
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (pip) return false;
        if (docked) return super.onTouchEvent(event);
        int action = event.getActionMasked();
        if (event.getPointerCount() >= 2 && action != MotionEvent.ACTION_CANCEL) {
            removeCallbacks(expand);
            tapPending = false;
            float span = (float) Math.hypot(event.getX(1) - event.getX(0), event.getY(1) - event.getY(0));
            if (!pinching) {
                pinchDistance = Math.max(1f, span);
                pinchWidth = defaultWidth()*scale;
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
                removeCallbacks(clearTap);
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
                    right = dx > 0;
                    bottom = getY() >= (topLimit + bottomLimit)/2f;
                    tucked = true;
                    dragging = false;
                    position(true);
                    restore.announceForAccessibility(host.getString(R.string.pad_restore_mini));
                    return true;
                }
                right = getX() >= (leftLimit + rightLimit) / 2f;
                bottom = getY() >= (topLimit + bottomLimit) / 2f;
                dragging = false;
                savePosition();
                position(true);
                break;
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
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
        if (audioOnly || window == null || window.host != host || window.pip || Build.VERSION.SDK_INT < 26 ||
                !host.getPackageManager().hasSystemFeature("android.software.picture_in_picture")) return;
        window.setPip(true);
        try {
            if (host.enterPictureInPictureMode(new PictureInPictureParams.Builder()
                    .setAspectRatio(window.wasPortrait ? new Rational(9,16) : new Rational(16, 9)).build())) return;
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
        undock();
        removeCallbacks(clearTap);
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
        player.audioMini(false);
        audioOnly = false;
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
