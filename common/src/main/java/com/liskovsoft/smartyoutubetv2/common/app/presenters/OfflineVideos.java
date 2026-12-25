package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.R;
import android.content.Intent;
import android.media.MediaExtractor;
import android.media.MediaMuxer;
import android.media.MediaCodec;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import com.liskovsoft.mediaserviceinterfaces.data.MediaFormat;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.util.*;


public final class OfflineVideos {
    public static final int SECTION = 190004213;
    private static volatile MediaItemFormatInfo current;

    public static MediaItemFormatInfo captionSource(String id) {
        MediaItemFormatInfo source = current;
        if (id == null || source == null || !id.equals(source.getVideoId()) || source.getSubtitles() == null) return null;
        for (com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle track : source.getSubtitles()) {
            if (track != null && track.getBaseUrl() != null && track.getBaseUrl().startsWith("https://")) return source;
        }
        return null;
    }

    private static final Map<String, Job> jobs = new LinkedHashMap<>();
    private static final java.util.concurrent.atomic.AtomicLong changes = new java.util.concurrent.atomic.AtomicLong();

    public static String statusLabel(Context context, String status) {
        switch (status) {
            case "Paused": return context.getString(R.string.tablet_paused);
            case "Queued": return context.getString(DownloadWorker.delay(context) > 0 ? R.string.pad_scheduled :
                    DownloadWorker.chargingOnly(context) && !DownloadWorker.charging(context) ? R.string.pad_charge_wait : R.string.tablet_queued);
            case "Waiting for network": return context.getString(blocked(context) && !disconnected(context)
                    ? R.string.tablet_waiting_wifi : R.string.tablet_waiting);
            case "Limit": return context.getString(R.string.pad_limit_hit);
            case "Complete": return context.getString(R.string.pad_complete);
            case "Starting…": return context.getString(R.string.tablet_starting);
            case "Finalizing…": return context.getString(R.string.tablet_ending);
            case "Failed": return context.getString(R.string.tablet_failed);
            case "Unavailable": return context.getString(R.string.tablet_unavailable);
            case "Pausing…": return context.getString(R.string.tablet_pausing);
            case "Cancelling…": return context.getString(R.string.tablet_cancelling);
            default: return status;
        }
    }

    public static int activeCount() {
        synchronized (jobs) {
            int count = 0;
            for (Job job : jobs.values()) if (job.active && !job.cancelled && !job.paused) count++;
            return count;
        }
    }

    public static String progress(String id) {
        synchronized (jobs) {
            Job job = jobs.get(id + ".mp4");
            return job == null ? null : job.status;
        }
    }

    static void control(Context context, String id, boolean cancel) {
        synchronized (jobs) {
            Job job = jobs.get(id + ".mp4");
            if (job == null || !job.active || job.paused || job.cancelled) return;
            Card card = new Card(context,new File(folder(context),id + ".mp4"),job.title,job);
            if (cancel) card.remove(context);
            else card.toggle(context);
        }
    }

    private static final java.util.Set<Runnable> observers = new java.util.concurrent.CopyOnWriteArraySet<>();
    private static final Handler uiHandler = new Handler(Looper.getMainLooper());
    private static final java.util.concurrent.atomic.AtomicBoolean scheduled = new java.util.concurrent.atomic.AtomicBoolean();
    private static final Runnable publish = () -> {
        scheduled.set(false);
        for (Runnable listener : observers) listener.run();
    };

    private static void changed() {
        changes.incrementAndGet();
        if (scheduled.compareAndSet(false, true)) uiHandler.postDelayed(publish, 100);
    }

    public static void observe(android.view.View view, Runnable listener) {
        view.addOnAttachStateChangeListener(new android.view.View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(android.view.View v) {
                observers.add(listener);
                listener.run();
            }
            @Override public void onViewDetachedFromWindow(android.view.View v) {
                observers.remove(listener);
            }
        });
        if (view.isAttachedToWindow()) observers.add(listener);
        listener.run();
    }

    public static long revision() { return changes.get(); }
    public static void loaded(MediaItemFormatInfo info) { current = info; }
    public static boolean disconnected(Context context) {
        if (android.os.Build.VERSION.SDK_INT < 23) return false;
        android.net.ConnectivityManager manager = (android.net.ConnectivityManager)
                context.getSystemService(Context.CONNECTIVITY_SERVICE);
        return manager != null && manager.getActiveNetwork() == null;
    }

    static File folder(Context context) { return context.getDir("offline", 0); }

    private static android.content.SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("offline", 0);
    }

    public static boolean localOnly(Context context) {
        return prefs(context).getBoolean("localBrowsing",false);
    }

    public static void localOnly(Context context,boolean enabled) {
        prefs(context).edit().putBoolean("localBrowsing",enabled).apply();
    }

    public static boolean wifiOnly(Context context) {
        return prefs(context).getBoolean("wifiOnly", false);
    }

    public static void setWifiOnly(Context context, boolean enabled) {
        prefs(context).edit().putBoolean("wifiOnly", enabled).apply();
        restore(context);
    }

    private static boolean blocked(Context context) {
        if (!wifiOnly(context)) return false;
        android.net.ConnectivityManager cm = (android.net.ConnectivityManager)
                context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return true;
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            android.net.NetworkCapabilities caps = cm.getNetworkCapabilities(cm.getActiveNetwork());
            return caps == null || !caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)
                    || caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR);
        }
        android.net.NetworkInfo info = cm.getActiveNetworkInfo();
        return info == null || !info.isConnected() || info.getType() != android.net.ConnectivityManager.TYPE_WIFI;
    }

    public static int retention(Context context) {
        return prefs(context).getInt("retention", 0);
    }

    public static void setRetention(Context context, int days) {
        prefs(context).edit().putInt("retention", days).apply();
    }

    public static long storageLimit(Context context) {
        return prefs(context).getLong("limitBytes", 0);
    }

    public static void storageLimit(Context context, long bytes) {
        prefs(context).edit().putLong("limitBytes", Math.max(0,bytes)).apply();
    }

    public static long used(Context context) {
        long size = 0;
        File[] files = folder(context).listFiles();
        if (files != null) for (File file : files) if (file.isFile()) size += file.length();
        return size;
    }

    private static void cleanWatched(Context context) {
        int days = retention(context);
        if (days <= 0) return;
        for (Card card : expiring(context, days)) card.remove(context);
    }

    public static List<Card> expiring(Context context, int days) {
        List<Card> result = new ArrayList<>();
        if (days <= 0) return result;
        long now = System.currentTimeMillis();
        for (SettingsItem item : library(context)) {
            if (!(item instanceof Card)) continue;
            Card card = (Card) item;
            long completed = prefs(context).getLong(card.file.getName() + ".completed", 0);
            if (card.job == null && !card.kept && TabletPolicy.expired(completed, days, now)) result.add(card);
        }
        return result;
    }

    private static final class Job {
        final String title;
        volatile String status = "Queued";
        Context context;
        volatile DownloadWorker worker;
        Video source;
        volatile long secondsLeft;
        volatile boolean waiting;
        volatile boolean cancelled;
        volatile boolean paused;
        volatile boolean active = true;
        Job(String title) { this.title = title; }
        void update(String value) {
            if (!status.equals(value)) {
                status = value;
                if (worker != null && value.endsWith("%")) worker.progress(title,value);
                changed();
            }
        }
        void check() throws InterruptedIOException {
            if (cancelled || paused || waiting) throw new InterruptedIOException();
            if (worker != null && worker.isStopped() || context != null && (blocked(context) || disconnected(context))) {
                waiting = true;
                throw new InterruptedIOException();
            }
        }
    }

    public static final class Card extends SettingsItem {
        public String key() { return file.getName(); }
        public final String status;
        public final String estimate;
        public final String tracks;
        public final boolean active;
        public final boolean paused;
        public final boolean kept;
        public void toggleKeep(Context context) {
            prefs(context).edit().putBoolean(file.getName() + ".keep", !kept).apply();
            changed();
        }
        public final long bytes, durationSeconds;
        public final File thumbnail;
        public final String duration;
        public final String channel;
        public final String details;
        public final int watched;
        public final String size;
        private final File file;
        private final Job job;
        Card(Context context, File file, String title, Job job) {
            super(title, () -> {
                if (file.isFile()) context.startActivity(new Intent(context, OfflinePlayer.class)
                        .putExtra("file", file.getName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                else message(context, job == null ? context.getString(R.string.tablet_unavailable) : statusLabel(context,job.status));
            }, android.R.drawable.ic_media_play);
            this.file = file;
            kept = prefs(context).getBoolean(file.getName() + ".keep",false);
            thumbnail = new File(file + ".thumb");
            OfflineMetadata meta = new OfflineMetadata(context, file.getName());
            duration = meta.data.optString("Duration");
            channel = meta.data.optString("Channel");
            size = file.isFile() ? android.text.format.Formatter.formatFileSize(context, file.length()) : "";
            int position = context.getSharedPreferences("offline", 0).getInt(file.getName() + ".position", 0);
            long seconds = 0;
            if (duration.matches("[0-9]{1,6}(:[0-9]{2}){1,2}")) {
                for (String part : duration.split(":")) seconds = seconds * 60 + Integer.parseInt(part);
            }
            bytes = file.length();
            durationSeconds = seconds;
            watched = prefs(context).contains(file.getName() + ".completed") ? 100 : seconds > 0 ? (int) Math.min(100, position / (10 * seconds)) : 0;
            estimate = job != null && job.active && job.secondsLeft > 0 && job.status.endsWith("%")
                    ? context.getString(R.string.pad_time_left,android.text.format.DateUtils.formatElapsedTime(job.secondsLeft)) : "";
            tracks = file.isFile() ? trackSummary(context,file) : "";
            details = tracks + (tracks.isEmpty() ? "" : "\n") + meta.details(context) + (size.isEmpty() ? "" : "\n" + size);
            this.job = job;
            status = job == null ? "Complete" : job.status;
            active = job != null && job.active;
            paused = job != null && job.paused;
        }

        private static String trackSummary(Context context,File file) {
            String audio = prefs(context).getString(file.getName()+".audioLanguage","");
            String cc = prefs(context).getString(file.getName()+".subtitleLanguage","");
            boolean captions = new File(file+".vtt").isFile() || new File(file+".ttml").isFile();
            return audio + (captions ? (audio.isEmpty() ? "" : " · ") + "CC " + cc : "");
        }

        public int category() {
            if (job == null) return 5;
            if (paused) return 3;
            if ("Waiting for network".equals(status) || "Queued".equals(status)) return 2;
            return active ? 1 : 4;
        }

        public boolean canPrioritize() {
            return active && "Queued".equals(status);
        }

        public void prioritize() {
            synchronized (jobs) {
                if (jobs.get(file.getName()) == job && "Queued".equals(job.status))
                    DownloadWorker.priority.set(file.getName().replace(".mp4",""));
            }
        }

        public boolean sameVideo(Card other) {
            return file.equals(other.file) && job == other.job;
        }

        public void toggle(Context context) {
            synchronized (jobs) {
                if (job == null || jobs.get(file.getName()) != job || job.cancelled) return;
                String id = file.getName().replace(".mp4", "");
                if (job.active) {
                    if ("Queued".equals(job.status)) {
                        job.cancelled = true;
                        Job pausedJob = new Job(job.title);
                        pausedJob.paused = true;
                        pausedJob.active = false;
                        pausedJob.update("Paused");
                        jobs.put(file.getName(), pausedJob);
                        pending(context).edit().putString(id, "P" + job.title).apply();
                        return;
                    }
                    job.paused = true;
                    job.update("Pausing…");
                    pending(context).edit().putString(id, "P" + job.title).apply();
                } else {
                    jobs.remove(file.getName());
                    Video video = Video.from(id);
                    video.title = job.title;
                    enqueue(context, video, quality(context, id), true);
                }
            }
        }

        public void remove(Context context) {
            synchronized (jobs) {
                if (jobs.get(file.getName()) != job) return;
                pending(context).edit().remove(file.getName().replace(".mp4", "")).apply();
                if (job != null && job.active) {
                    job.cancelled = true;
                    if (job.worker == null) {
                        jobs.remove(file.getName());
                        cleanParts(file);
                    }
                    job.update("Cancelling…");
                    return;
                }
                if (file.exists() && !file.delete()) {
                    message(context, context.getString(R.string.pad_delete_error));
                    return;
                }
                jobs.remove(file.getName());
                thumbnail.delete();
                new File(file + ".vtt").delete();
                new File(file + ".ttml").delete();
                prefs(context).edit().remove(file.getName() + ".keep").remove(file.getName()+".audioLanguage")
                        .remove(file.getName()+".subtitleLanguage").apply();
                cleanParts(file);
                context.getSharedPreferences("offline", 0).edit().remove(file.getName())
                        .remove(file.getName() + ".completed").remove(file.getName() + ".position").remove(file.getName() + ".info").apply();
                changed();
            }
        }
    }

    public static void sort(Context context, int order) {
        context.getSharedPreferences("offline", 0).edit().putInt("sort", order).apply();
        changed();
    }

    public static boolean saved(Context context,String id) {
        return id != null && id.matches("[a-zA-Z0-9_-]+") && new File(folder(context),id+".mp4").isFile();
    }

    public static boolean hasSavedVideos(Context context) {
        String[] files = folder(context).list((dir,name) -> name.endsWith(".mp4"));
        return files != null && files.length > 0;
    }

    public static boolean hasLibrary(Context context) {
        synchronized (jobs) {
            return !jobs.isEmpty() || hasSavedVideos(context);
        }
    }

    public static List<SettingsItem> library(Context context) {
        List<SettingsItem> items = new ArrayList<>();
        File dir = folder(context);
        synchronized (jobs) {
            for (Map.Entry<String, Job> entry : jobs.entrySet()) {
                Job job = entry.getValue();
                items.add(new Card(context, new File(dir, entry.getKey()), job.title, job));
            }
            File[] files = dir.listFiles((d, name) -> name.endsWith(".mp4"));
            if (files != null) {
                Arrays.sort(files, (a,b) -> Long.compare(b.lastModified(), a.lastModified()));
                for (File file : files) {
                    if (jobs.containsKey(file.getName())) continue;
                    String title = context.getSharedPreferences("offline", 0).getString(file.getName(), file.getName());
                    items.add(new Card(context, file, title, null));
                }
            }
        }
        int order = context.getSharedPreferences("offline", 0).getInt("sort", 0);
        if (order != 0) Collections.sort(items, (left, right) -> {
            Card a = (Card) left, b = (Card) right;
            if (a.active != b.active) return a.active ? -1 : 1;
            if (order == 3) return a.channel.compareToIgnoreCase(b.channel);
            return order == 1 ? Long.compare(b.bytes, a.bytes) : Long.compare(b.durationSeconds, a.durationSeconds);
        });
        return items;
    }

    private static void message(Context context, String text) {
        new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(context, text, Toast.LENGTH_LONG).show());
    }

    private static android.content.SharedPreferences pending(Context context) {
        return context.getSharedPreferences("offline_pending", 0);
    }

    private static void cleanParts(File dest) {
        for (String suffix : new String[]{".audio", ".video", ".part"}) {
            new File(dest + suffix).delete();
            new File(dest + suffix + ".etag").delete();
        }
    }

    public static void restore(Context context) {
        cleanWatched(context);
        resumeWaiting(context);
    }

    public static void playSaved(Context context, List<Video> videos) {
        ArrayList<String> files = new ArrayList<>();
        for (Video video : videos) {
            String name = video.videoId + ".mp4";
            if (name.matches("[a-zA-Z0-9_-]+[.]mp4") && new File(folder(context),name).isFile()) files.add(name);
        }
        if (files.isEmpty()) { message(context,context.getString(R.string.tablet_empty)); return; }
        Intent intent = new Intent(context,OfflinePlayer.class).putExtra("file",files.remove(0));
        context.startActivity(intent.putStringArrayListExtra("queue",files));
    }

    public static void resumeWaiting(Context context) {
        synchronized (jobs) {
            for (Map.Entry<String, ?> entry : pending(context).getAll().entrySet()) {
                String id = entry.getKey();
                if (!id.matches("[a-zA-Z0-9_-]+")) continue;
                String name = id + ".mp4";
                if (new File(folder(context), name).isFile()) {
                    pending(context).edit().remove(id).apply();
                    continue;
                }
                String value = String.valueOf(entry.getValue());
                if (value.isEmpty()) continue;
                Job existing = jobs.get(name);
                if (existing != null && (existing.active || !"Waiting for network".equals(existing.status))) continue;
                if (value.startsWith("F") || value.startsWith("L")) {
                    Job failed = new Job(value.substring(1));
                    failed.active = false;
                    jobs.put(name, failed);
                    failed.update(value.startsWith("L") ? "Limit" : "Failed");
                    continue;
                }
                boolean paused = value.startsWith("P");
                if (paused || disconnected(context) || blocked(context)) {
                    if (existing != null) continue;
                    Job job = new Job(value.substring(1));
                    job.active = false;
                    job.paused = paused;
                    job.update(paused ? "Paused" : "Waiting for network");
                    if (!paused) DownloadWorker.schedule(context,id,false);
                    jobs.put(name, job);
                } else {
                    Video video = Video.from(id);
                    video.title = value.substring(1);
                    enqueue(context, video, quality(context, id), false);
                }
            }
        }
    }

    private static int quality(Context context, String id) {
        return prefs(context).getInt(id + ".quality", 720);
    }

    public static void save(Context activity, Video video) {
        chooseQuality(activity, video, false);
    }

    private static String space(Context context) {
        long limit = storageLimit(context);
        long free = folder(context).getUsableSpace();
        return context.getString(R.string.tablet_space, android.text.format.Formatter.formatFileSize(context,used(context)),
                android.text.format.Formatter.formatFileSize(context,free)) + (limit <= 0 ? "" :
                "\n" + context.getString(R.string.pad_budget,android.text.format.Formatter.formatFileSize(context,limit),
                        android.text.format.Formatter.formatFileSize(context,Math.max(0,limit-used(context)))));
    }

    private static void notifications(Context activity) {
        if (android.os.Build.VERSION.SDK_INT >= 33 && activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED && !prefs(activity).getBoolean("askedNotifications",false)) {
            prefs(activity).edit().putBoolean("askedNotifications",true).apply();
            new android.app.AlertDialog.Builder(activity).setMessage(R.string.pad_notify)
                    .setNegativeButton(android.R.string.cancel,null)
                    .setPositiveButton(android.R.string.ok,(d,i) -> ((android.app.Activity) activity).requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 5342)).show();
        }
    }

    public static void chooseQuality(Context activity, Video video, boolean playlist) {
        if (!(activity instanceof android.app.Activity) || ((android.app.Activity) activity).isFinishing()) {
            message(activity, activity.getString(R.string.tablet_open_video));
            return;
        }
        int[] heights = {360, 480, 720, 1080};
        String[] labels = {"360p", "480p", "720p", "1080p"};
        if (!playlist) {
            long seconds = video.getDurationMs() / 1000;
            for (int i=0;i<heights.length;i++) {
                long bytes = TabletPolicy.estimateBytes(seconds, heights[i]);
                labels[i] += bytes > 0 ? "   ≈ " + android.text.format.Formatter.formatFileSize(activity,bytes)
                        : "   · " + activity.getString(R.string.pad_unknown_size);
            }
        }
        android.app.AlertDialog.Builder choice = new android.app.AlertDialog.Builder(activity,R.style.TabletDialog);
        if (!playlist && video.channelId != null && !video.channelId.isEmpty()) {
            choice.setNeutralButton(ChannelDownloads.enabled(activity,video.channelId) ? R.string.pad_unfollow_downloads :
                    R.string.pad_follow_downloads,(dialog,i) -> ChannelDownloads.confirm((android.app.Activity)activity,video));
        }
        choice.setTitle(activity.getString(playlist ? R.string.tablet_list_quality : R.string.tablet_quality) + "\n" + space(activity))
                .setItems(labels, (dialog, index) -> {
                    if (playlist) loadPlaylist((android.app.Activity) activity, video, heights[index]);
                    else {
                        enqueue(activity.getApplicationContext(), video, heights[index], true);
                        notifications(activity);
                    }
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private static com.liskovsoft.mediaserviceinterfaces.data.MediaGroup firstPage(Video playlist) {
        com.liskovsoft.mediaserviceinterfaces.ServiceManager manager =
                com.liskovsoft.youtubeapi.service.YouTubeServiceManager.instance();
        if (playlist.mediaItem != null && playlist.mediaItem.getReloadPageKey() != null) {
            return manager.getContentService().getGroup(playlist.mediaItem);
        }
        if (!playlist.hasVideo()) return manager.getContentService().getGroup(playlist.getReloadPageKey());
        com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata meta = manager.getMediaItemService()
                .getMetadata(playlist.videoId, playlist.playlistId, 0, playlist.playlistParams);
        if (meta == null || meta.getSuggestions() == null) return null;
        for (com.liskovsoft.mediaserviceinterfaces.data.MediaGroup group : meta.getSuggestions()) {
            if (group == null || group.getMediaItems() == null) continue;
            for (com.liskovsoft.mediaserviceinterfaces.data.MediaItem item : group.getMediaItems()) {
                if (item != null && playlist.playlistId.equals(item.getPlaylistId())) return group;
            }
        }
        return null;
    }

    private static void loadPlaylist(android.app.Activity activity, Video playlist, int height) {
        Context context = activity.getApplicationContext();
        if (blocked(context) || disconnected(context)) {
            message(context, context.getString(R.string.tablet_list_network));
            return;
        }
        android.app.ProgressDialog progress = new android.app.ProgressDialog(activity);
        progress.setMessage(context.getString(R.string.tablet_list_loading));
        java.util.concurrent.atomic.AtomicBoolean cancelled = new java.util.concurrent.atomic.AtomicBoolean();
        progress.setOnCancelListener(d -> cancelled.set(true));
        progress.show();
        new Thread(() -> {
            Map<String, Video> videos = new LinkedHashMap<>();
            Set<String> pages = new HashSet<>();
            try {
                com.liskovsoft.mediaserviceinterfaces.ContentService service =
                        com.liskovsoft.youtubeapi.service.YouTubeServiceManager.instance().getContentService();
                com.liskovsoft.mediaserviceinterfaces.data.MediaGroup page = firstPage(playlist);
                if (page == null) throw new IOException();
                boolean verifyId = playlist.hasVideo() && (playlist.mediaItem == null ||
                        playlist.mediaItem.getReloadPageKey() == null);
                while (page != null && !cancelled.get()) {
                    if (page.getMediaItems() == null || blocked(context)) throw new IOException();
                    for (com.liskovsoft.mediaserviceinterfaces.data.MediaItem item : page.getMediaItems()) {
                        if (item == null || (verifyId && !playlist.playlistId.equals(item.getPlaylistId()))) continue;
                        Video video = Video.from(item);
                        if (video != null && video.hasVideo() && !video.isLive && !video.isUpcoming
                                && video.videoId.matches("[a-zA-Z0-9_-]+")
                                && !new File(folder(context), video.videoId + ".mp4").exists()) {
                            videos.put(video.videoId, video);
                        }
                    }
                    String next = page.getNextPageKey();
                    if (next == null || next.isEmpty()) break;
                    if (!pages.add(next)) throw new IOException();
                    page = service.continueGroup(page);
                    if (page == null) throw new IOException();
                }
            } catch (Exception error) {
                activity.runOnUiThread(() -> {
                    if (!activity.isDestroyed()) progress.dismiss();
                    if (!cancelled.get()) message(context, context.getString(R.string.tablet_list_error));
                });
                return;
            }
            activity.runOnUiThread(() -> {
                if (cancelled.get() || activity.isFinishing() || activity.isDestroyed()) return;
                progress.dismiss();
                if (videos.isEmpty()) {
                    message(context, context.getString(R.string.tablet_list_empty));
                    return;
                }
                long estimate = 0;
                int unknown = 0;
                for (Video item : videos.values()) {
                    long bytes = TabletPolicy.estimateBytes(item.getDurationMs() / 1000, height);
                    if (bytes <= 0) { unknown++; continue; }
                    estimate += bytes;
                }
                String size = estimate > 0 ? "≈ " + android.text.format.Formatter.formatFileSize(context, estimate)
                        : context.getString(R.string.pad_unknown_size);
                new android.app.AlertDialog.Builder(activity)
                        .setTitle(context.getString(R.string.tablet_bulk, videos.size()))
                        .setMessage(context.getString(R.string.tablet_bulk_size, height, android.text.format.Formatter.formatFileSize(
                                context, folder(context).getUsableSpace())) + "\n" + size
                                + (unknown == 0 ? "" : " · " + context.getString(R.string.pad_unknown_count,unknown))
                                + "\n" + space(activity))
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(R.string.tablet_download_one, (dialog, which) -> {
                            for (Video video : videos.values()) enqueue(context, video, height, false);
                            message(context, context.getString(R.string.tablet_list_queued));
                            notifications(activity);
                        }).show();
            });
        }, "Playlist reader").start();
    }

    static void enqueue(Context activity, Video video, int height, boolean notify) {
        Context context = activity.getApplicationContext();

        if (video == null || video.videoId == null || !video.videoId.matches("[a-zA-Z0-9_-]+")
                || video.isLive || video.isUpcoming) {
            message(context, context.getString(R.string.tablet_unavailable));
            return;
        }
        File dest = new File(folder(context), video.videoId + ".mp4");
        String id = video.videoId;
        String title = video.title != null ? video.title : video.getTitle();
        Job job = new Job(title);
        synchronized (jobs) {
            Job existing = jobs.get(dest.getName());
            if (dest.exists() || (existing != null && existing.active)) {
                if (!notify) return;
                message(context, context.getString(dest.exists() ? R.string.pad_already : R.string.pad_active));
                return;
            }
            job.context = context;
            job.source = video;
            prefs(context).edit().putInt(id + ".quality", height).apply();
            pending(context).edit().putString(id, "Q" + (title == null ? id : title)).apply();
            jobs.put(dest.getName(), job);
            changed();
        }
        if (blocked(context) || disconnected(context)) {
            job.active = false;
            job.waiting = true;
            job.update("Waiting for network");
        }
        if (notify) message(context, statusLabel(context, job.status));
        DownloadWorker.schedule(context,id,true);
    }

    static boolean transfer(Context context, String id, DownloadWorker worker) {
        File dest = new File(folder(context),id + ".mp4");
        Job job;
        synchronized (jobs) {
            String value = pending(context).getString(id, "");
            if (!value.startsWith("Q") || dest.isFile()) return true;
            job = jobs.get(dest.getName());
            if (job == null || job.cancelled || job.paused) {
                job = new Job(value.substring(1));
                jobs.put(dest.getName(),job);
            }
            job.context = context;
            job.waiting = blocked(context) || disconnected(context);
            job.active = !job.waiting;
            if (job.waiting) {
                job.update("Waiting for network");
                return false;
            }
            job.worker = worker;
        }
        worker.progress(job.title,"Starting…");
        try {
            Video video = job.source != null ? job.source : Video.from(id);
            if (job.source == null) video.title = job.title;
            download(context,id,quality(context,id),dest,job,video,job.title);
        } finally {
            job.worker = null;
            job.source = null;
        }
        return !job.waiting || job.paused || job.cancelled;
    }

    private static void download(Context context, String id, int height, File dest, Job job, Video video, String title) {
            MediaItemFormatInfo cached = current;
            long limit = storageLimit(context);

            File part = new File(dest + ".part");
            File sound = new File(dest + ".audio");
            File picture = new File(dest + ".video");
            long available = TabletPolicy.remainingBytes(limit, used(context),
                    part.length() + picture.length() + sound.length());
            try {
                synchronized (jobs) {
                    job.check();
                    job.update("Starting…");
                }
                MediaItemFormatInfo info = cached != null && id.equals(cached.getVideoId())
                        ? cached : com.liskovsoft.youtubeapi.service.YouTubeServiceManager.instance()
                        .getMediaItemService().getFormatInfo(id);
                job.check();
                if (info == null || !id.equals(info.getVideoId()) || info.isLive()) {
                    job.update("Unavailable");
                    message(context, context.getString(R.string.tablet_unavailable));
                    return;
                }
                boolean ready = false;
                String audioLanguage = "";
                String preferredLanguage = com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData.instance(context).getAudioLanguage();
                MediaFormat audio = null, visual = null;
                if (info.getAdaptiveFormats() != null) for (MediaFormat f : info.getAdaptiveFormats()) {
                    if (usable(f, "audio/mp4") && (audio == null || preferredLanguage != null && !preferredLanguage.isEmpty()
                            && preferredLanguage.equalsIgnoreCase(f.getLanguage()) && !preferredLanguage.equalsIgnoreCase(audio.getLanguage()))) audio = f;
                    if (usable(f, "video/mp4") && f.getMimeType().contains("avc1") && TabletPolicy.fitsQuality(f.getHeight(), height) && (visual == null || f.getHeight() > visual.getHeight())) visual = f;
                }
                if (info.containsUrlFormats() && info.getUrlFormats() != null) {
                    List<MediaFormat> direct = new ArrayList<>();
                    for (MediaFormat f : info.getUrlFormats()) {
                        if (usable(f, "video/mp4") && TabletPolicy.fitsQuality(f.getHeight(), height)) direct.add(f);
                    }
                    Collections.sort(direct, (a,b) -> Integer.compare(b.getHeight(), a.getHeight()));
                    for (MediaFormat format : direct) {
                        if (visual != null && audio != null && visual.getHeight() > format.getHeight()) break;
                        try {
                            if (length(format) > available) throw new LimitReached();
                            fetch(format, part, job, 0, 100, available);
                            checkTracks(part);
                            audioLanguage = format.getLanguage();
                            ready = true;
                            break;
                        } catch (LimitReached full) { throw full; }
                        catch (Exception ignored) { job.check(); part.delete(); }
                    }
                }
                if (!ready) {
                    if (audio == null || visual == null) {
                        job.update("Unavailable");
                        message(context, context.getString(R.string.pad_no_stream));
                        return;
                    }
                    long videoBytes = length(visual), audioBytes = length(audio);
                    int split = videoBytes > 0 && audioBytes > 0 ?
                            (int) (100.0 * videoBytes / (videoBytes + audioBytes)) : -1;
                    if (videoBytes > 0 && audioBytes > 0 && videoBytes + audioBytes > available) throw new LimitReached();
                    fetch(visual, picture, job, 0, split, available);
                    audioLanguage = audio.getLanguage();
                    fetch(audio, sound, job, split, 100, available - picture.length());
                    job.update("Finalizing…");
                    combine(picture, sound, part, job);
                    checkTracks(part);
                }
                job.update("Finalizing…");
                job.check();
                OfflineMetadata meta = new OfflineMetadata();
                meta.collect(video, info);
                job.check();
                meta.thumbnail(video, new File(dest + ".thumb"), part);
                job.check();
                String subtitleLanguage = OfflineCaptions.save(info,dest);
                synchronized (jobs) {
                    job.check();
                    if (limit > 0 && used(context) - picture.length() - sound.length() > limit) throw new LimitReached();
                    if (!part.renameTo(dest)) throw new IOException();
                    context.getSharedPreferences("offline", 0).edit()
                            .putString(dest.getName(), meta.data.optString("Title", title))
                            .putString(dest.getName()+".audioLanguage",audioLanguage == null ? "" : audioLanguage)
                            .putString(dest.getName()+".subtitleLanguage",subtitleLanguage == null ? "" : subtitleLanguage)
                            .putString(dest.getName() + ".info", meta.data.toString()).apply();
                    jobs.remove(dest.getName());
                    changed();
                }
                message(context, context.getString(R.string.pad_saved));
            } catch (LimitReached full) {
                job.update("Limit");
                message(context,context.getString(R.string.pad_limit_hit));
            } catch (Exception ignored) {
                if (!job.cancelled && !job.paused && (job.waiting || blocked(context) || disconnected(context) || job.worker.isStopped())) {
                    job.waiting = true;
                    job.update("Waiting for network");
                } else if (!job.cancelled && !job.paused) {
                    job.update("Failed");
                    message(context, context.getString(R.string.pad_transfer_error));
                }
            } finally {
                synchronized (jobs) {
                    job.active = false;
                    if (job.waiting && !job.cancelled && !job.paused) {
                        job.update("Waiting for network");
                    } else if (job.paused && !job.cancelled && !dest.isFile()) {
                        job.update("Paused");
                    } else if (jobs.get(dest.getName()) == null || jobs.get(dest.getName()) == job) {
                        cleanParts(dest);
                        if (!dest.isFile()) {
                            new File(dest + ".thumb").delete();
                            new File(dest + ".vtt").delete();
                            new File(dest + ".ttml").delete();
                        }
                        if (jobs.get(dest.getName()) == job && !job.cancelled && !dest.isFile()) {
                            String prefix = "Limit".equals(job.status) ? "L" : "F";
                            pending(context).edit().putString(id,prefix + job.title).apply();
                        } else if (jobs.get(dest.getName()) == job || dest.isFile()) {
                            pending(context).edit().remove(id).apply();
                        }
                        if (job.cancelled && jobs.get(dest.getName()) == job) jobs.remove(dest.getName());
                    }
                    changed();
                }
            }
    }

    private static boolean usable(MediaFormat format, String type) {
        return format != null && format.getMimeType() != null && format.getMimeType().startsWith(type)
                && format.getUrl() != null && format.getUrl().startsWith("https://") && !format.isOtf();
    }

    private static long length(MediaFormat format) {
        try { return Long.parseLong(format.getClen()); }
        catch (NumberFormatException ignored) { return -1; }
    }

    private static final class LimitReached extends IOException {}

    private static void fetch(MediaFormat format, File file, Job job, int start, int end, long available) throws IOException {
        job.check();
        HttpURLConnection conn = (HttpURLConnection) new URL(format.getUrl()).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        MediaTransfer.copy(conn, file, String.valueOf(format.getITag()), length(format), new MediaTransfer.Progress() {
            private long baseBytes = -1, startTime;
            @Override public void restarting() {
                message(job.context,job.context.getString(R.string.pad_restart));
            }

            @Override public void report(long received, long expected) throws IOException {
                job.check();
                if (received > available || expected > available) throw new LimitReached();
                if (expected > 0 && start >= 0 && end >= 0) {
                    long percent = start + (end - start) * received / expected;
                    long now = android.os.SystemClock.elapsedRealtime();
                    if (baseBytes < 0 || received < baseBytes) {
                        baseBytes = received;
                        startTime = now;
                    }
                    if (now - startTime >= 1200 && received > baseBytes && end > start) {
                        double totalBytes = expected * 100d / (end - start);
                        job.secondsLeft = Math.max(1,Math.round((now - startTime) * (totalBytes * (100 - percent) / 100) /
                                (1000d * (received - baseBytes))));
                    }
                    job.update(Math.min(99, percent) + "%");
                } else {
                    job.update((received / 1048576) + " MB");
                }
            }
        });
    }

    private static void checkTracks(File file) throws IOException {
        MediaExtractor extractor = new MediaExtractor();
        try {
            extractor.setDataSource(file.getPath());
            boolean audio = false, video = false;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                String mime = extractor.getTrackFormat(i).getString("mime");
                audio |= mime.startsWith("audio/");
                video |= mime.startsWith("video/");
            }
            if (!audio || !video) throw new IOException();
        } finally { extractor.release(); }
    }

    private static void combine(File video, File audio, File output, Job job) throws IOException {
        MediaExtractor v = new MediaExtractor(), a = new MediaExtractor();
        MediaMuxer mux = new MediaMuxer(output.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        try {
            v.setDataSource(video.getPath());
            a.setDataSource(audio.getPath());
            v.selectTrack(0);
            a.selectTrack(0);
            int vi = mux.addTrack(v.getTrackFormat(0)), ai = mux.addTrack(a.getTrackFormat(0));
            mux.start();
            ByteBuffer data = ByteBuffer.allocateDirect(4 * 1024 * 1024);
            MediaCodec.BufferInfo sample = new MediaCodec.BufferInfo();
            while (v.getSampleTime() >= 0 || a.getSampleTime() >= 0) {
                job.check();
                MediaExtractor src = a.getSampleTime() < 0 ||
                        (v.getSampleTime() >= 0 && v.getSampleTime() <= a.getSampleTime()) ? v : a;
                data.clear();
                int size = src.readSampleData(data, 0);
                if (size < 0) throw new IOException();
                sample.set(0, size, src.getSampleTime(), src.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC);
                mux.writeSampleData(src == v ? vi : ai, data, sample);
                src.advance();
            }
            mux.stop();
        } finally { v.release(); a.release(); mux.release(); }
    }
}
