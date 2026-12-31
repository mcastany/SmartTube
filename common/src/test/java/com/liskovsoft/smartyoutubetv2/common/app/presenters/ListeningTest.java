package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import java.io.*;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class ListeningTest {
    private final Context c=RuntimeEnvironment.getApplication();

    @Test public void playlistRetainsFormatsAcrossReorderAndAddsOnlyNewTracks() throws Exception {
        Video one=track("one"),two=track("two");
        one.offlineAudio=true;
        two.offlineAudio=false;
        List<Video> fresh=Arrays.asList(track("two"),track("three"),track("one"));
        List<Video> added=PlaylistSync.merge(Arrays.asList(one,two),fresh,true);
        assertEquals(1,added.size());
        assertEquals("three",added.get(0).videoId);
        assertTrue(added.get(0).offlineAudio);
        assertFalse(fresh.get(0).offlineAudio);
        assertTrue(fresh.get(2).offlineAudio);
        org.json.JSONObject lists=new org.json.JSONObject();
        DownloadedPlaylist.replace(lists,"local",fresh);
        assertEquals("source",PlaylistSync.source(PlaylistSync.read(lists.toString(),"local")));
        fresh.get(1).playlistId="other";
        assertNull(PlaylistSync.source(fresh));
        assertNull(PlaylistSync.source(PlaylistSync.read("invalid","local")));
    }
    @Test public void resumeSkipsMissingTracksWithoutLosingPosition() throws Exception {
        File root=c.getDir("offline",0);
        for(String file:Arrays.asList("first.mp4","last.mp4"))
            try(FileOutputStream out=new FileOutputStream(new File(root,file))){out.write(1);}
        List<String> files=new ArrayList<>(Arrays.asList("gone.mp4","first.mp4","missing.mp4","last.mp4"));
        assertEquals(1,ListeningQueue.prune(c,files,2));
        assertEquals(Arrays.asList("first.mp4","last.mp4"),files);
    }
    @Test public void listeningThresholdAccountsForShortAndUnknownTracks(){
        assertEquals(12500,AudioLibrary.threshold(25000));
        assertEquals(30000,AudioLibrary.threshold(-1));
        assertEquals(30000,AudioLibrary.threshold(240000));
    }
    @Test public void playlistCompletionKeepsOtherPendingTransfersAndLimits(){
        PlaylistSync.prefs(c).edit().putStringSet("pending.mix",new HashSet<>(Arrays.asList("one","two")))
                .putLong("limit.mix",100).putFloat("speed.mix",1.5f).apply();
        PlaylistSync.downloaded(c,"mix","one");
        assertEquals(Collections.singleton("two"),PlaylistSync.prefs(c).getStringSet("pending.mix",null));
        assertEquals(1.5f,PlaylistSync.speed(c,"mix"),0);
        assertTrue(PlaylistSync.fits(c,"mix",100));
        assertFalse(PlaylistSync.fits(c,"mix",101));
        assertTrue(PlaylistSync.fits(c,"other",101));
    }
    @Test public void exportPreservesImportedAudioContainer(){
        assertTrue(AudioExport.imported("local_"+UUID.randomUUID()+"~a.mp4"));
        assertFalse(AudioExport.imported("local_abcde.mp4"));
        assertEquals("Artist - Track.flac",AudioExport.withExtension("Artist - Track.m4a","audio/flac"));
        assertEquals("mp3",AudioExport.extension("audio/mpeg"));
        assertEquals("flac",AudioExport.extension("audio/flac"));
        assertEquals("wav",AudioExport.extension("audio/x-wav"));
        assertEquals("m4a",AudioExport.extension("audio/mp4"));
    }
    @Test public void sameSourceKeepsSeparateAudioAndVideoRetries(){
        Video audio=track("same"),video=track("same");
        audio.offlineAudio=true;
        video.offlineAudio=false;
        Set<String> transfers=new HashSet<>(Arrays.asList(PlaylistSync.transfer(audio),PlaylistSync.transfer(video)));
        assertEquals(2,transfers.size());
        PlaylistSync.prefs(c).edit().putStringSet("pending.mix",transfers).putStringSet("limited.mix",transfers).apply();
        PlaylistSync.prefs(c).edit().putStringSet("pending.other",transfers).apply();
        PlaylistSync.completed(c,PlaylistSync.transfer(audio));
        assertEquals(Collections.singleton("same~v"),PlaylistSync.prefs(c).getStringSet("pending.other",null));
        assertEquals(Collections.singleton("same~v"),PlaylistSync.prefs(c).getStringSet("pending.mix",null));
        assertFalse(PlaylistSync.limited(c,"mix",audio));
        assertTrue(PlaylistSync.limited(c,"mix",video));
    }
    @Test public void reimportDetectsSameSizeEditsIncludingLastBlock() throws Exception {
        File a=new File(c.getCacheDir(),"first"),b=new File(c.getCacheDir(),"second");
        byte[] bytes=new byte[65539];
        try(FileOutputStream file=new FileOutputStream(a)){file.write(bytes);}
        try(FileOutputStream file=new FileOutputStream(b)){file.write(bytes);}
        assertTrue(LocalAudioImport.Copy.identical(a,b));
        bytes[65538]=1;
        try(FileOutputStream file=new FileOutputStream(b)){file.write(bytes);}
        assertFalse(LocalAudioImport.Copy.identical(a,b));
    }
    @Test public void confirmedRemovalRejectsNewCopyButFollowsCompletedTransfer() throws Exception {
        File song=new File(c.getDir("offline",0),"removal.mp4");
        try(FileOutputStream file=new FileOutputStream(song)){file.write(1);}
        c.getSharedPreferences("offline",0).edit().putString("removal.mp4.transferId","current").apply();
        OfflineVideos.Card card=new OfflineVideos.Card(c,song,"Test",null);
        assertFalse(card.removeConfirmed(c,"old",1,0,0));
        assertTrue(song.exists());
        assertTrue(card.removeConfirmed(c,"current",1,0,0));
        assertFalse(song.exists());
    }
    @Test public void shufflePinsSelectedDuplicateWhenRestoring(){
        List<String> original=Arrays.asList("x","y","x","x");
        List<String> shuffled=Arrays.asList("x","x","y","x");
        int anchor=ListeningQueue.occurrence(original,2);
        assertEquals(2,ListeningQueue.originalIndex(shuffled,0,original,anchor));
        assertEquals(0,ListeningQueue.originalIndex(shuffled,1,original,anchor));
        assertEquals(1,ListeningQueue.originalIndex(shuffled,2,original,anchor));
        assertEquals(3,ListeningQueue.originalIndex(shuffled,3,original,anchor));
    }
    @Test public void resetPersistsOnlySelectedPlaylistSpeed(){
        PlaylistSync.setSpeed(c,"a",1.5f);
        PlaylistSync.setSpeed(c,"b",2f);
        PlaylistSync.setSpeed(c,"a",1f);
        assertEquals(1f,PlaylistSync.speed(c,"a"),0);
        assertEquals(2f,PlaylistSync.speed(c,"b"),0);
    }
    @Test public void playlistBatchTargetsActualCopyName()throws Exception{
        org.json.JSONObject lists=new org.json.JSONObject();
        List<Video> rows=Arrays.asList(track("same"));
        assertEquals("Road",DownloadedPlaylist.put(lists,"Road",rows,false));
        assertEquals("Road (2)",DownloadedPlaylist.put(lists,"Road",rows,true));
        assertEquals("Road",DownloadedPlaylist.put(lists,"Road",rows,false));
    }
    @Test public void exportingEditedMp3KeepsPacketBytes()throws Exception{
        File src=new File(c.getCacheDir(),"source.mp3"),dst=new File(c.getCacheDir(),"result.mp3");
        byte[] audio={-1,-5,1,2,3};
        try(FileOutputStream file=new FileOutputStream(src)){file.write(audio);}
        MusicTags tags=new MusicTags("Edited","Artist","","","","","","","id");
        ImportedTags.write(src,dst,"mp3",tags,null,null);
        byte[] bytes=java.nio.file.Files.readAllBytes(dst.toPath());
        assertEquals("ID3",new String(bytes,0,3,"ASCII"));
        assertArrayEquals(audio,Arrays.copyOfRange(bytes,bytes.length-audio.length,bytes.length));
    }
    @Test public void playlistBudgetReplacesItsOwnReservation(){
        PlaylistSync.Budget budget=new PlaylistSync.Budget();
        budget.set("a",60);
        assertEquals(40,budget.remaining(100,"b"));
        assertEquals(100,budget.remaining(100,"a"));
        budget.set("a",30);
        budget.set("b",70);
        assertEquals(0,budget.remaining(100,null));
        budget.set("a",0);
        assertEquals(30,budget.remaining(100,null));
    }
    @Test public void largeReportsKeepErrorsAndBoundDetails(){
        LocalAudioImport.Report report=new LocalAudioImport.Report();
        for(int i=0;i<3000;i++)report.add("track"+i,"same",true);
        report.add("broken\nname","error",false);
        String[] lines=report.render(c,"3001").split("\n");
        assertEquals(102,lines.length);
        assertTrue(lines[0].startsWith("3001"));
        assertTrue(lines[1].contains("broken name"));
    }
    @Test public void editedMp3RetainsComposer()throws Exception{
        File src=new File(c.getCacheDir(),"composer.mp3"),dst=new File(c.getCacheDir(),"edited.mp3");
        byte[] original={'I','D','3',3,0,0,0,0,0,14,'T','C','O','M',0,0,0,4,0,0,0,'A','B','C',-1,-5,1};
        java.nio.file.Files.write(src.toPath(),original);
        ImportedTags.write(src,dst,"mp3",new MusicTags("Edited","Artist","","","","","","","id"),null,null);
        String result=new String(java.nio.file.Files.readAllBytes(dst.toPath()),"ISO-8859-1");
        assertTrue(result.contains("TCOM") && result.contains("ABC"));
        assertArrayEquals(original,java.nio.file.Files.readAllBytes(src.toPath()));
    }
    @Test public void importedGenreIsPreservedUnlessCleared()throws Exception{
        File src=new File(c.getCacheDir(),"genre.mp3"),dst=new File(c.getCacheDir(),"updated.mp3");
        byte[] original={'I','D','3',3,0,0,0,0,0,15,'T','C','O','N',0,0,0,5,0,0,0,'J','a','z','z',-1,-5,1};
        java.nio.file.Files.write(src.toPath(),original);
        MusicTags tags=new MusicTags("Edited","Artist","","","","","","","id");
        ImportedTags.write(src,dst,"mp3",tags,null,null);
        assertTrue(new String(java.nio.file.Files.readAllBytes(dst.toPath()),"ISO-8859-1").contains("Jazz"));
        tags.cleared=1<<3;
        ImportedTags.write(src,dst,"mp3",tags,null,null);
        assertFalse(new String(java.nio.file.Files.readAllBytes(dst.toPath()),"ISO-8859-1").contains("Jazz"));
    }
    @Test public void interruptedImportOnlyReportsToOriginalProfile(){
        LocalAudioImport.Report report=new LocalAudioImport.Report();
        report.add("old.mp3","duplicate",true);
        LocalAudioImport.saveInterrupted(c,"original",report,3,1,1);
        String result=LocalAudioImport.reports(c,"original").getString("report","");
        assertTrue(result.contains("5") && result.contains("old.mp3"));
        assertFalse(LocalAudioImport.reports(c,"other").contains("report"));
    }
    @Test public void spaceAccountsForTemporaryFilesAndConcurrentChanges()throws Exception{
        LocalAudioImport.Space space=new LocalAudioImport.Space();
        long start=space.bytes(c,0);
        space.added(120);
        assertEquals(start+120,space.bytes(c,90));
        space.added(-10);
        assertEquals(start+110,space.bytes(c,0));
        OfflineVideos.changed();
        assertEquals(OfflineVideos.used(c)-2,space.bytes(c,2));
    }
    @Test public void batchWaitExpiresAndCleansUpOnlyItsOwnJournal(){
        assertFalse(PlaylistBatch.expired(100,101));
        assertTrue(PlaylistBatch.expired(100,86400100));
        android.content.SharedPreferences journal=c.getSharedPreferences("batch",0);
        journal.edit().putString("a","[]").putLong("a.waiting",100).putInt("a.next",2).putString("b","[]").apply();
        PlaylistBatch.clear(journal,"a");
        assertEquals(Collections.singleton("b"),journal.getAll().keySet());
    }
    @Test public void batchMatchesCurrentFormat(){
        Video row=track("mixed");
        assertTrue(PlaylistBatch.accepts(row,720));
        row.offlineAudio=true;
        assertFalse(PlaylistBatch.accepts(row,720));
        assertTrue(PlaylistBatch.accepts(row,TabletPolicy.AUDIO_BEST));
        row.offlineAudio=false;
        assertFalse(PlaylistBatch.accepts(row,TabletPolicy.AUDIO_SMALL));
    }
    @Test public void capacityRestoresReservationsOnColdStart()throws Exception{
        Video row=track("coldTrack");
        row.offlineAudio=true;
        org.json.JSONObject lists=new org.json.JSONObject();
        DownloadedPlaylist.replace(lists,"cold",Collections.singletonList(row));
        DownloadedPlaylist.store(c,DownloadedPlaylist.owner(c),lists.toString());
        String key=DownloadKey.forFormat(c,row.videoId,TabletPolicy.AUDIO_BEST);
        c.getSharedPreferences("offline_pending",0).edit().putString(key,"Ptitle").apply();
        c.getSharedPreferences("offline",0).edit().putLong(key+".mp4.estimatedSize",40).apply();
        PlaylistSync.prefs(c).edit().putLong("limit.cold",100).apply();
        PlaylistSync.invalidateBudgets();
        assertEquals(60,PlaylistSync.remaining(c,"cold"));
    }
    private androidx.work.WorkerParameters parameters(androidx.work.Data data){
        return new androidx.work.WorkerParameters(UUID.randomUUID(),data,Collections.emptyList(),
                new androidx.work.WorkerParameters.RuntimeExtras(),0,0,Runnable::run,null,
                androidx.work.WorkerFactory.getDefaultWorkerFactory(),null,null);
    }
    @Test public void importWorkerFailsAndRecordsInterruptedForInactiveAccount(){
        androidx.work.Data data=new androidx.work.Data.Builder().putString("owner","inactive")
                .putString("tree","content://test/tree/folder").build();
        LocalAudioImport.Copy worker=new LocalAudioImport.Copy(c,parameters(data));
        assertEquals(androidx.work.ListenableWorker.Result.failure(),worker.doWork());
        assertTrue(LocalAudioImport.reports(c,"inactive").getString("report","").contains("0"));
    }
    @Test public void workerDefersThenExpiresInsteadOfLooping(){
        android.content.SharedPreferences journal=c.getSharedPreferences("playlistBatches",0);
        journal.edit().putString("test","[]").apply();
        androidx.work.Data data=new androidx.work.Data.Builder().putString("id","test").putString("owner","inactive").build();
        assertEquals(androidx.work.ListenableWorker.Result.retry(),new PlaylistBatch(c,parameters(data)).doWork());
        assertTrue(journal.contains("test.waiting"));
        assertTrue(PlaylistBatch.waiting(c));
        journal.edit().putLong("test.waiting",System.currentTimeMillis()-86400001).apply();
        assertEquals(androidx.work.ListenableWorker.Result.failure(),new PlaylistBatch(c,parameters(data)).doWork());
        assertFalse(journal.contains("test"));
        assertFalse(journal.contains("test.waiting"));
        assertFalse(PlaylistBatch.waiting(c));
    }
    @Test public void manualRestartOverridesStaleProgress(){
        android.content.SharedPreferences state=c.getSharedPreferences("rewind",0);
        state.edit().putInt("track.position",7400).putLong("track.completed",9).apply();
        OfflinePlayer.restarted(state,"track");
        assertFalse(state.contains("track.completed"));
        assertEquals(0,OfflinePlayer.resumeAfterHandoff(state,"track",-1));
    }
    @Test public void exportNamesDisambiguateSanitizedAndTruncatedTitles(){
        android.content.SharedPreferences prefs=c.getSharedPreferences("names",0);
        String prefix=String.join("",Collections.nCopies(64,"a"));
        for(String[] pair:new String[][]{{"Part/1","Part:1"},{prefix+"1",prefix+"2"},{"Song","song"}}){
            String a=AudioExport.filename("Artist",pair[0],"a");
            String b=AudioExport.filename("Artist",pair[1],"b");
            assertEquals(a,AudioExportWorker.plannedName(prefs,"folder",a,"a"));
            String second=AudioExportWorker.plannedName(prefs,"folder",b,"b");
            assertFalse(second.equalsIgnoreCase(a));
            assertEquals(second,AudioExportWorker.plannedName(prefs,"folder",b,"b"));
        }
    }
    @Test public void exportRetryKeepsCollisionSuffix(){
        android.content.SharedPreferences prefs=c.getSharedPreferences("suffixes",0);
        prefs.edit().putString(AudioExportWorker.assignment("second","song.m4a")," (2)").apply();
        assertEquals("song (2).mp3",AudioExportWorker.plannedName(prefs,"music","song.mp3","second"));
        assertEquals("song.mp3",AudioExportWorker.plannedName(prefs,"music","song.mp3","first"));
        assertEquals("song (3).mp3",AudioExportWorker.plannedName(prefs,"music","song.mp3","third"));
    }
    @Test public void earlierSortedAdditionCannotStealExistingNames(){
        android.content.SharedPreferences prefs=c.getSharedPreferences("destination",0);
        for(String batch:new String[]{"bc","c","abc","b"}){
            for(String key:batch.split("")){
                String expected=key.equals("b")?"Same.m4a":key.equals("c")?"Same (2).m4a":"Same (3).m4a";
                assertEquals(expected,AudioExportWorker.plannedName(prefs,"album", "Same.m4a",key));
            }
        }
        assertEquals("Same.m4a",AudioExportWorker.plannedName(prefs,"other","Same.m4a","a"));
        assertEquals("Same.flac",AudioExportWorker.plannedName(prefs,"album","Same.flac","a"));
    }
    @Test public void sameFolderOpenedThroughDifferentTreesKeepsItsOwners(){
        Uri root=Uri.parse("content://provider/tree/root");
        Uri sub=Uri.parse("content://provider/tree/sub");
        Uri fromRoot=Uri.parse("content://provider/tree/root/document/sub");
        Uri fromSub=Uri.parse("content://provider/tree/sub/document/sub");
        assertEquals("Same.mp3",AudioExportWorker.destinationName(c,"one",root,fromRoot,"a","Same.mp3"));
        assertEquals("Same (2).mp3",AudioExportWorker.destinationName(c,"two",sub,fromSub,"b","Same.mp3"));
        assertEquals("Same (2).mp3",AudioExportWorker.destinationName(c,"two",root,fromRoot,"b","Same.mp3"));
    }
    private PlaylistBatch offlineBatch(){
        androidx.work.Data data=new androidx.work.Data.Builder().putString("id","local")
                .putString("scope",DownloadLibraries.current(c)).putString("account",ChannelDownloads.key(c))
                .putString("owner",DownloadedPlaylist.owner(c)).build();
        return new PlaylistBatch(c,parameters(data));
    }
    @Test public void offlineWaitExpiresWithoutAccountWarning(){
        android.content.SharedPreferences journal=c.getSharedPreferences("playlistBatches",0);
        c.getSharedPreferences("offline",0).edit().putBoolean("localBrowsing",true).apply();
        journal.edit().putString("local","[]").putInt("local.next",2).apply();
        assertEquals(androidx.work.ListenableWorker.Result.retry(),offlineBatch().doWork());
        assertFalse(PlaylistBatch.waiting(c));
        assertEquals(2,journal.getInt("local.next",0));
        long since=journal.getLong("local.waiting",0);
        assertTrue(since>0);
        assertEquals(androidx.work.ListenableWorker.Result.retry(),offlineBatch().doWork());
        assertEquals(since,journal.getLong("local.waiting",0));
        journal.edit().putLong("local.waiting",System.currentTimeMillis()-86400001).apply();
        assertEquals(androidx.work.ListenableWorker.Result.failure(),offlineBatch().doWork());
        assertTrue(journal.getAll().isEmpty());
    }
    @Test public void switchingWaitReasonDoesNotResetDeadline(){
        android.content.SharedPreferences journal=c.getSharedPreferences("playlistBatches",0);
        long since=System.currentTimeMillis()-60000;
        journal.edit().putString("local","[]").putLong("local.waiting",since).apply();
        c.getSharedPreferences("offline",0).edit().putBoolean("localBrowsing",true).apply();
        assertTrue(PlaylistBatch.waiting(c));
        assertEquals(androidx.work.ListenableWorker.Result.retry(),offlineBatch().doWork());
        assertFalse(PlaylistBatch.waiting(c));
        assertEquals(since,journal.getLong("local.waiting",0));
    }
    @Test public void offlineWaitResumesBeforeDeadline(){
        android.content.SharedPreferences journal=c.getSharedPreferences("playlistBatches",0);
        journal.edit().putString("local","[]").apply();
        c.getSharedPreferences("offline",0).edit().putBoolean("localBrowsing",true).apply();
        assertEquals(androidx.work.ListenableWorker.Result.retry(),offlineBatch().doWork());
        c.getSharedPreferences("offline",0).edit().putBoolean("localBrowsing",false).apply();
        assertEquals(androidx.work.ListenableWorker.Result.success(),offlineBatch().doWork());
        assertTrue(journal.getAll().isEmpty());
    }
    @Test public void coverReplacementKeepsWaveAudioAndOneActiveId3Chunk()throws Exception{
        File src=new File(c.getCacheDir(),"cover.wav"),dst=new File(c.getCacheDir(),"new.wav");
        byte[] raw={'R','I','F','F',16,0,0,0,'W','A','V','E','d','a','t','a',4,0,0,0,1,2,3,4};
        java.nio.file.Files.write(src.toPath(),raw);
        MusicTags tags=new MusicTags("Title","Artist","","","","","","","id");
        ImportedTags.write(src,dst,"wav",tags,new byte[]{1,2,3},null);
        ImportedTags.write(dst,src,"wav",tags,new byte[]{5,6,7},null);
        byte[] result=java.nio.file.Files.readAllBytes(src.toPath());
        java.nio.ByteBuffer bytes=java.nio.ByteBuffer.wrap(result).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        assertEquals(result.length-8,bytes.getInt(4));
        assertArrayEquals(Arrays.copyOfRange(raw,12,24),Arrays.copyOfRange(result,12,24));
        int covers=0;
        for(int i=12;i<result.length;){
            int size=bytes.getInt(i+4);
            if(bytes.getInt(i)==0x20336469){
                covers++;
                assertArrayEquals(new byte[]{5,6,7},Arrays.copyOfRange(result,i+8+size-3,i+8+size));
            }
            i+=8+size+(size&1);
        }
        assertEquals(1,covers);
    }
    @Test public void resumeChoosesLatestCheckpointEvenAfterRewind(){
        android.content.SharedPreferences queue=c.getSharedPreferences("queue",0);
        android.content.SharedPreferences progress=DownloadLibraries.state(c,DownloadLibraries.current(c));
        queue.edit().putString("file","a").putLong("savedAt",10).putLong("position",6000).apply();
        progress.edit().putInt("a.position",24000).putLong("a.playedAt",11).apply();
        assertEquals(24000,ListeningQueue.resumePosition(c,queue,"a"));
        progress.edit().putInt("a.position",1000).apply();
        assertEquals(1000,ListeningQueue.resumePosition(c,queue,"a"));
        progress.edit().putLong("a.completed",12).apply();
        assertEquals(0,ListeningQueue.resumePosition(c,queue,"a"));
        queue.edit().putLong("savedAt",13).apply();
        assertEquals(6000,ListeningQueue.resumePosition(c,queue,"a"));
        assertEquals(0,ListeningQueue.resumePosition(c,queue,"b"));
    }
    @Test public void exportRetainsPriorPermissionsAndChecksSharedAccount(){
        assertEquals(Intent.FLAG_GRANT_WRITE_URI_PERMISSION,AudioExportWorker.missingGrants(true,false));
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION,AudioExportWorker.missingGrants(false,true));
        assertEquals(0,AudioExportWorker.missingGrants(true,true));
        android.content.SharedPreferences job=c.getSharedPreferences("job",0);
        String library=DownloadLibraries.current(c);
        job.edit().putString("account",LocalHistory.owner(c)).apply();
        assertTrue(AudioExportWorker.sameOwner(c,job,library));
        job.edit().putString("account","different").apply();
        assertFalse(AudioExportWorker.sameOwner(c,job,library));
    }
    @Test public void numberedTrackDoesNotNestSuffixes(){
        android.content.SharedPreferences p=c.getSharedPreferences("numbered",0);
        assertEquals("Song.m4a",AudioExportWorker.plannedName(p,"folder","Song.m4a","a"));
        assertEquals("Song (2).m4a",AudioExportWorker.plannedName(p,"folder","Song.m4a","b"));
        assertEquals("Song (3).m4a",AudioExportWorker.plannedName(p,"folder","Song (2).m4a","c"));
        assertEquals("Song (3).m4a",AudioExportWorker.plannedName(p,"folder","Song (2).m4a","c"));
    }
    @Test public void searchReadsPastFirstHundredFailures()throws Exception{
        String owner=TransferReport.scope(c);
        LocalAudioImport.Report report=new LocalAudioImport.Report(c,owner);
        for(int i=0;i<350;i++)report.add("track"+i+".mp3","Unreadable",false);
        assertEquals("350 failed",report.render(c,"350 failed"));
        assertTrue(TransferReport.available(c,false));
        assertEquals(101,TransferReport.page(c,owner,false,"",0,101).size());
        assertEquals(50,TransferReport.page(c,owner,false,"",300,101).size());
        assertEquals("track349.mp3 · Unreadable",TransferReport.page(c,owner,false,"track349",0,101).get(0));
        assertTrue(TransferReport.page(c,"another",false,"",0,101).isEmpty());
    }
    @Test public void exportDetailsAreSeparateAndReplaced()throws Exception{
        String owner=TransferReport.scope(c);
        TransferReport report=new TransferReport(c,owner,true);
        report.add("Tune","Already exists");
        assertTrue(report.finish(true));
        assertTrue(TransferReport.available(c,true));
        assertFalse(TransferReport.available(c,false));
        assertEquals(1,TransferReport.page(c,owner,true,"exists",0,101).size());
        new TransferReport(c,owner,true).finish(true);
        assertFalse(TransferReport.available(c,true));
    }
    @Test public void damagedCheckpointPreservesPreviousExport()throws Exception{
        String owner=TransferReport.scope(c);
        TransferReport prior=new TransferReport(c,owner,true);
        prior.add("Tune","Skipped");
        assertTrue(prior.finish(true));
        TransferReport damaged=new TransferReport(c,owner,true);
        damaged.resume(9999);
        damaged.add("Other","Failed");
        TransferReport retry=new TransferReport(c,owner,true);
        retry.resume(damaged.checkpoint());
        assertFalse(retry.finish(true));
        assertTrue(retry.unavailable());
        assertEquals("Tune · Skipped",TransferReport.page(c,owner,true,"",0,10).get(0));
    }
    @Test public void exportReportResumesOnlyCommittedRows()throws Exception{
        String owner=ListeningQueue.scope(c);
        TransferReport first=new TransferReport(c,owner,true,"batch");
        first.add("One","Skipped");
        long checkpoint=first.checkpoint();
        first.add("Two","Uncommitted");
        first.finish(false);
        TransferReport retry=new TransferReport(c,owner,true,"batch");
        retry.resume(checkpoint);
        retry.add("Two","Copied original");
        long finalBytes=retry.checkpoint();
        retry.finish(false);
        TransferReport last=new TransferReport(c,owner,true,"batch");
        last.resume(-1);
        assertTrue(last.finish(true));
        TransferReport afterRename=new TransferReport(c,owner,true,"batch");
        afterRename.resume(finalBytes);
        assertTrue(afterRename.finish(true));
        assertEquals(Arrays.asList("One · Skipped","Two · Copied original"),
                TransferReport.page(c,owner,true,"",0,10));
    }
    @Test public void exportPreservesMeaningfulNumbers(){
        android.content.SharedPreferences p=c.getSharedPreferences("numberTitles",0);
        for(String number:Arrays.asList("2024","7","001")){
            String title="Concert ("+number+")";
            assertEquals(title+".mp3",AudioExportWorker.plannedName(p,"folder",title+".mp3","a"));
            assertEquals(title+" (2).mp3",AudioExportWorker.plannedName(p,"folder",title+".mp3","b"));
            assertEquals(title+" (3).mp3",AudioExportWorker.plannedName(p,"folder",title+".mp3","c"));
        }
    }
    @Test public void migrationMergesOnlyMatchingLibraryOnce(){
        android.content.SharedPreferences p=c.getSharedPreferences("migration",0);
        p.edit().putString("owner","other").putString("account","new")
                .putStringSet("retry.offline",Collections.singleton("old"))
                .putStringSet("retry.user.offline",Collections.singleton("recent"))
                .putStringSet("failed",Collections.singleton("foreign")).apply();
        assertEquals(new HashSet<>(Arrays.asList("recent","old")),
                AudioExportWorker.migrateRetries(p,"offline","user.offline"));
        assertTrue(AudioExportWorker.migrateRetries(p,"offline","guest.offline").isEmpty());
        assertEquals(Collections.singleton("foreign"),AudioExportWorker.retries(p,"other"));
    }
    @Test public void offlineAndAccountWaitHaveSeparateMessages(){
        android.content.SharedPreferences p=c.getSharedPreferences("playlistBatches",0);
        p.edit().putLong("one.waiting",1).putBoolean("one.waiting.offline",true).apply();
        assertEquals(com.liskovsoft.smartyoutubetv2.common.R.string.ux_wait_offline,PlaylistBatch.waitingMessage(c));
        p.edit().putLong("two.waiting",1).apply();
        assertEquals(com.liskovsoft.smartyoutubetv2.common.R.string.ux_wait_both,PlaylistBatch.waitingMessage(c));
        PlaylistBatch.clear(p,"one");
        assertEquals(com.liskovsoft.smartyoutubetv2.common.R.string.ux_wait_account,PlaylistBatch.waitingMessage(c));
    }
    private Video track(String id){
        Video v=Video.from(id);
        v.playlistId="source";
        return v;
    }
    @Test public void localListCanReadPreferencesWithSlashesInTitle(){
        assertFalse(PlaylistSync.option(c,"Rock/Pop","repeat"));
        assertFalse(PlaylistSync.option(c,"Roadtrip","shuffle"));
    }

    @Test public void exportComparesDocumentNotTreeGrant(){
        Uri first=Uri.parse("content://files/tree/music/document/music%2Ffile");
        assertTrue(AudioExportWorker.sameDocument(first,Uri.parse("content://files/tree/root/document/music%2Ffile")));
        assertFalse(AudioExportWorker.sameDocument(first,Uri.parse("content://other/tree/root/document/music%2Ffile")));
        assertFalse(AudioExportWorker.sameDocument(first,Uri.parse("content://files/tree/music/document/music%2Fother")));
    }
    @Test public void queueUsesSmallIntentForLargeShuffledLibrary(){
        List<String> files=new ArrayList<>();
        for(int i=0;i<20000;i++)files.add("recording"+i+"~a.mp4");
        Intent intent=ListeningQueue.attach(c,new Intent().putExtra("privateQueue",true),files,files);
        assertFalse(intent.hasExtra("queue"));
        String token=intent.getStringExtra("queueToken");
        assertTrue(token.length()<64);
        assertEquals(files,ListeningQueue.read(c,token));
        assertEquals(files,ListeningQueue.read(c,intent.getStringExtra("originalToken")));
        assertFalse(ListeningQueue.available(c));
    }
    @Test public void privateQueueNeverCrossesLibraries(){
        List<String> files=Collections.singletonList("song.mp4");
        String token=ListeningQueue.store(c,files,true);
        assertEquals(files,ListeningQueue.read(c,token));
        DownloadLibraries.select(c,true);
        try{assertTrue(ListeningQueue.read(c,token).isEmpty());}
        finally{DownloadLibraries.select(c,false);}
    }
    @Test public void queueSurvivesEditsAndClearsWithHistory(){
        List<String> files=Arrays.asList("a.mp4","b.mp4");
        Intent intent=ListeningQueue.attach(c,new Intent(),files,null);
        ListeningQueue.remember(c,intent,"b.mp4",1,101);
        assertTrue(ListeningQueue.available(c));
        for(int i=0;i<19;i++)ListeningQueue.store(c,Collections.singletonList(i+".mp4"),false);
        String token=intent.getStringExtra("queueToken");
        assertEquals(files,ListeningQueue.read(c,token));
        LocalHistory.clear(c);
        assertFalse(ListeningQueue.available(c));
        assertTrue(ListeningQueue.read(c,token).isEmpty());
    }
    @Test public void storageSeparatesTemporaryFilesAndBothArtworkTypes() throws Exception {
        File root=c.getDir("offline",0);
        c.getSharedPreferences("offline",0).edit().putBoolean("track.mp4.audioOnly",true).apply();
        for(String name:new String[]{"track.mp4","movie.mp4","a.thumb","b.cover","c.part","d.video","e.audio","f.vtt"}){
            try(FileOutputStream file=new FileOutputStream(new File(root,name))){file.write(1);}
        }
        assertArrayEquals(new long[]{1,1,2,3,1},OfflineVideos.breakdown(c));
    }
    @Test public void crossfadeHasBoundedGains(){
        assertEquals(0,OfflinePlayer.gain(0,0),0);
        assertEquals(0,OfflinePlayer.gain(6000,4000),0);
        assertEquals(.5,OfflinePlayer.gain(2000,4000),0);
        assertEquals(1,OfflinePlayer.gain(-1,4000),0);
    }
    @Test public void resetOnlyRemovesCustomCover() throws Exception {
        File song=new File(c.getDir("offline",0),"song.mp4");
        String id=UUID.randomUUID().toString();
        File thumb=new File(song+".thumb"),art=new File(song+"."+id+".cover");
        assertTrue(thumb.createNewFile());
        assertTrue(art.createNewFile());
        AudioLibrary.prefs(c).edit().putString("song.mp4.cover",id).apply();
        assertEquals(art,MusicArtwork.file(c,song));
        MusicArtwork.reset(c,song);
        assertFalse(art.exists());
        assertTrue(thumb.exists());
        assertEquals(thumb,MusicArtwork.file(c,song));
        assertNotNull(MusicArtwork.placeholder(c,"",""));
    }
    @Test public void overlappingTransfersKeepFolderAccessUntilLastUser(){
        Uri tree=Uri.parse("content://example/tree/audio");
        int read=Intent.FLAG_GRANT_READ_URI_PERMISSION,write=Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
        TransferGrants.retain(c,tree,"import",read);
        TransferGrants.retain(c,tree,"export",write);
        assertEquals(0,TransferGrants.release(c,tree,"import",0));
        assertEquals(read|write,TransferGrants.release(c,tree,"export",0));
        // A pre-existing read grant must survive either completion order.
        TransferGrants.retain(c,tree,"export",write);
        TransferGrants.retain(c,tree,"import",0);
        assertEquals(0,TransferGrants.release(c,tree,"export",0));
        assertEquals(write,TransferGrants.release(c,tree,"import",0));
    }
    @Test public void artworkCheckPreservesMetadataAndIgnoresReplacedTracks()throws Exception{
        String key="legacy~a.mp4",scope=DownloadLibraries.current(c);
        DownloadLibraries.claim(c,key,scope,false);
        c.getSharedPreferences("offline",0).edit().putString(key+".transferId","new")
                .putString(key+".info",new org.json.JSONObject().put("Title","Unchanged").toString()).commit();
        OfflineVideos.markArtworkChecked(c,key,scope,"old");
        assertFalse(new OfflineMetadata(c,key).data.optBoolean("artChecked"));
        OfflineVideos.markArtworkChecked(c,key,scope,"new");
        OfflineMetadata saved=new OfflineMetadata(c,key);
        assertTrue(saved.data.optBoolean("artChecked"));
        assertEquals("Unchanged",saved.data.optString("Title"));
    }
    @Test public void staleExportDialogCannotStopNewBatch(){
        android.content.SharedPreferences prefs=c.getSharedPreferences("cancel-test",0);
        prefs.edit().putString("active","new").apply();
        AudioExportWorker.cancel(prefs,"old");
        assertFalse(prefs.getBoolean("cancel",false));
        AudioExportWorker.cancel(prefs,"new");
        assertTrue(prefs.getBoolean("cancel",false));
    }
    @Test public void sameSizeOldReportIsNotCurrent()throws Exception{
        String owner=TransferReport.scope(c);
        TransferReport old=new TransferReport(c,owner,true,"earlier");
        old.add("Old","Skipped");
        assertTrue(old.finish(true));
        TransferReport current=new TransferReport(c,owner,true,"current");
        current.add("New","Skipped");
        long count=current.checkpoint();
        current.finish(false);
        File part=new File(c.getFilesDir(),"export-"+UUID.nameUUIDFromBytes(owner.getBytes("UTF-8"))+".txt.part");
        assertTrue(part.delete());
        TransferReport retry=new TransferReport(c,owner,true,"current");
        retry.resume(count);
        assertFalse(retry.finish(true));
        assertTrue(retry.unavailable());
        assertEquals(Collections.singletonList("Old · Skipped"),TransferReport.page(c,owner,true,"",0,10));
    }
}