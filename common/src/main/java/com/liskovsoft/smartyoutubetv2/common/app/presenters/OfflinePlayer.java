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
    private static java.lang.ref.WeakReference<OfflinePlayer> active=new java.lang.ref.WeakReference<>(null);
    public static Class<? extends Activity> browser;
    private String account;
    private boolean minimized,counted,recent;
    private long heard,started;
    private final Runnable countPlay=()->updateListening(false);
    private void updateListening(boolean playing){
        timer.removeCallbacks(countPlay);
        long now=android.os.SystemClock.elapsedRealtime();
        if(started!=0)heard+=now-started;
        started=0;
        if(!audioDownload || counted || restricted() || !LocalHistory.allowed(this))return;
        long remaining=AudioLibrary.threshold(player.getDuration())-heard;
        if(remaining<=0){
            counted=true;
            AudioLibrary.listened(this,name);
        }else if(playing){
            if(!recent){recent=true;AudioLibrary.recent(this,name);}
            started=now;
            timer.postDelayed(countPlay,remaining);
        }
    }
    interface CarPlayback { long pauseForPhone(String key); }
    static java.lang.ref.WeakReference<CarPlayback> car=new java.lang.ref.WeakReference<>(null);

    static long resumeAfterHandoff(android.content.SharedPreferences prefs,String file,long live){
        if(live>=0 || file==null)return live;
        if(prefs.getLong(file+".completed",0)>0)return 0;
        return prefs.getInt(file+".position",prefs.contains(file+".playedAt")?0:-1);
    }

    static long handOff(String key){
        OfflinePlayer host=active.get();
        if(host==null || host.player==null || host.isFinishing())return -1;
        boolean matching=key!=null && key.equals(host.name) && !host.restricted()
                && LocalHistory.allowed(host) && !host.handedOff;
        long position=matching?host.player.getCurrentPosition():-1;
        host.player.setPlayWhenReady(false);
        host.resume=false;
        if(!host.handedOff)host.save();
        host.handedOff=true;
        if(host.session!=null)PlaybackNotice.detach(host,host.session);
        if(host.minimized)host.finish();
        return position;
    }
    public static OfflinePlayer mini() {
        OfflinePlayer host=active.get();
        if (host==null || !host.minimized || host.isFinishing() || host.player==null) return null;
        if (!host.accessible() || host.restricted()) {
            host.player.setPlayWhenReady(false);
            host.finish();
            return null;
        }
        return host;
    }
    public String nowPlaying() { return item.title+(channel.isEmpty() ? "" : " · "+channel); }
    private boolean showQueue;
    public File artwork(){return currentCover;}
    public void expandQueue(Activity parent){showQueue=true;expand(parent);}
    @Override protected void onResume(){
        super.onResume();
        if(showQueue && player!=null){showQueue=false;queueMenu();}
    }
    public void expand(Activity parent) {
        parent.startActivity(new android.content.Intent(parent,OfflinePlayer.class)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT).putExtras(getIntent()));
    }
    void minimize() {
        if(browser==null || restricted() || session==null){
            new AlertDialog.Builder(this,R.style.TabletDialog).setMessage(R.string.music_no_mini)
                    .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.tablet_close,(d,i)->finish()).show();
            return;
        }
        android.content.SharedPreferences prefs=getSharedPreferences("tablet_ui",0);
        if(!prefs.getBoolean("offlineBackground",true)){
            new AlertDialog.Builder(this,R.style.TabletDialog).setMessage(R.string.music_background_prompt)
                    .setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok,(d,i)->{
                        prefs.edit().putBoolean("offlineBackground",true).apply();
                        minimize();
                    }).show();
            return;
        }
        minimized=true;
        startActivity(new android.content.Intent(this,browser).addFlags(android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
    }
    private boolean keptInBackground,handedOff;
    private boolean listeningForLock;
    private final android.content.BroadcastReceiver screen=new android.content.BroadcastReceiver() {
        @Override public void onReceive(android.content.Context c,android.content.Intent intent) {
            if (player!=null && (android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction()) ||
                    android.content.Intent.ACTION_SCREEN_OFF.equals(intent.getAction())
                    && !getSharedPreferences("tablet_ui",0).getBoolean("offlineLock",true))) {
                player.setPlayWhenReady(false);
                resume=false;
            }
        }
    };
    private AlertDialog queueDialog;
    private ArrayAdapter<String> queueRows;
    private void updateQueueDialog() {
        if (queueDialog==null || !queueDialog.isShowing()) return;
        queueRows.setNotifyOnChange(false);
        queueRows.clear();
        for (int i=0;i<queue.size();i++) queueRows.add((index==i ? "▶  " : "")+queueLabel(queue.get(i)));
        queueRows.notifyDataSetChanged();
        android.widget.ListView rows=queueDialog.getListView();
        rows.post(()->rows.setSelectionFromTop(index,rows.getHeight()/3));
    }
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
        return account!=null && account.equals(LocalHistory.owner(this)) && library != null && library.equals(DownloadLibraries.current(this)) &&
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
    private MusicPlayerView music;
    private final android.os.Handler timer=new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean stopAfterTrack;
    private long sleepAt;
    private final Runnable sleep = () -> {
        sleepAt = 0;
        if (player != null) player.setPlayWhenReady(false);
    };
    private boolean captions;
    private String requestedCaption;
    private final java.util.Set<String> failedFiles = new java.util.HashSet<>();
    private int selectedCaption;
    private final java.util.List<String> languages = new java.util.ArrayList<>();
    private com.google.android.exoplayer2.trackselection.DefaultTrackSelector selector;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        String requestedScope=getIntent().getStringExtra("queueScope");
        if(requestedScope!=null && !requestedScope.equals(ListeningQueue.scope(this))){finish();return;}
        privateAtStart = PrivateSession.active() || getIntent().getBooleanExtra("privateQueue",false);
        getTheme().applyStyle(R.style.TabletOverlay,true);
        getWindow().setStatusBarColor(0xff0c0c10);
        getWindow().setNavigationBarColor(0xff0c0c10);
        queue = ListeningQueue.read(this,state==null ? getIntent().getStringExtra("queueToken") : state.getString("queueToken"));
        if (queue.isEmpty() && getIntent().hasExtra("queue")) queue=getIntent().getStringArrayListExtra("queue");
        if (state!=null) {
            if(!LocalHistory.owner(this).equals(state.getString("account")) ||
                    !DownloadLibraries.current(this).equals(state.getString("library"))){finish();return;}
            counted=state.getBoolean("counted");
            recent=state.getBoolean("recent");
            heard=state.getLong("heard");
            getIntent().putExtra("shuffleAnchor",state.getInt("shuffleAnchor",0));
            if(state.containsKey("playlistSpeed"))getIntent().putExtra("playlistSpeed",state.getFloat("playlistSpeed"));
            getIntent().putExtra("originalToken",state.getString("originalToken"))
                    .putExtra("shuffleQueue",state.getBoolean("shuffleQueue")).putExtra("repeatQueue",state.getBoolean("repeatQueue"));
            getIntent().putExtra("queueToken",state.getString("queueToken"));
            sleepAt=state.getLong("sleepAt");
            stopAfterTrack=state.getBoolean("stopAfterTrack");
            if (sleepAt>0) timer.postDelayed(sleep,Math.max(0,sleepAt-android.os.SystemClock.elapsedRealtime()));
        }
        if (queue == null) queue = new java.util.ArrayList<>();
        if(getIntent().hasExtra("queue")){
            getIntent().removeExtra("queue");
            getIntent().putExtra("queueToken",ListeningQueue.store(this,queue,privateAtStart));
        }
        index = state == null ? getIntent().getIntExtra("queueIndex",0) : state.getInt("queueIndex");
        if (queue.isEmpty()) index=0;
        if (!queue.isEmpty() && (index < 0 || index >= queue.size())) { finish(); return; }
        if (state != null) requestedCaption = state.getString("requestedCaption");
        name = queue.isEmpty() ? getIntent().getStringExtra("file") : queue.get(index);
        if (name == null || !DownloadKey.validFile(name)) { finish(); return; }
        account=LocalHistory.owner(this);
        library = DownloadLibraries.current(this);
        if (!accessible() || !ViewingLimits.canStart(this)) { finish(); return; }
        watchState = DownloadLibraries.state(this,library);
        File file = DownloadStorage.file(this,name);
        if (!file.isFile()) { fail(); return; }
        if (PlaybackPresenter.instance(this).getPlayer() != null
                && PlaybackPresenter.instance(this).getPlayer().isEngineInitialized())
            PlaybackPresenter.instance(this).getPlayer().setPlayWhenReady(false);
        OfflinePlayer old=active.get();
        if (old!=null && old!=this && old.player!=null) {
            old.player.setPlayWhenReady(false);
            old.finish();
        }
        CarPlayback carPlayer=car.get();
        long carPosition=carPlayer==null?-1:carPlayer.pauseForPhone(restricted()?null:name);
        active=new java.lang.ref.WeakReference<>(this);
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
        android.content.IntentFilter routes=new android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_OFF);
        routes.addAction(android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(screen,routes,android.content.Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(screen,routes);
        listeningForLock=true;
        player.setAudioAttributes(com.google.android.exoplayer2.audio.AudioAttributes.DEFAULT, true);
        video.setPlayer(player);
        toolbar = new TabletTransport(this,this);
        root.addView(toolbar,new FrameLayout.LayoutParams(-1,-1));
        music = new MusicPlayerView(this);
        root.addView(music,new FrameLayout.LayoutParams(-1,-1));
        GestureDetector gestures = new GestureDetector(this,new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) {return true;}
            @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                if (!audioDownload && toolbar.isShown()) toolbar.show(false,false); else reveal();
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
        events=new Player.EventListener() {
            @Override public void onPositionDiscontinuity(int reason){
                if(reason==Player.DISCONTINUITY_REASON_SEEK){
                    if(player.getCurrentPosition()==0 && name!=null && !handedOff && !restricted())restarted(watchState,name);
                    cancelFade();scheduleFade();
                }
                if(reason==Player.DISCONTINUITY_REASON_PERIOD_TRANSITION && continuous!=null &&
                        player.getCurrentWindowIndex()>0)advanceContinuous();
            }
            @Override public void onPlaybackSuppressionReasonChanged(int reason){
                scheduleFade();
            }
            @Override public void onPlayerError(ExoPlaybackException error) {
                cancelFade();
                ViewingLimits.state(OfflinePlayer.this,player,false);
                String broken = name;
                String skippedTitle=item.title;
                video.post(() -> {
                    if (player == null || isFinishing() || !broken.equals(name) || player.getPlaybackError() != error) return;
                    failedFiles.add(broken);
                    if (move(1) || restartQueue()) {
                        Toast.makeText(OfflinePlayer.this,getString(R.string.music_skipped,skippedTitle),Toast.LENGTH_SHORT).show();
                    } else fail();
                });
            }
            @Override public void onPlayerStateChanged(boolean playing, int value) {
                if(playing && value==Player.STATE_READY && handedOff){
                    handedOff=false;
                    if(session!=null)PlaybackNotice.attach(OfflinePlayer.this,session,connector);
                }
                updateListening(playing && value==Player.STATE_READY);
                timer.removeCallbacks(checkpoint);
                if(playing && value==Player.STATE_READY)timer.postDelayed(checkpoint,15000);
                else if(!playing && value==Player.STATE_READY && active.get()==OfflinePlayer.this && !restricted())
                    ListeningQueue.remember(OfflinePlayer.this,getIntent(),name,index,player.getCurrentPosition());
                if(value!=Player.STATE_ENDED)scheduleFade();
                if (!ViewingLimits.state(OfflinePlayer.this,player,playing && value == Player.STATE_READY)) return;
                if (toolbar.isShown() || !playing && value == Player.STATE_READY) reveal();
                video.setKeepScreenOn(!audioDownload && playing && value != Player.STATE_ENDED);
                if (playing && value == Player.STATE_READY) {
                    stats.start(OfflinePlayer.this,restricted());
                    LocalHistory.record(OfflinePlayer.this,DownloadKey.source(name),
                            getSharedPreferences("offline",0).getString(name,name),restricted());
                }
                else stats.stop(OfflinePlayer.this,restricted(),value == Player.STATE_ENDED && !completed);
                if (value == Player.STATE_ENDED && !completed) {
                    completed = true;
                    if (!restricted()) watchState.edit().putLong(name+".playedAt",System.currentTimeMillis()).remove(name+".position")
                            .putLong(name+".completed",System.currentTimeMillis()).apply();
                    if (!stopAfterTrack && (move(1) || restartQueue())) return;
                    finish();
                }
            }
        };
        player.addListener(events);
        if (Build.VERSION.SDK_INT >= 21 && TabletPolicy.enabled(this) &&
                !com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData.instance(this).isPlaybackNotificationsDisabled()) {
            session = new android.support.v4.media.session.MediaSessionCompat(this,"SmartTube Downloads");
            connector = new com.google.android.exoplayer2.ext.mediasession.MediaSessionConnector(session);
            connector.setMediaMetadataProvider(p -> {
                android.support.v4.media.MediaMetadataCompat.Builder data = new android.support.v4.media.MediaMetadataCompat.Builder();
                if (restricted()) return data.putString("android.media.metadata.TITLE","SmartTube").build();
                if (item == null) return data.build();
                File thumb = MusicArtwork.file(this,DownloadStorage.file(this,name));
                if (thumb.isFile()) data.putString("android.media.metadata.ALBUM_ART_URI",Uri.fromFile(thumb).toString());
                return data.putString("android.media.metadata.TITLE",item.title)
                        .putString("android.media.metadata.ARTIST",channel)
                        .putLong("android.media.metadata.DURATION",p.getDuration()).build();
            });
            connector.setQueueNavigator(new com.google.android.exoplayer2.ext.mediasession.MediaSessionConnector.QueueNavigator() {
                public long getSupportedQueueNavigatorActions(Player p) {
                    return (hasAdjacent(-1) ? android.support.v4.media.session.PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS : 0)
                            | (hasAdjacent(1) ? android.support.v4.media.session.PlaybackStateCompat.ACTION_SKIP_TO_NEXT : 0);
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
        if (position <= 0 && !getIntent().hasExtra("startMs") && !restricted()) {
            String id = name.substring(0,name.length()-4);
            com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.State latest =
                    ResumeLibrary.position(this,id,com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.instance(this).getByVideoId(DownloadKey.source(id)));
            boolean restart = latest != null && latest.durationMs>0 && latest.durationMs<600000
                    && getSharedPreferences("offline",0).getBoolean(name+".audioOnly",false)
                    && getSharedPreferences("tablet_ui",0).getBoolean("restartSongs",false) && !AudioLibrary.spoken(this,name);
            if (!restart && latest != null && (latest.durationMs <= 0 || latest.positionMs < latest.durationMs-1500)) position = latest.positionMs;
        }
        if(carPosition>=0 && state==null && (!getIntent().hasExtra("startMs") || getIntent().getBooleanExtra("resumeQueue",false)))position=carPosition;
        if (state != null) {
            resume = state.getBoolean("resume",true);
            position = state.getInt("position",(int)position);
            setSpeed(state.getFloat("speed",1f));
        }
        prepareItem(file,state,position);
    }

    private boolean restartQueue() {
        if (!getIntent().getBooleanExtra("repeatQueue",false) || queue.isEmpty()) return false;
        int last = index;
        index = -1;
        if (move(1)) return true;
        index = last;
        return false;
    }

    private int adjacent(int direction) {
        if (Math.abs(direction) != 1 || !accessible()) return -1;
        for (int target=index+direction; target>=0 && target<queue.size(); target+=direction) {
            String next = queue.get(target);
            if (next != null && !failedFiles.contains(next) && DownloadKey.validFile(next)
                    && DownloadLibraries.visible(this,next,library) && DownloadStorage.file(this,next).isFile()) return target;
        }
        return -1;
    }

    @Override public boolean hasAdjacent(int direction) { return adjacent(direction) >= 0; }

    @Override public boolean move(int direction) {
        if (isFinishing()) return false;
        int target = adjacent(direction);
        if (target < 0) return false;
        int skipped=Math.abs(target-index)-1;
        if(skipped>0)Toast.makeText(this,getString(R.string.ux_skipped,skipped),Toast.LENGTH_SHORT).show();
        return playAt(target,completed || player.getPlayWhenReady());
    }

    private boolean playAt(int target,boolean play) {
        if (!accessible() || target < 0 || target >= queue.size() || isFinishing()) return false;
        String next = queue.get(target);
        if (!DownloadKey.validFile(next) || !DownloadLibraries.visible(this,next,library)
                || !DownloadStorage.file(this,next).isFile() || !ViewingLimits.canStart(this)) return false;
        File file = DownloadStorage.file(this,next);
        boolean handoff=completed && preview!=null && next.equals(previewKey) &&
                preview.getPlayWhenReady() && preview.getPlaybackState()==Player.STATE_READY;
        updateListening(false);
        if(!handoff)cancelFade();
        save();
        stats.stop(this,restricted(),false);
        privateAtStart = restricted();
        index = target;
        name = next;
        completed = false;
        getIntent().putExtra("file",name).putExtra("queueIndex",index).putExtra("privateQueue",privateAtStart).removeExtra("startMs");
        OfflineVideos.playing(this,name);
        if (session != null) PlaybackNotice.updateReopen(this,session);
        if(handoff){
            timer.removeCallbacks(fadeTick);
            SimpleExoPlayer outgoing=player;
            outgoing.removeListener(events);
            ViewingLimits.state(this,outgoing,false);
            player=preview;
            selector=previewSelector;
            preview=null;
            previewSelector=null;
            previewKey=null;
            video.setPlayer(player);
            outgoing.release();
            player.setAudioAttributes(com.google.android.exoplayer2.audio.AudioAttributes.DEFAULT,true);
            player.setVolume(1f);
            prepareItem(file,null,player.getCurrentPosition(),true);
            player.addListener(events);
            if(connector!=null)connector.setPlayer(player);
            events.onPlayerStateChanged(player.getPlayWhenReady(),player.getPlaybackState());
        }else prepareItem(file,null,0);
        updateQueueDialog();
        player.setPlayWhenReady(play);
        return true;

    }

    private Player.EventListener events;
    private ConcatenatingMediaSource continuous;
    private int bufferedIndex=-1;

    private boolean continuousEnabled(){
        return audioDownload && !restricted() && !stopAfterTrack && queue.size()>1 &&
                getSharedPreferences("tablet_ui",0).getBoolean("gapless",false) &&
                watchState.getInt("fadeMs",0)==0 && getSpeed()==1f;
    }

    // One following window lets ExoPlayer keep its audio sink open across compatible tracks.
    private int following(){
        int next=adjacent(1);
        if(next>=0 || !repeating() || !accessible())return next;
        for(int i=0;i<queue.size();i++){
            String key=queue.get(i);
            if(!failedFiles.contains(key) && ListeningQueue.playable(this,key))return i;
        }
        return -1;
    }

    String upcoming(){
        int next=stopAfterTrack?-1:following();
        return next<0?"":getString(R.string.ux_next,queueLabel(queue.get(next)));
    }

    private void updateContinuous(){
        if(continuous==null)return;
        int target=continuousEnabled()?following():-1;
        if(target>=0 && (!getSharedPreferences("offline",0).getBoolean(queue.get(target)+".audioOnly",false)
                || AudioLibrary.spoken(this,queue.get(target)) || AudioLibrary.spoken(this,name)))target=-1;
        if(continuous.getSize()>1)continuous.removeMediaSource(1);
        bufferedIndex=target;
        if(target<0)return;
        File file=DownloadStorage.file(this,queue.get(target));
        continuous.addMediaSource(new ProgressiveMediaSource.Factory(new DefaultDataSourceFactory(this,"SmartTube"))
                .createMediaSource(Uri.fromFile(file)));
    }

    private void advanceContinuous(){
        int next=bufferedIndex;
        if(next<0 || next!=following() || stopAfterTrack || restricted() || !ViewingLimits.canStart(this)){
            player.setPlayWhenReady(false);
            finish();
            return;
        }
        updateListening(false);
        stats.stop(this,false,true);
        watchState.edit().putLong(name+".playedAt",System.currentTimeMillis()).remove(name+".position")
                .putLong(name+".completed",System.currentTimeMillis()).apply();
        index=next;
        name=queue.get(next);
        getIntent().putExtra("file",name).putExtra("queueIndex",index).removeExtra("startMs");
        OfflineVideos.playing(this,name);
        continuous.removeMediaSource(0);
        prepareItem(DownloadStorage.file(this,name),null,0,true);
        updateContinuous();
        updateQueueDialog();
        if(session!=null){
            PlaybackNotice.updateReopen(this,session);
            connector.invalidateMediaSessionMetadata();
            connector.invalidateMediaSessionPlaybackState();
        }
        events.onPlayerStateChanged(player.getPlayWhenReady(),player.getPlaybackState());
    }
    private SimpleExoPlayer preview;
    private String previewKey;
    private com.google.android.exoplayer2.trackselection.DefaultTrackSelector previewSelector;
    private final Runnable fadeTick=this::fade;
    private final Runnable checkpoint=new Runnable(){
        @Override public void run(){
            if(!running() || active.get()!=OfflinePlayer.this || restricted())return;
            ListeningQueue.remember(OfflinePlayer.this,getIntent(),name,index,player.getCurrentPosition());
            timer.postDelayed(this,15000);
        }
    };
    private void cancelFade(){
        timer.removeCallbacks(fadeTick);
        if(preview!=null){
            preview.release();
            preview=null;
            previewSelector=null;
            previewKey=null;
            if(player!=null)player.setVolume(1f);
        }
    }
    private boolean running(){
        return player!=null && player.getPlaybackState()==Player.STATE_READY && player.getPlayWhenReady()
                && player.getPlaybackSuppressionReason()==Player.PLAYBACK_SUPPRESSION_REASON_NONE && !isFinishing();
    }
    private void scheduleFade(){
        timer.removeCallbacks(fadeTick);
        if(audioDownload && running() && queue.size()>1 && watchState.getInt("fadeMs",0)>0 &&
                !((android.app.ActivityManager)getSystemService(ACTIVITY_SERVICE)).isLowRamDevice() &&
                !((android.os.PowerManager)getSystemService(POWER_SERVICE)).isPowerSaveMode())timer.post(fadeTick);
        else cancelFade();
    }
    static float gain(long remaining,int duration){
        return duration<=0?0:Math.max(0,Math.min(1,1-remaining/(float)duration));
    }
    private void fade(){
        if(!running() || stopAfterTrack || getSpeed()!=1f || restricted()){cancelFade();return;}
        int ms=watchState.getInt("fadeMs",0);
        long left=player.getDuration()-player.getCurrentPosition();
        if(ms<=0 || left<0 || left>ms+1200 || player.getDuration()<2L*ms){
            cancelFade();
            if(ms>0 && player.getDuration()>=2L*ms)timer.postDelayed(fadeTick,Math.max(100,left-ms-1100));
            return;
        }
        int target=adjacent(1);
        if(target<0){cancelFade();return;}
        String key=queue.get(target);
        if(preview==null){
            if(!getSharedPreferences("offline",0).getBoolean(key+".audioOnly",false)
                    || AudioLibrary.spoken(this,key) || AudioLibrary.spoken(this,name) || !ViewingLimits.canStart(this))return;
            previewKey=key;
            previewSelector=new com.google.android.exoplayer2.trackselection.DefaultTrackSelector();
            preview=ExoPlayerFactory.newSimpleInstance(this,previewSelector);
            preview.setAudioAttributes(com.google.android.exoplayer2.audio.AudioAttributes.DEFAULT,false);
            preview.setVolume(0);
            preview.prepare(new ProgressiveMediaSource.Factory(new DefaultDataSourceFactory(this,"SmartTube"))
                    .createMediaSource(Uri.fromFile(DownloadStorage.file(this,key))));
        }
        if(!key.equals(previewKey) || preview.getPlaybackError()!=null || preview.getPlaybackState()==Player.STATE_ENDED){
            cancelFade();return;
        }
        if(preview.getPlaybackState()==Player.STATE_READY && left<=ms && preview.getDuration()>ms){
            float ratio=gain(left,ms);
            preview.setPlayWhenReady(true);
            preview.setVolume(ratio);
            player.setVolume(1-ratio);
        }
        timer.postDelayed(fadeTick,60);
    }

    private void prepareItem(File file, Bundle state, long position) {
        prepareItem(file,state,position,false);
    }

    private void prepareItem(File file, Bundle state, long position,boolean prepared) {
        if(state==null){counted=false;recent=false;heard=started=0;}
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
            int match = languages.indexOf(requestedCaption);
            selectedCaption = Math.max(0,match);
            captions = match >= 0;
            updateCaptions();
        }
        audioDownload = getSharedPreferences("offline",0).getBoolean(name+".audioOnly",false);
        if (state==null) {
            float listSpeed=getIntent().getFloatExtra("playlistSpeed",0);
            setSpeed(getIntent().getFloatExtra("speed",listSpeed>0?listSpeed:watchState.getFloat(speedKey(),1f)));
            getIntent().removeExtra("speed");
        }
        video.setVisibility(audioDownload ? View.INVISIBLE : View.VISIBLE);
        music.setVisibility(View.GONE);
        item.title = getSharedPreferences("offline",0).getString(name,name);
        channel = new OfflineMetadata(this,name).data.optString("Channel");
        if (audioDownload) {
            MusicTags tags = AudioLibrary.tags(this,name);
            item.title = tags.title;
            channel = tags.artist;
            toolbar.show(false,false);
            bindArtwork(tags);
        }
        item.author = (channel.isEmpty() ? "" : channel + " · ") + getString(audioDownload ? R.string.touch_audio_only : R.string.tablet_downloads);
        toolbar.removeCallbacks(hide);
        toolbar.queueChanged();
        if (!audioDownload && !pip()) reveal();
        if(!prepared){
            continuous=continuousEnabled()?new ConcatenatingMediaSource(media):null;
            updateContinuous();
            player.prepare(continuous==null?media:continuous,true,true);
            if (position > 0) player.seekTo(position);
        }
        if (!restricted()) ListeningQueue.remember(this,getIntent(),name,index,position);
    }

    private File currentCover;
    private void bindArtwork(MusicTags tags){
        currentCover=MusicArtwork.file(this,DownloadStorage.file(this,name));
        android.graphics.BitmapFactory.Options options=new android.graphics.BitmapFactory.Options();
        options.inJustDecodeBounds=true;
        android.graphics.BitmapFactory.decodeFile(currentCover.getPath(),options);
        options.inJustDecodeBounds=false;
        options.inSampleSize=1;
        while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>1024)options.inSampleSize*=2;
        android.graphics.Bitmap bitmap=android.graphics.BitmapFactory.decodeFile(currentCover.getPath(),options);
        music.bind(name,bitmap==null ? MusicArtwork.placeholder(this,tags.artist,tags.title)
                : new android.graphics.drawable.BitmapDrawable(getResources(),bitmap),tags);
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
        if (audioDownload) { music.refresh(); return; }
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
    @Override public void setPlayWhenReady(boolean play) {
        CarPlayback carPlayer=car.get();
        if(play && !player.getPlayWhenReady()){
            long position=carPlayer==null?-1:carPlayer.pauseForPhone(restricted()?null:name);
            if(handedOff && !restricted() && LocalHistory.allowed(this))
                position=resumeAfterHandoff(watchState,name,position);
            if(position>=0 && player.isCurrentWindowSeekable())player.seekTo(position);
        }
        player.setPlayWhenReady(play);
    }
    @Override public boolean isOverlayShown() { return toolbar.isShown(); }
    @Override public void touchActivity() {
        toolbar.removeCallbacks(hide);
        if (!audioDownload && player != null && player.getPlayWhenReady()) toolbar.postDelayed(hide,4000);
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
            requestedCaption = captions ? languages.get(0) : null;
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
                    requestedCaption = captions ? languages.get(selectedCaption) : null;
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
                    if (event.getRepeatCount()==0) setPlayWhenReady(!player.getPlayWhenReady());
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
        new AlertDialog.Builder(this).setTitle(R.string.ux_speed)
                .setNeutralButton(R.string.ux_reset,(dialog,which)->{
                    applySpeed(1f);
                }).setItems(labels,(d,i) -> {
            applySpeed(values[i]);
        }).show();
    }

    private void applySpeed(float speed){
        if(!queue.isEmpty() || getIntent().hasExtra("playlistSpeed"))getIntent().putExtra("playlistSpeed",speed);
        setSpeed(speed);
        updateContinuous();
        if(!restricted()){
            String playlist=getIntent().getStringExtra("offlinePlaylist");
            if(playlist!=null)PlaylistSync.setSpeed(this,playlist,speed);
            else watchState.edit().putFloat(speedKey(),speed).apply();
            ListeningQueue.remember(this,getIntent(),name,index,player.getCurrentPosition());
        }
        if(session!=null)PlaybackNotice.updateReopen(this,session);
        music.refresh();
    }

    private String speedKey() {
        return audioDownload && !AudioLibrary.spoken(this,name)
                ? "musicSpeed" : "spokenSpeed";
    }

    private void setSpeed(float value) {
        player.setPlaybackParameters(new PlaybackParameters(value));
        scheduleFade();
    }

    boolean favorite() { return AudioLibrary.favorite(this,name); }
    void toggleFavorite() { if (accessible()) AudioLibrary.toggle(this,name); }
    boolean repeating() { return getIntent().getBooleanExtra("repeatQueue",false); }
    boolean shuffled() { return getIntent().getBooleanExtra("shuffleQueue",false); }
    String sleepLabel(){
        if(stopAfterTrack)return getString(R.string.ux_track_end);
        if(sleepAt<=0)return "";
        long remaining=Math.max(1,sleepAt-android.os.SystemClock.elapsedRealtime());
        return getString(R.string.ux_timer_left,(remaining+59999)/60000);
    }
    boolean sleeping() { return stopAfterTrack || sleepAt > 0; }

    private void syncQueue() {
        cancelFade();
        scheduleFade();
        if(index<0 || index>=queue.size() || !name.equals(queue.get(index)))index=queue.indexOf(name);
        updateContinuous();
        getIntent().putExtra("queueIndex",index).putExtra("queueToken",ListeningQueue.store(this,queue,restricted()));
        updateQueueDialog();
        if (!restricted()) ListeningQueue.remember(this,getIntent(),name,index,player.getCurrentPosition());
        if (session != null) {
            PlaybackNotice.updateReopen(this,session);
            connector.invalidateMediaSessionPlaybackState();
        }
        music.updateNavigation();
    }

    void toggleRepeat() {
        if (queue.isEmpty()) queue.add(name);
        getIntent().putExtra("repeatQueue",!repeating());
        syncQueue();
    }

    void toggleShuffle() {
        if (queue.size()<2) { queueMenu(); return; }
        if (!shuffled()) {
            getIntent().putExtra("originalToken",ListeningQueue.store(this,queue,restricted()));
            getIntent().putExtra("shuffleAnchor",ListeningQueue.occurrence(queue,index));
            queue.remove(index);
            java.util.Collections.shuffle(queue);
            queue.add(0,name);
            index=0;
        } else {
            java.util.ArrayList<String> original = ListeningQueue.read(this,getIntent().getStringExtra("originalToken"));
            if (!original.isEmpty()){
                index=ListeningQueue.originalIndex(queue,index,original,getIntent().getIntExtra("shuffleAnchor",0));
                queue = original;
            }
        }
        getIntent().putExtra("shuffleQueue",!shuffled());
        syncQueue();
    }

    void sleepMenu() {
        int[] minutes = {0,-1,15,30,45,60};
        String[] labels = new String[minutes.length];
        labels[0]=getString(R.string.tablet_off);
        labels[1]=getString(R.string.music_end);
        for (int i=2;i<labels.length;i++) labels[i]=getString(R.string.pad_limit_minutes,minutes[i]);
        new AlertDialog.Builder(this,R.style.TabletDialog).setTitle(R.string.player_sleep_timer)
                .setItems(labels,(d,i) -> {
                    timer.removeCallbacks(sleep);
                    stopAfterTrack = i==1;
                    updateContinuous();
                    scheduleFade();
                    sleepAt = i>1 ? android.os.SystemClock.elapsedRealtime()+minutes[i]*60000L : 0;
                    if (sleepAt>0) timer.postDelayed(sleep,minutes[i]*60000L);
                    music.refresh();
                }).show();
    }

    void audioOptions() {
        String key = name;
        new AlertDialog.Builder(this,R.style.TabletDialog).setTitle(item.title)
                .setItems(new String[]{getString(R.string.music_edit),getString(R.string.audio_export),getString(R.string.tablet_details)},(d,i)-> {
                    if (!accessible() || !key.equals(name)) return;
                    if (i==0) AudioLibrary.edit(this,key,()-> {
                        if (!accessible() || !key.equals(name)) return;
                        MusicTags tags=AudioLibrary.tags(this,key);
                        item.title=tags.title;
                        channel=tags.artist;
                        bindArtwork(tags);
                        setSpeed(watchState.getFloat(speedKey(),1f));
                        if (connector!=null) connector.invalidateMediaSessionMetadata();
                    });
                    else if (i==1) AudioExport.choose(this,new java.util.ArrayList<>(java.util.Collections.singletonList(key)));
                    else new AlertDialog.Builder(this,R.style.TabletDialog).setMessage(new OfflineMetadata(this,key).details(this))
                            .setPositiveButton(android.R.string.ok,null).show();
                }).show();
    }

    private String queueLabel(String key) {
        if (!ListeningQueue.playable(this,key)) return getString(R.string.tablet_unavailable);
        return (getSharedPreferences("offline",0).getBoolean(key+".audioOnly",false)
                ? AudioLibrary.tags(this,key).title : getSharedPreferences("offline",0).getString(key,key));
    }

    private void addTrack() {
        java.util.ArrayList<String> keys = new java.util.ArrayList<>();
        java.util.ArrayList<String> labels = new java.util.ArrayList<>();
        for (Object entry: OfflineVideos.library(this)) if (entry instanceof OfflineVideos.Card) {
            OfflineVideos.Card card = (OfflineVideos.Card)entry;
            if (card.audioOnly && !card.active && !card.key().equals(name)) {
                keys.add(card.key());
                labels.add(card.title+" · "+card.channel);
            }
        }
        if (keys.isEmpty()) { Toast.makeText(this,R.string.tablet_unavailable,Toast.LENGTH_SHORT).show(); return; }
        new AlertDialog.Builder(this,R.style.TabletDialog).setTitle(R.string.music_add)
                .setItems(labels.toArray(new String[0]),(d,i)->new AlertDialog.Builder(this,R.style.TabletDialog)
                        .setTitle(labels.get(i)).setItems(new String[]{getString(R.string.music_next),getString(R.string.music_add)},(choice,where)->{
                            String key=keys.get(i);
                            if (!accessible() || name.equals(key) || !DownloadLibraries.visible(this,key,library)) return;
                            queue.remove(key);
                            queue.add(where==0 ? queue.indexOf(name)+1 : queue.size(),key);
                            getIntent().putExtra("shuffleQueue",false).removeExtra("originalToken");
                            syncQueue();
                        }).show()).show();
    }

    void queueMenu() {
        if (!accessible()) return;
        if (queue.isEmpty()) queue.add(name);
        queueRows=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1);
        queueRows.setNotifyOnChange(false);
        queueDialog=new AlertDialog.Builder(this,R.style.TabletDialog).setTitle(R.string.action_playback_queue)
                .setPositiveButton(R.string.ux_drag,(dialog,which)-> {
                    String current=name;
                    if (!accessible()) return;
                    java.util.ArrayList<String> original=new java.util.ArrayList<>(queue);
                    int currentIndex=index;
                    java.util.ArrayList<Integer> positions=new java.util.ArrayList<>();
                    for(int i=0;i<original.size();i++)positions.add(i);
                    new OrderEditor<>(this,positions,i->(i==currentIndex?"▶  ":"")+queueLabel(original.get(i)),true).show(this,R.string.pad_edit_queue,edited -> {
                        if (!accessible() || !current.equals(name) || index!=currentIndex || !original.equals(queue) || !edited.contains(currentIndex)) {
                            Toast.makeText(this,R.string.pad_queue_changed,Toast.LENGTH_SHORT).show();
                            return;
                        }
                        queue = new java.util.ArrayList<>();
                        for(int pos:edited)queue.add(original.get(pos));
                        index=edited.indexOf(currentIndex);
                        getIntent().putExtra("shuffleQueue",false).removeExtra("originalToken");
                        syncQueue();
                    },null);
                })
                .setNeutralButton(R.string.music_add,(dialog,which)->addTrack())
                .setAdapter(queueRows,(d,i) -> {
                    if (i!=index && !playAt(i,true)) Toast.makeText(this,R.string.tablet_unavailable,Toast.LENGTH_SHORT).show();
                }).show();
        updateQueueDialog();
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

    static void restarted(android.content.SharedPreferences prefs,String file){
        prefs.edit().remove(file+".completed").putInt(file+".position",0)
                .putLong(file+".playedAt",System.currentTimeMillis()).apply();
    }

    private void save() {
        if (handedOff || completed || player == null || restricted() || player.getPlaybackState() == Player.STATE_IDLE) return;
        long pos = player.getCurrentPosition();
        if (player.getDuration() > 1500 && pos >= player.getDuration() - 1500) {
            watchState.edit().putLong(name+".playedAt",System.currentTimeMillis()).remove(name+".position").apply();
            return;
        }
        if(pos==0 && player.getPlaybackState()==Player.STATE_READY)restarted(watchState,name);
        if (pos > 0) watchState.edit().putLong(name+".durationMs",player.getDuration()).putLong(name+".playedAt",System.currentTimeMillis()).putInt(name+".position",(int)pos)
                .remove(name+".completed").apply();
    }

    @Override protected void onPause() {
        if (!handedOff && player!=null && !restricted() && active.get()==this) ListeningQueue.remember(this,getIntent(),name,index,completed ? 0 : player.getCurrentPosition());
        save();
        super.onPause();
    }

    @Override protected void onStop() {
        if (player != null) {
            save();
            // Keep media controls authoritative while away, including a pause from the lock screen.
            keptInBackground = !isFinishing() && !isChangingConfigurations() && accessible()
                    && Build.VERSION.SDK_INT >= 21 && (PlaybackNotice.locked(this)
                        ? getSharedPreferences("tablet_ui",0).getBoolean("offlineLock",true)
                        : session != null && getSharedPreferences("tablet_ui",0).getBoolean("offlineBackground",true));
            resume = player.getPlayWhenReady();
            if (!keptInBackground) player.setPlayWhenReady(false);
        }
        super.onStop();
    }

    @Override protected void onStart() {
        super.onStart();
        minimized=false;
        if (!accessible()) { finish(); return; }
        if (player != null) {
            toolbar.queueChanged();
            if(audioDownload && !MusicArtwork.file(this,DownloadStorage.file(this,name)).equals(currentCover)){
                bindArtwork(AudioLibrary.tags(this,name));
                if(connector!=null)connector.invalidateMediaSessionMetadata();
            }
            if (!keptInBackground) setPlayWhenReady(resume);
            keptInBackground = false;
            reveal();
        }
    }

    @Override protected void onDestroy() {
        cancelFade();
        if (active.get()==this) {
            active.clear();
            OfflineVideos.playing(this,null);
        }
        if (listeningForLock) unregisterReceiver(screen);
        if (queueDialog!=null) queueDialog.dismiss();
        if (session != null) {
            PlaybackNotice.detach(this,session);
            connector.setPlayer(null);
            session.release();
        }
        timer.removeCallbacks(sleep);
        timer.removeCallbacks(checkpoint);
        timer.removeCallbacks(countPlay);
        if (toolbar != null) { toolbar.removeCallbacks(hide); toolbar.show(false,false); }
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
            state.putString("account",account);
            state.putString("library",library);
            state.putBoolean("counted",counted);
            state.putBoolean("recent",recent);
            state.putLong("heard",heard+(started==0?0:android.os.SystemClock.elapsedRealtime()-started));
            state.putBoolean("shuffleQueue",shuffled());
            state.putBoolean("repeatQueue",repeating());
            state.putString("originalToken",getIntent().getStringExtra("originalToken"));
            state.putString("queueToken",getIntent().getStringExtra("queueToken"));
            state.putLong("sleepAt",sleepAt);
            state.putBoolean("stopAfterTrack",stopAfterTrack);
            state.putInt("queueIndex",index);
            state.putInt("position",(int)player.getCurrentPosition());
            state.putBoolean("resume",player.getPlayWhenReady());
            state.putInt("shuffleAnchor",getIntent().getIntExtra("shuffleAnchor",0));
            state.putFloat("playlistSpeed",getIntent().getFloatExtra("playlistSpeed",0));
            state.putFloat("speed",player.getPlaybackParameters().speed);
            state.putString("requestedCaption",requestedCaption);
        }
        super.onSaveInstanceState(state);
    }
}
