package com.liskovsoft.smartyoutubetv2.tv.ui.search.tags;

import com.liskovsoft.smartyoutubetv2.tv.ui.browse.BrowseActivity;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos;
import android.widget.*;
import android.view.View;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.RecentQueries;
import android.os.Bundle;
import android.speech.SpeechRecognizer;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.leanback.widget.HeaderItem;
import androidx.leanback.widget.ListRow;
import androidx.leanback.widget.ObjectAdapter;
import androidx.leanback.widget.Presenter;
import androidx.recyclerview.widget.RecyclerView;

import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.search.MediaServiceSearchTagProvider;
import com.liskovsoft.smartyoutubetv2.common.app.models.search.vineyard.Tag;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.SearchPresenter;
import com.liskovsoft.smartyoutubetv2.common.misc.CrashRestorer;
import com.liskovsoft.smartyoutubetv2.common.prefs.SearchData;
import com.liskovsoft.smartyoutubetv2.tv.adapter.VideoGroupObjectAdapter;
import com.liskovsoft.smartyoutubetv2.tv.presenter.ShortsCardPresenter;
import com.liskovsoft.smartyoutubetv2.tv.presenter.VideoCardPresenter;
import com.liskovsoft.smartyoutubetv2.tv.presenter.base.OnItemLongPressedListener;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.LeanbackActivity;
import com.liskovsoft.smartyoutubetv2.tv.ui.search.tags.vineyard.SearchTagsFragmentBase;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;

public class SearchTagsFragment extends SearchTagsFragmentBase {
    private static final String TAG = SearchTagsFragment.class.getSimpleName();
    private SearchPresenter mSearchPresenter;
    private Map<Integer, VideoGroupObjectAdapter> mSearchGroupAdapters;
    private String mSearchQuery;
    private LinearLayout feedback, filters;
    private int scope, order;
    private int dp(int size) { return Math.round(size*getResources().getDisplayMetrics().density); }

    private Button chip(String label,boolean active,Runnable click) {
        Button b = new Button(requireContext(),null,android.R.attr.borderlessButtonStyle);
        b.setText(label);
        b.setSingleLine();
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setSelected(active);
        b.setTextColor(active ? 0xff221416 : 0xffffffff);
        b.setPadding(dp(16),0,dp(16),0);
        android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
        pill.setColor(active ? 0xffff928a : 0xff25252b);
        pill.setCornerRadius(dp(22));
        b.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33ffffff),new android.graphics.drawable.InsetDrawable(pill,dp(3)),null));
        b.setOnClickListener(v -> click.run());
        return b;
    }

    private void setupFilters() {
        if (!isTabletSearch() || !(getView() instanceof FrameLayout)) return;
        HorizontalScrollView strip = new HorizontalScrollView(requireContext());
        filters = new LinearLayout(requireContext());
        strip.addView(filters);
        strip.setHorizontalScrollBarEnabled(false);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-1,dp(48));
        params.setMarginStart(dp(24));
        params.setMarginEnd(dp(12));
        params.topMargin = dp(86);
        ((FrameLayout)getView()).addView(strip,params);
        View bar = getView().findViewById(R.id.lb_search_bar);
        if (bar != null) bar.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (b > 0 && params.topMargin != b) {
                params.topMargin = b;
                strip.setLayoutParams(params);
            }
        });
        drawFilters();
    }

    private void drawFilters() {
        if (filters == null) return;
        filters.removeAllViews();
        int[] labels = {R.string.pad_search_all,R.string.pad_videos,R.string.header_channels,R.string.header_playlists,
                R.string.badge_live,R.string.header_shorts,R.string.header_subscriptions};
        int[] orders = {R.string.sort_by_relevance,R.string.sort_by_date,R.string.sort_by_views,R.string.pad_duration_order};
        for (int i=0;i<labels.length;i++) {
            int id = i;
            Button b = chip(getString(labels[i]),scope == i,() -> {
                scope = id;
                if (scope == SearchPresenter.SUBSCRIPTIONS) order = 0;
                runFilter();
            });
            if (id == SearchPresenter.SUBSCRIPTIONS) b.setContentDescription(getString(R.string.pad_sub_scope));
            filters.addView(b,-2,dp(48));
        }
        if (OfflineVideos.hasSavedVideos(requireContext())) {
            filters.addView(chip(getString(R.string.tablet_downloads),false,() ->
                    com.liskovsoft.smartyoutubetv2.tv.ui.browse.DownloadLibrary.show(requireActivity(),false,
                            getSearchBarText() == null ? "" : getSearchBarText())), -2,dp(48));
        }
        if (scope != SearchPresenter.SUBSCRIPTIONS) {
            Button sort = chip(getString(orders[order])+" ▾",order != 0,() -> {});
            sort.setOnClickListener(anchor -> {
                PopupMenu menu = new PopupMenu(requireContext(),anchor);
                for (int i=0;i<orders.length;i++) {
                    int id = i;
                    menu.getMenu().add(orders[i]).setOnMenuItemClickListener(item -> {
                        order = id;
                        runFilter();
                        return true;
                    });
                }
                menu.show();
            });
            filters.addView(sort,-2,dp(48));
        }
    }

    private void runFilter() {
        mSearchPresenter.filter(scope,order);
        drawFilters();
        String query = getSearchBarText();
        if (!TextUtils.isEmpty(query)) mSearchPresenter.onSearch(query);
        else openTouchKeyboard();
    }

    private void recent() {
        java.util.List<String> values = RecentQueries.list(requireContext());
        if (values.isEmpty()) return;
        feedback.removeAllViews();
        TextView heading = new TextView(requireContext());
        heading.setText(R.string.pad_search_recent);
        heading.setTextColor(0xffdedee4);
        heading.setTextSize(18);
        feedback.addView(heading);
        HorizontalScrollView scroll = new HorizontalScrollView(requireContext());
        LinearLayout row = new LinearLayout(requireContext());
        scroll.addView(row);
        feedback.addView(scroll,-1,-2);
        for (String value : values) {
            Button entry = chip(value,false,() -> startSearch(value,false));
            entry.setMaxWidth(dp(270));
            row.addView(entry,-2,dp(50));
            Button remove = chip("×",false,() -> {
                RecentQueries.update(requireContext(),value,true);
                searchStatus("",false,false);
            });
            remove.setMinWidth(0);
            remove.setContentDescription(getString(R.string.remove_from_search_history)+" "+value);
            row.addView(remove,dp(50),dp(50));
        }
    }

    @Override public boolean isTabletSearch() {
        return getActivity() != null && com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(getActivity());
    }

    @Override public void searchStatus(String query, boolean loading, boolean error) {
        if (!isTabletSearch() || getView() == null) return;
        if (feedback == null || feedback.getParent() != getView()) {
            feedback = new LinearLayout(requireContext());
            feedback.setOrientation(LinearLayout.VERTICAL);
            feedback.setGravity(android.view.Gravity.CENTER);
            feedback.setAccessibilityLiveRegion(1);
            ((FrameLayout)getView()).addView(feedback,new FrameLayout.LayoutParams(-1,-2,android.view.Gravity.CENTER));
        }
        feedback.removeAllViews();
        if (!mSearchGroupAdapters.isEmpty()) return;
        boolean initial = TextUtils.isEmpty(query);
        boolean offline = error && OfflineVideos.disconnected(requireContext());
        TextView message = new TextView(requireContext());
        message.setText(initial ? R.string.pad_prompt : loading ? R.string.pad_searching :
                offline ? R.string.tablet_offline : error ? R.string.pad_search_error : R.string.pad_no_results);
        if (loading) {
            message.setPadding(0,Math.round(112*getResources().getDisplayMetrics().density),0,0);
        }
        message.setTextSize(18);
        message.setGravity(android.view.Gravity.CENTER);
        feedback.addView(message);
        if (initial) recent();
        if (error) {
            Button retry = new Button(requireContext());
            retry.setText(R.string.tablet_retry);
            retry.setOnClickListener(v -> mSearchPresenter.onSearch(query));
            styleAction(retry,true);
            if (offline) {
                message.postDelayed(new Runnable() {
                    @Override public void run() {
                        if (!isAdded() || !message.isAttachedToWindow()) return;
                        if (OfflineVideos.disconnected(requireContext())) message.postDelayed(this,3000);
                        else message.setText(R.string.pad_reconnected);
                    }
                },2500);
            }
            if (!OfflineVideos.hasSavedVideos(requireContext())) return;
            Button local = new Button(requireContext());
            local.setText(R.string.pad_search_library);
            local.setOnClickListener(v -> com.liskovsoft.smartyoutubetv2.tv.ui.browse.DownloadLibrary.show(requireActivity(),false,query));
            styleAction(local,false);
        }
    }

    private void styleAction(Button button,boolean primary) {
        float density = getResources().getDisplayMetrics().density;
        int pad = Math.round(24*density);
        button.setPadding(pad,0,pad,0);
        button.setMinWidth(Math.round(180*density));
        button.setAllCaps(false);
        button.setTextColor(primary ? 0xff241210 : 0xffffffff);
        android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
        shape.setCornerRadius(pad);
        shape.setColor(primary ? 0xffff8279 : 0xff28282c);
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33ffffff),shape,null));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2,-2);
        params.topMargin = Math.round(12*density);
        feedback.addView(button,params);
    }

    @Override public void onDestroyView() {
        feedback = null;
        filters = null;
        super.onDestroyView();
    }
    private String mNewQuery;
    private VideoCardPresenter mCardPresenter;
    private ShortsCardPresenter mShortsPresenter;
    private SearchData mSearchData;
    private boolean mIsFragmentCreated;
    private CrashRestorer mCrashRestorer;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(null); // Real restore takes place in the presenter

        if (getContext() == null) {
            throw new IllegalStateException("Can't create SearchTagsFragment: the context is null");
        }

        mCrashRestorer = new CrashRestorer(getContext(), savedInstanceState);
        mIsFragmentCreated = true;
        mSearchPresenter = SearchPresenter.instance(getContext());
        mSearchPresenter.setView(this);
        mCardPresenter = new VideoCardPresenter();
        mShortsPresenter = new ShortsCardPresenter();
        mSearchGroupAdapters = new HashMap<>();
        mSearchData = SearchData.instance(getContext());

        setupEventListeners();
        setKeyboardAutoShowEnabled(mSearchData.isKeyboardAutoShowEnabled());
        setKeyboardFixEnabled(mSearchData.isKeyboardFixEnabled());
        setTypingCorrectionDisabled(mSearchData.isTypingCorrectionDisabled());
    }

    private void setupEventListeners() {
        ItemViewLongPressedListener listener = new ItemViewLongPressedListener();
        mCardPresenter.setOnItemViewLongPressedListener(listener);
        mShortsPresenter.setOnItemViewLongPressedListener(listener);
        setSearchTagsLongPressListener(listener);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);

        // Called when the activity is paused
        mCrashRestorer.persistVideo(outState, mSearchPresenter.getCurrentVideo());
    }

    @Override
    public void onActivityCreated(@Nullable Bundle savedInstanceState) {
        super.onActivityCreated(savedInstanceState);

        setupFilters();
        searchStatus("",false,false);
        mSearchPresenter.onViewInitialized();

        // Restore state after crash
        mCrashRestorer.restorePlayback();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        mSearchPresenter.onViewDestroyed();
    }

    @Override
    public void onResume() {
        super.onResume();

        if (!mIsFragmentCreated) {
            mSearchPresenter.onViewResumed();
        }

        mIsFragmentCreated = false;
        drawFilters();
        if (isTabletSearch() && TextUtils.isEmpty(getSearchBarText())) searchStatus("",false,false);
    }

    @Override
    public void updateSearch(VideoGroup group) {
        if (isComputingLayout(group)) {
            return;
        }

        freeze(true);

        update(group);
        if (feedback != null && !mSearchGroupAdapters.isEmpty()) feedback.removeAllViews();

        freeze(false);
    }

    @Override
    public void clearSearch() {
        mSearchQuery = null;

        for (VideoGroupObjectAdapter adapter : mSearchGroupAdapters.values()) {
            adapter.clear();
        }

        mSearchGroupAdapters.clear();

        ObjectAdapter resultsAdapter = getResultsAdapter();

        if (resultsAdapter == null) {
            return;
        }

        int size = resultsAdapter.size();
        int index = 0;

        for (int i = 0; i < size; i++) {
            Object row = resultsAdapter.get(index);
            if (row instanceof ListRow &&
                    ((ListRow) row).getAdapter() instanceof VideoGroupObjectAdapter) {
                // Notify about changes (could help with search autofocus)
                detachAdapter(index);
            } else {
                index++;
            }
        }
    }

    @Override
    public void clearSearchTags() {
        clearTags();
    }

    @Override
    public void removeSearchTag(Tag tag) {
        removeTag(tag);
    }

    @Override
    public void setTagsProvider(MediaServiceSearchTagProvider provider) {
        setSearchTagsProvider(provider);
    }

    @Override
    public void startSearch(String searchText) {
        startSearch(searchText, false);
    }

    @Override
    public String getSearchText() {
        return getSearchBarText();
    }

    @Override
    public void startVoiceRecognition() {
        startSearch(null, true);
    }

    @Override
    public boolean onQueryTextChange(String newQuery) {
        if (isTabletSearch()) {
            if (TextUtils.isEmpty(newQuery)) {
                mSearchPresenter.disposeActions();
                clearSearch();
                showProgressBar(false);
                searchStatus("",false,false);
            } else if (feedback != null) feedback.removeAllViews();
        }
        if (!isTabletSearch() || !TextUtils.isEmpty(newQuery) || RecentQueries.list(requireContext()).isEmpty())
            loadSearchTags(newQuery);
        else clearSearchTags();

        // Commit on voice input.
        // Note, that voice detection is far from ideal and may results duplicate search loading.
        if (isVoiceQuery(newQuery)) {
            loadSearchResult(newQuery);
        }

        return true;
    }

    @Override
    public boolean onQueryTextSubmit(String query) {
        if (isTabletSearch()) RecentQueries.update(requireContext(),query,false);
        loadSearchResult(query);
        return true;
    }

    @Override
    protected void focusOnResults() {
        if (mSearchData.isFocusOnResultsEnabled() && !TextUtils.isEmpty(mNewQuery)) {
            super.focusOnResults();
            if (getRowsSupportFragment() != null) {
                // Move selection to the videos (second row)
                getRowsSupportFragment().setSelectedPosition(findResultsIndex());
            }
        }
    }

    /**
     * Usually, but not always: first row - tags, second row is video results
     */
    private int findResultsIndex() {
        ObjectAdapter rows = getResultsAdapter();

        int index = -1;

        for (int i = 0; i < rows.size(); i++) {
            Object row = rows.get(i);
            if (row instanceof ListRow &&
                ((ListRow) row).getAdapter() instanceof VideoGroupObjectAdapter) {
                index = i;
                break;
            }
        }

        return index;
    }

    @Override
    protected void onItemViewClicked(Object item) {
        if (item instanceof Video) {
            mSearchPresenter.onVideoItemClicked((Video) item);
        } else if (item instanceof Tag) {
            startSearch(((Tag) item).tag, false);
        }
    }

    @Override
    protected void onItemViewSelected(Object item) {
        if (item instanceof Video) {
            mSearchPresenter.onVideoItemSelected((Video) item);
            checkScrollEnd((Video) item);
        }
    }

    /**
     * Fix: voice search: autofocus on results (mNewQuery is null)
     */
    @Override
    protected void submitQuery(String query) {
        mNewQuery = query;
        super.submitQuery(query);
    }

    @Override
    public void onSearchSettingsClicked() {
        mSearchPresenter.onSearchSettingsClicked();
    }

    private void checkScrollEnd(Video item) {
        VideoGroupObjectAdapter resultsAdapter = getItemResultsAdapter(item);

        if (resultsAdapter == null) {
            return;
        }

        int size = resultsAdapter.size();
        int index = resultsAdapter.indexOf(item);

        if (index > (size - ViewUtil.ROW_SCROLL_CONTINUE_NUM)) {
            mSearchPresenter.onScrollEnd((Video) resultsAdapter.get(size - 1));
        }
    }

    private VideoGroupObjectAdapter getItemResultsAdapter(Video item) {
        for (VideoGroupObjectAdapter adapter : mSearchGroupAdapters.values()) {
            int index = adapter.indexOf(item);

            if (index != -1) {
                return adapter;
            }
        }
        
        return null;
    }

    private void startSearch(String searchText, boolean enableRecognition) {
        mNewQuery = null;

        if (searchText != null) {
            setSearchQuery(searchText, true);
        } else {
            selectAllText();
            if (!isTabletSearch() || RecentQueries.list(requireContext()).isEmpty()) loadSearchTags("");
            // Show suggested videos on empty search
            loadSearchResult("");

            if (enableRecognition && isRecognitionAvailable()) {
                startRecognition();
            } else {
                focusOnSearchField();
            }
        }

        if (getRowsSupportFragment() != null) {
            // Move selection to the top
            getRowsSupportFragment().setSelectedPosition(0);
        }
    }

    private boolean isRecognitionAvailable() {
        try {
            return SpeechRecognizer.isRecognitionAvailable(getContext());
        } catch (NullPointerException e) {
            // Attempt to invoke virtual method 'android.content.pm.PackageManager android.content.Context.getPackageManager()' on a null object reference
            return false;
        }
    }

    private void update(VideoGroup group) {
        int action = group.getAction();

        if (action == VideoGroup.ACTION_REPLACE) {
            clearSearch();
        } else if (action == VideoGroup.ACTION_SYNC) {
            VideoGroupObjectAdapter adapter = mSearchGroupAdapters.get(group.getId());
            if (adapter != null) {
                adapter.sync(group);
            }
            return;
        }

        if (group.isEmpty()) {
            return;
        }

        HeaderItem rowHeader = new HeaderItem(group.getTitle());
        int mediaGroupId = group.getId(); // Create unique int from category.

        VideoGroupObjectAdapter existingAdapter = mSearchGroupAdapters.get(mediaGroupId);

        if (existingAdapter == null) {
            VideoGroupObjectAdapter mediaGroupAdapter = new VideoGroupObjectAdapter(group, group.isShorts() ? mShortsPresenter : mCardPresenter);

            mSearchGroupAdapters.put(mediaGroupId, mediaGroupAdapter);
            
            attachAdapter(getResultsAdapter().size(), rowHeader, mediaGroupAdapter);
        } else {
            Log.d(TAG, "Continue row %s %s", group.getTitle(), System.currentTimeMillis());

            existingAdapter.add(group); // continue row
        }
    }

    private void loadSearchResult(String searchQuery) {
        // Don't show suggested videos (empty query).
        // They are inaccurate and usually have problems with layout.
        if (!TextUtils.isEmpty(searchQuery) && !searchQuery.equals(mSearchQuery)) {
            mSearchQuery = searchQuery;
            mSearchPresenter.onSearch(searchQuery);
        }
    }

    /**
     * Check that previous query is null
     */
    private boolean isVoiceQuery(String newQuery) {
        if (TextUtils.isEmpty(newQuery)) {
            mNewQuery = null;
            return false;
        }

        boolean isVoice = mNewQuery == null && newQuery.length() > 1;

        mNewQuery = newQuery;

        return isVoice;
    }

    private int findPositionById(int id) {
        if (getResultsAdapter() != null) {
            VideoGroupObjectAdapter needed = mSearchGroupAdapters.get(id);
            for (int i = 0; i < getResultsAdapter().size(); i++) {
                Object row = getResultsAdapter().get(i);

                if (row instanceof ListRow) {
                    // Could be one of those: TagAdapter, VideoGroupObjectAdapter
                    ObjectAdapter adapter = ((ListRow) row).getAdapter();
                    if (adapter == needed) {
                        return i;
                    }
                }
            }
        }

        return -1;
    }

    private boolean isComputingLayout(VideoGroup group) {
        int action = group.getAction();

        // Attempt to fix: IllegalStateException: Cannot call this method while RecyclerView is computing a layout or scrolling
        if (action == VideoGroup.ACTION_SYNC && getRowsSupportFragment() != null && getRowsSupportFragment().getVerticalGridView() != null) {
            int position = findPositionById(group.getId());
            if (position != -1) {
                RecyclerView.ViewHolder viewHolder = getRowsSupportFragment().getVerticalGridView().findViewHolderForAdapterPosition(position);
                if (viewHolder != null) {
                    Object nestedRecyclerView = Helpers.getField(viewHolder, "mNestedRecyclerView");
                    if (nestedRecyclerView instanceof WeakReference) {
                        Object recyclerView = ((WeakReference<?>) nestedRecyclerView).get();
                        return recyclerView instanceof RecyclerView && ((RecyclerView) recyclerView).isComputingLayout();
                    }
                }
            }
        }

        return false;
    }

    public void onFinish() {
        mSearchPresenter.onFinish();
    }

    @Override
    public void finishReally() {
        LeanbackActivity activity = (LeanbackActivity) getActivity();

        if (activity instanceof BrowseActivity) {
            ((BrowseActivity) activity).closeEmbeddedSearch(this);
        } else if (activity != null) {
            activity.finishReally();
        }
    }

    private final class ItemViewLongPressedListener implements OnItemLongPressedListener {
        @Override
        public void onItemLongPressed(Presenter.ViewHolder itemViewHolder, Object item) {
            if (item instanceof Video) {
                mSearchPresenter.onVideoItemLongClicked((Video) item);
            } else if (item instanceof Tag) {
                mSearchPresenter.onTagLongClicked((Tag) item);
                //startSearch(((Tag) item).tag, false);
            }
        }
    }
}
