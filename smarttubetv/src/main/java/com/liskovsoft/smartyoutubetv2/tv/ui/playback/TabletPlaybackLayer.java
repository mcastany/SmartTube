package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme;
import android.graphics.Rect;
import android.view.*;
import android.widget.*;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerUI;
import com.liskovsoft.smartyoutubetv2.tv.R;

/** Controls owned by the foreground player. Never carry a delayed action across videos. */
final class TabletPlaybackLayer extends FrameLayout {
    private final PlaybackActivity host;
    private final LinearLayout prompt;
    private final TextView headline;
    private final Button primary, secondary;
    private final SeekBar progress;
    private boolean scrubbing;
    private long pausedRemaining = -1;
    private final GestureDetector taps;
    private PlaybackFragment player;
    private Video current, tapped;
    private long deadline;
    private Runnable advance;
    private boolean ended;
    private final Runnable tick = this::update;

    TabletPlaybackLayer(PlaybackActivity host) {
        super(host);
        this.host = host;
        progress = new SeekBar(host);
        progress.setContentDescription(host.getString(R.string.pad_position));
        progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            private Video target;
            public void onStartTrackingTouch(SeekBar bar) { scrubbing = true; target = current; }
            public void onProgressChanged(SeekBar bar,int value,boolean user) {
                if (user && !scrubbing && valid(current) && player.getDurationMs() > 0)
                    player.setPositionMs(player.getDurationMs()*value/1000);
            }
            public void onStopTrackingTouch(SeekBar bar) {
                scrubbing = false;
                if (valid(target) && player.getDurationMs() > 0)
                    player.setPositionMs(player.getDurationMs()*bar.getProgress()/1000);
            }
        });
        progress.setMax(1000);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffff8279));
        addView(progress,new LayoutParams(-1,dp(48),Gravity.BOTTOM));

        prompt = new LinearLayout(host);
        prompt.setOrientation(LinearLayout.VERTICAL);
        prompt.setGravity(Gravity.CENTER);
        prompt.setPadding(dp(20),dp(16),dp(20),dp(12));
        android.graphics.drawable.GradientDrawable box = new android.graphics.drawable.GradientDrawable();
        box.setCornerRadius(dp(20));
        box.setColor(0xf21e1e24);
        prompt.setBackground(box);
        headline = label(19);
        headline.setMaxLines(3);
        headline.setMaxWidth(dp(380));
        prompt.addView(headline);
        LinearLayout row = new LinearLayout(host);
        prompt.addView(row);
        primary = button(row);
        secondary = button(row);
        addView(prompt,new LayoutParams(-2,-2,Gravity.CENTER));
        prompt.setVisibility(GONE);
        progress.setVisibility(GONE);
        taps = new GestureDetector(host,new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                if (!valid(tapped)) return false;
                boolean play = !player.getPlayWhenReady();
                player.setPlayWhenReady(play);
                player.showControls(!play);
                return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e) {
                if (!valid(tapped)) return false;
                if (!TouchControls.enabled(host,"shortLike")) return false;
                if (player.getButtonState(R.id.action_thumbs_up) != PlayerUI.BUTTON_ON)
                    player.shortAction(R.id.action_thumbs_up);
                feedback();
                return true;
            }
        });
    }

    private boolean valid(Video video) {
        return video != null && isAttachedToWindow() && isShown() && player != null && player.isResumed()
                && player.getVideo() == video && !ended && !host.isInPipMode();
    }

    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
    private TextView label(int size) {
        TextView text = new TextView(host);
        text.setTextColor(0xffffffff);
        text.setTextSize(size);
        text.setPadding(dp(12),dp(8),dp(12),dp(8));
        return text;
    }

    private Button button(LinearLayout row) {
        Button b = new Button(host,null,android.R.attr.borderlessButtonStyle);
        b.setAllCaps(false);
        b.setTextColor(0xffff9389);
        b.setMinHeight(dp(48));
        row.addView(b);
        return b;
    }

    void bind(PlaybackFragment fragment) {
        player = fragment;
        removeCallbacks(tick);
        post(tick);
    }

    private void update() {
        if (!isAttachedToWindow() || player == null) return;
        if (!player.isEngineInitialized() || !player.isResumed() || host.isInPipMode()) {
            progress.setVisibility(GONE);
            postDelayed(tick,500);
            return;
        }
        Video video = player.getVideo();
        if (current != video) {
            dismiss();
            current = video;
            scrubbing = false;
        }
        boolean shorts = video != null && (video.isShorts || video.belongsToShorts()) && !player.isSuggestionsShown();
        progress.setVisibility(shorts && !ended && !player.isOverlayShown() ? VISIBLE : GONE);
        if (shorts) {
            android.content.SharedPreferences prefs = host.getSharedPreferences("tablet_ui",0);
            if (!prefs.getBoolean("shortsIntro",false) && TouchControls.enabled(host,"shortSwipe") && !ended) {
                prefs.edit().putBoolean("shortsIntro",true).apply();
                Toast.makeText(host,R.string.pad_swipe_hint,Toast.LENGTH_LONG).show();
            }
            long length = player.getDurationMs();
            if (!scrubbing) progress.setProgress(length > 0 ? (int)(1000L*player.getPositionMs()/length) : 0);
        }
        if (advance != null) {
            if (pausedRemaining >= 0) {
                deadline = android.os.SystemClock.elapsedRealtime()+pausedRemaining;
                pausedRemaining = -1;
                prompt.setVisibility(VISIBLE);
            }
            long remaining = deadline - android.os.SystemClock.elapsedRealtime();
            if (player.isPlaying()) dismiss();
            else if (remaining <= 0) playNext();
            else primary.setText(host.getString(R.string.pad_next_in,(remaining+999)/1000));
        }
        postDelayed(tick,shorts || advance != null ? 200 : 650);
    }

    private void feedback() {
        if (host.getSharedPreferences("tablet_ui",0).getBoolean("haptics",false))
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }

    void tap(MotionEvent e) {
        if (player == null) return;
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) tapped = player.getVideo();
        taps.onTouchEvent(e);
    }

    private ImageView preview;
    private View page;
    private Video origin, neighbor;
    private boolean forward;
    private android.animation.ValueAnimator settling;
    final ShortFrame frames = new ShortFrame(this);
    private TextView pendingLabel;
    private long previewDeadline;
    void firstFrame(Video video) {
        if (matchesNeighbor(video) && settling == null && video != origin) cancelSlide();
    }

    private boolean matchesNeighbor(Video video) {
        return video != null && neighbor != null && video.videoId != null && video.videoId.equals(neighbor.videoId);
    }

    boolean manualNext(int reason, Runnable change) {
        if (!prompt(null,null)) return false;
        headline.setText(reason);
        primary.setText(R.string.touch_next_clip);
        primary.setOnClickListener(v -> {
            dismiss();
            change.run();
        });
        secondary.setText(R.string.pad_replay_clip);
        secondary.setOnClickListener(v -> {
            dismiss();
            player.setPositionMs(0);
            player.setPlayWhenReady(true);
        });
        return true;
    }
    private final Runnable clearPreview = new Runnable() {
        @Override public void run() {
            if (player == null || !matchesNeighbor(player.getVideo())) {
                cancelSlide();
            } else {
                if (pendingLabel == null) {
                    pendingLabel = label(15);
                    pendingLabel.setText(R.string.touch_short_wait);
                    pendingLabel.setBackgroundColor(0xcc151519);
                    host.touchOverlay().addView(pendingLabel,new LayoutParams(-2,-2,Gravity.CENTER));
                }
                if (android.os.SystemClock.elapsedRealtime() >= previewDeadline) {
                    pendingLabel.setText(R.string.tablet_retry);
                    pendingLabel.setOnClickListener(v -> {
                        boolean retry = player != null && matchesNeighbor(player.getVideo());
                        cancelSlide();
                        if (retry) player.restartEngine();
                    });
                } else postDelayed(this, 150);
            }
        }
    };

    void dragShort(Video video, float dy) {
        if (getHeight() == 0 || !valid(video) || host.isFinishing()) return;
        if (origin == null) {
            if (TabletTheme.duration(this, 1) == 0) return;
            page = player.getView();
            if (page == null) return;
            origin = video;
            forward = dy >= 0;
        }
        if (forward != (dy < 0)) {
            forward = dy < 0;
            neighbor = com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers
                    .VideoLoaderController.adjacentShort(video, forward);
            if (preview == null) {
                preview = new ImageView(host);
                preview.setBackgroundColor(0xff000000);
                preview.setScaleType(getHeight() > getWidth()
                        ? ImageView.ScaleType.CENTER_CROP : ImageView.ScaleType.FIT_CENTER);
                preview.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
                host.touchOverlay().addView(preview, new LayoutParams(-1,-1));
            }
            preview.setVisibility(neighbor == null ? GONE : VISIBLE);
            if (neighbor != null) {
                android.graphics.Bitmap first = frames.get(neighbor.videoId);
                com.bumptech.glide.Glide.with(preview).load(first != null ? (Object)first : neighbor.getCardImageUrl())
                        .dontAnimate().into(preview);
            }
        }
        float distance = Math.min(getHeight(), Math.abs(dy));
        // Resist dragging beyond the loaded list while still allowing pagination.
        if (neighbor == null) distance = Math.min(dp(64), distance * .2f);
        offsetPage(forward ? -distance : distance);
    }

    private void offsetPage(float offset) {
        page.setTranslationY(offset);
        setTranslationY(offset);
        preview.setTranslationY(offset + (forward ? getHeight() : -getHeight()));
    }

    void finishSlide(Runnable change) {
        if (change != null) feedback();
        if (origin == null) {
            if (change != null) change.run();
            return;
        }
        boolean commit = change != null && neighbor != null;
        float target = commit ? (forward ? -getHeight() : getHeight()) : 0;
        float remaining = Math.abs(target - getTranslationY()) / Math.max(1,getHeight());
        settling = android.animation.ValueAnimator.ofFloat(getTranslationY(), target);
        settling.setDuration(TabletTheme.duration(this, 110 + Math.round(130 * remaining)));
        settling.setInterpolator(new android.view.animation.DecelerateInterpolator());
        settling.addUpdateListener(a -> offsetPage((float) a.getAnimatedValue()));
        settling.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator animation) {
                if (settling != animation) return;
                settling = null;
                boolean proceed = change != null && valid(origin);
                if (commit && proceed) {
                    page.setTranslationY(0);
                    setTranslationY(0);
                    // Cover the outgoing frame briefly while the single player switches sources.
                    previewDeadline = android.os.SystemClock.elapsedRealtime() + 6000;
                    postDelayed(clearPreview, 600);
                } else cancelSlide();
                if (proceed) change.run();
            }
        });
        settling.start();
    }

    void beginTouch() {
        // Finish a released swipe before selecting the origin of a rapid second swipe.
        if (settling != null) settling.end();
        cancelSlide();
    }

    void cancelSlide() {
        removeCallbacks(clearPreview);
        if (pendingLabel != null && pendingLabel.getParent() instanceof ViewGroup)
            ((ViewGroup)pendingLabel.getParent()).removeView(pendingLabel);
        pendingLabel = null;
        if (settling != null) {
            android.animation.ValueAnimator animation = settling;
            settling = null;
            animation.cancel();
        }
        if (page != null) page.setTranslationY(0);
        setTranslationY(0);
        if (preview != null && preview.getParent() instanceof ViewGroup) {
            ((ViewGroup) preview.getParent()).removeView(preview);
        }
        preview = null;
        page = null;
        origin = neighbor = null;
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w,h,oldW,oldH);
        if (origin != null) cancelSlide();
    }

    boolean hits(MotionEvent e) {
        if (getVisibility() != VISIBLE) return false;
        if (prompt.isShown()) return true;
        Rect bounds = new Rect();
        return progress.isShown() && progress.getGlobalVisibleRect(bounds)
                && bounds.contains((int)e.getX(),(int)e.getY());
    }

    boolean prompt(Video next,Runnable play) {
        if (player == null || !player.isResumed() || host.isInPipMode() || !isShown()
                || player.isSuggestionsShown() || FloatingVideo.active(player)) return false;
        if (play != null && !host.getSharedPreferences("tablet_ui",0).getBoolean("countdown",true)) return false;
        current = player.getVideo();
        ended = play == null;
        advance = play;
        deadline = android.os.SystemClock.elapsedRealtime()+5000;
        player.showControls(false);
        player.setPlayWhenReady(false);
        headline.setText(ended ? host.getString(R.string.pad_last_short) : next.getTitle());
        primary.setText(ended ? host.getString(R.string.pad_replay_clip) : host.getString(R.string.pad_next_in,5));
        secondary.setText(ended ? R.string.tablet_back : android.R.string.cancel);
        primary.setOnClickListener(v -> {
            if (ended) {
                dismiss();
                player.setPositionMs(0);
                player.setPlayWhenReady(true);
            } else playNext();
        });
        secondary.setOnClickListener(v -> {
            boolean exit = ended;
            dismiss();
            if (exit) host.finishReally();
            else player.showControls(true);
        });
        prompt.setVisibility(VISIBLE);
        prompt.announceForAccessibility(headline.getText());
        return true;
    }

    void pauseCountdown(boolean backgroundPlayback) {
        if (advance == null) return;
        if (!backgroundPlayback) {
            if (pausedRemaining < 0) pausedRemaining = Math.max(0,deadline-android.os.SystemClock.elapsedRealtime());
            prompt.setVisibility(GONE);
            return;
        }
        Runnable action = advance;
        dismiss();
        if (player != null && player.getVideo() == current && !player.isPlaying()) action.run();
    }

    private void playNext() {
        Runnable action = advance;
        dismiss();
        if (action != null && valid(current)) action.run();
    }

    void dismiss() {
        pausedRemaining = -1;
        advance = null;
        ended = false;
        prompt.setVisibility(GONE);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        frames.clear();
        cancelSlide();
        dismiss();
        super.onDetachedFromWindow();
    }
}
