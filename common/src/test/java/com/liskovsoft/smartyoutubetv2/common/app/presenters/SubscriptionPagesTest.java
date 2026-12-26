package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import org.junit.Test;
import static org.junit.Assert.*;

public class SubscriptionPagesTest {
    @Test public void batchesContinueAtLastSuccessfulCursor() {
        SubscriptionPages<Integer> pages = new SubscriptionPages<>(new SubscriptionPages.Source<Integer>() {
            public Integer load(Integer last) { return last == null ? 1 : last+1; }
            public String next(Integer page) { return page == 7 ? null : page.toString(); }
        });
        pages.batch(5).test().assertResult(1,2,3,4,5);
        assertTrue(pages.more());
        pages.batch(5).test().assertResult(6,7);
        assertFalse(pages.more());
        assertEquals(7,pages.count());
    }

    @Test public void retryAndRepeatedCursors() {
        SubscriptionPages<Integer> pages = new SubscriptionPages<>(new SubscriptionPages.Source<Integer>() {
            boolean fail = true;
            public Integer load(Integer last) {
                if (last == null) return 1;
                if (fail) { fail=false; return null; }
                return last+1;
            }
            public String next(Integer page) { return "same"; }
        });
        pages.batch(5).test().assertFailure(java.io.IOException.class,1);
        pages.batch(5).test().assertResult(2);
        assertFalse(pages.more());
    }

    @Test public void cancellationStopsFetching() {
        SubscriptionPages<Integer> pages = new SubscriptionPages<>(new SubscriptionPages.Source<Integer>() {
            public Integer load(Integer last) { return last == null ? 1 : last+1; }
            public String next(Integer page) { return page.toString(); }
        });
        pages.batch(5).take(1).test().assertResult(1);
        assertEquals(1,pages.count());
    }
}
