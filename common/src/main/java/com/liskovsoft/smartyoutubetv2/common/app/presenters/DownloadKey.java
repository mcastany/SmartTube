package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import android.content.SharedPreferences;

/** Separate local keys from network video IDs. Existing ID.mp4 files stay where they are. */
public final class DownloadKey {
    private DownloadKey() {}
    static boolean valid(String key) {
        return key != null && key.matches("[a-zA-Z0-9_-]+(?:~[av])?");
    }
    static boolean validFile(String name) {
        return name != null && name.endsWith(".mp4") && valid(name.substring(0,name.length()-4));
    }
    public static String source(String key) {
        if (key.endsWith(".mp4")) key = key.substring(0,key.length()-4);
        int suffix = key.indexOf('~');
        return suffix < 0 ? key : key.substring(0,suffix);
    }

    static String forFormat(Context context,String id,int quality) {
        SharedPreferences prefs = context.getSharedPreferences("offline",0);
        boolean audio = TabletPolicy.audioOnly(quality);
        boolean legacyAudio = prefs.getBoolean(id+".mp4.audioOnly",false)
                || (context.getSharedPreferences("offline_pending",0).contains(id)
                && TabletPolicy.audioOnly(prefs.getInt(id+".quality",720)));
        if (audio) return legacyAudio ? id : id+"~a";
        if (legacyAudio || prefs.contains(id+"~v.mp4.volume") ||
                DownloadStorage.file(context,id+"~v.mp4").isFile()) return id+"~v";
        return id;
    }

    static boolean exists(Context context,String key) {
        return valid(key) && DownloadLibraries.visible(context,key+".mp4") &&
                DownloadStorage.file(context,key+".mp4").isFile();
    }

    /** Prefer video on screen, audio in the car. Never cross a library boundary. */
    static String preferred(Context context,String id,boolean audio) {
        if (!valid(id)) return null;
        if (id.contains("~")) return exists(context,id) ? id+".mp4" : null;
        if (audio && exists(context,id+"~a")) return id+"~a.mp4";
        if (!audio && exists(context,id+"~v")) return id+"~v.mp4";
        if (exists(context,id)) return id+".mp4";
        String alternate = id+(audio ? "~v" : "~a");
        return exists(context,alternate) ? alternate+".mp4" : null;
    }
}
