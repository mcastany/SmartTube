package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class TabletKeysTest {
    @Test public void seekClampsAtBothEndsAndSupportsUnknownDuration() {
        assertEquals(0,TabletKeys.seek(9999,60000,false));
        assertEquals(60000,TabletKeys.seek(59000,60000,true));
        assertEquals(69000,TabletKeys.seek(59000,-1,true));
        assertEquals(49000,TabletKeys.seek(59000,-1,false));
    }
}
