package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class TransferPacerTest {
    @Test public void concurrentRequestsShareBudget() {
        TransferPacer pacer = new TransferPacer();
        assertEquals(500000000L,pacer.reserve(0,65536,128));
        assertEquals(900000000L,pacer.reserve(100000000L,65536,128));
        assertEquals(500000000L,pacer.reserve(2000000000L,65536,128));
    }

    @Test public void changeAndDisableDiscardOutstandingDelay() {
        TransferPacer pacer = new TransferPacer();
        pacer.reserve(0,65536,128);
        assertEquals(250000000L,pacer.reserve(1,65536,256));
        assertEquals(0,pacer.reserve(2,65536,0));
        assertEquals(0,pacer.reserve(3,65536,0));
    }
}
