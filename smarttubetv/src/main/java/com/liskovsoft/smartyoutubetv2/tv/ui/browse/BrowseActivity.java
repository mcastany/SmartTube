package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.os.Bundle;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.lifecycle.Lifecycle;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.SearchPresenter;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.tv.ui.search.tags.SearchTagsFragment;
import com.liskovsoft.smartyoutubetv2.tv.util.TabletUi;
import android.content.SharedPreferences;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.Gravity;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AppUpdatePresenter;
import android.view.View;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;

import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletNavigationActivity;

public class BrowseActivity extends TabletNavigationActivity implements SearchPresenter.EmbeddedHost {
    private SearchPresenter searchPresenter;
    private static final String SEARCH_TAG = "tablet_search";
    private final MediaServiceManager.AccountChangeListener clearSearch = account ->
            getWindow().getDecorView().post(this::discardSearch);

    @Override public SearchPresenter embeddedSearch() {
        if (!TabletUi.enabled(this)) return null;
        if (searchPresenter == null) searchPresenter = SearchPresenter.forHost(this);
        return searchPresenter;
    }

    private SearchTagsFragment search() {
        return (SearchTagsFragment) getSupportFragmentManager().findFragmentByTag(SEARCH_TAG);
    }

    private boolean searching() {
        SearchTagsFragment fragment = search();
        return fragment != null && !fragment.isHidden();
    }

    @Override public void showSearch() {
        FragmentManager manager = getSupportFragmentManager();
        if (manager.isStateSaved() || isFinishing() || isDestroyed() || browse() == null) return;
        SearchTagsFragment fragment = search();
        if (fragment != null && !fragment.isHidden()) {
            fragment.focusOnSearchField();
            return;
        }
        indicatePull(0);
        pullGrid = null;
        FragmentTransaction transaction = manager.beginTransaction().hide(browse());
        if (fragment == null) {
            fragment = new SearchTagsFragment();
            transaction.add(R.id.tablet_pages, fragment, SEARCH_TAG);
        } else {
            transaction.show(fragment).setMaxLifecycle(fragment, Lifecycle.State.RESUMED);
        }
        transaction.commitNow();
        updateBanner();
    }

    private void leaveSearch(boolean discard) {
        SearchTagsFragment fragment = search();
        if (fragment == null || (!discard && fragment.isHidden())) return;
        if (!fragment.isHidden()) {
            android.view.inputmethod.InputMethodManager keyboard =
                    (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            keyboard.hideSoftInputFromWindow(getWindow().getDecorView().getWindowToken(), 0);
            if (fragment.getView() != null) fragment.getView().clearFocus();
        }
        FragmentTransaction transaction = getSupportFragmentManager().beginTransaction().show(browse());
        if (discard) {
            fragment.onFinish();
            transaction.remove(fragment);
        } else {
            transaction.hide(fragment).setMaxLifecycle(fragment, Lifecycle.State.STARTED);
        }
        transaction.commitNowAllowingStateLoss();
        updateBanner();
    }

    public void closeEmbeddedSearch(SearchTagsFragment fragment) {
        getWindow().getDecorView().post(() -> {
            if (!isDestroyed() && search() == fragment) discardSearch();
        });
    }

    private void discardSearch() {
        if (isDestroyed() || isFinishing()) return;
        leaveSearch(true);
        searchPresenter = null;
    }

    @Override public void onBackPressed() {
        if (searching()) leaveSearch(false);
        else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        MediaServiceManager.instance().removeAccountListener(clearSearch);
        super.onDestroy();
    }

    private static final String TAG = BrowseActivity.class.getSimpleName();

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            if (TabletUi.enabled(this)) {
                setContentView(R.layout.tablet_pages);
                MediaServiceManager.instance().addAccountListener(clearSearch);
            } else {
                setContentView(R.layout.fragment_main);
            }
        } catch (NoClassDefFoundError e) {
            // Failed resolution of: Landroidx/lifecycle/ViewTreeLifecycleOwner;
            MessageHelpers.showMessage(this, e.getMessage());
        }
    }

    @Override
    protected void initTheme() {
        int browseThemeResId = MainUIData.instance(this).getColorScheme().browseThemeResId;
        if (browseThemeResId > 0) {
            setTheme(browseThemeResId);
        }
    }

    private LinearLayout banner;
    private TextView bannerText;
    private String available = "";
    private int originalTop;
    private final SharedPreferences.OnSharedPreferenceChangeListener updates = (prefs, key) -> readUpdate();

    @Override protected void onPostCreate(Bundle state) {
        super.onPostCreate(state);
        if (!com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(this)) return;
        originalTop = findViewById(android.R.id.content).getPaddingTop();
        banner = new LinearLayout(this);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setVisibility(View.GONE);
        banner.setElevation(dp(8));
        banner.setPaddingRelative(dp(16), 0, 0, 0);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xff28282e);
        bg.setCornerRadius(dp(24));
        banner.setBackground(bg);
        bannerText = new TextView(this);
        bannerText.setTextSize(15);
        bannerText.setTextColor(0xfff6f6f8);
        bannerText.setSingleLine();
        bannerText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        banner.addView(bannerText, new LinearLayout.LayoutParams(-2, -2, 1));
        android.widget.Button install = textAction(banner, getString(R.string.update_found), 92);
        install.setTextColor(0xffff9588);
        install.setOnClickListener(v -> AppUpdatePresenter.instance(this).start(true));
        android.widget.Button dismiss = textAction(banner, "×", 48);
        dismiss.setTextSize(22);
        dismiss.setContentDescription(getString(R.string.touch_dismiss));
        dismiss.setOnClickListener(v -> AppUpdatePresenter.dismiss(this, available));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-2, dp(48), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        params.topMargin = dp(6);
        params.leftMargin = params.rightMargin = dp(12);
        ((FrameLayout) getWindow().getDecorView()).addView(banner, params);
    }

    private void readUpdate() {
        available = AppUpdatePresenter.availableVersion(this);
        bannerText.setText(getString(R.string.touch_ready, available));
        updateBanner();
    }

    private void updateBanner() {
        if (banner == null) return;
        boolean show = !available.isEmpty() && activeDestination() == MediaGroup.TYPE_HOME
                && !(android.os.Build.VERSION.SDK_INT >= 24 && isInPictureInPictureMode());
        if (show == (banner.getVisibility() == View.VISIBLE)) return;
        banner.setVisibility(show ? View.VISIBLE : View.GONE);
        View content = findViewById(android.R.id.content);
        content.setPaddingRelative(content.getPaddingStart(), originalTop + (show ? dp(60) : 0),
                content.getPaddingEnd(), content.getPaddingBottom());
    }

    private android.net.ConnectivityManager.NetworkCallback networkCallback;

    private void watchNetwork() {
        if (android.os.Build.VERSION.SDK_INT < 24 || networkCallback != null) return;
        android.net.ConnectivityManager cm = getSystemService(android.net.ConnectivityManager.class);
        if (cm == null) return;
        networkCallback = new android.net.ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(android.net.Network network) {
                runOnUiThread(() -> {
                    if (networkCallback == this && !isDestroyed()) OfflineVideos.resumeWaiting(BrowseActivity.this);
                });
            }
        };
        cm.registerDefaultNetworkCallback(networkCallback);
    }

    @Override protected void onPause() {
        if (networkCallback != null && android.os.Build.VERSION.SDK_INT >= 24) {
            getSystemService(android.net.ConnectivityManager.class).unregisterNetworkCallback(networkCallback);
            networkCallback = null;
        }
        indicatePull(0);
        if (banner != null) AppUpdatePresenter.updatePrefs(this).unregisterOnSharedPreferenceChangeListener(updates);
        super.onPause();
    }

    @Override
    protected void onResume() {

        super.onResume();
        if (banner != null) {
            OfflineVideos.restore(this);
            watchNetwork();
            TabletOptions.afterUpdate(this);
            AppUpdatePresenter.updatePrefs(this).registerOnSharedPreferenceChangeListener(updates);
            readUpdate();
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode == RESULT_OK && data != null && data.getData() != null)
            TabletOptions.document(this, requestCode, data.getData());
    }

    private boolean navigationGesture;
    private float downX, downY;
    private androidx.leanback.widget.VerticalGridView pullGrid;

    private TextView pullHint;
    private void indicatePull(float distance) {
        if (distance < dp(16)) {
            if (pullHint != null) pullHint.setVisibility(View.GONE);
            return;
        }
        if (pullHint == null) {
            pullHint = new TextView(this);
            pullHint.setPadding(dp(18), dp(10), dp(18), dp(10));
            pullHint.setElevation(dp(14));
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setCornerRadius(dp(24));
            bg.setColor(0xff29292d);
            pullHint.setBackground(bg);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            lp.topMargin = dp(64);
            ((FrameLayout) getWindow().getDecorView()).addView(pullHint, lp);
        }
        boolean ready = distance >= dp(108);
        pullHint.setVisibility(View.VISIBLE);
        pullHint.setTranslationY(Math.min(distance, dp(108)) * .45f);
        pullHint.setTextColor(ready ? 0xffff8279 : 0xffeeeeee);
        pullHint.setText(ready ? R.string.tablet_release : R.string.tablet_pull);
    }

    private void trackRefresh(BrowseFragment fragment, android.view.MotionEvent event) {
        if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
            indicatePull(0);
            pullGrid = null;
            if (navigationGesture || fragment.isShowingHeaders()) return;
            androidx.fragment.app.Fragment main = fragment.getMainFragment();
            if (main instanceof androidx.leanback.app.RowsSupportFragment) {
                pullGrid = ((androidx.leanback.app.RowsSupportFragment) main).getVerticalGridView();
            } else if (main instanceof com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.VideoGridFragment) {
                pullGrid = ((com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.VideoGridFragment) main).getBrowseGrid();
            }
            downX = event.getX();
            downY = event.getY();
            if (pullGrid != null && (pullGrid.canScrollVertically(-1) || downY < dp(72))) pullGrid = null;
        }
        if (pullGrid == null) return;
        float dy = event.getY() - downY;
        if (event.getPointerCount() != 1 || Math.abs(event.getX() - downX) > dp(48) || dy < -dp(12)
                || event.getActionMasked() == android.view.MotionEvent.ACTION_CANCEL || !pullGrid.isShown()) {
            pullGrid = null;
        } else if (event.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
            if (dy >= dp(108) && !pullGrid.canScrollVertically(-1)) {
                pullGrid.post(() -> {
                    if (!isFinishing() && !isDestroyed()) BrowsePresenter.instance(this).refresh(false);
                });
            }
            pullGrid = null;
        }
        indicatePull(pullGrid == null ? 0 : dy);
    }

    public static final String DESTINATION = "touch_destination";

    @Override protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        if (intent.hasExtra(DESTINATION)) {
            int destination = intent.getIntExtra(DESTINATION, MENU);
            getWindow().getDecorView().post(() -> {
                if (destination == MENU && browse() != null && browse().isShowingHeaders()) return;
                navigate(destination);
            });
        }
    }

    private BrowseFragment browse() {
        return (BrowseFragment) getSupportFragmentManager().findFragmentById(R.id.main_frame);
    }

    @Override protected int activeDestination() {
        if (searching()) return SEARCH;
        BrowseFragment f = browse();
        if (f == null) return -1;
        if (f.isShowingHeaders()) return MENU;
        if (f.isSection(MediaGroup.TYPE_HOME)) return MediaGroup.TYPE_HOME;
        if (f.isSection(MediaGroup.TYPE_SUBSCRIPTIONS)) return MediaGroup.TYPE_SUBSCRIPTIONS;
        if (f.isSection(MediaGroup.TYPE_SETTINGS)) return MediaGroup.TYPE_SETTINGS;
        return f.isSection(OfflineVideos.SECTION) ? OfflineVideos.SECTION : -1;
    }

    @Override protected void updateHeader() {
        updateBanner();
        if (searching()) return;
        BrowseFragment f = browse();
        if (f == null) return;
        if (f.isShowingHeaders()) f.highlightCurrentSection();
        View title = f.getTitleView();
        if (title == null) return;
        android.widget.TextView heading = title.findViewById(R.id.tablet_section_title);
        android.widget.TextView action = title.findViewById(R.id.tablet_section_action);
        boolean downloads = f.isSection(OfflineVideos.SECTION);
        boolean home = f.isSection(MediaGroup.TYPE_HOME);
        boolean settings = f.isSection(MediaGroup.TYPE_SETTINGS);
        int actionId = settings ? MediaGroup.TYPE_SETTINGS : downloads ? OfflineVideos.SECTION : MediaGroup.TYPE_HOME;
        if (action != null) {
            boolean hasDownloads = downloads && f.getMainFragment() instanceof
                    com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings.SettingsGridFragment &&
                    ((com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings.SettingsGridFragment) f.getMainFragment()).hasDownloads();
            boolean visible = (home || hasDownloads || settings) && !f.isShowingHeaders() && !title.findViewById(R.id.pip_title).isShown();
            action.setVisibility(visible ? View.VISIBLE : View.GONE);
            if (visible && !Integer.valueOf(actionId).equals(action.getTag())) {
                action.setTag(actionId);
                action.setText(settings ? "Tablet" : downloads ? getString(R.string.tablet_manage_short) : "");
                action.setTextSize(17);
                action.setCompoundDrawablesRelativeWithIntrinsicBounds(settings || downloads ? 0 : R.drawable.tablet_refresh, 0, 0, 0);
                int padding = dp(settings || downloads ? 14 : 12);
                action.setPaddingRelative(padding, 0, padding, 0);
                android.graphics.drawable.GradientDrawable surface = new android.graphics.drawable.GradientDrawable();
                surface.setCornerRadius(dp(24));
                surface.setColor(settings || downloads ? 0xff28282c : 0x00000000);
                action.setBackground(new android.graphics.drawable.RippleDrawable(
                        android.content.res.ColorStateList.valueOf(0x33ffffff), surface, null));
                action.setContentDescription(settings ? "Tablet" : getString(downloads ? R.string.tablet_manage : R.string.refresh_section));
                action.setOnClickListener(v -> {
                    if (settings) TabletOptions.show(this);
                    else if (downloads) DownloadLibrary.show(this, false);
                    else {
                        v.animate().rotationBy(360).setDuration(450).start();
                        BrowsePresenter.instance(this).refresh(false);
                    }
                });
            }
        }
        if (heading != null) {
            String name = f.sectionName();
            if (home && guest) name += "  ·  " + getString(R.string.tablet_guest);
            if (!android.text.TextUtils.equals(heading.getText(), name)) heading.setText(name);
            View clock = (View) title.findViewById(R.id.global_time).getParent();
            boolean narrow = title.getRootView().getWidth() < dp(downloads ? 940 : 740);
            clock.setVisibility(narrow ? View.GONE : View.VISIBLE);
            int available = title.getWidth() > 0 ? title.getWidth() : title.getRootView().getWidth();
            android.widget.TextView pip = title.findViewById(R.id.pip_title);
            int pipWidth = Math.max(dp(40), Math.min(dp(360), available - dp(narrow ? 480 : 610)));
            if (pip.getMaxWidth() != pipWidth) pip.setMaxWidth(pipWidth);
            int max = Math.min(dp(360), available - dp(narrow ? 350 : 470) - (action != null ? action.getWidth() : 0));
            if (max > 0 && heading.getMaxWidth() != max) heading.setMaxWidth(max);
            heading.setVisibility(max < dp(82) || f.isShowingHeaders() ||
                    pip.isShown() ? View.GONE : View.VISIBLE);
        }
    }

    @Override protected void navigate(int section) {
        BrowseFragment f = browse();
        if (section == SEARCH) {
            SearchPresenter.instance(this).startSearch(null);
            return;
        }
        if (searching()) {
            leaveSearch(false);
            if (f != null && f.isSection(section) && !f.isShowingHeaders()) return;
        }
        if (section == MENU) {
            if (f != null) f.toggleSidebar();
        } else if (f != null && f.isSection(section)) {
            f.focusOnContent();
        } else {
            BrowsePresenter.instance(this).selectSection(section);
        }
    }

    private final com.liskovsoft.smartyoutubetv2.tv.ui.common.SidebarTouch sidebar =
            new com.liskovsoft.smartyoutubetv2.tv.ui.common.SidebarTouch();

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        BrowseFragment f = (BrowseFragment) getSupportFragmentManager().findFragmentById(R.id.main_frame);
        if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
            navigationGesture = hitsTouchBar(event)
                    || com.liskovsoft.smartyoutubetv2.tv.ui.playback.FloatingVideo.contains(this, event);
        }
        if (!com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(this)) return super.dispatchTouchEvent(event);
        if (searching()) {
            if (navigationGesture) return super.dispatchTouchEvent(event);
            View root = getWindow().getDecorView();
            return sidebar.handle(event, root, null, false, root.getLayoutDirection() != View.LAYOUT_DIRECTION_RTL,
                    () -> navigate(MENU), super::dispatchTouchEvent);
        }
        if (f != null) trackRefresh(f, event);
        if (navigationGesture || f == null || f.getHeadersSupportFragment() == null) return super.dispatchTouchEvent(event);
        android.view.View grid = f.getHeadersSupportFragment().getVerticalGridView();
        return sidebar.handle(event, getWindow().getDecorView(), grid, f.isShowingHeaders(),
                getWindow().getDecorView().getLayoutDirection() != android.view.View.LAYOUT_DIRECTION_RTL,
                f::toggleSidebar, super::dispatchTouchEvent);
    }

}
