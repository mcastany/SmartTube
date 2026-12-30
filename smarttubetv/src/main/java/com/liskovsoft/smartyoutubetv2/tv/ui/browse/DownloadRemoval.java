package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.*;
import android.content.Context;
import android.content.SharedPreferences;
import androidx.work.*;
import org.json.*;
import java.util.concurrent.TimeUnit;
import android.text.format.Formatter;
import android.view.Gravity;
import android.widget.*;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.*;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.Card;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.util.*;

public final class DownloadRemoval {
    private DownloadRemoval(){}
    public static void storage(Activity host){
        new Thread(()->{
            long[] bytes=OfflineVideos.breakdown(host.getApplicationContext());
            Object[] values=new Object[bytes.length];
            for(int i=0;i<bytes.length;i++)values[i]=Formatter.formatFileSize(host,bytes[i]);
            host.runOnUiThread(()->{
                if(!host.isFinishing() && !host.isDestroyed())new AlertDialog.Builder(host,R.style.TabletDialog)
                        .setTitle(R.string.music_storage).setMessage(host.getString(R.string.music_details_storage,values))
                        .setPositiveButton(android.R.string.ok,null).show();
            });
        },"Download sizes").start();
    }
    public static void confirm(Activity host,Collection<Card> rows,boolean all,Runnable done){
        Map<String,Card> snapshot=new LinkedHashMap<>();
        long bytes=0;
        int audio=0;
        for(Card c:rows)if(snapshot.put(c.key(),c)==null){bytes+=c.bytes;if(c.audioOnly)audio++;}
        if(snapshot.isEmpty())return;
        String scope=DownloadLibraries.current(host);
        String detail=host.getString(R.string.music_delete_detail,audio,snapshot.size()-audio,Formatter.formatFileSize(host,bytes));
        if(all)detail+="\n"+host.getString(R.string.touch_erase_detail);
        else if(snapshot.size()==1)detail=snapshot.values().iterator().next().title+"\n"+detail;
        new AlertDialog.Builder(host,R.style.TabletDialog)
                .setTitle(host.getString(all?R.string.touch_erase_confirm:R.string.tablet_delete_many,snapshot.size()))
                .setMessage(detail).setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(all?R.string.touch_erase_all:R.string.tablet_delete,(d,w)->{
                    if(!scope.equals(DownloadLibraries.current(host)))return;
                    if(done!=null)done.run();
                    defer(host,scope,snapshot);
                }).show();
    }
    private static void defer(Activity host,String scope,Map<String,Card> snapshot){
        FrameLayout root=host.findViewById(android.R.id.content);
        LinearLayout banner=new LinearLayout(host);
        banner.setBackgroundColor(0xff242429);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        TextView message=new TextView(host);
        message.setTextColor(0xffffffff);
        message.setText(host.getString(R.string.music_pending_delete,snapshot.size()));
        message.setAccessibilityLiveRegion(1);
        banner.addView(message,new LinearLayout.LayoutParams(0,-2,1));
        Button undo=new Button(host);
        undo.setText(R.string.pad_undo_reset);
        banner.addView(undo);
        FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
        params.bottomMargin=(int)(80*host.getResources().getDisplayMetrics().density);
        root.addView(banner,params);
        int delay=10000;
        if(android.os.Build.VERSION.SDK_INT>=29){
            android.view.accessibility.AccessibilityManager manager=host.getSystemService(android.view.accessibility.AccessibilityManager.class);
            if(manager!=null)delay=manager.getRecommendedTimeoutMillis(delay,
                    android.view.accessibility.AccessibilityManager.FLAG_CONTENT_CONTROLS |
                    android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT);
        }
        Context app=host.getApplicationContext();
        String id=UUID.randomUUID().toString();
        JSONArray entries=new JSONArray();
        for(Card c:snapshot.values())entries.put(new JSONArray().put(c.key()).put(c.category()).put(c.downloadedAt).put(c.bytes).put(c.transferId));
        SharedPreferences store=app.getSharedPreferences("pending_removals",0);
        store.edit().putString(id,entries.toString()).apply();
        Data input=new Data.Builder().putString("batch",id).putString("scope",scope)
                .putString("account",LocalHistory.owner(host)).build();
        OneTimeWorkRequest request=new OneTimeWorkRequest.Builder(Remove.class).setInputData(input)
                .setInitialDelay(delay,TimeUnit.MILLISECONDS).build();
        WorkManager.getInstance(app).enqueue(request);
        undo.setOnClickListener(v->{
            store.edit().remove(id).apply();
            WorkManager.getInstance(app).cancelWorkById(request.getId());
            root.removeView(banner);
        });
        banner.postDelayed(()->root.removeView(banner),delay);
    }

    /** WorkManager keeps the user's confirmation alive after the screen closes. */
    public static final class Remove extends Worker {
        public Remove(Context c,WorkerParameters params){super(c,params);}
        @Override public Result doWork(){
            Context app=getApplicationContext();
            String id=getInputData().getString("batch");
            String scope=getInputData().getString("scope");
            String account=getInputData().getString("account");
            SharedPreferences store=app.getSharedPreferences("pending_removals",0);
            try{
                JSONArray entries=new JSONArray(store.getString(id,"[]"));
                Map<String,JSONArray> confirmed=new HashMap<>();
                for(int i=0;i<entries.length();i++){
                    JSONArray entry=entries.getJSONArray(i);
                    confirmed.put(entry.getString(0),entry);
                }
                int removed=0;
                if(!confirmed.isEmpty())for(Object item:OfflineVideos.library(app))if(item instanceof Card){
                    if(isStopped())return Result.retry();
                    if(!store.contains(id) || !scope.equals(DownloadLibraries.current(app)) ||
                            !account.equals(LocalHistory.owner(app)))break;
                    Card current=(Card)item;
                    JSONArray entry=confirmed.get(current.key());
                    if(entry!=null && current.removeConfirmed(app,entry.optString(4,""),entry.getInt(1),
                            entry.getLong(2),entry.getLong(3)))removed++;
                }
                if(store.contains(id) && scope.equals(DownloadLibraries.current(app)) && account.equals(LocalHistory.owner(app))){
                    String result=app.getString(R.string.ux_removed,removed,confirmed.size());
                    new android.os.Handler(android.os.Looper.getMainLooper()).post(()->Toast.makeText(app,result,Toast.LENGTH_SHORT).show());
                }
            }catch(JSONException invalid){store.edit().remove(id).apply();return Result.failure();}
            store.edit().remove(id).apply();
            return Result.success();
        }
    }
}
