package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.State;
import java.io.File;
import java.util.Collections;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = android.app.Application.class)
public class CarRecoveryTest {
    @Test public void brokenTracksAreSkippedAcrossRepeatShuffleAndPageBoundaries(){
        CarCatalog.Page page=new CarCatalog.Page(),tail=new CarCatalog.Page();
        page.tracks.add(Video.from("missing"));
        page.tracks.add(Video.from("ok"));
        page.more=tail.key;
        page.folders.add(tail);
        tail.tracks.add(Video.from("later"));
        java.util.Set<String> broken=new java.util.HashSet<>();
        broken.add("missing");
        assertEquals(-1,page.playable(0,-1,broken));
        assertEquals(1,page.playable(0,1,broken));
        assertEquals("ok",page.playableOrder(-1,false,broken).tracks.get(0).videoId);
        assertEquals("later",page.playableOrder(1,true,broken).tracks.get(2).videoId);
        broken.add("ok");
        assertEquals("later",page.playableOrder(-1,true,broken).tracks.get(0).videoId);
        broken.add("later");
        assertTrue(page.playableOrder(-1,false,broken).tracks.isEmpty());
    }
    @Test public void seekWhileDurationIsUnknown(){
        assertEquals(42000,CarAudioService.seekTarget(42000,Long.MIN_VALUE+1));
        assertEquals(0,CarAudioService.seekTarget(-3,100));
        assertEquals(100,CarAudioService.seekTarget(300,100));
    }
    @Test public void resumeAfterPhoneClosesUsesSavedProgressEvenAfterRewind(){
        Context c=RuntimeEnvironment.getApplication();
        android.content.SharedPreferences prefs=c.getSharedPreferences("offline",0);
        prefs.edit().putInt("song.position",10018).apply();
        assertEquals(10018,OfflinePlayer.resumeAfterHandoff(prefs,"song",-1));
        assertEquals(2000,OfflinePlayer.resumeAfterHandoff(prefs,"song",2000));
        prefs.edit().putLong("song.completed",1).apply();
        assertEquals(0,OfflinePlayer.resumeAfterHandoff(prefs,"song",-1));
        assertEquals(-1,OfflinePlayer.resumeAfterHandoff(prefs,"other",-1));
    }
    @Test public void shuffleSpansAllRemainingPagesWithoutLosingHistory() {
        Context c=RuntimeEnvironment.getApplication();
        CarCatalog catalog=new CarCatalog(c);
        CarCatalog.Page raw=new CarCatalog.Page();
        raw.ordered=true;
        for (int i=0;i<123;i++) raw.add(Video.from("track"+i));
        String owner=catalog.scope();
        CarCatalog.Page first=catalog.describe(raw,null,owner,Collections.emptyMap());
        CarCatalog.Page shuffled=first.shuffleAfter(4,new java.util.Random(31));
        assertEquals(123,shuffled.tracks.size());
        for (int i=0;i<=4;i++) assertSame(raw.tracks.get(i),shuffled.tracks.get(i));
        assertTrue(shuffled.tracks.subList(5,50).stream().anyMatch(v->Integer.parseInt(v.videoId.substring(5))>=100));
        java.util.Set<String> seen=new java.util.HashSet<>();
        for (CarCatalog.Page page=shuffled;page!=null;) {
            CarCatalog.Page rendered=catalog.describe(page,null,owner,Collections.emptyMap());
            assertTrue(rendered.shuffled);
            assertTrue(rendered.tracks.size()<=CarCatalog.LIMIT);
            for (Video v:rendered.tracks) assertTrue(seen.add(v.videoId));
            page=rendered.continuation();
        }
        assertEquals(123,seen.size());
        CarCatalog.Page rendered=catalog.describe(shuffled,null,owner,Collections.emptyMap());
        CarCatalog.Page restored=rendered.shuffleAfter(8,null);
        assertFalse(restored.shuffled);
        assertEquals(shuffled.tracks.subList(0,9),restored.tracks.subList(0,9));
        java.util.List<Video> remaining=new java.util.ArrayList<>(raw.tracks);
        remaining.removeAll(shuffled.tracks.subList(0,9));
        assertEquals(remaining,restored.tracks.subList(9,123));
        CarCatalog.Page second=catalog.describe(rendered.continuation(),null,owner,Collections.emptyMap());
        CarCatalog.Page ordered=second.shuffleAfter(0,null);
        assertSame(second.tracks.get(0),ordered.tracks.get(0));
        for (int i=2;i<ordered.tracks.size();i++)
            assertTrue(raw.tracks.indexOf(ordered.tracks.get(i-1))<raw.tracks.indexOf(ordered.tracks.get(i)));
        assertEquals("track50",first.continuation().tracks.get(0).videoId);
    }

    @Test public void restoredPlaylistKeepsItsRequestedFormat() throws Exception {
        Context c=RuntimeEnvironment.getApplication();
        OfflineVideos.localOnly(c,true);
        CarCatalog catalog=new CarCatalog(c);
        String owner=catalog.scope();
        CarCatalog.Page list=new CarCatalog.Page();
        Video track=Video.from("twoFormats");
        list.add(track);
        track.offlineAudio=false;
        String videoKey=CarSelections.queueKey(owner,list.tracks);
        track.offlineAudio=true;
        list.selectionKey=CarSelections.queueKey(owner,list.tracks);
        assertNotEquals(videoKey,list.selectionKey);
        CarSelections.remember(c,owner,list);
        String token=CarSelections.key(list.selectionKey,track.videoId);
        assertTrue(new File(c.getDir("offline",0),"twoFormats.mp4").createNewFile());
        assertTrue(catalog.restore(owner,token).tracks.isEmpty());
        assertTrue(new File(c.getDir("offline",0),"twoFormats~a.mp4").createNewFile());
        assertEquals(Boolean.TRUE,catalog.restore(owner,token).tracks.get(0).offlineAudio);
    }

    @Test public void persistedProgressKeepsPlaybackTime() {
        State saved = new State(Video.from("sample"),35000,120000,1.25f);
        State restored = State.from(saved.toString());
        assertEquals(saved.timestamp,restored.timestamp);
        assertEquals(35000,restored.positionMs);
        assertEquals(0,State.from("sample&si;35000&si;120000&si;1.0").timestamp);
    }

    @Test public void oldLocalTrackSurvivesFilteringAndServiceRestart() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        OfflineVideos.localOnly(context,true);
        CarCatalog catalog = new CarCatalog(context);
        String owner = catalog.scope();
        assertNotNull(owner);
        CarCatalog.Page resume = new CarCatalog.Page();
        for (int i=0;i<=CarCatalog.LIMIT;i++) resume.add(Video.from("episode"+i));
        String last = "episode"+CarCatalog.LIMIT;
        File file = new File(context.getDir("offline",0),last+".mp4");
        assertTrue(file.createNewFile());
        CarCatalog.Page filtered = catalog.load(CarCatalog.RESUME,null,null,resume);
        assertEquals(1,filtered.tracks.size());
        assertEquals(last,filtered.tracks.get(0).videoId);
        CarSelections.remember(context,owner,filtered);
        String token = CarSelections.key(owner,last);
        CarCatalog restarted = new CarCatalog(context);
        assertEquals(last,restarted.restore(owner,token).tracks.get(0).videoId);
        assertTrue(restarted.restore(owner+"other",token).tracks.isEmpty());
        CarCatalog.Page first = new CarCatalog.Page();
        first.add(com.liskovsoft.smartyoutubetv2.common.app.models.data.Video.from(last));
        first.add(com.liskovsoft.smartyoutubetv2.common.app.models.data.Video.from("other"));
        first.selectionKey = CarSelections.queueKey(owner,first.tracks);
        CarSelections.remember(context,owner,first);
        CarCatalog.Page second = new CarCatalog.Page();
        second.add(first.tracks.get(1));
        second.add(first.tracks.get(0));
        second.selectionKey = CarSelections.queueKey(owner,second.tracks);
        CarSelections.remember(context,owner,second);
        assertNotEquals(first.selectionKey,second.selectionKey);
        String selected = CarSelections.key(first.selectionKey,last);
        CarCatalog.Page restored = restarted.restore(owner,selected);
        assertEquals(first.selectionKey,restored.selectionKey);
        assertEquals(last,restored.tracks.get(0).videoId);
        assertTrue(restarted.restore(owner+"other",selected).tracks.isEmpty());
        assertTrue(file.delete());
        assertTrue(restarted.restore(owner,token).tracks.isEmpty());
    }

    @Test public void foldersCanBeBrowsedRepeatedlyPastFifty() {
        Context context = RuntimeEnvironment.getApplication();
        CarCatalog catalog = new CarCatalog(context);
        CarCatalog.Page source = new CarCatalog.Page();
        for (int i=0;i<51;i++) source.folder("list"+i,"List "+i,null);
        for (int i=0;i<2;i++) {
            CarCatalog.Page page = catalog.describe(source,"lists","owner",Collections.emptyMap());
            assertEquals(50,page.items.size());
            assertNotNull(page.more);
            assertEquals("list50",page.folders.get(50).items.get(0).getMediaId());
        }
    }
}
