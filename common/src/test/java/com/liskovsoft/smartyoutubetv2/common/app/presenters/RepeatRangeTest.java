package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import org.junit.Test;
import static org.junit.Assert.*;

public class RepeatRangeTest {
    @Test public void endCanBeTheEndOfTheVideoButNotBeyond() {
        RepeatRange range = new RepeatRange();
        Object video = new Object();
        assertFalse(range.set(video,0,499,1000));
        assertFalse(range.set(video,-1,600,1000));
        assertFalse(range.set(video,0,1001,1000));
        assertFalse(range.set(video,850,100,1000));
        assertTrue(range.set(video,500,1000,1000));
        assertTrue(range.active(video));
        assertFalse(range.active(new Object()));
        range.clear();
        assertFalse(range.active(video));
    }
    @Test public void schedulingFollowsPlaybackSpeedWithoutBusyPolling() {
        RepeatRange range = new RepeatRange();
        range.set(this,5000,10000,30000);
        assertEquals(500,range.delay(5000,1f));
        assertEquals(150,range.delay(9700,2f));
        assertEquals(30,range.delay(10000,1f));
    }
}
