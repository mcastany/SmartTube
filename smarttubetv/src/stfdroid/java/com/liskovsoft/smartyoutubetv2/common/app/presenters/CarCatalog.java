package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import android.net.Uri;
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
    private static final int LIMIT = 50;
    private final Context context;

    CarCatalog(Context context) {
        this.context = context;
    }

    String scope() {
        if (PrivateSession.active() || GeneralData.instance(context).isChildModeEnabled()
                || !AccountsData.instance(context).isPasswordAccepted()) return null;
        return LocalHistory.owner(context) + "/" + DownloadLibraries.current(context)
                + "/" + OfflineVideos.localOnly(context) + "/" + LocalHistory.allowed(context);
    }

    boolean online() {
        return !OfflineVideos.localOnly(context) && !OfflineVideos.disconnected(context);
    }

    static final class Page {
        final List<MediaItem> items = new ArrayList<>();
        final List<Video> tracks = new ArrayList<>();
        final List<Page> folders = new ArrayList<>();
        final String key = UUID.randomUUID().toString();
        private final Set<String> seen = new HashSet<>();
        private com.liskovsoft.mediaserviceinterfaces.data.MediaItem remote;

        void folder(String id, String title, Page page) {
            folders.add(page);
            items.add(new MediaItem(new MediaDescriptionCompat.Builder().setMediaId(id)
                    .setTitle(title).build(), MediaItem.FLAG_BROWSABLE));
        }

        void add(Video video) {
            if (video == null || video.videoId == null || !video.videoId.matches("[a-zA-Z0-9_-]+")
                    || video.isUpcoming || video.isLive || tracks.size() >= LIMIT || !seen.add(video.videoId)) return;
            items.add(new MediaItem(new MediaDescriptionCompat.Builder().setMediaId(key + "/" + tracks.size())
                    .setTitle(video.getTitle() == null ? video.videoId : video.getTitle())
                    .setSubtitle(video.getAuthor()).build(), MediaItem.FLAG_PLAYABLE));
            tracks.add(video);
        }

        void add(MediaGroup group) {
            if (group == null || group.getMediaItems() == null) return;
            for (com.liskovsoft.mediaserviceinterfaces.data.MediaItem item : group.getMediaItems()) {
                if (item != null && item.getVideoId() != null) add(Video.from(item));
            }
        }
    }

    // Snapshot the shared resume list on the player's thread.
    Page resume() {
        Page page = new Page();
        if (!LocalHistory.allowed(context)) return page;
        AppPrefs prefs = AppPrefs.instance(context);
        String hidden = prefs.getData(prefs.tabletAccountKey("hidden_resume_ids"));
        Set<String> excluded = new HashSet<>();
        if (hidden != null) excluded.addAll(Arrays.asList(hidden.split(",")));
        List<VideoStateService.State> states = VideoStateService.instance(context).getStates();
        for (int i = states.size() - 1; i >= 0; i--) {
            VideoStateService.State state = states.get(i);
            Video video = state.video;
            if (video != null && !video.isShorts && !excluded.contains(video.videoId)
                    && TabletPolicy.unfinished(state.positionMs, state.durationMs)) page.add(video);
        }
        return page;
    }

    private File local(String id) {
        String name = id + ".mp4";
        File file = DownloadStorage.file(context, name);
        return DownloadLibraries.visible(context, name) && file.isFile() ? file : null;
    }

    private void downloads(Page page, String query, boolean unfinishedOnly) {
        String library = DownloadLibraries.current(context);
        List<File> files = new ArrayList<>();
        for (File root : DownloadStorage.roots(context)) {
            File[] found = root.listFiles((dir, name) -> name.endsWith(".mp4"));
            if (found != null) Collections.addAll(files, found);
        }
        Collections.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (File file : files) {
            String name = file.getName();
            if (!file.isFile() || !DownloadLibraries.visible(context, name, library)) continue;
            if (unfinishedOnly && DownloadLibraries.state(context, library).getInt(name + ".position", 0) <= 0) continue;
            String title = context.getSharedPreferences("offline", 0).getString(name, name);
            if (query != null && !title.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT))) continue;
            Video video = Video.from(name.substring(0, name.length() - 4));
            video.title = title;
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
            while (names.hasNext() && page.items.size() < LIMIT) {
                String name = names.next();
                JSONArray entries = lists.optJSONArray(name);
                if (entries == null) continue;
                Page list = new Page();
                for (int i = 0; i < entries.length(); i++) {
                    Video video = Video.fromString(entries.optString(i));
                    if (video != null && video.videoId != null && video.videoId.matches("[a-zA-Z0-9_-]+")
                            && (network || local(video.videoId) != null)) list.add(video);
                }
                if (!list.items.isEmpty()) page.folder(list.key, name, list);
            }
        } catch (JSONException ignored) {
            // A malformed saved list should not hide account playlists.
        }
    }

    Page load(String parent, Page folder, String query, Page resume) {
        Page page = new Page();
        if (ROOT.equals(parent)) {
            if (LocalHistory.allowed(context)) page.folder(RESUME, context.getString(R.string.car_resume), null);
            if (!OfflineVideos.localOnly(context)) page.folder(SUBS, context.getString(R.string.car_subscriptions), null);
            page.folder(LISTS, context.getString(R.string.car_lists), null);
            page.folder(DOWNLOADS, context.getString(R.string.car_downloads), null);
        } else if (resume != null) {
            boolean network = online();
            for (Video video : resume.tracks) if (network || local(video.videoId) != null) page.add(video);
            if (LocalHistory.allowed(context)) downloads(page, null, true);
            if (query != null && page.items.isEmpty()) downloads(page, null, false);
        } else if (DOWNLOADS.equals(parent)) {
            downloads(page, null, false);
        } else {
            if (query != null) {
                downloads(page, query, false);
                if (!page.items.isEmpty()) return page;
            }
            if (LISTS.equals(parent)) localLists(page);
            if (!online()) return page;
            ContentService service = YouTubeServiceManager.instance().getContentService();
            try {
                if (query != null) {
                    List<MediaGroup> groups = service.getSearch(query);
                    if (groups != null) for (MediaGroup group : groups) page.add(group);
                } else if (SUBS.equals(parent)) {
                    page.add(service.getSubscriptions());
                } else if (LISTS.equals(parent)) {
                    MediaGroup lists = service.getPlaylistsObserve().blockingFirst();
                    if (lists != null && lists.getMediaItems() != null) {
                        for (com.liskovsoft.mediaserviceinterfaces.data.MediaItem item : lists.getMediaItems()) {
                            if (page.items.size() >= LIMIT) break;
                            Page child = new Page();
                            child.remote = item;
                            page.folder(child.key, item.getTitle(), child);
                        }
                    }
                } else if (folder != null && folder.remote != null) {
                    page.add(service.getGroup(folder.remote));
                }
            } catch (RuntimeException error) {
                if (page.items.isEmpty()) throw error;
            }
        }
        return page;
    }

    static final class Source {
        final MediaSource media;
        final boolean downloaded;
        Source(MediaSource media, boolean downloaded) {
            this.media = media;
            this.downloaded = downloaded;
        }
    }

    Source resolve(Video video) {
        File file = local(video.videoId);
        if (file != null) return new Source(new ProgressiveMediaSource.Factory(
                new DefaultDataSourceFactory(context, "SmartTube")).createMediaSource(Uri.fromFile(file)), true);
        if (!online()) return null;
        MediaItemFormatInfo info = YouTubeServiceManager.instance().getMediaItemService().getFormatInfo(video.videoId);
        if (info == null || !video.videoId.equals(info.getVideoId())) return null;
        ExoMediaSourceFactory factory = new ExoMediaSourceFactory(context);
        if (info.containsDashFormats()) return new Source(factory.fromDashFormatInfo(info), false);
        if (info.containsSabrFormats()) return new Source(factory.fromSabrFormatInfo(info), false);
        return null;
    }
}
