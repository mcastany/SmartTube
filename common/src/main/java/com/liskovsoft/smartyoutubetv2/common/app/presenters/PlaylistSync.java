package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.app.*;
import android.content.*;
import android.widget.Toast;
import androidx.work.*;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import org.json.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Only an explicitly linked, unmodified snapshot may be replaced by a remote playlist. */
public final class PlaylistSync extends Worker {
    public PlaylistSync(Context context,WorkerParameters params){super(context,params);}
    private static String scope(Context c){
        return DownloadedPlaylist.owner(c)+"."+DownloadLibraries.current(c);
    }
    private static SharedPreferences prefs(Context c){
        return c.getSharedPreferences("playlistSync."+scope(c),0);
    }
    static List<Video> read(String raw,String name){
        List<Video> rows=new ArrayList<>();
        if(raw==null)return rows;
        try{
            JSONArray json=new JSONObject(raw).getJSONArray(name);
            for(int i=0;i<json.length();i++){
                Video v=Video.fromString(json.getString(i));
                if(v==null || v.videoId==null)return Collections.emptyList();
                rows.add(v);
            }
        }catch(Exception invalid){return Collections.emptyList();}
        return rows;
    }
    static String source(List<Video> rows){
        if(rows.isEmpty())return null;
        String id=rows.get(0).playlistId;
        if(id==null || id.isEmpty())return null;
        for(Video v:rows)if(!id.equals(v.playlistId))return null;
        return id;
    }
    static boolean option(Context c,String name,String key){
        return name!=null && prefs(c).getBoolean(key+"."+name,false);
    }
    public static void settings(Activity host,String name){
        String owner=scope(host);
        String raw=DownloadedPlaylist.data(host);
        String id=source(read(raw,name));
        SharedPreferences p=prefs(host);
        boolean linked=id!=null && SmartLibrary.allowed(host);
        boolean same=linked && id.equals(p.getString("source."+name,null));
        int[] labels={R.string.audio_shuffle,R.string.audio_repeat,R.string.music_sync_auto,R.string.music_sync_save};
        boolean[] state={option(host,name,"shuffle"),option(host,name,"repeat"),
                same && option(host,name,"auto"),same && option(host,name,"save")};
        String[] items=new String[linked?4:2];
        for(int i=0;i<items.length;i++)items[i]=host.getString(labels[i]);
        DialogInterface.OnClickListener save=(dialog,button)->{
            if(!owner.equals(scope(host)) || PrivateSession.active() || !Objects.equals(raw,DownloadedPlaylist.data(host)))return;
            SharedPreferences.Editor edit=p.edit().putBoolean("shuffle."+name,state[0]).putBoolean("repeat."+name,state[1]);
            if(linked)edit.putString("source."+name,id).putBoolean("auto."+name,state[2]).putBoolean("save."+name,state[3]);
            edit.apply();
            if(!linked)return;
            String work="playlist."+owner+"."+name;
            WorkManager manager=WorkManager.getInstance(host);
            Constraints network=new Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED)
                    .setRequiresStorageNotLow(true).build();
            Data data=new Data.Builder().putString("owner",owner).putString("name",name).putString("source",id).build();
            if(state[2])manager.enqueueUniquePeriodicWork(work,ExistingPeriodicWorkPolicy.REPLACE,
                    new PeriodicWorkRequest.Builder(PlaylistSync.class,6,TimeUnit.HOURS).setInputData(data).setConstraints(network).build());
            else manager.cancelUniqueWork(work);
            if(button==DialogInterface.BUTTON_NEUTRAL){
                Data once=new Data.Builder().putAll(data).putBoolean("once",true).build();
                manager.enqueueUniqueWork("now."+work,ExistingWorkPolicy.KEEP,
                        new OneTimeWorkRequest.Builder(PlaylistSync.class).setInputData(once).setConstraints(network).build());
                Toast.makeText(host,R.string.music_sync_pending,Toast.LENGTH_SHORT).show();
            }
        };
        AlertDialog.Builder builder=new AlertDialog.Builder(host,R.style.TabletDialog).setTitle(R.string.music_prefs)
                .setMultiChoiceItems(items,state,(d,i,value)->{
                    state[i]=value;
                    if(i==3 && value){state[2]=true;((AlertDialog)d).getListView().setItemChecked(2,true);}
                    if(i==2 && !value){state[3]=false;((AlertDialog)d).getListView().setItemChecked(3,false);}
                }).setPositiveButton(R.string.pad_save,save).setNegativeButton(android.R.string.cancel,null);
        if(linked){
            builder.setNeutralButton(R.string.music_sync_now,save);
            android.widget.TextView help=new android.widget.TextView(host);
            help.setText(R.string.music_sync_help);
            help.setPadding(32,16,32,16);
            builder.setView(help);
        }
        builder.show();
    }
    static List<Video> merge(List<Video> old,List<Video> fresh,boolean audio){
        Map<String,Deque<Video>> formats=new LinkedHashMap<>();
        for(Video v:old)formats.computeIfAbsent(v.videoId,k->new ArrayDeque<>()).add(v);
        List<Video> added=new ArrayList<>();
        for(Video v:fresh){
            Deque<Video> copies=formats.get(v.videoId);
            if(copies==null || copies.isEmpty()){
                v.offlineAudio=audio;
                if(copies==null){
                    added.add(v);
                    formats.put(v.videoId,new ArrayDeque<>());
                }
            }else v.offlineAudio=copies.remove().offlineAudio;
        }
        return added;
    }
    private boolean allowed(Context c,String name,String id){
        return !isStopped() && SmartLibrary.allowed(c) && scope(c).equals(getInputData().getString("owner"))
                && id.equals(prefs(c).getString("source."+name,null))
                && (getInputData().getBoolean("once",false) || option(c,name,"auto"));
    }
    @Override public Result doWork(){
        Context c=getApplicationContext();
        String name=getInputData().getString("name"),id=getInputData().getString("source");
        if(id==null || name==null || !allowed(c,name,id))return Result.success();
        if(!OfflineVideos.wifiConnected(c))return Result.retry();
        String raw=DownloadedPlaylist.data(c),owner=DownloadedPlaylist.owner(c);
        List<Video> old=read(raw,name);
        if(!id.equals(source(old)))return Result.success();
        try{
            com.liskovsoft.mediaserviceinterfaces.ContentService service=YouTubeServiceManager.instance().getContentService();
            // The player metadata endpoint can return only the window around the current song.
            // Start at the playlist browse endpoint so an incomplete window cannot truncate a list.
            String browse=id.startsWith("VL")?id:"VL"+id;
            MediaGroup page=null;
            for(List<MediaGroup> rows:service.getChannelObserve(browse).timeout(25,TimeUnit.SECONDS).blockingIterable()){
                for(MediaGroup group:rows)if(group!=null && !group.isEmpty()){page=group;break;}
                if(page!=null)break;
            }
            if(page==null)throw new java.io.IOException();
            List<Video> fresh=new ArrayList<>();
            java.util.concurrent.Callable<Boolean> cancelled=()->!allowed(c,name,id) || !OfflineVideos.wifiConnected(c);
            OfflineVideos.collectPlaylist(service,page,null,new LinkedHashMap<>(),fresh,cancelled,k->true);
            if(cancelled.call())return Result.success();
            if(fresh.isEmpty())throw new java.io.IOException();
            for(Video track:fresh){
                if(track.playlistId!=null && !track.playlistId.isEmpty() && !track.playlistId.equals(id) &&
                        !track.playlistId.equals(browse) && !track.playlistId.equals(browse.substring(2)))throw new java.io.IOException();
                track.playlistId=id;
            }
            boolean audio=true;
            for(Video v:old)if(!Boolean.TRUE.equals(v.offlineAudio))audio=false;
            int preset=OfflineVideos.preset(c);
            int quality=audio?(TabletPolicy.audioOnly(preset)?preset:TabletPolicy.AUDIO_BEST):(TabletPolicy.audioOnly(preset)?720:preset);
            List<Video> added=merge(old,fresh,audio);
            if(cancelled.call())return Result.success();
            if(!DownloadedPlaylist.save(c,owner,name,fresh,raw,name,false))return Result.success();
            OfflineVideos.changed();
            for(Video v:added){
                if(!allowed(c,name,id) || !option(c,name,"save"))break;
                OfflineVideos.enqueueSmart(c,v,quality);
            }
            if(getInputData().getBoolean("once",false))new android.os.Handler(android.os.Looper.getMainLooper())
                    .post(()->Toast.makeText(c,R.string.music_sync_done,Toast.LENGTH_SHORT).show());
            return Result.success();
        }catch(Exception failure){
            if(getRunAttemptCount()<2)return Result.retry();
            if(getInputData().getBoolean("once",false) && allowed(c,name,id))
                new android.os.Handler(android.os.Looper.getMainLooper()).post(()->Toast.makeText(c,R.string.tablet_list_error,Toast.LENGTH_LONG).show());
            return Result.failure();
        }
    }
}
