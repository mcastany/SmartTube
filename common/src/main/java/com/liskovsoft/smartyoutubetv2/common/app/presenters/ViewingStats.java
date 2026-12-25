package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;

/** Local wall-clock viewing time. Store only aggregates, never titles or video IDs. */
public final class ViewingStats {
    private String account;
    private long started;
    private static String key(Context context) {
        return AppPrefs.instance(context).tabletAccountKey("viewing_stats");
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("tablet_stats",0);
    }

    public static boolean enabled(Context context) {
        return prefs(context).getBoolean(key(context)+"_enabled",false);
    }

    public static void enabled(Context context,boolean enabled) {
        prefs(context).edit().putBoolean(key(context)+"_enabled",enabled).apply();
    }

    public static long total(Context context) { return prefs(context).getLong(key(context),0); }
    public static int completed(Context context) { return prefs(context).getInt(key(context)+"_completed",0); }

    public static void clear(Context context) {
        prefs(context).edit().remove(key(context)).remove(key(context)+"_completed")
                .putLong(key(context)+"_reset",SystemClock.elapsedRealtime()).apply();
    }

    public void start(Context context,boolean restricted) {
        if (restricted || !enabled(context)) { account = null; return; }
        if (account == null) {
            account = key(context);
            started = SystemClock.elapsedRealtime();
        }
    }

    public void stop(Context context,boolean restricted,boolean ended) {
        String owner = account;
        account = null;
        if (owner == null || restricted || !enabled(context) || !owner.equals(key(context))) return;
        long now = SystemClock.elapsedRealtime();
        long reset = prefs(context).getLong(owner+"_reset",0);
        long elapsed = now - Math.max(started,reset <= now ? reset : 0);
        SharedPreferences.Editor edit = prefs(context).edit().putLong(owner,total(context)+Math.max(0,elapsed));
        if (ended) edit.putInt(owner+"_completed",completed(context)+1);
        edit.apply();
    }
}
