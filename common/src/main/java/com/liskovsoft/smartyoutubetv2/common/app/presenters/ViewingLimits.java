package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;
import com.google.android.exoplayer2.Player;
import com.liskovsoft.smartyoutubetv2.common.R;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** One device clock shared by online, floating and offline playback. Called on the player UI thread. */
public final class ViewingLimits {
    private static ViewingLimits instance;
    private final Context app;
    private final SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<Player> playing = Collections.newSetFromMap(new WeakHashMap<>());
    private final Runnable tick = this::check;
    private long started = -1, lastMessage = -1;
    private boolean checking;

    ViewingLimits(Context context) {
        app = context.getApplicationContext();
        prefs = app.getSharedPreferences("tablet_viewing_limits",0);
    }

    public static ViewingLimits get(Context context) {
        if (instance == null) instance = new ViewingLimits(context);
        return instance;
    }

    public int minutes() { return prefs.getInt("minutes",0); }
    public int start() { return prefs.getInt("start",0); }
    public int end() { return prefs.getInt("end",0); }

    public void configure(int minutes,int start,int end) {
        if (minutes < 0 || minutes > 1440 || start < 0 || start >= 1440 || end < 0 || end >= 1440)
            throw new IllegalArgumentException();
        account();
        SharedPreferences.Editor change = prefs.edit().putInt("minutes",minutes).putInt("start",start).putInt("end",end);
        if (minutes == 0) change.remove("day").remove("used");
        change.apply();
        check();
    }

    static boolean quiet(int now,int start,int end) {
        return start < end ? now >= start && now < end : start > end && (now >= start || now < end);
    }

    static int day(Calendar local) {
        return local.get(Calendar.YEAR)*1000 + local.get(Calendar.DAY_OF_YEAR);
    }

    static long elapsedToday(Calendar local,long elapsed) {
        Calendar midnight = (Calendar)local.clone();
        midnight.set(Calendar.HOUR_OF_DAY,0);
        midnight.set(Calendar.MINUTE,0);
        midnight.set(Calendar.SECOND,0);
        midnight.set(Calendar.MILLISECOND,0);
        return Math.max(0,Math.min(elapsed,local.getTimeInMillis()-midnight.getTimeInMillis()));
    }

    private long used(Calendar now) {
        return prefs.getInt("day",-1) == day(now) ? prefs.getLong("used",0) : 0;
    }

    private void account() {
        long then = started;
        started = -1;
        if (then < 0 || minutes() == 0) return;
        Calendar now = Calendar.getInstance();
        long elapsed = elapsedToday(now,SystemClock.elapsedRealtime()-then);
        prefs.edit().putInt("day",day(now)).putLong("used",used(now)+elapsed).apply();
    }

    public long remaining() {
        Calendar now = Calendar.getInstance();
        long pending = started < 0 ? 0 : elapsedToday(now,SystemClock.elapsedRealtime()-started);
        return Math.max(0,minutes()*60000L-used(now)-pending);
    }

    private int reason() {
        if (start()!=end()) {
            Calendar now = Calendar.getInstance();
            if (quiet(now.get(Calendar.HOUR_OF_DAY)*60 + now.get(Calendar.MINUTE),start(),end()))
                return R.string.pad_quiet_active;
        }
        return minutes() > 0 && remaining() == 0 ? R.string.pad_daily_reached : 0;
    }

    public static boolean canStart(Context context) {
        if (context == null || !"app.smarttube.fdroid".equals(context.getPackageName())) return true;
        ViewingLimits limits = get(context);
        int blocked = limits.reason();
        if (blocked == 0) return true;
        limits.explain(blocked);
        return false;
    }

    private void explain(int blocked) {
        long now = SystemClock.elapsedRealtime();
        if (lastMessage < 0 || now-lastMessage >= 3000) {
            lastMessage = now;
            Toast.makeText(app,blocked,Toast.LENGTH_LONG).show();
        }
    }

    public static boolean state(Context context,Player player,boolean ready) {
        if (player == null || !"app.smarttube.fdroid".equals(context.getPackageName())) return true;
        return get(context).update(player,ready);
    }

    boolean update(Player player,boolean ready) {
        if (ready) playing.add(player); else playing.remove(player);
        check();
        return !ready || playing.contains(player);
    }

    private void check() {
        if (checking) return;
        checking = true;
        try {
            handler.removeCallbacks(tick);
            account();
            if (playing.isEmpty() || minutes()==0 && start()==end()) return;
            int blocked = reason();
            if (blocked != 0) {
                ArrayList<Player> players = new ArrayList<>(playing);
                playing.clear();
                for (Player player : players) if (player != null && player.getPlayWhenReady()) player.setPlayWhenReady(false);
                explain(blocked);
                return;
            }
            if (minutes()>0) started = SystemClock.elapsedRealtime();
            long delay = minutes()>0 ? Math.min(5000,remaining()) : 60000;
            if (start()!=end()) delay = Math.min(delay,60000-System.currentTimeMillis()%60000);
            handler.postDelayed(tick,Math.max(1,delay));
        } finally { checking = false; }
    }
}
