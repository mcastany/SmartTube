package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;
import java.io.File;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowEnvironment;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class DownloadStorageTest {
    @Test public void independentFormatsAndLegacyAudio() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        File dir = c.getDir("offline",0);
        for (String id : new String[]{"legacy","fresh"}) {
            boolean legacy = id.equals("legacy");
            if (legacy) c.getSharedPreferences("offline",0).edit().putBoolean(id+".mp4.audioOnly",true).apply();
            String audio = DownloadKey.forFormat(c,id,TabletPolicy.AUDIO_BEST)+".mp4";
            assertEquals(legacy ? "legacy.mp4" : "fresh~a.mp4",audio);
            assertTrue(new File(dir,audio).createNewFile());
            String video = DownloadKey.forFormat(c,id,720)+".mp4";
            assertNotEquals(audio,video);
            assertTrue(new File(dir,video).createNewFile());
            assertEquals(audio,DownloadKey.preferred(c,id,true));
            assertEquals(video,DownloadKey.preferred(c,id,false));
            assertEquals(id,DownloadKey.source(audio));
            assertEquals(id,DownloadKey.source(video));
            assertTrue(new File(dir,audio).delete());
            c.getSharedPreferences("offline",0).edit().remove(audio+".audioOnly").apply();
            assertEquals(video,DownloadKey.preferred(c,id,true));
            assertEquals(video,DownloadKey.forFormat(c,id,480)+".mp4");
        }
        assertFalse(DownloadKey.validFile("../x~a.mp4"));
        assertFalse(DownloadKey.validFile("x~a~v.mp4"));
    }

    @Test public void newestFormatDeterminesContinueWatching() throws Exception {
        Context c=RuntimeEnvironment.getApplication();
        File dir=c.getDir("offline",0);
        assertTrue(new File(dir,"dual.mp4").createNewFile());
        assertTrue(new File(dir,"dual~a.mp4").createNewFile());
        SharedPreferences prefs=c.getSharedPreferences("offline",0);
        prefs.edit().putLong("dual.mp4.playedAt",100).putInt("dual.mp4.position",40000)
                .putLong("dual~a.mp4.completed",200).apply();
        assertTrue(ResumeLibrary.merge(c,java.util.Collections.emptyList()).isEmpty());
        prefs.edit().putLong("dual.mp4.playedAt",300).apply();
        assertEquals(40000,ResumeLibrary.merge(c,java.util.Collections.emptyList()).get(0).positionMs);
    }

    @Test public void videoFirstAndLibraryIsolation() throws Exception {
        Context c=RuntimeEnvironment.getApplication();
        File dir=c.getDir("offline",0);
        assertTrue(new File(dir,"example.mp4").createNewFile());
        String key=DownloadKey.forFormat(c,"example",TabletPolicy.AUDIO_SMALL)+".mp4";
        assertEquals("example~a.mp4",key);
        assertTrue(new File(dir,key).createNewFile());
        DownloadLibraries.claim(c,key,"private",false);
        assertEquals("example.mp4",DownloadKey.preferred(c,"example",true));
        assertNull(DownloadKey.preferred(c,"example~a",true));
        DownloadLibraries.claim(c,key,"offline",true);
        assertEquals(key,DownloadKey.preferred(c,"example",true));
        assertEquals("example.mp4",DownloadKey.preferred(c,"example",false));
    }

    @Test public void existingAndQueuedFilesRetainTheirVolumes() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        for (File volume : c.getExternalFilesDirs(null)) ShadowEnvironment.setExternalStorageState(volume,Environment.MEDIA_MOUNTED);
        List<File> roots = DownloadStorage.roots(c);
        assertTrue(roots.size()>1);
        File legacy = new File(roots.get(0),"legacy.mp4");
        assertTrue(legacy.createNewFile());
        assertTrue(DownloadStorage.choose(c,roots.get(1)));
        assertEquals(legacy,DownloadStorage.file(c,legacy.getName()));
        assertEquals(roots.get(0),DownloadStorage.target(c,"pending.mp4",true).getParentFile());
        File next = DownloadStorage.target(c,"new.mp4",false);
        assertEquals(roots.get(1),next.getParentFile());
        SharedPreferences.Editor editor = c.getSharedPreferences("offline",0).edit();
        DownloadStorage.pin(c,editor,next);
        editor.apply();
        assertTrue(DownloadStorage.choose(c,roots.get(0)));
        assertEquals(next,DownloadStorage.target(c,"new.mp4",true));
        assertTrue(next.createNewFile());
        assertTrue(OfflineVideos.saved(c,"new"));
        assertTrue(OfflineVideos.saved(c,"legacy"));
        assertEquals(2,OfflineVideos.library(c).size());
    }

    @Test public void bulkActionCannotReverseChangedJobs() {
        assertTrue(OfflineVideos.Card.matchesBulk(1,true,false,false));
        assertTrue(OfflineVideos.Card.matchesBulk(1,false,true,false));
        assertFalse(OfflineVideos.Card.matchesBulk(1,false,false,true));
        assertTrue(OfflineVideos.Card.matchesBulk(3,false,false,true));
        assertFalse(OfflineVideos.Card.matchesBulk(3,true,false,true));
        assertFalse(OfflineVideos.Card.matchesBulk(3,true,false,false));
        assertTrue(OfflineVideos.Card.matchesBulk(4,false,false,false));
        assertFalse(OfflineVideos.Card.matchesBulk(4,false,true,false));
        assertFalse(OfflineVideos.Card.matchesBulk(4,false,false,true));
    }

    @Test public void unavailableVolumeNeverRedirectsWrites() {
        Context c = RuntimeEnvironment.getApplication();
        assertFalse(DownloadStorage.choose(c,c.getCacheDir()));
        c.getSharedPreferences("offline",0).edit().putString("download_volume","/missing")
                .putString("old.mp4.volume","/missing").apply();
        assertNull(DownloadStorage.selected(c));
        assertEquals(0,DownloadStorage.free(c));
        assertNull(DownloadStorage.target(c,"old.mp4",true));
        assertNull(DownloadStorage.target(c,"new.mp4",false));
        assertFalse(OfflineVideos.saved(c,"old"));
    }
}
