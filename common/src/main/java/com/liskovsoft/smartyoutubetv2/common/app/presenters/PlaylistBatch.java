package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import androidx.work.*;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import java.util.*;
import org.json.*;

/** Persist the request outside WorkManager's small input bundle. Replaying a chunk is idempotent. */
public final class PlaylistBatch extends Worker {
    public PlaylistBatch(Context c,WorkerParameters params){super(c,params);}
    private static SharedPreferences journal(Context c){return c.getSharedPreferences("playlistBatches",0);}
    static void start(Context c,String name,Collection<Video> tracks,int height){
        String id=UUID.randomUUID().toString();
        JSONArray entries=new JSONArray();
        for(Video v:tracks)entries.put(new JSONArray().put(v.toString())
                .put(TabletPolicy.estimateBytes(v.getDurationMs()/1000,height)));
        Data data=new Data.Builder().putString("id",id).putString("name",name)
                .putString("owner",DownloadedPlaylist.owner(c)).putString("scope",DownloadLibraries.current(c))
                .putString("account",ChannelDownloads.key(c)).putInt("height",height).build();
        journal(c).edit().putString(id,entries.toString()).apply();
        WorkManager.getInstance(c).enqueue(new OneTimeWorkRequest.Builder(PlaylistBatch.class).setInputData(data).build());
    }
    static boolean accepts(Video v,int height){
        return v.offlineAudio==null || v.offlineAudio==TabletPolicy.audioOnly(height);
    }
    static boolean expired(long since,long now){
        return now<since || now-since>=java.util.concurrent.TimeUnit.DAYS.toMillis(1);
    }
    static boolean waiting(Context c){
        int reason=waitingMessage(c);
        return reason==R.string.ux_wait_account || reason==R.string.ux_wait_both;
    }
    public static int waitingMessage(Context c){
        if(PrivateSession.active())return 0;
        Map<String,?> entries=journal(c).getAll();
        boolean account=false,offline=false;
        for(String key:entries.keySet())if(key.endsWith(".waiting")){
            if(entries.containsKey(key+".offline"))offline=true;
            else account=true;
        }
        if(account && offline)return R.string.ux_wait_both;
        return account?R.string.ux_wait_account:offline?R.string.ux_wait_offline:0;
    }
    private Result checkWait(Context c,SharedPreferences store,String id){
        long now=System.currentTimeMillis();
        String key=id+".waiting";
        long since=store.getLong(key,now);
        if(expired(since,now)){
            clear(store,id);
            notifyUser(c,R.string.ux_batch_expired);
            return Result.failure();
        }
        boolean account=!valid(c);
        boolean waiting=store.contains(key);
        if(!account && !OfflineVideos.localOnly(c)){
            if(waiting){
                store.edit().remove(key).remove(key+".offline").apply();
                OfflineVideos.changed();
            }
            return null;
        }
        if(!waiting || store.contains(key+".offline")==account){
            SharedPreferences.Editor edit=store.edit().putLong(key,since);
            if(account)edit.remove(key+".offline");
            else edit.putBoolean(key+".offline",true);
            edit.apply();
            OfflineVideos.changed();
            notifyUser(c,account?R.string.ux_wait_account:R.string.ux_wait_offline);
        }
        return Result.retry();
    }
    private static void notifyUser(Context c,int message){
        if(!PrivateSession.active())new Handler(Looper.getMainLooper()).post(()->{
            if(!PrivateSession.active())Toast.makeText(c,message,Toast.LENGTH_LONG).show();
        });
    }
    static void clear(SharedPreferences store,String id){
        store.edit().remove(id).remove(id+".next").remove(id+".failed").remove(id+".limit").remove(id+".waiting").remove(id+".waiting.offline").apply();
        OfflineVideos.changed();
    }
    private boolean valid(Context c){
        Data d=getInputData();
        return !PrivateSession.active() && DownloadedPlaylist.owner(c).equals(d.getString("owner"))
                && DownloadLibraries.current(c).equals(d.getString("scope"))
                && ChannelDownloads.key(c).equals(d.getString("account"));
    }
    @Override public Result doWork(){
        Context c=getApplicationContext();
        Data data=getInputData();
        String id=data.getString("id"),name=data.getString("name");
        int height=data.getInt("height",720);
        SharedPreferences store=journal(c);
        boolean done=false;
        try{
            if(!store.contains(id))return Result.failure();
            Result wait=checkWait(c,store,id);
            if(wait!=null)return wait;
            JSONArray rows=new JSONArray(store.getString(id,"[]"));
            Set<String> members=new HashSet<>();
            long revision=DownloadedPlaylist.revision();
            if(name!=null)for(Video v:PlaylistSync.read(DownloadedPlaylist.data(c),name))
                if(accepts(v,height))members.add(v.videoId);
            Set<String> blocked=new HashSet<>();
            int failed=store.getInt(id+".failed",0);
            boolean limited=store.getBoolean(id+".limit",false);
            for(int i=store.getInt(id+".next",0);i<rows.length();i++){
                if(isStopped())return Result.retry();
                if(!valid(c) || OfflineVideos.localOnly(c)){
                    wait=checkWait(c,store,id);
                    if(wait!=null)return wait;
                }
                if(name!=null && revision!=DownloadedPlaylist.revision())return Result.retry();
                JSONArray entry=rows.getJSONArray(i);
                Video v=Video.fromString(entry.getString(0));
                if(v==null || !DownloadKey.valid(v.videoId) || name!=null && !members.contains(v.videoId))failed++;
                else{
                    int outcome=OfflineVideos.queueRequested(c,v,height,name,entry.optLong(1));
                    if(outcome==1){
                        limited=true;
                        if(name!=null)blocked.add(v.videoId+(TabletPolicy.audioOnly(height)?"~a":"~v"));
                    }
                    if(outcome==2)failed++;
                }
                if(i%100==99 || i+1==rows.length()){
                    wait=checkWait(c,store,id);
                    if(wait!=null)return wait;
                    if(!blocked.isEmpty()){
                        PlaylistSync.markLimited(c,name,blocked);
                        blocked.clear();
                    }
                    store.edit().putInt(id+".next",i+1).putInt(id+".failed",failed)
                            .putBoolean(id+".limit",limited).apply();
                }
            }
            String text=limited?c.getString(R.string.ux_manual_limit):failed>0?c.getString(R.string.touch_skipped_tracks,failed)
                    :c.getString(R.string.tablet_list_queued);
            new Handler(Looper.getMainLooper()).post(()->Toast.makeText(c,text,Toast.LENGTH_SHORT).show());
            done=true;
            return Result.success();
        }catch(JSONException | RuntimeException error){
            if(getRunAttemptCount()<3)return Result.retry();
            done=true;
            return Result.failure();
        }finally{
            if(done)clear(store,id);
        }
    }
}
