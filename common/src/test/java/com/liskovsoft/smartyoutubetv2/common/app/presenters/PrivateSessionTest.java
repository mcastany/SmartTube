package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class PrivateSessionTest {
    @Test public void privateModeSuppressesRecordingAndEndsOnAccountChange() {
        Context c = RuntimeEnvironment.getApplication();
        LocalHistory.enabled(c,true);
        ViewingStats.enabled(c,true);
        RecentQueries.update(c,"existing",false);
        java.util.List<String> before = RecentQueries.list(c);
        try {
            PrivateSession.begin(c);
            assertTrue(PrivateSession.active());
            LocalHistory.record(c,"A","Private",false);
            RecentQueries.update(c,"private",false);
            assertTrue(RecentQueries.list(c).isEmpty());
            ViewingStats stats = new ViewingStats();
            stats.start(c,false);
            stats.stop(c,false,true);
            MediaServiceManager.instance().onAccountChanged(null);
            assertFalse(PrivateSession.active());
            assertEquals(0,ViewingStats.completed(c));
            assertTrue(LocalHistory.entries(c,null).isEmpty());
            assertEquals(before,RecentQueries.list(c));
        } finally { PrivateSession.end(); }
    }
}
