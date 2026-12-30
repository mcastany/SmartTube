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
                .putInt("index",index).putLong("position",position);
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
    public static void resume(Context c) {
        if (!available(c)) return;
        SharedPreferences p=prefs(c);
        ArrayList<String> files=read(c,p.getString("last",null));
        if (files.isEmpty()) files.add(p.getString("file",""));
        int start=Math.max(0,p.getInt("index",0));
        for (int i=0;i<files.size();i++) {
            int target=(start+i)%files.size();
            String key=files.get(target);
            if (!DownloadKey.validFile(key) || !DownloadLibraries.visible(c,key) || !DownloadStorage.file(c,key).isFile()) continue;
            c.startActivity(new Intent(c,OfflinePlayer.class).putExtra("queueScope",scope(c)).putExtra("file",key).putExtra("queueIndex",target)
                    .putExtra("queueToken",p.getString("last",null)).putExtra("originalToken",p.getString("original",null))
                    .putExtra("startMs",i==0 ? p.getLong("position",0):0L)
                    .putExtra("shuffleQueue",p.getBoolean("shuffleQueue",false)).putExtra("repeatQueue",p.getBoolean("repeatQueue",false)));
            return;
        }
        prefs(c).edit().remove("file").apply();
        android.widget.Toast.makeText(c,com.liskovsoft.smartyoutubetv2.common.R.string.tablet_unavailable,0).show();
    }
    private ListeningQueue() {}
}
