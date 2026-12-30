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
    static SharedPreferences prefs(Context c){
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
        int[] labels={R.string.audio_shuffle,R.string.audio_repeat,R.string.music_sync_auto,R.string.music_sync_save,R.string.music_retry_missing};
        boolean[] state={option(host,name,"shuffle"),option(host,name,"repeat"),
                same && option(host,name,"auto"),same && option(host,name,"save"),same && option(host,name,"repair")};
        String[] items=new String[linked?5:2];
        for(int i=0;i<items.length;i++)items[i]=host.getString(labels[i]);
        float[] speeds={0,.5f,.75f,1f,1.25f,1.5f,1.75f,2f};
        long[] limits={0,256L<<20,512L<<20,1L<<30,2L<<30,5L<<30,10L<<30};
        android.widget.LinearLayout form=new android.widget.LinearLayout(host);
        form.setOrientation(android.widget.LinearLayout.VERTICAL);
        form.setPadding(32,12,32,12);
        String[] speedLabels=new String[speeds.length];
        int speedIndex=0,limitIndex=0;
        for(int i=0;i<speeds.length;i++){
            speedLabels[i]=host.getString(R.string.video_speed)+" · "+(i==0?host.getString(R.string.pad_default_cards):speeds[i]+"×");
            if(speed(host,name)==speeds[i])speedIndex=i;
        }
        android.widget.Spinner speedPicker=picker(host,form,speedLabels,speedIndex);
        String[] sizes=new String[limits.length];
        for(int i=0;i<limits.length;i++){
            sizes[i]=host.getString(R.string.music_sync_limit)+" · "+(i==0?host.getString(R.string.music_unlimited):
                    android.text.format.Formatter.formatFileSize(host,limits[i]));
            if(p.getLong("limit."+name,0)==limits[i])limitIndex=i;
        }
        android.widget.Spinner budget=picker(host,form,sizes,limitIndex);
        budget.setVisibility(linked?0:8);
        DialogInterface.OnClickListener save=(dialog,button)->{
            if(!owner.equals(scope(host)) || PrivateSession.active() || !Objects.equals(raw,DownloadedPlaylist.data(host)))return;
            SharedPreferences.Editor edit=p.edit().putBoolean("shuffle."+name,state[0]).putBoolean("repeat."+name,state[1]);
            edit.putFloat("speed."+name,speeds[speedPicker.getSelectedItemPosition()]);
            if(linked)edit.putLong("limit."+name,limits[budget.getSelectedItemPosition()])
                    .putBoolean("repair."+name,state[4]).putString("source."+name,id).putBoolean("auto."+name,state[2]).putBoolean("save."+name,state[3]);
            if(!linked || !state[2])edit.remove("pending."+name).remove("limited."+name);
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
        android.widget.CheckBox[] boxes=new android.widget.CheckBox[items.length];
        for(int i=0;i<items.length;i++){
            final int pos=i;
            android.widget.CheckBox check=boxes[i]=new android.widget.CheckBox(host);
            check.setText(items[i]);
            check.setChecked(state[i]);
            check.setOnCheckedChangeListener((box,value)->{
                state[pos]=value;
                if(pos>=3 && value)boxes[2].setChecked(true);
                if(pos==2 && !value){boxes[3].setChecked(false);boxes[4].setChecked(false);}
            });
            form.addView(check);
        }
        android.widget.Button cover=new android.widget.Button(host);
        cover.setText(R.string.music_cover_list);
        cover.setOnClickListener(v->MusicArtwork.chooseList(host,name));
        form.addView(cover);
        android.widget.ScrollView scroll=new android.widget.ScrollView(host);
        scroll.addView(form);
        AlertDialog.Builder builder=new AlertDialog.Builder(host,R.style.TabletDialog).setTitle(R.string.music_prefs)
                .setView(scroll).setPositiveButton(R.string.pad_save,save).setNegativeButton(android.R.string.cancel,null);
        if(linked){
            builder.setNeutralButton(R.string.music_sync_now,save);
            android.widget.TextView help=new android.widget.TextView(host);
            help.setText(host.getString(R.string.music_sync_help)+" "+status(host,name));
            form.addView(help);
        }
        builder.show();
    }
    private static android.widget.Spinner picker(Context c,android.widget.LinearLayout form,String[] labels,int index){
        android.widget.Spinner picker=new android.widget.Spinner(c);
        picker.setAdapter(new android.widget.ArrayAdapter<>(c,android.R.layout.simple_spinner_dropdown_item,labels));
        picker.setSelection(index);
        form.addView(picker,-1,-2);
        return picker;
    }
    static String transfer(Video v){
        return v.videoId+(Boolean.TRUE.equals(v.offlineAudio)?"~a":"~v");
    }
    static synchronized void markLimited(Context c,String name,Set<String> keys){
        SharedPreferences p=prefs(c);
        Set<String> limited=new HashSet<>(p.getStringSet("limited."+name,Collections.emptySet()));
        if(!limited.addAll(keys))return;
        p.edit().putStringSet("limited."+name,limited).apply();
        OfflineVideos.changed();
    }
    public static boolean limited(Context c,String name,Video v){
        return prefs(c).getStringSet("limited."+name,Collections.emptySet()).contains(transfer(v));
    }
    // A manual retry or another playlist can finish a shared transfer.
    static synchronized void completed(Context c,String key){
        for(Map.Entry<String,?> entry:prefs(c).getAll().entrySet()){
            if((entry.getKey().startsWith("pending.") || entry.getKey().startsWith("limited.")) && entry.getValue() instanceof Set &&
                    ((Set<?>)entry.getValue()).contains(key))
                downloaded(c,entry.getKey().substring("pending.".length()),key);
        }
    }
    public static boolean failed(Context c,String name){
        return prefs(c).getBoolean("failed."+name,false);
    }
    static synchronized void downloaded(Context c,String name,String source){
        SharedPreferences p=prefs(c);
        String key="pending."+name;
        Set<String> remaining=new LinkedHashSet<>(p.getStringSet(key,Collections.emptySet()));
        Set<String> limited=new HashSet<>(p.getStringSet("limited."+name,Collections.emptySet()));
        remaining.remove(source);
        limited.remove(source);
        p.edit().putStringSet(key,remaining).putStringSet("limited."+name,limited).apply();
    }
    // Cache one ledger per playlist revision. All transfer mutations run under OfflineVideos.jobs.
    static final class Budget {
        final Map<String,Long> sizes=new HashMap<>();
        long total;
        void set(String key,long bytes){
            Long old=sizes.put(key,Math.max(0,bytes));
            total+=Math.max(0,bytes)-(old==null?0:old);
        }
        long remaining(long limit,String replacing){
            Long reserved=sizes.get(replacing);
            return Math.max(0,limit-(total-(reserved==null?0:reserved)));
        }
    }
    private static final Map<String,Budget> budgets=new LinkedHashMap<>();
    private static String budgetOwner;
    private static long budgetRevision=-1;
    static synchronized void invalidateBudgets(){budgets.clear();}
    static synchronized void resize(String key,long bytes){
        for(Budget b:budgets.values())if(b.sizes.containsKey(key))b.set(key,bytes);
    }
    private static synchronized Budget budget(Context c,String name){
        String owner=scope(c);
        long revision=DownloadedPlaylist.revision();
        if(!owner.equals(budgetOwner) || revision!=budgetRevision){
            budgets.clear();budgetOwner=owner;budgetRevision=revision;
        }
        Budget b=budgets.get(name);
        if(b!=null)return b;
        b=new Budget();
        for(Video v:read(DownloadedPlaylist.data(c),name)){
            String file=OfflineVideos.playlistFile(c,v);
            String key=file==null?DownloadKey.forFormat(c,v.videoId,
                    Boolean.TRUE.equals(v.offlineAudio)?TabletPolicy.AUDIO_BEST:720)+".mp4":file;
            if(!b.sizes.containsKey(key))b.set(key,file==null?OfflineVideos.reservation(c,key):DownloadStorage.file(c,file).length());
        }
        if(budgets.size()>=16)budgets.remove(budgets.keySet().iterator().next());
        budgets.put(name,b);
        return b;
    }
    static boolean fits(Context c,String name,long bytes){return fits(c,name,null,bytes);}
    static synchronized boolean fits(Context c,String name,String key,long bytes){
        long limit=prefs(c).getLong("limit."+name,0);
        if(limit<=0)return true;
        Budget ledger=budget(c,name);
        if(key!=null && !ledger.sizes.containsKey(key))ledger.set(key,OfflineVideos.reservation(c,key));
        return Math.max(1,bytes)<=ledger.remaining(limit,key);
    }
    public static synchronized long remaining(Context c,String name){
        long limit=prefs(c).getLong("limit."+name,0);
        return limit<=0?-1:budget(c,name).remaining(limit,null);
    }
    static void setSpeed(Context c,String name,float value){
        if(name!=null)prefs(c).edit().putFloat("speed."+name,value).apply();
    }
    static float speed(Context c,String name){return name==null?0:prefs(c).getFloat("speed."+name,0);}
    public static String status(Context c,String name){
        return status(c,name,false);
    }
    public static String status(Context c,String name,boolean complete){
        SharedPreferences p=prefs(c);
        long when=p.getLong("time."+name,0);
        String message=p.getBoolean("failed."+name,false)?c.getString(R.string.music_sync_failed):
                !complete && !p.getStringSet("pending."+name,Collections.emptySet()).isEmpty()?c.getString(R.string.music_sync_wait):"";
        if(when>0)message+=(message.isEmpty()?"":" · ")+c.getString(R.string.music_sync_time,
                java.text.DateFormat.getDateTimeInstance(3,3).format(new Date(when)));
        return message;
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
    private static final Object syncLock=new Object();
    @Override public Result doWork(){
        synchronized(syncLock){return sync();}
    }
    private Result sync(){
        Context c=getApplicationContext();
        String name=getInputData().getString("name"),id=getInputData().getString("source");
        if(id==null || name==null || !allowed(c,name,id))return Result.success();
        if(!OfflineVideos.wifiConnected(c))return Result.retry();
        SharedPreferences state=prefs(c);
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
            if(cancelled.call())return allowed(c,name,id)?Result.retry():Result.success();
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
            if(cancelled.call())return allowed(c,name,id)?Result.retry():Result.success();
            // Journal the intended transfers before replacing the snapshot. Retry even if the
            // list has not changed since a previous worker was interrupted.
            Set<String> pending=new LinkedHashSet<>(state.getStringSet("pending."+name,Collections.emptySet()));
            if(option(c,name,"save"))for(Video v:added)pending.add(transfer(v));
            boolean repair=option(c,name,"repair");
            if(!repair && !option(c,name,"save"))pending.clear();
            Set<String> members=new HashSet<>();
            for(Video v:fresh){
                members.add(transfer(v));
                if(pending.contains(v.videoId))pending.add(transfer(v));
                String file=OfflineVideos.playlistFile(c,v);
                if(file!=null){
                    pending.remove(transfer(v));
                }else if(repair)pending.add(transfer(v));
            }
            pending.retainAll(members);
            if(cancelled.call())return allowed(c,name,id)?Result.retry():Result.success();
            if(!state.edit().putStringSet("pending."+name,new LinkedHashSet<>(pending)).commit())return Result.retry();
            if(!DownloadedPlaylist.save(c,owner,name,fresh,raw,name,false))return Result.retry();
            Set<String> attempted=new HashSet<>(),limited=new HashSet<>();
            boolean rejected=false;
            for(Video v:fresh){
                if(!pending.contains(transfer(v)) || !attempted.add(transfer(v)))continue;
                if(cancelled.call())return allowed(c,name,id)?Result.retry():Result.success();
                int height=Boolean.TRUE.equals(v.offlineAudio)?(TabletPolicy.audioOnly(preset)?preset:TabletPolicy.AUDIO_BEST):
                        (TabletPolicy.audioOnly(quality)?720:quality);
                long estimate=TabletPolicy.estimateBytes(v.getDurationMs()/1000,height);
                int result=OfflineVideos.queuePlaylistTrack(c,v,height,name,estimate);
                if(result==1)limited.add(transfer(v));
                if(result==2)rejected=true;
                if(OfflineVideos.savedTrack(c,v))downloaded(c,name,transfer(v));
            }
            if(!allowed(c,name,id))return Result.success();
            if(rejected){
                if(getRunAttemptCount()<3)return Result.retry();
                throw new java.io.IOException("Could not queue transfers");
            }
            state.edit().putLong("time."+name,System.currentTimeMillis()).remove("failed."+name)
                    .putStringSet("limited."+name,limited).apply();
            int feedback=!limited.isEmpty()?R.string.ux_limit:
                    state.getStringSet("pending."+name,Collections.emptySet()).isEmpty()
                    ?R.string.music_sync_done:R.string.ux_pending;
            OfflineVideos.changed();
            if(getInputData().getBoolean("once",false))new android.os.Handler(android.os.Looper.getMainLooper())
                    .post(()->Toast.makeText(c,feedback,Toast.LENGTH_SHORT).show());
            return Result.success();
        }catch(Exception failure){
            if(allowed(c,name,id)){
                state.edit().putBoolean("failed."+name,true).apply();
                OfflineVideos.changed();
            }
            if(getRunAttemptCount()<2)return Result.retry();
            if(getInputData().getBoolean("once",false) && allowed(c,name,id))
                new android.os.Handler(android.os.Looper.getMainLooper()).post(()->Toast.makeText(c,R.string.tablet_list_error,Toast.LENGTH_LONG).show());
            return Result.failure();
        }
    }
}
