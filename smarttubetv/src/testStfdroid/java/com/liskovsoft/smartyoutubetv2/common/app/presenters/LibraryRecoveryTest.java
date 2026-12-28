package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaGroup;
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.State;
import io.reactivex.Observable;
import java.lang.reflect.Proxy;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = android.app.Application.class)
public class LibraryRecoveryTest {
    private YouTubeMediaGroup page(String id,String cursor) {
        YouTubeMediaItem item = new YouTubeMediaItem();
        item.setTitle("Same title");
        item.setPlaylistId(id);
        item.setVideoId("preview");
        YouTubeMediaGroup group = new YouTubeMediaGroup(MediaGroup.TYPE_USER_PLAYLISTS);
        group.setMediaItems(Collections.singletonList(item));
        group.mNextPageKey = cursor;
        return group;
    }

    private int calls;
    private ContentService service(boolean broken) {
        return (ContentService)Proxy.newProxyInstance(ContentService.class.getClassLoader(),
                new Class[]{ContentService.class},(proxy,method,args) -> {
                    switch (method.getName()) {
                        case "getPlaylistsObserve": return broken ? Observable.error(new IllegalStateException()) :
                                Observable.just(page("PL1",null));
                        case "continueGroup":
                            assertEquals(1,++calls);
                            return page("PL2","repeat");
                        case "getChannelObserve":
                            if ("FElibrary".equals(args[0])) {
                                YouTubeMediaGroup saved = page(null,null);
                                MediaItem card = saved.getMediaItems().get(0);
                                ((YouTubeMediaItem)card).setVideoId(null);
                                ((YouTubeMediaItem)card).setChannelId("VLPL3");
                                return Observable.just(Arrays.asList(saved,page(null,null)));
                            }
                            if (broken) return Observable.empty();
                            return Observable.just(Collections.singletonList(page("VLPL1","repeat")));
                        default: throw new AssertionError(method);
                    }
                });
    }

    @Test public void cachedAndPagedListsDeduplicateByIdAndStopAtRepeatedCursor() {
        List<MediaItem> lists = SavedPlaylists.load(service(false));
        assertEquals(3,lists.size());
        assertEquals("PL2",SavedPlaylists.id(lists.get(1)));
        assertEquals(1,calls);
        SavedPlaylists.Card card = new SavedPlaylists.Card(lists.get(0));
        assertNull(card.getVideoId());
        assertTrue(card.hasUploads());
    }

    @Test public void librarySurvivesPrimaryFailureAndExcludesVideos() {
        List<MediaItem> lists = SavedPlaylists.load(service(true));
        assertEquals(1,lists.size());
        assertEquals("PL3",SavedPlaylists.id(lists.get(0)));
    }

    @Test public void gridPublishesFirstPageBeforeSlowSourcesAndOnlyAddsNewCards() {
        List<String> ids = new ArrayList<>();
        Observable.<MediaGroup>create(emitter -> SavedPlaylists.stream(service(false),emitter))
                .blockingForEach(group -> {
                    assertEquals(1,group.getMediaItems().size());
                    ids.add(group.getMediaItems().get(0).getPlaylistId());
                });
        assertEquals(Arrays.asList("PL1","PL2","PL3"),ids);
    }

    @Test public void webLibrarySupportsNewAndLegacyCardsWithoutVideoRecommendations() throws Exception {
        Map<String,MediaItem> lists = new LinkedHashMap<>();
        org.json.JSONObject response = new org.json.JSONObject(
                "{contents:[{lockupViewModel:{contentId:'PLone',contentType:'LOCKUP_CONTENT_TYPE_PLAYLIST',"+
                "metadata:{lockupMetadataViewModel:{title:{content:'My saved list'}}}}},"+
                "{lockupViewModel:{contentId:'video',contentType:'LOCKUP_CONTENT_TYPE_VIDEO'}},"+
                "{continuationItemRenderer:{continuationEndpoint:{continuationCommand:{token:'page2'}}}}]}");
        assertEquals("page2",WebPlaylists.parse(response,lists));
        assertNull(WebPlaylists.parse(new org.json.JSONObject(
                "{onResponseReceivedActions:[{appendContinuationItemsAction:{continuationItems:["+
                "{playlistRenderer:{playlistId:'PLone',title:{simpleText:'Duplicate'}}},"+
                "{gridPlaylistRenderer:{playlistId:'PLtwo',title:{runs:[{text:'Second'}]}}}]}}]}"),lists));
        assertEquals(2,lists.size());
        assertEquals("My saved list",lists.get("list:PLone").getTitle());
        assertEquals("VLPLtwo",lists.get("list:PLtwo").getChannelId());
    }

    private YouTubeMediaGroup tracks(int from,int end,String next) {
        YouTubeMediaGroup page = new YouTubeMediaGroup(MediaGroup.TYPE_CHANNEL_UPLOADS);
        List<MediaItem> items = new ArrayList<>();
        for (int i=from;i<end;i++) {
            YouTubeMediaItem item = new YouTubeMediaItem();
            item.setTitle("Track "+i);
            item.setVideoId("episode"+i);
            items.add(item);
        }
        page.setMediaItems(items);
        page.mNextPageKey = next;
        return page;
    }

    @Test public void downloadByPlaylistIdReadsEveryPageWithoutSyncLimit() throws Exception {
        ContentService service = (ContentService)Proxy.newProxyInstance(ContentService.class.getClassLoader(),
                new Class[]{ContentService.class},(proxy,method,args) -> {
                    if ("getChannelObserve".equals(method.getName())) {
                        assertEquals("VLPL1",args[0]);
                        return Observable.just(Collections.singletonList(tracks(0,40,"more")));
                    }
                    if ("continueGroup".equals(method.getName())) return tracks(39,81,null);
                    throw new AssertionError(method);
                });
        SavedPlaylists.Card card = new SavedPlaylists.Card(page("PL1",null).getMediaItems().get(0));
        assertTrue(SavedPlaylists.downloadable(Video.from(card)));
        Map<String,Video> queue = new LinkedHashMap<>();
        List<Video> ordered = new ArrayList<>();
        OfflineVideos.collectPlaylist(service,SavedPlaylists.videos(service,card),null,queue,ordered,
                () -> false,id -> "episode2".equals(id));
        assertEquals(82,ordered.size());
        assertEquals("episode2",ordered.get(2).videoId);
        assertEquals("episode39",ordered.get(39).videoId);
        assertEquals("episode39",ordered.get(40).videoId);
        assertEquals(80,queue.size());
        assertTrue(queue.containsKey("episode80"));
        assertFalse(queue.containsKey("episode2"));
    }

    @Test(expected = java.io.IOException.class) public void interruptedPlaylistCannotBeQueuedAsComplete() throws Exception {
        OfflineVideos.collectPlaylist(service(false),tracks(0,5,"repeat"),null,new LinkedHashMap<>(),new ArrayList<>(),
                () -> false,id -> false);
    }

    @Test public void missingPlaylistEntriesCannotAbortRemainingDownloads() throws Exception {
        YouTubeMediaGroup page = tracks(0,8,null);
        List<MediaItem> entries = new ArrayList<>(page.getMediaItems());
        entries.set(1,null);
        ((YouTubeMediaItem)entries.get(2)).setVideoId(null);
        ((YouTubeMediaItem)entries.get(3)).setTitle("[Deleted video]");
        ((YouTubeMediaItem)entries.get(4)).setTitle("[Vídeo privado]");
        ((YouTubeMediaItem)entries.get(5)).setTitle(null);
        entries.set(6,new YouTubeMediaItem() {
            @Override public String getVideoId() { throw new IllegalStateException("missing renderer"); }
        });
        page.setMediaItems(entries);
        List<Video> tracks = new ArrayList<>();
        Map<String,Video> queue = new LinkedHashMap<>();
        assertEquals(6,OfflineVideos.collectPlaylist(service(false),page,null,queue,tracks,() -> false,id -> false));
        assertEquals(Arrays.asList("episode0","episode7"),new ArrayList<>(queue.keySet()));
        org.json.JSONObject lists = new org.json.JSONObject();
        DownloadedPlaylist.put(lists,"Partial",tracks);
        assertEquals(2,lists.getJSONArray("Partial").length());
        page.setMediaItems(entries.subList(1,7));
        queue.clear();
        tracks.clear();
        assertEquals(6,OfflineVideos.collectPlaylist(service(false),page,null,queue,tracks,() -> false,id -> false));
        assertTrue(queue.isEmpty());
        assertTrue(tracks.isEmpty());
    }

    @Test public void offlineTabShowsOnlyPlayableListsAndKeepsMissingTracksInPlace() throws Exception {
        org.json.JSONObject lists = new org.json.JSONObject();
        DownloadedPlaylist.put(lists,"Offline",Arrays.asList(Video.from("a"),Video.from("b"),Video.from("a")));
        DownloadedPlaylist.put(lists,"Online only",Collections.singletonList(Video.from("z")));
        Map<String,List<Video>> visible = DownloadedPlaylist.available(lists.toString(),Collections.singleton("a"));
        assertEquals(Collections.singleton("Offline"),visible.keySet());
        assertEquals(3,visible.get("Offline").size());
        assertEquals("b",visible.get("Offline").get(1).videoId);
        assertEquals("a",visible.get("Offline").get(2).videoId);
        assertTrue(DownloadedPlaylist.available(lists.toString(),Collections.emptySet()).isEmpty());
        assertTrue(DownloadedPlaylist.available(null,Collections.singleton("a")).isEmpty());
    }

    @Test public void alreadyDownloadedTracksKeepOrderWithoutReplacingLocalLists() throws Exception {
        Map<String,Video> queue = new LinkedHashMap<>();
        List<Video> ordered = new ArrayList<>();
        OfflineVideos.collectPlaylist(service(false),tracks(0,3,null),null,queue,ordered,() -> false,id -> true);
        assertTrue(queue.isEmpty());
        org.json.JSONObject lists = new org.json.JSONObject();
        DownloadedPlaylist.put(lists,"Road trip",Collections.singletonList(Video.from("old")));
        DownloadedPlaylist.put(lists,"Road trip",ordered);
        DownloadedPlaylist.put(lists,"Road trip",ordered);
        assertEquals(2,lists.length());
        assertEquals("old",Video.fromString(lists.getJSONArray("Road trip").getString(0)).videoId);
        org.json.JSONArray rows = lists.getJSONArray("Road trip (2)");
        assertEquals(3,rows.length());
        for (int i=0;i<3;i++) assertEquals("episode"+i,Video.fromString(rows.getString(i)).videoId);
    }

    @Test public void updatingBySourcePreservesOtherListsAndSupportsCopies() throws Exception {
        org.json.JSONObject lists = new org.json.JSONObject();
        Video a = Video.from("a"), b = Video.from("b"), other = Video.from("a");
        a.playlistId = b.playlistId = "PL1";
        other.playlistId = "PL2";
        DownloadedPlaylist.put(lists,"Trips",Collections.singletonList(other));
        DownloadedPlaylist.put(lists,"Trips",Arrays.asList(a,b));
        String target = DownloadedPlaylist.existing(lists.toString(),"PL1");
        assertEquals("Trips (2)",target);
        assertNull(DownloadedPlaylist.existing(lists.toString(),"PL3"));
        assertNull(DownloadedPlaylist.existing(lists.toString(),null));
        DownloadedPlaylist.replace(lists,target,Arrays.asList(b,a));
        assertEquals(2,lists.length());
        assertEquals("b",Video.fromString(lists.getJSONArray(target).getString(0)).videoId);
        assertEquals("PL2",Video.fromString(lists.getJSONArray("Trips").getString(0)).playlistId);
        DownloadedPlaylist.put(lists,"Trips",Arrays.asList(b,a),true);
        assertEquals(3,lists.length());
        DownloadedPlaylist.replace(lists,target,Collections.singletonList(a));
        assertEquals(1,lists.getJSONArray(target).length());
        assertEquals(2,lists.getJSONArray("Trips (3)").length());
    }

    @Test public void playlistConfirmationRejectsStaleUpdatesAndPreservesSavedCopy() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        String owner = DownloadedPlaylist.owner(context);
        DownloadedPlaylist.store(context,owner,"{}");
        Video a = Video.from("first"), b = Video.from("second");
        a.playlistId = b.playlistId = "PLsame";
        assertTrue(DownloadedPlaylist.save(context,owner,"Trip",Arrays.asList(a,b),"{}",null,false));
        String original = DownloadedPlaylist.data(context);
        String target = DownloadedPlaylist.existing(original,"PLsame");
        assertEquals("Trip",target);
        assertTrue(DownloadedPlaylist.save(context,owner,"Trip",Arrays.asList(b,a),original,target,true));
        assertFalse(DownloadedPlaylist.save(context,owner,"Trip",Collections.singletonList(b),original,target,false));
        assertTrue(DownloadedPlaylist.save(context,owner,"Trip",Collections.singletonList(b),
                DownloadedPlaylist.data(context),target,false));
        Map<String,List<Video>> available = DownloadedPlaylist.available(DownloadedPlaylist.data(context),
                Collections.singleton("second"));
        assertEquals(2,available.size());
        assertEquals(1,available.get("Trip").size());
        String raw = DownloadedPlaylist.data(context);
        List<String> choices = DownloadedPlaylist.matchingLists(raw,"PLsame");
        assertEquals(Arrays.asList("Trip","Trip (2)"),choices);
        assertTrue(DownloadedPlaylist.save(context,owner,"Trip",Collections.singletonList(a),
                raw,choices.get(1),false));
        org.json.JSONObject updated = new org.json.JSONObject(DownloadedPlaylist.data(context));
        assertEquals("first",Video.fromString(updated.getJSONArray("Trip (2)").getString(0)).videoId);
        assertEquals("second",Video.fromString(updated.getJSONArray("Trip").getString(0)).videoId);
        assertEquals("first",available.get("Trip (2)").get(1).videoId);
    }

    @Test public void libraryDeadlineKeepsPagesAndReportsTimeoutOnlyBeforeFirstResult() {
        java.util.concurrent.TimeUnit ms = java.util.concurrent.TimeUnit.MILLISECONDS;
        SavedPlaylists.bounded(Observable.just("first").concatWith(Observable.never()),250,ms)
                .test().awaitDone(2,java.util.concurrent.TimeUnit.SECONDS).assertResult("first");
        SavedPlaylists.bounded(Observable.never(),100,ms)
                .test().awaitDone(2,java.util.concurrent.TimeUnit.SECONDS).assertError(java.util.concurrent.TimeoutException.class);
        SavedPlaylists.bounded(Observable.empty(),500,ms)
                .test().awaitDone(2,java.util.concurrent.TimeUnit.SECONDS).assertResult();
    }

    @Test public void failedFallbackIsDifferentFromEmptyLibrary() {
        for (boolean broken : new boolean[]{true,false}) {
            ContentService stub = (ContentService)Proxy.newProxyInstance(ContentService.class.getClassLoader(),
                    new Class[]{ContentService.class},(proxy,method,args) -> {
                        if (method.getName().equals("getPlaylistsObserve"))
                            return Observable.just(new YouTubeMediaGroup(MediaGroup.TYPE_USER_PLAYLISTS));
                        if (method.getName().equals("getChannelObserve"))
                            return broken ? Observable.error(new IllegalStateException("offline")) : Observable.empty();
                        throw new AssertionError(method);
                    });
            try {
                assertTrue(SavedPlaylists.load(stub).isEmpty());
                assertFalse(broken);
            } catch (IllegalStateException unavailable) {
                assertTrue(broken);
            }
        }
    }

    @Test public void removeFailedKeepsPausedFilteredAndCompletedDownloads() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        android.content.SharedPreferences pending = c.getSharedPreferences("offline_pending",0);
        pending.edit().putString("paused","PFirst").putString("failed","FSecond")
                .putString("other","UThird").putString("finished","FFourth").commit();
        OfflineVideos.resumeWaiting(c);
        java.io.File completed = new java.io.File(c.getDir("offline",0),"finished.mp4");
        List<com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem> cards = OfflineVideos.library(c);
        assertTrue(completed.createNewFile());
        for (Object item : cards) if (item instanceof OfflineVideos.Card) {
            OfflineVideos.Card card = (OfflineVideos.Card)item;
            if (!card.key().equals("other.mp4")) card.removeFailed(c);
        }
        assertFalse(pending.contains("failed"));
        assertTrue(pending.contains("paused"));
        assertTrue(pending.contains("other"));
        assertTrue(completed.isFile());
        assertTrue(completed.delete());
        OfflineVideos.eraseDownloads(c,DownloadLibraries.current(c),
                new HashSet<>(Arrays.asList("paused.mp4","other.mp4","finished.mp4")));
    }

    @Test public void eraseAllRemovesPausedAndFailedTransfersAfterRestart() {
        Context c = RuntimeEnvironment.getApplication();
        android.content.SharedPreferences pending = c.getSharedPreferences("offline_pending",0);
        pending.edit().putString("paused","PFirst").putString("failed","FSecond").commit();
        OfflineVideos.resumeWaiting(c);
        assertTrue(OfflineVideos.hasLibrary(c));
        OfflineVideos.eraseDownloads(c,DownloadLibraries.current(c),
                new HashSet<>(Arrays.asList("paused.mp4","failed.mp4")));
        assertTrue(pending.getAll().isEmpty());
        OfflineVideos.resumeWaiting(c);
        assertFalse(OfflineVideos.hasLibrary(c));
    }

    @Test public void eraseAllRespectsLibraryAndConfirmedItems() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        java.io.File dir = c.getDir("offline",0);
        String scope = DownloadLibraries.current(c);
        Set<String> confirmed = new HashSet<>(Arrays.asList("kept.mp4","shared.mp4","private.mp4"));
        for (String file : confirmed) assertTrue(new java.io.File(dir,file).createNewFile());
        DownloadLibraries.claim(c,"private.mp4","other",false);
        DownloadLibraries.claim(c,"shared.mp4","other",true);
        DownloadLibraries.state(c,scope).edit().putBoolean("kept.mp4.keep",true).commit();
        assertTrue(new java.io.File(dir,"kept.mp4.thumb").createNewFile());
        assertTrue(new java.io.File(dir,"later.mp4").createNewFile());
        OfflineVideos.eraseDownloads(c,"other",confirmed);
        assertTrue(OfflineVideos.saved(c,"kept"));
        OfflineVideos.eraseDownloads(c,scope,confirmed);
        assertFalse(new java.io.File(dir,"kept.mp4").exists());
        assertFalse(new java.io.File(dir,"kept.mp4.thumb").exists());
        assertFalse(OfflineVideos.saved(c,"shared"));
        assertTrue(DownloadLibraries.visible(c,"shared.mp4","other"));
        assertTrue(new java.io.File(dir,"shared.mp4").isFile());
        assertTrue(new java.io.File(dir,"private.mp4").isFile());
        assertTrue(OfflineVideos.saved(c,"later"));
    }

    @Test public void latestPlaybackWinsAndCompletionClearsResume() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        java.io.File file = new java.io.File(c.getDir("offline",0),"clip.mp4");
        assertTrue(file.createNewFile());
        android.content.SharedPreferences prefs = DownloadLibraries.state(c,DownloadLibraries.current(c));
        prefs.edit().putInt("clip.mp4.position",42000).putLong("clip.mp4.playedAt",30).commit();
        List<State> stream = Collections.singletonList(new State(Video.from("clip"),25000,90000,1f,20));
        assertEquals(42000,ResumeLibrary.merge(c,stream).get(0).positionMs);
        prefs.edit().putLong("clip.mp4.playedAt",10).commit();
        assertEquals(25000,ResumeLibrary.merge(c,stream).get(0).positionMs);
        prefs.edit().putLong("clip.mp4.completed",40).commit();
        assertTrue(ResumeLibrary.merge(c,stream).isEmpty());
        assertTrue(file.delete());
    }
}
