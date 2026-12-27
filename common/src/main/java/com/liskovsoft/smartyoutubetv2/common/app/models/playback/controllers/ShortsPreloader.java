package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import io.reactivex.Maybe;
import io.reactivex.disposables.Disposable;
import io.reactivex.subjects.MaybeSubject;

/** Player-thread window. Taking an entry transfers cancellation to the foreground player. */
final class ShortsPreloader<T> {
    interface Loader<T> {
        Maybe<T> load(String id);
    }

    private static final long TTL_MS = 120_000;
    private final Map<String, Entry<T>> entries = new HashMap<>();
    private String owner;

    private static final class Entry<T> {
        final long started;
        final MaybeSubject<T> result = MaybeSubject.create();
        final Disposable request;

        Entry(long now, Maybe<T> source) {
            started = now;
            request = source.subscribe(result::onSuccess, error -> result.onComplete(), result::onComplete);
        }
    }

    void prepare(String profile, long now, List<String> ids, Loader<T> loader) {
        prune(profile, now, ids);
        for (String id : ids) {
            if (!entries.containsKey(id)) entries.put(id, new Entry<>(now, loader.load(id)));
        }
    }

    Maybe<T> preview(String id) {
        Entry<T> entry = entries.get(id);
        return entry == null ? Maybe.empty() : entry.result;
    }

    Maybe<T> take(String profile, long now, String id) {
        prune(profile, now, null);
        Entry<T> entry = entries.remove(id);
        if (entry == null) {
            clear();
            return Maybe.empty();
        }
        return entry.result.doFinally(entry.request::dispose);
    }

    private void prune(String profile, long now, List<String> ids) {
        if (!profile.equals(owner)) clear();
        owner = profile;
        Iterator<Map.Entry<String, Entry<T>>> it = entries.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Entry<T>> item = it.next();
            Entry<T> entry = item.getValue();
            if (now - entry.started >= TTL_MS || entry.result.hasComplete()
                    || (ids != null && !ids.contains(item.getKey()))) {
                it.remove();
                entry.request.dispose();
            }
        }
    }

    void clear() {
        for (Entry<T> entry : entries.values()) entry.request.dispose();
        entries.clear();
        owner = null;
    }
}
