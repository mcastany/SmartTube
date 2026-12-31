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
    private static final java.util.Map<Object,String> playing = new java.util.WeakHashMap<>();

    static synchronized void playing(Object player, String name) {
        if (name == null) playing.remove(player);
        else playing.put(player,name);
    }

    private static synchronized boolean inUse(String name) {
        return playing.containsValue(name);
    }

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
            case "Storage unavailable": return context.getString(R.string.pad_missing_volume);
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

    public static void personalLibrary(Context context,boolean enabled) {
        synchronized (jobs) {
            DownloadLibraries.select(context,enabled);
            changed();
        }
    }

    public static int activeCount(Context context) {
        synchronized (jobs) {
            int count = 0;
            String scope = DownloadLibraries.current(context);
            for (Map.Entry<String,Job> entry : jobs.entrySet()) {
                Job job = entry.getValue();
                if (job.active && !job.cancelled && !job.paused && DownloadLibraries.visible(context,entry.getKey(),scope)) count++;
            }
            return count;
        }
    }

    public static String progress(Context context,String id) {
        synchronized (jobs) {
            Job job = DownloadLibraries.visible(context,id+".mp4") ? jobs.get(id + ".mp4") : null;
            if (job == null && DownloadLibraries.visible(context,id+"~a.mp4")) job = jobs.get(id+"~a.mp4");
            if (job == null && DownloadLibraries.visible(context,id+"~v.mp4")) job = jobs.get(id+"~v.mp4");
            return job == null ? null : job.status;
        }
    }

    static void control(Context context, String id, boolean cancel) {
        if (!DownloadLibraries.visible(context,id+".mp4")) return;
        synchronized (jobs) {
            Job job = jobs.get(id + ".mp4");
            if (job == null || !job.active || job.paused || job.cancelled) return;
            Card card = new Card(context,DownloadStorage.pendingFile(context,id + ".mp4"),job.title,job);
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

    static void changed() {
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
        return wifiOnly(context) && wifiUnavailable(context);
    }

    static boolean wifiConnected(Context context) {
        android.net.ConnectivityManager cm = (android.net.ConnectivityManager)
                context.getSystemService(Context.CONNECTIVITY_SERVICE);
        return cm != null && !cm.isActiveNetworkMetered() && !wifiUnavailable(context);
    }

    private static boolean wifiUnavailable(Context context) {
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

    private static String smartOwner(Context context) {
        return ChannelDownloads.key(context) + "/" + DownloadLibraries.current(context);
    }

    private static boolean waitingForSmartNetwork(Context context,String id) {
        String owner = prefs(context).getString("wifi."+id,null);
        return owner != null && (!owner.equals(smartOwner(context)) || !SmartLibrary.allowed(context) || !wifiConnected(context));
    }

    static boolean enqueueSmart(Context context,Video video) {
        return enqueueSmart(context,video,preset(context));
    }

    static long reservation(Context c,String file){
        String state=pending(c).getString(file.substring(0,file.length()-4),"");
        if(!state.startsWith("Q") && !state.startsWith("P"))return 0;
        return Math.max(1,prefs(c).getLong(file+".estimatedSize",0));
    }
    static int queuePlaylistTrack(Context c,Video video,int height,String name,long estimate){
        if(!SmartLibrary.allowed(c) || !wifiConnected(c) || !DownloadKey.valid(video.videoId))return 2;
        synchronized(jobs){
            String key=DownloadKey.forFormat(c,video.videoId,height);
            Job job=jobs.get(key+".mp4");
            if(job!=null && (job.active || job.paused || job.cancelled || job.waiting))
                return !job.cancelled && DownloadLibraries.visible(c,key+".mp4")?0:2;
            if(pending(c).contains(key) && (!DownloadLibraries.visible(c,key+".mp4") ||
                    pending(c).getString(key,"").startsWith("P")))return DownloadLibraries.visible(c,key+".mp4")?0:2;
            if(!PlaylistSync.fits(c,name,key+".mp4",estimate))return 1;
            if(DownloadStorage.file(c,key+".mp4").isFile()){
                if(!DownloadLibraries.visible(c,key+".mp4"))enqueue(c,video,height,false);
                return DownloadKey.exists(c,key)?0:2;
            }
            prefs(c).edit().putString("wifi."+key,smartOwner(c)).putString("autoList."+key,name).apply();
            enqueue(c,video,height,false);
            if(!pending(c).contains(key))prefs(c).edit().remove("wifi."+key).remove("autoList."+key).apply();
            return pending(c).getString(key,"").startsWith("Q") || DownloadKey.exists(c,key)?0:2;
        }
    }

    static boolean enqueueSmart(Context context,Video video,int height) {
        String id = video.videoId;
        if (id == null || !id.matches("[a-zA-Z0-9_-]+") || !SmartLibrary.allowed(context) || !wifiConnected(context)) return false;
        synchronized (jobs) {
            id = DownloadKey.forFormat(context,id,height);
            if (pending(context).contains(id) || DownloadStorage.file(context,id+".mp4").isFile()
                    || ChannelDownloads.prefs(context).getBoolean("synced."+DownloadLibraries.current(context)+"."+id,false)) return false;
            prefs(context).edit().putString("wifi."+id,smartOwner(context)).apply();
            enqueue(context,video,height,false);
            if (pending(context).contains(id)) return true;
            prefs(context).edit().remove("wifi."+id).apply();
            return false;
        }
    }

    public static boolean makeRoom(Context c) {
        return DownloadLibraries.state(c,DownloadLibraries.current(c)).getBoolean("make_room",false);
    }

    public static void makeRoom(Context c,boolean enabled) {
        DownloadLibraries.state(c,DownloadLibraries.current(c)).edit().putBoolean("make_room",enabled).apply();
    }

    private static long budget(Context context,Job job,long limit,long existing,long temporary,long needed) {
        long left = TabletPolicy.remainingBytes(limit,existing,temporary);
        if (needed <= left || needed > limit || !makeRoom(context) || !SmartLibrary.allowed(context)
                || !smartOwner(context).equals(job.owner)) return left;
        String scope = DownloadLibraries.current(context);
        android.content.SharedPreferences state = DownloadLibraries.state(context,scope);
        List<Card> candidates = new ArrayList<>();
        long reclaimable = 0;
        for (SettingsItem item : library(context)) if (item instanceof Card) {
            Card card = (Card)item;
            if (card.job != null || inUse(card.key()) || card.kept || !card.completed || card.bytes <= 0 ||
                    DownloadLibraries.otherCopies(context,card.key(),scope)) continue;
            candidates.add(card);
            reclaimable += card.bytes;
        }
        if (reclaimable < existing-temporary+needed-limit) return left;
        Collections.sort(candidates, (a,b) -> Long.compare(state.getLong(a.key()+".completed",0),
                state.getLong(b.key()+".completed",0)));
        for (Card card : candidates) {
            if (left >= needed || !makeRoom(context) || !smartOwner(context).equals(job.owner) || job.cancelled || job.paused) break;
            if (inUse(card.key()) || state.getBoolean(card.key()+".keep",false) || state.getLong(card.key()+".completed",0) <= 0
                    || DownloadLibraries.otherCopies(context,card.key(),scope)) continue;
            card.remove(context);
            left = TabletPolicy.remainingBytes(limit,used(context),temporary);
        }
        return left;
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

    public static long[] breakdown(Context context) {
        long[] sizes=new long[5];
        for(File root:DownloadStorage.roots(context)){
            File[] files=root.listFiles();
            if(files==null)continue;
            for(File f:files)if(f.isFile()){
                String n=f.getName();
                int type=n.endsWith(".thumb") || n.endsWith(".cover") ? 2 :
                        n.endsWith(".part") || n.endsWith(".audio") || n.endsWith(".video") ? 3 :
                        DownloadKey.validFile(n) ? (prefs(context).getBoolean(n+".audioOnly",false)?0:1) : 4;
                sizes[type]+=f.length();
            }
        }
        return sizes;
    }

    public static long used(Context context) {
        long size = 0;
        for (File root : DownloadStorage.roots(context)) {
            File[] files = root.listFiles();
            if (files != null) for (File file : files) if (file.isFile()) size += file.length();
        }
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
            long completed = DownloadLibraries.state(context,card.scope).getLong(card.file.getName() + ".completed", 0);
            if (card.job == null && !inUse(card.key()) && !card.kept && TabletPolicy.expired(completed, days, now)) result.add(card);
        }
        return result;
    }

    private static final class Job {
        final String title;
        volatile String status = "Queued";
        Context context;
        volatile DownloadWorker worker;
        Video source;
        volatile long secondsLeft, bytesPerSecond;
        String owner, smartId;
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
            if (worker != null && worker.isStopped() || context != null && (blocked(context) || disconnected(context) || smartId != null && waitingForSmartNetwork(context,smartId))) {
                waiting = true;
                throw new InterruptedIOException();
            }
        }
    }

    public static final class Card extends SettingsItem {
        public String key() { return file.getName(); }
        public final String transferId;
        public boolean removeConfirmed(Context c,String token,int kind,long time,long length){
            synchronized(jobs){
                if(!current(c) || jobs.get(key())!=job)return false;
                String live=prefs(c).getString(key()+".transferId","");
                if(!token.equals(live))return false;
                if(kind==5 && (category()!=5 || file.lastModified()!=time || file.length()!=length))return false;
                boolean replacement=job!=null && prefs(c).contains(key()+".replacement");
                remove(c);
                if(replacement)return false;
                return !current(c) || !file.exists() && jobs.get(key())==null || job!=null && job.cancelled;
            }
        }
        public long reservedBytes(){return reservation(contextForCard,key());}
        public String waitingReason(Context c){
            String id=key().substring(0,key().length()-4);
            if("Waiting for network".equals(status)){
                boolean wifi=wifiOnly(c) || prefs(c).contains("wifi."+id);
                return c.getString(wifi?R.string.ux_wait_wifi:R.string.ux_wait_net);
            }
            if("Queued".equals(status) && !disconnected(c) && wifiUnavailable(c)
                    && (wifiOnly(c) || prefs(c).contains("wifi."+id)))return c.getString(R.string.ux_wait_wifi);
            return statusLabel(c,status);
        }
        public final String status;
        public final String estimate;
        public final String tracks;
        public final boolean active;
        public final boolean paused;
        public final boolean kept, completed, dueSoon, audioOnly;
        public final String cleanupLabel;
        private final String scope;
        private boolean current(Context context) {
            return scope.equals(DownloadLibraries.current(context)) && DownloadLibraries.visible(context,key(),scope);
        }
        public void toggleKeep(Context context) {
            if (!current(context)) return;
            DownloadLibraries.state(context,scope).edit().putBoolean(file.getName() + ".keep", !kept).apply();
            changed();
        }
        public final long bytes, durationSeconds, downloadedAt;
        public final File thumbnail;
        public final String duration;
        public final String channel, album;
        public final String details;
        public final int watched;
        public final String size;
        private final File file;
        private final Job job;
        private final Context contextForCard;
        Card(Context context, File file, String title, Job job) {
            this(context,file,title,job,job == null && prefs(context).getBoolean(file.getName()+".audioOnly",false)
                    ? AudioLibrary.tags(context,file.getName()) : null);
        }
        private Card(Context context, File file, String title, Job job, MusicTags tags) {
            super(tags == null ? title : tags.title, () -> {
                if (file.isFile() && DownloadLibraries.visible(context,file.getName())) context.startActivity(new Intent(context, OfflinePlayer.class)
                        .putExtra("file", file.getName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                else message(context, job == null ? context.getString(R.string.tablet_unavailable) : statusLabel(context,job.status));
            }, android.R.drawable.ic_media_play);
            this.file = file;
            contextForCard = context.getApplicationContext();
            scope = DownloadLibraries.current(context);
            android.content.SharedPreferences state = DownloadLibraries.state(context,scope);
            kept = state.getBoolean(file.getName() + ".keep",false);
            thumbnail = MusicArtwork.file(context,file);
            OfflineMetadata meta = new OfflineMetadata(context, file.getName());
            duration = meta.data.optString("Duration");
            channel = tags == null ? meta.data.optString("Channel") : tags.artist;
            album = tags == null ? "" : tags.album;
            size = job == null && file.isFile() ? android.text.format.Formatter.formatFileSize(context, file.length()) : "";
            int position = state.getInt(file.getName() + ".position", 0);
            long seconds = 0;
            if (duration.matches("[0-9]{1,6}(:[0-9]{2}){1,2}")) {
                for (String part : duration.split(":")) seconds = seconds * 60 + Integer.parseInt(part);
            }
            transferId=prefs(context).getString(file.getName()+".transferId","");
            bytes = file.length();
            downloadedAt = file.lastModified();
            durationSeconds = seconds;
            long completedAt = state.getLong(file.getName()+".completed",0);
            completed = job == null && completedAt > 0;
            long deadline = TabletPolicy.cleanupAt(completedAt,retention(context),kept || !completed);
            long now = System.currentTimeMillis();
            dueSoon = TabletPolicy.dueSoon(deadline,now);
            cleanupLabel = deadline == 0 ? "" : deadline <= now ? context.getString(R.string.pad_cleanup_due)
                    : context.getString(R.string.pad_cleanup_date,android.text.format.DateUtils.formatDateTime(context,deadline,
                        android.text.format.DateUtils.FORMAT_SHOW_DATE | android.text.format.DateUtils.FORMAT_SHOW_TIME));
            watched = completed ? 100 : seconds > 0 ? (int) Math.min(100, position / (10 * seconds)) : 0;
            estimate = job != null && job.active && job.secondsLeft > 0 && job.status.endsWith("%")
                    ? context.getString(R.string.pad_time_left,android.text.format.DateUtils.formatElapsedTime(job.secondsLeft)) : "";
            audioOnly = job == null && file.isFile() && prefs(context).getBoolean(file.getName()+".audioOnly",false);
            tracks = file.isFile() ? trackSummary(context,file) : "";
            details = (cleanupLabel.isEmpty() ? "" : cleanupLabel + "\n") + tracks + (tracks.isEmpty() ? "" : "\n") + meta.details(context) + (size.isEmpty() ? "" : "\n" + size);
            this.job = job;
            status = job == null ? "Complete" : job.status;
            active = job != null && job.active;
            paused = job != null && job.paused;
        }

        private static String trackSummary(Context context,File file) {
            String audio = prefs(context).getString(file.getName()+".audioLanguage","");
            if (prefs(context).getBoolean(file.getName()+".audioOnly",false))
                return context.getString(R.string.touch_audio_only) + (audio.isEmpty() ? "" : " · "+audio);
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

        public String transferKey() {
            String id=key().substring(0,key().length()-4);
            return DownloadKey.source(id)+(TabletPolicy.audioOnly(quality(contextForCard,id))?"~a":"~v");
        }

        public boolean failed() {
            return category() == 4 && size.isEmpty();
        }

        public void removeFailed(Context context) {
            synchronized (jobs) {
                // A retry or completion may have replaced this card while the prompt was open.
                if (!failed() || job.cancelled || !matchesBulk(4,job.active,job.waiting,job.paused)
                        || !current(context) || jobs.get(key()) != job || file.exists() || DownloadKey.exists(context,file.getName().replace(".mp4",""))) return;
                remove(context);
            }
        }

        public boolean canPrioritize() {
            return job != null && job.worker == null && (active && "Queued".equals(status) || job.waiting && !paused);
        }

        public void prioritize() {
            synchronized (jobs) {
                if (!current(contextForCard) || jobs.get(file.getName()) != job || !canPrioritize()) return;
                List<String> order = order(contextForCard);
                String id = key().replace(".mp4","");
                order.remove(id);
                order.add(0,id);
                saveOrder(contextForCard,order);
            }
        }

        public boolean sameVideo(Card other) {
            return file.equals(other.file) && job == other.job;
        }

        /** A pending confirmation must never reverse a transfer that has since changed state. */
        public void applyBulk(Context context,int category) {
            synchronized (jobs) {
                if (job == null || !matchesBulk(category,job.active,job.waiting,job.paused)) return;
                toggle(context);
            }
        }

        static boolean matchesBulk(int category,boolean active,boolean waiting,boolean paused) {
            if (category == 1) return (active || waiting) && !paused;
            if (active || waiting) return false;
            return category == 3 ? paused : category == 4 && !paused;
        }

        public void toggle(Context context) {
            synchronized (jobs) {
                if (!current(context) || job == null || jobs.get(file.getName()) != job || job.cancelled) return;
                String id = file.getName().replace(".mp4", "");
                if (job.active || job.waiting && !job.paused) {
                    if ("Queued".equals(job.status) || job.waiting && job.worker == null) {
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
                    job.waiting = false;
                    job.update("Pausing…");
                    pending(context).edit().putString(id, "P" + job.title).apply();
                } else {
                    jobs.remove(file.getName());
                    Video video = Video.from(DownloadKey.source(id));
                    video.title = job.title;
                    enqueue(context, video, quality(context, id), true);
                }
            }
        }

        public void remove(Context context) {
            synchronized (jobs) {
                if (!current(context) || jobs.get(file.getName()) != job) return;
                PlaylistSync.invalidateBudgets();
                if (job != null && prefs(context).contains(key()+".replacement")) {
                    job.cancelled=true;
                    pending(context).edit().remove(key().substring(0,key().length()-4)).apply();
                    prefs(context).edit().remove(key()+".replacement").apply();
                    if (job.worker==null) {
                        jobs.remove(key());
                        cleanParts(file);
                    }
                    changed();
                    return;
                }
                if (DownloadLibraries.otherCopies(context,key(),scope)) {
                    MusicArtwork.reset(context,file);
                    DownloadLibraries.forget(context,key(),scope);
                    changed();
                    return;
                }
                if (DownloadStorage.target(context,file.getName(),true) == null) {
                    message(context,context.getString(R.string.pad_missing_volume));
                    return;
                }
                String id=key().substring(0,key().length()-4);
                prefs(context).edit().remove("wifi."+id).remove("autoList."+id).remove("repairList."+id).apply();
                pending(context).edit().remove(file.getName().replace(".mp4", "")).apply();
                if (job != null && job.active) {
                    job.cancelled = true;
                    if (job.worker == null) {
                        jobs.remove(file.getName());
                        cleanParts(file);
                        DownloadLibraries.forget(context,key(),scope);
                        prefs(context).edit().remove(file.getName()+".volume").apply();
                    }
                    job.update("Cancelling…");
                    return;
                }
                if (file.exists() && !file.delete()) {
                    message(context, context.getString(R.string.pad_delete_error));
                    return;
                }
                jobs.remove(file.getName());
                DownloadLibraries.forget(context,key(),scope);
                MusicArtwork.reset(context,file);
                new File(file+".thumb").delete();
                OfflineCaptions.remove(file);
                prefs(context).edit().remove(file.getName()+".volume").remove(file.getName()+".estimatedSize").remove(file.getName() + ".keep").remove(file.getName()+".audioOnly").remove(file.getName()+".audioLanguage")
                        .remove(file.getName()+".subtitleLanguage").apply();
                cleanParts(file);
                context.getSharedPreferences("offline", 0).edit().remove(file.getName())
                        .remove(file.getName()+".playedAt").remove(file.getName()+".durationMs")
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
        return DownloadKey.preferred(context,id,false) != null;
    }

    public static boolean hasSavedVideos(Context context) {
        String scope = DownloadLibraries.current(context);
        for (File root : DownloadStorage.roots(context)) {
            String[] files = root.list((dir,name) -> name.endsWith(".mp4") && DownloadLibraries.visible(context,name,scope));
            if (files != null && files.length > 0) return true;
        }
        return false;
    }

    /** Only delete entries covered by the confirmation, even if a transfer finished in the meantime. */
    public static void eraseDownloads(Context context,String scope,Set<String> confirmed) {
        if (!scope.equals(DownloadLibraries.current(context)) || confirmed.isEmpty()) return;
        for (SettingsItem item : library(context)) {
            if (!(item instanceof Card)) continue;
            Card card = (Card)item;
            if (!scope.equals(card.scope) || !scope.equals(DownloadLibraries.current(context))) return;
            if (confirmed.contains(card.key())) card.remove(context);
        }
        changed();
    }

    public static boolean hasLibrary(Context context) {
        synchronized (jobs) {
            for (String name : jobs.keySet()) if (DownloadLibraries.visible(context,name)) return true;
            return hasSavedVideos(context);
        }
    }

    private static List<String> order(Context context) {
        return TabletPolicy.downloadOrder(prefs(context).getString("queueOrder",""),pending(context).getAll());
    }

    private static void saveOrder(Context context,List<String> ids) {
        prefs(context).edit().putString("queueOrder",android.text.TextUtils.join(",",ids)).apply();
        changed();
    }

    public static void reorder(Context context,List<Card> draft) {
        synchronized (jobs) {
            List<String> ids = new ArrayList<>();
            for (Card card : draft) {
                if (jobs.get(card.key()) == card.job && card.canPrioritize())
                    ids.add(card.key().replace(".mp4",""));
            }
            saveOrder(context,ids);
        }
    }

    static String nextTransfer(Context context,String scheduled) {
        synchronized (jobs) {
            List<String> ids = order(context);
            if (ids.isEmpty() || !pending(context).getString(scheduled,"").startsWith("Q")) return scheduled;
            for (String id : ids) {
                if (!waitingForSmartNetwork(context,id) && DownloadStorage.target(context,id+".mp4",true) != null) return id;
            }
            return scheduled;
        }
    }

    /** WorkManager serializes media transfers. Do not guess missing durations. */
    public static long queueSeconds(Context context) {
        long seconds = 0, speed = 0, queued = 0;
        synchronized (jobs) {
            for (Map.Entry<String, Job> entry : jobs.entrySet()) {
                Job job = entry.getValue();
                if (job.paused || job.cancelled || !job.active || !DownloadLibraries.visible(context,entry.getKey())) continue;
                if (job.status.endsWith("%")) {
                    seconds = job.secondsLeft;
                    speed = job.bytesPerSecond;
                } else if ("Queued".equals(job.status)) {
                    String name = entry.getKey();
                    long bytes = prefs(context).getLong(name+".estimatedSize",0);
                    if (bytes <= 0 || bytes > Long.MAX_VALUE-queued) return 0;
                    queued += bytes;
                } else return 0;
            }
        }
        return TabletPolicy.queueSeconds(seconds,queued,speed);
    }

    /** Bound metadata reads to the five visible Home shortcuts. Call off the main thread. */
    public static List<Card> recent(Context context,String scope) {
        PriorityQueue<File> newest=new PriorityQueue<>(6,Comparator.comparingLong(File::lastModified));
        for (File root:DownloadStorage.roots(context)) {
            File[] files=root.listFiles((dir,name)->DownloadKey.validFile(name));
            if (files==null) continue;
            for (File file:files) {
                if (!file.isFile() || !DownloadLibraries.visible(context,file.getName(),scope)
                        || !file.equals(DownloadStorage.file(context,file.getName()))) continue;
                newest.offer(file);
                if (newest.size()>5) newest.poll();
            }
        }
        List<Card> result=new ArrayList<>();
        while (!newest.isEmpty() && scope.equals(DownloadLibraries.current(context))) {
            File file=newest.poll();
            result.add(0,new Card(context,file,prefs(context).getString(file.getName(),file.getName()),null));
        }
        return result;
    }

    static void markArtworkChecked(Context c,String key,String scope,String version){
        synchronized(jobs){
            if(!scope.equals(DownloadLibraries.current(c)) || !DownloadLibraries.visible(c,key)
                    || !version.equals(prefs(c).getString(key+".transferId","")))return;
            OfflineMetadata existing=new OfflineMetadata(c,key);
            try{
                existing.data.put("artChecked",true);
                prefs(c).edit().putString(key+".info",existing.data.toString()).apply();
            }catch(org.json.JSONException ignored){}
        }
    }

    static boolean acceptImport(Context c,File temp,File file,String scope,String title,OfflineMetadata meta,boolean replacing,String version,File cover,boolean same,LocalAudioImport.Space space){
        synchronized(jobs){
            long limit=storageLimit(c);
            String key=file.getName();
            File thumbnail=new File(file+".thumb");
            long oldSize=file.length()+thumbnail.length();
            long delta=(same?file.length():temp.length())+cover.length()-oldSize;
            if(PrivateSession.active() || !scope.equals(DownloadLibraries.current(c)) || file.exists()!=replacing
                    || !version.equals(prefs(c).getString(key+".transferId",""))
                    || replacing && (inUse(key) || !DownloadLibraries.visible(c,key) || DownloadLibraries.otherCopies(c,key,scope))
                    || limit>0 && space.bytes(c,temp.length()+cover.length())+delta>limit)return false;
            if(same){
                if(!cover.renameTo(thumbnail))return false;
                space.added(delta);
                return true;
            }
            OfflineMetadata old=new OfflineMetadata(c,key);
            if(!temp.renameTo(file))return false;
            if(!cover.isFile() || !cover.renameTo(thumbnail))thumbnail.delete();
            space.added(file.length()+thumbnail.length()-oldSize);
            if(!replacing)DownloadLibraries.claim(c,key,scope,false);
            android.content.SharedPreferences edits=DownloadLibraries.state(c,scope);
            android.content.SharedPreferences.Editor update=edits.edit();
            for(String field:new String[]{"Title","Channel","Album"}){
                String suffix=field.equals("Channel")?"artist":field.toLowerCase(java.util.Locale.ROOT);
                String tag=key+".music."+suffix;
                if(!replacing || !edits.contains(tag) || edits.getString(tag,"").equals(old.data.optString(field)))
                    update.putString(tag,meta.data.optString(field));
            }
            update.remove(key+".position").remove(key+".completed").apply();
            android.content.SharedPreferences.Editor config=prefs(c).edit();
            DownloadStorage.pin(c,config,file);
            config.putString(key+".transferId",java.util.UUID.randomUUID().toString()).putString(key,title).putBoolean(key+".audioOnly",true).putString(key+".info",meta.data.toString()).apply();
            return true;
        }
    }

    public static List<SettingsItem> library(Context context) {
        List<SettingsItem> items = new ArrayList<>();
        List<File> saved = new ArrayList<>();
        String scope = DownloadLibraries.current(context);
        synchronized (jobs) {
            for (Map.Entry<String, Job> entry : jobs.entrySet()) {
                Job job = entry.getValue();
                if (!DownloadLibraries.visible(context,entry.getKey(),scope)) continue;
                items.add(new Card(context, DownloadStorage.pendingFile(context,entry.getKey()), job.title, job));
            }
            for (File dir : DownloadStorage.roots(context)) {
                File[] files = dir.listFiles((d,name) -> DownloadKey.validFile(name));
                if (files != null) Collections.addAll(saved,files);
            }
            Collections.sort(saved,(a,b) -> Long.compare(b.lastModified(),a.lastModified()));
            Set<String> seen = new HashSet<>(jobs.keySet());
            for (File file : saved) {
                if (!file.isFile() || !seen.add(file.getName()) || !DownloadLibraries.visible(context,file.getName(),scope)) continue;
                if (!file.equals(DownloadStorage.file(context,file.getName()))) {
                    android.content.SharedPreferences.Editor config = prefs(context).edit();
                    DownloadStorage.pin(context,config,file);
                    config.apply();
                }
                String title = prefs(context).getString(file.getName(), file.getName());
                items.add(new Card(context,file,title,null));
            }
        }
        int order = context.getSharedPreferences("offline", 0).getInt("sort", 0);
        if (order != 0) Collections.sort(items, (left, right) -> {
            Card a = (Card) left, b = (Card) right;
            if (a.active != b.active) return a.active ? -1 : 1;
            if (order == 3) return a.channel.compareToIgnoreCase(b.channel);
            return order == 1 ? Long.compare(b.bytes, a.bytes) : Long.compare(b.durationSeconds, a.durationSeconds);
        });
        List<String> ids = order(context);
        if (!ids.isEmpty()) {
            Map<String,Integer> ranks = new HashMap<>();
            for (int i=0;i<ids.size();i++) ranks.put(ids.get(i)+".mp4",i);
            Collections.sort(items,(a,b) -> Integer.compare(rank((Card)a,ranks),rank((Card)b,ranks)));
        }
        return items;
    }

    private static int rank(Card card,Map<String,Integer> ranks) {
        if (card.job != null && card.job.worker != null) return -1;
        return ranks.getOrDefault(card.key(),Integer.MAX_VALUE);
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

    static String playlistFile(Context context,Video track) {
        if (track==null || !DownloadKey.valid(track.videoId)) return null;
        if (track.offlineAudio==null) return DownloadKey.preferred(context,track.videoId,false);
        String key=DownloadKey.forFormat(context,track.videoId,track.offlineAudio ? TabletPolicy.AUDIO_BEST : 720);
        return DownloadKey.exists(context,key) ? key+".mp4" : null;
    }

    public static boolean savedTrack(Context context,Video track) {
        return playlistFile(context,track)!=null;
    }

    public static void playSaved(Context context, List<Video> videos) {
        playSaved(context,videos,0);
    }

    public static void playSaved(Context context, List<Video> videos, int start) {
        playSaved(context,videos,start,null);
    }

    public static void playSaved(Context context,List<Video> videos,int start,String playlist) {
        if (start < 0 || start >= videos.size()) { message(context,context.getString(R.string.tablet_empty)); return; }
        ArrayList<String> files = new ArrayList<>();
        int index = 0;
        for (int i=0;i<videos.size();i++) {
            Video video = videos.get(i);
            if (i == start) index = files.size();
            String name = playlistFile(context,video);
            if (DownloadKey.validFile(name) && DownloadLibraries.visible(context,name) && DownloadStorage.file(context,name).isFile()) files.add(name);
        }
        if (index >= files.size()) { message(context,context.getString(R.string.tablet_empty)); return; }
        if (files.size() < videos.size()) message(context,context.getString(R.string.touch_skip_missing,videos.size()-files.size()));
        Intent intent = new Intent(context,OfflinePlayer.class).putExtra("file",files.get(index)).putExtra("queueIndex",index);
        if (!(context instanceof android.app.Activity)) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Video first = videos.get(start);
        if (first.incognito) intent.putExtra("privateQueue",true);
        if (first.pendingPosMs > 0 && DownloadKey.source(intent.getStringExtra("file")).equals(first.videoId))
            intent.putExtra("startMs",first.pendingPosMs);
        ArrayList<String> original=null;
        if(PlaylistSync.option(context,playlist,"shuffle")){
            original=new ArrayList<>(files);
            intent.putExtra("shuffleAnchor",ListeningQueue.occurrence(files,index));
            String current=files.remove(index);
            java.util.Collections.shuffle(files);
            files.add(0,current);
            intent.putExtra("queueIndex",0).putExtra("shuffleQueue",true);
        }
        intent.putExtra("offlinePlaylist",playlist);
        intent.putExtra("repeatQueue",PlaylistSync.option(context,playlist,"repeat"))
                .putExtra("playlistSpeed",PlaylistSync.speed(context,playlist));
        context.startActivity(ListeningQueue.attach(context,intent,files,original));
    }

    public static void resumeWaiting(Context context) {
        synchronized (jobs) {
            for (Map.Entry<String, ?> entry : pending(context).getAll().entrySet()) {
                String id = entry.getKey();
                if (!DownloadKey.valid(id)) continue;
                String name = id + ".mp4";
                if (DownloadStorage.file(context,name).isFile() && !prefs(context).contains(name+".replacement")) {
                    pending(context).edit().remove(id).apply();
                    continue;
                }
                String value = String.valueOf(entry.getValue());
                if (value.isEmpty()) continue;
                Job existing = jobs.get(name);
                if (existing != null && (existing.active || !"Waiting for network".equals(existing.status))) continue;
                if (value.startsWith("F") || value.startsWith("L") || value.startsWith("U")) {
                    Job failed = new Job(value.substring(1));
                    failed.active = false;
                    jobs.put(name, failed);
                    failed.update(value.startsWith("L") ? "Limit" : value.startsWith("U") ? "Unavailable" : "Failed");
                    continue;
                }
                boolean paused = value.startsWith("P");
                if (paused || disconnected(context) || blocked(context)) {
                    if (existing != null) continue;
                    Job job = new Job(value.substring(1));
                    job.active = false;
                    job.paused = paused;
                    job.waiting = !paused;
                    job.update(paused ? "Paused" : "Waiting for network");
                    if (!paused) DownloadWorker.schedule(context,id,false);
                    jobs.put(name, job);
                } else {
                    Video video = Video.from(DownloadKey.source(id));
                    video.title = value.substring(1);
                    enqueue(context, video, quality(context, id), false,true);
                }
            }
        }
    }

    private static int quality(Context context, String id) {
        return prefs(context).getInt(id+".mp4.replacement",prefs(context).getInt(id + ".quality", 720));
    }

    private static final TransferPacer PACER = new TransferPacer();

    public static int[] qualities() { return new int[]{TabletPolicy.AUDIO_SMALL,TabletPolicy.AUDIO_BEST,360,480,720,1080}; }

    public static String qualityLabel(Context context,int height) {
        if (!TabletPolicy.audioOnly(height)) return height+"p";
        return context.getString(height == TabletPolicy.AUDIO_SMALL ? R.string.touch_audio_small : R.string.touch_audio_best);
    }
    public static int[] speeds() { return new int[]{0,128,256,512,1024,2048,5120}; }

    public static int preset(Context context) { return prefs(context).getInt("preset",720); }
    public static int bandwidth(Context context) { return prefs(context).getInt("bandwidth",0); }

    public static void configureTransfer(Context context,int preset,int bandwidth) {
        prefs(context).edit().putInt("preset",preset).putInt("bandwidth",bandwidth).apply();
    }

    public static void repair(android.app.Activity activity,List<Video> missing) {
        repair(activity,missing,null);
    }

    public static void repair(android.app.Activity activity,List<Video> missing,String playlist) {
        if (missing.isEmpty()) return;
        if (PrivateSession.active()) { message(activity,activity.getString(R.string.pad_private_save)); return; }
        if (localOnly(activity) || disconnected(activity)) {
            message(activity,activity.getString(R.string.touch_repair_offline));
            return;
        }
        Context context = activity.getApplicationContext();
        String scope = DownloadLibraries.current(context);
        String owner = DownloadedPlaylist.owner(context);
        String snapshot = DownloadedPlaylist.data(context);
        List<Video> audio=new ArrayList<>(),video=new ArrayList<>();
        for (Video item:missing) {
            if (item.offlineAudio!=null && savedTrack(context,item)) continue;
            if (!Boolean.FALSE.equals(item.offlineAudio)) audio.add(item);
            if (!Boolean.TRUE.equals(item.offlineAudio)) video.add(item);
        }
        if (audio.isEmpty() && video.isEmpty()) return;
        int[] heights = audio.isEmpty() ? new int[]{360,480,720,1080}
                : video.isEmpty() ? new int[]{TabletPolicy.AUDIO_SMALL,TabletPolicy.AUDIO_BEST} : qualities();
        String[] labels = new String[heights.length];
        for (int i=0;i<heights.length;i++) {
            int count=(TabletPolicy.audioOnly(heights[i]) ? audio : video).size();
            long bytes=0;
            boolean unknown=false;
            for(Video track:TabletPolicy.audioOnly(heights[i])?audio:video){
                long size=TabletPolicy.estimateBytes(track.getDurationMs()/1000,heights[i]);
                if(size<=0)unknown=true;else bytes+=size;
            }
            labels[i] = qualityLabel(activity,heights[i])+" · "+count+" · "+
                    (unknown?activity.getString(R.string.pad_unknown_size):"≈ "+android.text.format.Formatter.formatFileSize(activity,bytes));
        }
        new android.app.AlertDialog.Builder(activity,R.style.TabletDialog)
                .setTitle(activity.getString(R.string.touch_repair_list,missing.size())+"\n"+space(activity))
                .setNegativeButton(android.R.string.cancel,null)
                .setItems(labels,(dialog,index) -> {
                    if (!scope.equals(DownloadLibraries.current(context)) || !owner.equals(DownloadedPlaylist.owner(context))
                            || !java.util.Objects.equals(snapshot,DownloadedPlaylist.data(context)) || PrivateSession.active()) {
                        message(context,context.getString(R.string.touch_library_changed));
                        return;
                    }
                    if (disconnected(context) || localOnly(context)) {
                        message(context,context.getString(R.string.touch_repair_offline));
                        return;
                    }
                    notifications(activity);
                    PlaylistBatch.start(context,playlist,TabletPolicy.audioOnly(heights[index])?audio:video,heights[index]);
                }).show();
    }

    public static void save(Context activity, Video video) {
        chooseQuality(activity, video, false);
    }

    private static String space(Context context) {
        long limit = storageLimit(context);
        long free = DownloadStorage.free(context);
        return context.getString(R.string.tablet_space, android.text.format.Formatter.formatFileSize(context,used(context)),
                android.text.format.Formatter.formatFileSize(context,free)) + (limit <= 0 ? "" :
                "\n" + context.getString(R.string.pad_budget,android.text.format.Formatter.formatFileSize(context,limit),
                        android.text.format.Formatter.formatFileSize(context,Math.max(0,limit-used(context)))));
    }

    private static void notifications(Context activity) {
        if (android.os.Build.VERSION.SDK_INT >= 33 && activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED && !prefs(activity).getBoolean("askedNotifications",false)) {
            prefs(activity).edit().putBoolean("askedNotifications",true).apply();
            new android.app.AlertDialog.Builder(activity).setMessage(DownloadLibraries.personal(activity) ? R.string.pad_personal_notify : R.string.pad_notify)
                    .setNegativeButton(android.R.string.cancel,null)
                    .setPositiveButton(android.R.string.ok,(d,i) -> ((android.app.Activity) activity).requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 5342)).show();
        }
    }

    public static void chooseQuality(Context activity, Video video, boolean playlist) {
        if (PrivateSession.active()) {
            message(activity,activity.getString(R.string.pad_private_save));
            return;
        }
        if (!(activity instanceof android.app.Activity) || ((android.app.Activity) activity).isFinishing()) {
            message(activity, activity.getString(R.string.tablet_open_video));
            return;
        }
        if (video == null || (!playlist && (video.videoId == null || !video.videoId.matches("[a-zA-Z0-9_-]+")))) {
            message(activity,activity.getString(R.string.tablet_unavailable));
            return;
        }
        String library = DownloadLibraries.current(activity);
        int[] heights = qualities();
        String[] labels = new String[heights.length];
        int preferred = preset(activity);
        for (int i=0;i<heights.length;i++) {
            labels[i] = qualityLabel(activity,heights[i]);
            if (heights[i] == preferred) labels[i] += "   · " + activity.getString(R.string.pad_preferred);
        }
        if (!playlist) {
            long seconds = video.getDurationMs() / 1000;
            for (int i=0;i<heights.length;i++) {
                long bytes = TabletPolicy.estimateBytes(seconds, heights[i]);
                String saved=DownloadKey.forFormat(activity,video.videoId,heights[i]);
                if (DownloadKey.exists(activity,saved) && quality(activity,saved)==heights[i])
                    labels[i]+=" · "+activity.getString(R.string.pad_saved);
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
                    if (!library.equals(DownloadLibraries.current(activity)) || PrivateSession.active()) return;
                    if (playlist) loadPlaylist((android.app.Activity) activity, video, heights[index]);
                    else {
                        String name = DownloadKey.forFormat(activity,video.videoId,heights[index])+".mp4";
                        if (!DownloadLibraries.visible(activity,name,library) && DownloadStorage.file(activity,name).isFile()) {
                            new android.app.AlertDialog.Builder(activity,R.style.TabletDialog).setTitle(R.string.pad_reuse_title)
                                    .setMessage(R.string.pad_reuse_detail)
                                    .setNegativeButton(android.R.string.cancel,null)
                                    .setPositiveButton(android.R.string.ok,(d,i) -> {
                                        if (!library.equals(DownloadLibraries.current(activity)) || PrivateSession.active()) return;
                                        synchronized (jobs) {
                                            if (reuse(activity,name,library)) message(activity,activity.getString(R.string.pad_added_library));
                                            else message(activity,activity.getString(R.string.tablet_unavailable));
                                        }
                                    }).show();
                            return;
                        }
                        String key=name.substring(0,name.length()-4);
                        if (DownloadKey.exists(activity,key) && quality(activity,key)!=heights[index]) {
                            new android.app.AlertDialog.Builder(activity,R.style.TabletDialog).setTitle(R.string.tablet_quality)
                                    .setMessage(activity.getString(R.string.replace_quality,qualityLabel(activity,quality(activity,key)),labels[index]))
                                    .setNegativeButton(android.R.string.cancel,null)
                                    .setPositiveButton(android.R.string.ok,(d,i)-> {
                                        if (PrivateSession.active() || !library.equals(DownloadLibraries.current(activity))) return;
                                        synchronized (jobs) {
                                            if (!DownloadKey.exists(activity,key) || jobs.containsKey(name)
                                                    || DownloadLibraries.otherCopies(activity,name,library)) {
                                                message(activity,activity.getString(R.string.tablet_unavailable));
                                                return;
                                            }
                                            prefs(activity).edit().putInt(name+".replacement",heights[index]).apply();
                                            enqueue(activity,video,heights[index],true);
                                            if (!pending(activity).contains(key)) prefs(activity).edit().remove(name+".replacement").apply();
                                        }
                                    }).show();
                            return;
                        }
                        enqueue(activity.getApplicationContext(), video, heights[index], true);
                        notifications(activity);
                    }
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private static com.liskovsoft.mediaserviceinterfaces.data.MediaGroup firstPage(Video playlist) {
        com.liskovsoft.mediaserviceinterfaces.ServiceManager manager =
                com.liskovsoft.youtubeapi.service.YouTubeServiceManager.instance();
        if (playlist.mediaItem instanceof SavedPlaylists.Card || (!playlist.hasVideo() && playlist.mediaItem != null && playlist.hasPlaylist())) {
            return SavedPlaylists.videos(manager.getContentService(),playlist.mediaItem);
        }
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

    private static Video playlistTrack(com.liskovsoft.mediaserviceinterfaces.data.MediaItem item,String playlistId) {
        if (item == null) return null;
        try {
            String id = item.getVideoId();
            if (id == null || !id.matches("[a-zA-Z0-9_-]+") || item.isLive() || item.isUpcoming()
                    || playlistId != null && !playlistId.equals(item.getPlaylistId())) return null;
            String title = item.getTitle();
            if (title == null || title.trim().isEmpty()) return null;
            switch (title.trim().toLowerCase(Locale.ROOT)) {
                case "[deleted video]": case "[private video]":
                case "[vídeo eliminado]": case "[vídeo privado]":
                case "[video eliminado]": case "[video privado]": return null;
            }
            return Video.from(item);
        } catch (RuntimeException malformed) {
            // Metadata is decoded lazily. A broken entry must not discard the rest of the page.
            android.util.Log.w("OfflineVideos","Skipping malformed playlist entry: "+malformed.getClass().getSimpleName());
            return null;
        }
    }

    static int collectPlaylist(com.liskovsoft.mediaserviceinterfaces.ContentService service,
                                com.liskovsoft.mediaserviceinterfaces.data.MediaGroup page, String playlistId,
                                Map<String,Video> videos, List<Video> tracks, java.util.concurrent.Callable<Boolean> cancelled,
                                io.reactivex.functions.Predicate<String> saved) throws Exception {
        Set<String> pages = new HashSet<>();
        int skipped = 0;
        while (page != null && !cancelled.call()) {
            List<com.liskovsoft.mediaserviceinterfaces.data.MediaItem> items = page.getMediaItems();
            if (items == null && page.getNextPageKey() == null) throw new IOException();
            if (items != null) for (com.liskovsoft.mediaserviceinterfaces.data.MediaItem item : items) {
                Video video = playlistTrack(item,playlistId);
                if (video == null) { skipped++; continue; }
                tracks.add(video);
                if (!saved.test(video.videoId)) videos.put(video.videoId, video);
            }
            String next = page.getNextPageKey();
            if (next == null || next.isEmpty()) break;
            if (!pages.add(next)) throw new IOException();
            page = service.continueGroup(page);
            if (page == null) throw new IOException();
        }
        return skipped;
    }

    private static void loadPlaylist(android.app.Activity activity, Video playlist, int height) {
        Context context = activity.getApplicationContext();
        if (blocked(context) || disconnected(context)) {
            message(context, context.getString(R.string.tablet_list_network));
            return;
        }
        String scope = DownloadLibraries.current(activity);
        String account = ChannelDownloads.key(activity);
        String owner = DownloadedPlaylist.owner(activity);
        android.app.ProgressDialog progress = new android.app.ProgressDialog(activity);
        progress.setMessage(context.getString(R.string.tablet_list_loading));
        java.util.concurrent.atomic.AtomicBoolean cancelled = new java.util.concurrent.atomic.AtomicBoolean();
        progress.setOnCancelListener(d -> cancelled.set(true));
        progress.show();
        new Thread(() -> {
            Map<String, Video> videos = new LinkedHashMap<>();
            List<Video> tracks = new ArrayList<>();
            String title;
            int skipped;
            try {
                com.liskovsoft.mediaserviceinterfaces.ContentService service =
                        com.liskovsoft.youtubeapi.service.YouTubeServiceManager.instance().getContentService();
                com.liskovsoft.mediaserviceinterfaces.data.MediaGroup page = firstPage(playlist);
                if (page == null) throw new IOException();
                String label = playlist.hasVideo() ? page.getTitle() : playlist.getTitle();
                if (label == null || label.trim().isEmpty()) label = playlist.getGroupTitle();
                title = label == null || label.trim().isEmpty() ? context.getString(R.string.header_playlists) : label.trim();
                boolean verifyId = playlist.hasVideo() && (playlist.mediaItem == null ||
                        playlist.mediaItem.getReloadPageKey() == null);
                skipped = collectPlaylist(service,page,verifyId ? playlist.playlistId : null,videos,tracks,
                        () -> {
                            if (blocked(context) || !account.equals(ChannelDownloads.key(context))) throw new IOException();
                            return cancelled.get();
                        },id -> DownloadKey.exists(context,DownloadKey.forFormat(context,id,height)));
                for (Video track:tracks) track.offlineAudio=TabletPolicy.audioOnly(height);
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
                if (!scope.equals(DownloadLibraries.current(context)) || !account.equals(ChannelDownloads.key(context))
                        || !owner.equals(DownloadedPlaylist.owner(context)) || PrivateSession.active()) return;
                if (tracks.isEmpty()) {
                    message(context, context.getString(R.string.touch_no_tracks));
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
                String source = playlist.playlistId;
                if (source == null && playlist.mediaItem != null) source = SavedPlaylists.id(playlist.mediaItem);
                if (source != null && !source.isEmpty()) for (Video track : tracks) track.playlistId = source;
                String original = DownloadedPlaylist.data(context);
                List<String> copies = DownloadedPlaylist.matchingLists(original,source);
                String replace = copies.isEmpty() ? null : copies.get(0);
                int[] selection = {0};
                android.app.AlertDialog.Builder prompt = new android.app.AlertDialog.Builder(activity)
                        .setTitle(title)
                        .setMessage((copies.size() > 1 ? context.getString(R.string.touch_choose_copy)+"\n" :
                                replace == null ? "" : context.getString(R.string.touch_update_list_hint,replace)+"\n")
                                + context.getString(R.string.touch_playlist_snapshot,tracks.size(),videos.size())
                                + (skipped == 0 ? "" : "\n"+context.getString(R.string.touch_skipped_tracks,skipped))
                                + (videos.isEmpty() ? "" : "\n" + context.getString(R.string.tablet_bulk_size, qualityLabel(context,height), android.text.format.Formatter.formatFileSize(
                                context, DownloadStorage.free(context))) + "\n" + size
                                + (unknown == 0 ? "" : " · " + context.getString(R.string.pad_unknown_count,unknown))
                                + "\n" + space(activity)))
                        .setNegativeButton(android.R.string.cancel, null);
                if (copies.size() > 1) {
                    android.widget.Spinner picker = new android.widget.Spinner(activity);
                    picker.setAdapter(new android.widget.ArrayAdapter<>(activity,
                            android.R.layout.simple_spinner_dropdown_item,copies));
                    picker.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                        public void onItemSelected(android.widget.AdapterView<?> parent,android.view.View v,int index,long id) {
                            selection[0] = index;
                        }
                        public void onNothingSelected(android.widget.AdapterView<?> parent) { }
                    });
                    prompt.setView(picker);
                }
                android.content.DialogInterface.OnClickListener save = (dialog, which) -> {
                    if (!scope.equals(DownloadLibraries.current(context)) || !account.equals(ChannelDownloads.key(context)) || PrivateSession.active()) return;
                    String savedName=DownloadedPlaylist.saveNamed(context,owner,title,tracks,original,copies.isEmpty() ? null : copies.get(selection[0]),
                            which == android.content.DialogInterface.BUTTON_NEUTRAL);
                    if(savedName==null){
                        message(context,context.getString(R.string.tablet_list_error));
                        return;
                    }
                    if (videos.isEmpty()) {
                        message(context,context.getString(R.string.saved_to_playlists));
                        return;
                    }
                    notifications(activity);
                    PlaylistBatch.start(context,savedName,videos.values(),height);
                };
                if (replace != null) prompt.setNeutralButton(R.string.touch_copy_list,save);
                prompt.setPositiveButton(replace != null ? R.string.touch_update_list :
                        videos.isEmpty() ? R.string.pad_save : R.string.tablet_download_one,save).show();
            });
        }, "Playlist reader").start();
    }

    static boolean reuse(Context context,String name,String scope) {
        if (!DownloadStorage.file(context,name).isFile()) return false;
        DownloadLibraries.claim(context,name,scope,true);
        changed();
        return true;
    }

    static int queueRequested(Context c,Video video,int height,String playlist,long estimate){
        synchronized(jobs){
            String key=DownloadKey.forFormat(c,video.videoId,height);
            if(DownloadKey.exists(c,key))return 0;
            String state=pending(c).getString(key,"");
            if(!state.isEmpty() && !DownloadLibraries.visible(c,key+".mp4"))return 2;
            if(state.startsWith("Q"))return 0;
            if(state.startsWith("P")){
                Job paused=jobs.get(key+".mp4");
                if(paused!=null && paused.active)return 2;
                height=quality(c,key);
                estimate=prefs(c).getLong(key+".mp4.estimatedSize",estimate);
            }
            if(playlist!=null && !PlaylistSync.fits(c,playlist,key+".mp4",estimate))return 1;
            if(estimate>0)prefs(c).edit().putLong(key+".mp4.estimatedSize",estimate).apply();
            if(playlist!=null)prefs(c).edit().putString("repairList."+key,playlist).apply();
            enqueue(c,video,height,false);
            if(!pending(c).contains(key))prefs(c).edit().remove("repairList."+key).apply();
            return DownloadKey.exists(c,key) || pending(c).getString(key,"").startsWith("Q")?0:2;
        }
    }

    static void enqueue(Context activity, Video video, int height, boolean notify) {
        enqueue(activity,video,height,notify,false);
    }

    private static void enqueue(Context activity, Video video, int height, boolean notify,boolean restoring) {
        Context context = activity.getApplicationContext();

        if (PrivateSession.active() && !restoring) return;
        if (video == null || video.videoId == null || !video.videoId.matches("[a-zA-Z0-9_-]+")
                || video.isLive || video.isUpcoming) {
            message(context, context.getString(R.string.tablet_unavailable));
            return;
        }
        String id = DownloadKey.forFormat(context,video.videoId,height);
        String title = video.title != null ? video.title : video.getTitle();
        if (title == null || title.trim().isEmpty()) title = id;
        Job job = new Job(title);
        synchronized (jobs) {
            String scope = DownloadLibraries.current(context);
            String name = id+".mp4";
            boolean replacing=prefs(context).getInt(name+".replacement",Integer.MIN_VALUE)==height
                    && (pending(context).contains(id) || notify);
            if (!restoring && !replacing && DownloadStorage.file(context,name).isFile()) {
                boolean added = !DownloadLibraries.visible(context,name,scope) && reuse(context,name,scope);
                if (notify) message(context,context.getString(added ? R.string.pad_added_library : R.string.pad_already));
                return;
            }
            File dest = DownloadStorage.target(context,name,pending(context).contains(id));
            if (!restoring && pending(context).contains(id) && !DownloadLibraries.visible(context,id+".mp4")) {
                if (notify) message(context,context.getString(R.string.pad_wait_transfer));
                return;
            }
            if (dest == null || !DownloadStorage.writable(dest.getParentFile())) {
                if (notify) message(context,context.getString(R.string.pad_missing_volume));
                if (pending(context).contains(id)) {
                    job.active = false;
                    jobs.put(id+".mp4",job);
                    job.update("Storage unavailable");
                }
                return;
            }
            Job existing = jobs.get(dest.getName());
            if ((dest.exists() && !replacing) || (existing != null && existing.active)) {
                if (!notify) return;
                message(context, context.getString(dest.exists() ? R.string.pad_already : R.string.pad_active));
                return;
            }
            job.context = context;
            job.source = video;
            long estimate = TabletPolicy.estimateBytes(video.getDurationMs()/1000,height);
            android.content.SharedPreferences.Editor config = prefs(context).edit();
            if(!pending(context).contains(id))config.putString(name+".transferId",java.util.UUID.randomUUID().toString());
            if (!replacing) config.putInt(id + ".quality",height);
            if (!pending(context).contains(id)) DownloadLibraries.claim(context,dest.getName(),scope,false);
            DownloadStorage.pin(context,config,dest);
            if (estimate > 0) config.putLong(dest.getName()+".estimatedSize",estimate);
            if (!pending(context).contains(id) && prefs(context).contains("queueOrder"))
                config.putString("queueOrder",android.text.TextUtils.join(",",order(context)));
            config.apply();
            pending(context).edit().putString(id, "Q" + (title == null ? id : title)).apply();
            jobs.put(dest.getName(), job);
            PlaylistSync.resize(name,reservation(context,name));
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
        File dest = DownloadStorage.target(context,id + ".mp4",true);
        Job job;
        synchronized (jobs) {
            String value = pending(context).getString(id, "");
            if (!value.startsWith("Q")) return true;
            if (dest == null || !DownloadStorage.writable(dest.getParentFile())) {
                job = new Job(value.substring(1));
                job.active = false;
                jobs.put(id+".mp4",job);
                job.update("Storage unavailable");
                return false;
            }
            if (dest.isFile() && !prefs(context).contains(dest.getName()+".replacement")) return true;
            job = jobs.get(dest.getName());
            if (job == null || job.cancelled || job.paused) {
                job = new Job(value.substring(1));
                jobs.put(dest.getName(),job);
            }
            job.context = context;
            job.owner = smartOwner(context);
            job.smartId = prefs(context).contains("wifi."+id) ? id : null;
            job.waiting = blocked(context) || disconnected(context) || waitingForSmartNetwork(context,id);
            job.active = !job.waiting;
            if (job.waiting) {
                job.update("Waiting for network");
                return false;
            }
            job.worker = worker;
        }
        worker.progress(job.title,"Starting…");
        try {
            Video video = job.source != null ? job.source : Video.from(DownloadKey.source(id));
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
                MediaItemFormatInfo info = cached != null && video.videoId.equals(cached.getVideoId())
                        ? cached : com.liskovsoft.youtubeapi.service.YouTubeServiceManager.instance()
                        .getMediaItemService().getFormatInfo(video.videoId);
                job.check();
                if (info == null || !video.videoId.equals(info.getVideoId()) || info.isLive() || info.isUnplayable()) {
                    job.update("Unavailable");
                    message(context, context.getString(R.string.tablet_unavailable));
                    return;
                }
                boolean audioOnly = TabletPolicy.audioOnly(height);
                boolean ready = false;
                String audioLanguage = "";
                String preferredLanguage = com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData.instance(context).getAudioLanguage();
                MediaFormat audio = null, visual = null;
                if (info.getAdaptiveFormats() != null) for (MediaFormat f : info.getAdaptiveFormats()) {
                    if (usable(f,"audio/mp4") && (audio == null || TabletPolicy.preferAudio(height,
                            f.getLanguage(),audio.getLanguage(),preferredLanguage,bitrate(f),bitrate(audio)))) audio = f;
                    if (!audioOnly && usable(f, "video/mp4") && f.getMimeType().contains("avc1") && TabletPolicy.fitsQuality(f.getHeight(), height) && (visual == null || f.getHeight() > visual.getHeight())) visual = f;
                }
                if (audioOnly) {
                    if (audio == null) {
                        job.update("Unavailable");
                        message(context,context.getString(R.string.touch_audio_unavailable));
                        return;
                    }
                    long needed = length(audio);
                    if (needed > available) available = budget(context,job,limit,used(context),part.length(),needed);
                    if (needed > available) throw new LimitReached();
                    fetch(audio,part,job,0,100,available);
                    checkTracks(part,true);
                    audioLanguage = audio.getLanguage();
                    if (bitrate(audio) > 0) {
                        String rate = Math.round(bitrate(audio)/1000f)+" kbps";
                        audioLanguage = audioLanguage == null || audioLanguage.isEmpty() ? rate : audioLanguage+" · "+rate;
                    }
                    ready = true;
                } else if (info.containsUrlFormats() && info.getUrlFormats() != null) {
                    List<MediaFormat> direct = new ArrayList<>();
                    for (MediaFormat f : info.getUrlFormats()) {
                        if (usable(f, "video/mp4") && TabletPolicy.fitsQuality(f.getHeight(), height)) direct.add(f);
                    }
                    Collections.sort(direct, (a,b) -> Integer.compare(b.getHeight(), a.getHeight()));
                    for (MediaFormat format : direct) {
                        if (visual != null && audio != null && visual.getHeight() > format.getHeight()) break;
                        try {
                            long needed = length(format);
                            if (needed > available) available = budget(context,job,limit,used(context),part.length()+picture.length()+sound.length(),needed);
                            if (needed > available) throw new LimitReached();
                            fetch(format, part, job, 0, 100, available);
                            checkTracks(part,false);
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
                    if (videoBytes > 0 && audioBytes > 0 && videoBytes + audioBytes > available) {
                        available = budget(context,job,limit,used(context),part.length()+picture.length()+sound.length(),videoBytes+audioBytes);
                        if (videoBytes+audioBytes > available) throw new LimitReached();
                    }
                    fetch(visual, picture, job, 0, split, available);
                    audioLanguage = audio.getLanguage();
                    fetch(audio, sound, job, split, 100, available - picture.length());
                    job.update("Finalizing…");
                    combine(picture, sound, part, job);
                    checkTracks(part,false);
                }
                job.update("Finalizing…");
                job.check();
                OfflineMetadata meta = new OfflineMetadata();
                meta.collect(video, info);
                job.check();
                boolean replacing = dest.isFile();
                if (!replacing) meta.thumbnail(video, new File(dest + ".thumb"), part);
                job.check();
                if (!replacing) OfflineCaptions.remove(dest);
                String subtitleLanguage = replacing ? prefs(context).getString(dest.getName()+".subtitleLanguage","") : audioOnly ? "" : OfflineCaptions.save(info,dest,OfflineCaptions.languages(context));
                synchronized (jobs) {
                    job.check();
                    String list=prefs(context).getString("autoList."+id,null);
                    String manual=prefs(context).getString("repairList."+id,null);
                    if(manual!=null && !PlaylistSync.fits(context,manual,dest.getName(),part.length()))throw new LimitReached();
                    if(job.smartId!=null && list!=null && !PlaylistSync.fits(context,list,dest.getName(),part.length()))throw new LimitReached();
                    if (limit > 0 && used(context) - picture.length() - sound.length() > limit) throw new LimitReached();
                    if (replacing && (!prefs(context).contains(dest.getName()+".replacement")
                            || DownloadLibraries.otherCopies(context,dest.getName(),DownloadLibraries.current(context)))) throw new IOException();
                    if (!part.renameTo(dest)) throw new IOException();
                    if (job.smartId != null) {
                        ChannelDownloads.prefs(context).edit().putBoolean("synced."+DownloadLibraries.current(context)+"."+id,true).apply();
                        prefs(context).edit().remove("wifi."+id).remove("autoList."+id).apply();
                    }
                    PlaylistSync.resize(dest.getName(),dest.length());
                    PlaylistSync.completed(context,DownloadKey.source(id)+(audioOnly?"~a":"~v"));
                    context.getSharedPreferences("offline", 0).edit()
                            .remove("repairList."+id).remove(dest.getName()+".replacement").putInt(id+".quality",height)
                            .putString(dest.getName(), meta.data.optString("Title", title))
                            .putBoolean(dest.getName()+".audioOnly",audioOnly)
                            .putString(dest.getName()+".audioLanguage",audioLanguage == null ? "" : audioLanguage)
                            .putString(dest.getName()+".subtitleLanguage",subtitleLanguage == null ? "" : subtitleLanguage)
                            .putString(dest.getName() + ".info", meta.data.toString()).apply();
                    jobs.remove(dest.getName());
                    changed();
                }
                message(context, context.getString(R.string.pad_saved));
            } catch (MediaTransfer.MissingMedia missing) {
                job.update("Unavailable");
                message(context,context.getString(R.string.tablet_unavailable));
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
                    } else if (job.paused && !job.cancelled && (!dest.isFile() || prefs(context).contains(dest.getName()+".replacement"))) {
                        job.waiting = false;
                        job.update("Paused");
                    } else if (jobs.get(dest.getName()) == null || jobs.get(dest.getName()) == job) {
                        cleanParts(dest);
                        if (!dest.isFile()) {
                            new File(dest + ".thumb").delete();
                            OfflineCaptions.remove(dest);
                        }
                        if (jobs.get(dest.getName()) == job && !job.cancelled && !dest.isFile()) {
                            PlaylistSync.resize(dest.getName(),0);
                            String prefix = "Limit".equals(job.status) ? "L" : "Unavailable".equals(job.status) ? "U" : "F";
                            pending(context).edit().putString(id,prefix + job.title).apply();
                        } else if (jobs.get(dest.getName()) == job || dest.isFile()) {
                            pending(context).edit().remove(id).apply();
                        }
                        if (dest.isFile() && jobs.get(dest.getName())==job) {
                            jobs.remove(dest.getName());
                            prefs(context).edit().remove(dest.getName()+".replacement").apply();
                        }
                        if (job.cancelled && jobs.get(dest.getName()) == job) {
                            jobs.remove(dest.getName());
                            if (!dest.isFile()) prefs(context).edit().remove(dest.getName()+".volume").apply();
                        }
                    }
                    changed();
                }
            }
    }

    private static boolean usable(MediaFormat format, String type) {
        return format != null && format.getMimeType() != null && format.getMimeType().startsWith(type)
                && format.getUrl() != null && format.getUrl().startsWith("https://") && !format.isOtf();
    }

    private static int bitrate(MediaFormat format) {
        try { return Integer.parseInt(format.getBitrate()); }
        catch (NumberFormatException ignored) { return 0; }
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
            @Override public void throttle(int bytes) throws IOException {
                long delay = PACER.reserve(System.nanoTime(),bytes,bandwidth(job.context));
                if (delay <= 0) return;
                try {
                    java.util.concurrent.TimeUnit.NANOSECONDS.sleep(delay);
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                    throw new java.io.InterruptedIOException();
                }
                job.check();
            }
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
                        job.bytesPerSecond = Math.round((received-baseBytes)*1000d/(now-startTime));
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

    private static void checkTracks(File file,boolean audioOnly) throws IOException {
        MediaExtractor extractor = new MediaExtractor();
        try {
            extractor.setDataSource(file.getPath());
            boolean audio = false, video = false;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                String mime = extractor.getTrackFormat(i).getString("mime");
                audio |= mime.startsWith("audio/");
                video |= mime.startsWith("video/");
            }
            if (!audio || video == audioOnly) throw new IOException();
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
