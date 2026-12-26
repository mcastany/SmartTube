package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import io.reactivex.Observable;
import java.util.HashSet;
import java.util.Set;

/** Each request delivers a bounded batch. Keep the last successful page for retries. */
final class SubscriptionPages<T> {
    interface Source<T> {
        T load(T previous) throws Exception;
        String next(T page);
    }

    private final Source<T> source;
    private final Set<String> seen = new HashSet<>();
    private T previous;
    private volatile boolean ended;
    private volatile int count;

    SubscriptionPages(Source<T> source) { this.source = source; }
    boolean more() { return !ended; }
    int count() { return count; }

    Observable<T> batch(int limit) {
        return Observable.create(out -> {
            for (int i=0;i<limit && !ended && !out.isDisposed();i++) {
                T page = source.load(previous);
                if (out.isDisposed()) return;
                if (page == null) throw new java.io.IOException("Missing subscriptions page");
                String cursor = source.next(page);
                previous = page;
                count++;
                ended = cursor == null || cursor.isEmpty() || !seen.add(cursor);
                out.onNext(page);
            }
            if (!out.isDisposed()) out.onComplete();
        });
    }
}
