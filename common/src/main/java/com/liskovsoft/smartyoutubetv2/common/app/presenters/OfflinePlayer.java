package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.VideoStateController;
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
    private String name, library;
    private android.content.SharedPreferences watchState;
    private boolean accessible() {
        return library != null && library.equals(DownloadLibraries.current(this)) &&
                name != null && DownloadLibraries.visible(this,name,library);
    }
    private boolean completed, resume = true;
    private Button speed;
    private final ViewingStats stats = new ViewingStats();

    private boolean privateAtStart;
    private boolean restricted() {
        VideoStateController state = PlaybackPresenter.instance(this).getController(VideoStateController.class);
        return !accessible() || privateAtStart || PrivateSession.active() || state == null || state.isPrivateSession();
    }

    private boolean captions;
    private int selectedCaption;
    private final java.util.List<String> languages = new java.util.ArrayList<>();
    private com.google.android.exoplayer2.trackselection.DefaultTrackSelector selector;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        privateAtStart = PrivateSession.active() || getIntent().getBooleanExtra("privateQueue",false);
        getTheme().applyStyle(R.style.TabletOverlay,true);
        getWindow().setStatusBarColor(0xff0c0c10);
        getWindow().setNavigationBarColor(0xff0c0c10);
        name = getIntent().getStringExtra("file");
        if (name == null || !name.matches("[a-zA-Z0-9_-]+[.]mp4")) { finish(); return; }
        library = DownloadLibraries.current(this);
        if (!accessible() || !ViewingLimits.canStart(this)) { finish(); return; }
        watchState = DownloadLibraries.state(this,library);
        File file = DownloadStorage.file(this,name);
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
        selector = new com.google.android.exoplayer2.trackselection.DefaultTrackSelector();
        player = ExoPlayerFactory.newSimpleInstance(this,selector);
        video.setPlayer(player);
        DefaultDataSourceFactory factory = new DefaultDataSourceFactory(this,"SmartTube");
        MediaSource media = new ProgressiveMediaSource.Factory(factory).createMediaSource(Uri.fromFile(file));
        String[] codes = getSharedPreferences("offline",0).getString(name+".subtitleLanguage","").split(",");
        action("←",R.string.tablet_downloads,this::finish);
        speed = action("1×",R.string.video_speed,this::chooseSpeed);
        for (int i=0;i<OfflineCaptions.MAX_TRACKS;i++) {
            File sub = OfflineCaptions.track(file,i);
            if (sub == null) continue;
            String language = i < codes.length && !codes[i].isEmpty() ? codes[i] : "und";
            languages.add(language);
            Format fmt = Format.createTextSampleFormat("local"+i,sub.getName().endsWith(".ttml")
                    ? MimeTypes.APPLICATION_TTML : MimeTypes.TEXT_VTT,languages.size()==1 ? C.SELECTION_FLAG_DEFAULT : 0,language);
            MediaSource subtitles = new SingleSampleMediaSource.Factory(factory)
                    .createMediaSource(Uri.fromFile(sub),fmt,C.TIME_UNSET);
            media = new MergingMediaSource(media,subtitles);
        }
        if (!languages.isEmpty()) {
            selectedCaption = state == null ? 0 : Math.min(languages.size()-1,state.getInt("ccIndex"));
            captions = state != null && state.getBoolean("cc");
            Button cc = action("CC",R.string.subtitle_category_title,null);
            cc.setOnClickListener(v -> chooseCaption(cc));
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
            @Override public void onPlayerError(ExoPlaybackException error) { ViewingLimits.state(OfflinePlayer.this,player,false); fail(); }
            @Override public void onPlayerStateChanged(boolean playing, int value) {
                if (!ViewingLimits.state(OfflinePlayer.this,player,playing && value == Player.STATE_READY)) return;
                video.setKeepScreenOn(playing && value != Player.STATE_ENDED);
                if (playing && value == Player.STATE_READY) {
                    stats.start(OfflinePlayer.this,restricted());
                    LocalHistory.record(OfflinePlayer.this,name.substring(0,name.length()-4),
                            getSharedPreferences("offline",0).getString(name,name),restricted());
                }
                else stats.stop(OfflinePlayer.this,restricted(),value == Player.STATE_ENDED && !completed);
                if (value == Player.STATE_ENDED && !completed) {
                    completed = true;
                    if (!restricted()) watchState.edit().remove(name+".position")
                            .putLong(name+".completed",System.currentTimeMillis()).apply();
                    java.util.ArrayList<String> remaining = getIntent().getStringArrayListExtra("queue");
                    while (remaining != null && !remaining.isEmpty()) {
                        String next = remaining.remove(0);
                        if (!next.matches("[a-zA-Z0-9_-]+[.]mp4") || !accessible() || !DownloadLibraries.visible(OfflinePlayer.this,next,library) || !DownloadStorage.file(OfflinePlayer.this,next).isFile()) continue;
                        startActivity(new android.content.Intent(OfflinePlayer.this,OfflinePlayer.class)
                                .putExtra("file",next).putExtra("privateQueue",restricted()).putExtra("speed",player.getPlaybackParameters().speed)
                                .putStringArrayListExtra("queue",remaining));
                        break;
                    }
                    finish();
                }
            }
        });
        int position = restricted() ? 0 : watchState.getInt(name+".position",0);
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

    private void chooseCaption(Button button) {
        if (languages.size()==1) {
            captions = !captions;
            updateCaptions(button);
            return;
        }
        String[] labels = new String[languages.size()+1];
        labels[0] = getString(R.string.tablet_off);
        for (int i=0;i<languages.size();i++)
            labels[i+1] = java.util.Locale.forLanguageTag(languages.get(i)).getDisplayName();
        new AlertDialog.Builder(this,R.style.TabletDialog).setTitle(R.string.subtitle_category_title)
                .setSingleChoiceItems(labels,captions ? selectedCaption+1 : 0,(dialog,i) -> {
                    captions = i>0;
                    if (captions) selectedCaption = i-1;
                    updateCaptions(button);
                    dialog.dismiss();
                }).setNegativeButton(android.R.string.cancel,null).show();
    }

    private void updateCaptions(Button button) {
        selector.setParameters(selector.buildUponParameters().setPreferredTextLanguage(languages.get(selectedCaption)));
        if (languages.size()>1) button.setText(captions ? OfflineCaptions.base(languages.get(selectedCaption)) : "CC");
        if (video.getSubtitleView() != null) video.getSubtitleView().setVisibility(captions ? View.VISIBLE : View.GONE);
        button.setTextColor(captions ? 0xffff8279 : 0xffffffff);
        button.setContentDescription(languages.size()>1 ? getString(R.string.subtitle_category_title)+" · "+
                (captions ? languages.get(selectedCaption) : getString(R.string.tablet_off)) :
                getString(captions ? R.string.pad_cc_hide : R.string.pad_cc_show));
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (TabletKeys.help(this,event)) return true;
        if (player!=null && event.isCtrlPressed() && event.getAction()==KeyEvent.ACTION_DOWN) {
            switch (event.getKeyCode()) {
                case KeyEvent.KEYCODE_K:
                    if (event.getRepeatCount()==0) player.setPlayWhenReady(!player.getPlayWhenReady());
                    return true;
                case KeyEvent.KEYCODE_J:
                case KeyEvent.KEYCODE_L:
                    player.seekTo(TabletKeys.seek(player.getCurrentPosition(),player.getDuration(),
                            event.getKeyCode()==KeyEvent.KEYCODE_L));
                    return true;
            }
        }
        return super.dispatchKeyEvent(event);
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
        if (completed || player == null || restricted() || player.getPlaybackState() == Player.STATE_IDLE) return;
        long pos = player.getCurrentPosition();
        if (player.getDuration() > 1500 && pos >= player.getDuration() - 1500) {
            watchState.edit().remove(name+".position").apply();
            return;
        }
        if (pos > 0) watchState.edit().putInt(name+".position",(int)pos)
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
        if (!accessible()) { finish(); return; }
        if (player != null) player.setPlayWhenReady(resume);
    }

    @Override protected void onDestroy() {
        if (player != null) {
            stats.stop(this,restricted(),false);
            video.setPlayer(null);
            ViewingLimits.state(this,player,false);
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
            state.putInt("ccIndex",selectedCaption);
        }
        super.onSaveInstanceState(state);
    }
}
