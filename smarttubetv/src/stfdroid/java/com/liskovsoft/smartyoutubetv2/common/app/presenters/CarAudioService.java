package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.app.Notification;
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

public final class CarAudioService extends MediaBrowserServiceCompat {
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
    private int index, generation;
    private boolean foreground, destroyed, downloaded, recorded;
    private final Runnable timeout = () -> stop(R.string.car_error);
    private final Runnable expire = () -> stop(0);

    @Override public void onCreate() {
        super.onCreate();
        catalog = new CarCatalog(this);
        session = new MediaSessionCompat(this, "SmartTube audio");
        session.setCallback(controls);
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
        return trusted(pkg, uid) ? new BrowserRoot(CarCatalog.ROOT, null) : null;
    }

    private boolean trusted(String pkg, int uid) {
        if (uid == Process.myUid() || uid == Process.SYSTEM_UID) return true;
        if (!"com.google.android.projection.gearhead".equals(pkg)
                && !"com.google.android.googlequicksearchbox".equals(pkg)
                && !"com.google.android.gms".equals(pkg)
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
        if (!valid()) {
            if (result != null) result.sendResult(Collections.emptyList());
            else stop(R.string.car_error);
            return;
        }
        String scope = owner;
        int request = generation;
        Page folder = pages.get(parent);
        Page resume = CarCatalog.RESUME.equals(parent) || "".equals(query) ? catalog.resume() : null;
        workers.execute(() -> {
            Page loaded;
            try {
                loaded = folder != null && !folder.tracks.isEmpty() ? folder : catalog.load(parent, folder, query, resume);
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
                if (result != null) result.sendResult(accepted ? page.items : Collections.emptyList());
                else if (request == generation) {
                    if (!accepted || page.tracks.isEmpty()) stop(accepted ? R.string.car_empty : R.string.car_error);
                    else play(page, 0);
                }
            });
        });
    }

    private final MediaSessionCompat.Callback controls = new MediaSessionCompat.Callback() {
        @Override public void onPlayFromMediaId(String id, Bundle extras) {
            if (!valid()) return;
            for (Page page : pages.values()) {
                for (int i = 0; i < page.items.size(); i++) {
                    if (page.items.get(i).isPlayable() && page.items.get(i).getMediaId().equals(id)) {
                        play(page, i);
                        return;
                    }
                }
            }
            stop(R.string.car_error);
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
                player.setPlayWhenReady(true);
                if (!player.getPlayWhenReady()) paused();
            } else if (queue != null) play(queue, index);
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
        @Override public void onSkipToNext() { play(queue, index + 1); }
        @Override public void onSkipToPrevious() { play(queue, index - 1); }
        @Override public void onSkipToQueueItem(long id) {
            if (id >= 0 && id < Integer.MAX_VALUE) play(queue, (int) id);
        }
        @Override public void onSeekTo(long position) {
            if (valid() && player != null && player.isCurrentWindowSeekable()) {
                player.seekTo(Math.max(0, Math.min(position, player.getDuration())));
                publish(player.getPlayWhenReady() ? STATE_PLAYING : STATE_PAUSED, 0);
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

    private void play(Page page, int target) {
        if (page == null || target < 0 || target >= page.tracks.size() || !valid()) return;
        if (!ViewingLimits.canStart(this)) {
            stop(R.string.car_error);
            return;
        }
        reset();
        queue = page;
        index = target;
        List<MediaSessionCompat.QueueItem> items = new ArrayList<>();
        for (int i = 0; i < page.items.size(); i++) items.add(new MediaSessionCompat.QueueItem(page.items.get(i).getDescription(), i));
        session.setQueue(items);
        metadata();
        if (!begin()) return;
        Video video = page.tracks.get(target);
        int request = generation;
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
                if (source == null || (!source.downloaded && !catalog.online())) stop(R.string.car_error);
                else {
                    try {
                        prepare(video, source);
                    } catch (RuntimeException unavailable) {
                        stop(R.string.car_error);
                    }
                }
            });
        });
    }

    private void prepare(Video video, Source source) {
        downloaded = source.downloaded;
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
        player.addListener(listener);
        long position = 0;
        if (LocalHistory.allowed(this)) {
            if (downloaded) position = progress().getInt(video.videoId + ".mp4.position", 0);
            else {
                VideoStateService.State state = VideoStateService.instance(this).getByVideoId(video.videoId);
                if (state != null && TabletPolicy.unfinished(state.positionMs, state.durationMs)) position = state.positionMs;
            }
        }
        player.prepare(source.media);
        if (position > 0) player.seekTo(position);
        player.setPlayWhenReady(true);
        if (!player.getPlayWhenReady()) paused();
    }

    private final Player.EventListener listener = new Player.EventListener() {
        @Override public void onPlayerError(ExoPlaybackException error) { main.post(() -> {
            android.util.Log.w("CarAudio", "Playback failed, type " + error.type);
            if (player != null && player.getPlaybackError() == error) stop(R.string.car_error);
        }); }
        @Override public void onPlayerStateChanged(boolean play, int state) {
            boolean playing = play && state == Player.STATE_READY;
            if (!ViewingLimits.state(CarAudioService.this, player, playing)) return;
            if (state == Player.STATE_ENDED) {
                SimpleExoPlayer ended = player;
                main.post(() -> {
                    if (player != ended) return;
                    if (index + 1 < queue.tracks.size()) play(queue, index + 1);
                    else stop(0);
                });
            } else if (playing) {
                main.removeCallbacks(timeout);
                main.removeCallbacks(expire);
                if (!wake.isHeld()) wake.acquire();
                metadata();
                publish(STATE_PLAYING, 0);
                notice(true);
                if (!recorded && valid() && queue != null) {
                    recorded = true;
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
        notice(false);
        stopForeground(false);
        foreground = false;
    }

    private final Runnable check = new Runnable() {
        int ticks;
        @Override public void run() {
            if (destroyed || !valid()) return;
            if (++ticks % 15 == 0) save();
            main.postDelayed(this, 1000);
        }
    };

    private SharedPreferences progress() {
        return DownloadLibraries.state(this, DownloadLibraries.current(this));
    }

    private void save() {
        if (!recorded || player == null || owner == null || !owner.equals(catalog.scope()) || !LocalHistory.allowed(this)) return;
        Video video = queue.tracks.get(index);
        long pos = player.getCurrentPosition(), duration = player.getDuration();
        if (duration <= 0 || pos <= 0) return;
        if (downloaded) {
            String name = video.videoId + ".mp4";
            SharedPreferences.Editor edit = progress().edit();
            if (player.getPlaybackState() == Player.STATE_ENDED || duration - pos <= 1500)
                edit.remove(name + ".position").putLong(name + ".completed", System.currentTimeMillis());
            else edit.putInt(name + ".position", (int) pos).remove(name + ".completed");
            edit.apply();
        } else VideoStateService.instance(this).save(new VideoStateService.State(video, pos, duration));
    }

    private void reset() {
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
        if (wake.isHeld()) wake.release();
    }

    private void stop(int error) {
        reset();
        queue = null;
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
        session.setMetadata(new MediaMetadataCompat.Builder()
                .putText(MediaMetadataCompat.METADATA_KEY_MEDIA_ID, item.getMediaId())
                .putText(MediaMetadataCompat.METADATA_KEY_TITLE, item.getTitle())
                .putText(MediaMetadataCompat.METADATA_KEY_ARTIST, item.getSubtitle())
                .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, player == null ? -1 : player.getDuration()).build());
    }

    private void publish(int state, int error) {
        long actions = ACTION_PLAY | ACTION_PLAY_FROM_MEDIA_ID | ACTION_PLAY_FROM_SEARCH | ACTION_PLAY_PAUSE | ACTION_STOP;
        if (state == STATE_BUFFERING || state == STATE_PLAYING) actions |= ACTION_PAUSE;
        if (player != null && player.isCurrentWindowSeekable()) actions |= ACTION_SEEK_TO;
        if (queue != null) {
            actions |= ACTION_SKIP_TO_QUEUE_ITEM;
            if (index > 0) actions |= ACTION_SKIP_TO_PREVIOUS;
            if (index + 1 < queue.items.size()) actions |= ACTION_SKIP_TO_NEXT;
        }
        PlaybackStateCompat.Builder builder = new PlaybackStateCompat.Builder().setActions(actions)
                .setState(state, player == null ? 0 : player.getCurrentPosition(), state == STATE_PLAYING ? 1f : 0f);
        if (queue != null) builder.setActiveQueueItemId(index);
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
        if (Build.VERSION.SDK_INT >= 26) builder.setChannelId(CHANNEL);
        int count = 1;
        if (queue != null && index > 0) {
            builder.addAction(android.R.drawable.ic_media_previous, getString(R.string.car_previous), command(1));
            count++;
        }
        if (playing) builder.addAction(android.R.drawable.ic_media_pause, getString(R.string.car_pause), command(2));
        else builder.addAction(android.R.drawable.ic_media_play, getString(R.string.car_play), command(3));
        if (queue != null && index + 1 < queue.items.size()) {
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
        unregisterReceiver(noisy);
        stop(0);
        workers.shutdownNow();
        main.removeCallbacksAndMessages(null);
        session.release();
        super.onDestroy();
    }
}
