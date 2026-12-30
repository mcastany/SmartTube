package com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings;

import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos;
import androidx.leanback.widget.ClassPresenterSelector;
import com.liskovsoft.smartyoutubetv2.tv.presenter.DownloadCardPresenter;
import android.os.Bundle;
import android.widget.Toast;
import androidx.annotation.Nullable;
import androidx.leanback.widget.ArrayObjectAdapter;
import androidx.leanback.widget.OnItemViewClickedListener;
import androidx.leanback.widget.Presenter;
import androidx.leanback.widget.Row;
import androidx.leanback.widget.RowPresenter;
import androidx.leanback.widget.VerticalGridPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.utils.SimpleEditDialog;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.presenter.SettingsCardPresenter;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.interfaces.SettingsSection;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.GridFragmentHelper;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.LeanbackActivity;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.UriBackgroundManager;
import com.liskovsoft.smartyoutubetv2.tv.ui.mod.fragments.GridFragment;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

import java.util.ArrayList;
import java.util.List;

public class SettingsGridFragment extends GridFragment implements SettingsSection {
    private static final String TAG = SettingsGridFragment.class.getSimpleName();
    private ArrayObjectAdapter mSettingsAdapter;
    private final DownloadCardPresenter downloadCards = new DownloadCardPresenter();
    private boolean downloads;
    private DownloadTabs downloadTabs;

    public void applyQuery() {
        if (downloadTabs!=null && getActivity() instanceof com.liskovsoft.smartyoutubetv2.tv.ui.browse.BrowseActivity) {
            String query=((com.liskovsoft.smartyoutubetv2.tv.ui.browse.BrowseActivity)getActivity()).takeDownloadsQuery();
            if (query!=null) downloadTabs.search(query);
        }
    }

    public boolean inPlaylist() { return downloads && downloadTabs != null && downloadTabs.canBack(); }
    public void backToLists() { if (inPlaylist()) downloadTabs.backToLists(); }
    private android.view.View emptyLibrary;
    private int emptyState = -1;

    public boolean hasDownloads() {
        return downloads && mSettingsAdapter != null && mSettingsAdapter.size() > 0;
    }

    private void updateEmptyLibrary() {
        if (getView() == null || getBrowseGrid() == null) return;
        boolean empty = downloads && !hasDownloads();
        boolean phone = downloads && !empty && com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.phone(requireContext());
        boolean touch = downloads && !empty && com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(requireContext());
        if (touch && downloadTabs == null) {
            downloadTabs = new DownloadTabs(requireActivity(),mSettingsAdapter,
                    card -> new ItemViewClickedListener().onItemClicked(null,card,null,null),
                    getView().findViewById(R.id.browse_grid_dock),phone);
            ((android.view.ViewGroup)getView()).addView(downloadTabs,-1,-1);
        }
        if (downloadTabs != null) {
            downloadTabs.setVisibility(touch ? android.view.View.VISIBLE : android.view.View.GONE);
            if (touch) { applyQuery(); downloadTabs.checkLists(); }
        }
        if (!empty) {
            if (emptyLibrary != null) emptyLibrary.setVisibility(android.view.View.GONE);
            getBrowseGrid().setVisibility(phone ? android.view.View.INVISIBLE : android.view.View.VISIBLE);
            return;
        }
        if (emptyLibrary == null) {
            android.view.ViewGroup root = (android.view.ViewGroup) getView();
            emptyLibrary = getLayoutInflater().inflate(R.layout.tablet_empty_downloads, root, false);
            root.addView(emptyLibrary);
            android.view.View illustration = emptyLibrary.findViewById(R.id.library_illustration);
            emptyLibrary.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
                float density = v.getResources().getDisplayMetrics().density;
                boolean small = b-t < 300 * density;
                boolean wide = small && r-l >= 500*density;
                android.view.View message = v.findViewById(R.id.library_message);
                android.widget.LinearLayout body = (android.widget.LinearLayout)message.getParent();
                body.setOrientation(wide ? android.widget.LinearLayout.HORIZONTAL : android.widget.LinearLayout.VERTICAL);
                android.widget.LinearLayout.LayoutParams messageParams = (android.widget.LinearLayout.LayoutParams)message.getLayoutParams();
                int desired = wide ? 0 : -2;
                if (messageParams.width != desired) {
                    messageParams.width = desired;
                    messageParams.weight = wide ? 1 : 0;
                    messageParams.setMarginEnd(wide ? Math.round(16*density) : 0);
                    message.setLayoutParams(messageParams);
                }
                body.setPadding(body.getPaddingLeft(),small ? 0 : Math.round(12*density),
                        body.getPaddingRight(),small ? 0 : Math.round(48*density));
                for (int id : new int[]{R.id.library_heading,R.id.find_videos}) {
                    android.view.View child = v.findViewById(id);
                    android.view.ViewGroup.MarginLayoutParams lp = (android.view.ViewGroup.MarginLayoutParams)child.getLayoutParams();
                    int margin = Math.round(density*(small ? (id == R.id.find_videos ? 6 : 0) : (id == R.id.find_videos ? 24 : 16)));
                    if (margin != lp.topMargin) {
                        lp.topMargin = margin;
                        child.setLayoutParams(lp);
                    }
                }
                illustration.setVisibility(small ? android.view.View.GONE : android.view.View.VISIBLE);
            });
            emptyLibrary.findViewById(R.id.find_videos).setOnClickListener(v -> {
                if (OfflineVideos.localOnly(requireContext())) {
                    OfflineVideos.localOnly(requireContext(),false);
                    updateEmptyLibrary();
                    return;
                }
                if (getActivity() instanceof com.liskovsoft.smartyoutubetv2.tv.ui.browse.BrowseActivity)
                    ((com.liskovsoft.smartyoutubetv2.tv.ui.browse.BrowseActivity) getActivity()).findVideos();
                else com.liskovsoft.smartyoutubetv2.common.app.presenters.SearchPresenter.instance(requireContext()).startSearch(null);
            });
        }
        getBrowseGrid().setVisibility(android.view.View.GONE);
        emptyLibrary.setVisibility(android.view.View.VISIBLE);
        boolean offline = OfflineVideos.disconnected(requireContext());
        boolean local = OfflineVideos.localOnly(requireContext());
        int state = local ? 2 : offline ? 1 : 0;
        if (state != emptyState) {
            emptyState = state;
            android.widget.TextView message = emptyLibrary.findViewById(R.id.empty_explanation);
            message.setText(local ? R.string.pad_local_empty : offline ? R.string.tablet_empty_offline : R.string.tablet_empty);
            android.widget.Button action = emptyLibrary.findViewById(R.id.find_videos);
            action.setVisibility(offline && !local ? android.view.View.GONE : android.view.View.VISIBLE);
            action.setText(local ? R.string.pad_leave_local : R.string.tablet_find);
        }
    }

    @Override public void onDestroyView() {
        refresh.removeCallbacks(updateDownloads);
        downloadTabs = null;
        emptyLibrary = null;
        emptyState = -1;
        super.onDestroyView();
    }
    private long revision = -1;
    private final android.os.Handler refresh = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable updateDownloads = new Runnable() {
        @Override public void run() {
            if (!downloads || !isResumed() || getContext() == null) return;
            long next = OfflineVideos.revision();
            if (next != revision) {
                revision = next;
                List<SettingsItem> items = OfflineVideos.library(getContext());
                if (items.size() != mSettingsAdapter.size()) {
                    mSettingsAdapter.clear();
                    mSettingsAdapter.addAll(0, items);
                } else {
                    for (int i = 0; i < items.size(); i++) {
                        SettingsItem old = (SettingsItem) mSettingsAdapter.get(i);
                        SettingsItem item = items.get(i);
                        if (old instanceof OfflineVideos.Card && item instanceof OfflineVideos.Card
                                && ((OfflineVideos.Card) old).sameVideo((OfflineVideos.Card) item)
                                && ((OfflineVideos.Card) old).watched == ((OfflineVideos.Card) item).watched
                                && ((OfflineVideos.Card) old).kept == ((OfflineVideos.Card) item).kept
                                && ((OfflineVideos.Card) old).active == ((OfflineVideos.Card) item).active
                                && ((OfflineVideos.Card) old).status.equals(((OfflineVideos.Card) item).status)) continue;
                        mSettingsAdapter.replace(i, item);
                    }
                }
            }
            updateEmptyLibrary();
            refresh.postDelayed(this, 500);
        }
    };

    @Override public void onResume() {
        super.onResume();
        if (downloadTabs != null) downloadTabs.invalidateLists();
        revision = -1;
        refresh.removeCallbacks(updateDownloads);
        refresh.post(updateDownloads);
    }

    @Override public void onPause() {
        refresh.removeCallbacks(updateDownloads);
        super.onPause();
    }

    private BrowsePresenter mMainPresenter;
    private UriBackgroundManager mBackgroundManager;
    private final List<SettingsGroup> mPendingUpdates = new ArrayList<>();

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        mMainPresenter = BrowsePresenter.instance(getContext());
        mBackgroundManager = ((LeanbackActivity) getActivity()).getBackgroundManager();

        setupAdapter();
        setupEventListeners();
        applyPendingUpdates();

        if (getMainFragmentAdapter().getFragmentHost() != null) {
            getMainFragmentAdapter().getFragmentHost().notifyDataReady(getMainFragmentAdapter());
        }
    }

    @Override
    protected void showOrHideTitle() {
        // NOP. Always show Browse fragment title
    }

    private void applyPendingUpdates() {
        for (SettingsGroup group : mPendingUpdates) {
            update(group);
        }

        mPendingUpdates.clear();
    }

    private void setupEventListeners() {
        setOnItemViewClickedListener(new ItemViewClickedListener());
    }

    private int columnWidth;

    @Override public void onViewCreated(android.view.View view, Bundle state) {
        super.onViewCreated(view, state);
        updateEmptyLibrary();
        if (!com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(requireContext())) return;
        androidx.leanback.widget.VerticalGridView grid = getBrowseGrid();
        GridFragmentHelper.fitTabletGrid(view, grid, getGridPresenter(), downloadCards, false, null, () -> downloads);
        columnWidth = android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
        grid.addOnLayoutChangeListener((v, l, t, right, b, oldL, oldT, oldR, oldB) -> {
            if (view.getWidth() == 0) return;
            boolean list = !downloads && SettingsCardPresenter.useList(requireContext());
            int tile = list ? Math.max(1, view.getWidth() - grid.getPaddingLeft() - grid.getPaddingRight()) : downloads ? android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                    : grid.getResources().getDimensionPixelSize(R.dimen.settings_card_width);
            if (columnWidth != tile) {
                columnWidth = tile;
                grid.setColumnWidth(tile);
            }
            if (downloads) return;
            // The navigation rail and grid insets reduce the space available for complete tiles.
            int width = view.getWidth() - grid.getPaddingLeft() - grid.getPaddingRight();
            int gap = grid.getHorizontalSpacing();
            int columns = list ? 1 : Math.max(1, (width + gap) / (tile + gap));
            if (grid.getTag(R.id.settings_title) == null) {
                grid.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
                grid.setTag(R.id.settings_title, Boolean.TRUE);
            }
            if (columns != getGridPresenter().getNumberOfColumns()) {
                getGridPresenter().setNumberOfColumns(columns);
                grid.setNumColumns(columns);
                grid.post(() -> {
                    if (grid.getAdapter() != null) grid.getAdapter().notifyDataSetChanged();
                });
            }
        });
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config);
        if (getContext() == null || getBrowseGrid() == null ||
                !com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(getContext())) return;
        int columns = downloads
                ? GridFragmentHelper.getMaxColsNum(getContext(), R.dimen.card_width, getMainUIData().getVideoGridScale())
                : GridFragmentHelper.getMaxColsNum(getContext(), R.dimen.settings_card_width);
        getGridPresenter().setNumberOfColumns(columns);
        getBrowseGrid().setNumColumns(columns);
        if (getBrowseGrid().getAdapter() != null) getBrowseGrid().getAdapter().notifyDataSetChanged();
    }

    private void setupAdapter() {
        VerticalGridPresenter presenter = new VerticalGridPresenter(ViewUtil.FOCUS_ZOOM_FACTOR, ViewUtil.FOCUS_DIMMER_ENABLED);
        presenter.enableChildRoundedCorners(getMainUIData().isUiTweakEnabled(MainUIData.UI_TWEAK_ROUNDED_CORNERS));
        presenter.setNumberOfColumns(GridFragmentHelper.getMaxColsNum(getContext(), R.dimen.settings_card_width));
        setGridPresenter(presenter);

        if (mSettingsAdapter == null) {
            ClassPresenterSelector gridPresenter = new ClassPresenterSelector();
            gridPresenter.addClassPresenter(OfflineVideos.Card.class, downloadCards);
            gridPresenter.addClassPresenter(SettingsItem.class, new SettingsCardPresenter());
            mSettingsAdapter = new ArrayObjectAdapter(gridPresenter);
            setAdapter(mSettingsAdapter);
        }
    }

    @Override
    public void clear() {
        if (mSettingsAdapter != null) {
            mSettingsAdapter.clear();
        }
    }

    @Override
    public boolean isEmpty() {
        if (mSettingsAdapter == null) {
            return mPendingUpdates.isEmpty();
        }

        return !downloads && mSettingsAdapter.size() == 0;
    }

    @Override
    public void update(SettingsGroup group) {
        if (mSettingsAdapter == null) {
            mPendingUpdates.add(group);
            return;
        }

        // A delayed section update may arrive after leaving Downloads for the player.
        if (getContext() == null) return;
        downloads = group != null && group.getCategory() != null
                && group.getCategory().getId() == OfflineVideos.SECTION;
        int columns = downloads
                ? GridFragmentHelper.getMaxColsNum(getContext(), R.dimen.card_width, getMainUIData().getVideoGridScale())
                : GridFragmentHelper.getMaxColsNum(getContext(), R.dimen.settings_card_width);
        getGridPresenter().setNumberOfColumns(Math.max(1, columns));
        if (getBrowseGrid() != null) getBrowseGrid().setNumColumns(Math.max(1, columns));
        revision = -1;
        refresh.removeCallbacks(updateDownloads);
        if (downloads) refresh.post(updateDownloads);
        // Always clear (continuation not supported)
        clear();

        if (group != null) {
            for (SettingsItem item : group.getItems()) mSettingsAdapter.add(item);
        }
        updateEmptyLibrary();
    }

    private MainUIData getMainUIData() {
        return MainUIData.instance(getContext());
    }

    private GeneralData getGeneralData() {
        return GeneralData.instance(getContext());
    }

    private final class ItemViewClickedListener implements OnItemViewClickedListener {
        @Override
        public void onItemClicked(Presenter.ViewHolder itemViewHolder, Object item,
                                  RowPresenter.ViewHolder rowViewHolder, Row row) {

            if (item instanceof SettingsItem) {
                String password = getGeneralData().getSettingsPassword();

                if (password == null) {
                    ((SettingsItem) item).onClick.run();
                } else {
                    SimpleEditDialog.showPassword(
                            getContext(),
                            getContext().getString(R.string.enter_settings_password),
                            null,
                            newValue -> {
                                if (Utils.passwordMatch(password, newValue)) {
                                    ((SettingsItem) item).onClick.run();
                                    return true;
                                }
                                return false;
                            });
                }

                // Close PIP inside Settings section
                //if (PlaybackPresenter.instance(getContext()).isInPipMode()) {
                //    PlaybackPresenter.instance(getContext()).forceFinish();
                //}
            } else {
                Toast.makeText(getContext(), item.toString(), Toast.LENGTH_SHORT).show();
            }
        }
    }
}
