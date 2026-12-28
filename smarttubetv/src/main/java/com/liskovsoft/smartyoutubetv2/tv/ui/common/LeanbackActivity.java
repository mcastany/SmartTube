package com.liskovsoft.smartyoutubetv2.tv.ui.common;

import com.liskovsoft.smartyoutubetv2.tv.util.TabletUi;
import android.annotation.SuppressLint;
import com.liskovsoft.smartyoutubetv2.tv.R;
import android.os.Bundle;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.FloatingVideo;
import android.view.KeyEvent;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.SearchPresenter;
import com.liskovsoft.smartyoutubetv2.common.autoframerate.ModeSyncManager;
import com.liskovsoft.smartyoutubetv2.common.misc.GlobalKeyTranslator;
import com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity;
import com.liskovsoft.smartyoutubetv2.common.misc.PlayerKeyTranslator;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.keyhandler.DoubleBackManager2;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackActivity;
import com.liskovsoft.smartyoutubetv2.tv.ui.search.tags.SearchTagsActivity;

/**
 * This parent class contains common methods that run in every activity such as search.
 */
public abstract class LeanbackActivity extends MotherActivity {
    private static final String TAG = LeanbackActivity.class.getSimpleName();
    private FrameLayout overlay;

    /** Decor overlays survive fragment changes but must stay inside the system-fitted content. */
    public FrameLayout touchOverlay() {
        if (overlay != null) return overlay;
        FrameLayout decor = (FrameLayout) getWindow().getDecorView();
        View content = findViewById(android.R.id.content);
        overlay = new FrameLayout(this);
        decor.addView(overlay, new FrameLayout.LayoutParams(0, 0, Gravity.TOP | Gravity.LEFT));
        int[] location = new int[2];
        Runnable fit = () -> {
            content.getLocationInWindow(location);
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) overlay.getLayoutParams();
            if (params.leftMargin == location[0] && params.topMargin == location[1]
                    && params.width == content.getWidth() && params.height == content.getHeight()) return;
            params.leftMargin = location[0];
            params.topMargin = location[1];
            params.width = content.getWidth();
            params.height = content.getHeight();
            overlay.setLayoutParams(params);
        };
        content.getViewTreeObserver().addOnGlobalLayoutListener(fit::run);
        fit.run();
        return overlay;
    }

    private UriBackgroundManager mBackgroundManager;
    private ModeSyncManager mModeSyncManager;
    private DoubleBackManager2 mDoubleBackManager;
    private GlobalKeyTranslator mGlobalKeyTranslator;
    private final Runnable sOnFinish = () -> Utils.forceFinishTheApp(this);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (TabletUi.enabled(this)) {
            getTheme().applyStyle(R.style.TabletOverlay,true);
            if (getResources().getConfiguration().smallestScreenWidthDp < 600)
                getTheme().applyStyle(R.style.PhoneBrowseOverlay,true);
            if (this instanceof TabletNavigationActivity) TabletTheme.of(this).apply(this);
            else {
                getWindow().setStatusBarColor(0xff0c0c10);
                getWindow().setNavigationBarColor(0xff0c0c10);
            }
        }
        mBackgroundManager = new UriBackgroundManager(this);
        mModeSyncManager = ModeSyncManager.instance();
        mDoubleBackManager = new DoubleBackManager2(this);
        mGlobalKeyTranslator = this instanceof PlaybackActivity ?
                new PlayerKeyTranslator(this) :
                new GlobalKeyTranslator(this);
        mGlobalKeyTranslator.apply();
    }

    @Override
    public boolean onSearchRequested() {
        SearchPresenter.instance(this).startSearch(null);
        return true;
    }

    @SuppressLint("RestrictedApi")
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        Log.d(TAG, event);

        KeyEvent newEvent = mGlobalKeyTranslator.translate(event);
        return super.dispatchKeyEvent(newEvent);
    }

    public UriBackgroundManager getBackgroundManager() {
        return mBackgroundManager;
    }

    @Override
    protected void onStart() {
        super.onStart();

        mBackgroundManager.onStart();
    }

    @Override
    protected void onResume() {
        super.onResume();

        // PIP fix: While entering/exiting PIP mode only Pause/Resume is called

        mGlobalKeyTranslator.apply(); // adapt to state changes (like enter/exit from PIP mode)

        mModeSyncManager.restore(this);

        getViewManager().addTop(this);
        FloatingVideo.resume(this);
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (!isFinishing() && !isBackPressed() && !getViewManager().isNewViewPending()) {
            FloatingVideo.leave(this);
        }
    }

    @Override
    public void onPictureInPictureModeChanged(boolean pip) {
        super.onPictureInPictureModeChanged(pip);
        FloatingVideo.pictureMode(this, pip);
    }

    @Override
    protected void onStop() {
        FloatingVideo.stopped(this);
        super.onStop();
        mBackgroundManager.onStop();
    }

    @Override
    protected void onDestroy() {
        FloatingVideo.destroy(this);
        super.onDestroy();
        mBackgroundManager.onDestroy();
    }

    @Override
    public void finish() {
        // user pressed back key
        if (!getViewManager().hasParentView(this)) {
            switch (getGeneralData().getAppExitShortcut()) {
                case GeneralData.EXIT_DOUBLE_BACK:
                    mDoubleBackManager.enableDoubleBackExit(this::finishTheApp);
                    break;
                case GeneralData.EXIT_SINGLE_BACK:
                    finishTheApp();
                    break;
            }
        } else if (this instanceof PlaybackActivity) {
            switch (getGeneralData().getPlayerExitShortcut()) {
                case GeneralData.EXIT_DOUBLE_BACK:
                    mDoubleBackManager.enableDoubleBackExit(this::finishReally);
                    break;
                case GeneralData.EXIT_SINGLE_BACK:
                    finishReally();
                    break;
            }
        } else if (this instanceof SearchTagsActivity) {
            switch (getGeneralData().getSearchExitShortcut()) {
                case GeneralData.EXIT_DOUBLE_BACK:
                    mDoubleBackManager.enableDoubleBackExit(this::finishReally);
                    break;
                case GeneralData.EXIT_SINGLE_BACK:
                    finishReally();
                    break;
            }
        } else {
            finishReally();
        }
    }

    @Override
    public void finishReally() {
        // Mandatory line. Fix un-proper view order (especially for playback view).
        getViewManager().startParentView(this);
        super.finishReally();
    }

    private void finishTheApp() {
        getViewManager().addOnFinish(sOnFinish);

        Utils.properlyFinishTheApp(this);
    }

    private LinearLayout touchBar;

    public void reserveMiniControls(int width) {
        if (touchBar != null && touchBar.getPaddingEnd() != width)
            touchBar.setPaddingRelative(0,0,width,0);
    }

    protected final boolean hitsTouchBar(android.view.MotionEvent event) {
        if (touchBar == null || !touchBar.isShown()) return false;
        android.graphics.Rect bounds = new android.graphics.Rect();
        return touchBar.getGlobalVisibleRect(bounds)
                && bounds.contains((int) event.getX(), (int) event.getY());
    }

    @Override
    protected void onPostCreate(Bundle state) {
        super.onPostCreate(state);
        if (!TabletUi.enabled(this)) return;

        FrameLayout decor = touchOverlay();
        LinearLayout bar = new LinearLayout(this);
        touchBar = bar;
        bar.setElevation(32 * getResources().getDisplayMetrics().density);
        bar.setGravity(Gravity.CENTER);
        if (installBrowseNavigation(bar)) {
            View content = findViewById(android.R.id.content);
            int start = content.getPaddingStart(), bottom = content.getPaddingBottom();
            bar.setBackgroundColor(TabletTheme.of(this).rail);
            decor.addView(bar, new FrameLayout.LayoutParams(-1, dp(64), Gravity.BOTTOM));
            View.OnLayoutChangeListener resize = (v, l, t, r, b, ol, ot, or, ob) -> {
                int width = TabletUi.railWidth(this,r-l,b-t);
                boolean rail = width > 0;
                int height = rail || bar.getVisibility() != View.VISIBLE ? 0 : dp(64);
                bar.setOrientation(rail ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
                FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) bar.getLayoutParams();
                if (params.width != (rail ? width : -1)) {
                    bar.setLayoutParams(new FrameLayout.LayoutParams(rail ? width : -1,
                            rail ? -1 : height, rail ? Gravity.START : Gravity.BOTTOM));
                }
                content.setPaddingRelative(start + width, content.getPaddingTop(), content.getPaddingEnd(), bottom + height);
            };
            decor.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
                if (bar.getOrientation() == LinearLayout.VERTICAL) return;
                android.view.WindowInsets insets = android.os.Build.VERSION.SDK_INT >= 23 ? decor.getRootWindowInsets() : null;
                boolean compact = getResources().getConfiguration().screenHeightDp < 420;
                boolean ime = android.os.Build.VERSION.SDK_INT >= 30 && insets != null
                        ? insets.isVisible(android.view.WindowInsets.Type.ime())
                        : decor.getRootView().getHeight()-decor.getHeight() > dp(130);
                int visibility = compact && ime ? View.INVISIBLE : View.VISIBLE;
                if (bar.getVisibility() != visibility) {
                    bar.setVisibility(visibility);
                    content.setPaddingRelative(content.getPaddingStart(),content.getPaddingTop(),
                            content.getPaddingEnd(),bottom+(visibility == View.VISIBLE ? dp(64) : 0));
                }
            });
            decor.addOnLayoutChangeListener(resize);
            resize.onLayoutChange(decor, 0, 0, decor.getWidth(), decor.getHeight(), 0, 0, 0, 0);
            return;
        }
        android.graphics.drawable.GradientDrawable surface = new android.graphics.drawable.GradientDrawable();
        surface.setCornerRadius(dp(24));
        surface.setColor(0xe6222222);
        bar.setBackground(surface);
        LinearLayout keys = new LinearLayout(this);
        keys.setVisibility(View.GONE);
        Button back = addTouchKey(bar, "", getString(R.string.tablet_back), KeyEvent.KEYCODE_BACK);
        icon(back, com.liskovsoft.smartyoutubetv2.tv.R.drawable.tablet_back);
        configurePageBack(back);
        addPlayerActions(bar);
        bar.addView(keys);
        if (!isPlayerToolbar()) {
            bar.getViewTreeObserver().addOnGlobalLayoutListener(() ->
                    back.setVisibility(showPageBack() ? View.VISIBLE : View.GONE));
        }
        addTouchKey(keys, "←", getString(R.string.pad_left), KeyEvent.KEYCODE_DPAD_LEFT);
        addTouchKey(keys, "↑", getString(R.string.pad_remote_up), KeyEvent.KEYCODE_DPAD_UP);
        addTouchKey(keys, "OK", getString(R.string.pad_select), KeyEvent.KEYCODE_DPAD_CENTER);
        addTouchKey(keys, "↓", getString(R.string.pad_remote_down), KeyEvent.KEYCODE_DPAD_DOWN);
        addTouchKey(keys, "→", getString(R.string.pad_right), KeyEvent.KEYCODE_DPAD_RIGHT);

        Button toggle = addTouchKey(bar, "", getString(R.string.pad_show_remote), 0);
        icon(toggle, com.liskovsoft.smartyoutubetv2.tv.R.drawable.tablet_remote);
        toggle.setOnClickListener(v -> {
            boolean open = keys.getVisibility() != View.VISIBLE;
            keys.setVisibility(open ? View.VISIBLE : View.GONE);
            if (isPlayerToolbar()) {
                for (int i = 0; i < bar.indexOfChild(keys); i++)
                    bar.getChildAt(i).setVisibility(open ? View.GONE : View.VISIBLE);
            }
            icon(toggle, open ? com.liskovsoft.smartyoutubetv2.tv.R.drawable.tablet_close
                    : com.liskovsoft.smartyoutubetv2.tv.R.drawable.tablet_remote);
            toggle.setContentDescription(open ? getString(R.string.pad_hide_remote) : getString(R.string.pad_show_remote));
        });
        boolean player = isPlayerToolbar();
        if (player) {
            bar.setVisibility(showPageBack() ? View.VISIBLE : View.GONE);
            bar.getViewTreeObserver().addOnGlobalLayoutListener(() ->
                    bar.setVisibility(showPageBack() ? View.VISIBLE : View.GONE));
        }
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-2, -2,
                (player ? Gravity.TOP : Gravity.BOTTOM) | Gravity.END);
        params.topMargin = dp(18);
        params.setMarginEnd(dp(18));
        params.bottomMargin = Math.round(16 * getResources().getDisplayMetrics().density);
        decor.addView(bar, params);
    }

    protected final int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    protected boolean installBrowseNavigation(LinearLayout bar) { return false; }
    protected boolean isPlayerToolbar() { return false; }

    protected void icon(Button button, int resource) {
        android.graphics.drawable.Drawable glyph = androidx.core.content.ContextCompat.getDrawable(this, resource).mutate();
        glyph.setBounds(0, 0, dp(20), dp(20));
        button.setCompoundDrawablesRelative(glyph, null, null, null);
        button.setCompoundDrawablePadding(dp(8));
        button.setPaddingRelative(dp(14), 0, dp(14), 0);
        button.setGravity(Gravity.CENTER);
        button.setStateListAnimator(null);
    }

    protected Button textAction(LinearLayout parent, String label, int width) {
        Button button = addTouchKey(parent, label, label, 0);
        button.setAllCaps(false);
        button.setTextSize(15);
        button.setSingleLine(true);
        button.getLayoutParams().width = dp(width);
        return button;
    }

    protected void configurePageBack(Button back) {
        // Secondary pages use the default Back key.
    }

    protected boolean showPageBack() {
        return true;
    }

    protected void addPlayerActions(LinearLayout bar) {}

    protected Button addTouchKey(LinearLayout parent, String label, String description, int code) {
        Button button = new Button(this);
        button.setText(label);
        button.setMinWidth(0);
        button.setMinHeight(0);
        button.setContentDescription(description);
        if (android.os.Build.VERSION.SDK_INT >= 26) button.setTooltipText(description);
        button.setFocusable(false);
        button.setPadding(0, 0, 0, 0);
        button.setBackgroundResource(android.R.drawable.list_selector_background);
        button.setTextColor(android.graphics.Color.WHITE);
        button.setTextSize(18);
        if (code != 0) button.setOnClickListener(v -> {
            KeyEvent down = new KeyEvent(KeyEvent.ACTION_DOWN, code);
            dispatchKeyEvent(down);
            dispatchKeyEvent(KeyEvent.changeAction(down, KeyEvent.ACTION_UP));
        });
        int size = Math.round(48 * getResources().getDisplayMetrics().density);
        parent.addView(button, size, size);
        return button;
    }
}
