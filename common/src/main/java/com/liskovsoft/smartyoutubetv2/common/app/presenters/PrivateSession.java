package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;

/** Process-local consent boundary. A profile change always ends a private session. */
public final class PrivateSession {
    private static volatile boolean running;
    private static final MediaServiceManager.AccountChangeListener changed = account -> end();

    private PrivateSession() {}
    public static boolean active() { return running; }

    public static synchronized void begin(Context context) {
        if (GeneralData.instance(context).isChildModeEnabled()) return;
        running = true;
        MediaServiceManager.instance().addAccountListener(changed);
    }

    public static synchronized void end() {
        running = false;
        MediaServiceManager.instance().removeAccountListener(changed);
    }
}
