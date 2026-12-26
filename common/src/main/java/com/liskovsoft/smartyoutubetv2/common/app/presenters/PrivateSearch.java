package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import com.liskovsoft.googlecommon.common.helpers.RetrofitHelper;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.youtubeapi.common.models.impl.mediagroup.SearchContinuationMediaGroup;
import com.liskovsoft.youtubeapi.common.models.impl.mediagroup.SearchSectionMediaGroup;
import com.liskovsoft.youtubeapi.next.v2.gen.WatchNextResultContinuation;
import com.liskovsoft.youtubeapi.search.SearchApiHelper;
import com.liskovsoft.youtubeapi.search.v2.SearchApi;
import com.liskovsoft.youtubeapi.search.v2.gen.SearchResult;
import com.liskovsoft.youtubeapi.search.v2.gen.SearchResultHelperKt;
import com.liskovsoft.youtubeapi.search.v2.gen.SearchSection;
import java.util.ArrayList;
import java.util.List;
import io.reactivex.Observable;

/** Use the anonymous request path without the service wrapper that persists search tags. */
final class PrivateSearch {
    private static final SearchApi API = RetrofitHelper.create(SearchApi.class);
    private PrivateSearch() {}

    static Observable<List<MediaGroup>> search(String query,int options) {
        return RxHelper.fromCallable(() -> {
            SearchResult result = RetrofitHelper.get(API.getSearchResult(SearchApiHelper.getSearchQuery(query,options)),false);
            if (result==null) throw new java.io.IOException();
            List<SearchSection> sections = SearchResultHelperKt.getSections(result);
            List<MediaGroup> groups = new ArrayList<>();
            if (sections!=null) for (SearchSection section : sections)
                if (section!=null) groups.add(new SearchSectionMediaGroup(section));
            return groups;
        });
    }

    static Observable<MediaGroup> more(String key) {
        return RxHelper.fromCallable(() -> {
            WatchNextResultContinuation next = RetrofitHelper.get(API.continueSearchResult(
                    SearchApiHelper.getContinuationQuery(key)),false);
            if (next==null) throw new java.io.IOException();
            return new SearchContinuationMediaGroup(next);
        });
    }
}
