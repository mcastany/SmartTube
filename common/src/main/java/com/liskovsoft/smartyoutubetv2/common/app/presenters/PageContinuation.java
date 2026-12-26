package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import io.reactivex.Observable;
import java.util.HashSet;
import java.util.Set;

/** Follow a changing continuation cursor past empty filtered pages, with one cancellation scope. */
final class PageContinuation<T> {
    interface Source<T> {
        String cursor();
        Observable<T> fetch();
        boolean visible(T page);
    }

    private final Source<T> source;
    private final Set<String> visited = new HashSet<>();
    private final int limit;

    PageContinuation(Source<T> source,int limit) {
        this.source = source;
        this.limit = limit;
    }

    Observable<T> load() {
        return load(false);
    }

    // An initial search has no previous shelf or retry footer to preserve.
    Observable<T> firstMatch() {
        return load(true);
    }

    private Observable<T> load(boolean emptyOnLimit) {
        return Observable.defer(() -> {
            String key = source.cursor();
            if (visited.size() >= limit || !visited.add(key))
                return emptyOnLimit ? Observable.empty() : Observable.error(new IllegalStateException("No visible items in continuation"));
            return source.fetch().take(1).concatMap(page -> {
                if (source.visible(page)) return Observable.just(page);
                String next = source.cursor();
                if (next == null || next.isEmpty()) return Observable.empty();
                return load(emptyOnLimit);
            });
        });
    }
}
