package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.annotation.SuppressLint;
import android.content.Context;
import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.SearchOptions;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.search.MediaServiceSearchTagProvider;
import com.liskovsoft.smartyoutubetv2.common.app.models.search.vineyard.Tag;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.base.BasePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.VideoActionPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.menu.VideoMenuPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.interfaces.VideoGroupPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.SearchView;
import com.liskovsoft.smartyoutubetv2.common.misc.BrowseProcessorManager;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import com.liskovsoft.smartyoutubetv2.common.utils.AppDialogUtil;
import io.reactivex.disposables.Disposable;

import java.util.ArrayList;
import java.util.List;

public class SearchPresenter extends BasePresenter<SearchView> implements VideoGroupPresenter {
    private static final String TAG = SearchPresenter.class.getSimpleName();
    @SuppressLint("StaticFieldLeak")
    private static SearchPresenter sInstance;
    private final BrowseProcessorManager mBrowseProcessor;
    private Disposable mScrollAction;
    private Disposable mLoadAction;
    private String mSearchText;
    private boolean mIsVoice;
    private boolean mStartPlay;
    private int mUploadDateOptions;
    private int mDurationOptions;
    private int mTypeOptions;
    private int mFeatureOptions;
    private int mSortingOptions;
    public static final int ALL = 0, VIDEOS = 1, CHANNELS = 2, PLAYLISTS = 3, LIVE = 4, SHORTS = 5, SUBSCRIPTIONS = 6, MOVIES = 7;
    private int scope;
    private boolean unwatched, excludeShorts;
    private int features;
    private String channel = "";
    private String language = "";
    private TitleLanguage detector;

    public void titleLanguage(String code) {
        language = android.os.Build.VERSION.SDK_INT >= 29 && !PrivateSession.active() ? code : "";
    }

    private <T> io.reactivex.Observable<T> classified(io.reactivex.Observable<T> source) {
        return detector == null ? source : detector.prepare(source);
    }

    public void narrow(boolean unseen,boolean noShorts,String author,int date,int duration) {
        unwatched = unseen;
        excludeShorts = noShorts;
        channel = author.trim().toLowerCase(java.util.Locale.ROOT);
        mUploadDateOptions = date;
        mDurationOptions = duration;
    }
    private boolean longestFirst;

    public void features(boolean uhd,boolean hdr) {
        features = (uhd ? SearchOptions.FEATURE_4K : 0) | (hdr ? SearchOptions.FEATURE_HDR : 0);
    }

    public void filter(int scope,int order) {
        this.scope = scope;
        mTypeOptions = scope == VIDEOS ? SearchOptions.TYPE_VIDEO : scope == CHANNELS ? SearchOptions.TYPE_CHANNEL :
                scope == PLAYLISTS ? SearchOptions.TYPE_PLAYLIST : scope == MOVIES ? SearchOptions.TYPE_MOVIE : 0;
        mFeatureOptions = features | (scope == LIVE ? SearchOptions.FEATURE_LIVE : 0);
        mSortingOptions = order == 1 ? SearchOptions.SORT_BY_UPLOAD_DATE :
                order == 2 ? SearchOptions.SORT_BY_VIEW_COUNT : order == 4 ? SearchOptions.SORT_BY_RATING : 0;
        longestFirst = order == 3;
    }

    private void refine(VideoGroup group,int first) {
        if (group.isEmpty() || getView() == null || !getView().isTabletSearch()) return;
        if (detector == null && scope == ALL && !longestFirst && !unwatched && !excludeShorts && channel.isEmpty()) return;
        group.refinePage(first,video -> detector != null && !detector.accepts(video.title)
                    || unwatched && video.percentWatched > 0
                    || excludeShorts && (video.isShorts || video.belongsToShorts())
                    || !channel.isEmpty() && !String.valueOf(video.getAuthor()).toLowerCase(java.util.Locale.ROOT).contains(channel)
                        && !channel.equalsIgnoreCase(video.channelId)
                    || scope == SHORTS && !video.isShorts && !video.belongsToShorts()
                    || scope == LIVE && !video.isLive
                    || scope == VIDEOS && (!video.hasVideo() || video.isShorts || video.belongsToShorts())
                    || scope == CHANNELS && (!video.hasChannel() || video.hasVideo())
                    || scope == PLAYLISTS && !video.hasPlaylist()
                    || scope == SUBSCRIPTIONS && !(video.title+" "+video.getAuthor()).toLowerCase(java.util.Locale.ROOT)
                            .contains(mSearchText.trim().toLowerCase(java.util.Locale.ROOT)),
                longestFirst ? (a,b) -> Long.compare(b.getDurationMs(),a.getDurationMs()) : null);
    }

    private SubscriptionPages<MediaGroup> history;
    private VideoGroup subscriptionResults;
    private final java.util.Set<String> subscriptionIds = new java.util.HashSet<>();
    private boolean scanning;

    public boolean moreHistory() { return history != null && history.more() && !scanning; }
    public int historyPages() { return history == null ? 0 : history.count(); }

    public void searchOlder() {
        if (scope != SUBSCRIPTIONS || !moreHistory() || getView() == null || PrivateSession.active()) return;
        scanning = true;
        getView().showProgressBar(true);
        getView().searchStatus(mSearchText,true,false);
        mLoadAction = classified(history.batch(5).subscribeOn(io.reactivex.schedulers.Schedulers.io()))
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread(),true)
                .subscribe(page -> {
                    if (getView() == null) return;
                    if (subscriptionResults == null) {
                        subscriptionResults = VideoGroup.from(new ArrayList<Video>());
                        subscriptionResults.setTitle(getContext().getString(R.string.header_subscriptions));
                    }
                    int first = subscriptionResults.getVideos().size();
                    VideoGroup.from(subscriptionResults,page);
                    subscriptionResults.refinePage(first,v -> !v.hasVideo() || !subscriptionIds.add(v.videoId),null);
                    refine(subscriptionResults,first);
                    if (subscriptionResults.getVideos().size() > first) getView().updateSearch(subscriptionResults);
                },error -> finishHistory(true),() -> finishHistory(false));
    }

    private void finishHistory(boolean error) {
        scanning = false;
        if (getView() == null) return;
        getView().showProgressBar(false);
        getView().searchStatus(mSearchText,false,error);
    }

    private Video mCurrentVideo;

    /** A tablet keeps its search session alongside Browse, independent of standalone searches. */
    public interface EmbeddedHost {
        SearchPresenter embeddedSearch();
        void showSearch();
    }

    public static SearchPresenter forHost(Context context) {
        return new SearchPresenter(context);
    }

    private SearchPresenter(Context context) {
        super(context);
        mBrowseProcessor = new BrowseProcessorManager(getContext(), this::syncItem);
    }

    public static SearchPresenter instance(Context context) {
        if (context instanceof EmbeddedHost) {
            SearchPresenter presenter = ((EmbeddedHost) context).embeddedSearch();
            if (presenter != null) return presenter;
        }
        if (sInstance == null) {
            sInstance = new SearchPresenter(context);
        }

        sInstance.setContext(context);

        return sInstance;
    }

    @Override
    public void onViewInitialized() {
        super.onViewInitialized();

        if (!AccountsData.instance(getContext()).isPasswordAccepted()) {
            getView().finishReally();
            return;
        }

        getView().setTagsProvider(new MediaServiceSearchTagProvider(getSearchData().isSearchHistoryDisabled()));

        startSearchInt();
    }

    @Override
    public void onViewDestroyed() {
        super.onViewDestroyed();
        disposeActions();
    }

    @Override
    public void onFinish() {
        super.onFinish();

        mSearchText = null;
        mUploadDateOptions = 0;
        mDurationOptions = 0;
        mTypeOptions = 0;
        mFeatureOptions = 0;
        mSortingOptions = 0;
        language = "";
        features(false,false);
        narrow(false,false,"",0,0);
        scope = ALL;
        longestFirst = false;
        mIsVoice = false;
    }

    @Override
    public void onVideoItemSelected(Video item) {
        mCurrentVideo = item;
    }

    @Override
    public void onVideoItemClicked(Video item) {
        if (getView() == null) {
            return;
        }

        VideoActionPresenter.instance(getContext()).apply(item);
    }

    @Override
    public void onVideoItemLongClicked(Video item) {
        if (getView() == null) {
            return;
        }

        VideoMenuPresenter.instance(getContext()).showMenu(item);
    }

    public void onTagLongClicked(Tag item) {
        if (getView() == null) {
            return;
        }

        AppDialogPresenter settingsPresenter = AppDialogPresenter.instance(getContext());

        appendRemoveSearchTagButton(settingsPresenter, item);
        appendClearSearchHistoryButton(settingsPresenter);

        settingsPresenter.showDialog(getContext().getString(R.string.settings_search));
    }

    private void appendRemoveSearchTagButton(AppDialogPresenter settingsPresenter, Tag item) {
        settingsPresenter.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.remove_from_search_history), option -> {
            RecentQueries.update(getContext(),item.tag,true);
            MediaServiceManager.instance().removeSearchTag(item.tag);
            getView().removeSearchTag(item);
            settingsPresenter.closeDialog();
        }));
    }

    private void appendClearSearchHistoryButton(AppDialogPresenter settingsPresenter) {
        settingsPresenter.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.clear_search_history), option -> {
            AppDialogUtil.showConfirmationDialog(
                    getContext(),
                    getContext().getString(R.string.clear_search_history),
                    () -> {
                        RecentQueries.clear(getContext());
                        MediaServiceManager.instance().clearSearchHistory();
                        getView().clearSearchTags();
                        settingsPresenter.closeDialog();
                    });
        }));
    }

    @Override
    public boolean hasPendingActions() {
        return RxHelper.isAnyActionRunning(mLoadAction, mScrollAction);
    }

    public void restoreQuery(String query) {
        if (!PrivateSession.active() && !getSearchData().isSearchHistoryDisabled() && query != null && !query.isEmpty())
            mSearchText = query;
    }

    public void onSearch(String searchText) {
        // Restore the search in case the view unloaded from the memory
        mSearchText = searchText;

        if (getView() == null) {
            Log.e(TAG, "Search view has been unloaded from the memory. Low RAM?");
            startSearch(searchText);
            return;
        }

        loadSearchResult(searchText);
    }

    private void loadSearchResult(String searchText) {


        disposeActions();
        getView().showProgressBar(true);

        ContentService contentService = getContentService();

        getView().clearSearch();
        getView().searchStatus(searchText, true, false);
        if (OfflineVideos.disconnected(getContext()) && getView().isTabletSearch()) {
            getView().showProgressBar(false);
            getView().searchStatus(searchText, false, true);
            return;
        }

        detector = language.isEmpty() || PrivateSession.active() ? null : new TitleLanguage(getContext(),language);
        int options = mUploadDateOptions | mDurationOptions | mTypeOptions | mFeatureOptions | mSortingOptions;
        if (scope == SUBSCRIPTIONS && getView().isTabletSearch() && !PrivateSession.active()) {
            history = new SubscriptionPages<>(new SubscriptionPages.Source<MediaGroup>() {
                public MediaGroup load(MediaGroup previous) {
                    return previous == null ? contentService.getSubscriptions() : contentService.continueGroup(previous);
                }
                public String next(MediaGroup page) { return page.getNextPageKey(); }
            });
            searchOlder();
            return;
        }
        mLoadAction = classified(PrivateSession.active() ? PrivateSearch.search(searchText,options) :
                contentService.getSearchObserve(searchText,options))
                .concatMap(mediaGroups -> {
                    List<VideoGroup> visible = new ArrayList<>();
                    VideoGroup candidate = null;
                    for (MediaGroup page : mediaGroups) {
                        VideoGroup group = VideoGroup.from(page);
                        refine(group,0);
                        if (!group.isEmpty()) visible.add(group);
                        else if (candidate == null && !android.text.TextUtils.isEmpty(group.getNextPageKey())) candidate = group;
                    }
                    if (!visible.isEmpty() || candidate == null || getView() == null || !getView().isTabletSearch())
                        return io.reactivex.Observable.fromIterable(visible);
                    VideoGroup first = candidate;
                    return nextVisible(first,0).firstMatch().map(page -> first);
                })
                .subscribe(
                        group -> {
                            if (getView() == null) return;
                            startPlayFirstVideo(group);
                            getView().updateSearch(group);
                            mBrowseProcessor.process(group);
                        },
                        error -> {
                            Log.e(TAG, "loadSearchData error: %s", error.getMessage());
                            if (getView() != null) {
                                getView().showProgressBar(false);
                                getView().searchStatus(searchText, false, true);
                            }
                        },
                        () -> {
                            if (getView() != null) {
                                getView().showProgressBar(false);
                                getView().searchStatus(searchText, false, false);
                            }
                        }
                );
    }

    @Override public void loadShelfPage(Video item, Runnable onFailure) {
        continueGroup(item.getGroup(), onFailure);
    }

    private PageContinuation<MediaGroup> nextVisible(VideoGroup group,int previous) {
        return new PageContinuation<>(new PageContinuation.Source<MediaGroup>() {
            public String cursor() { return group.getNextPageKey(); }
            public io.reactivex.Observable<MediaGroup> fetch() {
                return classified(PrivateSession.active() ? PrivateSearch.more(group.getNextPageKey()) :
                        getContentService().continueGroupObserve(group.getMediaGroup()));
            }
            public boolean visible(MediaGroup page) {
                VideoGroup.from(group,page);
                refine(group,previous);
                return !group.isEmpty() && group.getVideos().size() > previous;
            }
        },5);
    }

    private void continueGroup(VideoGroup group, Runnable onFailure) {
        if (scope == SUBSCRIPTIONS && history != null) {
            if (group == subscriptionResults && moreHistory()) searchOlder();
            else if (onFailure != null && !scanning) onFailure.run();
            return;
        }
        if (RxHelper.isAnyActionRunning(mScrollAction)) {
            if (onFailure != null) onFailure.run();
            return;
        }

        if (getView() == null) {
            return;
        }

        Log.d(TAG, "continueGroup: start continue group: " + group.getTitle());

        getView().showProgressBar(true);

        int previous = group.isEmpty() ? 0 : group.getVideos().size();
        mScrollAction = nextVisible(group,previous).load().subscribe(
                        page -> {
                            if (getView() == null) return;
                            getView().showProgressBar(false);
                            getView().updateSearch(group);
                            mBrowseProcessor.process(group);
                        },
                        error -> {
                            Log.e(TAG, "continueGroup error: %s", error.getMessage());
                            if (onFailure != null) onFailure.run();
                            if (getView() != null) {
                                getView().showProgressBar(false);
                            }
                        },
                        () -> {
                            if (getView() != null) {
                                getView().showProgressBar(false);
                            }
                        }
                );
    }

    @Override
    public void onScrollEnd(Video item) {
        if (item == null) {
            Log.e(TAG, "Can't scroll. Video is null.");
            return;
        }

        if (item.getGroup() == null) {
            Log.e(TAG, "Can't scroll. Video group is null.");
            return;
        }

        VideoGroup group = item.getGroup();

        Log.d(TAG, "onScrollEnd: Group title: " + group.getTitle());

        continueGroup(group, null);
    }

    public void startVoice() {
        startSearch(null, true, false);
    }

    public void startSearch(String searchText) {
        startSearch(searchText, false, false);
    }

    public void startPlay(String searchText) {
        startSearch(searchText, false, true);
    }

    public Video getCurrentVideo() {
        return mCurrentVideo;
    }

    private void startSearch(String searchText, boolean isVoice, boolean startPlay) {
        EmbeddedHost host = getContext() instanceof EmbeddedHost ? (EmbeddedHost) getContext() : null;
        if (host != null && host.embeddedSearch() == this) {
            boolean created = getView() != null;
            boolean newRequest = searchText != null || isVoice || startPlay;
            if (newRequest) {
                mSearchText = searchText;
                mIsVoice = isVoice;
                mStartPlay = startPlay;
            }
            host.showSearch();
            // The first request runs in onViewInitialized. Reopening must not reset results.
            if (created && newRequest) startSearchInt();
            return;
        }
        mSearchText = searchText;
        mIsVoice = isVoice;
        mStartPlay = startPlay;

        getViewManager().startView(SearchView.class);
        startSearchInt();
    }

    private void startSearchInt() {
        if (getView() == null) {
            return;
        }

        if ((mIsVoice || getSearchData().isInstantVoiceSearchEnabled()) && mSearchText == null) {
            getView().startVoiceRecognition();
        } else {
            getView().startSearch(mSearchText);
        }
    }

    public void onSearchSettingsClicked() {
        if (getView() == null) {
            return;
        }

        showSettingsDialog();
    }

    public void disposeActions() {
        RxHelper.disposeActions(mLoadAction, mScrollAction);
        history = null;
        scanning = false;
        subscriptionResults = null;
        subscriptionIds.clear();
        detector = null;
        if (getView() != null) {
            getView().showProgressBar(false);
        }
        if (!PrivateSession.active() && getSearchData().isSearchHistoryDisabled()) {
            MediaServiceManager.instance().clearSearchHistory();
        }
        mBrowseProcessor.dispose();
    }

    private void showSettingsDialog() {
        AppDialogPresenter settingsPresenter = AppDialogPresenter.instance(getContext());

        appendFilterByDateCategory(settingsPresenter);
        appendFilterByDurationCategory(settingsPresenter);
        appendFilterByTypeCategory(settingsPresenter);
        appendFilterByFeatureCategory(settingsPresenter);
        appendSortByCategory(settingsPresenter);

        settingsPresenter.showDialog(getContext().getString(R.string.settings_search));
    }

    private void appendFilterByDateCategory(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        for (int[] pair : new int[][] {
                {R.string.upload_date_any, 0},
                {R.string.upload_date_last_hour, SearchOptions.UPLOAD_DATE_LAST_HOUR},
                {R.string.upload_date_today, SearchOptions.UPLOAD_DATE_TODAY},
                {R.string.upload_date_this_week, SearchOptions.UPLOAD_DATE_THIS_WEEK},
                {R.string.upload_date_this_month, SearchOptions.UPLOAD_DATE_THIS_MONTH},
                {R.string.upload_date_this_year, SearchOptions.UPLOAD_DATE_THIS_YEAR}}) {
            options.add(UiOptionItem.from(getContext().getString(pair[0]),
                    optionItem -> {
                        mUploadDateOptions = pair[1];
                        loadSearchResult();
                    },
                    mUploadDateOptions == pair[1]));
        }

        settingsPresenter.appendRadioCategory(getContext().getString(R.string.upload_date), options);
    }

    private void appendFilterByDurationCategory(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        for (int[] pair : new int[][] {
                {R.string.video_duration_any, 0},
                {R.string.video_duration_under_4, SearchOptions.DURATION_UNDER_4},
                {R.string.video_duration_between_4_20, SearchOptions.DURATION_BETWEEN_4_20},
                {R.string.video_duration_over_20, SearchOptions.DURATION_OVER_20}}) {
            options.add(UiOptionItem.from(getContext().getString(pair[0]),
                    optionItem -> {
                        mDurationOptions = pair[1];
                        loadSearchResult();
                    },
                    mDurationOptions == pair[1]));
        }

        settingsPresenter.appendRadioCategory(getContext().getString(R.string.video_duration), options);
    }

    private void appendFilterByTypeCategory(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        for (int[] pair : new int[][] {
                {R.string.content_type_any, 0},
                {R.string.content_type_video, SearchOptions.TYPE_VIDEO},
                {R.string.content_type_channel, SearchOptions.TYPE_CHANNEL},
                {R.string.content_type_playlist, SearchOptions.TYPE_PLAYLIST},
                {R.string.content_type_movie, SearchOptions.TYPE_MOVIE}}) {
            options.add(UiOptionItem.from(getContext().getString(pair[0]),
                    optionItem -> {
                        mTypeOptions = pair[1];
                        loadSearchResult();
                    },
                    mTypeOptions == pair[1]));
        }

        settingsPresenter.appendRadioCategory(getContext().getString(R.string.content_type), options);
    }

    private void appendFilterByFeatureCategory(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        for (int[] pair : new int[][] {
                {R.string.video_feature_live, SearchOptions.FEATURE_LIVE},
                {R.string.video_feature_4k, SearchOptions.FEATURE_4K},
                {R.string.video_feature_hdr, SearchOptions.FEATURE_HDR}}) {
            options.add(UiOptionItem.from(getContext().getString(pair[0]),
                    optionItem -> {
                        mFeatureOptions = optionItem.isSelected() ? mFeatureOptions | pair[1] : mFeatureOptions & ~pair[1];
                        loadSearchResult();
                    },
                    (mFeatureOptions & pair[1]) == pair[1]));
        }

        settingsPresenter.appendCheckedCategory(getContext().getString(R.string.video_features), options);
    }

    private void appendSortByCategory(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        for (int[] pair : new int[][] {
                {R.string.sort_by_relevance, 0},
                {R.string.sort_by_date, SearchOptions.SORT_BY_UPLOAD_DATE},
                {R.string.sort_by_views, SearchOptions.SORT_BY_VIEW_COUNT},
                {R.string.sort_by_rating, SearchOptions.SORT_BY_RATING}}) {
            options.add(UiOptionItem.from(getContext().getString(pair[0]),
                    optionItem -> {
                        mSortingOptions = pair[1];
                        loadSearchResult();
                    },
                    mSortingOptions == pair[1]));
        }

        settingsPresenter.appendRadioCategory(getContext().getString(R.string.search_sorting), options);
    }

    public void forceFinish() {
        if (getView() != null) {
            getView().finishReally();
        }
    }

    private void startPlayFirstVideo(VideoGroup group) {
        if (!mStartPlay || group == null || group.isEmpty()) {
            return;
        }

        mStartPlay = false;

        for (Video video : group.getVideos()) {
            if (video.videoId != null) {
                PlaybackPresenter.instance(getContext()).openVideo(video);
                break;
            }
        }
    }

    private void loadSearchResult() {
        if (getView() == null) {
            return;
        }

        String searchText = getView().getSearchText();

        if (searchText != null && !searchText.isEmpty()) {
            loadSearchResult(searchText);
        }
    }
}
