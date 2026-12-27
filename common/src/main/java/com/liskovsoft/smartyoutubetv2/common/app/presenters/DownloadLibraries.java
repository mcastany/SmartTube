package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import android.content.SharedPreferences;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** File membership is distinct from device-wide transfer rules and from per-library watch state. */
public final class DownloadLibraries {
    static final String SHARED = "offline";
    private static final String PERSONAL = "personal_profiles";

    private static SharedPreferences index(Context context) {
        return context.getSharedPreferences("download_libraries",0);
    }

    public static String current(Context context) {
        Set<String> profiles = index(context).getStringSet(PERSONAL,Collections.emptySet());
        if (profiles.isEmpty()) return SHARED;
        String key = AppPrefs.instance(context).tabletAccountKey("offline");
        return profiles.contains(key) ? key : SHARED;
    }

    public static boolean personal(Context context) {
        return !SHARED.equals(current(context));
    }

    static void select(Context context,boolean personal) {
        SharedPreferences prefs = index(context);
        String key = AppPrefs.instance(context).tabletAccountKey("offline");
        Set<String> profiles = new HashSet<>(prefs.getStringSet(PERSONAL,Collections.emptySet()));
        if (personal) profiles.add(key); else profiles.remove(key);
        prefs.edit().putStringSet(PERSONAL,profiles).apply();
    }

    static SharedPreferences state(Context context,String scope) {
        return context.getSharedPreferences(scope,0);
    }

    private static Set<String> members(Context context,String name) {
        // Files downloaded before separate libraries were introduced remain shared.
        return index(context).getStringSet(name,Collections.singleton(SHARED));
    }

    static boolean visible(Context context,String name,String scope) {
        return members(context,name).contains(scope);
    }

    static boolean visible(Context context,String name) {
        return visible(context,name,current(context));
    }

    static void claim(Context context,String name,String scope,boolean existing) {
        Set<String> selected = existing ? new HashSet<>(members(context,name)) : new HashSet<>();
        selected.add(scope);
        index(context).edit().putStringSet(name,selected).apply();
    }

    static boolean otherCopies(Context context,String name,String scope) {
        Set<String> owners = members(context,name);
        return owners.size() > 1 || !owners.contains(scope);
    }

    static void forget(Context context,String name,String scope) {
        Set<String> owners = new HashSet<>(members(context,name));
        if (!owners.remove(scope)) return;
        SharedPreferences.Editor editor = index(context).edit();
        if (owners.isEmpty()) editor.remove(name); else editor.putStringSet(name,owners);
        editor.apply();
        state(context,scope).edit().remove(name+".position").remove(name+".playedAt").remove(name+".durationMs").remove(name+".completed").remove(name+".keep").apply();
    }

    static boolean shared(Context context,String name) {
        return visible(context,name,SHARED);
    }
}
