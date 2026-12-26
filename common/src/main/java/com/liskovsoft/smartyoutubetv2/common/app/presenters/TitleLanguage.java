package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import android.os.Build;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;
import io.reactivex.Observable;

/** Per-request title classification. Never send titles to the system classifier during private browsing. */
final class TitleLanguage {
    private final Map<String,String> titles = new ConcurrentHashMap<>();
    private final String language;
    private final Context context;

    TitleLanguage(Context context,String code) {
        this.context = context.getApplicationContext();
        language = code;
    }

    boolean accepts(String title) {
        return language.equals(title == null ? "und" : titles.getOrDefault(title,"und"));
    }

    <T> Observable<T> prepare(Observable<T> source) {
        return source.observeOn(io.reactivex.schedulers.Schedulers.io(),true,1)
                .doOnNext(value -> {
                    if (value instanceof MediaGroup) scan((MediaGroup)value);
                    else if (value instanceof Iterable)
                        for (Object group : (Iterable<?>)value) if (group instanceof MediaGroup) scan((MediaGroup)group);
                }).observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread(),true);
    }

    private void scan(MediaGroup group) {
        if (group.getMediaItems() == null) return;
        for (MediaItem item : group.getMediaItems()) {
            if (Thread.currentThread().isInterrupted() || PrivateSession.active()) break;
            String title = item == null ? null : item.getTitle();
            if (title != null && !titles.containsKey(title)) titles.put(title,detect(title));
        }
    }

    @android.annotation.TargetApi(29)
    private String detect(String title) {
        if (Build.VERSION.SDK_INT < 29 || title.trim().isEmpty()) return "und";
        try {
            android.view.textclassifier.TextClassificationManager manager =
                    context.getSystemService(android.view.textclassifier.TextClassificationManager.class);
            if (manager == null) return "und";
            android.view.textclassifier.TextLanguage result = manager.getTextClassifier().detectLanguage(
                    new android.view.textclassifier.TextLanguage.Request.Builder(title).build());
            if (result.getLocaleHypothesisCount() > 0) {
                android.icu.util.ULocale locale = result.getLocale(0);
                if (result.getConfidenceScore(locale) >= .5f) return locale.getLanguage();
            }
        } catch (RuntimeException unavailable) {
            // A device may have no language model or a disabled text classifier.
        }
        return "und";
    }
}
