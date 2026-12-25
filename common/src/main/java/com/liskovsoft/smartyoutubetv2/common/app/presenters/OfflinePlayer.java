package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PictureInPictureParams;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import com.google.android.exoplayer2.*;
import com.google.android.exoplayer2.source.*;
import com.google.android.exoplayer2.ui.PlayerView;
import com.google.android.exoplayer2.upstream.DefaultDataSourceFactory;
import com.google.android.exoplayer2.util.MimeTypes;
import com.liskovsoft.smartyoutubetv2.common.R;
import java.io.File;

public final class OfflinePlayer extends Activity {
    private SimpleExoPlayer player;
    private PlayerView video;
    private LinearLayout toolbar;
    private String name;
    private boolean completed, resume = true;
    private Button speed;
    private boolean captions;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getTheme().applyStyle(R.style.TabletOverlay,true);
        getWindow().setStatusBarColor(0xff0c0c10);
        getWindow().setNavigationBarColor(0xff0c0c10);
        name = getIntent().getStringExtra("file");
        if (name == null || !name.matches("[a-zA-Z0-9_-]+[.]mp4")) { finish(); return; }
        File file = new File(OfflineVideos.folder(this), name);
        if (!file.isFile()) { fail(); return; }
        if (PlaybackPresenter.instance(this).getPlayer() != null
                && PlaybackPresenter.instance(this).getPlayer().isEngineInitialized())
            PlaybackPresenter.instance(this).getPlayer().setPlayWhenReady(false);
        FrameLayout root = new FrameLayout(this);
        video = new PlayerView(this);
        root.addView(video,new FrameLayout.LayoutParams(-1,-1));
        toolbar = new LinearLayout(this);
        toolbar.setBackgroundColor(0xc018181c);
        root.addView(toolbar,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP | Gravity.START));
        setContentView(root);
        player = ExoPlayerFactory.newSimpleInstance(this);
        video.setPlayer(player);
        DefaultDataSourceFactory factory = new DefaultDataSourceFactory(this,"SmartTube");
        MediaSource media = new ProgressiveMediaSource.Factory(factory).createMediaSource(Uri.fromFile(file));
        File sub = new File(file + ".vtt");
        if (!sub.exists()) sub = new File(file + ".ttml");
        action("←",R.string.tablet_downloads,this::finish);
        speed = action("1×",R.string.video_speed,this::chooseSpeed);
        if (sub.isFile()) {
            Format fmt = Format.createTextSampleFormat("local",sub.getName().endsWith(".ttml")
                    ? MimeTypes.APPLICATION_TTML : MimeTypes.TEXT_VTT,C.SELECTION_FLAG_DEFAULT,null);
            MediaSource subtitles = new SingleSampleMediaSource.Factory(factory)
                    .createMediaSource(Uri.fromFile(sub),fmt,C.TIME_UNSET);
            media = new MergingMediaSource(media,subtitles);
            captions = state != null && state.getBoolean("cc");
            Button cc = action("CC",R.string.subtitle_category_title,null);
            cc.setOnClickListener(v -> {captions = !captions; updateCaptions(cc);});
            updateCaptions(cc);
        }
        if (Build.VERSION.SDK_INT >= 26 && getPackageManager().hasSystemFeature("android.software.picture_in_picture")) {
            action("▣",R.string.tablet_mini, () -> {
                try {
                    if (enterPictureInPictureMode(new PictureInPictureParams.Builder().build())) return;
                } catch (IllegalStateException | IllegalArgumentException ignored) {}
                Toast.makeText(this,R.string.pad_pip_fail,Toast.LENGTH_SHORT).show();
            });
        }
        video.setControllerVisibilityListener(visibility -> toolbar.setVisibility(pip() ? View.GONE : visibility));
        GestureDetector gestures = new GestureDetector(this,new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) {return true;}
            @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                if (toolbar.isShown()) video.hideController(); else video.showController();
                return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e) {
                if (player == null) return true;
                long end = player.getDuration();
                long to = player.getCurrentPosition() + (e.getX() < video.getWidth()/2f ? -10000 : 10000);
                player.seekTo(Math.max(0,end > 0 ? Math.min(end,to) : to));
                video.showController();
                return true;
            }
        });
        video.setOnTouchListener((v,e) -> {gestures.onTouchEvent(e);return true;});
        player.addListener(new Player.EventListener() {
            @Override public void onPlayerError(ExoPlaybackException error) { fail(); }
            @Override public void onPlayerStateChanged(boolean playing, int value) {
                video.setKeepScreenOn(playing && value != Player.STATE_ENDED);
                if (value == Player.STATE_ENDED && !completed) {
                    completed = true;
                    getSharedPreferences("offline",0).edit().remove(name+".position")
                            .putLong(name+".completed",System.currentTimeMillis()).apply();
                    java.util.ArrayList<String> remaining = getIntent().getStringArrayListExtra("queue");
                    while (remaining != null && !remaining.isEmpty()) {
                        String next = remaining.remove(0);
                        if (!next.matches("[a-zA-Z0-9_-]+[.]mp4") || !new File(OfflineVideos.folder(OfflinePlayer.this),next).isFile()) continue;
                        startActivity(new android.content.Intent(OfflinePlayer.this,OfflinePlayer.class)
                                .putExtra("file",next).putExtra("speed",player.getPlaybackParameters().speed)
                                .putStringArrayListExtra("queue",remaining));
                        break;
                    }
                    finish();
                }
            }
        });
        int position = getSharedPreferences("offline",0).getInt(name+".position",0);
        if (state != null) {
            resume = state.getBoolean("resume",true);
            position = state.getInt("position",position);
            setSpeed(state.getFloat("speed",1f));
        } else setSpeed(getIntent().getFloatExtra("speed",1f));
        player.prepare(media);
        if (position > 0) player.seekTo(position);
    }

    private Button action(String title,int label,Runnable click) {
        Button button = new Button(this,null,android.R.attr.borderlessButtonStyle);
        button.setText(title);
        button.setTextColor(0xffffffff);
        button.setTextSize(18);
        button.setPadding(0,0,0,0);
        button.setContentDescription(getString(label));
        if (click != null) button.setOnClickListener(v -> click.run());
        float dp = getResources().getDisplayMetrics().density;
        if (android.os.Build.VERSION.SDK_INT >= 26) button.setTooltipText(button.getContentDescription());
        toolbar.addView(button,Math.round(64*dp),Math.round(52*dp));
        return button;
    }

    private void updateCaptions(Button button) {
        if (video.getSubtitleView() != null) video.getSubtitleView().setVisibility(captions ? View.VISIBLE : View.GONE);
        button.setTextColor(captions ? 0xffff8279 : 0xffffffff);
        button.setContentDescription(getString(captions ? R.string.pad_cc_hide : R.string.pad_cc_show));
    }

    private void chooseSpeed() {
        float[] values = {.5f,.75f,1f,1.25f,1.5f,1.75f,2f};
        String[] labels = new String[values.length];
        for (int i=0;i<values.length;i++) labels[i] = values[i]+"×";
        new AlertDialog.Builder(this).setTitle(R.string.video_speed).setItems(labels,(d,i) -> setSpeed(values[i])).show();
    }

    private void setSpeed(float value) {
        speed.setText(new java.text.DecimalFormat("0.##").format(value)+"×");
        player.setPlaybackParameters(new PlaybackParameters(value));
    }

    private void fail() {
        Toast.makeText(this,R.string.pad_offline_error,Toast.LENGTH_LONG).show();
        finish();
    }

    private boolean pip() {return Build.VERSION.SDK_INT >= 24 && isInPictureInPictureMode();}

    @Override public void onPictureInPictureModeChanged(boolean active, Configuration config) {
        super.onPictureInPictureModeChanged(active,config);
        video.setUseController(!active);
        if (active) toolbar.setVisibility(View.GONE);
        else video.showController();
    }

    private void save() {
        if (completed || player == null || player.getPlaybackState() == Player.STATE_IDLE) return;
        long pos = player.getCurrentPosition();
        if (player.getDuration() > 1500 && pos >= player.getDuration() - 1500) {
            getSharedPreferences("offline",0).edit().remove(name+".position").apply();
            return;
        }
        if (pos > 0) getSharedPreferences("offline",0).edit().putInt(name+".position",(int)pos)
                .remove(name+".completed").apply();
    }

    @Override protected void onPause() {
        save();
        super.onPause();
    }

    @Override protected void onStop() {
        if (player != null) {
            save();
            resume = player.getPlayWhenReady();
            player.setPlayWhenReady(false);
        }
        super.onStop();
    }

    @Override protected void onStart() {
        super.onStart();
        if (player != null) player.setPlayWhenReady(resume);
    }

    @Override protected void onDestroy() {
        if (player != null) {
            video.setPlayer(null);
            player.release();
            player = null;
        }
        super.onDestroy();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        if (player != null) {
            state.putInt("position",(int)player.getCurrentPosition());
            state.putBoolean("resume",player.getPlayWhenReady());
            state.putFloat("speed",player.getPlaybackParameters().speed);
            state.putBoolean("cc",captions);
        }
        super.onSaveInstanceState(state);
    }
}
