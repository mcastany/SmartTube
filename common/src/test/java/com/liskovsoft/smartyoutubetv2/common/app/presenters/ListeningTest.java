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
}
