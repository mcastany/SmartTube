package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.text.format.DateUtils;
import com.liskovsoft.mediaserviceinterfaces.data.SearchOptions;
import java.util.Map;
import java.util.HashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import android.support.v4.media.MediaBrowserCompat.MediaItem;
import android.support.v4.media.MediaDescriptionCompat;

import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.google.android.exoplayer2.source.MediaSource;
import com.google.android.exoplayer2.source.ProgressiveMediaSource;
import com.google.android.exoplayer2.upstream.DefaultDataSourceFactory;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.ExoMediaSourceFactory;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** A page is also a playback queue. Never interpret a controller's media ID as a file or URI. */
final class CarCatalog {
    static final String ROOT = "root", RESUME = "resume", SUBS = "subscriptions",
            LISTS = "lists", DOWNLOADS = "downloads";
    static final int LIMIT = 50;
    static final String PLAYED="download_played";
    private static final String MUSIC="download_music", FAVORITES="download_favorites";
    private static final String RECENT = "downloads_recent", ALPHA = "downloads_title", PARTIAL = "downloads_unfinished";

    static int matchRank(String title, String query) {
        String name = title == null ? "" : title.trim().toLowerCase(Locale.ROOT);
        String key = query.trim().toLowerCase(Locale.ROOT);
        return name.equals(key) ? 0 : name.startsWith(key) ? 1 : name.contains(key) ? 2 : 3;
    }

    Page restore(String owner,String id) {
        Page result = new Page();
        boolean online = online();
        for (Video video : CarSelections.lookup(context,owner,id,result)) {
            if (online || local(video) != null) result.add(video);
        }
        return result;
    }
    private final Context context;

    CarCatalog(Context context) {
        this.context = context;
    }

    String scope() {
        if (PrivateSession.active() || GeneralData.instance(context).isChildModeEnabled()
                || !AccountsData.instance(context).isPasswordAccepted()) return null;
        return LocalHistory.owner(context) + "/" + DownloadLibraries.current(context)
                + "/" + offline() + "/" + LocalHistory.allowed(context);
    }

    private boolean offline(){
        return OfflineVideos.localOnly(context) || context.getSharedPreferences("tablet_ui",0).getBoolean("carOffline",false);
    }
    boolean online() {
        return !offline() && !OfflineVideos.disconnected(context);
    }

    // AndroidX media 1.2 predates the named MediaConstants for these host hints.
    static final String STYLE = "android.media.browse.CONTENT_STYLE_PLAYABLE_HINT";
    static final String SEARCH = "android.media.browse.SEARCH_SUPPORTED";
    static final String LISTEN = "listen";
    static final int GRID = 2, ROW = 1;

    private boolean weakConnection() {
        if (!online()) return true;
        if (Build.VERSION.SDK_INT < 23) return false;
        ConnectivityManager manager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (manager == null) return false;
        NetworkCapabilities caps = manager.getNetworkCapabilities(manager.getActiveNetwork());
        return caps == null || preferDownloads(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
                caps.getLinkDownstreamBandwidthKbps());
    }

    static boolean preferDownloads(boolean validated, int downstreamKbps) {
        // Zero means the host doesn't know the speed.
        return !validated || (downstreamKbps > 0 && downstreamKbps < 512);
    }

    static final class Page {
        final List<MediaItem> items = new ArrayList<>();
        final List<Video> tracks = new ArrayList<>();
        final List<Page> folders = new ArrayList<>();
        final String key = UUID.randomUUID().toString();
        private final Set<String> seen = new HashSet<>();
        final Set<String> hidden = new HashSet<>();
        boolean ranked, ordered, resumeOrder, shuffled;
        Map<String,Integer> originalOrder;

        int playable(int start,int step,Set<String> broken){
            for(int i=start;i>=0 && i<tracks.size();i+=step)
                if(!broken.contains(tracks.get(i).videoId))return i;
            return -1;
        }

        Page playableOrder(int current,boolean shuffle,Set<String> broken){
            Page copy=reorderAfter(current,shuffle);
            java.util.Iterator<Video> upcoming=copy.tracks.listIterator(current+1);
            while(upcoming.hasNext())if(broken.contains(upcoming.next().videoId))upcoming.remove();
            return copy;
        }

        Page continuation() {
            for (Page child:folders) if (child!=null && child.key.equals(more)) return child;
            return null;
        }

        // The continuation holds the entire unrendered tail. Shuffle a private copy once,
        // preserving the played prefix and the catalog order seen by other controllers.
        Page reorderAfter(int current,boolean shuffle) {
            return shuffleAfter(current,shuffle ? new java.util.Random() : null);
        }

        Page shuffleAfter(int current,java.util.Random random) {
            Page copy=new Page();
            copy.ordered=true;
            copy.shuffled=true;
            copy.tracks.addAll(tracks);
            Page tail=continuation();
            if (tail!=null) copy.tracks.addAll(tail.tracks);
            copy.originalOrder=originalOrder;
            if (copy.originalOrder==null) {
                copy.originalOrder=new HashMap<>();
                for (int i=0;i<copy.tracks.size();i++) copy.originalOrder.put(copy.tracks.get(i).videoId,i);
            }
            List<Video> upcoming=copy.tracks.subList(current+1,copy.tracks.size());
            if (random!=null) Collections.shuffle(upcoming,random);
            else {
                copy.shuffled=false;
                Collections.sort(upcoming,(x,y)->Integer.compare(copy.originalOrder.get(x.videoId),copy.originalOrder.get(y.videoId)));
            }
            return copy;
        }
        String more;
        // Preserve the issuing queue when restoring a cached selection with unavailable tracks.
        String selectionKey;
        void trimFolders() {
            if (items.size() <= LIMIT) return;
            Page next = new Page();
            next.items.addAll(items.subList(LIMIT,items.size()));
            next.folders.addAll(folders.subList(LIMIT,folders.size()));
            items.subList(LIMIT,items.size()).clear();
            folders.subList(LIMIT,folders.size()).clear();
            more = next.key;
            folders.add(next);
        }
        private com.liskovsoft.mediaserviceinterfaces.data.MediaItem remote;

        void folder(String id, String title, Page page) {
            folders.add(page);
            Bundle hints = new Bundle();
            hints.putInt(STYLE, RESUME.equals(id) || LISTEN.equals(id) ? GRID : ROW);
            Uri iconUri = Uri.parse("content://" + com.liskovsoft.smartyoutubetv2.tv.BuildConfig.APPLICATION_ID
                    + ".car.art/icon/" + (page == null ? id : LISTS));
            items.add(new MediaItem(new MediaDescriptionCompat.Builder().setMediaId(id).setExtras(hints).setIconUri(iconUri)
                    .setTitle(title).build(), MediaItem.FLAG_BROWSABLE));
        }

        void add(Video video) {
            if (video == null || video.videoId == null || !video.videoId.matches("[a-zA-Z0-9_-]+")
                    || video.isUpcoming || video.isLive || hidden.contains(video.videoId) || !seen.add(video.videoId)) return;
            tracks.add(video);
        }

        void add(MediaGroup group) {
            if (group == null || group.getMediaItems() == null) return;
            for (com.liskovsoft.mediaserviceinterfaces.data.MediaItem item : group.getMediaItems()) {
                if (item != null && item.getVideoId() != null) add(Video.from(item));
            }
        }
    }

    Map<String, VideoStateService.State> snapshot() {
        Map<String, VideoStateService.State> states = new HashMap<>();
        if (LocalHistory.allowed(context)) {
            for (VideoStateService.State state : VideoStateService.instance(context).getStates())
                if (state.video != null) states.put(state.video.videoId, state);
        }
        return states;
    }

    static long parseDuration(String text) {
        long seconds = 0;
        try {
            if (text == null || !text.matches("[0-9]{1,6}(:[0-5][0-9]){1,2}")) return 0;
            for (String part : text.split(":")) seconds = seconds * 60 + Integer.parseInt(part);
            return seconds * 1000;
        } catch (NumberFormatException invalid) {
            return 0;
        }
    }

    static boolean preferFile(long savedAt, long fileAt, long completedAt) {
        return Math.max(fileAt,completedAt) >= savedAt;
    }

    Page describe(Page page, String parent, String owner, Map<String, VideoStateService.State> states) {
        if (RESUME.equals(parent) || page.resumeOrder) {
            Map<String,Long> played = new HashMap<>();
            android.content.SharedPreferences prefs = DownloadLibraries.state(context,DownloadLibraries.current(context));
            for (Iterator<Video> it = page.tracks.iterator(); it.hasNext();) {
                String id = it.next().videoId;
                String name = DownloadKey.preferred(context,id,true);
                if (name == null) name = id+".mp4";
                VideoStateService.State state = states.get(id);
                long saved = state == null ? 0 : state.timestamp;
                long completed = prefs.getLong(name+".completed",0);
                long at = prefs.getLong(name+".playedAt",0);
                played.put(id,Math.max(saved,at));
                if (state != null && state.video.isShorts) it.remove();
                else if (preferFile(saved,at,completed) && local(id) != null && (completed > 0 || at > 0)) {
                    if (completed > 0 || prefs.getInt(name+".position",0) <= 0) it.remove();
                }
                else if (state != null && !TabletPolicy.unfinished(state.positionMs,state.durationMs)) it.remove();
            }
            Collections.sort(page.tracks,(a,b) -> Long.compare(played.get(b.videoId),played.get(a.videoId)));
        }
        if (page.tracks.isEmpty()) {
            if (page.items.size() <= LIMIT) return page;
            Page slice = new Page();
            slice.items.addAll(page.items);
            slice.folders.addAll(page.folders);
            slice.trimFolders();
            return slice;
        }
        Page result = new Page();
        result.shuffled=page.shuffled;
        result.originalOrder=page.originalOrder;
        List<Video> tracks = new ArrayList<>(page.tracks);
        if (!page.ranked && !page.ordered && weakConnection() && !DOWNLOADS.equals(parent) && !RESUME.equals(parent)) {
            Set<String> localIds = new HashSet<>();
            for (Video video : tracks) if (local(video) != null) localIds.add(video.videoId);
            Collections.sort(tracks, (a, b) -> Boolean.compare(localIds.contains(b.videoId), localIds.contains(a.videoId)));
        }
        if (tracks.size() > LIMIT) {
            Page next = new Page();
            next.ordered = true;
            next.shuffled=page.shuffled;
            next.originalOrder=page.originalOrder;
            next.tracks.addAll(tracks.subList(LIMIT,tracks.size()));
            result.folders.add(next);
            result.more = next.key;
            tracks = tracks.subList(0,LIMIT);
        }
        result.selectionKey = page.selectionKey != null ? page.selectionKey : CarSelections.queueKey(owner,tracks);
        String library = DownloadLibraries.current(context);
        boolean history = LocalHistory.allowed(context);
        for (Video video : tracks) {
            String id = video.videoId;
            File file = local(video);
            VideoStateService.State state = states.get(id);
            long duration = state != null && state.durationMs > 0 ? state.durationMs : video.getDurationMs();
            long position = state == null ? 0 : state.positionMs;
            Bundle extras = new Bundle();
            if (file != null) {
                extras.putLong("android.media.extra.DOWNLOAD_STATUS", 2L);
                if (duration <= 0) duration = parseDuration(new OfflineMetadata(context, file.getName()).data.optString("Duration"));
                if (history) {
                    android.content.SharedPreferences prefs = DownloadLibraries.state(context, library);
                    String name = file.getName();
                    long completed = prefs.getLong(name + ".completed", 0);
                    if (state == null || preferFile(state.timestamp,prefs.getLong(name+".playedAt",0),completed))
                        position = completed > 0 ? duration : prefs.getInt(name + ".position", (int) position);
                }
            }
            String author = video.getAuthor();
            String subtitle = author == null ? "" : author;
            if (duration > 0) {
                double fraction = Math.max(0, Math.min(1, (double) position / duration));
                if (history) {
                    extras.putInt("android.media.extra.PLAYBACK_STATUS", fraction >= .95 ? 2 : fraction > 0 ? 1 : 0);
                    extras.putDouble("androidx.media.MediaItem.Extras.COMPLETION_PERCENTAGE", fraction);
                }
                String time = fraction > 0 && fraction < .95
                        ? context.getString(R.string.car_remaining, DateUtils.formatElapsedTime((duration - position) / 1000))
                        : DateUtils.formatElapsedTime(duration / 1000);
                subtitle = RESUME.equals(parent) || subtitle.isEmpty() ? time : subtitle + " · " + time;
            }
            extras.putInt("android.media.browse.CONTENT_STYLE_SINGLE_ITEM_HINT",
                    RESUME.equals(parent) || LISTEN.equals(parent) ? GRID : ROW);
            result.items.add(new MediaItem(new MediaDescriptionCompat.Builder()
                    .setMediaId(CarSelections.key(result.selectionKey,id))
                    .setIconUri(CarArtwork.register(context, owner, file, video.getCardImageUrl(), id))
                    .setTitle(video.getTitle() == null ? id : video.getTitle())
                    .setSubtitle(subtitle).setExtras(extras).build(), MediaItem.FLAG_PLAYABLE));
            result.tracks.add(video);
        }
        if (owner.equals(scope())) CarSelections.remember(context,owner,result);
        return result;
    }

    // Snapshot the shared resume list on the player's thread.
    Page resume() {
        Page page = new Page();
        if (!LocalHistory.allowed(context)) return page;
        AppPrefs prefs = AppPrefs.instance(context);
        String hidden = prefs.getData(prefs.tabletAccountKey("hidden_resume_ids"));
        Set<String> excluded = new HashSet<>();
        if (hidden != null) excluded.addAll(Arrays.asList(hidden.split(",")));
        page.hidden.addAll(excluded);
        List<VideoStateService.State> states = VideoStateService.instance(context).getStates();
        for (int i = states.size() - 1; i >= 0; i--) {
            VideoStateService.State state = states.get(i);
            Video video = state.video;
            if (video != null && !video.isShorts && !excluded.contains(video.videoId)
                    && TabletPolicy.unfinished(state.positionMs, state.durationMs)) page.add(video);
        }
        return page;
    }

    private File local(Video track) {
        if (track.offlineAudio==null) return local(track.videoId);
        String name=OfflineVideos.playlistFile(context,track);
        return name==null ? null : DownloadStorage.file(context,name);
    }

    private File local(String id) {
        String name = DownloadKey.preferred(context,id,true);
        if (name == null) return null;
        File file = DownloadStorage.file(context, name);
        return DownloadLibraries.visible(context, name) && file.isFile() ? file : null;
    }

    private void downloads(Page page, String query, boolean unfinishedOnly) {
        downloads(page,query,unfinishedOnly,null);
    }

    private void downloads(Page page,String query,boolean unfinishedOnly,String section) {
        String library = DownloadLibraries.current(context);
        List<File> files = new ArrayList<>();
        for (File root : DownloadStorage.roots(context)) {
            File[] found = root.listFiles((dir, name) -> name.endsWith(".mp4"));
            if (found != null) Collections.addAll(files, found);
        }
        Collections.sort(files, (a, b) -> a.lastModified() == b.lastModified() ? a.getName().compareTo(b.getName()) : Long.compare(b.lastModified(), a.lastModified()));
        if(PLAYED.equals(section)){
            if(!LocalHistory.allowed(context))return;
            Map<String,Long> played=new HashMap<>();
            for(File f:files)played.put(f.getName(),AudioLibrary.score(context,f.getName(),true));
            Collections.sort(files,(x,y)->Long.compare(played.get(y.getName()),played.get(x.getName())));
        }
        for (File file : files) {
            String name = file.getName();
            if(PLAYED.equals(section) && AudioLibrary.score(context,name,true)==0)continue;
            if (!file.isFile() || !DownloadLibraries.visible(context, name, library)) continue;
            if (unfinishedOnly && DownloadLibraries.state(context, library).getInt(name + ".position", 0) <= 0) continue;
            MusicTags tags = context.getSharedPreferences("offline",0).getBoolean(name+".audioOnly",false)
                    ? AudioLibrary.tags(context,name) : null;
            String title = tags == null ? context.getSharedPreferences("offline", 0).getString(name,name) : tags.title;
            if ((MUSIC.equals(section) || FAVORITES.equals(section)) && tags==null) continue;
            if (FAVORITES.equals(section) && !AudioLibrary.favorite(context,name)) continue;
            if (query != null && !(title+" "+(tags==null ? "" : tags.artist+" "+tags.album)).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT))) continue;
            Video video = Video.from(DownloadKey.source(name));
            video.title = title;
            video.author = tags == null ? new OfflineMetadata(context,name).data.optString("Channel",null) : tags.artist;
            page.add(video);
        }
    }

    private void localLists(Page page) {
        AppPrefs prefs = AppPrefs.instance(context);
        String json = prefs.getData(prefs.tabletAccountKey("tablet_local_playlists"));
        if (json == null) return;
        boolean network = online();
        try {
            JSONObject lists = new JSONObject(json);
            Iterator<String> names = lists.keys();
            while (names.hasNext()) {
                String name = names.next();
                JSONArray entries = lists.optJSONArray(name);
                if (entries == null) continue;
                Page list = new Page();
                for (int i = 0; i < entries.length(); i++) {
                    Video video = Video.fromString(entries.optString(i));
                    if (video != null && video.videoId != null && video.videoId.matches("[a-zA-Z0-9_-]+")
                            && (network || local(video) != null)) list.add(video);
                }
                if (!list.tracks.isEmpty()) page.folder(list.key, name, list);
            }
        } catch (JSONException ignored) {
            // A malformed saved list should not hide account playlists.
        }
    }

    private static final Pattern LATEST = Pattern.compile(
            "^(?:(?:play )?(?:the )?(?:latest|newest|most recent) (?:episode|video) (?:from|of|by)|"
            + "(?:reproduc[ií] |pon )?(?:el )?[uú]ltimo (?:episodio|v[ií]deo) de) (.+)$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    static String latestChannel(String query) {
        Matcher latest = LATEST.matcher(query.trim());
        return latest.matches() ? latest.group(1).trim() : null;
    }

    private static final Pattern VISUAL = Pattern.compile("gameplay|walkthrough|tutorial|unboxing|shorts|trailer");
    private static final Pattern AUDIO = Pattern.compile("podcast|interview|entrevista|audiobook|audiolibro|music|música|radio|lecture|charla|concierto|mix |episode|episodio");

    private static int listeningScore(Video video) {
        return listeningScore(video.category + " " + video.title + " " + video.author, video.isShorts, video.getDurationMs());
    }

    static int listeningScore(String text, boolean shorts, long durationMs) {
        text = text.toLowerCase(Locale.ROOT);
        if (shorts || VISUAL.matcher(text).find()) return -1;
        if (AUDIO.matcher(text).find()) return 2;
        return durationMs >= 1200000 ? 1 : 0;
    }

    private void suggestions(Page page) {
        Page candidates = new Page();
        Page saved = new Page();
        downloads(saved, null, false);
        if (online() && !(weakConnection() && !saved.tracks.isEmpty())) {
            ContentService service = YouTubeServiceManager.instance().getContentService();
            try { candidates.add(service.getRecommended()); } catch (RuntimeException ignored) {}
            int audioCount = 0;
            for (Video video : candidates.tracks) if (listeningScore(video) > 0) audioCount++;
            if (audioCount < 8) {
                try {
                    List<MediaGroup> matches = service.getSearch(context.getString(R.string.car_topics));
                    if (matches != null) for (MediaGroup group : matches) candidates.add(group);
                } catch (RuntimeException unavailable) {
                    // Local episodes remain available when the network fails.
                }
            }
        }
        candidates.tracks.addAll(saved.tracks);
        Collections.sort(candidates.tracks, (a, b) -> Integer.compare(listeningScore(b), listeningScore(a)));
        for (Video video : candidates.tracks) if (listeningScore(video) > 0) page.add(video);
    }

    Page load(String parent, Page folder, String query, Page resume) {
        Page page = new Page();
        if (ROOT.equals(parent)) {
            boolean connected = online();
            if (!connected) page.folder(DOWNLOADS, context.getString(R.string.car_downloads), null);
            if (LocalHistory.allowed(context)) page.folder(RESUME, context.getString(R.string.car_resume), null);
            if (connected) page.folder(SUBS, context.getString(R.string.car_subscriptions), null);
            page.folder(LISTS, context.getString(R.string.car_lists), null);
            if (connected) page.folder(DOWNLOADS, context.getString(R.string.car_downloads), null);
        } else if (resume != null) {
            page.resumeOrder = true;
            page.hidden.addAll(resume.hidden);
            page.ordered = true;
            boolean network = online();
            for (Video video : resume.tracks) if (network || local(video) != null) page.add(video);
            if (LocalHistory.allowed(context)) downloads(page, null, true);
            if (query != null && page.tracks.isEmpty()) downloads(page, null, false);
            if (query != null && page.tracks.isEmpty() && network) suggestions(page);
        } else if (LISTEN.equals(parent)) {
            suggestions(page);
        } else if (PLAYED.equals(parent) || MUSIC.equals(parent) || FAVORITES.equals(parent) || DOWNLOADS.equals(parent) || RECENT.equals(parent) || ALPHA.equals(parent) || PARTIAL.equals(parent)) {
            boolean unfinished = PARTIAL.equals(parent);
            if (unfinished && !LocalHistory.allowed(context)) return page;
            downloads(page, null, unfinished,parent);
            page.ordered = true;
            if (DOWNLOADS.equals(parent) && !page.tracks.isEmpty()) {
                Page sections = new Page();
                if(LocalHistory.allowed(context))sections.folder(PLAYED,context.getString(R.string.music_recent),null);
                sections.folder(MUSIC,context.getString(R.string.audio_tab),null);
                sections.folder(FAVORITES,context.getString(R.string.music_favorites),null);
                sections.folder(LISTS,context.getString(R.string.car_lists),null);

                if (LocalHistory.allowed(context)) sections.folder(PARTIAL,context.getString(R.string.car_unfinished),null);
                sections.folder(RECENT,context.getString(R.string.car_recent),null);
                sections.folder(ALPHA,context.getString(R.string.car_alphabetical),null);
                return sections;
            }
            if (ALPHA.equals(parent)) {
                java.text.Collator order = java.text.Collator.getInstance();
                Collections.sort(page.tracks,(a,b) -> order.compare(String.valueOf(a.getTitle()),String.valueOf(b.getTitle())));
            }
            page.resumeOrder = unfinished;
        } else {
            if (query != null) {
                downloads(page, query, false);
                page.ranked = true;
                if (!online()) {
                    Collections.sort(page.tracks, (a,b) -> Integer.compare(matchRank(a.getTitle(),query),matchRank(b.getTitle(),query)));
                    return page;
                }
            }
            if (LISTS.equals(parent)) {
                if (online()) page.folder(LISTEN, context.getString(R.string.car_listen), null);
                localLists(page);
            }
            if (!online()) return page;
            ContentService service = YouTubeServiceManager.instance().getContentService();
            try {
                if (query != null) {
                    String channel = latestChannel(query);
                    if (channel != null) {
                        List<MediaGroup> groups = service.getSearch(channel, SearchOptions.SORT_BY_UPLOAD_DATE | SearchOptions.TYPE_VIDEO);
                        if (groups != null) for (MediaGroup group : groups) page.add(group);
                        String needle = channel.toLowerCase(Locale.ROOT);
                        // A date-sorted search can include recent mentions by unrelated channels.
                        for (Iterator<Video> it = page.tracks.iterator(); it.hasNext();) {
                            Video video = it.next();
                            String author = String.valueOf(video.getAuthor()).toLowerCase(Locale.ROOT);
                            if (!author.contains(needle) && !String.valueOf(video.title).toLowerCase(Locale.ROOT).contains(needle))
                                it.remove();
                        }
                        Collections.sort(page.tracks, (a, b) -> Boolean.compare(
                                String.valueOf(b.getAuthor()).toLowerCase(Locale.ROOT).contains(needle),
                                String.valueOf(a.getAuthor()).toLowerCase(Locale.ROOT).contains(needle)));
                    } else {
                        List<MediaGroup> groups = service.getSearch(query);
                        if (groups != null) for (MediaGroup group : groups) page.add(group);
                    }
                } else if (SUBS.equals(parent)) {
                    page.add(service.getSubscriptions());
                } else if (LISTS.equals(parent)) {
                    for (com.liskovsoft.mediaserviceinterfaces.data.MediaItem item : SavedPlaylists.load(service)) {
                        Page child = new Page();
                        child.remote = item;
                        page.folder(child.key,item.getTitle(),child);
                    }
                } else if (folder != null && folder.remote != null) {
                    MediaGroup group = SavedPlaylists.videos(service,folder.remote);
                    Set<String> visited = new HashSet<>();
                    while (group != null) {
                        page.add(group);
                        String next = group.getNextPageKey();
                        if (next == null || next.isEmpty() || !visited.add(next) || Thread.currentThread().isInterrupted()) break;
                        group = service.continueGroup(group);
                    }
                }
            } catch (RuntimeException error) {
                if (page.items.isEmpty() && page.tracks.isEmpty()) throw error;
            }
        }
        if (query != null && !query.isEmpty() && latestChannel(query) == null)
            Collections.sort(page.tracks, (a,b) -> Integer.compare(matchRank(a.getTitle(),query),matchRank(b.getTitle(),query)));
        return page;
    }

    static final class Source {
        final MediaSource media;
        final boolean downloaded;
        final String filename;
        Source(MediaSource media, String filename) {
            this.media = media;
            this.filename = filename;
            this.downloaded = filename != null;
        }
    }

    Source resolve(Video video) {
        File file = local(video);
        if (file != null) return new Source(new ProgressiveMediaSource.Factory(
                new DefaultDataSourceFactory(context, "SmartTube")).createMediaSource(Uri.fromFile(file)), file.getName());
        if (!online()) return null;
        MediaItemFormatInfo info = YouTubeServiceManager.instance().getMediaItemService().getFormatInfo(video.videoId);
        if (info == null || !video.videoId.equals(info.getVideoId())) return null;
        ExoMediaSourceFactory factory = new ExoMediaSourceFactory(context);
        if (info.containsDashFormats()) return new Source(factory.fromDashFormatInfo(info), null);
        if (info.containsSabrFormats()) return new Source(factory.fromSabrFormatInfo(info), null);
        return null;
    }
}
