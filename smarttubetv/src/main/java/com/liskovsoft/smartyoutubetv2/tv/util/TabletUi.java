package com.liskovsoft.smartyoutubetv2.tv.util;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.TabletPolicy;

public final class TabletUi {
    private TabletUi() {}

    /** Use the smallest width so rotating a handset does not switch it to the tablet UI. */
    public static boolean phone(Context context) {
        int smallest = context.getResources().getConfiguration().smallestScreenWidthDp;
        return smallest > 0 && smallest < 600 && enabled(context);
    }

    public static int railWidth(Context context,int w,int h) {
        if (phone(context)) return 0;
        float density = context.getResources().getDisplayMetrics().density;
        return Math.round(density * TabletPolicy.railWidth(Math.round(w/density),Math.round(h/density)));
    }

    public static boolean enabled(Context context) {
        return TabletPolicy.enabled(context);
    }
}
