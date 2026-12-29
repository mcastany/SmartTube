package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerUI;
import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.common.R;

import java.text.DecimalFormat;
import java.util.List;

/** Touch-only overlay. The center group is laid out independently of both edge bars. */
public final class TabletTransport extends FrameLayout {
    public interface Controls {
        boolean isEngineInitialized();
        Video getVideo();
        boolean getPlayWhenReady();
        void setPlayWhenReady(boolean play);
        long getDurationMs();
        long getPositionMs();
        long bufferedMs();
        void setPositionMs(long position);
        float getSpeed();
        void chooseSpeed();
        void chooseCaptions();
        boolean isOverlayShown();
        void touchActivity();
        int getButtonState(int id);
        void leavePlayer();
        void openPip();
        default boolean hasCaptions() { return true; }
        default boolean hasPip() { return true; }
        default boolean hasAdjacent(int direction) { return false; }
        default boolean move(int direction) { return false; }
        default boolean offline() { return false; }
        default boolean audioOnly() { return false; }
        default List<Video> chapters() { return java.util.Collections.emptyList(); }
        default void shortAction(int id) {}
        default void openTimeline() {}
        default void openQueue() {}
        default void openMenu() {}
        default void toggleVideoArea() {}
    }

    private final Activity host;
    private final Controls player;
    private final LinearLayout header, center, footer, actions, status;
    private final TextView previous, next, title, author, play, back, forward, time, chapter, speed, captions, pip;
    private final TextView like, save, download, queue, screen, rotate;
    private final SeekBar seek;
    private final DecimalFormat rate = new DecimalFormat("0.##");
    private final Runnable tick = this::update;
    private Video scrubTarget;
    private boolean split;
    private int step;
    private static final int RANGE = 100000;

    public TabletTransport(Activity activity, Controls fragment) {
        super(activity);
        host = activity;
        player = fragment;
        setVisibility(GONE);
        setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xb8050914,0x00050914,0x00050914,0x00050914,0xd8030812}));

        header = row(Gravity.TOP);
        TextView down = button(header,R.drawable.player_down,player.offline() ? R.string.tablet_downloads : R.string.tablet_minimize,50,player::leavePlayer);
        if (!player.offline()) down.setOnLongClickListener(v -> player.audioOnly());
        LinearLayout metadata = new LinearLayout(host);
        metadata.setOrientation(LinearLayout.VERTICAL);
        metadata.setPadding(dp(12),0,dp(8),0);
        header.addView(metadata,new LinearLayout.LayoutParams(0,-2,1));
        title = text(metadata,20);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        author = text(metadata,15);
        author.setTextColor(0xddffffff);
        metadata.setMinimumHeight(dp(50));
        metadata.setGravity(Gravity.CENTER_VERTICAL);
        if (!player.offline()) metadata.setOnClickListener(v -> player.shortAction(R.id.action_channel));
        LinearLayout tools = new LinearLayout(host);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        tools.setBackground(glass());
        header.addView(tools);
        rotate = button(tools,R.drawable.player_rotate,R.string.player_rotate_screen,48,() -> {
            boolean landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
            host.setRequestedOrientation(landscape ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    : ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
            syncRotation();
            android.widget.Toast.makeText(host,R.string.touch_rotation_locked,android.widget.Toast.LENGTH_SHORT).show();
        });
        rotate.setOnLongClickListener(v -> {
            host.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
            syncRotation();
            android.widget.Toast.makeText(host,R.string.touch_orientation_auto,android.widget.Toast.LENGTH_SHORT).show();
            return true;
        });
        pip = button(tools,R.drawable.player_pip,R.string.tablet_mini,48,player::openPip);
        captions = button(tools,R.drawable.player_cc,R.string.subtitle_category_title,48,player::chooseCaptions);
        speed = button(tools,0,R.string.video_speed,0,player::chooseSpeed);
        if (!player.offline()) button(tools,R.drawable.player_settings,R.string.pad_player_settings,48,
                () -> player.shortAction(R.id.lb_control_high_quality));
        if (!player.offline()) button(tools,R.drawable.player_more,R.string.context_menu,48,player::openMenu);

        center = row(Gravity.CENTER);
        center.setLayoutDirection(LAYOUT_DIRECTION_LTR);
        previous = button(center,android.R.drawable.ic_media_previous,R.string.action_previous,48,() -> player.move(-1));
        back = jump(false);
        play = button(center,R.drawable.player_pause,R.string.tablet_pause,88,() -> {
            player.setPlayWhenReady(!player.getPlayWhenReady());
            syncPlay();
        });
        forward = jump(true);
        next = button(center,android.R.drawable.ic_media_next,R.string.action_next,48,() -> player.move(1));
        previous.setVisibility(GONE);
        next.setVisibility(GONE);

        footer = row(Gravity.BOTTOM);
        footer.setOrientation(LinearLayout.VERTICAL);
        status = new LinearLayout(host);
        status.setGravity(Gravity.CENTER_VERTICAL);
        footer.addView(status,new LinearLayout.LayoutParams(-1,dp(48)));
        time = text(status,15);
        time.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        time.setTextDirection(TEXT_DIRECTION_LTR);
        chapter = button(status,R.drawable.player_chapters,R.string.chapters,0,player::openTimeline);
        seek = new SeekBar(host);
        seek.setContentDescription(host.getString(R.string.pad_position));
        seek.setMax(RANGE);
        seek.setLayoutDirection(LAYOUT_DIRECTION_LTR);
        seek.setPadding(dp(8),0,dp(8),0);
        seek.setProgressTintList(ColorStateList.valueOf(0xffff424b));
        seek.setThumbTintList(ColorStateList.valueOf(0xffff424b));
        seek.setSecondaryProgressTintList(ColorStateList.valueOf(0xaaffffff));
        seek.setProgressBackgroundTintList(ColorStateList.valueOf(0x55ffffff));
        footer.addView(seek,new LinearLayout.LayoutParams(-1,dp(48)));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar bar) { scrubTarget = player.getVideo(); }
            public void onProgressChanged(SeekBar bar,int value,boolean user) {
                if (!user || !player.isEngineInitialized()) return;
                long duration = player.getDurationMs();
                if (duration <= 0) return;
                if (scrubTarget == null) player.setPositionMs(duration * value / RANGE);
                else showTime(duration * value / RANGE,duration);
            }
            public void onStopTrackingTouch(SeekBar bar) {
                if (scrubTarget != null && scrubTarget == player.getVideo() && player.isEngineInitialized()
                        && player.getDurationMs() > 0 && !cancelled)
                    player.setPositionMs(player.getDurationMs() * bar.getProgress() / RANGE);
                scrubTarget = null;
            }
        });

        actions = new LinearLayout(host);
        footer.addView(actions,new LinearLayout.LayoutParams(-1,-2));
        like = button(actions,R.drawable.player_like,R.string.action_like,0,() -> player.shortAction(R.id.action_thumbs_up));
        save = button(actions,R.drawable.player_save,R.string.pad_player_save,0,() -> player.shortAction(R.id.action_playlist_add));
        download = button(actions,R.drawable.player_download,R.string.tablet_save,0,() -> OfflineVideos.save(host,player.getVideo()));
        actions.addView(new View(host),new LinearLayout.LayoutParams(0,1,1));
        queue = button(actions,R.drawable.player_queue,R.string.pad_up_next,0,player::openQueue);
        screen = button(actions,R.drawable.player_collapse,R.string.pad_open_split,50,player::toggleVideoArea);
        if (player.offline()) actions.setVisibility(GONE);
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private LinearLayout row(int gravity) {
        LinearLayout row = new LinearLayout(host);
        row.setGravity(Gravity.CENTER_VERTICAL);
        addView(row,new LayoutParams(gravity == Gravity.CENTER ? -2 : -1,-2,gravity));
        return row;
    }

    private GradientDrawable glass() {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xa60d121c);
        bg.setCornerRadius(dp(60));
        bg.setStroke(dp(1),0x18ffffff);
        return bg;
    }

    private TextView text(LinearLayout parent,int sp) {
        TextView label = new TextView(host);
        label.setTextSize(sp);
        label.setTextColor(0xffffffff);
        label.setSingleLine();
        label.setEllipsize(TextUtils.TruncateAt.END);
        parent.addView(label);
        return label;
    }

    private TextView button(LinearLayout parent,int icon,int description,int size,Runnable click) {
        TextView b = text(parent,15);
        b.setGravity(Gravity.CENTER);
        b.setMinWidth(dp(48));
        b.setContentDescription(host.getString(description));
        b.setFocusable(false);
        b.setOnClickListener(v -> {
            if (player.isEngineInitialized() && player.getVideo() != null) click.run();
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size == 0 ? -2 : dp(size),dp(size == 0 ? 50 : size));
        if (parent == actions && parent.getChildCount() > 1) params.setMarginStart(dp(6));
        if (size == 88) params.setMargins(dp(20),0,dp(20),0);
        b.setLayoutParams(params);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44ffffff),
                parent == header || parent == center || parent == actions || icon == R.drawable.player_chapters ? glass() : null,glass()));
        if (size == 0) {
            b.setPadding(dp(12),0,dp(12),0);
            b.setCompoundDrawablePadding(dp(8));
        }
        if (icon != 0) icon(b,icon,size == 88 ? 38 : 24);
        return b;
    }

    private void icon(TextView b,int id,int size) {
        if (Integer.valueOf(id).equals(b.getTag())) return;
        b.setTag(id);
        Drawable drawable = ContextCompat.getDrawable(host,id).mutate();
        drawable.setBounds(0,0,dp(size),dp(size));
        b.setCompoundDrawablesRelative(drawable,null,null,null);
        if (b.getLayoutParams().width > 0) {
            int pad = (b.getLayoutParams().width-dp(size))/2;
            b.setPadding(pad,0,pad,0);
        }
    }

    private TextView jump(boolean ahead) {
        TextView b = button(center,0,ahead ? R.string.pad_player_forward : R.string.pad_player_back,64,() -> {
            long length = player.getDurationMs();
            if (length > 0) player.setPositionMs(Math.max(0,Math.min(length,player.getPositionMs() + (ahead ? step : -step)*1000L)));
        });
        b.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP,11);
        b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        b.setPadding(0,dp(4),0,0);
        Drawable arrow = ContextCompat.getDrawable(host,R.drawable.player_rewind).mutate();
        arrow.setAutoMirrored(true);
        b.setLayoutDirection(ahead ? LAYOUT_DIRECTION_RTL : LAYOUT_DIRECTION_LTR);
        android.graphics.drawable.LayerDrawable bg = new android.graphics.drawable.LayerDrawable(new Drawable[]{b.getBackground(),arrow});
        int inset = dp(15);
        bg.setLayerInset(1,inset,inset,inset,inset);
        b.setBackground(bg);
        return b;
    }

    private int measuredW, measuredH;

    @Override protected void onMeasure(int widthSpec,int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec), h = MeasureSpec.getSize(heightSpec);
        if (w != measuredW || h != measuredH) {
            measuredW = w;
            measuredH = h;
            adapt(w,h);
        }
        super.onMeasure(widthSpec,heightSpec);
    }

    private boolean pinned;

    void queueChanged() {
        boolean before = player.hasAdjacent(-1), after = player.hasAdjacent(1);
        previous.setVisibility(before ? VISIBLE : after ? INVISIBLE : GONE);
        next.setVisibility(after ? VISIBLE : before ? INVISIBLE : GONE);
        captions.setVisibility(player.hasCaptions() ? VISIBLE : GONE);
        if (getWidth() > 0) adapt(getWidth(),getHeight());
        requestLayout();
    }

    private void adapt(int w,int h) {
        int x = Math.min(dp(42),w/30), y = Math.min(dp(32),h/25);
        setPadding(x,y,x,y);
        boolean compact = w < dp(660)*Math.max(1,getResources().getConfiguration().fontScale);
        boolean phone = Math.min(w,h) < dp(480);
        title.setTextSize(compact ? 16 : 20);
        author.setTextSize(compact ? 13 : 15);
        int playSize = dp(phone ? 70 : 88);
        LinearLayout.LayoutParams main = (LinearLayout.LayoutParams)play.getLayoutParams();
        main.width = main.height = playSize;
        main.leftMargin = main.rightMargin = dp(phone ? 12 : 20);
        if (w < dp(360) && next.getVisibility() != GONE) main.leftMargin = main.rightMargin = 0;
        int padding = (playSize - dp(38))/2;
        play.setPadding(padding,0,padding,0);
        for (TextView jump : new TextView[]{back,forward}) {
            jump.getLayoutParams().width = jump.getLayoutParams().height = dp(phone ? 54 : 64);
            int inset = dp(phone ? 10 : 15);
            ((android.graphics.drawable.LayerDrawable)jump.getBackground()).setLayerInset(1,inset,inset,inset,inset);
        }
        speed.setVisibility(!player.offline() && w < dp(528) ? GONE : VISIBLE);
        captions.setVisibility(!player.hasCaptions() || !player.offline() && w < dp(438) ? GONE : VISIBLE);
        pip.setVisibility(!player.hasPip() || !player.offline() && w < dp(488) ? GONE : VISIBLE);
        chapter.setMaxHeight(dp(48));
        pinned = TabletPolicy.enabled(host) && getResources().getConfiguration().smallestScreenWidthDp < 600
                && !player.offline() && w < dp(600) && h < dp(340) && w > h;
        title.setVisibility(pinned ? GONE : VISIBLE);
        author.setVisibility(pinned ? GONE : VISIBLE);
        if (pinned) {
            captions.setVisibility(player.hasCaptions() && w >= dp(330) ? VISIBLE : GONE);
            pip.setVisibility(GONE);
            speed.setVisibility(GONE);
        }
        boolean shortLandscape = pinned || w >= dp(550) && h >= dp(300) && h < dp(390);
        if (shortLandscape && seek.getParent() == footer) {
            footer.removeView(seek);
            time.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
            status.addView(seek,1,new LinearLayout.LayoutParams(0,dp(48),1));
        } else if (!shortLandscape && seek.getParent() == status) {
            status.removeView(seek);
            time.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
            footer.addView(seek,1,new LinearLayout.LayoutParams(-1,dp(48)));
        }
        time.setTextSize(shortLandscape ? 13 : 15);
        chapter.setMaxWidth(shortLandscape ? w/4 : w/2);
        if (pinned && screen.getParent() == actions) {
            actions.removeView(screen);
            status.addView(screen,new LinearLayout.LayoutParams(dp(46),dp(46)));
        } else if (!pinned && screen.getParent() == status) {
            status.removeView(screen);
            actions.addView(screen,new LinearLayout.LayoutParams(dp(50),dp(50)));
        }
        actions.setVisibility(pinned || player.offline() || !shortLandscape && h < dp(phone ? 390 : 420) || w < dp(302) ? GONE : VISIBLE);
        header.setVisibility(!pinned && h < dp(216) ? GONE : VISIBLE);
        if (pinned) chapter.setVisibility(GONE);
        status.setVisibility(!shortLandscape && h < dp(310) ? GONE : VISIBLE);
        for (TextView b : new TextView[]{like,save,download,queue}) {
            b.setText(compact ? "" : b.getContentDescription());
            int pad = dp(compact ? 12 : 14);
            b.setPadding(pad,0,pad,0);
            b.setCompoundDrawablePadding(compact ? 0 : dp(8));
            b.setMaxWidth((w-2*x-dp(78))/4);
        }
    }

    public void show(boolean visible,boolean panel) {
        if (!visible) {
            scrubTarget = null;
            removeCallbacks(tick);
            setVisibility(GONE);
            return;
        }
        if (split != panel) {
            split = panel;
            icon(screen,split ? R.drawable.player_full : R.drawable.player_collapse,24);
            screen.setContentDescription(host.getString(split ? R.string.pad_player_full : R.string.pad_open_split));
        }
        if (getVisibility() != VISIBLE) {
            setVisibility(VISIBLE);
            update();
        } else syncPlay();
    }

    private void syncRotation() {
        boolean locked = host.getRequestedOrientation() != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
        if (rotate.isSelected() == locked) return;
        rotate.setSelected(locked);
        rotate.getCompoundDrawablesRelative()[0].setTint(locked ? 0xffff8279 : 0xffffffff);
        rotate.setContentDescription(host.getString(locked ? R.string.touch_rotation_locked : R.string.player_rotate_screen));
    }

    private void syncPlay() {
        syncRotation();
        boolean playing = player.getPlayWhenReady();
        int id = playing ? R.drawable.player_pause : R.drawable.player_play;
        if (Integer.valueOf(id).equals(play.getTag())) return;
        icon(play,id,38);
        play.setContentDescription(host.getString(playing ? R.string.tablet_pause : R.string.tablet_play));
    }

    private void update() {
        removeCallbacks(tick);
        if (getVisibility() != VISIBLE || !player.isEngineInitialized()) return;
        Video video = player.getVideo();
        if (video == null) return;
        syncPlay();
        set(title,video.getTitle());
        set(author,player.offline() ? video.author : video.getAuthor());
        set(speed,rate.format(player.getSpeed())+"×");
        int interval = host.getSharedPreferences("tablet_ui",0).getInt("seekSeconds",10);
        if (step != interval) {
            step = interval;
            for (TextView b : new TextView[]{back,forward}) {
                set(b,String.valueOf(step));
                b.setContentDescription(host.getString(b == back ? R.string.pad_player_back : R.string.pad_player_forward,step));
            }
        }
        if (!player.offline()) {
            selected(like,R.id.action_thumbs_up);
            selected(save,R.id.action_playlist_add);
        }
        selected(captions,R.id.lb_control_closed_captioning);
        long duration = player.getDurationMs();
        long position = Math.max(0,player.getPositionMs());
        seek.setEnabled(duration > 0);
        boolean clip = !player.offline() && (video.isShorts || video.belongsToShorts());
        queue.setVisibility(clip ? GONE : VISIBLE);
        screen.setVisibility(clip ? GONE : VISIBLE);
        download.setVisibility(clip ? GONE : VISIBLE);
        back.setVisibility(!clip && duration > 0 ? VISIBLE : INVISIBLE);
        forward.setVisibility(back.getVisibility());
        if (scrubTarget == null) {
            seek.setProgress(duration > 0 ? (int)(position*RANGE/duration) : 0);
            seek.setSecondaryProgress(duration > 0 ? (int)(Math.max(0,player.bufferedMs())*RANGE/duration) : 0);
            showTime(position,duration);
        }
        List<Video> chapters = player.chapters();
        chapter.setVisibility(clip || pinned || chapters.isEmpty() ? GONE : VISIBLE);
        if (!chapters.isEmpty()) {
            String name = host.getString(R.string.chapters);
            for (Video item : chapters)
                if (item.startTimeMs <= position && !TextUtils.isEmpty(item.title)) name = item.title;
            set(chapter,name);
            chapter.setContentDescription(host.getString(R.string.chapters)+" · "+name);
        }
        postDelayed(tick,400);
    }

    private void selected(TextView b,int id) {
        boolean on = player.getButtonState(id) == PlayerUI.BUTTON_ON;
        if (b.isSelected() == on) return;
        b.setSelected(on);
        b.getCompoundDrawablesRelative()[0].setTint(on ? 0xffff8279 : 0xffffffff);
    }

    private void showTime(long position,long duration) {
        String value = DateUtils.formatElapsedTime(Math.max(0,position)/1000);
        if (duration > 0) value += " / "+DateUtils.formatElapsedTime(duration/1000);
        if (duration > 0 && measuredH >= dp(390) && measuredW > dp(910) && player.getVideo() != null && !player.getVideo().isLive) {
            long end = System.currentTimeMillis() + Math.round((duration-position)/Math.max(.1d,player.getSpeed()));
            value += "   ·   "+host.getString(R.string.pad_finish_time,
                    android.text.format.DateFormat.getTimeFormat(host).format(new java.util.Date(end)));
        }
        set(time,value);
    }

    private void set(TextView view,CharSequence value) {
        if (!TextUtils.equals(view.getText(),value)) view.setText(value);
    }

    public boolean hasShortcut(int index) {
        if (!isShown()) return false;
        switch (index) {
            case 0: return download.isShown();
            case 1: return speed.isShown();
            case 2: return captions.isShown();
            case 9: return chapter.isShown();
            default: return false;
        }
    }

    public boolean hits(MotionEvent event) {
        if (!isShown()) return false;
        Rect bounds = new Rect();
        for (View row : new View[]{header,center,footer})
            if (row.getGlobalVisibleRect(bounds) && bounds.contains((int)event.getX(),(int)event.getY())) return true;
        return false;
    }

    private boolean cancelled;
    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        cancelled = event.getActionMasked() == MotionEvent.ACTION_CANCEL;
        boolean handled = super.dispatchTouchEvent(event);
        if (handled && !cancelled && player.isOverlayShown()
                && (event.getActionMasked() != MotionEvent.ACTION_MOVE || scrubTarget != null)) player.touchActivity();
        return handled;
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }
}
