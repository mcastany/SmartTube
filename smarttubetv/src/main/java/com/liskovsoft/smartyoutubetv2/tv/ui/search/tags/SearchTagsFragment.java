package com.liskovsoft.smartyoutubetv2.tv.ui.search.tags;

import com.liskovsoft.smartyoutubetv2.tv.ui.browse.BrowseActivity;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme;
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
    private String restoredQuery;
    private int[] restoredRows;

    private String searchOwner() {
        return com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(requireContext()).tabletAccountKey("search");
    }
    private LinearLayout feedback, filters;
    private android.widget.ScrollView feedbackScroll;
    private enum ChipFocus { SCOPE, FILTER, SORT }
    private ChipFocus chipFocus = ChipFocus.SCOPE;
    private int scope, order, dateIndex, durationIndex;
    private String channel = "", language = "";
    private boolean unseen, noShorts, uhd, hdr;
    private static final int[] DATES = {0,1,2,4,8,16};
    private static final int[] DURATIONS = {0,32,64,128};

    private void narrow() {
        mSearchPresenter.titleLanguage(language);
        mSearchPresenter.features(uhd,hdr);
        mSearchPresenter.narrow(unseen,noShorts,channel,DATES[dateIndex],DURATIONS[durationIndex]);
    }

    private boolean filtered() {
        return !language.isEmpty() || uhd || hdr || unseen || noShorts || !channel.isEmpty() || dateIndex != 0 || durationIndex != 0;
    }

    private android.widget.Spinner choices(LinearLayout panel,int label,int selected,int... options) {
        TextView heading = new TextView(panel.getContext());
        heading.setText(label);
        heading.setTextColor(TabletTheme.of(requireContext()).muted);
        panel.addView(heading);
        String[] names = new String[options.length];
        for (int i=0;i<names.length;i++) names[i] = getString(options[i]);
        android.widget.Spinner spinner = new android.widget.Spinner(panel.getContext());
        spinner.setContentDescription(getString(label));
        spinner.setAdapter(new android.widget.ArrayAdapter<>(panel.getContext(),
                android.R.layout.simple_spinner_dropdown_item,names));
        spinner.setSelection(selected);
        panel.addView(spinner,-1,dp(52));
        return spinner;
    }

    private void filtersDialog() {
        android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(requireActivity(),R.style.TabletDialog);
        android.widget.ScrollView outer = new android.widget.ScrollView(builder.getContext());
        LinearLayout panel = new LinearLayout(builder.getContext());
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20),dp(16),dp(20),dp(8));
        outer.addView(panel);
        android.widget.Spinner date = choices(panel,R.string.upload_date,dateIndex,R.string.upload_date_any,
                R.string.upload_date_last_hour,R.string.upload_date_today,R.string.upload_date_this_week,
                R.string.upload_date_this_month,R.string.upload_date_this_year);
        android.widget.Spinner duration = choices(panel,R.string.video_duration,durationIndex,R.string.video_duration_any,
                R.string.video_duration_under_4,R.string.video_duration_between_4_20,R.string.video_duration_over_20);
        java.util.List<String> codes = new java.util.ArrayList<>();
        android.widget.Spinner languages = new android.widget.Spinner(panel.getContext());
        if (android.os.Build.VERSION.SDK_INT >= 29 &&
                !com.liskovsoft.smartyoutubetv2.common.app.presenters.PrivateSession.active()) {
            TextView heading = new TextView(panel.getContext());
            heading.setText(R.string.pad_title_language);
            heading.setTextColor(TabletTheme.of(requireContext()).muted);
            panel.addView(heading);
            java.util.Locale locale = getResources().getConfiguration().locale;
            codes.addAll(java.util.Arrays.asList(java.util.Locale.getISOLanguages()));
            java.text.Collator collator = java.text.Collator.getInstance(locale);
            java.util.Collections.sort(codes,(a,b) -> collator.compare(new java.util.Locale(a).getDisplayLanguage(locale),
                    new java.util.Locale(b).getDisplayLanguage(locale)));
            codes.remove(locale.getLanguage());
            codes.add(0,locale.getLanguage());
            java.util.List<String> names = new java.util.ArrayList<>();
            for (String code : codes) names.add(new java.util.Locale(code).getDisplayLanguage(locale));
            codes.add(0,"");
            names.add(0,getString(R.string.pad_any_language));
            codes.add("und");
            names.add(getString(R.string.pad_undetermined));
            languages.setContentDescription(heading.getText());
            languages.setAdapter(new android.widget.ArrayAdapter<>(panel.getContext(),
                    android.R.layout.simple_spinner_dropdown_item,names));
            languages.setSelection(Math.max(0,codes.indexOf(language)));
            panel.addView(languages,-1,dp(52));
        }
        android.widget.EditText author = new android.widget.EditText(panel.getContext());
        author.setHint(R.string.pad_channel_filter);
        author.setText(channel);
        author.setSingleLine();
        panel.addView(author,-1,dp(56));
        android.widget.CheckBox fresh = new android.widget.CheckBox(panel.getContext());
        fresh.setText(R.string.pad_unseen_only);
        fresh.setChecked(unseen);
        panel.addView(fresh,-1,dp(48));
        android.widget.CheckBox exclude = new android.widget.CheckBox(panel.getContext());
        exclude.setText(R.string.pad_no_shorts);
        exclude.setChecked(noShorts);
        panel.addView(exclude,-1,dp(48));
        android.widget.CheckBox high = new android.widget.CheckBox(panel.getContext());
        high.setText(R.string.video_feature_4k);
        high.setChecked(uhd);
        panel.addView(high,-1,dp(48));
        android.widget.CheckBox range = new android.widget.CheckBox(panel.getContext());
        range.setText(R.string.video_feature_hdr);
        range.setChecked(hdr);
        panel.addView(range,-1,dp(48));
        builder.setTitle(R.string.settings_search).setView(outer)
                .setNegativeButton(android.R.string.cancel,null)
                .setNeutralButton(R.string.pad_reset_filters,(d,i) -> resetFilters())
                .setPositiveButton(android.R.string.ok,(d,i) -> {
                    chipFocus = ChipFocus.FILTER;
                    dateIndex = date.getSelectedItemPosition();
                    durationIndex = duration.getSelectedItemPosition();
                    language = codes.isEmpty() ? "" : codes.get(Math.max(0,languages.getSelectedItemPosition()));
                    channel = author.getText().toString().trim();
                    uhd = high.isChecked();
                    hdr = range.isChecked();
                    unseen = fresh.isChecked();
                    noShorts = exclude.isChecked();
                    if (noShorts && scope == SearchPresenter.SHORTS || scope == SearchPresenter.SUBSCRIPTIONS &&
                            (dateIndex != 0 || durationIndex != 0 || uhd || hdr)) scope = SearchPresenter.ALL;
                    runFilter();
                }).show();
    }

    private void resetFilters() {
        chipFocus = ChipFocus.SCOPE;
        scope = SearchPresenter.ALL;
        order = dateIndex = durationIndex = 0;
        channel = language = "";
        unseen = noShorts = uhd = hdr = false;
        runFilter();
    }
    private int dp(int size) { return Math.round(size*getResources().getDisplayMetrics().density); }

    private Button chip(String label,boolean active,Runnable click) {
        Button b = new Button(requireContext(),null,android.R.attr.borderlessButtonStyle);
        b.setText(label);
        b.setSingleLine();
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setSelected(active);
        TabletTheme palette = TabletTheme.of(requireContext());
        b.setTextColor(active ? 0xff221416 : palette.text);
        android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
        pill.setColor(active ? 0xffff928a : palette.light ? palette.rail : 0xff25252b);
        pill.setCornerRadius(dp(22));
        b.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33ffffff),new android.graphics.drawable.InsetDrawable(pill,dp(3)),null));
        b.setPadding(dp(14),0,dp(14),0);
        b.setOnClickListener(v -> click.run());
        return b;
    }

    private void setupFilters() {
        if (!isTabletSearch() || !(getView() instanceof FrameLayout)) return;
        HorizontalScrollView strip = new HorizontalScrollView(requireContext());
        filters = new LinearLayout(requireContext());
        strip.addView(filters);
        strip.setHorizontalScrollBarEnabled(true);
        strip.setScrollbarFadingEnabled(false);
        strip.setHorizontalFadingEdgeEnabled(true);
        strip.setFadingEdgeLength(dp(14));
        strip.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (r-l != or-ol) strip.post(this::revealFilter);
            if (feedback != null) positionFeedback(b);
        });
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-1,dp(48));
        params.setMarginStart(dp(getResources().getConfiguration().smallestScreenWidthDp < 600 ? 12 : 24));
        params.setMarginEnd(dp(12));
        params.topMargin = dp(86);
        ((FrameLayout)getView()).addView(strip,params);
        View bar = getView().findViewById(R.id.lb_search_bar);
        TabletTheme palette = TabletTheme.of(requireContext());
        if (palette.light && bar instanceof androidx.leanback.widget.SearchBar) {
            ((androidx.leanback.widget.SearchBar)bar).setEditorColors(palette.text,palette.muted);
        }
        if (bar != null) bar.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            layoutSearch(bar,strip);
        });
        if (bar != null) getView().addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> layoutSearch(bar,strip));
        drawFilters();
    }

    private void layoutSearch(View bar, HorizontalScrollView strip) {
        if (getView() == null || bar.getBottom() <= 0 || getView().getWidth() == 0) return;
        int width = getView().getWidth();
        boolean compact = getResources().getConfiguration().screenHeightDp < 420 && width >= dp(520);
        FrameLayout.LayoutParams field = (FrameLayout.LayoutParams)bar.getLayoutParams();
        FrameLayout.LayoutParams chips = (FrameLayout.LayoutParams)strip.getLayoutParams();
        if (compactResults != compact) {
            compactResults = compact;
            for (VideoGroupObjectAdapter adapter : mSearchGroupAdapters.values()) {
                if (adapter.size() == 0) continue;
                androidx.leanback.widget.Presenter current = adapter.getPresenter(adapter.get(0));
                if (current == mCardPresenter || current == compactCards)
                    adapter.setPresenterSelector(new androidx.leanback.widget.SinglePresenterSelector(
                            compact ? compactCards : mCardPresenter));
            }
        }
        int fieldWidth = compact ? Math.round(width * .62f) : -1;
        if (field.width != fieldWidth) {
            field.width = fieldWidth;
            bar.setLayoutParams(field);
        }
        int start = compact ? fieldWidth : dp(getResources().getConfiguration().smallestScreenWidthDp < 600 ? 12 : 24);
        int top = compact ? Math.max(0,bar.getBottom()-chips.height) : bar.getBottom();
        if (chips.getMarginStart() != start || chips.topMargin != top) {
            chips.setMarginStart(start);
            chips.topMargin = top;
            strip.setLayoutParams(chips);
        }
        if (getRowsSupportFragment() == null) return;
        androidx.leanback.widget.VerticalGridView grid = getRowsSupportFragment().getVerticalGridView();
        int inset = top + chips.height + dp(8);
        if (grid != null && grid.getPaddingTop() != inset) {
            grid.setWindowAlignmentOffset(inset);
            grid.setPaddingRelative(grid.getPaddingStart(),inset,grid.getPaddingEnd(),grid.getPaddingBottom());
        }
    }

    private void revealFilter() {
        if (filters == null || !filters.isAttachedToWindow()) return;
        View button = filters.findViewWithTag(chipFocus);
        if (button == null) button = filters.findViewWithTag(ChipFocus.SCOPE);
        if (button != null && button.getWidth() > 0) {
            button.requestRectangleOnScreen(new android.graphics.Rect(0,0,button.getWidth(),button.getHeight()),true);
        }
    }

    private void searchDownloads(String query) {
        if (requireActivity() instanceof com.liskovsoft.smartyoutubetv2.tv.ui.browse.BrowseActivity)
            ((com.liskovsoft.smartyoutubetv2.tv.ui.browse.BrowseActivity)requireActivity()).searchDownloads(query);
        else com.liskovsoft.smartyoutubetv2.tv.ui.browse.DownloadLibrary.show(requireActivity(),false,query);
    }

    private void selectScope(int id){
        chipFocus=ChipFocus.SCOPE;
        scope=id;
        if(scope==SearchPresenter.SUBSCRIPTIONS){order=dateIndex=durationIndex=0;uhd=hdr=false;}
        if(scope==SearchPresenter.SHORTS)noShorts=false;
        runFilter();
    }

    private void drawFilters() {
        if (filters == null) return;
        filters.removeAllViews();
        filters.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            final View owner = filters;
            @Override public boolean onPreDraw() {
                owner.getViewTreeObserver().removeOnPreDrawListener(this);
                if (owner == filters) revealFilter();
                return true;
            }
        });
        int[] labels = {R.string.pad_search_all,R.string.pad_videos,R.string.header_channels,R.string.header_playlists,
                R.string.badge_live,R.string.header_shorts,R.string.header_subscriptions,R.string.content_type_movie};
        int[] orders = {R.string.sort_by_relevance,R.string.sort_by_date,R.string.sort_by_views,R.string.pad_duration_order,R.string.sort_by_rating};
        android.content.res.Configuration config=getResources().getConfiguration();
        boolean condensed=config.screenWidthDp<360 || (config.fontScale>=1.3f && config.screenWidthDp<600);
        java.util.List<Integer> choices=new java.util.ArrayList<>();
        if(condensed){
            Button category=chip(getString(labels[scope])+" ▾",true,()->{});
            category.setTag(ChipFocus.SCOPE);
            category.setMaxWidth(Math.max(dp(112),dp(config.screenWidthDp)/2));
            category.setEllipsize(TextUtils.TruncateAt.END);
            category.setOnClickListener(anchor->{
                PopupMenu menu=new PopupMenu(requireContext(),anchor);
                for(int id:choices){
                    menu.getMenu().add(labels[id]).setCheckable(true).setChecked(id==scope)
                            .setOnMenuItemClickListener(item->{selectScope(id);return true;});
                }
                menu.show();
            });
            filters.addView(category,-2,dp(48));
        }
        for (int i=0;i<labels.length;i++) {
            int id = i;
            if (id == SearchPresenter.SUBSCRIPTIONS && (!signedIn() || com.liskovsoft.smartyoutubetv2.common.app.presenters.PrivateSession.active())) continue;
            if (id == SearchPresenter.SHORTS && com.liskovsoft.smartyoutubetv2.common.app.presenters.ShortsPolicy.hidden(requireContext())) continue;
            choices.add(id);
            if(!condensed){
                Button b = chip(getString(labels[i]),scope == i,() -> selectScope(id));
                if (scope == id) b.setTag(ChipFocus.SCOPE);
                if (id == SearchPresenter.SUBSCRIPTIONS) b.setContentDescription(getString(R.string.pad_sub_scope));
                LinearLayout.LayoutParams slot = new LinearLayout.LayoutParams(-2,dp(48));
                slot.setMarginEnd(dp(2));
                filters.addView(b,slot);
            }
            if (id == SearchPresenter.SUBSCRIPTIONS && scope == id && mSearchPresenter.moreHistory()) {
                Button older = chip(getString(R.string.pad_older_subs),false,mSearchPresenter::searchOlder);
                older.setContentDescription(getString(R.string.pad_older_pages,mSearchPresenter.historyPages()));
                filters.addView(older,-2,dp(48));
            }

        }
        if (OfflineVideos.hasSavedVideos(requireContext())) {
            filters.addView(chip(getString(R.string.tablet_downloads),false,() ->
                    searchDownloads(getSearchBarText() == null ? "" : getSearchBarText())), -2,dp(48));
        }
        Button refine = chip(getString(R.string.pad_filter),filtered(),this::filtersDialog);
        refine.setTag(ChipFocus.FILTER);
        filters.addView(refine,-2,dp(48));
        if (scope != SearchPresenter.ALL || order != 0 || filtered())
            filters.addView(chip(getString(R.string.pad_reset_filters),false,this::resetFilters),-2,dp(48));
        if (scope != SearchPresenter.SUBSCRIPTIONS) {
            Button sort = chip(getString(orders[order])+" ▾",order != 0,() -> {});
            sort.setTag(ChipFocus.SORT);
            sort.setContentDescription(getString(R.string.pad_sort_search,getString(orders[order])));
            sort.setOnClickListener(anchor -> {
                PopupMenu menu = new PopupMenu(requireContext(),anchor);
                for (int i=0;i<orders.length;i++) {
                    int id = i;
                    menu.getMenu().add(orders[i]).setOnMenuItemClickListener(item -> {
                        chipFocus = ChipFocus.SORT;
                        order = id;
                        runFilter();
                        return true;
                    });
                }
                menu.show();
            });
            sort.setTextColor(order == 0 ? TabletTheme.of(requireContext()).accent : 0xff221416);
            filters.addView(sort,-2,dp(48));
        }
    }

    private boolean signedIn() {
        return com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().getSelectedAccount() != null;
    }

    private void dismissKeyboard() {
        if (getView() != null) ((android.view.inputmethod.InputMethodManager)requireContext()
                .getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(getView().getWindowToken(),0);
    }

    private void runFilter() {
        narrow();
        mSearchPresenter.filter(scope,order);
        drawFilters();
        String query = getSearchBarText();
        if (!TextUtils.isEmpty(query)) { dismissKeyboard(); mSearchPresenter.onSearch(query); }
        else openTouchKeyboard();
    }

    private void recentFeedback(Button button){
        android.graphics.drawable.GradientDrawable mask=new android.graphics.drawable.GradientDrawable();
        mask.setColor(android.graphics.Color.WHITE);
        mask.setCornerRadius(dp(24));
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(TabletTheme.of(requireContext()).ripple),null,mask));
    }

    private void recent() {
        java.util.List<String> values = RecentQueries.list(requireContext());
        if (values.isEmpty()) return;
        feedback.removeAllViews();
        TextView heading = new TextView(requireContext());
        heading.setText(R.string.pad_search_recent);
        heading.setTextColor(TabletTheme.of(requireContext()).muted);
        heading.setTextSize(18);
        LinearLayout header = new LinearLayout(requireContext());
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        boolean phone = getResources().getConfiguration().smallestScreenWidthDp < 600;
        header.addView(heading,new LinearLayout.LayoutParams(phone ? 0 : -2,-2,phone ? 1 : 0));
        header.addView(chip(getString(R.string.pad_clear_queries),false,() ->
                new android.app.AlertDialog.Builder(requireContext(),R.style.TabletDialog)
                        .setMessage(R.string.pad_clear_recent_prompt)
                        .setNegativeButton(android.R.string.cancel,null)
                        .setPositiveButton(R.string.pad_clear_queries,(dialog,index) -> {
                            if (!isAdded()) return;
                            RecentQueries.clear(requireContext());
                            searchStatus(getSearchBarText(),false,false);
                        }).show()),-2,dp(48));
        feedback.addView(header,phone ? -1 : -2,-2);
        HorizontalScrollView scroll = new HorizontalScrollView(requireContext());
        LinearLayout row = new LinearLayout(requireContext());
        scroll.addView(row);
        feedback.addView(scroll,-1,-2);
        for (String value : values) {
            Button entry = chip(value,false,() -> startSearch(value,false));
            LinearLayout pair=new LinearLayout(requireContext());
            android.graphics.drawable.GradientDrawable pill=new android.graphics.drawable.GradientDrawable();
            pill.setColor(TabletTheme.of(requireContext()).light?TabletTheme.of(requireContext()).rail:0xff25252b);
            pill.setCornerRadius(dp(24));
            pair.setBackground(pill);
            pair.setGravity(android.view.Gravity.CENTER_VERTICAL);
            entry.setMinHeight(dp(50));
            LinearLayout.LayoutParams space=new LinearLayout.LayoutParams(-2,-2);
            space.setMarginEnd(dp(8));
            row.addView(pair,space);
            recentFeedback(entry);
            entry.setMaxWidth(Math.min(dp(270),Math.max(dp(120),getResources().getDisplayMetrics().widthPixels-dp(130))));
            entry.setEllipsize(android.text.TextUtils.TruncateAt.END);
            pair.addView(entry,-2,-2);
            Button remove = chip("×",false,() -> {
                RecentQueries.update(requireContext(),value,true);
                searchStatus("",false,false);
            });
            remove.setContentDescription(getString(R.string.remove_from_search_history)+" "+value);
            remove.setPadding(0,0,0,0);
            remove.setTextSize(22);
            remove.setTextColor(TabletTheme.of(requireContext()).accent);
            recentFeedback(remove);
            remove.setMinHeight(dp(50));
            remove.setMinWidth(dp(50));
            pair.addView(remove,-2,-2);
        }
    }

    @Override public boolean isTabletSearch() {
        return getActivity() != null && com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(getActivity());
    }

    private void positionFeedback(int bottom) {
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams)feedbackScroll.getLayoutParams();
        bottom += dp(12);
        if (lp.topMargin != bottom) {
            lp.topMargin = bottom;
            feedbackScroll.setLayoutParams(lp);
        }
    }

    @Override public void searchStatus(String query, boolean loading, boolean error) {
        if (!isTabletSearch() || getView() == null) return;
        if (feedbackScroll == null || feedbackScroll.getParent() != getView()) {
            feedback = new LinearLayout(requireContext());
            feedback.setOrientation(LinearLayout.VERTICAL);
            int inset = dp(getResources().getConfiguration().smallestScreenWidthDp < 600 ? 16 : 24);
            feedback.setPadding(inset,0,inset,0);
            feedback.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
            feedback.setAccessibilityLiveRegion(1);
            feedbackScroll = new android.widget.ScrollView(requireContext());
            feedbackScroll.addView(feedback,-1,-2);
            ((FrameLayout)getView()).addView(feedbackScroll,new FrameLayout.LayoutParams(-1,-2,android.view.Gravity.TOP | android.view.Gravity.START));
            if (filters != null && filters.getParent() instanceof View) positionFeedback(((View)filters.getParent()).getBottom());
        }
        feedback.removeAllViews();
        if (!loading && !error && !mSearchGroupAdapters.isEmpty() && restoredRows != null &&
                TextUtils.equals(query,restoredQuery) && getRowsSupportFragment() != null) {
            com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.TouchPosition.restoreRows(
                    getRowsSupportFragment().getVerticalGridView(),restoredRows);
            restoredRows = null;
            restoredQuery = null;
        }
        if (scope == SearchPresenter.SUBSCRIPTIONS) drawFilters();
        if (!mSearchGroupAdapters.isEmpty()) {
            if (error && mSearchPresenter.moreHistory())
                android.widget.Toast.makeText(requireContext(),R.string.pad_search_error,android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        // Empty queries already have a search-field hint. Leave the suggestions row unobstructed.
        if (TextUtils.isEmpty(query)) {
            if (!RecentQueries.list(requireContext()).isEmpty()) {
                clearTags();
                recent();
            }
            return;
        }
        boolean offline = error && OfflineVideos.disconnected(requireContext());
        TextView message = new TextView(requireContext());
        message.setText(loading ? R.string.pad_searching :
                offline ? R.string.tablet_offline : error ? R.string.pad_search_error : R.string.pad_no_results);
        message.setTextColor(TabletTheme.of(requireContext()).text);
        message.setTextSize(18);
        message.setGravity(android.view.Gravity.CENTER);
        feedback.addView(message);
        if (!loading && !error) {
            if (scope != SearchPresenter.ALL || filtered()) {
                Button clear = chip(getString(R.string.pad_reset_filters),false,this::resetFilters);
                feedback.addView(clear,-2,dp(50));
            }
            String trimmed = query.trim();
            int lastWord = trimmed.lastIndexOf(' ');
            if (lastWord > 0) {
                String shorter = trimmed.substring(0,lastWord).trim();
                Button alternative = chip(getString(R.string.pad_try_query,shorter),false,() -> startSearch(shorter,false));
                alternative.setSingleLine(true);
                alternative.setEllipsize(TextUtils.TruncateAt.END);
                feedback.addView(alternative,-2,dp(50));
            }
        }
        if (!loading && !error && mSearchPresenter.moreHistory()) {
            Button more = new Button(requireContext());
            more.setText(R.string.pad_older_subs);
            more.setOnClickListener(v -> mSearchPresenter.searchOlder());
            styleAction(more,true);
        }
        if (error) {
            Button retry = new Button(requireContext());
            retry.setText(R.string.tablet_retry);
            retry.setOnClickListener(v -> {
                if (mSearchPresenter.moreHistory()) mSearchPresenter.searchOlder();
                else mSearchPresenter.onSearch(query);
            });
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
            local.setOnClickListener(v -> searchDownloads(query));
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
        feedbackScroll = null;
        feedback = null;
        filters = null;
        super.onDestroyView();
    }
    private String mNewQuery;
    private final CompactResultPresenter compactCards = new CompactResultPresenter();
    private boolean compactResults;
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
        compactCards.setOnItemViewLongPressedListener(listener);
        mShortsPresenter.setOnItemViewLongPressedListener(listener);
        setSearchTagsLongPressListener(listener);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (com.liskovsoft.smartyoutubetv2.common.app.presenters.PrivateSession.active()) return;
        if (isTabletSearch()) {
            if (mSearchData.isSearchHistoryDisabled()) return;
            outState.putString("tablet.owner",searchOwner());
            outState.putString("tablet.query",getSearchBarText());
            if (getRowsSupportFragment() != null && !mSearchGroupAdapters.isEmpty())
                outState.putIntArray("tablet.rows",com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.TouchPosition
                        .saveRows(getRowsSupportFragment().getVerticalGridView()));
        }
        outState.putBoolean("tablet.uhd",uhd);
        outState.putBoolean("tablet.hdr",hdr);
        outState.putInt("tablet.date",dateIndex);
        outState.putInt("tablet.duration",durationIndex);
        outState.putString("tablet.language",language);
        outState.putString("tablet.channel",channel);
        outState.putBoolean("tablet.unseen",unseen);
        outState.putBoolean("tablet.noShorts",noShorts);
        outState.putString("tablet.chip",chipFocus.name());
        outState.putInt("tablet.scope",scope);
        outState.putInt("tablet.order",order);

        // Called when the activity is paused
        mCrashRestorer.persistVideo(outState, mSearchPresenter.getCurrentVideo());
    }

    @Override
    public void onActivityCreated(@Nullable Bundle savedInstanceState) {
        super.onActivityCreated(savedInstanceState);

        if (savedInstanceState != null && isTabletSearch() && !mSearchData.isSearchHistoryDisabled()
                && !com.liskovsoft.smartyoutubetv2.common.app.presenters.PrivateSession.active()
                && searchOwner().equals(savedInstanceState.getString("tablet.owner"))) {
            restoredQuery = savedInstanceState.getString("tablet.query");
            restoredRows = savedInstanceState.getIntArray("tablet.rows");
            mSearchPresenter.restoreQuery(restoredQuery);
            uhd = savedInstanceState.getBoolean("tablet.uhd");
            hdr = savedInstanceState.getBoolean("tablet.hdr");
            dateIndex = savedInstanceState.getInt("tablet.date");
            durationIndex = savedInstanceState.getInt("tablet.duration");
            language = savedInstanceState.getString("tablet.language","");
            channel = savedInstanceState.getString("tablet.channel","");
            unseen = savedInstanceState.getBoolean("tablet.unseen");
            noShorts = savedInstanceState.getBoolean("tablet.noShorts");
            narrow();
            scope = savedInstanceState.getInt("tablet.scope");
            order = savedInstanceState.getInt("tablet.order");
            for (ChipFocus focus : ChipFocus.values())
                if (focus.name().equals(savedInstanceState.getString("tablet.chip"))) chipFocus = focus;
            if ((scope == SearchPresenter.SUBSCRIPTIONS && !signedIn()) ||
                    (scope == SearchPresenter.SHORTS && com.liskovsoft.smartyoutubetv2.common.app.presenters.ShortsPolicy.hidden(requireContext())))
                scope = SearchPresenter.ALL;
            mSearchPresenter.filter(scope,order);
        }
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
        if (isTabletSearch() && !group.isEmpty()) clearTags();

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
        if (isTabletSearch()) {
            dismissKeyboard();
            if (!TextUtils.equals(restoredQuery,query)) RecentQueries.update(requireContext(),query,false);
        }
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
        if (isTabletSearch()) filtersDialog();
        else mSearchPresenter.onSearchSettingsClicked();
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
            VideoGroupObjectAdapter mediaGroupAdapter = new VideoGroupObjectAdapter(group, group.isShorts() ? mShortsPresenter : compactResults ? compactCards : mCardPresenter);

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
