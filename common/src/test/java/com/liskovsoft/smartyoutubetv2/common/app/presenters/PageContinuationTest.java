package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import io.reactivex.Observable;
import org.junit.Test;
import static org.junit.Assert.*;

public class PageContinuationTest {
    private static class Feed implements PageContinuation.Source<Integer> {
        int count;
        String cursor = "0";
        public String cursor() { return cursor; }
        public Observable<Integer> fetch() { return Observable.just(++count); }
        public boolean visible(Integer page) {
            cursor = String.valueOf(page);
            return page == 3;
        }
    }

    @Test public void skipsEmptyPages() {
        Feed feed = new Feed();
        new PageContinuation<>(feed,5).load().test().assertResult(3);
        assertEquals(3,feed.count);
    }

    @Test public void stopsAtBudget() {
        Feed feed = new Feed();
        new PageContinuation<>(feed,2).load().test().assertError(IllegalStateException.class);
        assertEquals(2,feed.count);
    }

    @Test public void stopsAtRepeatedCursor() {
        Feed feed = new Feed() { public boolean visible(Integer page) { return false; } };
        new PageContinuation<>(feed,5).load().test().assertError(IllegalStateException.class);
        assertEquals(1,feed.count);
    }

    @Test public void initialSearchHasNoMatchAtBudgetOrRepeatedCursor() {
        Feed feed = new Feed();
        new PageContinuation<>(feed,2).firstMatch().test().assertResult();
        assertEquals(2,feed.count);
        Feed stuck = new Feed() { public boolean visible(Integer page) { return false; } };
        new PageContinuation<>(stuck,5).firstMatch().test().assertResult();
        assertEquals(1,stuck.count);
    }

    @Test public void initialSearchKeepsProviderErrorsAndLaterMatches() {
        Feed failed = new Feed() {
            public Observable<Integer> fetch() { return Observable.error(new IllegalStateException("network")); }
        };
        new PageContinuation<>(failed,5).firstMatch().test().assertError(IllegalStateException.class);
        new PageContinuation<>(new Feed(),5).firstMatch().test().assertResult(3);
    }

    @Test public void acceptsEndOfFeed() {
        Feed feed = new Feed() { public boolean visible(Integer page) { cursor = null; return false; } };
        new PageContinuation<>(feed,5).load().test().assertResult();
        assertEquals(1,feed.count);
    }
}
