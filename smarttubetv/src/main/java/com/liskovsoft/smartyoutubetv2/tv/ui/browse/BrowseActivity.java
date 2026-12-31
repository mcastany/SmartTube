package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.TabletKeys;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PrivateSession;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflinePlayer;
import android.os.Bundle;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.VideoGridFragment;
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
    private Bundle homeScroll=new Bundle();
    final DownloadLibrary.Position libraryPosition = new DownloadLibrary.Position();
    private SearchPresenter searchPresenter;
    private static final String SEARCH_TAG = "tablet_search";
    private final MediaServiceManager.AccountChangeListener clearSearch = account ->
            getWindow().getDecorView().post(() -> {
                if (this.shelf instanceof MusicPage) closeShelf();
                discardSearch();
                libraryPosition.clear();
                homeScroll.clear();
                updateConnection();
            });

    @Override public SearchPresenter embeddedSearch() {
        if (!TabletUi.enabled(this)) return null;
        if (searchPresenter == null) searchPresenter = SearchPresenter.forHost(this);
        return searchPresenter;
    }

    private SearchTagsFragment search() {
        return (SearchTagsFragment) getSupportFragmentManager().findFragmentByTag(SEARCH_TAG);
    }

    public boolean searching() {
        SearchTagsFragment fragment = search();
        return fragment != null && !fragment.isHidden();
    }

    void togglePrivate() {
        boolean leaving = PrivateSession.active();
        Runnable change = () -> {
            if (isDestroyed() || isFinishing() || leaving!=PrivateSession.active()) return;
            if (!leaving) PrivateSession.begin(this);
            discardSearch();
            libraryPosition.clear();
            homeScroll.clear();
            if (leaving) PrivateSession.end();
            updateConnection();
            BrowsePresenter.instance(this).refreshContinueWatching();
            navigate(OfflineVideos.localOnly(this) ? OfflineVideos.SECTION : MediaGroup.TYPE_HOME);
        };
        if (leaving) change.run();
        else new android.app.AlertDialog.Builder(this,R.style.TabletDialog)
                .setTitle(R.string.pad_private_start).setMessage(R.string.pad_private_info)
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.pad_private_start,(dialog,index) -> change.run()).show();
    }

    public void trends() {
        if (!com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData.instance(this).isChildModeEnabled())
            navigate(MediaGroup.TYPE_TRENDING);
    }

    public void recentTitles() {
        new RecentTitles(this).show();
    }

    public void findVideos() {
        SearchPresenter.instance(this).startSearch(null);
        SearchTagsFragment page = search();
        if (page != null) page.openTouchKeyboard();
    }

    @Override public void showSearch() {
        if (OfflineVideos.localOnly(this)) {
            if (OfflineVideos.hasLibrary(this)) openLibrary("",false);
            else navigate(OfflineVideos.SECTION);
            return;
        }
        closeShelf();
        FragmentManager manager = getSupportFragmentManager();
        if (manager.isStateSaved() || isFinishing() || isDestroyed() || browse() == null) return;
        SearchTagsFragment fragment = search();
        if (fragment != null && !fragment.isHidden()) {
            fragment.focusOnSearchField();
            return;
        }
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
        closeShelf();
        leaveSearch(true);
        searchPresenter = null;
    }

    private View shelf;


    void openLibrary(String query, boolean select) {
        openLibrary(query,select,null);
    }

    public void openLibrary(String query, boolean select, String key) {
        closeShelf();
        FrameLayout pages = findViewById(R.id.tablet_pages);
        if (pages == null) return;
        shelfSource = searching() ? search().getView() : browse().getView();
        if (shelfSource != null) shelfSource.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        shelf = new DownloadLibrary(this,query,select,this::closeShelf,key);
        pages.addView(shelf,-1,-1);
        shelf.requestFocus();
    }
    private View shelfSource;
    private boolean shelfBack;

    private Runnable restoreShelfPosition;
    public void showShelf(String title,com.liskovsoft.smartyoutubetv2.tv.adapter.VideoGroupObjectAdapter items) {
        if (items.size() == 0 || shelf != null) return;
        FrameLayout pages = findViewById(R.id.tablet_pages);
        if (pages == null) return;
        shelfSource = searching() ? search().getView() : browse().getView();
        if (shelfSource != null) shelfSource.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        if (searching() && search().getRowsSupportFragment()!=null) {
            androidx.leanback.widget.VerticalGridView grid=search().getRowsSupportFragment().getVerticalGridView();
            if (grid!=null && grid.getChildCount()>0) {
                View anchor=grid.getChildAt(0);
                int top=anchor.getTop(),pos=grid.getChildAdapterPosition(anchor);
                restoreShelfPosition=()->grid.postOnAnimation(()->{
                    if (!grid.isAttachedToWindow() || grid.getLayoutManager()==null) return;
                    View child=grid.getLayoutManager().findViewByPosition(pos);
                    if (child!=null) grid.scrollBy(0,child.getTop()-top);
                });
            }
        }
        shelf = new ShelfGrid(this,title,items,searching() ? embeddedSearch() : BrowsePresenter.instance(this),this::closeShelf);
        pages.addView(shelf,-1,-1);
        shelf.requestFocus();
    }

    private View undoBar;
    void offerUndo(Runnable undo) {
        if (shelf instanceof ShelfGrid) closeShelf();
        FrameLayout pages = findViewById(R.id.tablet_pages);
        if (pages == null) return;
        if (undoBar != null) pages.removeView(undoBar);
        LinearLayout bar = new LinearLayout(this);
        undoBar = bar;
        bar.setElevation(dp(12));
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPaddingRelative(dp(18),0,dp(6),0);
        android.graphics.drawable.GradientDrawable surface = new android.graphics.drawable.GradientDrawable();
        surface.setCornerRadius(dp(18));
        surface.setColor(0xff333339);
        bar.setBackground(surface);
        TextView message = new TextView(this);
        message.setText(R.string.pad_hidden_here);
        message.setTextColor(0xffffffff);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        bar.addView(message);
        android.widget.Button restore = textAction(bar,getString(R.string.pad_undo),100);
        restore.setTextColor(0xffffa196);
        restore.setPaddingRelative(dp(12),0,dp(12),0);
        Runnable dismiss = () -> {
            pages.removeView(bar);
            if (undoBar == bar) undoBar = null;
        };
        restore.setOnClickListener(v -> {
            bar.removeCallbacks(dismiss);
            dismiss.run();
            undo.run();
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = dp(24);
        pages.addView(bar,lp);
        int timeout = 7000;
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            android.view.accessibility.AccessibilityManager manager = getSystemService(android.view.accessibility.AccessibilityManager.class);
            if (manager != null) timeout = manager.getRecommendedTimeoutMillis(timeout,
                    android.view.accessibility.AccessibilityManager.FLAG_CONTENT_CONTROLS |
                    android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT);
        }
        bar.postDelayed(dismiss,timeout);
    }

    private boolean closeShelf() {
        if (shelf == null) return false;
        ((FrameLayout)shelf.getParent()).removeView(shelf);
        if (shelfSource != null) shelfSource.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        shelfSource = null;
        shelf = null;
        if (restoreShelfPosition!=null) { restoreShelfPosition.run(); restoreShelfPosition=null; }
        return true;
    }

    private boolean closingDrawer;
    private boolean settingsBack, playlistBack;

    private com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings.SettingsGridFragment playlistPage() {
        if (searching() || shelf != null || browse() == null || browse().isShowingHeaders()) return null;
        androidx.fragment.app.Fragment page = browse().getMainFragment();
        if (!(page instanceof com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings.SettingsGridFragment)) return null;
        com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings.SettingsGridFragment grid =
                (com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings.SettingsGridFragment)page;
        return grid.inPlaylist() ? grid : null;
    }

    private Bundle settingsSnapshot,musicSnapshot;
    Bundle consumeSettingsSnapshot() {
        Bundle saved = settingsSnapshot;
        settingsSnapshot = null;
        return saved;
    }

    private TabletSettingsFragment settingsPane() {
        if (searching() || browse() == null || browse().isShowingHeaders()) return null;
        androidx.fragment.app.Fragment page = browse().getMainFragment();
        return page instanceof TabletSettingsFragment ? (TabletSettingsFragment)page : null;
    }

    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        if (TabletUi.enabled(this)) {
            if (TabletKeys.help(this,event)) return true;
            int key = event.getKeyCode();
            if (key == android.view.KeyEvent.KEYCODE_BACK || key == android.view.KeyEvent.KEYCODE_ESCAPE) {
                if (event.getAction() == android.view.KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0)
                    shelfBack = shelf != null;
                if (event.getAction() == android.view.KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0)
                    playlistBack = playlistPage() != null;
                if (playlistBack) {
                    if (event.getAction() == android.view.KeyEvent.ACTION_UP) {
                        playlistBack = false;
                        if (!event.isCanceled() && playlistPage() != null) playlistPage().backToLists();
                    }
                    return true;
                }
                if (shelfBack) {
                    if (event.getAction() == android.view.KeyEvent.ACTION_UP) {
                        shelfBack = false;
                        if (!event.isCanceled() && (!(shelf instanceof MusicPage) || !((MusicPage)shelf).up())) closeShelf();
                    }
                    return true;
                }
                if (event.getAction() == android.view.KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0)
                    closingDrawer = !searching() && browse() != null && browse().isShowingHeaders();
                if (event.getAction() == android.view.KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0)
                    settingsBack = settingsPane() != null && settingsPane().canBack();
                if (settingsBack) {
                    if (event.getAction() == android.view.KeyEvent.ACTION_UP) {
                        settingsBack = false;
                        if (!event.isCanceled() && settingsPane() != null) settingsPane().back();
                    }
                    return true;
                }
                if (closingDrawer) {
                    if (event.getAction() == android.view.KeyEvent.ACTION_UP) {
                        closingDrawer = false;
                        if (!event.isCanceled()) closeDrawer();
                    }
                    return true;
                }
            }
            if (event.isCtrlPressed() && event.getAction() == android.view.KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                switch (key) {
                    case android.view.KeyEvent.KEYCODE_F: findVideos(); return true;
                    case android.view.KeyEvent.KEYCODE_H: navigate(MediaGroup.TYPE_HOME); return true;
                    case android.view.KeyEvent.KEYCODE_D: navigate(OfflineVideos.SECTION); return true;
                    case android.view.KeyEvent.KEYCODE_COMMA:
                        if (settingsPane() != null) settingsPane().focusSearch();
                        else navigate(MediaGroup.TYPE_SETTINGS);
                        return true;
                    case android.view.KeyEvent.KEYCODE_R:
                        if (shelf == null && !searching() && browse() != null && browse().isSection(MediaGroup.TYPE_HOME)) {
                            BrowsePresenter.instance(this).refresh(false);
                            return true;
                        }
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private boolean closeDrawer() {
        BrowseFragment fragment = browse();
        if (fragment == null || !fragment.isShowingHeaders()) return false;
        fragment.toggleSidebar();
        return true;
    }

    @Override public void onBackPressed() {
        if (shelf instanceof MusicPage && ((MusicPage)shelf).up()) return;
        if (closeShelf()) return;
        if (TabletUi.enabled(this) && !searching() && closeDrawer()) return;
        if (playlistPage() != null) { playlistPage().backToLists(); return; }
        if (settingsPane() != null && settingsPane().canBack()) { settingsPane().back(); return; }
        if (searching()) leaveSearch(false);
        else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        if (isFinishing() && PrivateSession.active()) PrivateSession.end();
        MediaServiceManager.instance().removeAccountListener(clearSearch);
        super.onDestroy();
    }

    private static final String TAG = BrowseActivity.class.getSimpleName();

    @Override
    public void onCreate(Bundle savedInstanceState) {
        if (savedInstanceState != null) settingsSnapshot = savedInstanceState.getBundle("tablet.settingsPage");
        if(savedInstanceState!=null && savedInstanceState.containsKey("home.scroll") && !PrivateSession.active())
            homeScroll=savedInstanceState.getBundle("home.scroll");
        if(savedInstanceState!=null)musicSnapshot=savedInstanceState.getBundle("tablet.music");
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) pendingDiagnostics = savedInstanceState.getString("pendingDiagnostics");
        try {
            if (TabletUi.enabled(this)) {
                setContentView(R.layout.tablet_pages);
                OfflinePlayer.browser=getClass();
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

    private java.lang.ref.WeakReference<View> previousSection = new java.lang.ref.WeakReference<>(null);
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
        bg.setColor(TabletTheme.of(this).surface);
        bg.setCornerRadius(dp(24));
        banner.setBackground(bg);
        bannerText = new TextView(this);
        bannerText.setTextSize(15);
        bannerText.setTextColor(TabletTheme.of(this).text);
        bannerText.setSingleLine();
        bannerText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        banner.addView(bannerText, new LinearLayout.LayoutParams(-2, -2, 1));
        android.widget.Button install = textAction(banner, getString(R.string.update_found), 92);
        install.setTextColor(TabletTheme.of(this).accent);
        install.setOnClickListener(v -> AppUpdatePresenter.instance(this).installReady(available));
        android.widget.Button dismiss = textAction(banner, "×", 48);
        dismiss.setTextSize(22);
        dismiss.setContentDescription(getString(R.string.touch_dismiss));
        dismiss.setOnClickListener(v -> AppUpdatePresenter.dismiss(this, available));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-2, dp(48), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        params.topMargin = dp(6);
        params.leftMargin = params.rightMargin = dp(12);
        touchOverlay().addView(banner, params);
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
                    if (networkCallback != this || isDestroyed()) return;
                    OfflineVideos.resumeWaiting(BrowseActivity.this);
                });
            }
        };
        cm.registerDefaultNetworkCallback(networkCallback);
    }

    private LinearLayout mini;
    private TextView miniTitle;
    private android.widget.ImageView miniArt;
    private android.widget.ProgressBar miniProgress;
    private java.io.File miniCover;
    private void dismissMini(){
        OfflinePlayer p=OfflinePlayer.mini();
        if(p!=null){p.setPlayWhenReady(false);p.finish();}
        updateMini();
    }
    private android.widget.ImageButton miniPlay,miniNext;
    private android.widget.ImageButton miniButton(int icon,int label,Runnable action) {
        android.widget.ImageButton button=new android.widget.ImageButton(this,null,android.R.attr.borderlessButtonStyle);
        button.setImageResource(icon);
        button.setColorFilter(0xffffffff);
        button.setContentDescription(getString(label));
        button.setOnClickListener(v->{action.run(); updateMini();});
        mini.addView(button,dp(48),dp(52));
        return button;
    }
    private final Runnable miniRefresh=new Runnable(){
        public void run() {
            updateMini();
            if (mini!=null && OfflinePlayer.mini()!=null) mini.postDelayed(this,800);
        }
    };
    private void updateMini() {
        FrameLayout pages=findViewById(R.id.tablet_pages);
        if (pages==null) return;
        OfflinePlayer player=OfflinePlayer.mini();
        if (player==null && mini==null) return;
        if (mini==null) {
            mini=new LinearLayout(this);
            mini.setGravity(Gravity.CENTER_VERTICAL);
            mini.setBackgroundColor(0xff302a30);
            mini.setElevation(dp(12));
            miniArt=new android.widget.ImageView(this);
            miniArt.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            mini.addView(miniArt,dp(42),dp(42));
            miniTitle=new TextView(this);
            miniTitle.setPaddingRelative(dp(14),0,0,0);
            miniTitle.setMaxLines(2);
            miniTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
            miniTitle.setTextColor(0xffffffff);
            miniTitle.setOnClickListener(v->{OfflinePlayer p=OfflinePlayer.mini(); if(p!=null)p.expand(this);});
            miniArt.setOnClickListener(v->miniTitle.performClick());
            mini.addView(miniTitle,new LinearLayout.LayoutParams(0,-2,1));
            android.view.View.OnTouchListener swipe=new android.view.View.OnTouchListener(){
                float down;
                @Override public boolean onTouch(View v,android.view.MotionEvent e){
                    switch(e.getActionMasked()){
                        case android.view.MotionEvent.ACTION_DOWN:down=e.getRawX();break;
                        case android.view.MotionEvent.ACTION_MOVE:mini.setTranslationX(e.getRawX()-down);break;
                        case android.view.MotionEvent.ACTION_UP:
                            float delta=Math.abs(e.getRawX()-down);
                            mini.setTranslationX(0);
                            if(delta>Math.min(dp(100),mini.getWidth()/3))dismissMini();
                            else if(delta<dp(10))v.performClick();
                            break;
                        case android.view.MotionEvent.ACTION_CANCEL:mini.setTranslationX(0);break;
                    }
                    return true;
                }
            };
            mini.setOnTouchListener(swipe);
            miniTitle.setOnTouchListener(swipe);
            miniArt.setOnTouchListener(swipe);
            miniButton(R.drawable.player_queue,R.string.action_playback_queue,()->{
                OfflinePlayer p=OfflinePlayer.mini();if(p!=null)p.expandQueue(this);
            });
            miniPlay=miniButton(android.R.drawable.ic_media_pause,R.string.tablet_pause,()->{
                OfflinePlayer p=OfflinePlayer.mini(); if(p!=null)p.setPlayWhenReady(!p.getPlayWhenReady());
            });
            miniNext=miniButton(android.R.drawable.ic_media_next,R.string.action_next,()->{
                OfflinePlayer p=OfflinePlayer.mini(); if(p!=null)p.move(1);
            });
            miniButton(android.R.drawable.ic_menu_close_clear_cancel,R.string.tablet_close,this::dismissMini);
            FrameLayout content=findViewById(android.R.id.content);
            content.addView(mini,new FrameLayout.LayoutParams(-1,dp(56),Gravity.BOTTOM));
            miniProgress=new android.widget.ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
            miniProgress.setMax(1000);
            miniProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffff9691));
            content.addView(miniProgress,new FrameLayout.LayoutParams(-1,dp(3),Gravity.BOTTOM));
            miniProgress.setElevation(dp(14));
            content.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
                if(b-t!=ob-ot)updateMini();
            });
        }
        // The landscape keyboard can leave less than two touch targets above it.
        View container=(View)mini.getParent();
        int room=container.getHeight()-container.getPaddingTop()-container.getPaddingBottom();
        boolean show=player!=null && (room<=0 || room>=dp(154));
        mini.setVisibility(show?View.VISIBLE:View.GONE);
        miniProgress.setVisibility(show?View.VISIBLE:View.GONE);
        if (pages.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams) {
            android.view.ViewGroup.MarginLayoutParams lp=(android.view.ViewGroup.MarginLayoutParams)pages.getLayoutParams();
            int gap=show ? dp(56) : 0;
            if(lp.bottomMargin!=gap){lp.bottomMargin=gap;pages.setLayoutParams(lp);}
        }
        if (player==null) return;
        miniTitle.setText(player.nowPlaying());
        long duration=player.getDurationMs();
        miniProgress.setProgress(duration>0?(int)(player.getPositionMs()*1000L/duration):0);
        if(!java.util.Objects.equals(miniCover,player.artwork())){
            miniCover=player.artwork();
            com.bumptech.glide.Glide.with(miniArt).load(miniCover).centerCrop()
                    .error(com.liskovsoft.smartyoutubetv2.common.app.presenters.MusicArtwork.placeholder(
                            this,player.nowPlaying(),player.nowPlaying())).into(miniArt);
        }
        miniPlay.setImageResource(player.getPlayWhenReady()?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play);
        miniPlay.setContentDescription(getString(player.getPlayWhenReady()?R.string.tablet_pause:R.string.tablet_play));
        miniNext.setEnabled(player.hasAdjacent(1));
        miniNext.setAlpha(miniNext.isEnabled()?1f:.4f);
    }

    @Override protected void onPause() {
        if (mini!=null) mini.removeCallbacks(miniRefresh);
        if (networkCallback != null && android.os.Build.VERSION.SDK_INT >= 24) {
            getSystemService(android.net.ConnectivityManager.class).unregisterNetworkCallback(networkCallback);
            networkCallback = null;
        }
        if (banner != null) AppUpdatePresenter.updatePrefs(this).unregisterOnSharedPreferenceChangeListener(updates);
        super.onPause();
    }

    @Override
    protected void onResume() {

        super.onResume();
        miniRefresh.run();
        if(musicSnapshot!=null && !PrivateSession.active()){
            Bundle saved=musicSnapshot;
            musicSnapshot=null;
            navigate(MUSIC);
            if(shelf instanceof MusicPage)((MusicPage)shelf).restore(saved);
        }
        if(shelf instanceof MusicPage)((MusicPage)shelf).resume();
        if (banner != null) {
            OfflineVideos.restore(this);
            watchNetwork();
            TabletOptions.afterUpdate(this);
            AppUpdatePresenter.updatePrefs(this).registerOnSharedPreferenceChangeListener(updates);
            readUpdate();
        }
    }

    String pendingDiagnostics;

    @Override protected void onSaveInstanceState(android.os.Bundle state) {
        TabletSettingsFragment pane = settingsPane();
        if (pane != null && !PrivateSession.active()) {
            Bundle page = new Bundle();
            pane.savePage(page);
            state.putBundle("tablet.settingsPage",page);
        }
        if(!PrivateSession.active())state.putBundle("home.scroll",new Bundle(homeScroll));
        if(shelf instanceof MusicPage && !PrivateSession.active())state.putBundle("tablet.music",((MusicPage)shelf).snapshot());
        if (pendingDiagnostics != null) state.putString("pendingDiagnostics",pendingDiagnostics);
        super.onSaveInstanceState(state);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == AppUpdatePresenter.INSTALL_ACCESS) {
            AppUpdatePresenter.instance(this).resumeInstall();
            return;
        }
        if (requestCode == TabletDiagnostics.EXPORT) {
            String report = pendingDiagnostics;
            pendingDiagnostics = null;
            if (resultCode == RESULT_OK) TabletDiagnostics.write(this,data == null ? null : data.getData(),report);
            return;
        }
        if (resultCode == RESULT_OK && data != null && data.getData() != null) {
            if (requestCode == com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlayerPanel.EXPORT_MARKS) {
                com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlayerPanel.writeMarks(this,data.getData());
                return;
            }
            TabletOptions.document(this, requestCode, data.getData());
            if (requestCode == TabletBackupWorker.REQUEST && settingsPane() != null) settingsPane().refresh();
        }
    }

    private boolean drawerGesture;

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

    public static void insetBelowHeader(android.app.Activity host, View content,int gap) {
        if (!(host instanceof BrowseActivity)) return;
        int minimum = content.getPaddingTop();
        int[] headerXY = new int[2], contentXY = new int[2];
        android.view.ViewTreeObserver.OnGlobalLayoutListener listener = new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
            @Override public void onGlobalLayout() {
                BrowseFragment fragment = ((BrowseActivity)host).browse();
                View title = fragment == null ? null : fragment.getTitleView();
                if (title == null || !title.isShown() || !content.isShown()) return;
                title.getLocationInWindow(headerXY);
                content.getLocationInWindow(contentXY);
                int top = Math.max(minimum,headerXY[1]+title.getHeight()-contentXY[1]+gap);
                if (top != content.getPaddingTop())
                    content.setPadding(content.getPaddingLeft(),top,content.getPaddingRight(),content.getPaddingBottom());
            }
        };
        content.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                v.getViewTreeObserver().addOnGlobalLayoutListener(listener);
            }
            @Override public void onViewDetachedFromWindow(View v) {
                v.getViewTreeObserver().removeOnGlobalLayoutListener(listener);
            }
        });
    }

    private BrowseFragment browse() {
        return (BrowseFragment) getSupportFragmentManager().findFragmentById(R.id.main_frame);
    }

    public boolean prefersDock() {
        return settingsPane() != null || shelf instanceof ProfilePage ||
                getSharedPreferences("tablet_ui",0).getBoolean("dockPlayer",false);
    }

    @Override protected int activeDestination() {
        if (shelf instanceof MusicPage) return MUSIC;
        if (shelf instanceof ProfilePage) return PROFILE;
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
        View section = f.getMainFragment() == null ? null : f.getMainFragment().getView();
        if (section != null && previousSection.get() != section && !f.isShowingHeaders()) {
            previousSection = new java.lang.ref.WeakReference<>(section);
            if (TabletTheme.duration(section,140) > 0 && section.getAlpha() == 1f) {
                android.view.animation.AlphaAnimation fade = new android.view.animation.AlphaAnimation(.75f,1f);
                fade.setDuration(140);
                if (section.getAnimation() == null) section.startAnimation(fade);
            }
        }
        View title = f.getTitleView();
        if (title == null) return;
        android.widget.TextView heading = title.findViewById(R.id.tablet_section_title);
        android.widget.TextView action = title.findViewById(R.id.tablet_section_action);
        TabletTheme palette = TabletTheme.of(this);
        if (!(title.getBackground() instanceof android.graphics.drawable.ColorDrawable)
                || ((android.graphics.drawable.ColorDrawable)title.getBackground()).getColor() != palette.background)
            title.setBackgroundColor(palette.background);
        boolean phone = TabletUi.phone(this);
        attachPhoneHeader(heading);
        if (heading != null && getResources().getConfiguration().smallestScreenWidthDp < 600) {
            android.view.ViewGroup.MarginLayoutParams lp = (android.view.ViewGroup.MarginLayoutParams) heading.getLayoutParams();
            if (lp.getMarginStart() != 0) {
                lp.setMarginStart(0);
                heading.setLayoutParams(lp);
            }
        }
        if (palette.light && heading != null && heading.getCurrentTextColor()!=palette.text) {
            heading.setTextColor(palette.text);
            for (int id : new int[]{R.id.global_date,R.id.global_time,R.id.pip_title}) {
                android.widget.TextView label = title.findViewById(id);
                if (label == null) continue;
                label.setTextColor(palette.muted);
                label.setShadowLayer(0,0,0,0);
            }
        }
        boolean downloads = f.isSection(OfflineVideos.SECTION);
        boolean home = f.isSection(MediaGroup.TYPE_HOME);
        if(f.getMainFragment() instanceof com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.VideoRowsFragment)
            ((com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.VideoRowsFragment)f.getMainFragment())
                    .bindHome(home && !PrivateSession.active()?homeScroll:null);
        if (heading != null && action != null && heading.getParent() instanceof android.widget.LinearLayout) {
            android.widget.LinearLayout row = (android.widget.LinearLayout)heading.getParent();
            View links = row.findViewWithTag("guest_discover");
            boolean discover = home && guest && !phone && !f.isShowingHeaders() && !PrivateSession.active()
                    && title.getWidth() > dp(680) && !OfflineVideos.localOnly(this)
                    && f.getMainFragment() instanceof com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.VideoRowsFragment
                    && ((com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.VideoRowsFragment) f.getMainFragment()).onlyResume();
            if (links == null && discover) {
                android.widget.LinearLayout shortcuts = new android.widget.LinearLayout(this);
                shortcuts.setTag("guest_discover");
                for (int id : new int[]{R.string.title_search,R.string.tablet_downloads}) {
                    android.widget.Button button = new android.widget.Button(this,null,android.R.attr.borderlessButtonStyle);
                    button.setText(id);
                    button.setAllCaps(false);
                    button.setTextColor(palette.accent);
                    button.setOnClickListener(v -> navigate(id == R.string.title_search ? SEARCH : OfflineVideos.SECTION));
                    shortcuts.addView(button,-2,dp(48));
                }
                row.addView(shortcuts,row.indexOfChild(action)+1,new android.widget.LinearLayout.LayoutParams(-2,-2));
                links = shortcuts;
            }
            if (links != null) links.setVisibility(discover ? View.VISIBLE : View.GONE);
        }
        if (phone && f.getMainFragment() instanceof com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.VideoRowsFragment)
            ((com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.VideoRowsFragment) f.getMainFragment()).phoneHome(home);
        boolean local = f.isSection(MediaGroup.TYPE_USER_PLAYLISTS);
        boolean filter = (f.isSection(MediaGroup.TYPE_SUBSCRIPTIONS) || f.isSection(MediaGroup.TYPE_HISTORY))
                && f.getMainFragment() instanceof VideoGridFragment;
        int actionId = local ? MediaGroup.TYPE_USER_PLAYLISTS : filter ? MediaGroup.TYPE_SUBSCRIPTIONS : downloads ? OfflineVideos.SECTION : MediaGroup.TYPE_HOME;
        if (action != null) {
            boolean hasDownloads = downloads && f.getMainFragment() instanceof
                    com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings.SettingsGridFragment &&
                    ((com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings.SettingsGridFragment) f.getMainFragment()).hasDownloads();
            boolean visible = (home || local || hasDownloads || filter) && !f.isShowingHeaders() && !title.findViewById(R.id.pip_title).isShown();
            action.setVisibility(visible ? View.VISIBLE : View.GONE);
            if (visible && filter) {
                VideoGridFragment grid = (VideoGridFragment) f.getMainFragment();
                String label = getString(grid.noMatches() ? R.string.pad_no_matches : grid.filtered() ? R.string.pad_filtered : R.string.pad_filter);
                if (!label.contentEquals(action.getText())) action.setText(label);
                action.setContentDescription(label);
            }
            if (visible && !Integer.valueOf(actionId).equals(action.getTag())) {
                action.setTag(actionId);
                action.setCompoundDrawablePadding(0);
                if (android.os.Build.VERSION.SDK_INT>=26) action.setTooltipText(null);
                if (!filter) action.setText(local ? "⋯" : downloads && !phone ? getString(R.string.tablet_manage_short) : "");
                action.setSingleLine(true);
                action.setEllipsize(android.text.TextUtils.TruncateAt.END);
                action.setTextSize(17);
                action.setCompoundDrawablesRelativeWithIntrinsicBounds(home ? R.drawable.tablet_refresh : phone && downloads ? R.drawable.player_settings : 0, 0, 0, 0);
                if (palette.light) {
                    action.setTextColor(palette.accent);
                    for (android.graphics.drawable.Drawable icon : action.getCompoundDrawablesRelative())
                        if (icon != null) icon.mutate().setTint(palette.accent);
                }
                int padding = dp(!home ? 14 : 12);
                action.setPaddingRelative(padding, 0, padding, 0);
                android.graphics.drawable.GradientDrawable surface = new android.graphics.drawable.GradientDrawable();
                surface.setCornerRadius(dp(24));
                surface.setColor(!home && !(phone && downloads) ? TabletTheme.of(this).surface : 0x00000000);
                action.setBackground(new android.graphics.drawable.RippleDrawable(
                        android.content.res.ColorStateList.valueOf(0x33ffffff), surface, null));
                if (!filter) action.setContentDescription(local ? getString(R.string.pad_lists) : getString(downloads ? R.string.tablet_manage : R.string.refresh_section));
                action.setOnClickListener(v -> {
                    if (filter && f.getMainFragment() instanceof VideoGridFragment) ((VideoGridFragment) f.getMainFragment()).filterVideos();
                    else if (local) new android.app.AlertDialog.Builder(this)
                            .setTitle(R.string.touch_yt_lists)
                            .setItems(new String[]{getString(R.string.touch_playlist_refresh),
                                    getString(R.string.tablet_playlist),getString(R.string.touch_saved_here),getString(R.string.smart_playlists)}, (dialog,index) -> {
                                if (index == 0) BrowsePresenter.instance(this).refresh(false);
                                else if (index == 1) com.liskovsoft.smartyoutubetv2.common.app.presenters.SmartLibrary.downloadPlaylist(this);
                                else if (index == 2) com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlayerPanel.library(this);
                                else com.liskovsoft.smartyoutubetv2.common.app.presenters.SmartLibrary.choose(this,false);
                            }).show();

                    else if (downloads) DownloadLibrary.show(this, false);
                    else {
                        if (action.length()==0 && android.os.Build.VERSION.SDK_INT>=26 &&
                                android.animation.ValueAnimator.areAnimatorsEnabled())
                            v.animate().rotationBy(360).setDuration(TabletTheme.duration(v,450)).start();
                        BrowsePresenter.instance(this).refresh(false);
                    }
                });
            }
        }
        if (home && action != null && action.getVisibility()==View.VISIBLE) {
            long loaded = BrowsePresenter.instance(this).lastHomeLoad();
            String stamp = loaded == 0 ? "" : getString(R.string.pad_home_updated,
                    android.text.format.DateUtils.formatDateTime(this,loaded,android.text.format.DateUtils.FORMAT_SHOW_TIME |
                            (android.text.format.DateUtils.isToday(loaded) ? 0 : android.text.format.DateUtils.FORMAT_SHOW_DATE)));
            String text = title.getWidth() >= dp(740) && action.getPaint().measureText(stamp) < dp(200) ? stamp : "";
            if (!text.contentEquals(action.getText())) action.setText(text);
            action.setTextSize(13);
            int gap = text.isEmpty() ? 0 : dp(6);
            if (action.getCompoundDrawablePadding()!=gap) action.setCompoundDrawablePadding(gap);
            String hint = getString(R.string.refresh_section)+(stamp.isEmpty() ? "" : " · "+stamp);
            if (!android.text.TextUtils.equals(action.getContentDescription(),hint)) {
                action.setContentDescription(hint);
                if (android.os.Build.VERSION.SDK_INT>=26) action.setTooltipText(hint);
            }
        }
        if (heading != null) {
            String name = home ? getString(R.string.header_home) : f.sectionName();

            View clock = (View) title.findViewById(R.id.global_time).getParent();
            boolean narrow = phone || title.getRootView().getWidth() < dp(downloads ? 940 : 740);
            clock.setVisibility(narrow ? View.GONE : View.VISIBLE);
            int available = title.getWidth() > 0 ? title.getWidth() : title.getRootView().getWidth();
            android.widget.TextView pip = title.findViewById(R.id.pip_title);
            int pipWidth = Math.max(dp(40), Math.min(dp(360), available - dp(narrow ? 480 : 610)));
            if (pip.getMaxWidth() != pipWidth) pip.setMaxWidth(pipWidth);
            View logo = (View) title.findViewById(R.id.title_badge).getParent();
            logo.setVisibility(View.GONE);
            if (phone && home) name = getString(R.string.app_name);
            int reserved = dp(phone ? 120 : 52) + (narrow ? 0 : clock.getWidth());
            if (action != null && action.getVisibility() == View.VISIBLE) reserved += action.getWidth() + dp(8);
            int max = Math.min(dp(480), available - reserved);
            if (home && phone && max<dp(90)) name = getString(R.string.header_home);
            if (home && PrivateSession.active()) name += "  ·  "+getString(R.string.pad_private_status);
            else if (home && guest && !phone) {
                String fullName = name + "  ·  " + getString(R.string.tablet_guest);
                if (heading.getPaint().measureText(fullName) <= max) name = fullName;
            }
            if(phone && name!=null && max>0){
                android.text.TextPaint measure=new android.text.TextPaint(heading.getPaint());
                measure.setTextSize(100);
                float width=measure.measureText(name.toString())/100;
                float normal=android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,21,getResources().getDisplayMetrics());
                float fit=Math.max(dp(15),Math.min(normal,(max-dp(3))/Math.max(.1f,width)));
                if(Math.abs(heading.getTextSize()-fit)>.5f)heading.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,fit);
            }
            if (!android.text.TextUtils.equals(heading.getText(), name)) heading.setText(name);
            if (max > 0 && heading.getMaxWidth() != max) heading.setMaxWidth(max);
            heading.setVisibility(max < dp(phone ? 45 : 82) || f.isShowingHeaders() ||
                    pip.isShown() ? View.GONE : View.VISIBLE);
        }
    }

    private String downloadsQuery;

    public void searchDownloads(String query) {
        if (!com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData.instance(this).isPasswordAccepted()) return;
        View focus=getCurrentFocus();
        if (focus!=null) {
            ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE))
                    .hideSoftInputFromWindow(focus.getWindowToken(),0);
            focus.clearFocus();
        }
        downloadsQuery=query;
        navigate(OfflineVideos.SECTION);
        BrowseFragment current=browse();
        if (current!=null && current.isSection(OfflineVideos.SECTION) && current.getMainFragment() instanceof
                com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings.SettingsGridFragment)
            ((com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings.SettingsGridFragment)current.getMainFragment()).applyQuery();
    }

    public String takeDownloadsQuery() {
        String query=downloadsQuery;
        downloadsQuery=null;
        return query;
    }

    @Override protected void navigate(int section) {
        if (section!=OfflineVideos.SECTION) downloadsQuery=null;
        if(section==MUSIC && shelf instanceof MusicPage)return;
        if (section == PROFILE && shelf instanceof ProfilePage) return;
        boolean wasShelf = closeShelf();
        if (section == PROFILE) {
            FrameLayout pages = findViewById(R.id.tablet_pages);
            if (pages == null || browse() == null) return;
            View focus = getCurrentFocus();
            if (focus != null) {
                ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE))
                        .hideSoftInputFromWindow(focus.getWindowToken(),0);
                focus.clearFocus();
            }
            shelfSource = searching() ? search().getView() : browse().getView();
            if (shelfSource != null) shelfSource.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            shelf = new ProfilePage(this,this::closeShelf);
            pages.addView(shelf,-1,-1);
            shelf.requestFocus();
            return;
        }
        if (section!=MENU && !com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData.instance(this).isPasswordAccepted()) {
            new com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.AccountSettingsPresenter(this)
                    .showCheckPasswordDialog();
            return;
        }
        if (section==MUSIC) {
            FrameLayout pages=findViewById(R.id.tablet_pages);
            if (pages==null || browse()==null) return;
            shelfSource=searching() ? search().getView() : browse().getView();
            if (shelfSource!=null) shelfSource.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            shelf=new MusicPage(this,this::closeShelf);
            pages.addView(shelf,-1,-1);
            return;
        }
        if (OfflineVideos.localOnly(this) && section != OfflineVideos.SECTION && section != MediaGroup.TYPE_SETTINGS) {
            if (section == SEARCH && OfflineVideos.hasLibrary(this)) {
                searchDownloads("");
                return;
            }
            if (section != SEARCH) android.widget.Toast.makeText(this,R.string.pad_offline_hint,android.widget.Toast.LENGTH_SHORT).show();
            section = OfflineVideos.SECTION;
        }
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
            if (!wasShelf && section == MediaGroup.TYPE_HOME && !f.isShowingHeaders()) f.selectSectionItem(0);
            f.focusOnContent();
        } else {
            BrowsePresenter.instance(this).selectSection(section);
        }
    }

    private final com.liskovsoft.smartyoutubetv2.tv.ui.common.SidebarTouch sidebar =
            new com.liskovsoft.smartyoutubetv2.tv.ui.common.SidebarTouch();

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        if (!com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(this)) return super.dispatchTouchEvent(event);
        BrowseFragment f = browse();
        if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
            // Only intercept gestures that started with the drawer open, including the final up after dismissal.
            drawerGesture = f != null && f.isShowingHeaders() && !searching() && shelf == null
                    && !hitsTouchBar(event)
                    && !com.liskovsoft.smartyoutubetv2.tv.ui.playback.FloatingVideo.contains(this, event);
        }
        if (!drawerGesture || f == null || f.getHeadersSupportFragment() == null) return super.dispatchTouchEvent(event);
        View root = getWindow().getDecorView();
        return sidebar.handle(event, root, f.getHeadersSupportFragment().getVerticalGridView(), true,
                root.getLayoutDirection() != View.LAYOUT_DIRECTION_RTL, this::closeDrawer, super::dispatchTouchEvent);
    }

}
