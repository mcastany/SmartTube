package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import com.liskovsoft.smartyoutubetv2.common.app.presenters.TabletKeys;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.TabletTransport;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.VideoLoaderController;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import android.annotation.TargetApi;
import android.app.PictureInPictureParams;
import android.os.Build;
import android.os.Bundle;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

import androidx.fragment.app.Fragment;

import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerEngine;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.LeanbackActivity;

/**
 * Loads PlaybackFragment and delegates input from a game controller.
 * <br>
 * For more information on game controller capabilities with leanback, review the
 * <a href="https://developer.android.com/training/game-controllers/controller-input.html">docs</href>.
 */
public class PlaybackActivity extends LeanbackActivity {
    private static final String TAG = PlaybackActivity.class.getSimpleName();
    private static final float GAMEPAD_TRIGGER_INTENSITY_ON = 0.5f;
    // Off-condition slightly smaller for button debouncing.
    private static final float GAMEPAD_TRIGGER_INTENSITY_OFF = 0.45f;
    private boolean gamepadTriggerPressed = false;
    private PlaybackFragment mPlaybackFragment;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(this)) {
            if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(false);
            else getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        }
        setContentView(R.layout.fragment_playback);
        queueOwner = com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(this).tabletAccountKey("resume_queue");
        Fragment fragment =
                getSupportFragmentManager().findFragmentByTag(getString(R.string.playback_tag));
        if (fragment instanceof PlaybackFragment) {
            mPlaybackFragment = (PlaybackFragment) fragment;
        }
    }

    @Override
    protected void initTheme() {
        int playerThemeResId = MainUIData.instance(this).getColorScheme().playerThemeResId;
        if (playerThemeResId > 0) {
            setTheme(playerThemeResId);
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (listening != null && event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (event.getAction() == KeyEvent.ACTION_UP) closeListening();
            return true;
        }
        if (shield != null && event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (event.getAction() == KeyEvent.ACTION_UP) unlockTouch();
            return true;
        }
        if (shield == null && com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(this)
                && TabletKeys.help(this,event)) return true;
        if (shield == null && event.isCtrlPressed() && event.getAction() == KeyEvent.ACTION_DOWN &&
                mPlaybackFragment != null && mPlaybackFragment.isEngineInitialized() &&
                com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(this)) {
            switch (event.getKeyCode()) {
                case KeyEvent.KEYCODE_K: if (event.getRepeatCount()==0) mPlaybackFragment.setPlayWhenReady(!mPlaybackFragment.getPlayWhenReady()); return true;
                case KeyEvent.KEYCODE_J:
                case KeyEvent.KEYCODE_L:
                    mPlaybackFragment.setPositionMs(TabletKeys.seek(mPlaybackFragment.getPositionMs(),
                            mPlaybackFragment.getDurationMs(),event.getKeyCode()==KeyEvent.KEYCODE_L));
                    return true;
            }
        }
        if (transport != null && !expanded && event.getDeviceId() >= 0 && event.getAction() == KeyEvent.ACTION_DOWN
                && event.getKeyCode() >= KeyEvent.KEYCODE_DPAD_UP && event.getKeyCode() <= KeyEvent.KEYCODE_DPAD_CENTER) {
            remoteControls = true;
            expanded = true;
            refreshTransport();
        }
        if (mPlaybackFragment != null) {
            mPlaybackFragment.onDispatchKeyEvent(event);
        }

        return super.dispatchKeyEvent(event);
    }

    private String queueOwner;
    private boolean toolbarGesture;
    private com.liskovsoft.smartyoutubetv2.common.app.models.data.Video swipeShort;
    private boolean verticalShort, horizontalShort, shortTouch;
    TabletPlaybackLayer touchLayer;
    private boolean theater, panelOpen, automaticPanel, dismissedPhonePanel;
    private com.liskovsoft.smartyoutubetv2.common.app.models.data.Video panelVideo;
    private PlayerSidePanel sidePanel;
    private android.widget.LinearLayout tabletBar;

    void closeSidePanel() {
        dismissedPhonePanel = true;
        automaticPanel = panelOpen = false;
        refreshTransport();
    }

    private boolean fitsPanel(int width,int height) {
        return width >= dp(320) && height >= dp(390) || width >= dp(600) && height >= dp(300);
    }

    void browseRelated() {
        android.view.View root = findViewById(android.R.id.content);
        if (!usesTouchTransport() || !fitsPanel(root.getWidth(),root.getHeight())) {
            mPlaybackFragment.showSuggestions(true);
            return;
        }
        if (!panelOpen) togglePanel();
        sidePanel.showRelated();
    }

    private void togglePanel() {
        dismissedPhonePanel = panelOpen;
        automaticPanel = false;
        panelOpen = !panelOpen;
        if (panelOpen) {
            theater = false;
            mPlaybackFragment.showControls(false);
        }
        refreshTransport();
    }

    private void layoutPanel(android.view.View root) {
        if (sidePanel == null || mPlaybackFragment.getView() == null) return;
        int w = root.getWidth(), h = root.getHeight();
        if (!isInPipMode() && mPlaybackFragment.isEngineInitialized()) {
            com.liskovsoft.smartyoutubetv2.common.app.models.data.Video video = mPlaybackFragment.getVideo();
            if (panelVideo != video) {
                panelVideo = video;
                dismissedPhonePanel = false;
            }
            float density = getResources().getDisplayMetrics().density;
            boolean shorts = video != null && (video.isShorts || video.belongsToShorts());
            boolean auto = video != null && usesTouchTransport() && !theater && !dismissedPhonePanel
                    && !mPlaybackFragment.isSuggestionsShown()
                    && com.liskovsoft.smartyoutubetv2.common.app.presenters.TabletPolicy.phonePanel(
                            Math.round(w/density),Math.round(h/density),shorts);
            if (automaticPanel || !panelOpen) automaticPanel = panelOpen = auto;
            if (shorts && w < dp(600)) automaticPanel = panelOpen = false;
            if (com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.phone(this) && w > h && automaticPanel)
                automaticPanel = panelOpen = false;
        }
        boolean visible = panelOpen && !isInPipMode() && fitsPanel(w,h);
        boolean side = w > h && (w >= dp(780) || w >= dp(600) && h < dp(480));
        sidePanel.setVisibility(visible ? android.view.View.VISIBLE : android.view.View.GONE);
        int size = visible ? sidePanel.extent(side,w,h) : 0;
        int right = side ? size : 0, bottom = side ? 0 : size;
        for (android.view.View target : new android.view.View[]{mPlaybackFragment.getView(),touchLayer}) {
            if (!(target.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams)) continue;
            android.view.ViewGroup.MarginLayoutParams margins =
                    (android.view.ViewGroup.MarginLayoutParams)target.getLayoutParams();
            if (margins.rightMargin != right || margins.bottomMargin != bottom) {
                margins.rightMargin = right;
                margins.bottomMargin = bottom;
                target.setLayoutParams(margins);
            }
        }

        if (tabletBar != null && tabletBar.getLayoutDirection() != android.view.View.LAYOUT_DIRECTION_RTL)
            tabletBar.setTranslationX(-right);
    }

    private com.liskovsoft.smartyoutubetv2.common.app.models.data.Video markOwner;
    private long pointA;

    private void repeatAction(int index) {
        com.liskovsoft.smartyoutubetv2.common.app.models.data.Video video = mPlaybackFragment.getVideo();
        if (video == null || video.isLive) return;
        PlaybackPresenter presenter = PlaybackPresenter.instance(this);
        if (index == 13 && presenter.repeating(video)) {
            presenter.stopRange();
            markOwner = null;
            return;
        }
        long position = mPlaybackFragment.getPositionMs();
        if (index == 13 && markOwner != video) {
            pointA = position;
            markOwner = video;
            android.widget.Toast.makeText(this,getString(R.string.pad_point_a,
                    android.text.format.DateUtils.formatElapsedTime(position/1000)),android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        long from = pointA, to = position;
        if (index == 14) {
            from = 0;
            to = mPlaybackFragment.getDurationMs();
            for (com.liskovsoft.smartyoutubetv2.common.app.models.data.Video chapter : mPlaybackFragment.chapters()) {
                if (chapter.startTimeMs <= position) from = Math.max(from,chapter.startTimeMs);
                else to = Math.min(to,chapter.startTimeMs);
            }
        }
        if (presenter.repeat(video,from,to)) markOwner = null;
        else {
            markOwner = null;
            android.widget.Toast.makeText(this,R.string.pad_range_error,android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    private boolean handleShort(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if (touchLayer != null) touchLayer.beginTouch();
            horizontalShort = verticalShort = false;
            swipeShort = mPlaybackFragment != null && com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(this)
                    && mPlaybackFragment.canSwipeShort((int)startX,(int)startY) ? mPlaybackFragment.getVideo() : null;
            shortTouch = swipeShort != null && touchLayer != null;
            if (shortTouch) {
                minimizeGesture = false;
                touchLayer.tap(event);
            }
            return shortTouch;
        }
        if (!shortTouch) return false;
        if (action == MotionEvent.ACTION_CANCEL || event.getPointerCount() > 1
                || swipeShort != mPlaybackFragment.getVideo()) {
            touchLayer.cancelSlide();
            swipeShort = null;
            return true;
        }
        if (!verticalShort && !horizontalShort) touchLayer.tap(event);
        if (swipeShort == null) return true;
        float dx = Math.abs(event.getX()-startX);
        float dy = event.getY()-startY;
        if (!verticalShort && !horizontalShort) {
            int slop = android.view.ViewConfiguration.get(this).getScaledTouchSlop();
            if (Math.max(dx, Math.abs(dy)) <= slop) return true;
            horizontalShort = dx > Math.abs(dy)*1.5f;
            verticalShort = !horizontalShort && Math.abs(dy) >= dx*1.25f;
            MotionEvent cancel = MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            touchLayer.tap(cancel);
            cancel.recycle();
            if (!verticalShort && !horizontalShort) swipeShort = null;
        }
        if (verticalShort && TouchControls.enabled(this,"shortSwipe")) {
            touchLayer.dragShort(swipeShort, dy);
        }
        if (action == MotionEvent.ACTION_UP) {
            if (horizontalShort && TouchControls.enabled(this,"shortDismiss") && dx >= dp(100)/TouchControls.sensitivity(this) && dx > 1.5f*Math.abs(dy) && mPlaybackFragment.getVideo() == swipeShort) {
                finishReally();
            } else if (verticalShort && TouchControls.enabled(this,"shortSwipe") && com.liskovsoft.smartyoutubetv2.common.app.presenters.ShortsPolicy.commitSwipe(
                    Math.abs(dy)/getResources().getDisplayMetrics().density, event.getEventTime()-event.getDownTime(),
                    TouchControls.sensitivity(this)) && Math.abs(dy) > dx && mPlaybackFragment.getVideo() == swipeShort) {
                VideoLoaderController loader = PlaybackPresenter.instance(this).getController(VideoLoaderController.class);
                if (loader != null) {
                    boolean forward = dy < 0;
                    touchLayer.frames.stop();
                    touchLayer.finishSlide(() -> loader.stepShort(forward));
                } else touchLayer.cancelSlide();
            } else if (verticalShort) touchLayer.finishSlide(null);
            swipeShort = null;
        }
        return true;
    }
    private ListeningView listening;

    boolean keepAudio() {
        return !isFinishing() && mPlaybackFragment != null && touchLayer != null
                && (listening != null || com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackNotice.locked(this));
    }
    private void closeListening() {
        if (listening == null) return;
        touchOverlay().removeView(listening);
        listening = null;
        refreshTransport();
    }

    private void listen() {
        if (listening != null || isInPipMode()) return;
        mPlaybackFragment.showControls(false);
        if (touchLayer != null) touchLayer.frames.clear();
        listening = new ListeningView(this,mPlaybackFragment,this::closeListening);
        touchOverlay().addView(listening,-1,-1);
        listening.setElevation(dp(48));
        listening.requestFocus();
    }

    private android.widget.FrameLayout shield;

    private void lockTouch() {
        shield = new android.widget.FrameLayout(this);
        shield.setClickable(true);
        android.widget.Button unlock = new android.widget.Button(this);
        unlock.setText(R.string.pad_unlock_touch);
        unlock.setOnClickListener(v -> unlockTouch());
        shield.addView(unlock,new android.widget.FrameLayout.LayoutParams(-2,-2,
                android.view.Gravity.TOP | android.view.Gravity.END));
        addContentView(shield,new android.view.ViewGroup.LayoutParams(-1,-1));
        unlock.requestFocus();
        mPlaybackFragment.showControls(false);
    }

    private void unlockTouch() {
        if (shield == null) return;
        ((android.view.ViewGroup)shield.getParent()).removeView(shield);
        shield = null;
    }
    private boolean minimizeGesture, minimized;
    private float startX, startY;

    private boolean canFloat() {
        return transport != null && !isInPipMode() && mPlaybackFragment != null
                && mPlaybackFragment.isEngineInitialized() && mPlaybackFragment.getVideo() != null
                && !isFinishing() && !FloatingVideo.active(mPlaybackFragment);
    }

    private boolean minimize() { return minimize(false); }

    boolean minimize(boolean audioOnly) {
        if (!canFloat()) return false;
        mPlaybackFragment.resetTabletGestures();
        mPlaybackFragment.showControls(false);
        FloatingVideo.begin(mPlaybackFragment,audioOnly);
        getViewManager().startParentView(this);
        return true;
    }

    @Override public void onBackPressed() {
        if (listening != null) { closeListening(); return; }
        if (shield != null) { unlockTouch(); return; }
        if (panelOpen && !automaticPanel) { closeSidePanel(); return; }
        if (!minimize()) super.onBackPressed();
    }

    private TabletTransport transport;

    @Override
    protected void onPostCreate(Bundle state) {
        super.onPostCreate(state);
        if (!com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(this)) return;
        android.widget.FrameLayout decor = touchOverlay();
        touchLayer = new TabletPlaybackLayer(this);
        decor.addView(touchLayer,new android.widget.FrameLayout.LayoutParams(-1,-1));
        transport = new TabletTransport(this, mPlaybackFragment);
        touchLayer.addView(transport, 0, new android.widget.FrameLayout.LayoutParams(-1,-1));
        touchLayer.bind(mPlaybackFragment);
        sidePanel = new PlayerSidePanel(this,mPlaybackFragment);
        decor.addView(sidePanel,new android.widget.FrameLayout.LayoutParams(1,1));
        decor.getViewTreeObserver().addOnGlobalLayoutListener(this::refreshTransport);
        refreshTransport();
    }

    private boolean expanded, remoteControls;

    boolean usesTouchTransport() { return transport != null && !expanded; }

    private void updateTabletLayout() {
        android.view.View surface = findViewById(R.id.surface_root);
        android.view.View controls = findViewById(R.id.playback_controls_dock);
        android.view.View secondary = findViewById(R.id.secondary_controls_dock);
        if (secondary != null) secondary.setVisibility(expanded ? android.view.View.VISIBLE : android.view.View.GONE);
        if (surface == null || controls == null) return;
        android.view.View root = findViewById(android.R.id.content);
        boolean portrait = root.getHeight() > root.getWidth() && !isInPipMode();
        layoutPanel(root);
        boolean split = !panelOpen && (portrait || theater && !isInPipMode()) && mPlaybackFragment.isSuggestionsShown();
        int height = split ? Math.min(root.getWidth() * 9 / 16, portrait ? root.getHeight() / 2 :
                Math.max(dp(120),root.getHeight()-dp(235))) : -1;
        android.widget.FrameLayout.LayoutParams frame = (android.widget.FrameLayout.LayoutParams) surface.getLayoutParams();
        if (frame.height != height) {
            frame.height = height;
            frame.gravity = split ? android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL : android.view.Gravity.CENTER;
            surface.setLayoutParams(frame);
            android.view.View subtitles = findViewById(R.id.leanback_subtitles);
            subtitles.getLayoutParams().height = height;
            subtitles.requestLayout();
            for (int id : new int[]{R.id.playback_controls_dock, R.id.playback_fragment_background}) {
                android.view.View layer = findViewById(id);
                android.view.ViewGroup.MarginLayoutParams params = (android.view.ViewGroup.MarginLayoutParams) layer.getLayoutParams();
                params.topMargin = split ? height : 0;
                layer.setLayoutParams(params);
            }
        }
    }

    void refreshTransport() {
        if (transport == null || mPlaybackFragment == null) return;
        updateTabletLayout();
        // Keep Leanback's row measured so swiping into recommendations keeps its anchor.
        boolean modern = usesTouchTransport() && !mPlaybackFragment.isSuggestionsShown();
        // Keyboard selection changes as recommendation shelves are inserted. Only an
        // explicit request to browse them should expose the Leanback dock on touch.
        for (int id : new int[]{R.id.playback_controls_dock, R.id.playback_fragment_background}) {
            android.view.View dock = findViewById(id);
            if (dock != null) dock.setVisibility(modern ? android.view.View.INVISIBLE : android.view.View.VISIBLE);
        }
        transport.show(modern && !isInPipMode() && mPlaybackFragment.isOverlayShown()
                && mPlaybackFragment.isEngineInitialized() && mPlaybackFragment.getVideo() != null,
                sidePanel != null && sidePanel.isShown());
    }

    void pictureInPicture() {
        if (Build.VERSION.SDK_INT >= 26 && Helpers.isPictureInPictureSupported(this)) {
            try {
                mPlaybackFragment.showControls(false);
                if (enterPictureInPictureMode(new PictureInPictureParams.Builder().build())) return;
            } catch (IllegalStateException | IllegalArgumentException ignored) {
                // Some devices disable system PiP while in split screen.
            }
        }
        minimize();
    }

    void toggleVideoArea() {
        if (sidePanel != null && sidePanel.isShown()) closeSidePanel();
        else if (fitsPanel(transport.getWidth(),transport.getHeight())) togglePanel();
        else mPlaybackFragment.showControls(false);
    }

    private boolean sendPlayerTouch(MotionEvent event) {
        if (mPlaybackFragment != null) {
            mPlaybackFragment.onDispatchTouchEvent(event);
        }

        return super.dispatchTouchEvent(event);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (mPlaybackFragment != null) {
            mPlaybackFragment.onDispatchGenericMotionEvent(event);
        }

        return super.dispatchGenericMotionEvent(event);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BUTTON_R1) {
            mPlaybackFragment.skipToNext();
            return true;
        } else if (keyCode == KeyEvent.KEYCODE_BUTTON_L1) {
            mPlaybackFragment.skipToPrevious();
            return true;
        } else if (keyCode == KeyEvent.KEYCODE_BUTTON_L2) {
            mPlaybackFragment.rewind();
            return true;
        } else if (keyCode == KeyEvent.KEYCODE_BUTTON_R2) {
            mPlaybackFragment.fastForward();
            return true;
        }

        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        // This method will handle gamepad events.
        if (event.getAxisValue(MotionEvent.AXIS_LTRIGGER) > GAMEPAD_TRIGGER_INTENSITY_ON
                && !gamepadTriggerPressed) {
            mPlaybackFragment.rewind();
            gamepadTriggerPressed = true;
        } else if (event.getAxisValue(MotionEvent.AXIS_RTRIGGER) > GAMEPAD_TRIGGER_INTENSITY_ON
                && !gamepadTriggerPressed) {
            mPlaybackFragment.fastForward();
            gamepadTriggerPressed = true;
        } else if (event.getAxisValue(MotionEvent.AXIS_LTRIGGER) < GAMEPAD_TRIGGER_INTENSITY_OFF
                && event.getAxisValue(MotionEvent.AXIS_RTRIGGER) < GAMEPAD_TRIGGER_INTENSITY_OFF) {
            gamepadTriggerPressed = false;
        } else if ((event.getSource() & InputDevice.SOURCE_CLASS_POINTER) != 0 && event.getAction() == MotionEvent.ACTION_SCROLL) {
            // mouse wheel handling
            Utils.volumeUp(this, getPlaybackView(), event.getAxisValue(MotionEvent.AXIS_VSCROLL) < 0.0f);
            return true;
        }
        return super.onGenericMotionEvent(event);
    }

    // For N devices that support it, not "officially"
    // More: https://medium.com/s23nyc-tech/drop-in-android-video-exoplayer2-with-picture-in-picture-e2d4f8c1eb30
    @TargetApi(24)
    @SuppressWarnings("deprecation")
    private void enterPipMode() {
        // NOTE: When exiting PIP mode onPause is called immediately after onResume

        // Also, avoid enter pip on stop!
        // More info: https://developer.android.com/guide/topics/ui/picture-in-picture#continuing_playback

        if (Helpers.isPictureInPictureSupported(this)) {
            if (wannaEnterToPip()) {
                Log.d(TAG, "Entering PIP mode...");

                try {
                    if (Build.VERSION.SDK_INT >= 26) {
                        PictureInPictureParams.Builder params = new PictureInPictureParams.Builder();
                        enterPictureInPictureMode(params.build());
                    } else {
                        enterPictureInPictureMode();
                    }
                } catch (Exception e) {
                    // Device doesn't support picture-in-picture mode
                    Log.e(TAG, e.getMessage());
                }
            }
        }
    }

    /**
     * BACK pressed, PIP player's button pressed
     */
    @Override
    public void finish() {
        Log.d(TAG, "Finishing activity...");

        //if (isBackgroundBackEnabled()) {
        //    mPlaybackFragment.blockEngine(true);
        //}

        // NOTE: When exiting PIP mode onPause is called immediately after onResume

        // Also, avoid enter pip on stop!
        // More info: https://developer.android.com/guide/topics/ui/picture-in-picture#continuing_playback

        // NOTE: block back button for PIP.
        // User pressed PIP button in the player.
        if (!skipPip()) {
            enterPipMode(); // NOTE: without this call app will hangs when pressing on PIP button
        }

        if (doNotDestroy() && !skipPip()) {
            mPlaybackFragment.blockEngine(true);
            // Ensure to opening this activity when the user is returning to the app
            getViewManager().blockTop(this);
            getViewManager().startParentView(this);
        } else {
            if (getPlayerTweaksData().isKeepFinishedActivityEnabled()) {
                //moveTaskToBack(true); // Don't do this or you'll have problems when player overlaps other apps (e.g. casting)
                getViewManager().startParentView(this);

                // Player with TextureView keeps running in background because onStop() fired with huge delay (~5sec).
                mPlaybackFragment.maybeReleasePlayer();
            } else {
                super.finish();
            }
        }
    }

    @Override
    public void finishReally() {
        super.finishReally();

        mPlaybackFragment.onFinish();
    }

    @Override
    protected void onPause() {
        if (touchLayer != null) { touchLayer.cancelSlide(); touchLayer.frames.clear(); }
        if (com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(this) && queueOwner != null &&
                queueOwner.equals(com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(this).tabletAccountKey("resume_queue")))
            PlayerPanel.rememberQueue(this,mPlaybackFragment);
        if (touchLayer != null) touchLayer.pauseCountdown(isInPipMode() || FloatingVideo.active(mPlaybackFragment)
                || getPlayerData().getBackgroundMode() == PlayerData.BACKGROUND_MODE_SOUND);
        if (mPlaybackFragment != null) mPlaybackFragment.resetTabletGestures();
        boolean hasDialogBug = AppDialogPresenter.instance(this).isDialogShown() && Build.VERSION.SDK_INT <= 23;
        boolean isScreenOff = getPlayerData().getBackgroundMode() != PlayerData.BACKGROUND_MODE_DEFAULT && Utils.isHardScreenOff(this);

        if (hasDialogBug || isScreenOff || keepAudio()) {
            mPlaybackFragment.blockEngine(true);
        }

        // Run the code before the contained fragment
        super.onPause();
    }

    @SuppressWarnings("deprecation")
    private void enterBackgroundPlayMode() {
        if (Build.VERSION.SDK_INT >= 21 && Build.VERSION.SDK_INT < 26) {
            if (Build.VERSION.SDK_INT == 21) {
                // Playback pause fix?
                mPlaybackFragment.showOverlay(true);
            }

            if (mPlaybackFragment.isPlaying()) {
                // Argument equals true to notify the system that the activity
                // wishes to be visible behind other translucent activities
                if (!requestVisibleBehind(true)) {
                    // App-specific method to stop playback and release resources
                    // because call to requestVisibleBehind(true) failed
                    mPlaybackFragment.onDestroy();
                }
            } else {
                // Argument equals false because the activity is not playing
                requestVisibleBehind(false);
            }
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onVisibleBehindCanceled() {
        // App-specific method to stop playback and release resources
        mPlaybackFragment.onDestroy();
        super.onVisibleBehindCanceled();
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode);
        if (isInPictureInPictureMode) closeListening();

        if (isInPictureInPictureMode && touchLayer != null) touchLayer.pauseCountdown(true);
        mPlaybackFragment.onPIPChanged(isInPictureInPictureMode);
    }

    /**
     * HOME or BACK pressed
     */
    @Override
    public void onUserLeaveHint() {
        if (keepAudio()) {
            mPlaybackFragment.blockEngine(true);
            return;
        }
        if (FloatingVideo.active(mPlaybackFragment)) return;
        if (canFloat() && !getViewManager().isNewViewPending() && Build.VERSION.SDK_INT >= 26
                && Helpers.isPictureInPictureSupported(this)) {
            mPlaybackFragment.showControls(false);
            try {
                if (enterPictureInPictureMode(new PictureInPictureParams.Builder()
                        .setAspectRatio(mPlaybackFragment.floatingAspect() < 1f ?
                                new android.util.Rational(9,16) : new android.util.Rational(16,9)).build())) {
                    mPlaybackFragment.blockEngine(true);
                    return;
                }
            } catch (IllegalStateException | IllegalArgumentException ignored) { }
        }
        // Check that user not open dialog/search activity instead of really leaving the activity
        // Activity may be overlapped by the dialog, back is pressed or new view started
        if (isBackPressed() || isFinishing() || getViewManager().isNewViewPending() || getGeneralData().getBackgroundPlaybackShortcut() == GeneralData.BACKGROUND_PLAYBACK_SHORTCUT_BACK) {
            return;
        }

        switch (getPlayerData().getBackgroundMode()) {
            case PlayerData.BACKGROUND_MODE_PLAY_BEHIND:
                enterBackgroundPlayMode();
                // Do we need to do something additional when running Play Behind?
                break;
            case PlayerData.BACKGROUND_MODE_PIP:
                enterPipMode();
                if (doNotDestroy()) {
                    mPlaybackFragment.blockEngine(true);
                    // Ensure to opening this activity when the user will return to the app
                    getViewManager().blockTop(this);
                    // Enable collapse app to Home launcher
                    //getViewManager().enableMoveToBack(true);
                }
                break;
            case PlayerData.BACKGROUND_MODE_SOUND:
                if (doNotDestroy()) {
                    // Ensure to continue a playback
                    mPlaybackFragment.blockEngine(true);
                    getViewManager().blockTop(this);
                    //getViewManager().enableMoveToBack(true);
                }
                break;
        }
    }

    public boolean isInPipMode() {
        if (Build.VERSION.SDK_INT < 24) {
            return false;
        }

        return isInPictureInPictureMode();
    }

    public PlaybackView getPlaybackView() {
        return mPlaybackFragment;
    }

    private boolean skipPip() {
        return isBackPressed() && getGeneralData().getBackgroundPlaybackShortcut() == GeneralData.BACKGROUND_PLAYBACK_SHORTCUT_HOME;
    }

    private boolean isEngineBlocked() {
        return mPlaybackFragment != null && mPlaybackFragment.isEngineBlocked();
    }

    @TargetApi(24)
    private boolean wannaEnterToPip() {
        //return mPlaybackFragment != null && mPlaybackFragment.getBackgroundMode() == PlayerEngine.BACKGROUND_MODE_PIP && !isInPictureInPictureMode();
        //return mPlaybackFragment != null && mPlaybackFragment.isEngineBlocked() && !isInPictureInPictureMode();
        boolean isPip = getPlayerData().getBackgroundMode() == PlayerData.BACKGROUND_MODE_PIP || isEngineBlocked();
        return isPip && !isInPictureInPictureMode();
    }

    private boolean doNotDestroy() {
        sIsInPipMode = isInPipMode();
        //return sIsInPipMode || mPlaybackFragment.getBackgroundMode() == PlayerEngine.BACKGROUND_MODE_SOUND;
        //return sIsInPipMode || mPlaybackFragment.isEngineBlocked();
        boolean isBackground = getPlayerData().getBackgroundMode() == PlayerEngine.BACKGROUND_MODE_SOUND || isEngineBlocked();
        return sIsInPipMode || isBackground;
    }

    //private boolean isBackgroundBackEnabled() {
    //    return getGeneralData().getBackgroundPlaybackShortcut() == GeneralData.BACKGROUND_PLAYBACK_SHORTCUT_BACK ||
    //            getGeneralData().getBackgroundPlaybackShortcut() == GeneralData.BACKGROUND_PLAYBACK_SHORTCUT_HOME_BACK;
    //}

    private final com.liskovsoft.smartyoutubetv2.tv.ui.common.SidebarTouch sidebar =
            new com.liskovsoft.smartyoutubetv2.tv.ui.common.SidebarTouch();

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        if (listening != null || shield != null) return super.dispatchTouchEvent(event);
        if (remoteControls && event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            remoteControls = expanded = false;
            refreshTransport();
        }
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) toolbarGesture = sidePanel != null && sidePanel.contains(event) || hitsTouchBar(event) || transport != null && transport.hits(event) || touchLayer != null && touchLayer.hits(event);
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) minimized = false;
        if (minimized) return true;
        if (toolbarGesture) return super.dispatchTouchEvent(event);
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            startX = event.getX();
            startY = event.getY();
            int width = getWindow().getDecorView().getWidth();
            boolean pinned = automaticPanel && com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.phone(this);
            minimizeGesture = TouchControls.enabled(this,"minimize") && canFloat()
                    && (pinned || !mPlaybackFragment.isOverlayShown() && startX > width * .32f && startX < width * .68f
                    && startY < getWindow().getDecorView().getHeight() * .68f);
        }
        if (handleShort(event)) return true;
        if (usesTouchTransport() && transport.isShown() && event.getActionMasked() == MotionEvent.ACTION_UP
                && startY - event.getY() > dp(60) && startY - event.getY() > Math.abs(event.getX() - startX) * 1.5f
                && TouchControls.enabled(this,"showRows")) {
            MotionEvent cancel = MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            sendPlayerTouch(cancel);
            cancel.recycle();
            browseRelated();
            return true;
        }
        if (event.getPointerCount() > 1 || Math.abs(event.getX() - startX) > dp(60)) minimizeGesture = false;
        if (minimizeGesture && event.getActionMasked() == MotionEvent.ACTION_MOVE && event.getY() - startY > dp(automaticPanel && com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.phone(this) ? 48 : 90)/TouchControls.sensitivity(this)) {
            minimizeGesture = false;
            MotionEvent cancel = MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            sendPlayerTouch(cancel);
            cancel.recycle();
            minimized = minimize();
            return true;
        }
        return sidebar.handle(event, getWindow().getDecorView(), null, false, false, () -> {
            if (mPlaybackFragment != null && mPlaybackFragment.getVideo() != null) {
                com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.menu.VideoMenuPresenter
                        .instance(this).showMenu(mPlaybackFragment.getVideo());
            }
        }, this::sendPlayerTouch);
    }

    @Override
    protected boolean isPlayerToolbar() { return true; }

    @Override
    protected void configurePageBack(android.widget.Button back) {
        back.setContentDescription(getString(R.string.header_home));
        back.setText(getString(R.string.header_home));
        back.setAllCaps(false);
        back.setTextSize(15);
        back.getLayoutParams().width = android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
        back.setOnClickListener(v -> {
            minimize();
            BrowsePresenter.instance(this).selectSection(MediaGroup.TYPE_HOME);
        });
    }

    @Override
    protected void addPlayerActions(android.widget.LinearLayout bar) {
        tabletBar = bar;
        android.widget.Button mini = textAction(bar, "▣", 48);
        mini.setTextSize(22);
        mini.setContentDescription(getString(R.string.tablet_minimize));
        mini.setOnClickListener(v -> minimize());
        mini.setOnLongClickListener(v -> minimize(true));
        if (android.os.Build.VERSION.SDK_INT >= 26) mini.setTooltipText(getString(R.string.pad_mini_hint));
        android.widget.Button panel = textAction(bar, getString(R.string.pad_up_next), 100);
        panel.setOnClickListener(v -> PlayerPanel.open(this, mPlaybackFragment));
        android.widget.Button chapters = textAction(bar,getString(R.string.chapters),112);
        chapters.setOnClickListener(v -> PlayerPanel.timeline(this,mPlaybackFragment));
        android.widget.Button captions = textAction(bar, "CC", 48);
        captions.setContentDescription(getString(R.string.subtitle_category_title));
        captions.setOnClickListener(v -> mPlaybackFragment.chooseCaptions());
        android.widget.Button speed = textAction(bar, "1×", 62);
        speed.setContentDescription(getString(R.string.video_speed));
        speed.setOnClickListener(v -> mPlaybackFragment.chooseSpeed());
        android.widget.Button more = textAction(bar, "⋮", 48);
        more.setTextSize(24);
        more.setContentDescription(getString(R.string.context_menu));
        more.setOnClickListener(v -> showPlayerMenu());
        bar.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            if (mPlaybackFragment == null || !mPlaybackFragment.isEngineInitialized()) return;
            String value = new java.text.DecimalFormat("0.##").format(mPlaybackFragment.getSpeed()) + "×";
            if (!value.contentEquals(speed.getText())) speed.setText(value);
            if (mini.getVisibility() == android.view.View.VISIBLE) {
                int width = Math.min(bar.getRootView().getWidth(),mPlaybackFragment.getView() == null ? Integer.MAX_VALUE : mPlaybackFragment.getView().getWidth());
                float scale = Math.max(1,getResources().getConfiguration().fontScale);
                boolean showChapters = width >= dp(470) && !mPlaybackFragment.chapters().isEmpty();
                chapters.setVisibility(showChapters ? 0 : 8);
                int chapterWidth = Math.min(dp(240),Math.max(dp(112),width/3));
                if (chapters.getLayoutParams().width != chapterWidth) {
                    chapters.getLayoutParams().width = chapterWidth;
                    chapters.requestLayout();
                }
                int budget = width - (showChapters ? chapterWidth : 0);
                speed.setVisibility(budget >= dp(560) && scale < 1.4f ? android.view.View.VISIBLE : android.view.View.GONE);
                captions.setVisibility(budget >= dp(490) && scale < 1.6f ? android.view.View.VISIBLE : android.view.View.GONE);
                int count = PlayerPanel.queueSize();
                String suffix = count == 0 ? "" : " " + count;
                String label = getString(R.string.pad_up_next) + suffix;
                boolean compact = budget < dp(455) || panel.getPaint().measureText(label) > dp(106);
                panel.getLayoutParams().width = compact ? dp(72) : dp(128);
                int icon = compact ? android.R.drawable.ic_menu_sort_by_size : 0;
                if (!Integer.valueOf(icon).equals(panel.getTag())) {
                    panel.setTag(icon);
                    panel.setCompoundDrawablesRelativeWithIntrinsicBounds(icon,0,0,0);
                }
                String title = compact ? suffix : label;
                String chapterLabel = getString(R.string.chapters);
                if (showChapters) {
                    for (com.liskovsoft.smartyoutubetv2.common.app.models.data.Video chapter : mPlaybackFragment.chapters()) {
                        if (chapter.startTimeMs <= mPlaybackFragment.getPositionMs() && chapter.title != null)
                            chapterLabel = chapter.title;
                    }
                    chapters.setContentDescription(getString(R.string.chapters) + " · " + chapterLabel);
                    chapters.setEllipsize(android.text.TextUtils.TruncateAt.END);
                }
                if (!chapterLabel.contentEquals(chapters.getText())) chapters.setText(chapterLabel);

                if (!title.contentEquals(panel.getText())) panel.setText(title);
                panel.setContentDescription(label);
            }
        });
    }

    void showPlayerMenu() {
        boolean locked = getRequestedOrientation() != android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
        VideoLoaderController loader = PlaybackPresenter.instance(this).getController(VideoLoaderController.class);
        com.liskovsoft.smartyoutubetv2.common.app.models.data.Video playing = mPlaybackFragment.getVideo();
        boolean canBookmark = playing != null && playing.hasVideo() && !playing.isLive;
        boolean chapters = !mPlaybackFragment.chapters().isEmpty();
        boolean transcript = playing != null && com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.captionSource(playing.videoId) != null;
        String[] actions = {getString(R.string.tablet_save), getString(R.string.video_speed),
                getString(R.string.subtitle_category_title), getString(R.string.player_sleep_timer),
                getString(locked ? R.string.tablet_unlock : R.string.tablet_lock),
                getString(expanded ? R.string.pad_hide_extra : R.string.pad_show_extra),
                getString(R.string.pad_lock_touch),getString(R.string.pad_mark),
                getString(loader != null && loader.stoppingAfterCurrent() ? R.string.pad_keep_playing : R.string.pad_until_end),
                chapters ? getString(R.string.chapters) : getString(R.string.pad_transcript),
                getString(R.string.title_audio_formats),getString(theater ? R.string.pad_exit_cinema : R.string.pad_cinema),
                getString(R.string.pad_audio_mini),
                getString(PlaybackPresenter.instance(this).repeating(playing) ? R.string.pad_repeat_stop :
                        markOwner == playing ? R.string.pad_repeat_end : R.string.pad_repeat_start),
                getString(R.string.pad_repeat_chapter), getString(R.string.pad_share_time),
                getString(panelOpen ? R.string.pad_close_split : R.string.pad_open_split)};
        java.util.Map<Integer,String> options = new java.util.LinkedHashMap<>();
        if (playing != null && (playing.isShorts || playing.belongsToShorts())) {
            options.put(17,getString(mPlaybackFragment.getVolume() == 0 ? R.string.pad_unmute : R.string.pad_mute));
            if (playing.channelId != null) {
                boolean subscribed = mPlaybackFragment.getButtonState(R.id.action_subscribe)
                        == com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerUI.BUTTON_ON;
                options.put(18,getString(subscribed ? R.string.subscribed_to_channel : R.string.action_subscribe));
            }
            options.put(19,getString(R.string.open_comments));
        }
        if (playing != null && !playing.isShorts && !playing.belongsToShorts()) {
            options.put(20,getString(R.string.touch_audio));
        }
        if (canBookmark) {
            options.put(21,getString(R.string.touch_send));
        }
        for (int i=0;i<actions.length;i++) {
            if (transport != null && transport.hasShortcut(i)) continue;
            if (i == 9 && !chapters && !transcript || i == 7 && !canBookmark || i == 8 && loader == null) continue;
            if (i >= 13 && i <= 15 && (!canBookmark || i == 14 && !chapters)) continue;
            options.put(i,actions[i]);
        }
        java.util.Map<Integer,int[]> groups = new java.util.LinkedHashMap<>();
        groups.put(-1,new int[]{20,12,10});
        groups.put(-2,new int[]{15,21});
        groups.put(-3,new int[]{4,6,11,16,5});
        groups.put(-4,new int[]{3,8,13,14});
        options.put(-1,getString(R.string.touch_audio_group));
        options.put(-2,getString(R.string.touch_share_group));
        options.put(-3,getString(R.string.touch_view_group));
        options.put(-4,getString(R.string.touch_time_group));
        showActions(0,new int[]{17,18,19,-1,-2,0,1,2,9,7,-4,-3},options,groups,(dialog,index) -> {
            if (mPlaybackFragment == null || !mPlaybackFragment.isEngineInitialized()
                    || playing != mPlaybackFragment.getVideo()) return;
            switch (index) {
                case 0:
                    com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.save(this, mPlaybackFragment.getVideo());
                    break;
                case 1: mPlaybackFragment.chooseSpeed(); break;
                case 2: mPlaybackFragment.chooseCaptions(); break;
                case 3:
                    com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter timer =
                            com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter.instance(this);
                    timer.appendCategory(com.liskovsoft.smartyoutubetv2.common.utils.AppDialogUtil.createSleepTimerCategory(this));
                    timer.showDialog(getString(R.string.player_sleep_timer));
                    break;
                case 4:
                    setRequestedOrientation(locked ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LOCKED);
                    break;
                case 5: expanded = !expanded; refreshTransport(); break;
                case 6: lockTouch(); break;
                case 7: PlayerPanel.bookmark(this,mPlaybackFragment); break;
                case 8: if (loader != null) loader.toggleStopAfter(); break;
                case 9: PlayerPanel.timeline(this,mPlaybackFragment); break;
                case 10: mPlaybackFragment.chooseAudio(); break;
                case 16: togglePanel(); break;
                case 17: if (playing == mPlaybackFragment.getVideo()) mPlaybackFragment.toggleShortMute(); break;
                case 18: if (playing == mPlaybackFragment.getVideo()) mPlaybackFragment.shortAction(R.id.action_subscribe); break;
                case 19: if (playing == mPlaybackFragment.getVideo()) mPlaybackFragment.shortAction(R.id.action_chat); break;
                case 20: listen(); break;
                case 21:
                    if (playing != mPlaybackFragment.getVideo()) break;
                    String link = "https://youtu.be/"+android.net.Uri.encode(playing.videoId)+"?t="+Math.max(0,mPlaybackFragment.getPositionMs()/1000);
                    new android.app.AlertDialog.Builder(this).setTitle(R.string.touch_send)
                            .setMessage(getString(R.string.touch_share_hint)+"\n\n"+link)
                            .setNegativeButton(android.R.string.cancel,null)
                            .setPositiveButton(R.string.touch_share,(d,i) -> {
                                if (playing != mPlaybackFragment.getVideo()) return;
                                mPlaybackFragment.setPlayWhenReady(false);
                                startActivity(android.content.Intent.createChooser(new android.content.Intent(android.content.Intent.ACTION_SEND)
                                        .setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT,link),getString(R.string.touch_send)));
                            }).show();
                    break;
                case 12: minimize(true); break;
                case 13:
                case 14: if (playing == mPlaybackFragment.getVideo()) repeatAction(index); break;
                case 15:
                    if (playing == null || playing != mPlaybackFragment.getVideo()) break;
                    android.content.Intent share = new android.content.Intent(android.content.Intent.ACTION_SEND)
                            .setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT,
                                    "https://youtu.be/"+android.net.Uri.encode(playing.videoId)+"?t="+Math.max(0,mPlaybackFragment.getPositionMs()/1000));
                    startActivity(android.content.Intent.createChooser(share,getString(R.string.pad_share_time)));
                    break;
                case 11:
                    if (panelOpen) closeSidePanel();
                    theater = !theater;
                    mPlaybackFragment.showSuggestions(theater);
                    updateTabletLayout();
                    break;
            }
        });
    }

    private void showActions(int parent,int[] order,java.util.Map<Integer,String> options,
                             java.util.Map<Integer,int[]> groups,android.content.DialogInterface.OnClickListener action) {
        java.util.List<Integer> ids = new java.util.ArrayList<>();
        java.util.List<String> labels = new java.util.ArrayList<>();
        for (int id : order) {
            if (!options.containsKey(id)) continue;
            if (groups.containsKey(id)) {
                int count = 0, last = 0;
                for (int item : groups.get(id)) if (options.containsKey(item)) { count++; last = item; }
                if (count == 0) continue;
                if (count == 1) id = last;
            }
            ids.add(id);
            labels.add(options.get(id)+(id < 0 ? "  ›" : ""));
        }
        android.app.AlertDialog.Builder menu = new android.app.AlertDialog.Builder(this);
        if (parent != 0) menu.setTitle(options.get(parent)).setNegativeButton(R.string.tablet_back,(d,i) -> showPlayerMenu());
        menu.setItems(labels.toArray(new String[0]),(dialog,row) -> {
            int id = ids.get(row);
            if (id < 0) showActions(id,groups.get(id),options,groups,action);
            else action.onClick(dialog,id);
        }).show();
    }

    @Override
    protected boolean showPageBack() {
        return mPlaybackFragment != null && !isInPipMode() && mPlaybackFragment.isOverlayShown()
                && (expanded || mPlaybackFragment.isSuggestionsShown());
    }
}
