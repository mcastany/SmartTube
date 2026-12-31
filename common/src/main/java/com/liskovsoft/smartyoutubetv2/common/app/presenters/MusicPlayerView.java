package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.liskovsoft.smartyoutubetv2.common.R;

/** Persistent audio controls, with a square sleeve beside the controls on wide screens. */
final class MusicPlayerView extends LinearLayout {
    private final OfflinePlayer host;
    private final ImageView sleeve;
    private final LinearLayout body, panel, controls, modes;
    private final TextView title, artist, elapsed, total, quality, speed;
    private final ImageButton play, previous, next, shuffle, repeat, favorite, sleep;
    private final SeekBar seek;
    private boolean scrubbing;
    private final Runnable tick = this::refresh;
    private static final int ACCENT = 0xffff9691;

    MusicPlayerView(OfflinePlayer activity) {
        super(activity);
        host = activity;
        setOrientation(VERTICAL);
        setClickable(true);
        setPadding(dp(12),dp(8),dp(12),dp(10));
        LinearLayout top = row();
        top.setMinimumHeight(dp(52));
        addView(top,-1,-2);
        button(top,R.drawable.player_down,R.string.music_minimize,48,host::minimize);
        quality = text(16,0xffeeeeee);
        quality.setMaxLines(2);
        top.addView(quality,new LayoutParams(0,-2,1));
        button(top,R.drawable.player_more,R.string.music_options,48,host::audioOptions);
        body = row();
        addView(body,new LayoutParams(-1,0,1));
        sleeve = new ImageView(host);
        sleeve.setScaleType(ImageView.ScaleType.CENTER_CROP);
        sleeve.setBackground(round(0xff19191b,18));
        sleeve.setClipToOutline(true);
        sleeve.setElevation(dp(6));
        body.addView(sleeve,1,1);
        ScrollView scroll = new ScrollView(host);
        scroll.setFillViewport(true);
        body.addView(scroll,new LayoutParams(-1,0,1));
        panel = new LinearLayout(host);
        panel.setOrientation(VERTICAL);
        panel.setGravity(Gravity.CENTER);
        scroll.addView(panel,-1,-2);
        title = text(23,Color.WHITE);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setMaxLines(2);
        panel.addView(title,-1,-2);
        artist = text(15,0xffdddddf);
        artist.setPadding(0,dp(4),0,dp(12));
        panel.addView(artist,-1,-2);
        seek = new SeekBar(host);
        seek.setLayoutDirection(LAYOUT_DIRECTION_LTR);
        seek.setMax(10000);
        seek.setProgressTintList(ColorStateList.valueOf(ACCENT));
        seek.setThumbTintList(ColorStateList.valueOf(ACCENT));
        seek.setContentDescription(host.getString(R.string.pad_position));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar bar) { scrubbing=true; }
            public void onProgressChanged(SeekBar bar,int progress,boolean user) {
                if (!user || !host.isEngineInitialized()) return;
                long position = Math.max(0,host.getDurationMs())*progress/10000;
                elapsed.setText(time(position));
                if (!scrubbing) host.setPositionMs(position);
            }
            public void onStopTrackingTouch(SeekBar bar) {
                if (scrubbing && host.isEngineInitialized()) host.setPositionMs(Math.max(0,host.getDurationMs())*bar.getProgress()/10000);
                scrubbing=false;
            }
        });
        panel.addView(seek,-1,dp(48));
        LinearLayout times=row();
        times.setPadding(dp(16),0,dp(16),0);
        elapsed=text(13,0xffdddddf);
        total=text(13,0xffdddddf);
        times.addView(elapsed);
        times.addView(new View(host),new LayoutParams(0,1,1));
        times.addView(total);
        panel.addView(times,-1,-2);
        controls=row();
        addControls(controls,90);
        modes=row();
        modes.setVisibility(GONE);
        panel.addView(modes,-1,dp(48));
        shuffle=button(controls,R.drawable.music_shuffle,R.string.audio_shuffle,48,host::toggleShuffle);
        previous=button(controls,android.R.drawable.ic_media_previous,R.string.action_previous,54,()->host.move(-1));
        play=button(controls,R.drawable.player_pause,R.string.tablet_pause,68,()->host.setPlayWhenReady(!host.getPlayWhenReady()));
        play.setBackground(round(ACCENT,40));
        play.setColorFilter(0xff211518);
        next=button(controls,android.R.drawable.ic_media_next,R.string.action_next,54,()->host.move(1));
        repeat=button(controls,R.drawable.music_repeat,R.string.audio_repeat,48,host::toggleRepeat);
        LinearLayout tools=row();
        addControls(tools,56);
        favorite=button(tools,android.R.drawable.btn_star_big_on,R.string.music_favorite,52,host::toggleFavorite);
        sleep=button(tools,android.R.drawable.ic_lock_idle_alarm,R.string.player_sleep_timer,52,host::sleepMenu);
        speed=text(15,Color.WHITE);
        speed.setContentDescription(host.getString(R.string.ux_speed));
        speed.setOnClickListener(v -> host.chooseSpeed());
        speed.setFocusable(true);
        tools.addView(speed,dp(64),dp(48));
        button(tools,R.drawable.player_queue,R.string.action_playback_queue,52,host::queueMenu);
        setVisibility(GONE);
    }

    private void addControls(LinearLayout row,int height){
        HorizontalScrollView viewport=new HorizontalScrollView(host);
        viewport.setFillViewport(true);
        viewport.addView(row,-2,-1);
        panel.addView(viewport,-1,dp(height));
    }

    private void fitControls(int available){
        boolean narrow=available<dp(272);
        if(narrow==(shuffle.getParent()==modes))return;
        LinearLayout source=narrow?controls:modes;
        LinearLayout target=narrow?modes:controls;
        source.removeView(shuffle);
        source.removeView(repeat);
        target.addView(shuffle,0);
        target.addView(repeat);
        modes.setVisibility(narrow?VISIBLE:GONE);
    }

    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
    private LinearLayout row() {
        LinearLayout row=new LinearLayout(host);
        row.setGravity(Gravity.CENTER);
        row.setLayoutDirection(LAYOUT_DIRECTION_LTR);
        return row;
    }
    private GradientDrawable round(int color,int radius) {
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }
    private TextView text(int size,int color) {
        TextView view=new TextView(host);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER);
        view.setMaxLines(1);
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }
    private ImageButton button(LinearLayout row,int icon,int label,int size,Runnable click) {
        ImageButton b=new ImageButton(host,null,android.R.attr.borderlessButtonStyle);
        b.setImageResource(icon);
        b.setContentDescription(host.getString(label));
        b.setColorFilter(Color.WHITE);
        b.setPadding(dp(11),dp(11),dp(11),dp(11));
        b.setScaleType(ImageView.ScaleType.FIT_CENTER);
        b.setOnClickListener(v -> { if (host.isEngineInitialized()) { click.run(); refresh(); } });
        row.addView(b,dp(size),dp(size));
        return b;
    }
    private int layoutWidth=-1,layoutHeight=-1;
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int w=MeasureSpec.getSize(widthSpec),h=MeasureSpec.getSize(heightSpec);
        // Move mode buttons before LinearLayout measures the transport row.
        if(w!=layoutWidth || h!=layoutHeight){
            layoutWidth=w;
            layoutHeight=h;
            arrange(w,h);
        }
        super.onMeasure(widthSpec,heightSpec);
    }

    private void arrange(int w,int h){
        boolean wide = w > h && w >= dp(550);
        body.setOrientation(wide ? HORIZONTAL : VERTICAL);
        int outer = wide ? Math.max(0,(w-dp(1040))/2) : 0;
        body.setPadding(outer,0,outer,0);
        int size = Math.max(dp(72),Math.min(dp(460),wide ? Math.min(w*42/100,h-dp(104)) : Math.min(w-dp(68),h-dp(w<dp(296)?474:402))));
        LayoutParams art=new LayoutParams(size,size);
        if (wide) art.rightMargin=dp(18); else art.bottomMargin=dp(8);
        sleeve.setLayoutParams(art);
        body.getChildAt(1).setLayoutParams(wide ? new LayoutParams(0,-1,1) : new LayoutParams(-1,0,1));
        int available=wide ? w-size-dp(42)-2*outer : w-dp(24);
        fitControls(available);
        int pad=Math.max(0,(available-dp(484))/2);
        panel.setPadding(pad,dp(8),pad,dp(8));
    }
    void bind(String key,Drawable cover,MusicTags tags) {
        scrubbing=false;
        sleeve.setImageDrawable(cover);
        int top=0xff37323e;
        if (cover instanceof android.graphics.drawable.BitmapDrawable) {
            android.graphics.Bitmap image=((android.graphics.drawable.BitmapDrawable)cover).getBitmap();
            if (image.getConfig()!=null && !"HARDWARE".equals(image.getConfig().name())) {
                int pixel=image.getPixel(image.getWidth()/2,image.getHeight()/2);
                top=Color.rgb(24+Color.red(pixel)/3,22+Color.green(pixel)/3,28+Color.blue(pixel)/3);
            }
        }
        setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{top,0xff111115}));
        String rate=host.getSharedPreferences("offline",0).getString(key+".audioLanguage","");
        quality.setText(audioQuality=host.getString(R.string.audio_tab)+(rate.isEmpty() ? "" : "  ·  "+rate));
        updateTags(tags);
        updateNavigation();
        setVisibility(VISIBLE);
        refresh();
    }
    void updateTags(MusicTags tags) {
        title.setText(tags.title);
        artist.setText(tags.artist+(tags.album.isEmpty() ? "" : "  ·  "+tags.album));
    }
    void updateNavigation() {
        previous.setEnabled(host.hasAdjacent(-1));
        next.setEnabled(host.hasAdjacent(1));
        previous.setAlpha(previous.isEnabled()?1f:.3f);
        next.setAlpha(next.isEnabled()?1f:.3f);
    }
    private String time(long millis) { return DateUtils.formatElapsedTime(Math.max(0,millis)/1000); }
    private CharSequence audioQuality;
    void refresh() {
        removeCallbacks(tick);
        if (getVisibility()!=VISIBLE || !host.isEngineInitialized() || getWindowVisibility()!=VISIBLE) return;
        long duration=host.getDurationMs();
        if (!scrubbing) {
            seek.setEnabled(duration>0);
            seek.setProgress(duration>0 ? (int)(10000L*host.getPositionMs()/duration) : 0);
            elapsed.setText(time(host.getPositionMs()));
        }
        String upcoming=duration>0 && duration-host.getPositionMs()<=10000?host.upcoming():"";
        String timer=host.sleepLabel();
        CharSequence status=timer.isEmpty()?(upcoming.isEmpty()?audioQuality:upcoming):
                upcoming.isEmpty()?timer:timer+"\n"+upcoming;
        quality.setText(status);
        sleep.setContentDescription(timer.isEmpty()?host.getString(R.string.player_sleep_timer):timer);
        total.setText(time(duration));
        boolean playing=host.getPlayWhenReady();
        play.setImageResource(playing ? R.drawable.player_pause : R.drawable.player_play);
        play.setContentDescription(host.getString(playing ? R.string.tablet_pause : R.string.tablet_play));
        speed.setText(new java.text.DecimalFormat("0.##").format(host.getSpeed())+"×");
        tint(shuffle,host.shuffled());
        tint(repeat,host.repeating());
        tint(sleep,host.sleeping());
        tint(favorite,host.favorite());
        favorite.setContentDescription(host.getString(favorite.isSelected() ? R.string.music_unfavorite : R.string.music_favorite));
        postDelayed(tick,500);
    }
    private void tint(ImageButton button,boolean enabled) {
        if(button.isSelected()!=enabled){
            if(enabled){
                GradientDrawable highlight=round(0xff563237,24);
                highlight.setStroke(dp(2),ACCENT);
                button.setBackground(highlight);
            }else button.setBackground(null);
            button.setPadding(dp(11),dp(11),dp(11),dp(11));
        }
        button.setSelected(enabled);
        if(button==repeat || button==shuffle || button==sleep){
            button.setAlpha(enabled?1f:.82f);
            if(android.os.Build.VERSION.SDK_INT>=30)
                button.setStateDescription(host.getString(enabled?R.string.pad_normalize_on:R.string.tablet_off));
        }
        button.setColorFilter(enabled ? ACCENT : 0xffc7c7cd);
    }
    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (host!=null) refresh();
    }
    @Override protected void onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow(); }
}
