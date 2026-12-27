package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.os.PowerManager;

public final class ShortsPolicy {
    private ShortsPolicy() {}
    public static boolean commitSwipe(float distanceDp, long elapsedMs, float sensitivity) {
        float speed = distanceDp / Math.max(1L,elapsedMs);
        return distanceDp >= (speed >= .85f ? 26f : 48f) / Math.max(.5f,sensitivity);
    }
    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("tablet_ui",0);
    }
    public static boolean hidden(Context context) {
        return context != null && "app.smarttube.fdroid".equals(context.getPackageName())
                && prefs(context).getBoolean("hideShorts",false);
    }
    public static boolean automatic(Context context,boolean prefetch) {
        SharedPreferences options = prefs(context);
        if (hidden(context) || OfflineVideos.localOnly(context) || OfflineVideos.disconnected(context)
                || prefetch && !options.getBoolean("shortPrefetch",true)) return false;
        ConnectivityManager network = (ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
        PowerManager power = (PowerManager)context.getSystemService(Context.POWER_SERVICE);
        if (network == null || power == null) return false;
        if (android.os.Build.VERSION.SDK_INT >= 24 && network.getRestrictBackgroundStatus() ==
                ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED && network.isActiveNetworkMetered()) return false;
        if (android.os.Build.VERSION.SDK_INT >= 21 && power.isPowerSaveMode()) return false;
        return !network.isActiveNetworkMetered() || !options.getBoolean("shortUnmetered",true);
    }
}
