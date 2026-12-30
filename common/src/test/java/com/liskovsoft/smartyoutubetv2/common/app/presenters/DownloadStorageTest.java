package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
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
    @Test public void revokedExportGrantRetainsPartialUntilCleanupSucceeds() {
        SharedPreferences job=RuntimeEnvironment.getApplication().getSharedPreferences("cleanup",0);
        String partial="content://provider/tree/test/document/partial";
        job.edit().putString("owner","a").putString("partial",partial).apply();
        AudioExportWorker.cleanPending(job,"a",uri->{throw new SecurityException();});
        assertTrue(AudioExportWorker.unfinished(job,"a").contains(partial));
        assertTrue(AudioExportWorker.unfinished(job,"b").isEmpty());
        AudioExportWorker.cleanPending(job,"a",uri->false);
        assertTrue(AudioExportWorker.unfinished(job,"a").contains(partial));
        AudioExportWorker.cleanPending(job,"a",uri->partial.equals(uri.toString()));
        assertTrue(AudioExportWorker.unfinished(job,"a").isEmpty());
    }

    @Test public void recentDownloadsAreBoundedAndScoped() throws Exception {
        Context c=RuntimeEnvironment.getApplication();
        for (int i=0;i<20;i++) {
            File file=new File(c.getDir("offline",0),"recent"+i+".mp4");
            assertTrue(file.createNewFile());
            assertTrue(file.setLastModified(100000+i*2000));
        }
        DownloadLibraries.claim(c,"recent19.mp4","private",false);
        List<OfflineVideos.Card> cards=OfflineVideos.recent(c,DownloadLibraries.current(c));
        assertEquals(5,cards.size());
        assertEquals("recent18.mp4",cards.get(0).key());
        assertEquals("recent14.mp4",cards.get(4).key());
    }

    @Test public void spokenOverrideWinsOverAutomaticClassification() {
        Context c=RuntimeEnvironment.getApplication();
        String key="lecture.mp4";
        AudioLibrary.prefs(c).edit().putString(key+".music.genre","Lecture").apply();
        assertTrue(AudioLibrary.spoken(c,key));
        AudioLibrary.prefs(c).edit().putBoolean(key+".music.spoken",false).apply();
        assertFalse(AudioLibrary.spoken(c,key));
        AudioLibrary.prefs(c).edit().putString(key+".music.genre","").putBoolean(key+".music.spoken",true).apply();
        assertTrue(AudioLibrary.spoken(c,key));
    }

    @Test public void playlistRetainsFormatAndRequiresThatCopyForRepair() throws Exception {
        Context c=RuntimeEnvironment.getApplication();
        File dir=c.getDir("offline",0);
        Video legacy=Video.from("dualtrack");
        assertNull(Video.fromString(legacy.toString()).offlineAudio);
        assertTrue(new File(dir,"dualtrack.mp4").createNewFile());
        assertTrue(new File(dir,"dualtrack~a.mp4").createNewFile());
        for (boolean audio:new boolean[]{true,false}) {
            Video entry=Video.from("dualtrack");
            entry.offlineAudio=audio;
            org.json.JSONObject lists=new org.json.JSONObject();
            DownloadedPlaylist.put(lists,"test",java.util.Collections.singletonList(entry));
            Video saved=DownloadedPlaylist.available(lists.toString(),java.util.Collections.singleton("dualtrack")).get("test").get(0);
            assertEquals(Boolean.valueOf(audio),saved.offlineAudio);
            String filename=audio ? "dualtrack~a.mp4" : "dualtrack.mp4";
            assertEquals(filename,OfflineVideos.playlistFile(c,saved));
            assertTrue(new File(dir,filename).delete());
            assertFalse(OfflineVideos.savedTrack(c,saved));
            assertTrue(OfflineVideos.savedTrack(c,legacy));
            assertTrue(new File(dir,filename).createNewFile());
        }
    }

    @Test public void exportCountsOnlyWritesAndKeepsUnrelatedRetries() {
        SharedPreferences job=RuntimeEnvironment.getApplication().getSharedPreferences("exportTest",0);
        job.edit().putString("owner","first").putStringSet("failed",new java.util.HashSet<>(
                java.util.Arrays.asList("a","b","c"))).apply();
        AudioExportWorker.Progress progress=new AudioExportWorker.Progress(job,"first");
        progress.record("a",AudioExport.Outcome.WRITTEN);
        progress.record("b",AudioExport.Outcome.SKIPPED);
        progress.record("d",AudioExport.Outcome.FAILED);
        progress.record("e",AudioExport.Outcome.ORIGINAL);
        assertEquals(1,progress.originals);
        assertEquals(1,progress.written);
        assertEquals(1,progress.skipped);
        assertEquals(new java.util.HashSet<>(java.util.Arrays.asList("b","c","d")),progress.failed);
        job.edit().remove("failed").putStringSet(AudioExportWorker.retryKey("first"),progress.failed)
                .putString("owner","second").apply();
        assertTrue(AudioExportWorker.retries(job,"second").isEmpty());
        assertEquals(progress.failed,AudioExportWorker.retries(job,"first"));
    }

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
