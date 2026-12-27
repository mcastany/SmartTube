package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.youtubeapi.common.models.impl.mediagroup.BaseMediaGroup;
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaGroup;
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem;
import io.reactivex.Observable;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Read the signed-in library, including saved lists that cannot be edited by this account. */
public final class SavedPlaylists {
    private SavedPlaylists() {}

    private static boolean present(String text) { return text != null && !text.isEmpty(); }

    static String id(MediaItem item) {
        String id = item.getPlaylistId();
        String channel = item.getChannelId();
        if (!present(id) && present(channel) && channel.startsWith("VL")) id = channel.substring(2);
        if (present(id) && id.startsWith("VL") && id.length() > 2) return id.substring(2);
        return present(id) ? id : null;
    }

    private static String key(MediaItem item) {
        String list = id(item);
        if (list != null) return "list:"+list;
        if (present(item.getReloadPageKey())) return "reload:"+item.getReloadPageKey();
        if (present(item.getChannelId())) return "browse:"+item.getChannelId()+":"+item.getParams();
        return null;
    }

    static void collect(ContentService service,MediaGroup page,boolean library,Map<String,MediaItem> result) {
        Set<String> seen = new HashSet<>();
        while (page != null && !Thread.currentThread().isInterrupted()) {
            boolean found = false;
            if (page.getMediaItems() != null) for (MediaItem item : page.getMediaItems()) {
                if (item == null || !present(item.getTitle())) continue;
                if (library && item.getType() != MediaItem.TYPE_PLAYLIST &&
                        (present(item.getVideoId()) || id(item) == null && !present(item.getReloadPageKey()))) continue;
                String key = key(item);
                if (key == null) continue;
                found = true;
                if (!result.containsKey(key)) result.put(key,item);
            }
            String cursor = page.getNextPageKey();
            if ((library && !found) || !present(cursor) || !seen.add(cursor)) break;
            page = service.continueGroup(page);
        }
    }

    // Worker thread only. Keep successful sources when another shelf is unavailable.
    public static List<MediaItem> load(ContentService service) {
        Map<String,MediaItem> result = new LinkedHashMap<>();
        RuntimeException failure = null;
        MediaGroup primary = null;
        try {
            primary = service.getPlaylistsObserve().timeout(20,TimeUnit.SECONDS).blockingFirst();
            collect(service,primary,false,result);
        } catch (RuntimeException error) { failure = error; }
        // The cached TV wrapper merges local entries and drops the original continuation token.
        boolean raw = result.isEmpty() || primary instanceof YouTubeMediaGroup || failure != null;
        for (String endpoint : raw ? new String[]{"FEplaylist_aggregation","FElibrary","FEmy_youtube"} : new String[]{"FElibrary"}) {
            if (Thread.currentThread().isInterrupted() || ("FEmy_youtube".equals(endpoint) && !result.isEmpty())) break;
            try {
                for (List<MediaGroup> rows : service.getChannelObserve(endpoint)
                        .timeout(12,TimeUnit.SECONDS).blockingIterable()) {
                    for (MediaGroup row : rows) collect(service,row,!"FEplaylist_aggregation".equals(endpoint),result);
                }
            } catch (RuntimeException error) { if (failure == null) failure = error; }
        }
        if (result.isEmpty() && failure != null && primary == null) throw failure;
        return new ArrayList<>(result.values());
    }

    /** A playlist may carry a playable preview ID. A library tap must open the list. */
    static final class Card extends YouTubeMediaItem {
        final MediaItem source;
        Card(MediaItem item) {
            source = item;
            setTitle(item.getTitle());
            setCardImageUrl(item.getCardImageUrl());
            setSecondTitle(item.getSecondTitle());
            setBadgeText(item.getBadgeText());
            setPlaylistId(id(item));
            setChannelId(item.getChannelId());
            setReloadPageKey(item.getReloadPageKey());
            setParams(item.getParams());
        }
        @Override public int getType() { return MediaItem.TYPE_PLAYLIST; }
        @Override public boolean hasUploads() { return true; }
        @Override public int getId() { return key(source).hashCode(); }
    }

    public static boolean downloadable(com.liskovsoft.smartyoutubetv2.common.app.models.data.Video video) {
        return video != null && (video.playlistId == null || !video.playlistId.startsWith("RD"))
                && (video.mediaItem instanceof Card || video.hasPlaylist() &&
                (video.hasVideo() || video.getReloadPageKey() != null || video.mediaItem != null));
    }

    static Observable<MediaGroup> grid(ContentService service) {
        return RxHelper.fromCallable(() -> {
            YouTubeMediaGroup group = new YouTubeMediaGroup(MediaGroup.TYPE_USER_PLAYLISTS);
            List<MediaItem> cards = new ArrayList<>();
            for (MediaItem item : load(service)) cards.add(new Card(item));
            group.setMediaItems(cards);
            return group;
        });
    }

    public static MediaGroup videos(ContentService service,MediaItem item) {
        if (item instanceof Card) item = ((Card)item).source;
        String list = id(item);
        String channel = item.getChannelId();
        RuntimeException failure = null;
        if (present(item.getReloadPageKey()) || present(channel) &&
                (list == null || channel.startsWith("VL") || channel.equals(list))) {
            try {
                MediaGroup page = service.getGroup(item);
                if (page != null && !page.isEmpty()) return page;
            } catch (RuntimeException error) { failure = error; }
        }
        if (list != null || present(channel)) {
            String browse = list == null ? channel : "VL"+list;
            for (List<MediaGroup> rows : service.getChannelObserve(browse).timeout(20,TimeUnit.SECONDS).blockingIterable())
                for (MediaGroup row : rows) if (row != null && !row.isEmpty()) return row;
        }
        if (failure != null) throw failure;
        return null;
    }

    static Observable<List<MediaGroup>> rows(ContentService service) {
        return RxHelper.create(emitter -> {
            RuntimeException failure = null;
            boolean emitted = false;
            for (MediaItem item : load(service)) {
                if (emitter.isDisposed()) return;
                try {
                    MediaGroup row = videos(service,item);
                    if (row == null || row.isEmpty()) continue;
                    if (row instanceof BaseMediaGroup) ((BaseMediaGroup)row).setTitle(item.getTitle());
                    if (row instanceof YouTubeMediaGroup) ((YouTubeMediaGroup)row).setTitle(item.getTitle());
                    emitter.onNext(Collections.singletonList(row));
                    emitted = true;
                } catch (RuntimeException error) { failure = error; }
            }
            if (!emitted && failure != null) emitter.tryOnError(failure);
            else emitter.onComplete();
        });
    }
}
