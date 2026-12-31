package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.util.*;
import org.json.JSONArray;

/** Small launch tokens keep long queues out of Binder, notifications and saved instance state. */
public final class ListeningQueue {
    private static final Map<String,List<String>> memory=new LinkedHashMap<>();
    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("listening."+LocalHistory.owner(c)+"."+DownloadLibraries.current(c),0);
    }
    static String scope(Context c){
        return LocalHistory.owner(c)+"."+DownloadLibraries.current(c);
    }
    static synchronized String store(Context c,List<String> files,boolean privateSession) {
        String token=UUID.randomUUID().toString();
        if (privateSession || !LocalHistory.allowed(c)) {
            memory.put(scope(c)+"."+token,new ArrayList<>(files));
            while(memory.size()>6) memory.remove(memory.keySet().iterator().next());
        } else {
            SharedPreferences p=prefs(c);
            int slot=(p.getInt("slot",0)+1)%8;
            String old=p.getString("slot"+slot,null);
            SharedPreferences.Editor edit=p.edit();
            if(old!=null && (old.equals(p.getString("last",null)) || old.equals(p.getString("original",null)))){
                for(int i=1;i<8;i++){
                    int next=(slot+i)%8;
                    String entry=p.getString("slot"+next,null);
                    if(entry==null || !entry.equals(p.getString("last",null)) && !entry.equals(p.getString("original",null))){
                        old=entry;slot=next;break;
                    }
                }
            }
            if(old!=null)edit.remove(old);
            edit.putInt("slot",slot).putString("slot"+slot,token).putString(token,new JSONArray(files).toString()).apply();
        }
        return token;
    }
    static synchronized ArrayList<String> read(Context c,String token) {
        if (token==null) return new ArrayList<>();
        List<String> temporary=memory.get(scope(c)+"."+token);
        if(temporary!=null)return new ArrayList<>(temporary);
        ArrayList<String> files=new ArrayList<>();
        try {
            JSONArray array=new JSONArray(prefs(c).getString(token,"[]"));
            for(int i=0;i<array.length();i++) {
                String name=array.optString(i);
                if (DownloadKey.validFile(name)) files.add(name);
            }
        } catch(org.json.JSONException ignored) {}
        return files;
    }
    public static Intent attach(Context c,Intent intent,List<String> files,List<String> original) {
        boolean secret=PrivateSession.active() || intent.getBooleanExtra("privateQueue",false);
        if (original!=null) intent.putExtra("originalToken",store(c,original,secret));
        return intent.putExtra("queueScope",scope(c)).putExtra("queueToken",store(c,files,secret));
    }
    static void remember(Context c,Intent intent,String file,int index,long position) {
        if (!LocalHistory.allowed(c) || PrivateSession.active() || intent.getBooleanExtra("privateQueue",false)) return;
        SharedPreferences.Editor edit=prefs(c).edit().putString("last",intent.getStringExtra("queueToken"))
                .putString("original",intent.getStringExtra("originalToken")).putString("file",file)
                .putString("offlinePlaylist",intent.getStringExtra("offlinePlaylist"))
                .putLong("savedAt",System.currentTimeMillis()).putInt("shuffleAnchor",intent.getIntExtra("shuffleAnchor",0)).putInt("index",index).putLong("position",position).putFloat("playlistSpeed",intent.getFloatExtra("playlistSpeed",0));
        for(String flag:new String[]{"repeatQueue","shuffleQueue"}) edit.putBoolean(flag,intent.getBooleanExtra(flag,false));
        edit.apply();
    }
    static void clear(Context c) {
        prefs(c).edit().clear().apply();
        AudioLibrary.stats(c).edit().clear().apply();
    }
    public static boolean available(Context c) {
        return LocalHistory.allowed(c) && !PrivateSession.active() && prefs(c).contains("file");
    }
    static boolean playable(Context c,String key){
        return DownloadKey.validFile(key) && DownloadLibraries.visible(c,key) && DownloadStorage.file(c,key).isFile();
    }
    static int occurrence(List<String> files,int index){
        return Collections.frequency(files.subList(0,index),files.get(index));
    }

    // Equal filenames have no distinct IDs. Reserve the original occurrence of
    // the pinned first song, then pair remaining copies in their queue order.
    static int originalIndex(List<String> shuffled,int index,List<String> original,int anchor){
        String key=shuffled.get(index);
        int nth=occurrence(shuffled,index);
        if(key.equals(shuffled.get(0))){
            if(index==0)nth=anchor;
            else if(nth<=anchor)nth--;
        }
        for(int i=0;i<original.size();i++)if(key.equals(original.get(i)) && nth--==0)return i;
        return original.indexOf(key);
    }

    static int prune(Context c,List<String> files,int start){
        int next=0;
        for(int i=files.size()-1;i>=0;i--){
            if(!playable(c,files.get(i)))files.remove(i);
            else if(i<start)next++;
        }
        return next<files.size()?next:0;
    }
    static long resumePosition(Context c,SharedPreferences queue,String file){
        if(!file.equals(queue.getString("file",null)))return 0;
        SharedPreferences progress=DownloadLibraries.state(c,DownloadLibraries.current(c));
        long saved=queue.getLong("savedAt",0);
        if(progress.getLong(file+".playedAt",0)>=saved && progress.contains(file+".playedAt"))
            return OfflinePlayer.resumeAfterHandoff(progress,file,-1);
        return queue.getLong("position",0);
    }
    public static void resume(Context c) {
        if (!available(c)) return;
        SharedPreferences p=prefs(c);
        ArrayList<String> files=read(c,p.getString("last",null));
        if (files.isEmpty()) files.add(p.getString("file",""));
        int start=Math.max(0,p.getInt("index",0));
        int target=prune(c,files,start);
        if(!files.isEmpty()){
            String key=files.get(target);
            ArrayList<String> original=read(c,p.getString("original",null));
            prune(c,original,0);
            boolean shuffle=p.getBoolean("shuffleQueue",false) && !original.isEmpty();
            c.startActivity(attach(c,new Intent(c,OfflinePlayer.class).putExtra("file",key).putExtra("queueIndex",target)
                    .putExtra("resumeQueue",true).putExtra("startMs",resumePosition(c,p,key))
                    .putExtra("offlinePlaylist",p.getString("offlinePlaylist",null))
                    .putExtra("shuffleAnchor",p.getInt("shuffleAnchor",0))
                    .putExtra("playlistSpeed",p.getFloat("playlistSpeed",0))
                    .putExtra("shuffleQueue",shuffle).putExtra("repeatQueue",p.getBoolean("repeatQueue",false)),files,shuffle?original:null));
            return;
        }
        prefs(c).edit().remove("file").apply();
        android.widget.Toast.makeText(c,com.liskovsoft.smartyoutubetv2.common.R.string.tablet_unavailable,0).show();
    }
    private ListeningQueue() {}
}
