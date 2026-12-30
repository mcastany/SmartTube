package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.*;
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
        undo.setOnClickListener(v->root.removeView(banner));
        int delay=10000;
        if(android.os.Build.VERSION.SDK_INT>=29){
            android.view.accessibility.AccessibilityManager manager=host.getSystemService(android.view.accessibility.AccessibilityManager.class);
            if(manager!=null)delay=manager.getRecommendedTimeoutMillis(delay,
                    android.view.accessibility.AccessibilityManager.FLAG_CONTENT_CONTROLS |
                    android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT);
        }
        banner.postDelayed(()->{
            if(!banner.isAttachedToWindow())return;
            root.removeView(banner);
            if(host.isDestroyed() || host.isFinishing() || !scope.equals(DownloadLibraries.current(host)))return;
            android.content.Context app=host.getApplicationContext();
            new Thread(()->{
                for(Object item:OfflineVideos.library(app))if(item instanceof Card){
                    Card current=(Card)item, old=snapshot.get(current.key());
                    if(!scope.equals(DownloadLibraries.current(app)))return;
                    if(old!=null && old.sameVideo(current) && old.category()==current.category() &&
                            (old.active || old.downloadedAt==current.downloadedAt && old.bytes==current.bytes))current.remove(app);
                }
            },"Remove downloads").start();
        },delay);
    }
}
