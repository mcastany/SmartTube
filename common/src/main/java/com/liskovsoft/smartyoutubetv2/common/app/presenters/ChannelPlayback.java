package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import android.content.SharedPreferences;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Explicit playback defaults, isolated from automatic speed history. */
public final class ChannelPlayback {
    public static final int[] HEIGHTS = {0,360,720,1080,2160};
    public static final int[] SPEEDS = {0,50,75,100,110,125,150,175,200};
    public static final int[] INTROS = {0,5,10,15,20,30,45,60,90,120};
    public static final ChannelPlayback NONE = new ChannelPlayback(0,0,0,0);
    public final int height, speed, intro, normalization;

    public ChannelPlayback(int height,int speed,int intro,int normalization) {
        this.height = valid(HEIGHTS,height);
        this.speed = valid(SPEEDS,speed);
        this.intro = valid(INTROS,intro);
        this.normalization = normalization == 1 || normalization == 2 ? normalization : 0;
    }

    private static int valid(int[] values,int value) {
        for (int candidate : values) if (value == candidate) return value;
        return 0;
    }

    public FormatItem format() {
        switch (height) {
            case 360: return FormatItem.VIDEO_SD_AVC_30;
            case 720: return FormatItem.VIDEO_HD_AVC_30;
            case 1080: return FormatItem.VIDEO_FHD_AVC_60;
            case 2160: return FormatItem.VIDEO_4K_VP9_60;
            default: return null;
        }
    }

    public boolean normalize(boolean global) {
        return normalization == 0 ? global : normalization == 1;
    }

    public long introPosition(long duration,long position,boolean targeted,boolean live,boolean shorts) {
        long skip = intro * 1000L;
        return !targeted && !live && !shorts && position >= 0 && position < 1500 &&
                duration >= skip + 10000 ? skip : 0;
    }

    public static String owner(Context context) {
        return AppPrefs.instance(context).tabletAccountKey("channel_playback");
    }

    public static ChannelPlayback read(Context context,String id) {
        if (id == null || id.isEmpty() || !"app.smarttube.fdroid".equals(context.getPackageName())) return NONE;
        return load(context.getSharedPreferences(owner(context),0),id);
    }

    public static ChannelPlayback load(SharedPreferences prefs,String id) {
        if (!prefs.contains("name:"+id)) return NONE;
        return new ChannelPlayback(prefs.getInt("height:"+id,0),prefs.getInt("speed:"+id,0),
                prefs.getInt("intro:"+id,0),prefs.getInt("normalize:"+id,0));
    }

    public static List<String> channels(SharedPreferences prefs) {
        List<String> ids = new ArrayList<>();
        for (String key : prefs.getAll().keySet()) if (key.startsWith("name:")) ids.add(key.substring(5));
        Collections.sort(ids,(a,b) -> prefs.getString("name:"+a,a).compareToIgnoreCase(prefs.getString("name:"+b,b)));
        return ids;
    }

    public void save(SharedPreferences prefs,String id,String name) {
        SharedPreferences.Editor editor = prefs.edit();
        if (height == 0 && speed == 0 && intro == 0 && normalization == 0) {
            editor.remove("name:"+id).remove("height:"+id).remove("speed:"+id)
                    .remove("intro:"+id).remove("normalize:"+id);
        } else {
            editor.putString("name:"+id,name == null || name.isEmpty() ? id : name)
                    .putInt("height:"+id,height).putInt("speed:"+id,speed)
                    .putInt("intro:"+id,intro).putInt("normalize:"+id,normalization);
        }
        editor.apply();
    }
}
