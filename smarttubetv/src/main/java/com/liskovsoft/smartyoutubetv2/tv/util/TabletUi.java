package com.liskovsoft.smartyoutubetv2.tv.util;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.TabletPolicy;

public final class TabletUi {
    private TabletUi() {}

    public static int railWidth(Context context,int w,int h) {
        float density = context.getResources().getDisplayMetrics().density;
        return Math.round(density * TabletPolicy.railWidth(Math.round(w/density),Math.round(h/density)));
    }

    public static boolean enabled(Context context) {
        return TabletPolicy.enabled(context);
    }
}
