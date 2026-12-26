package com.liskovsoft.smartyoutubetv2.tv.util;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.TabletPolicy;

public final class TabletUi {
    private TabletUi() {}

    public static boolean enabled(Context context) {
        return TabletPolicy.enabled(context);
    }
}
