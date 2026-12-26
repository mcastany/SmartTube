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
    private final LinearLayout author, prompt;
    private final TextView name, headline, finishTime;
    private final Button follow, primary, secondary;
    private final SeekBar progress;
    private final Button mute, rate;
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
        finishTime = label(15);
        finishTime.setBackgroundColor(0x99151518);
        finishTime.setVisibility(GONE);
        LayoutParams clock = new LayoutParams(-2,-2,Gravity.TOP | Gravity.START);
        clock.setMargins(dp(20),dp(20),dp(20),0);
        addView(finishTime,clock);
        author = new LinearLayout(host);
        author.setGravity(Gravity.CENTER_VERTICAL);
        author.setBackgroundColor(0xa6101015);
        name = label(16);
        name.setMinHeight(dp(48));
        name.setGravity(Gravity.CENTER_VERTICAL);
        name.setMaxLines(1);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setOnClickListener(v -> player.shortAction(R.id.action_channel));
        author.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        Button comments = button(author);
        comments.setMinWidth(dp(48));
        comments.setMinimumWidth(dp(48));
        comments.setContentDescription(host.getString(R.string.open_comments));
        android.graphics.drawable.Drawable bubble = androidx.core.content.ContextCompat.getDrawable(host,R.drawable.action_chat).mutate();
        bubble.setBounds(0,0,dp(24),dp(24));
        androidx.core.graphics.drawable.DrawableCompat.setTint(bubble,comments.getCurrentTextColor());
        comments.setCompoundDrawables(bubble,null,null,null);
        comments.setOnClickListener(v -> player.shortAction(R.id.action_chat));
        rate = button(author);
        rate.setContentDescription(host.getString(R.string.video_speed));
        rate.setOnClickListener(v -> player.chooseSpeed());
        mute = button(author);
        mute.setOnClickListener(v -> {
            player.toggleShortMute();
        });
        follow = button(author);
        follow.setOnClickListener(v -> player.shortAction(R.id.action_subscribe));
        LayoutParams bottom = new LayoutParams(-1,-2,Gravity.BOTTOM);
        bottom.setMargins(dp(20),0,dp(20),dp(48));
        addView(author,bottom);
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
        author.setVisibility(GONE);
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
            finishTime.setVisibility(GONE);
            author.setVisibility(GONE);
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
        boolean clock = video != null && !shorts && !video.isLive && !player.isSuggestionsShown()
                && player.isOverlayShown() && player.getDurationMs() > 0 && getWidth() > dp(910);
        finishTime.setVisibility(clock ? VISIBLE : GONE);
        if (clock) {
            long time = System.currentTimeMillis() + Math.round((player.getDurationMs()-player.getPositionMs())
                    /Math.max(.1d,player.getSpeed()));
            String value = host.getString(R.string.pad_finish_time,android.text.format.DateFormat.getTimeFormat(host)
                    .format(new java.util.Date(time)));
            if (!value.contentEquals(finishTime.getText())) finishTime.setText(value);
        }
        author.setVisibility(shorts && !ended && !player.isOverlayShown() ? VISIBLE : GONE);
        progress.setVisibility(shorts && !ended && !player.isOverlayShown() ? VISIBLE : GONE);
        if (shorts) {
            android.content.SharedPreferences prefs = host.getSharedPreferences("tablet_ui",0);
            if (!prefs.getBoolean("shortsIntro",false) && TouchControls.enabled(host,"shortSwipe") && !ended) {
                prefs.edit().putBoolean("shortsIntro",true).apply();
                Toast.makeText(host,R.string.pad_swipe_hint,Toast.LENGTH_LONG).show();
            }
            long length = player.getDurationMs();
            String speed = player.getSpeed()+"×";
            if (!speed.contentEquals(rate.getText())) rate.setText(speed);
            String sound = host.getString(player.getVolume() == 0 ? R.string.pad_unmute : R.string.pad_mute);
            if (!sound.contentEquals(mute.getText())) mute.setText(sound);
            if (!scrubbing) progress.setProgress(length > 0 ? (int)(1000L*player.getPositionMs()/length) : 0);
            follow.setVisibility(video.channelId == null ? GONE : VISIBLE);
            String title = video.getAuthor();
            if (title == null || title.isEmpty()) title = video.channelId;
            if (!android.text.TextUtils.equals(name.getText(),title)) name.setText(title);
            int action = player.getButtonState(R.id.action_subscribe) == PlayerUI.BUTTON_ON ?
                    R.string.subscribed_to_channel : R.string.action_subscribe;
            if (!host.getString(action).contentEquals(follow.getText())) follow.setText(action);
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

    void slide(boolean forward) {
        feedback();
        View surface = host.findViewById(R.id.surface_root);
        if (surface == null) return;
        surface.animate().cancel();
        surface.setTranslationY(dp(forward ? 84 : -84));
        surface.animate().translationY(0).setDuration(TabletTheme.duration(surface,220)).start();
    }

    boolean hits(MotionEvent e) {
        if (getVisibility() != VISIBLE) return false;
        if (prompt.isShown()) return true;
        Rect bounds = new Rect();
        if (progress.isShown() && progress.getGlobalVisibleRect(bounds) && bounds.contains((int)e.getX(),(int)e.getY())) return true;
        return author.isShown() && author.getGlobalVisibleRect(bounds) && bounds.contains((int)e.getX(),(int)e.getY());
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
        dismiss();
        super.onDetachedFromWindow();
    }
}
