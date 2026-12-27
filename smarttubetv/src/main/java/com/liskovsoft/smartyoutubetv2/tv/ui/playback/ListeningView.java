package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import android.graphics.Color;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.tv.R;

/** Reuses the foreground player's audio and queue while its video renderer is disabled. */
final class ListeningView extends LinearLayout {
    private final PlaybackFragment player;
    private final ImageView artwork;
    private final LinearLayout details;
    private final TextView title, author, time;
    private final Button toggle;
    private final SeekBar position;
    private final Runnable tick = this::refresh;
    private Video current;
    private boolean seeking;

    ListeningView(PlaybackActivity host, PlaybackFragment player, Runnable back) {
        super(host);
        this.player = player;
        setBackgroundColor(0xff111116);
        setClickable(true);
        setGravity(Gravity.CENTER);
        setPadding(dp(16),dp(10),dp(16),dp(10));
        artwork = new ImageView(host);
        artwork.setScaleType(ImageView.ScaleType.FIT_CENTER);
        addView(artwork);
        details = new LinearLayout(host);
        details.setOrientation(VERTICAL);
        details.setGravity(Gravity.CENTER);
        ScrollView scroll = new ScrollView(host);
        scroll.addView(details);
        scroll.setFillViewport(true);
        addView(scroll);
        title = label(20);
        author = label(15);
        author.setTextColor(0xffc7c7d0);
        position = new SeekBar(host);
        position.setMax(1000);
        position.setContentDescription(host.getString(R.string.pad_position));
        position.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar s) { seeking = true; }
            public void onStopTrackingTouch(SeekBar s) {
                if (current == player.getVideo() && player.getDurationMs()>0)
                    player.setPositionMs(player.getDurationMs()*s.getProgress()/1000);
                seeking = false;
            }
            public void onProgressChanged(SeekBar s,int value,boolean user) {}
        });
        details.addView(position,-1,dp(48));
        time = label(14);
        LinearLayout transport = line();
        button(transport,"−15",R.string.touch_back15,() -> seek(-15000));
        toggle = button(transport,"",R.string.tablet_play,() -> {
            player.setPlayWhenReady(!player.getPlayWhenReady());
            refresh();
        });
        button(transport,"+15",R.string.touch_ahead15,() -> seek(15000));
        LinearLayout options = line();
        button(options,null,R.string.video_speed,player::chooseSpeed);
        button(options,null,R.string.pad_up_next,player::openQueue);
        LinearLayout bottom = line();
        button(bottom,null,R.string.touch_video,back);
        button(bottom,null,R.string.pad_audio_mini,() -> { back.run(); host.minimize(true); });
    }

    private int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    private LinearLayout line() {
        LinearLayout line = new LinearLayout(getContext());
        details.addView(line,-1,-2);
        return line;
    }
    private TextView label(int size) {
        TextView view = new TextView(getContext());
        view.setTextColor(Color.WHITE);
        view.setTextSize(size);
        view.setMaxLines(2);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setGravity(Gravity.CENTER);
        details.addView(view,-1,-2);
        return view;
    }
    private Button button(LinearLayout line,String text,int label,Runnable action) {
        Button b = new Button(getContext(),null,android.R.attr.borderlessButtonStyle);
        b.setText(text == null ? getContext().getString(label) : text);
        b.setContentDescription(getContext().getString(label));
        b.setAllCaps(false);
        b.setTextColor(0xffffa69d);
        b.setMinHeight(dp(52));
        b.setOnClickListener(v -> { if (player.isEngineInitialized()) action.run(); });
        line.addView(b,new LayoutParams(0,-2,1));
        return b;
    }
    private void seek(long delta) {
        if (player.getDurationMs()>0)
            player.setPositionMs(Math.min(player.getDurationMs(),Math.max(0,player.getPositionMs()+delta)));
    }
    @Override protected void onMeasure(int widthSpec,int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec), h = MeasureSpec.getSize(heightSpec);
        boolean wide = w>h;
        setOrientation(wide ? HORIZONTAL : VERTICAL);
        LayoutParams art = (LayoutParams)artwork.getLayoutParams();
        art.width = wide ? w/3 : -1;
        art.height = wide ? -1 : Math.max(0,Math.min((w-dp(32))*9/16,h-dp(330)));
        LayoutParams body = (LayoutParams)getChildAt(1).getLayoutParams();
        body.width = wide ? 0 : -1;
        body.height = wide ? -1 : 0;
        body.weight = 1;
        super.onMeasure(widthSpec,heightSpec);
    }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); refresh(); }
    @Override protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        player.audioMini(false);
        super.onDetachedFromWindow();
    }
    private void refresh() {
        removeCallbacks(tick);
        if (!isAttachedToWindow()) return;
        postDelayed(tick,500);
        if (!player.isEngineInitialized() || player.getVideo() == null) return;
        player.audioMini(true);
        if (current != player.getVideo()) {
            current = player.getVideo();
            title.setText(current.getTitle());
            author.setText(current.getAuthor());
            Glide.with(artwork).load(current.getCardImageUrl()).override(960,540)
                    .placeholder(R.drawable.player_play).error(R.drawable.player_play).into(artwork);
        }
        long length = player.getDurationMs(), now = Math.max(0,player.getPositionMs());
        position.setEnabled(length>0);
        if (!seeking) position.setProgress(length>0 ? (int)(1000L*now/length) : 0);
        time.setText(length>0 ? getContext().getString(R.string.touch_user_time,DateUtils.formatElapsedTime(now/1000),
                DateUtils.formatElapsedTime(length/1000)) : DateUtils.formatElapsedTime(now/1000));
        toggle.setText(player.getPlayWhenReady() ? R.string.tablet_pause : R.string.tablet_play);
        toggle.setContentDescription(toggle.getText());
    }
}
