package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import java.util.Calendar;
import java.util.Map;
import java.util.LinkedHashMap;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;

/** Local wall-clock viewing time. Store only aggregates, never titles or video IDs. */
public final class ViewingStats {
    private String account;
    private long started;
    private boolean daily;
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

    public static boolean calendarEnabled(Context context) {
        return prefs(context).getBoolean(key(context)+"_calendar",false);
    }

    public static void calendarEnabled(Context context,boolean on) {
        prefs(context).edit().putBoolean(key(context)+"_calendar",on).apply();
    }

    static int day(Calendar date) {
        return date.get(Calendar.YEAR)*10000+(date.get(Calendar.MONTH)+1)*100+date.get(Calendar.DAY_OF_MONTH);
    }

    static Map<Integer,Long> split(Calendar end,long elapsed) {
        Map<Integer,Long> parts = new LinkedHashMap<>();
        Calendar cursor = (Calendar)end.clone();
        while (elapsed > 0 && parts.size()<366) {
            long until = cursor.getTimeInMillis();
            cursor.setTimeInMillis(until-1);
            int key = day(cursor);
            cursor.set(Calendar.HOUR_OF_DAY,0);
            cursor.set(Calendar.MINUTE,0);
            cursor.set(Calendar.SECOND,0);
            cursor.set(Calendar.MILLISECOND,0);
            long portion = Math.min(elapsed,until-cursor.getTimeInMillis());
            if (portion <= 0) break;
            parts.put(key,portion);
            elapsed -= portion;
        }
        return parts;
    }

    public static long time(Context context,Calendar date) {
        return prefs(context).getLong(key(context)+"_day_"+day(date),0);
    }

    public static int count(Context context,Calendar date) {
        return prefs(context).getInt(key(context)+"_end_"+day(date),0);
    }

    public static synchronized void clear(Context context) {
        String owner = key(context);
        SharedPreferences.Editor edit = prefs(context).edit();
        for (String id : prefs(context).getAll().keySet())
            if (id.startsWith(owner+"_day_") || id.startsWith(owner+"_end_")) edit.remove(id);
        edit.remove(owner).remove(owner+"_completed")
                .putLong(key(context)+"_reset",SystemClock.elapsedRealtime()).apply();
    }

    public void start(Context context,boolean restricted) {
        if (PrivateSession.active() || restricted || !enabled(context)) { account = null; return; }
        if (account == null) {
            account = key(context);
            started = SystemClock.elapsedRealtime();
            daily = calendarEnabled(context);
        }
    }

    public void stop(Context context,boolean restricted,boolean ended) {
        String owner = account;
        account = null;
        if (owner == null || PrivateSession.active() || restricted || !enabled(context) || !owner.equals(key(context))) return;
        long now = SystemClock.elapsedRealtime();
        long reset = prefs(context).getLong(owner+"_reset",0);
        long elapsed = now - Math.max(started,reset <= now ? reset : 0);
        synchronized (ViewingStats.class) {
            SharedPreferences store = prefs(context);
            SharedPreferences.Editor edit = store.edit().putLong(owner,store.getLong(owner,0)+Math.max(0,elapsed));
            if (ended) edit.putInt(owner+"_completed",store.getInt(owner+"_completed",0)+1);
            if (daily && store.getBoolean(owner+"_calendar",false)) {
                Calendar end = Calendar.getInstance();
                for (Map.Entry<Integer,Long> entry : split(end,elapsed).entrySet()) {
                    String id = owner+"_day_"+entry.getKey();
                    edit.putLong(id,store.getLong(id,0)+entry.getValue());
                }
                String id = owner+"_end_"+day(end);
                if (ended) edit.putInt(id,store.getInt(id,0)+1);
            }
            edit.apply();
        }
    }
}
