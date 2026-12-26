package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import io.reactivex.Maybe;
import io.reactivex.subjects.MaybeSubject;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class ShortsPreloaderTest {
    private final ShortsPreloader<String> cache = new ShortsPreloader<>();

    @Test public void rollingWindowKeepsOutstandingRequestsAcrossSwipes() {
        List<String> calls = new ArrayList<>();
        MaybeSubject<String> pending = MaybeSubject.create();
        ShortsPreloader.Loader<String> loader = id -> {
            calls.add(id);
            return "c".equals(id) ? pending : Maybe.just(id);
        };
        cache.prepare("guest",0,Arrays.asList("b","c"),loader);
        cache.take("guest",1,"b").test().assertResult("b");
        cache.prepare("guest",2,Arrays.asList("c","d","a"),loader);
        assertEquals(Arrays.asList("b","c","d","a"),calls);
        io.reactivex.observers.TestObserver<String> swipe = cache.take("guest",3,"c").test();
        swipe.assertNotComplete();
        pending.onSuccess("c");
        swipe.assertResult("c");
    }

    @Test public void noCrossAccountOrExpiredReuse() {
        MaybeSubject<String> pending = MaybeSubject.create();
        cache.prepare("first",0,Arrays.asList("a","b"),id -> pending);
        cache.take("second",1,"a").test().assertResult();
        assertFalse(pending.hasObservers());
        cache.prepare("second",2,Arrays.asList("a"),Maybe::just);
        cache.prepare("second",100000,Arrays.asList("a","b"),Maybe::just);
        cache.take("second",120002,"a").test().assertResult();
    }

    @Test public void failuresFallBackAndAbandonedRequestsAreCancelled() {
        MaybeSubject<String> pending = MaybeSubject.create();
        cache.prepare("guest",0,Arrays.asList("a","b"),id -> pending);
        cache.take("guest",1,"a").test().dispose();
        cache.clear();
        assertFalse(pending.hasObservers());
        cache.prepare("guest",2,Arrays.asList("a"),id -> Maybe.error(new RuntimeException()));
        cache.take("guest",3,"a").switchIfEmpty(Maybe.just("fallback")).test().assertResult("fallback");
    }
}
