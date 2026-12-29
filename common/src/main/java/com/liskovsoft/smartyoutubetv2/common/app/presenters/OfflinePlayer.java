package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerUI;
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

public final class OfflinePlayer extends Activity implements TabletTransport.Controls {
    private SimpleExoPlayer player;
    private PlayerView video;
    private android.support.v4.media.session.MediaSessionCompat session;
    private com.google.android.exoplayer2.ext.mediasession.MediaSessionConnector connector;
    private boolean keptInBackground;
    private TabletTransport toolbar;
    private Video item;
    private java.util.ArrayList<String> queue;
    private int index;
    private String channel;
    private final Runnable hide = () -> {
        if (player != null && player.getPlayWhenReady()) toolbar.show(false,false);
    };
    private String name, library;
    private android.content.SharedPreferences watchState;
    private boolean accessible() {
        return library != null && library.equals(DownloadLibraries.current(this)) &&
                name != null && DownloadLibraries.visible(this,name,library);
    }
    private boolean completed, resume = true;

    private final ViewingStats stats = new ViewingStats();

    private boolean privateAtStart;
    private boolean restricted() {
        VideoStateController state = PlaybackPresenter.instance(this).getController(VideoStateController.class);
        return !accessible() || privateAtStart || PrivateSession.active() || state == null || state.isPrivateSession();
    }

    private boolean audioDownload;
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
        queue = getIntent().getStringArrayListExtra("queue");
        if (queue == null) queue = new java.util.ArrayList<>();
        index = state == null ? getIntent().getIntExtra("queueIndex",0) : state.getInt("queueIndex");
        name = queue.isEmpty() ? getIntent().getStringExtra("file") : queue.get(index);
        if (name == null || !name.matches("[a-zA-Z0-9_-]+[.]mp4")) { finish(); return; }
        library = DownloadLibraries.current(this);
        if (!accessible() || !ViewingLimits.canStart(this)) { finish(); return; }
        watchState = DownloadLibraries.state(this,library);
        File file = DownloadStorage.file(this,name);
        if (!file.isFile()) { fail(); return; }
        if (PlaybackPresenter.instance(this).getPlayer() != null
                && PlaybackPresenter.instance(this).getPlayer().isEngineInitialized())
            PlaybackPresenter.instance(this).getPlayer().setPlayWhenReady(false);
        OfflineVideos.playing(this,name);
        FrameLayout root = new FrameLayout(this);
        video = new PlayerView(this);
        root.addView(video,new FrameLayout.LayoutParams(-1,-1));
        root.setBackgroundColor(0xff000000);
        video.setUseController(false);
        setContentView(root);
        immersive();
        selector = new com.google.android.exoplayer2.trackselection.DefaultTrackSelector();
        player = ExoPlayerFactory.newSimpleInstance(this,selector);
        player.setAudioAttributes(com.google.android.exoplayer2.audio.AudioAttributes.DEFAULT, true);
        video.setPlayer(player);
        toolbar = new TabletTransport(this,this);
        root.addView(toolbar,new FrameLayout.LayoutParams(-1,-1));
        GestureDetector gestures = new GestureDetector(this,new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) {return true;}
            @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                if (toolbar.isShown()) toolbar.show(false,false); else reveal();
                return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e) {
                if (player == null || !getSharedPreferences("tablet_ui",0).getBoolean("doubleSeek",true)) return true;
                long end = player.getDuration();
                long step = getSharedPreferences("tablet_ui",0).getInt("seekSeconds",10)*1000L;
                long to = player.getCurrentPosition() + (e.getX() < video.getWidth()/2f ? -step : step);
                player.seekTo(Math.max(0,end > 0 ? Math.min(end,to) : to));
                reveal();
                return true;
            }
        });
        video.setOnTouchListener((v,e) -> {gestures.onTouchEvent(e);return true;});
        player.addListener(new Player.EventListener() {
            @Override public void onPlayerError(ExoPlaybackException error) { ViewingLimits.state(OfflinePlayer.this,player,false); fail(); }
            @Override public void onPlayerStateChanged(boolean playing, int value) {
                if (!ViewingLimits.state(OfflinePlayer.this,player,playing && value == Player.STATE_READY)) return;
                if (toolbar.isShown() || !playing && value == Player.STATE_READY) reveal();
                video.setKeepScreenOn(playing && value != Player.STATE_ENDED);
                if (playing && value == Player.STATE_READY) {
                    stats.start(OfflinePlayer.this,restricted());
                    LocalHistory.record(OfflinePlayer.this,name.substring(0,name.length()-4),
                            getSharedPreferences("offline",0).getString(name,name),restricted());
                }
                else stats.stop(OfflinePlayer.this,restricted(),value == Player.STATE_ENDED && !completed);
                if (value == Player.STATE_ENDED && !completed) {
                    completed = true;
                    if (!restricted()) watchState.edit().putLong(name+".playedAt",System.currentTimeMillis()).remove(name+".position")
                            .putLong(name+".completed",System.currentTimeMillis()).apply();
                    if (move(1)) return;
                    if (getIntent().getBooleanExtra("repeatQueue",false) && !queue.isEmpty()) {
                        int last = index;
                        index = -1;
                        if (move(1)) return;
                        index = last;
                    }
                    finish();
                }
            }
        });
        if (Build.VERSION.SDK_INT >= 21 && TabletPolicy.enabled(this) &&
                !com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData.instance(this).isPlaybackNotificationsDisabled()) {
            session = new android.support.v4.media.session.MediaSessionCompat(this,"SmartTube Downloads");
            connector = new com.google.android.exoplayer2.ext.mediasession.MediaSessionConnector(session);
            connector.setMediaMetadataProvider(p -> {
                android.support.v4.media.MediaMetadataCompat.Builder data = new android.support.v4.media.MediaMetadataCompat.Builder();
                if (restricted()) return data.putString("android.media.metadata.TITLE","SmartTube").build();
                if (item == null) return data.build();
                File thumb = new File(DownloadStorage.file(this,name).getPath()+".thumb");
                if (thumb.isFile()) data.putString("android.media.metadata.ALBUM_ART_URI",Uri.fromFile(thumb).toString());
                return data.putString("android.media.metadata.TITLE",item.title)
                        .putString("android.media.metadata.ARTIST",channel)
                        .putLong("android.media.metadata.DURATION",p.getDuration()).build();
            });
            connector.setQueueNavigator(new com.google.android.exoplayer2.ext.mediasession.MediaSessionConnector.QueueNavigator() {
                public long getSupportedQueueNavigatorActions(Player p) {
                    return (index > 0 ? android.support.v4.media.session.PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS : 0)
                            | (index+1 < queue.size() ? android.support.v4.media.session.PlaybackStateCompat.ACTION_SKIP_TO_NEXT : 0);
                }
                public long getActiveQueueItemId(Player p) { return index; }
                public void onSkipToPrevious(Player p, ControlDispatcher d) { move(-1); }
                public void onSkipToNext(Player p, ControlDispatcher d) { move(1); }
                public void onTimelineChanged(Player p) {}
                public void onCurrentWindowIndexChanged(Player p) {}
                public void onSkipToQueueItem(Player p, ControlDispatcher d, long id) {}
                public boolean onCommand(Player p, ControlDispatcher d, String command, Bundle extras, android.os.ResultReceiver cb) { return false; }
            });
            connector.setPlayer(player);
            session.setActive(true);
            PlaybackNotice.attach(this,session,connector);
        }
        long position = getIntent().getLongExtra("startMs",0);
        if (position <= 0 && !restricted()) {
            String id = name.substring(0,name.length()-4);
            com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.State latest =
                    ResumeLibrary.position(this,id,com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.instance(this).getByVideoId(id));
            if (latest != null && (latest.durationMs <= 0 || latest.positionMs < latest.durationMs-1500)) position = latest.positionMs;
        }
        if (state != null) {
            resume = state.getBoolean("resume",true);
            position = state.getInt("position",(int)position);
            setSpeed(state.getFloat("speed",1f));
        } else setSpeed(getIntent().getFloatExtra("speed",1f));
        prepareItem(file,state,position);
    }

    @Override public boolean hasAdjacent(int direction) {
        int target = index + direction;
        return target >= 0 && target < queue.size();
    }

    @Override public boolean move(int direction) {
        if (isFinishing() || !accessible()) return false;
        for (int target=index+direction; target>=0 && target<queue.size(); target+=direction) {
            String next = queue.get(target);
            if (!next.matches("[a-zA-Z0-9_-]+[.]mp4") || !DownloadLibraries.visible(this,next,library)) continue;
            File file = DownloadStorage.file(this,next);
            if (!file.isFile()) continue;
            if (!ViewingLimits.canStart(this)) return false;
            save();
            stats.stop(this,restricted(),false);
            privateAtStart = restricted();
            index = target;
            name = next;
            completed = false;
            getIntent().putExtra("file",name).putExtra("queueIndex",index).putExtra("privateQueue",privateAtStart).removeExtra("startMs");
            OfflineVideos.playing(this,name);
            if (session != null) PlaybackNotice.updateReopen(this,session);
            prepareItem(file,null,0);
            player.setPlayWhenReady(true);
            return true;
        }
        return false;
    }

    private void prepareItem(File file, Bundle state, long position) {
        item = new Video();
        languages.clear();
        captions = false;
        selectedCaption = 0;
        DefaultDataSourceFactory factory = new DefaultDataSourceFactory(this,"SmartTube");
        MediaSource media = new ProgressiveMediaSource.Factory(factory).createMediaSource(Uri.fromFile(file));
        String[] codes = getSharedPreferences("offline",0).getString(name+".subtitleLanguage","").split(",");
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
            updateCaptions();
        }
        audioDownload = getSharedPreferences("offline",0).getBoolean(name+".audioOnly",false);
        android.graphics.drawable.Drawable cover = null;
        if (audioDownload) {
            android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
            options.inSampleSize = 2;
            android.graphics.Bitmap bitmap = android.graphics.BitmapFactory.decodeFile(file+".thumb",options);
            cover = bitmap == null ? getResources().getDrawable(android.R.drawable.ic_media_play)
                    : new android.graphics.drawable.BitmapDrawable(getResources(),bitmap);
        }
        video.setDefaultArtwork(cover);
        item.title = getSharedPreferences("offline",0).getString(name,name);
        channel = new OfflineMetadata(this,name).data.optString("Channel");
        item.author = (channel.isEmpty() ? "" : channel + " · ") + getString(audioDownload ? R.string.touch_audio_only : R.string.tablet_downloads);
        toolbar.queueChanged();
        player.prepare(media,true,true);
        if (position > 0) player.seekTo(position);
    }

    private void immersive() {
        if (TabletPolicy.enabled(this)) {
            TouchNavigation.apply(this, true);
            return;
        }
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY |
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
    }

    private void reveal() {
        if (player == null || pip()) return;
        toolbar.show(true,false);
        touchActivity();
    }

    @Override public boolean offline() { return true; }
    @Override public boolean isEngineInitialized() { return player != null; }
    @Override public Video getVideo() { return item; }
    @Override public long getPositionMs() { return player.getCurrentPosition(); }
    @Override public long bufferedMs() { return player.getBufferedPosition(); }
    @Override public long getDurationMs() { return player.getDuration(); }
    @Override public void setPositionMs(long position) { player.seekTo(position); }
    @Override public float getSpeed() { return player.getPlaybackParameters().speed; }
    @Override public boolean getPlayWhenReady() { return player.getPlayWhenReady(); }
    @Override public void setPlayWhenReady(boolean play) { player.setPlayWhenReady(play); }
    @Override public boolean isOverlayShown() { return toolbar.isShown(); }
    @Override public void touchActivity() {
        toolbar.removeCallbacks(hide);
        if (player != null && player.getPlayWhenReady()) toolbar.postDelayed(hide,4000);
    }
    @Override public int getButtonState(int id) {
        return captions && id == R.id.lb_control_closed_captioning ? PlayerUI.BUTTON_ON : PlayerUI.BUTTON_OFF;
    }
    @Override public void leavePlayer() { finish(); }
    @Override public boolean hasCaptions() { return !languages.isEmpty(); }
    @Override public boolean hasPip() {
        return !audioDownload && Build.VERSION.SDK_INT >= 26 && getPackageManager().hasSystemFeature("android.software.picture_in_picture");
    }
    @Override public void openPip() {
        if (Build.VERSION.SDK_INT >= 26 && hasPip()) {
            try {
                if (enterPictureInPictureMode(new PictureInPictureParams.Builder().build())) return;
            } catch (IllegalStateException | IllegalArgumentException ignored) {}
        }
        Toast.makeText(this,R.string.pad_pip_fail,Toast.LENGTH_SHORT).show();
    }

    @Override public void chooseCaptions() {
        if (languages.isEmpty()) return;
        if (languages.size()==1) {
            captions = !captions;
            updateCaptions();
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
                    updateCaptions();
                    dialog.dismiss();
                }).setNegativeButton(android.R.string.cancel,null).show();
    }

    private void updateCaptions() {
        selector.setParameters(selector.buildUponParameters().setPreferredTextLanguage(languages.get(selectedCaption)));
        if (video.getSubtitleView() != null) video.getSubtitleView().setVisibility(captions ? View.VISIBLE : View.GONE);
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

    @Override public void chooseSpeed() {
        float[] values = {.5f,.75f,1f,1.25f,1.5f,1.75f,2f};
        String[] labels = new String[values.length];
        for (int i=0;i<values.length;i++) labels[i] = values[i]+"×";
        new AlertDialog.Builder(this).setTitle(R.string.video_speed).setItems(labels,(d,i) -> setSpeed(values[i])).show();
    }

    private void setSpeed(float value) {
        player.setPlaybackParameters(new PlaybackParameters(value));
    }

    private void fail() {
        Toast.makeText(this,R.string.pad_offline_error,Toast.LENGTH_LONG).show();
        finish();
    }

    private boolean pip() {return Build.VERSION.SDK_INT >= 24 && isInPictureInPictureMode();}

    @Override public void onPictureInPictureModeChanged(boolean active, Configuration config) {
        super.onPictureInPictureModeChanged(active,config);
        if (toolbar == null) return;
        if (active) toolbar.show(false,false);
        else { immersive(); reveal(); }
    }

    private void save() {
        if (completed || player == null || restricted() || player.getPlaybackState() == Player.STATE_IDLE) return;
        long pos = player.getCurrentPosition();
        if (player.getDuration() > 1500 && pos >= player.getDuration() - 1500) {
            watchState.edit().putLong(name+".playedAt",System.currentTimeMillis()).remove(name+".position").apply();
            return;
        }
        if (pos > 0) watchState.edit().putLong(name+".durationMs",player.getDuration()).putLong(name+".playedAt",System.currentTimeMillis()).putInt(name+".position",(int)pos)
                .remove(name+".completed").apply();
    }

    @Override protected void onPause() {
        save();
        super.onPause();
    }

    @Override protected void onStop() {
        if (player != null) {
            save();
            // Keep media controls authoritative while away, including a pause from the lock screen.
            keptInBackground = !isFinishing() && !isChangingConfigurations() && accessible()
                    && (session != null || (Build.VERSION.SDK_INT >= 21 && PlaybackNotice.locked(this)));
            resume = player.getPlayWhenReady();
            if (!keptInBackground) player.setPlayWhenReady(false);
        }
        super.onStop();
    }

    @Override protected void onStart() {
        super.onStart();
        if (!accessible()) { finish(); return; }
        if (player != null) {
            if (!keptInBackground) player.setPlayWhenReady(resume);
            keptInBackground = false;
            reveal();
        }
    }

    @Override protected void onDestroy() {
        if (session != null) {
            PlaybackNotice.detach(this,session);
            connector.setPlayer(null);
            session.release();
        }
        if (toolbar != null) { toolbar.removeCallbacks(hide); toolbar.show(false,false); }
        if (player != null) {
            stats.stop(this,restricted(),false);
            video.setPlayer(null);
            ViewingLimits.state(this,player,false);
            player.release();
            player = null;
        }
        OfflineVideos.playing(this,null);
        super.onDestroy();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        if (player != null) {
            state.putInt("queueIndex",index);
            state.putInt("position",(int)player.getCurrentPosition());
            state.putBoolean("resume",player.getPlayWhenReady());
            state.putFloat("speed",player.getPlaybackParameters().speed);
            state.putBoolean("cc",captions);
            state.putInt("ccIndex",selectedCaption);
        }
        super.onSaveInstanceState(state);
    }
}
