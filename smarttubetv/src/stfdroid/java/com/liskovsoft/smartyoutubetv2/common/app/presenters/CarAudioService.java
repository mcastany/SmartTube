package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.app.Notification;
import android.graphics.Bitmap;
import com.google.android.exoplayer2.PlaybackParameters;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.PowerManager;
import android.os.Process;
import android.support.v4.media.MediaBrowserCompat.MediaItem;
import android.support.v4.media.MediaDescriptionCompat;
import android.support.v4.media.MediaMetadataCompat;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;

import androidx.media.MediaBrowserServiceCompat;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.ExoPlaybackException;
import com.google.android.exoplayer2.ExoPlayerFactory;
import com.google.android.exoplayer2.Player;
import com.google.android.exoplayer2.SimpleExoPlayer;
import com.google.android.exoplayer2.audio.AudioAttributes;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.google.android.exoplayer2.trackselection.DefaultTrackSelector;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.VideoStateController;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.CarCatalog.Page;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.CarCatalog.Source;
import com.liskovsoft.smartyoutubetv2.tv.R;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static android.support.v4.media.session.PlaybackStateCompat.*;

public final class CarAudioService extends MediaBrowserServiceCompat implements OfflinePlayer.CarPlayback {
    @Override public long pauseForPhone(String key){
        if(destroyed || !valid() || !foreground && player==null)return -1;
        long pos=foreground && key!=null && key.equals(currentFile) && downloaded && player!=null &&
                LocalHistory.allowed(this)?player.getCurrentPosition():-1;
        if(foreground)save();
        handedOff=true;
        controls.onPause();
        stopForeground(true);
        ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).cancel(NOTICE);
        return pos;
    }
    private static final String CHANNEL = "car_audio";
    private static final int NOTICE = 7143;
    private final Handler main = new Handler();
    private final ExecutorService workers = Executors.newFixedThreadPool(3);
    private final LinkedHashMap<String, Page> pages = new LinkedHashMap<>();
    private final String nonce = UUID.randomUUID().toString();
    private CarCatalog catalog;
    private MediaSessionCompat session;
    private SimpleExoPlayer player;
    private PowerManager.WakeLock wake;
    private String owner;
    private Page queue;
    private Bitmap artwork;
    private final ExecutorService images = Executors.newSingleThreadExecutor();
    private static final String BACK = "smarttube.back15", FORWARD = "smarttube.forward15", SPEED = "smarttube.speed";
    private static final float[] SPEEDS = {1f, 1.25f, 1.5f, 1.75f, 2f, .75f};
    private float speed = 1f;
    private int index, generation;
    private boolean foreground, destroyed, downloaded, recorded;
    private final Runnable timeout = () -> stop(R.string.car_error);
    private final Runnable expire = () -> stop(0);

    @Override public void onCreate() {
        super.onCreate();
        catalog = new CarCatalog(this);
        OfflinePlayer.car=new java.lang.ref.WeakReference<>(this);
        session = new MediaSessionCompat(this, "SmartTube audio");
        session.setCallback(controls);
        Bundle slots = new Bundle();
        slots.putBoolean("android.media.playback.ALWAYS_RESERVE_SPACE_FOR.ACTION_SKIP_TO_PREVIOUS", true);
        slots.putBoolean("android.media.playback.ALWAYS_RESERVE_SPACE_FOR.ACTION_SKIP_TO_NEXT", true);
        session.setExtras(slots);
        session.setFlags(MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS | MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS);
        publish(STATE_NONE, 0);
        setSessionToken(session.getSessionToken());
        wake = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SmartTube:audio");
        wake.setReferenceCounted(false);
        IntentFilter filter = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(noisy, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(noisy, filter);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, getString(R.string.car_channel), NotificationManager.IMPORTANCE_LOW);
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(channel);
        }
    }

    @Override public BrowserRoot onGetRoot(String pkg, int uid, Bundle hints) {
        if (!trusted(pkg, uid)) return null;
        Bundle hintsOut = new Bundle();
        hintsOut.putBoolean(CarCatalog.SEARCH, true);
        hintsOut.putInt(CarCatalog.STYLE, CarCatalog.ROW);
        return new BrowserRoot(CarCatalog.ROOT, hintsOut);
    }

    private boolean trusted(String pkg, int uid) {
        if (uid == Process.myUid() || uid == Process.SYSTEM_UID) return true;
        if (!"com.google.android.projection.gearhead".equals(pkg)
                && !"com.google.android.googlequicksearchbox".equals(pkg)
                && !"com.google.android.gms".equals(pkg)
                && !"com.android.car.media".equals(pkg)
                && !"com.android.bluetooth".equals(pkg)) return false;
        PackageManager manager = getPackageManager();
        try {
            ApplicationInfo host = manager.getApplicationInfo(pkg, 0);
            if (host.uid != uid) return false;
            // Android Auto and Play Services can use different signing keys on the same phone.
            if (systemApp(host)) return true;
            String gms = "com.google.android.gms";
            return systemApp(manager.getApplicationInfo(gms, 0))
                    && manager.checkSignatures(pkg, gms) == PackageManager.SIGNATURE_MATCH;
        } catch (PackageManager.NameNotFoundException missing) {
            return false;
        }
    }

    private static boolean systemApp(ApplicationInfo info) {
        return (info.flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
    }

    @Override public void onLoadChildren(String id, Result<List<MediaItem>> result) {
        load(id, null, result);
    }

    @Override public void onSearch(String query, Bundle extras, Result<List<MediaItem>> result) {
        load(null, query == null ? "" : query.trim(), result);
    }

    private boolean valid() {
        String current = catalog.scope();
        if (owner != null && !owner.equals(current)) {
            pages.clear();
            stop(0);
            notifyChildrenChanged(CarCatalog.ROOT);
        }
        boolean unchanged = owner == null || owner.equals(current);
        owner = current;
        return unchanged && current != null;
    }

    private void load(String parent, String query, Result<List<MediaItem>> result) {
        if (result != null) result.detach();
        boolean sameScope = valid();
        if (owner == null || (!sameScope && result == null)) {
            if (result != null) result.sendResult(Collections.emptyList());
            else stop(R.string.car_error);
            return;
        }
        String scope = owner;
        int request = generation;
        Page folder = pages.get(parent);
        Page resume = CarCatalog.RESUME.equals(parent) || "".equals(query) ? catalog.resume() : null;
        java.util.Map<String, VideoStateService.State> states = catalog.snapshot();
        if (resume != null) {
            VideoStateService.State phone = phoneState();
            if (phone != null && !resume.hidden.contains(phone.video.videoId)) {
                states.put(phone.video.videoId, phone);
                resume.tracks.remove(phone.video);
                resume.tracks.add(0, phone.video);
            }
        }
        workers.execute(() -> {
            Page loaded;
            try {
                Page raw = folder != null && (!folder.tracks.isEmpty() || !folder.items.isEmpty())
                        ? folder : catalog.load(parent, folder, query, resume);
                loaded = catalog.describe(raw, parent, scope, states);
            } catch (RuntimeException error) {
                android.util.Log.w("CarAudio", "Browse failed: " + error.getClass().getSimpleName());
                loaded = null;
            }
            Page page = loaded;
            main.post(() -> {
                if (destroyed) return;
                boolean accepted = valid() && scope.equals(owner) && page != null;
                if (accepted) {
                    if (!page.tracks.isEmpty()) pages.put(page.key, page);
                    for (Page child : page.folders) if (child != null) pages.put(child.key, child);
                    while (pages.size() > 150) pages.remove(pages.keySet().iterator().next());
                }
                if (result != null) {
                    if (!accepted) {
                        // A null children result invokes the host's onError instead of a misleading empty view.
                        result.sendResult(null);
                        return;
                    }
                    List<MediaItem> visible = new ArrayList<>(page.items);
                    if (page.more != null) visible.add(new MediaItem(new MediaDescriptionCompat.Builder()
                            .setMediaId(page.more).setTitle(getString(R.string.car_more)).build(),MediaItem.FLAG_BROWSABLE));
                    result.sendResult(visible);
                }
                else if (request == generation) {
                    if (!accepted || page.tracks.isEmpty()) stop(accepted ? R.string.car_empty : R.string.car_error);
                    else if (query != null && !query.isEmpty() && page.tracks.size()>1
                            && CarCatalog.matchRank(page.tracks.get(0).getTitle(),query)==0
                            && CarCatalog.matchRank(page.tracks.get(1).getTitle(),query)==0)
                        stop(R.string.car_choose);
                    else play(page, 0);
                }
            });
        });
    }

    private final MediaSessionCompat.Callback controls = new MediaSessionCompat.Callback() {
        @Override public void onPlayFromMediaId(String id, Bundle extras) {
            if (!valid()) return;
            List<Page> recent = new ArrayList<>(pages.values());
            Collections.reverse(recent);
            for (Page page : recent) {
                for (int i = 0; i < page.items.size(); i++) {
                    if (page.items.get(i).isPlayable() && page.items.get(i).getMediaId().equals(id)) {
                        play(page, i);
                        return;
                    }
                }
            }
            String scope = owner;
            int request = ++generation;
            java.util.Map<String,VideoStateService.State> states = catalog.snapshot();
            workers.execute(() -> {
                Page restored = null;
                try {
                    Page raw = catalog.restore(scope,id);
                    raw.ordered = true;
                    restored = catalog.describe(raw,null,scope,states);
                } catch (RuntimeException ignored) { }
                Page selected = restored;
                main.post(() -> {
                    if (destroyed || request != generation || !valid() || !scope.equals(owner)) return;
                    if (selected != null) for (int i=0;i<selected.items.size();i++) {
                        if (selected.items.get(i).getMediaId().equals(id)) {
                            play(selected,i);
                            return;
                        }
                    }
                    stop(catalog.online() ? R.string.car_error : R.string.car_offline);
                });
            });
        }
        @Override public void onPlayFromSearch(String query, Bundle extras) {
            if (!valid() || !ViewingLimits.canStart(CarAudioService.this)) return;
            reset();
            queue = null;
            session.setMetadata(null);
            session.setQueue(null);
            if (begin()) load(null, query == null ? "" : query.trim(), null);
        }
        @Override public void onPlay() {
            if (!valid() || !ViewingLimits.canStart(CarAudioService.this)) return;
            if (player != null) {
                main.removeCallbacks(expire);
                long position=OfflinePlayer.handOff(currentFile);
                if(handedOff && LocalHistory.allowed(CarAudioService.this)){
                    if(downloaded)position=OfflinePlayer.resumeAfterHandoff(progress(),currentFile,position);
                    else if(queue!=null){
                        VideoStateService.State latest=VideoStateService.instance(CarAudioService.this)
                                .getByVideoId(queue.tracks.get(index).videoId);
                        if(latest!=null)position=TabletPolicy.unfinished(latest.positionMs,latest.durationMs)?latest.positionMs:0;
                    }
                }
                if(position>=0 && player.isCurrentWindowSeekable())player.seekTo(position);
                if(downloaded){
                    speed=progress().getFloat(localSpeedKey(),speed);
                    player.setPlaybackParameters(new PlaybackParameters(speed));
                }
                player.setPlayWhenReady(true);
                if (!player.getPlayWhenReady()) paused();
            } else if (queue != null) play(queue,index,true);
            else onPlayFromSearch("", null);
        }
        @Override public void onPause() {
            if (player != null) {
                player.setPlayWhenReady(false);
                if (foreground) paused();
            }
            else if (foreground) {
                reset();
                paused();
            }
        }
        @Override public void onStop() { stop(0); }
        @Override public void onSkipToNext() { advance(false); }
        @Override public void onSetRepeatMode(int mode) {
            session.setRepeatMode(mode);
        }
        @Override public void onSetShuffleMode(int mode) {
            session.setShuffleMode(mode);
        }
        @Override public void onSkipToPrevious() {
            if(!valid())return;
            if(queue==null){stop(R.string.ux_no_queue);return;}
            Page page=queue;
            int candidate=index-1;
            while(true){
                for(int i=candidate;i>=0;i--)if(!broken.contains(page.tracks.get(i).videoId)){
                    play(page,i,false);
                    return;
                }
                if(previousPages.isEmpty())return;
                page=previousPages.pop();
                candidate=page.tracks.size()-1;
            }
        }
        @Override public void onSkipToQueueItem(long id) {
            if (id >= 0 && id < Integer.MAX_VALUE) play(queue, (int) id,false);
        }
        @Override public void onRewind() {
            if (player != null) onSeekTo(player.getCurrentPosition() - PlaybackNotice.step(CarAudioService.this)*1000L);
        }
        @Override public void onFastForward() {
            if (player != null) onSeekTo(player.getCurrentPosition() + PlaybackNotice.step(CarAudioService.this)*1000L);
        }
        @Override public void onCustomAction(String action, Bundle extras) {
            if ("smarttube.restartQueue".equals(action) && queue!=null && valid()) {
                restart(session.getController().getShuffleMode()==PlaybackStateCompat.SHUFFLE_MODE_ALL);
                return;
            }
            if (BACK.equals(action)) onRewind();
            if (FORWARD.equals(action)) onFastForward();
            if (SPEED.equals(action)) {
                int next = 0;
                for (int i = 0; i < SPEEDS.length; i++) if (speed == SPEEDS[i]) next = (i + 1) % SPEEDS.length;
                onSetPlaybackSpeed(SPEEDS[next]);
            }
        }
        @Override public void onSetPlaybackSpeed(float value) {
            if (!valid() || player == null || !(value >= .5f && value <= 2f)) return;
            speed = value;
            if(downloaded)progress().edit().putFloat(localSpeedKey(),speed).apply();
            else getSharedPreferences("car_audio", 0).edit().putFloat(LocalHistory.owner(CarAudioService.this), speed).apply();
            player.setPlaybackParameters(new PlaybackParameters(speed));
            metadata();
            publishTransport();
        }
        @Override public void onSeekTo(long position) {
            if (valid() && player != null && player.isCurrentWindowSeekable()) {
                long target=seekTarget(position,player.getDuration());
                player.seekTo(target);
                if(target==0 && !handedOff && recorded && LocalHistory.allowed(CarAudioService.this)){
                    if(downloaded)OfflinePlayer.restarted(progress(),currentFile);
                    save();
                }
                publishTransport();
            }
        }
    };

    private boolean begin() {
        session.setActive(true);
        publish(STATE_BUFFERING, 0);
        main.postDelayed(timeout, 45000);
        main.postDelayed(check, 1000);
        try {
            if (!foreground) {
                Intent intent = new Intent(this, CarAudioService.class);
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent);
                else startService(intent);
            }
            notice(true);
            return true;
        } catch (IllegalStateException | SecurityException denied) {
            stop(R.string.car_error);
            return false;
        }
    }

    private final java.util.Deque<Page> previousPages = new java.util.ArrayDeque<>();

    private final java.util.Set<String> broken=new java.util.HashSet<>();

    private void skipBroken() {
        if (queue==null || !valid()) return;
        String id=queue.tracks.get(index).videoId;
        if (!broken.add(id)) { stop(R.string.ux_no_playable); return; }
        android.widget.Toast.makeText(this,getString(R.string.touch_skip_missing,1),android.widget.Toast.LENGTH_SHORT).show();
        advance(false);
    }

    private boolean hasPrevious(){
        if(queue==null)return false;
        if(queue.playable(index-1,-1,broken)>=0)return true;
        for(Page page:previousPages)
            if(page.playable(page.tracks.size()-1,-1,broken)>=0)return true;
        return false;
    }

    private boolean hasNext(){
        if(queue==null)return false;
        Page child=queue.continuation();
        return queue.playable(index+1,1,broken)>=0 || (child!=null && child.playable(0,1,broken)>=0);
    }

    private void restart(boolean shuffle){
        Page first=previousPages.isEmpty()?queue:previousPages.getLast();
        previousPages.clear();
        if(!shuffle && first.originalOrder==null && broken.isEmpty()){
            play(first,0,false);
            return;
        }
        Page order=first.playableOrder(-1,shuffle,broken);
        if(order.tracks.isEmpty())stop(R.string.ux_no_playable);
        else resolvePage(order,0,null);
    }

    private void advance(boolean automatic) {
        if (!valid()) return;
        if(queue==null){if(!automatic)stop(R.string.ux_no_queue);return;}
        int repeat=session.getController().getRepeatMode();
        if (automatic && repeat==PlaybackStateCompat.REPEAT_MODE_ONE) {
            play(queue,index,false);
            return;
        }
        boolean shuffle=session.getController().getShuffleMode()==PlaybackStateCompat.SHUFFLE_MODE_ALL;
        if(shuffle!=queue.shuffled && hasNext()){
            Page order=queue.playableOrder(index,shuffle,broken);
            if(index+1<queue.tracks.size())resolvePage(order,index+1,null);
            else {
                order.tracks.subList(0,index+1).clear();
                resolvePage(order,0,queue);
            }
            return;
        }
        int next=queue.playable(index+1,1,broken);
        if(next>=0){
            play(queue,next,false);
            return;
        }
        Page child=queue.continuation();
        if(child!=null && child.playable(0,1,broken)>=0){
            resolvePage(broken.isEmpty()?child:child.playableOrder(-1,shuffle,broken),0,queue);
            return;
        }
        if(repeat==PlaybackStateCompat.REPEAT_MODE_ALL)restart(shuffle);
        else if(broken.contains(queue.tracks.get(index).videoId))stop(R.string.ux_no_playable);
        else if(automatic)stop(0);
    }

    private void resolvePage(Page raw,int target,Page previous) {
        String scope=owner;
        reset();
        int request=generation;
        if (!begin()) return;
        java.util.Map<String,VideoStateService.State> states=catalog.snapshot();
        workers.execute(() -> {
            Page result;
            try { result=catalog.describe(raw,null,scope,states); }
            catch (RuntimeException error) { result=null; }
            Page next=result;
            main.post(() -> {
                if (destroyed || request!=generation || !valid() || !scope.equals(owner)) return;
                if (next==null || target>=next.tracks.size()) { stop(R.string.ux_no_queue); return; }
                if (previous!=null) previousPages.push(previous);
                play(next,target,false);
            });
        });
    }

    private void play(Page page, int target) {
        previousPages.clear();
        broken.clear();
        play(page,target,true);
    }

    private void play(Page page, int target, boolean resume) {
        if (page == null || target < 0 || target >= page.tracks.size() || !valid()) return;
        if (!ViewingLimits.canStart(this)) {
            stop(R.string.car_error);
            return;
        }
        reset();
        queue = page;
        index = target;
        speed = getSharedPreferences("car_audio", 0).getFloat(LocalHistory.owner(this), 1f);
        List<MediaSessionCompat.QueueItem> items = new ArrayList<>();
        for (int i = 0; i < page.items.size(); i++) {
            // Browse subtitles include a snapshot of remaining time. The queue has its own live clock.
            MediaDescriptionCompat item = page.items.get(i).getDescription();
            MediaDescriptionCompat description = new MediaDescriptionCompat.Builder()
                    .setMediaId(item.getMediaId()).setTitle(item.getTitle()).setIconUri(item.getIconUri())
                    .setSubtitle(page.tracks.get(i).getAuthor()).build();
            items.add(new MediaSessionCompat.QueueItem(description, i));
        }
        session.setQueue(items);
        metadata();
        if (!begin()) return;
        Video video = page.tracks.get(target);
        int request = generation;
        android.net.Uri cover = page.items.get(target).getDescription().getIconUri();
        images.execute(() -> {
            Bitmap bitmap = CarArtwork.bitmap(this, cover);
            main.post(() -> {
                if (destroyed || request != generation || bitmap == null || !valid()) return;
                artwork = bitmap;
                metadata();
                if (foreground) notice(player==null || player.getPlaybackState()!=Player.STATE_READY || player.isPlaying());
            });
        });
        workers.execute(() -> {
            Source resolved;
            try {
                resolved = catalog.resolve(video);
            } catch (RuntimeException error) {
                android.util.Log.w("CarAudio", "Resolve failed: " + error.getClass().getSimpleName());
                resolved = null;
            }
            Source source = resolved;
            main.post(() -> {
                if (destroyed || !valid() || request != generation) return;
                if (source==null && page.items.get(target).getDescription().getExtras()!=null &&
                        page.items.get(target).getDescription().getExtras().getLong("android.media.extra.DOWNLOAD_STATUS")==2L) skipBroken();
                else if (source == null || (!source.downloaded && !catalog.online())) stop(catalog.online()?R.string.ux_no_playable:R.string.car_offline);
                else {
                    try {
                        prepare(video, source, resume);
                    } catch (RuntimeException unavailable) {
                        if (source.downloaded) skipBroken(); else stop(R.string.car_error);
                    }
                }
            });
        });
    }

    private VideoStateService.State phoneState() {
        if (!LocalHistory.allowed(this)) return null;
        PlaybackPresenter playback = PlaybackPresenter.instance(this);
        PlaybackView phone = playback.getPlayer();
        VideoStateController controller = playback.getController(VideoStateController.class);
        if (phone == null || !phone.isEngineInitialized()
                || controller == null || controller.isPrivateSession()) return null;
        Video video = phone.getVideo();
        if (video == null || video.videoId == null || video.isLive || video.isShorts
                || !TabletPolicy.unfinished(phone.getPositionMs(), phone.getDurationMs())) return null;
        if (!phone.getPlayWhenReady() && VideoStateService.instance(this).getByVideoId(video.videoId) != null) return null;
        return new VideoStateService.State(video, phone.getPositionMs(), phone.getDurationMs(), phone.getSpeed());
    }

    private String currentFile;
    private boolean musicFile,playCounted,handedOff;
    private long heard,started;
    private String localSpeedKey(){
        return musicFile && !AudioLibrary.spoken(this,currentFile)?"musicSpeed":"spokenSpeed";
    }
    private void listen(boolean playing){
        long now=android.os.SystemClock.elapsedRealtime();
        if(started!=0)heard+=now-started;
        started=0;
        if(!musicFile || playCounted || player==null || owner==null ||
                !owner.equals(catalog.scope()) || !LocalHistory.allowed(this))return;
        if(heard>=AudioLibrary.threshold(player.getDuration())){
            playCounted=true;
            AudioLibrary.listened(this,currentFile);
        }else if(playing)started=now;
    }

    private void prepare(Video video, Source source, boolean resume) {
        VideoStateService.State phone = phoneState();
        downloaded = source.downloaded;
        currentFile = source.filename;
        musicFile=downloaded && currentFile!=null && getSharedPreferences("offline",0).getBoolean(currentFile+".audioOnly",false);
        if(downloaded)speed=progress().getFloat(localSpeedKey(),1f);
        long handoff=OfflinePlayer.handOff(currentFile);
        OfflineVideos.playing(this,currentFile);
        if (PlaybackPresenter.instance(this).getPlayer() != null && PlaybackPresenter.instance(this).getPlayer().isEngineInitialized())
            PlaybackPresenter.instance(this).getPlayer().setPlayWhenReady(false);
        DefaultTrackSelector selector = new DefaultTrackSelector();
        player = ExoPlayerFactory.newSimpleInstance(this, selector);
        DefaultTrackSelector.ParametersBuilder params = selector.buildUponParameters();
        for (int i = 0; i < player.getRendererCount(); i++)
            params.setRendererDisabled(i, player.getRendererType(i) != C.TRACK_TYPE_AUDIO);
        params.setPreferredAudioLanguage(PlayerData.instance(this).getAudioLanguage());
        selector.setParameters(params);
        player.setAudioAttributes(AudioAttributes.DEFAULT, true);
        player.setPlaybackParameters(new PlaybackParameters(speed));
        player.addListener(listener);
        long position = 0;
        if (LocalHistory.allowed(this)) {
            VideoStateService.State state = VideoStateService.instance(this).getByVideoId(video.videoId);
            if (state != null && TabletPolicy.unfinished(state.positionMs, state.durationMs)) position = state.positionMs;
            if (downloaded) {
                String name = currentFile;
                long completed = progress().getLong(name+".completed",0);
                if (state == null || CarCatalog.preferFile(state.timestamp,progress().getLong(name+".playedAt",0),completed))
                    position = completed > 0 ? 0 : progress().getInt(name + ".position", (int) position);
            }
        }
        if (phone != null && video.videoId.equals(phone.video.videoId)) position = phone.positionMs;
        if(handoff>=0)position=handoff;
        else if(phone!=null && video.videoId.equals(phone.video.videoId) && !downloaded && resume){
            speed=phone.speed;
            player.setPlaybackParameters(new PlaybackParameters(speed));
        }
        player.prepare(source.media);
        if (resume && position > 0) player.seekTo(position);
        player.setPlayWhenReady(true);
        if (!player.getPlayWhenReady()) paused();
    }

    private void publishTransport(){
        if(player==null)return;
        boolean buffering=player.getPlayWhenReady() && player.getPlaybackState()==Player.STATE_BUFFERING;
        publish(player.isPlaying()?STATE_PLAYING:buffering?STATE_BUFFERING:STATE_PAUSED,0);
    }

    private final Player.EventListener listener = new Player.EventListener() {
        @Override public void onPlaybackSuppressionReasonChanged(int reason){
            if(player==null)return;
            if(player.getPlaybackState()==Player.STATE_READY && player.getPlayWhenReady()){
                onPlayerStateChanged(true,Player.STATE_READY);
            }
        }
        @Override public void onPlayerError(ExoPlaybackException error) { main.post(() -> {
            android.util.Log.w("CarAudio", "Playback failed, type " + error.type);
            if (player != null && player.getPlaybackError() == error) {
                if (downloaded) skipBroken(); else stop(R.string.car_error);
            }
        }); }
        @Override public void onPlayerStateChanged(boolean play, int state) {
            boolean playing = play && state == Player.STATE_READY;
            boolean active=playing && player.isPlaying();
            listen(active);
            if (!ViewingLimits.state(CarAudioService.this, player, active)) return;
            if(playing && !active){
                main.removeCallbacks(timeout);
                publishTransport();
                if(foreground)notice(false);
                return;
            }
            if (state == Player.STATE_ENDED) {
                SimpleExoPlayer ended = player;
                main.post(() -> {
                    if (player != ended) return;
                    advance(true);
                });
            } else if (playing) {
                handedOff=false;
                main.removeCallbacks(timeout);
                main.removeCallbacks(expire);
                if (!wake.isHeld()) wake.acquire();
                metadata();
                publishTransport();
                notice(player.isPlaying());
                if (!recorded && valid() && queue != null) {
                    recorded = true;
                    if(downloaded && currentFile!=null){
                        AudioLibrary.recent(CarAudioService.this,currentFile);
                        notifyChildrenChanged(CarCatalog.PLAYED);
                    }
                    Video video = queue.tracks.get(index);
                    LocalHistory.record(CarAudioService.this, video.videoId, video.getTitle(), false);
                }
            } else if (!play && recorded) paused();
            else if (play && state == Player.STATE_BUFFERING) {
                main.removeCallbacks(timeout);
                main.postDelayed(timeout, 45000);
                publish(STATE_BUFFERING, 0);
            }
        }
    };

    private void paused() {
        main.removeCallbacks(timeout);
        main.removeCallbacks(expire);
        main.postDelayed(expire, 300000);
        if (wake.isHeld()) wake.release();
        main.removeCallbacks(check);
        main.postDelayed(check, 1000);
        save();
        publish(STATE_PAUSED, 0);
        if(!handedOff)notice(false);
        stopForeground(handedOff);
        foreground = false;
    }

    private final Runnable check = new Runnable() {
        int ticks;
        @Override public void run() {
            if (destroyed || !valid()) return;
            if(player!=null)listen(player.isPlaying());
            if (++ticks % 15 == 0 && player!=null && player.isPlaying()) save();
            main.postDelayed(this, 1000);
        }
    };

    private SharedPreferences progress() {
        return DownloadLibraries.state(this, DownloadLibraries.current(this));
    }

    static long seekTarget(long position,long duration){
        return Math.max(0,duration>0?Math.min(position,duration):position);
    }

    private void save() {
        if (handedOff || !recorded || player == null || owner == null || !owner.equals(catalog.scope()) || !LocalHistory.allowed(this)) return;
        Video video = queue.tracks.get(index);
        long pos = player.getCurrentPosition(), duration = player.getDuration();
        if (duration <= 0 || pos < 0 || pos==0 && player.getPlaybackState()==Player.STATE_IDLE) return;
        if (downloaded) {
            String name = currentFile;
            SharedPreferences.Editor edit = progress().edit();
            if (player.getPlaybackState() == Player.STATE_ENDED || duration>1500 && duration - pos <= 1500)
                edit.remove(name + ".position").putLong(name + ".completed", System.currentTimeMillis());
            else edit.putInt(name + ".position", (int) pos).remove(name + ".completed");
            edit.putLong(name+".playedAt",System.currentTimeMillis()).apply();
        }
        VideoStateService states = VideoStateService.instance(this);
        states.save(new VideoStateService.State(video, pos, duration, speed));
        if (!player.getPlayWhenReady() || player.getPlaybackState() == Player.STATE_ENDED) states.persistNow();
        notifyChildrenChanged(CarCatalog.RESUME);
        if (downloaded) notifyChildrenChanged(CarCatalog.DOWNLOADS);
    }

    private void reset() {
        listen(false);
        started=heard=0;
        playCounted=musicFile=false;
        OfflineVideos.playing(this,null);
        generation++;
        main.removeCallbacks(timeout);
        main.removeCallbacks(expire);
        main.removeCallbacks(check);
        if (player != null) {
            save();
            player.removeListener(listener);
            ViewingLimits.state(this, player, false);
            player.release();
            player = null;
        }
        recorded = false;
        artwork = null;
        if (wake.isHeld()) wake.release();
    }

    private void stop(int error) {
        reset();
        queue = null;
        previousPages.clear();
        session.setQueue(null);
        session.setMetadata(null);
        publish(error == 0 ? STATE_STOPPED : STATE_ERROR, error);
        session.setActive(false);
        stopForeground(true);
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(NOTICE);
        foreground = false;
        stopSelf();
    }

    private void metadata() {
        MediaDescriptionCompat item = queue.items.get(index).getDescription();
        String artist = queue.tracks.get(index).getAuthor();
        String subtitle = speed == 1f ? artist : (artist == null ? "" : artist + " · ") + speed + "×";
        session.setMetadata(new MediaMetadataCompat.Builder()
                .putText(MediaMetadataCompat.METADATA_KEY_DISPLAY_TITLE, item.getTitle())
                .putText(MediaMetadataCompat.METADATA_KEY_DISPLAY_SUBTITLE, subtitle)
                .putText(MediaMetadataCompat.METADATA_KEY_MEDIA_ID, item.getMediaId())
                .putText(MediaMetadataCompat.METADATA_KEY_TITLE, item.getTitle())
                .putText(MediaMetadataCompat.METADATA_KEY_ARTIST, artist)
                .putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, artwork)
                .putString(MediaMetadataCompat.METADATA_KEY_ALBUM_ART_URI, String.valueOf(item.getIconUri()))
                .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, player == null ? -1 : player.getDuration()).build());
    }

    private void publish(int state, int error) {
        long actions = ACTION_PLAY | ACTION_PLAY_FROM_MEDIA_ID | ACTION_PLAY_FROM_SEARCH | ACTION_PLAY_PAUSE | ACTION_STOP;
        if (state == STATE_BUFFERING || state == STATE_PLAYING) actions |= ACTION_PAUSE;
        if (player != null && player.isCurrentWindowSeekable()) actions |= ACTION_SEEK_TO | ACTION_FAST_FORWARD | ACTION_REWIND;
        if (queue != null) {
            actions |= ACTION_SKIP_TO_QUEUE_ITEM | ACTION_SET_REPEAT_MODE | ACTION_SET_SHUFFLE_MODE;
            if (hasPrevious()) actions |= ACTION_SKIP_TO_PREVIOUS;
            if (hasNext()) actions |= ACTION_SKIP_TO_NEXT;
        }
        if (player != null && Build.VERSION.SDK_INT >= 29) actions |= android.media.session.PlaybackState.ACTION_SET_PLAYBACK_SPEED;
        PlaybackStateCompat.Builder builder = new PlaybackStateCompat.Builder().setActions(actions)
                .setState(state, player == null ? 0 : player.getCurrentPosition(), state == STATE_PLAYING ? speed : 0f);
        if ((actions & ACTION_SEEK_TO) != 0) {
            builder.addCustomAction(BACK, PlaybackNotice.jumpTitle(-PlaybackNotice.step(this)),PlaybackNotice.jumpIcon(-1));
            builder.addCustomAction(FORWARD, PlaybackNotice.jumpTitle(PlaybackNotice.step(this)),PlaybackNotice.jumpIcon(1));
        }
        if (player != null) builder.addCustomAction(SPEED, getString(R.string.car_speed, Float.toString(speed)), R.drawable.car_speed);
        if (queue != null) {
            builder.setActiveQueueItemId(index);
            builder.addCustomAction("smarttube.restartQueue",getString(R.string.car_restart_queue),android.R.drawable.ic_media_previous);
        }
        if (error != 0) builder.setErrorMessage(ERROR_CODE_APP_ERROR, getString(error));
        session.setPlaybackState(builder.build());
    }

    private PendingIntent command(int action) {
        Intent intent = new Intent(this, CarAudioService.class).putExtra("key", nonce).putExtra("command", action);
        return PendingIntent.getService(this, action, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private void notice(boolean playing) {
        Notification.Builder builder = new Notification.Builder(this).setSmallIcon(R.drawable.car_audio)
                .setOnlyAlertOnce(true).setOngoing(playing).setDeleteIntent(command(0))
                .setContentTitle(queue == null ? getString(R.string.car_channel) : queue.items.get(index).getDescription().getTitle());
        if(!broken.isEmpty())builder.setSubText(getString(R.string.touch_skip_missing,broken.size()));
        if (artwork != null) {
            builder.setLargeIcon(artwork).setColor(artwork.getPixel(artwork.getWidth() / 2, artwork.getHeight() / 2));
            if (Build.VERSION.SDK_INT >= 26) builder.setColorized(true);
        }
        if (Build.VERSION.SDK_INT >= 26) builder.setChannelId(CHANNEL);
        int count = 1;
        if (hasPrevious()) {
            builder.addAction(android.R.drawable.ic_media_previous, getString(R.string.car_previous), command(1));
            count++;
        }
        if (playing) builder.addAction(android.R.drawable.ic_media_pause, getString(R.string.car_pause), command(2));
        else builder.addAction(android.R.drawable.ic_media_play, getString(R.string.car_play), command(3));
        if (hasNext()) {
            builder.addAction(android.R.drawable.ic_media_next, getString(R.string.car_next), command(4));
            count++;
        }
        builder.setStyle(new Notification.MediaStyle().setMediaSession((android.media.session.MediaSession.Token)
                session.getSessionToken().getToken()).setShowActionsInCompactView(count == 3 ? new int[]{0,1,2}
                        : count == 2 ? new int[]{0,1} : new int[]{0}));
        if (playing) {
            startForeground(NOTICE, builder.build());
            foreground = true;
        } else ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(NOTICE, builder.build());
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && nonce.equals(intent.getStringExtra("key"))) {
            switch (intent.getIntExtra("command", -1)) {
                case 0: controls.onStop(); break;
                case 1: controls.onSkipToPrevious(); break;
                case 2: controls.onPause(); break;
                case 3: controls.onPlay(); break;
                case 4: controls.onSkipToNext(); break;
            }
        } else if (!foreground) stopSelf(startId);
        return START_NOT_STICKY;
    }

    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { controls.onPause(); }
    };

    @Override public void onDestroy() {
        destroyed = true;
        if(OfflinePlayer.car.get()==this)OfflinePlayer.car.clear();
        unregisterReceiver(noisy);
        stop(0);
        workers.shutdownNow();
        images.shutdownNow();
        main.removeCallbacksAndMessages(null);
        session.release();
        super.onDestroy();
    }
}
