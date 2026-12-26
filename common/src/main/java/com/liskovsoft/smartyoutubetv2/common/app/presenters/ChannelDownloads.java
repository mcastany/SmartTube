package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import androidx.work.*;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Channel choices are account-specific. Completed media joins the selected library. */
public final class ChannelDownloads extends Worker {
    public ChannelDownloads(Context context,WorkerParameters params) { super(context,params); }

    private static String key(Context context) {
        return AppPrefs.instance(context).tabletAccountKey("auto_channels");
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(key(context),0);
    }

    public static boolean enabled(Context context,String channel) {
        return prefs(context).contains("channel."+channel);
    }

    public static Map<String,String> channels(Context context) {
        Map<String,String> result = new LinkedHashMap<>();
        for (Map.Entry<String,?> entry : prefs(context).getAll().entrySet()) {
            if (entry.getKey().startsWith("channel.")) result.put(entry.getKey().substring(8),String.valueOf(entry.getValue()));
        }
        return result;
    }

    public static int limit(Context context,String channel) {
        return prefs(context).getInt("limit."+channel,3);
    }

    public static void limit(Context context,String channel,int value) {
        prefs(context).edit().putInt("limit."+channel,Math.max(1,Math.min(10,value))).apply();
    }

    public static void remove(Context context,String channel) {
        prefs(context).edit().remove("channel."+channel).remove("since."+channel).remove("limit."+channel).apply();
        if (channels(context).isEmpty()) WorkManager.getInstance(context).cancelUniqueWork(key(context));
    }

    static void confirm(Activity host,Video video) {
        String channel = video.channelId;
        String name = video.getAuthor();
        String label = name == null || name.isEmpty() ? channel : name;
        boolean active = enabled(host,channel);
        new AlertDialog.Builder(host,R.style.TabletDialog)
                .setTitle(active ? R.string.pad_unfollow_downloads : R.string.pad_follow_downloads)
                .setMessage(active ? label : host.getString(R.string.pad_follow_hint,label,OfflineVideos.preset(host)))
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(android.R.string.ok,(d,i) -> {
                    if (active) { remove(host,channel); return; }
                    prefs(host).edit().putString("channel."+channel,label)
                            .putLong("since."+channel,System.currentTimeMillis()).apply();
                    PeriodicWorkRequest work = new PeriodicWorkRequest.Builder(ChannelDownloads.class,6,TimeUnit.HOURS)
                            .setInputData(new Data.Builder().putString("profile",key(host)).build())
                            .setConstraints(new Constraints.Builder().setRequiresStorageNotLow(true)
                                    .setRequiredNetworkType(NetworkType.CONNECTED).build()).build();
                    WorkManager.getInstance(host).enqueueUniquePeriodicWork(key(host),ExistingPeriodicWorkPolicy.KEEP,work);
                }).show();
    }

    @Override public Result doWork() {
        Context context = getApplicationContext();
        String profile = getInputData().getString("profile");
        if (!key(context).equals(profile) || PrivateSession.active()) return Result.success();
        SharedPreferences store = prefs(context);
        boolean retry = false;
        for (String id : channels(context).keySet()) {
            if (isStopped() || PrivateSession.active() || !key(context).equals(profile)) break;
            long since = store.getLong("since."+id,Long.MAX_VALUE);
            try {
                MediaGroup feed = YouTubeServiceManager.instance().getContentService().getRssFeed(id);
                if (feed == null || feed.getMediaItems() == null) { retry = true; continue; }
                List<MediaItem> items = new ArrayList<>(feed.getMediaItems());
                items.sort((a,b) -> Long.compare(b.getPublishedDate(),a.getPublishedDate()));
                int count = 0;
                long latest = since;
                for (MediaItem item : items) {
                    if (item.getPublishedDate() <= since || item.getVideoId() == null || item.isLive() || item.isUpcoming()) continue;
                    if (isStopped() || !key(context).equals(profile) || !store.contains("channel."+id)) break;
                    if (OfflineVideos.progress(context,item.getVideoId()) == null)
                        OfflineVideos.enqueue(context,Video.from(item),OfflineVideos.preset(context),false);
                    latest = Math.max(latest,item.getPublishedDate());
                    if (++count >= store.getInt("limit."+id,3)) break;
                }
                if (latest > since && store.contains("channel."+id)) store.edit().putLong("since."+id,latest).apply();
            } catch (RuntimeException error) { retry = true; }
        }
        return retry && getRunAttemptCount() < 2 ? Result.retry() : Result.success();
    }
}
