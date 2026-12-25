package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import org.junit.Test;
import static org.junit.Assert.*;

public class TabletPolicyTest {
    @Test public void scheduledDownloadsAllowOvernightAndDaytimeWindows() {
        java.util.Calendar now = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
        now.clear();
        now.set(2026,1,1,23,30);
        assertEquals(0,TabletPolicy.untilWindow(now,21,6));
        assertEquals(0,TabletPolicy.untilWindow(now,0,0));
        assertEquals(9*3600000L+1800000,TabletPolicy.untilWindow(now,9,18));
        now.set(java.util.Calendar.HOUR_OF_DAY,6);
        assertEquals(14*3600000L+1800000,TabletPolicy.untilWindow(now,21,6));
        now.set(java.util.Calendar.HOUR_OF_DAY,9);
        assertEquals(0,TabletPolicy.untilWindow(now,9,18));
    }

    @Test public void recognizesResumeShelfWithoutHidingOtherRecommendations() {
        assertTrue(TabletPolicy.isContinueWatching(" Continue Watching ", "Seguir viendo"));
        assertTrue(TabletPolicy.isContinueWatching("Seguir viendo", "Continue watching"));
        assertTrue(TabletPolicy.isContinueWatching("Fortsetzen", "Fortsetzen"));
        assertFalse(TabletPolicy.isContinueWatching("Continue watching sports", "Continue watching"));
        assertFalse(TabletPolicy.isContinueWatching(null, "Continue watching"));
    }

    @Test public void resumeNeedsAValidPositionAndDuration() {
        assertFalse(TabletPolicy.unfinished(9000, 100000));
        assertFalse(TabletPolicy.unfinished(12000, -1));
        assertTrue(TabletPolicy.unfinished(10000, 100000));
        assertTrue(TabletPolicy.unfinished(94999, 100000));
        assertFalse(TabletPolicy.unfinished(95000, 100000));
        assertFalse(TabletPolicy.unfinished(100001, 100000));
    }

    @Test public void neverRemoveUnwatchedOrOptedOutDownloads() {
        assertFalse(TabletPolicy.expired(0, 7, 1000000000));
        assertFalse(TabletPolicy.expired(1, 0, 1000000000));
        assertFalse(TabletPolicy.expired(100, 1, 86400099));
        assertTrue(TabletPolicy.expired(100, 1, 86400100));
        assertFalse(TabletPolicy.expired(100, 30, 86400100));
    }

    @Test public void estimateCombinesTracksAndSkipsUnknownLengths() {
        assertEquals(0, TabletPolicy.estimateBytes(-1,720));
        assertEquals(18750000L, TabletPolicy.estimateBytes(60,720));
        assertTrue(TabletPolicy.estimateBytes(60,360) < TabletPolicy.estimateBytes(60,480));
    }

    @Test public void countOnlyCommittedFilesWhenResuming() {
        assertEquals(Long.MAX_VALUE, TabletPolicy.remainingBytes(0,900,0));
        assertEquals(0, TabletPolicy.remainingBytes(500,900,200));
        assertEquals(100, TabletPolicy.remainingBytes(500,900,500));
        assertEquals(500, TabletPolicy.remainingBytes(500,0,500));
    }

    @Test public void neverExceedSelectedResolution() {
        assertTrue(TabletPolicy.fitsQuality(360, 720));
        assertTrue(TabletPolicy.fitsQuality(720, 720));
        assertFalse(TabletPolicy.fitsQuality(1080, 720));
        assertFalse(TabletPolicy.fitsQuality(0, 720));
    }
}
