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
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public final class OfflineVideos {
    public static final int SECTION = 190004213;
    private static volatile MediaItemFormatInfo current;
    private static final ExecutorService queue = Executors.newSingleThreadExecutor();
    private static final Map<String, Job> jobs = new LinkedHashMap<>();
    private static final java.util.concurrent.atomic.AtomicLong changes = new java.util.concurrent.atomic.AtomicLong();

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

    private static void cleanWatched(Context context) {
        int days = retention(context);
        if (days <= 0) return;
        long now = System.currentTimeMillis();
        for (SettingsItem item : library(context)) {
            if (!(item instanceof Card)) continue;
            Card card = (Card) item;
            long completed = prefs(context).getLong(card.file.getName() + ".completed", 0);
            if (card.job == null && TabletPolicy.expired(completed, days, now)) card.remove(context);
        }
    }

    private static final class Job {
        final String title;
        volatile String status = "Queued";
        Context context;
        volatile boolean waiting;
        volatile boolean cancelled;
        volatile boolean paused;
        volatile boolean active = true;
        Job(String title) { this.title = title; }
        void update(String value) {
            if (!status.equals(value)) {
                status = value;
                changes.incrementAndGet();
            }
        }
        void check() throws InterruptedIOException {
            if (cancelled || paused || waiting) throw new InterruptedIOException();
            if (context != null && blocked(context)) {
                waiting = true;
                throw new InterruptedIOException();
            }
        }
    }

    public static final class Card extends SettingsItem {
        public final String status;
        public final boolean active;
        public final boolean paused;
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
                else message(context, job == null ? "File unavailable" : job.status);
            }, android.R.drawable.ic_media_play);
            this.file = file;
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
            watched = seconds > 0 ? (int) Math.min(100, position / (10 * seconds)) : 0;
            details = meta.details() + (size.isEmpty() ? "" : "\n" + size);
            this.job = job;
            status = job == null ? "Complete" : job.status;
            active = job != null && job.active;
            paused = job != null && job.paused;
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
                    if ("Queued".equals(job.status)) jobs.remove(file.getName());
                    job.update("Cancelling…");
                    return;
                }
                if (file.exists() && !file.delete()) {
                    message(context, "Could not delete the video");
                    return;
                }
                jobs.remove(file.getName());
                thumbnail.delete();
                cleanParts(file);
                context.getSharedPreferences("offline", 0).edit().remove(file.getName())
                        .remove(file.getName() + ".completed").remove(file.getName() + ".position").remove(file.getName() + ".info").apply();
                changes.incrementAndGet();
            }
        }
    }

    public static void sort(Context context, int order) {
        context.getSharedPreferences("offline", 0).edit().putInt("sort", order).apply();
        changes.incrementAndGet();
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
                boolean paused = value.startsWith("P");
                if (paused || disconnected(context) || blocked(context)) {
                    if (existing != null) continue;
                    Job job = new Job(value.substring(1));
                    job.active = false;
                    job.paused = paused;
                    job.update(paused ? "Paused" : "Waiting for network");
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

    public static void chooseQuality(Context activity, Video video, boolean playlist) {
        if (!(activity instanceof android.app.Activity) || ((android.app.Activity) activity).isFinishing()) {
            message(activity, activity.getString(R.string.tablet_open_video));
            return;
        }
        int[] heights = {360, 480, 720, 1080};
        String[] labels = {"360p", "480p", "720p", "1080p"};
        new android.app.AlertDialog.Builder(activity)
                .setTitle(playlist ? activity.getString(R.string.tablet_list_quality) : activity.getString(R.string.tablet_quality))
                .setItems(labels, (dialog, index) -> {
                    if (playlist) loadPlaylist((android.app.Activity) activity, video, heights[index]);
                    else enqueue(activity.getApplicationContext(), video, heights[index], true);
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
                new android.app.AlertDialog.Builder(activity)
                        .setTitle(context.getString(R.string.tablet_bulk, videos.size()))
                        .setMessage(context.getString(R.string.tablet_bulk_size, height, android.text.format.Formatter.formatFileSize(
                                context, folder(context).getUsableSpace())))
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(R.string.tablet_download_one, (dialog, which) -> {
                            for (Video video : videos.values()) enqueue(context, video, height, false);
                            message(context, context.getString(R.string.tablet_list_queued));
                        }).show();
            });
        }, "Playlist reader").start();
    }

    private static void enqueue(Context activity, Video video, int height, boolean notify) {
        Context context = activity.getApplicationContext();
        MediaItemFormatInfo cached = current;
        if (video == null || video.videoId == null || !video.videoId.matches("[a-zA-Z0-9_-]+")
                || video.isLive || video.isUpcoming) {
            message(context, "Download unavailable for this video");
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
                message(context, dest.exists() ? "Already downloaded" : "Already downloading");
                return;
            }
            job.context = context;
            prefs(context).edit().putInt(id + ".quality", height).apply();
            pending(context).edit().putString(id, "Q" + (title == null ? id : title)).apply();
            jobs.put(dest.getName(), job);
            changes.incrementAndGet();
        }
        if (notify) message(context, blocked(context) ? context.getString(R.string.tablet_waiting_wifi) : "Downloading… Keep SmartTube open");
        queue.execute(() -> {
            File part = new File(dest + ".part");
            File sound = new File(dest + ".audio");
            File picture = new File(dest + ".video");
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
                    message(context, "Download unavailable for this video");
                    return;
                }
                boolean ready = false;
                MediaFormat audio = null, visual = null;
                if (info.getAdaptiveFormats() != null) for (MediaFormat f : info.getAdaptiveFormats()) {
                    if (usable(f, "audio/mp4") && audio == null) audio = f;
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
                            fetch(format, part, job, 0, 100);
                            checkTracks(part);
                            ready = true;
                            break;
                        } catch (Exception ignored) { job.check(); part.delete(); }
                    }
                }
                if (!ready) {
                    if (audio == null || visual == null) {
                        job.update("Unavailable");
                        message(context, "No compatible MP4 stream available");
                        return;
                    }
                    long videoBytes = length(visual), audioBytes = length(audio);
                    int split = videoBytes > 0 && audioBytes > 0 ?
                            (int) (100.0 * videoBytes / (videoBytes + audioBytes)) : -1;
                    fetch(visual, picture, job, 0, split);
                    fetch(audio, sound, job, split, 100);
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
                synchronized (jobs) {
                    job.check();
                    if (!part.renameTo(dest)) throw new IOException();
                    context.getSharedPreferences("offline", 0).edit()
                            .putString(dest.getName(), meta.data.optString("Title", title))
                            .putString(dest.getName() + ".info", meta.data.toString()).apply();
                    jobs.remove(dest.getName());
                    changes.incrementAndGet();
                }
                message(context, "Saved to Downloads");
            } catch (Exception ignored) {
                if (!job.cancelled && !job.paused && (job.waiting || blocked(context))) {
                    job.waiting = true;
                    job.update("Waiting for network");
                } else if (!job.cancelled && !job.paused) {
                    job.update("Failed");
                    message(context, "Download failed. Check storage and connection or try another video.");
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
                        if (!dest.isFile()) new File(dest + ".thumb").delete();
                        if (jobs.get(dest.getName()) == job || dest.isFile()) pending(context).edit().remove(id).apply();
                        if (job.cancelled && jobs.get(dest.getName()) == job) jobs.remove(dest.getName());
                    }
                    changes.incrementAndGet();
                }
            }
        });
    }

    private static boolean usable(MediaFormat format, String type) {
        return format != null && format.getMimeType() != null && format.getMimeType().startsWith(type)
                && format.getUrl() != null && format.getUrl().startsWith("https://") && !format.isOtf();
    }

    private static long length(MediaFormat format) {
        try { return Long.parseLong(format.getClen()); }
        catch (NumberFormatException ignored) { return -1; }
    }

    private static void fetch(MediaFormat format, File file, Job job, int start, int end) throws IOException {
        job.check();
        HttpURLConnection conn = (HttpURLConnection) new URL(format.getUrl()).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        MediaTransfer.copy(conn, file, String.valueOf(format.getITag()), length(format), (received, expected) -> {
            job.check();
            if (expected > 0 && start >= 0 && end >= 0) {
                long percent = start + (end - start) * received / expected;
                job.update(Math.min(99, percent) + "%");
            } else {
                job.update((received / 1048576) + " MB");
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
