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
    @Test public void localCalendarSplitsAtMidnightAcrossDaylightSaving() {
        java.util.Calendar end = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("America/New_York"));
        end.clear();
        end.set(2026,2,9,0,1,0);
        java.util.Map<Integer,Long> parts = ViewingStats.split(end,24*3600000L);
        assertEquals(60000L,parts.get(20260309).longValue());
        assertEquals(23*3600000L,parts.get(20260308).longValue());
        assertEquals(59*60000L,parts.get(20260307).longValue());
        end.set(2026,0,1,0,0,0);
        assertEquals(500L,ViewingStats.split(end,500).get(20251231).longValue());
    }

    @Test public void calendarRequiresSeparateConsentAndClearsWithTotals() {
        Context context = RuntimeEnvironment.getApplication();
        ViewingStats stats = new ViewingStats();
        ViewingStats.enabled(context,true);
        stats.start(context,false);
        stats.stop(context,false,true);
        java.util.Calendar today = java.util.Calendar.getInstance();
        assertEquals(0,ViewingStats.count(context,today));
        ViewingStats.calendarEnabled(context,true);
        stats.start(context,true);
        stats.stop(context,true,true);
        assertEquals(0,ViewingStats.count(context,today));
        stats.start(context,false);
        stats.stop(context,false,true);
        assertEquals(1,ViewingStats.count(context,today));
        ViewingStats.clear(context);
        assertEquals(0,ViewingStats.count(context,today));
        assertEquals(0,ViewingStats.time(context,today));
    }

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
