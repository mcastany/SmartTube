package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class ViewingStatsTest {
    @Test public void totalsRequireConsentAndExcludeRestrictedPlayback() {
        Context context = RuntimeEnvironment.getApplication();
        ViewingStats stats = new ViewingStats();
        assertFalse(ViewingStats.enabled(context));
        stats.start(context,false);
        stats.stop(context,false,true);
        assertEquals(0,ViewingStats.completed(context));
        ViewingStats.enabled(context,true);
        stats.start(context,true);
        stats.stop(context,false,true);
        assertEquals(0,ViewingStats.completed(context));
        stats.start(context,false);
        stats.stop(context,false,true);
        stats.stop(context,false,true);
        assertEquals(1,ViewingStats.completed(context));
        ViewingStats.clear(context);
        assertEquals(0,ViewingStats.completed(context));
        assertEquals(0,ViewingStats.total(context));
    }
}
