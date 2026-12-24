package com.liskovsoft.smartyoutubetv2.tv.util;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Configuration;

public final class TabletUi {
    private TabletUi() {}

    public static boolean enabled(Context context) {
        return "app.smarttube.fdroid".equals(context.getPackageName())
                && (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                != Configuration.UI_MODE_TYPE_TELEVISION
                && context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN);
    }
}
