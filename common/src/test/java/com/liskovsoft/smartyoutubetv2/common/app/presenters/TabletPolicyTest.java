package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import org.junit.Test;
import static org.junit.Assert.*;

public class TabletPolicyTest {
    @Test public void portraitPhoneCardsAndShortsFitNarrowWindows() {
        assertEquals(1, TabletPolicy.cardColumns(412,380,false,2));
        assertEquals(2, TabletPolicy.cardColumns(412,380,true,3));
        assertEquals(1, TabletPolicy.cardColumns(320,250,true,2));
        assertEquals(4, TabletPolicy.cardColumns(800,768,false,4));
    }

    @Test public void phonePanelLeavesShortsAndLandscapeUnobstructed() {
        assertTrue(TabletPolicy.phonePanel(360,780,false));
        assertFalse(TabletPolicy.phonePanel(360,780,true));
        assertFalse(TabletPolicy.phonePanel(780,360,false));
        assertFalse(TabletPolicy.phonePanel(411,540,false));
        assertFalse(TabletPolicy.phonePanel(800,1280,false));
    }

    @Test public void navigationFitsPhonesAndPreservesTabletRail() {
        assertEquals(0, TabletPolicy.railWidth(360,780));
        assertEquals(0, TabletPolicy.railWidth(720,300));
        assertEquals(60, TabletPolicy.railWidth(720,360));
        assertEquals(84, TabletPolicy.railWidth(1280,800));
    }

    @Test public void seekDirectionNeverReversesAtBoundaries() {
        assertNull(TabletPolicy.seekDirection(90,100,10000,10000));
        assertNull(TabletPolicy.seekDirection(5,100,0,10000));
        assertNull(TabletPolicy.seekDirection(90,100,500,-1));
        assertNull(TabletPolicy.seekDirection(90,0,0,10000));
        assertNull(TabletPolicy.seekDirection(35,100,100,10000));
        assertNull(TabletPolicy.seekDirection(65,100,100,10000));
        assertEquals(Boolean.FALSE,TabletPolicy.seekDirection(10,100,300,10000));
        assertEquals(Boolean.TRUE,TabletPolicy.seekDirection(90,100,0,10000));
    }

    @Test public void persistedOrderExcludesDuplicatePausedFailedAndDeletedJobs() {
        java.util.Map<String,String> pending = new java.util.HashMap<>();
        pending.put("A","QFirst");
        pending.put("B","PSecond");
        pending.put("C","FFailed");
        pending.put("D-4","QLast");
        pending.put("../file","QInvalid");
        assertEquals(java.util.Arrays.asList("D-4","A"),
                TabletPolicy.downloadOrder("D-4,B,C,E,D-4,../file,A",pending));
        assertTrue(TabletPolicy.downloadOrder("",pending).isEmpty());
    }

    @Test public void queueTimeRequiresKnownSizesAndMeasuredSpeed() {
        assertEquals(16,TabletPolicy.queueSeconds(10,501,100));
        assertEquals(0,TabletPolicy.queueSeconds(0,501,100));
        assertEquals(0,TabletPolicy.queueSeconds(10,501,0));
        assertEquals(0,TabletPolicy.queueSeconds(10,-1,100));
    }

    @Test public void cleanupRequiresCompletedUnprotectedVideos() {
        assertEquals(0,TabletPolicy.cleanupAt(100,7,true));
        assertEquals(0,TabletPolicy.cleanupAt(100,0,false));
        assertEquals(0,TabletPolicy.cleanupAt(0,7,false));
        assertEquals(0,TabletPolicy.cleanupAt(Long.MAX_VALUE,7,false));
        assertFalse(TabletPolicy.dueSoon(0,100));
    }

    @Test public void warningsIncludeLast48HoursAndOverdue() {
        long day = 86400000L;
        long deadline = TabletPolicy.cleanupAt(100,3,false);
        assertEquals(100 + 3*day,deadline);
        assertFalse(TabletPolicy.dueSoon(deadline,99+day));
        assertTrue(TabletPolicy.dueSoon(deadline,100+day));
        assertTrue(TabletPolicy.dueSoon(deadline,101+3*day));
    }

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
        assertFalse(TabletPolicy.showInContinueWatching(22000,25000));
        assertTrue(TabletPolicy.showInContinueWatching(15000,25000));
        assertFalse(TabletPolicy.showInContinueWatching(960000,1000000));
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
        assertEquals(960000L, TabletPolicy.estimateBytes(60,TabletPolicy.AUDIO_BEST));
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

    @Test public void audioPresetsPreferLanguageThenAvailableBitrate() {
        int small = TabletPolicy.AUDIO_SMALL, best = TabletPolicy.AUDIO_BEST;
        assertTrue(TabletPolicy.preferAudio(best,"es","en","es",48000,128000));
        assertFalse(TabletPolicy.preferAudio(small,"en","es","es",48000,128000));
        assertTrue(TabletPolicy.preferAudio(small,"es","es","es",48000,128000));
        assertTrue(TabletPolicy.preferAudio(best,null,null,null,128000,48000));
        assertFalse(TabletPolicy.preferAudio(best,"en","es",null,128000,48000));
        assertFalse(TabletPolicy.preferAudio(small,null,null,null,0,48000));
        assertFalse(TabletPolicy.preferAudio(720,null,null,null,128000,48000));
        assertEquals(360000L,TabletPolicy.estimateBytes(60,small));
    }
}
