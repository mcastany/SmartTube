package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme;
import android.os.Build.VERSION;
import android.os.Bundle;
import android.support.v4.media.MediaMetadataCompat;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackNotice;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PrivateSession;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewStub;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.leanback.app.RowsSupportFragment;
import androidx.leanback.media.PlayerAdapter;
import androidx.leanback.widget.ArrayObjectAdapter;
import androidx.leanback.widget.ClassPresenterSelector;
import androidx.leanback.widget.HeaderItem;
import androidx.leanback.widget.ListRow;
import androidx.leanback.widget.ListRowPresenter;
import androidx.leanback.widget.ObjectAdapter;
import androidx.leanback.widget.OnItemViewSelectedListener;
import androidx.leanback.widget.Presenter;
import androidx.leanback.widget.Row;
import androidx.leanback.widget.RowPresenter;
import androidx.leanback.widget.RowPresenter.ViewHolder;

import com.github.vkay94.dtpv.DoubleTapPlayerAdapter;
import com.github.vkay94.dtpv.DoubleTapPlayerView;
import com.github.vkay94.dtpv.youtube.YouTubeOverlay;
import com.github.vkay94.dtpv.youtube.YouTubeOverlay.PerformListener;
import com.google.android.exoplayer2.ControlDispatcher;
import com.google.android.exoplayer2.DefaultControlDispatcher;
import com.google.android.exoplayer2.DefaultRenderersFactory;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.exoplayer2.Player;
import com.google.android.exoplayer2.SimpleExoPlayer;
import com.google.android.exoplayer2.ext.leanback.LeanbackPlayerAdapter;
import com.google.android.exoplayer2.ext.mediasession.MediaSessionConnector;
import com.google.android.exoplayer2.trackselection.AdaptiveTrackSelection;
import com.google.android.exoplayer2.trackselection.DefaultTrackSelector;
import com.google.android.exoplayer2.util.Util;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerUI;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.ChatReceiver;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.SeekBarSegment;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.controller.ExoPlayerController;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.other.DebugInfoManager;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.other.ExoPlayerInitializer;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.other.SubtitleManager;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.versions.renderer.CustomOverridesRenderersFactory;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.versions.selector.RestoreTrackSelector;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.adapter.VideoGroupObjectAdapter;
import com.liskovsoft.smartyoutubetv2.tv.presenter.CustomListRowPresenter;
import com.liskovsoft.smartyoutubetv2.tv.presenter.ShortsCardPresenter;
import com.liskovsoft.smartyoutubetv2.tv.presenter.VideoCardPresenter;
import com.liskovsoft.smartyoutubetv2.tv.presenter.base.OnItemLongPressedListener;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.GridFragmentHelper;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.LeanbackActivity;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.UriBackgroundManager;
import com.liskovsoft.smartyoutubetv2.tv.ui.mod.leanback.misc.ProgressBarManager;
import com.liskovsoft.smartyoutubetv2.tv.ui.mod.leanback.playerglue.tweaks.PlaybackTransportRowPresenter;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.mod.SeekModePlaybackFragment;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.mod.surface.SurfacePlaybackFragmentGlueHost;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.other.BackboneQueueNavigator;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.other.VideoPlayerGlue;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.other.VideoPlayerGlue.OnActionClickedListener;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.previewtimebar.StoryboardSeekDataProvider;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.chat.LiveChatView;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.time.DateTimeView;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.time.EndingTimeView;
import com.liskovsoft.googlecommon.common.helpers.YouTubeHelper;

import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Plays selected video, loads playlist and related videos, and delegates playback to
 * {@link VideoPlayerGlue}.
 */
public class PlaybackFragment extends SeekModePlaybackFragment implements PlaybackView, com.liskovsoft.smartyoutubetv2.common.app.presenters.TabletTransport.Controls {
    private static final String TAG = PlaybackFragment.class.getSimpleName();
    private static final String SELECTED_VIDEO_ID = "SelectedVideoId";
    private static final int UPDATE_DELAY_MS = 100;
    private static final int SUGGESTIONS_START_INDEX = 1;
    private VideoPlayerGlue mPlayerGlue;
    private SimpleExoPlayer mPlayer;
    private android.view.SurfaceHolder.Callback videoOutput;
    private android.view.SurfaceHolder floatingOutput;
    private Runnable finishHandoff;

    void restoreFullVideo(Runnable detach) {
        if (floatingOutput == null || videoOutput == null) {
            routeVideo(null);
            detach.run();
            return;
        }
        finishHandoff = detach;
        // The new activity may resume before its surface exists. Keep the old surface alive
        // until ExoPlayer has accepted the full-size one.
        super.setSurfaceHolderCallback(routedOutput);
    }

    private void endHandoff() {
        Runnable done = finishHandoff;
        finishHandoff = null;
        if (done != null) done.run();
    }

    private final android.view.SurfaceHolder.Callback routedOutput = new android.view.SurfaceHolder.Callback() {
        @Override public void surfaceCreated(android.view.SurfaceHolder holder) {
            if (videoOutput == null) return;
            if (floatingOutput != null && holder != floatingOutput) {
                if (finishHandoff == null) return;
                floatingOutput.removeCallback(this);
                floatingOutput = null;
            }
            videoOutput.surfaceCreated(holder);
            if (floatingOutput == null) endHandoff();
            if (holder == floatingOutput) resetFloatingFrames();
            if (mPlayer != null && !mPlayer.getPlayWhenReady()) redrawAtCurrentPosition();
        }

        @Override public void surfaceChanged(android.view.SurfaceHolder holder, int format, int width, int height) {
            if (videoOutput != null) videoOutput.surfaceChanged(holder, format, width, height);
        }

        @Override public void surfaceDestroyed(android.view.SurfaceHolder holder) {
            if (videoOutput != null && (floatingOutput == null || holder == floatingOutput)) {
                videoOutput.surfaceDestroyed(holder);
            }
        }
    };

    @Override public void setSurfaceHolderCallback(android.view.SurfaceHolder.Callback callback) {
        videoOutput = callback;
        if (floatingOutput == null) {
            super.setSurfaceHolderCallback(callback == null || !com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(requireContext())
                    ? callback : routedOutput);
        } else {
            floatingOutput.removeCallback(routedOutput);
            if (callback != null) {
                floatingOutput.addCallback(routedOutput);
                if (floatingOutput.getSurface().isValid()) routedOutput.surfaceCreated(floatingOutput);
            }
        }
    }

    private DefaultTrackSelector floatingSelector;
    private final java.util.BitSet mutedRenderers = new java.util.BitSet();

    void audioMini(boolean enabled) {
        if (mPlayer == null || floatingSelector == null) return;
        DefaultTrackSelector.ParametersBuilder parameters = floatingSelector.buildUponParameters();
        boolean changed = false;
        for (int i=0;i<mPlayer.getRendererCount();i++) {
            if (mPlayer.getRendererType(i) != com.google.android.exoplayer2.C.TRACK_TYPE_VIDEO) continue;
            boolean disabled = floatingSelector.getParameters().getRendererDisabled(i);
            if (enabled && !disabled) {
                mutedRenderers.set(i);
                parameters.setRendererDisabled(i,true);
                changed = true;
            } else if (!enabled && mutedRenderers.get(i)) {
                mutedRenderers.clear(i);
                parameters.setRendererDisabled(i,false);
                changed = true;
            }
        }
        if (changed) floatingSelector.setParameters(parameters);
    }

    private void redrawAtCurrentPosition() {
        if (mPlayer == null || !mPlayer.isCurrentWindowSeekable() || mPlayer.getDuration() <= 1
                || mPlayer.getPlaybackState() == Player.STATE_ENDED || !mutedRenderers.isEmpty()) return;
        long position = mPlayer.getCurrentPosition();
        com.google.android.exoplayer2.SeekParameters previous = mPlayer.getSeekParameters();
        try {
            // ExoPlayer ignores a seek to the same millisecond. Avoid snapping to a distant sync frame.
            mPlayer.setSeekParameters(com.google.android.exoplayer2.SeekParameters.EXACT);
            mPlayer.seekTo(position == 0 ? 1 : position - 1);
        } finally {
            mPlayer.setSeekParameters(previous);
        }
    }

    private int handoffFrames;
    private long handoffStart;
    boolean awaitingFrame() {
        if (mPlayer == null || floatingOutput == null || !mutedRenderers.isEmpty()) return false;
        if (android.os.SystemClock.elapsedRealtime()-handoffStart > 3000) return false;
        com.google.android.exoplayer2.decoder.DecoderCounters counters = mPlayer.getVideoDecoderCounters();
        if (counters == null) return false;
        counters.ensureUpdated();
        return counters.renderedOutputBufferCount == handoffFrames;
    }

    private int lastFloatingFrame;
    private long floatingProgressStart;
    private boolean retriedFloatingOutput;

    private void resetFloatingFrames() {
        lastFloatingFrame = -1;
        handoffStart = android.os.SystemClock.elapsedRealtime();
        com.google.android.exoplayer2.decoder.DecoderCounters counters = mPlayer == null ? null : mPlayer.getVideoDecoderCounters();
        handoffFrames = counters == null ? 0 : counters.renderedOutputBufferCount;
        retriedFloatingOutput = false;
    }

    // Some decoders stop producing frames after a surface switch while audio keeps advancing.
    // Retry once per handoff, never during a pause, buffering or audio-only playback.
    void checkFloatingFrames(android.view.SurfaceHolder holder) {
        if (holder != floatingOutput || retriedFloatingOutput || mPlayer == null || videoOutput == null) return;
        com.google.android.exoplayer2.decoder.DecoderCounters counters = mPlayer.getVideoDecoderCounters();
        if (!holder.getSurface().isValid() || counters == null || mPlayer.getVideoFormat() == null
                || !mPlayer.getPlayWhenReady() || mPlayer.getPlaybackState() != Player.STATE_READY) {
            lastFloatingFrame = -1;
            return;
        }
        counters.ensureUpdated();
        long position = mPlayer.getCurrentPosition();
        if (lastFloatingFrame != counters.renderedOutputBufferCount || position < floatingProgressStart) {
            lastFloatingFrame = counters.renderedOutputBufferCount;
            floatingProgressStart = position;
        } else if (position - floatingProgressStart >= 2000) {
            retriedFloatingOutput = true;
            mPlayer.clearVideoSurface();
            videoOutput.surfaceCreated(holder);
            redrawAtCurrentPosition();
        }
    }

    float floatingAspect() {
        com.google.android.exoplayer2.Format format = mPlayer == null ? null : mPlayer.getVideoFormat();
        if (format == null || format.width <= 0 || format.height <= 0) return 16f / 9;
        float ratio = format.width * (format.pixelWidthHeightRatio > 0 ? format.pixelWidthHeightRatio : 1f) / format.height;
        return format.rotationDegrees == 90 || format.rotationDegrees == 270 ? 1f / ratio : ratio;
    }

    void routeVideo(android.view.SurfaceHolder output) {
        endHandoff();
        if (floatingOutput == output) return;
        if (floatingOutput != null) floatingOutput.removeCallback(routedOutput);
        super.setSurfaceHolderCallback(null);
        floatingOutput = output;
        setSurfaceHolderCallback(videoOutput);
    }

    private PlaybackPresenter mPlaybackPresenter;

    private TabletPlaybackLayer layer() {
        return getActivity() instanceof PlaybackActivity ? ((PlaybackActivity)getActivity()).touchLayer : null;
    }

    private android.app.AlertDialog playbackFailure;

    private void clearPlaybackFailure() {
        if (playbackFailure != null) playbackFailure.dismiss();
        playbackFailure = null;
    }

    @Override public void showPlaybackFailure(boolean offline,Runnable retry) {
        if (!isAdded() || requireActivity().isFinishing() || playbackFailure != null) return;
        Video target = getVideo();
        if (layer() != null) layer().cancelSlide();
        playbackFailure = new android.app.AlertDialog.Builder(requireActivity(),R.style.TabletDialog)
                .setMessage(offline ? R.string.tablet_offline : R.string.touch_play_failed)
                .setPositiveButton(R.string.tablet_retry,(d,i) -> {
                    clearPlaybackFailure();
                    if (target == getVideo() && isEngineInitialized()) retry.run();
                })
                .setNeutralButton(R.string.tablet_downloads,(d,i) -> {
                    if (!isAdded()) return;
                    android.app.Activity host = requireActivity();
                    finishReally();
                    com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter.instance(host)
                            .selectSection(com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.SECTION);
                })
                .setNegativeButton(R.string.tablet_back,(d,i) -> finishReally())
                .setOnCancelListener(d -> finishReally()).create();
        playbackFailure.show();
    }

    @Override public void prepareShortFrame(MediaItemFormatInfo info) {
        if (layer() != null && isResumed() && !FloatingVideo.active(this)) layer().frames.warm(info);
    }

    @Override public boolean offerManualShort(int reason,Runnable next) {
        return layer() != null && layer().manualNext(reason,next);
    }

    @Override public boolean showShortEnd() {
        return layer() != null && layer().prompt(null,null);
    }

    @Override public boolean showNextCountdown(Video next,Runnable play) {
        return layer() != null && layer().prompt(next,play);
    }

    @Override public void leavePlayer() { ((PlaybackActivity) requireActivity()).minimize(false); }
    @Override public boolean audioOnly() { return ((PlaybackActivity) requireActivity()).minimize(true); }
    @Override public void openPip() { ((PlaybackActivity) requireActivity()).pictureInPicture(); }
    @Override public void openMenu() { ((PlaybackActivity) requireActivity()).showPlayerMenu(); }
    @Override public void toggleVideoArea() { ((PlaybackActivity) requireActivity()).toggleVideoArea(); }
    @Override public void openQueue() { PlayerPanel.open(requireActivity(),this); }
    @Override public void openTimeline() { PlayerPanel.timeline(requireActivity(),this); }

    @Override public long bufferedMs() {
        return mPlayer == null ? 0 : mPlayer.getBufferedPosition();
    }

    @Override public void touchActivity() {
        if (mPlaybackPresenter != null) mPlaybackPresenter.onKeyDown(-1);
    }

    @Override public void shortAction(int id) {
        if (mPlayerGlue != null && mPlaybackPresenter != null)
            mPlaybackPresenter.onButtonClicked(id,getButtonState(id));
    }

    void chooseAudio() {
        List<FormatItem> formats = getAudioFormats();
        if (formats == null || formats.isEmpty()) return;
        Video playing = getVideo();
        CharSequence[] labels = new CharSequence[formats.size()];
        int selected = -1;
        for (int i=0;i<formats.size();i++) {
            FormatItem format = formats.get(i);
            labels[i] = TextUtils.isEmpty(format.getTitle()) ? getString(R.string.option_disabled) : format.getTitle();
            if (format.isSelected()) selected = i;
        }
        new android.app.AlertDialog.Builder(requireActivity(),R.style.TabletDialog)
                .setTitle(R.string.title_audio_formats).setSingleChoiceItems(labels,selected,(dialog,i) -> {
                    dialog.dismiss();
                    if (isAdded() && getVideo() == playing) setFormat(formats.get(i));
                }).setNegativeButton(android.R.string.cancel,null).show();
    }

    @Override public void chooseSpeed() {
        if (!isAdded() || getVideo() == null) return;
        Video playing = getVideo();
        android.widget.SeekBar slider = new android.widget.SeekBar(requireContext());
        slider.setMax(55);
        slider.setProgress(Math.round((getSpeed()-.25f)*20));
        slider.setContentDescription(getString(R.string.video_speed));
        int pad = Math.round(24*getResources().getDisplayMetrics().density);
        slider.setPadding(pad,pad,pad,pad);
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(requireActivity(),R.style.TabletDialog)
                .setTitle(getString(R.string.video_speed)+" · "+getSpeed()+"×").setView(slider)
                .setNegativeButton(android.R.string.cancel,null)
                .setNeutralButton("1×",(d,i) -> {
                    if (isAdded() && getVideo() == playing) setSpeed(1f);
                }).setPositiveButton(android.R.string.ok,(d,i) -> {
                    if (isAdded() && getVideo() == playing) setSpeed((slider.getProgress()+5)/20f);
                }).create();
        slider.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(android.widget.SeekBar bar) {}
            public void onStopTrackingTouch(android.widget.SeekBar bar) {}
            public void onProgressChanged(android.widget.SeekBar bar,int progress,boolean user) {
                dialog.setTitle(getString(R.string.video_speed)+" · "+(progress+5)/20f+"×");
            }
        });
        dialog.show();
    }

    @Override public void chooseCaptions() {
        mPlaybackPresenter.onButtonLongClicked(R.id.lb_control_closed_captioning, getButtonState(R.id.lb_control_closed_captioning));
    }

    boolean bufferingNow() { return mExoPlayerController.isBuffering(); }

    @Override public List<Video> chapters() {
        return panelItems(true);
    }

    List<Video> panelItems(boolean chaptersOnly) {
        List<Video> result = new java.util.ArrayList<>();
        if (mRowsAdapter != null) {
            for (int i = SUGGESTIONS_START_INDEX; i < mRowsAdapter.size(); i++) {
                Object item = mRowsAdapter.get(i);
                if (item instanceof ListRow && ((ListRow) item).getAdapter() instanceof VideoGroupObjectAdapter) {
                    for (Video video : ((VideoGroupObjectAdapter) ((ListRow) item).getAdapter()).getAll())
                        if (chaptersOnly == video.isChapter && (chaptersOnly || video.hasVideo())) result.add(video);
                }
            }
        }
        return result;
    }

    void skipFloating(boolean next) {
        if (mPlaybackPresenter == null || !FloatingVideo.active(this)) return;
        if (next) mPlaybackPresenter.onNextClicked();
        else mPlaybackPresenter.onPreviousClicked();
    }
    private ArrayObjectAdapter mRowsAdapter;
    private ListRowPresenter mRowPresenter;
    private final com.liskovsoft.smartyoutubetv2.tv.ui.search.tags.CompactResultPresenter chapterCards =
            new com.liskovsoft.smartyoutubetv2.tv.ui.search.tags.CompactResultPresenter();
    private VideoCardPresenter mCardPresenter;
    private ShortsCardPresenter mShortsPresenter;
    private Map<Integer, VideoGroupObjectAdapter> mVideoGroupAdapters;
    private ExoPlayerController mExoPlayerController;
    private ExoPlayerInitializer mPlayerInitializer;
    private SubtitleManager mSubtitleManager;
    private DebugInfoManager mDebugInfoManager;
    private UriBackgroundManager mBackgroundManager;
    private RowsSupportFragment mRowsSupportFragment;
    private boolean mIsUIAnimationsEnabled = false;
    private boolean mIsEngineBlocked;
    private MediaSessionCompat mMediaSession;
    private MediaSessionConnector mMediaSessionConnector;
    private DoubleTapPlayerAdapter mDoubleTapPlayerAdapter;
    private YouTubeOverlay mYouTubeOverlay;
    private Boolean mIsControlsShownPreviously;
    private Video mPendingFocus;
    private String mSelectedVideoId;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(null); // trying to fix bug with presets

        if (getContext() == null) {
            throw new IllegalStateException("Can't create PlaybackFragment: the context is null");
        }

        mSelectedVideoId = savedInstanceState != null ? savedInstanceState.getString(SELECTED_VIDEO_ID, null) : null;
        mVideoGroupAdapters = new HashMap<>();
        mBackgroundManager = getLeanbackActivity().getBackgroundManager();
        mBackgroundManager.setBackgroundColor(ContextCompat.getColor(getContext(), R.color.player_background));
        mPlayerInitializer = new ExoPlayerInitializer(getContext());

        mPlaybackPresenter = PlaybackPresenter.instance(getContext());
        mPlaybackPresenter.setView(this);
        mExoPlayerController = new ExoPlayerController(getContext(), mPlaybackPresenter);

        // Fix open previous video
        if (mPlaybackPresenter.getVideo() != null) {
            mSelectedVideoId = null;
        }

        initPresenters();
        setupEventListeners();
    }

    @Override
    public void onActivityCreated(@Nullable Bundle savedInstanceState) {
        super.onActivityCreated(savedInstanceState);

        mPlaybackPresenter.onViewInitialized();

        if (mSelectedVideoId != null) {
            mPlaybackPresenter.openVideo(mSelectedVideoId);
        }
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View root = super.onCreateView(inflater, container, savedInstanceState);

        // We should use internal progress manager because it's used in many places like Exo engine etc.
        // ProgressBar.setRootView already called at this moment.
        ProgressBarManager.setup(getProgressBarManager(), (ViewGroup) root);

        return root;
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);

        // Store position in case activity is crashed
        outState.putString(SELECTED_VIDEO_ID, getVideo() != null ? getVideo().videoId : null);
    }

    /**
     * Update background depending what's shown: controls or suggestions
     */
    private void updatePlayerBackground() {
        if (isOverlayShown()) {
            setBackgroundResource(isSuggestionsShown() ? R.drawable.player_background_suggestions : R.drawable.player_background_controls);
        }
    }

    // NOTE: depending of SDK version Start/Stop may be called with delay (SDK_INT > 23) or not called at all (PIP/Dialogs)!

    /**
     * Not called when using PIP or Dialogs on API >= 24
     */
    @Override
    public void onStart() {
        super.onStart();

        // Fix controls pop-up on Activity start/resume.
        // Should be called on earlier stage.
        hideControlsOverlay(true);

        if (Util.SDK_INT > 23) {
            initializePlayer();
        }
    }

    /**
     * Not called when using PIP or Dialogs on API >= 24
     */
    @Override
    public void onStop() {
        super.onStop();

        if (Util.SDK_INT > 23) {
            maybeReleasePlayer();
        }
    }

    @Override
    public void onResume() {
        super.onResume();

        if ((Util.SDK_INT <= 23 || mPlayer == null)) {
            initializePlayer();
        }

        // NOTE: don't move this into another place! Multiple components rely on it.
        refreshTouchOptions();
        mPlaybackPresenter.onViewResumed();

        showHideWidgets(true); // PIP mode fix
        blockEngine(false); // reset bg mode
        //ExoPlayerInitializer.enableAudioFocus(mPlayer, true); // Restore focus after PIP
    }

    @Override
    public void onPause() {
        super.onPause();

        // NOTE: don't move this into another place! Multiple components rely on it.
        mPlaybackPresenter.onViewPaused();

        if (Util.SDK_INT <= 23) {
            maybeReleasePlayer();
        }

        showHideWidgets(false); // PIP mode fix
        //ExoPlayerInitializer.enableAudioFocus(mPlayer, false); // Disable focus in PIP
    }

    public void onDispatchKeyEvent(KeyEvent event) {
        // NOP
    }

    // Leanback keeps the keyboard selection on the controls during touch scrolling.
    private boolean browsingRows;
    void browseRelated() {
        if (touchRows()) ((PlaybackActivity)requireActivity()).browseRelated();
        else showSuggestions(true);
    }

    private boolean touchRows() {
        return getActivity() instanceof PlaybackActivity && ((PlaybackActivity)getActivity()).usesTouchTransport();
    }
    private final RecyclerView.OnScrollListener rowScroll = new RecyclerView.OnScrollListener() {
        @Override public void onScrolled(RecyclerView grid, int dx, int dy) {
            if (touchRows() && !browsingRows) return;
            if (dy == 0 || !isOverlayShown() || grid.getScrollState() == RecyclerView.SCROLL_STATE_IDLE) return;
            RecyclerView.ViewHolder controls = grid.findViewHolderForAdapterPosition(0);
            int slop = android.view.ViewConfiguration.get(grid.getContext()).getScaledTouchSlop();
            boolean browsing = controls == null ||
                    controls.itemView.getBottom() < grid.getHeight() - grid.getPaddingBottom() - slop;
            if (browsingRows == browsing) return;
            browsingRows = browsing;
            updatePlayerBackground();
            grid.post(() -> {
                if (isResumed() && isOverlayShown()) {
                    if (getActivity() instanceof PlaybackActivity) ((PlaybackActivity) getActivity()).refreshTransport();
                    mPlaybackPresenter.onKeyDown(-1);
                }
            });
        }
    };

    private boolean videoGesture, tabletGesture;
    private float tapX, tapY;

    private TabletGestures tabletGestures;

    boolean canSwipeShort(int x, int y) {
        Video video = getVideo();
        return video != null && (video.isShorts || video.belongsToShorts()) && getView() != null
                && (!isOverlayShown() || (!isSuggestionsShown() && !hitsControl(getView(),x,y)));
    }

    androidx.leanback.widget.PlaybackSeekDataProvider touchPreviews() {
        return mPlayerGlue == null ? null : mPlayerGlue.getSeekProvider();
    }

    void resetTabletGestures() {
        if (tabletGestures != null) tabletGestures.release();
        tabletGestures = null;
    }

    public void onDispatchTouchEvent(MotionEvent event) {
        View root = getView();
        if (root == null) return;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            tapX = event.getX();
            tapY = event.getY();
            tabletGesture = !isOverlayShown() && com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(root.getContext());
            // Leave buttons, seek bar, suggestions and the remote to their own handlers.
            videoGesture = !isOverlayShown() || (!isSuggestionsShown()
                    && !hitsControl(root, (int) tapX, (int) tapY));
        }
        if (action == MotionEvent.ACTION_DOWN && isOverlayShown() && videoGesture
                && com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(root.getContext())) {
            mPlaybackPresenter.onKeyDown(-1);
        }
        if (!videoGesture) {
            mPlaybackPresenter.onKeyDown(-1);
            return;
        }
        if (tabletGesture && mExoPlayerController != null) {
            if (tabletGestures == null) tabletGestures = new TabletGestures(this, root);
            if (tabletGestures.handle(event)) {
                if (mDoubleTapPlayerAdapter != null) {
                    MotionEvent cancel = MotionEvent.obtain(event);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    mDoubleTapPlayerAdapter.onTouchEvent(cancel);
                    cancel.recycle();
                }
                return;
            }
        }
        if (mDoubleTapPlayerAdapter != null) {
            mDoubleTapPlayerAdapter.onTouchEvent(event);
            return;
        }
        if (event.getPointerCount() > 1 || Math.hypot(event.getX() - tapX, event.getY() - tapY)
                > android.view.ViewConfiguration.get(root.getContext()).getScaledTouchSlop()) {
            videoGesture = false;
        }
        if (videoGesture && action == MotionEvent.ACTION_UP) toggleVideoControls();
    }

    private boolean hitsControl(View view, int x, int y) {
        if (!view.isShown() || view.getAlpha() == 0) return false;
        android.graphics.Rect rect = new android.graphics.Rect();
        if (!view.getGlobalVisibleRect(rect) || !rect.contains(x, y)) return false;
        if ((view.isClickable() || view.getId() == R.id.playback_progress || view instanceof android.widget.SeekBar)
                && rect.height() < getView().getHeight() * .8f) return true;
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++)
                if (hitsControl(group.getChildAt(i), x, y)) return true;
        }
        return false;
    }

    private void toggleVideoControls() {
        if (getView() == null || !isResumed()) return;
        if (isOverlayShown()) hideControlsOverlay(true);
        else {
            if (touchRows()) {
                showControls(true);
            } else {
                getView().requestFocus();
                tickle();
            }
            mPlaybackPresenter.onKeyDown(-1);
        }
    }

    public void onDispatchGenericMotionEvent(MotionEvent event) {
        applyTickle(event);
    }

    private void applyTickle(MotionEvent event) {
        if (getView() != null && !isOverlayShown()) {
            getView().requestFocus(); // fix mouse DPAD emulation on API 28+
        }

        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            tickle(); // show Player UI
        }

        mPlaybackPresenter.onKeyDown(-1); // reset ui timer
    }

    public void onFinish() {
        if (Util.SDK_INT > 23) {
            maybeReleasePlayer();
        }

        mPlaybackPresenter.onFinish();
    }

    public void onPIPChanged(boolean isInPIP) {
        if (!isInPIP) {
            // Fix partially disappeared buttons after exit from PIP???
            notifyPlaybackRowChanged();
        }
    }

    @Override
    protected void onSeekPositionChanged(long positionMs) {
        mPlaybackPresenter.onSeekPositionChanged(positionMs);
    }

    public void skipToNext() {
        if (mPlayerGlue != null) {
            mPlayerGlue.next();
        }
    }

    public void skipToPrevious() {
        if (mPlayerGlue != null) {
            mPlayerGlue.previous();
        }
    }

    public void rewind() {
        if (mPlayerGlue != null) {
            mPlayerGlue.rewind();
        }
    }

    public void fastForward() {
        if (mPlayerGlue != null) {
            mPlayerGlue.fastForward();
        }
    }

    private int getPlayerRowIndex() {
        int selectedPosition = 0;

        if (mRowsSupportFragment != null && mRowsSupportFragment.getVerticalGridView() != null) {
            selectedPosition = mRowsSupportFragment.getVerticalGridView().getSelectedPosition();
        }

        return selectedPosition;
    }

    private void setPlayerRowIndex(int index) {
        if (index == 0) browsingRows = false;
        if (mRowsSupportFragment != null && mRowsSupportFragment.getVerticalGridView() != null) {
            mRowsSupportFragment.getVerticalGridView().setSelectedPosition(index);
        }
    }

    @Override
    public void restartEngine() {
        if (isDetached() || getContext() == null) {
            Log.e(TAG, "Can't restart engine. Seems that player activity is being destroyed.");
            return;
        }

        releasePlayer();
        // Improve memory usage??? Player may hangs on a second after close
        //Runtime.getRuntime().gc();
        initializePlayer();
    }

    @Override
    public void reloadPlayback() {
        if (mPlayer != null) {
            mPlaybackPresenter.onEngineReleased();
            mPlaybackPresenter.onEngineInitialized();
        }
    }

    /**
     * Internal method. Intended for enclosed Activity.
     */
    public void maybeReleasePlayer() {
        if (getActivity() instanceof PlaybackActivity && ((PlaybackActivity)getActivity()).keepAudio()) return;
        if (isEngineBlocked()) {
            Log.d(TAG, "releasePlayer: Playback activity is blocked. Exiting...");
            return;
        }

        releasePlayer();
    }

    private void releasePlayer() {
        if (mPlayer != null) {
            Log.d(TAG, "releasePlayer: Start releasing player engine...");
            mPlaybackPresenter.onEngineReleased();
            destroyPlayerObjects();
        }
    }

    private void initializePlayer() {
        if (mPlayer != null) {
            Log.d(TAG, "Skip player initialization.");
            return;
        }

        createPlayerObjects();

        mPlaybackPresenter.setView(this); // replaced by the embed player?
        mPlaybackPresenter.onEngineInitialized();
    }

    private void destroyPlayerObjects() {
        browsingRows = false;
        setAdapter(null); // PlayerGlue->LeanbackPlayerAdapter->Context memory leak fix
        if (mRowsAdapter != null) {
            mRowsAdapter.clear();
            mRowsAdapter = null;
        }
        // pollution exo SegmentBase.SegmentTimelineElement 3 million allocation and grown after the player reinstantiation
        setPlaybackRow(null);
        setOnPlaybackItemViewClickedListener(null);
        setHostCallback(null);
        setPlaybackSeekUiClient(null);
        setPlaybackRowPresenter(null);
        setOnKeyInterceptListener(null);
        if (mRowsSupportFragment != null && mRowsSupportFragment.getVerticalGridView() != null) {
            mRowsSupportFragment.getVerticalGridView().removeOnScrollListener(rowScroll);
            mRowsSupportFragment.getVerticalGridView().setAdapter(null);
            mRowsSupportFragment.getBridgeAdapter().clear();
            mRowsSupportFragment.getBridgeAdapter().getPresenterMapper().clear();
            mRowsSupportFragment = null;
        }
        if (mMediaSessionConnector != null) {
            mMediaSessionConnector.setPlayer(null);
            mMediaSessionConnector.setControlDispatcher(null);
            mMediaSessionConnector.setMediaMetadataProvider(null);
            mMediaSessionConnector.setQueueNavigator(null);
            mMediaSessionConnector = null;
        }
        if (mMediaSession != null) {
            if (getContext() != null) PlaybackNotice.detach(getContext(),mMediaSession);
            mMediaSession.setActive(false);
            mMediaSession.release();
            mMediaSession = null;
        }
        if (mPlayerGlue != null) {
            ((PlaybackTransportRowPresenter) mPlayerGlue.getPlaybackRowPresenter()).setOnActionLongClickedListener(null);
            ((PlaybackTransportRowPresenter) mPlayerGlue.getPlaybackRowPresenter()).setOnActionClickedListener(null);
            mPlayerGlue.getPlayerAdapter().onDetachedFromHost();
            mPlayerGlue.setHost(null);
            mPlayerGlue = null;
        }
        if (mDebugInfoManager != null) {
            mDebugInfoManager.show(false);
            mDebugInfoManager = null;
        }
        mPlayerInitializer.release();
        // Fix access calls when player isn't initialized
        endHandoff();
        mExoPlayerController.release();
        mPlayer = null;
        floatingSelector = null;
        mSubtitleManager = null;
        if (mYouTubeOverlay != null) {
            mYouTubeOverlay
                    .player(null)
                    .playerView(null)
                    .performListener(null);
        }
        mDoubleTapPlayerAdapter = null;
    }

    private void createPlayerObjects() {
        // NOTE: position matters!

        createPlayer();

        createPlayerGlue();

        //createSubtitleManager();

        //createDebugManager();

        createMediaSession();

        initializePlayerRows();

        initializeGlobalClock();

        initializeGlobalEndingTime();

        initializePixelRatio();

        initializeDoubleTapHandler();
    }

    private void createPlayer() {
        // Use default or pass your bandwidthMeter here: bandwidthMeter = new DefaultBandwidthMeter.Builder(getContext()).build()
        DefaultTrackSelector trackSelector = new RestoreTrackSelector(new AdaptiveTrackSelection.Factory());
        floatingSelector = trackSelector;
        mutedRenderers.clear();
        mExoPlayerController.setTrackSelector(trackSelector);

        DefaultRenderersFactory renderersFactory = new CustomOverridesRenderersFactory(getContext());
        mPlayer = mPlayerInitializer.createPlayer(getContext(), renderersFactory, trackSelector);

        mPlayer.addVideoListener(new com.google.android.exoplayer2.video.VideoListener() {
            @Override public void onRenderedFirstFrame() {
                if (layer() != null) layer().firstFrame(getVideo());
            }
        });
        mExoPlayerController.setPlayer(mPlayer);
    }

    private void createPlayerGlue() {
        PlayerAdapter playerAdapter = new LeanbackPlayerAdapter(getContext(), mPlayer, UPDATE_DELAY_MS); // NOTE: possible context memory leak

        OnActionClickedListener playerActionListener = new PlayerActionListener();
        mPlayerGlue = new VideoPlayerGlue(getContext(), playerAdapter, playerActionListener); // NOTE: possible context memory leak
        mPlayerGlue.setHost(new SurfacePlaybackFragmentGlueHost(this));
        mPlayerGlue.setSeekEnabled(true);
        // Static sabr timeline doesn't know the live stream state. Ask the controller when needed (like dash does)
        mPlayerGlue.setLiveStateProvider(mExoPlayerController);
        mPlayerGlue.setControlsOverlayAutoHideEnabled(false); // don't show controls on some player events like play/pause/end
        StoryboardSeekDataProvider.setSeekProvider(mPlayerGlue);
        hideControlsOverlay(true); // fix player ui not synced correctly

        mIsUIAnimationsEnabled = getPlayerTweaksData().isUIAnimationsEnabled();

        mExoPlayerController.setPlayerView(mPlayerGlue);
    }

    private void createSubtitleManager() {
        if (getView() == null || mPlayer == null) {
            return;
        }

        if (mSubtitleManager == null) {
            View captions = getView().findViewById(R.id.leanback_subtitles);
            if (com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(captions.getContext())
                    && getResources().getConfiguration().smallestScreenWidthDp < 600) {
                int inset = Math.round(16 * getResources().getDisplayMetrics().density);
                captions.setPadding(inset,0,inset,0);
            }
            mSubtitleManager = new SubtitleManager(getView().findViewById(R.id.leanback_subtitles));

            // subs renderer
            if (mPlayer.getTextComponent() != null) {
                mPlayer.getTextComponent().addTextOutput(mSubtitleManager);
            }
        }
    }

    private void createDebugManager() {
        if (getView() == null) {
            return;
        }

        if (mDebugInfoManager == null) {
            mDebugInfoManager = new DebugInfoManager(getView().findViewById(R.id.debug_view_group), mPlayer, mPlayerInitializer);
        }
    }

    private void initializeGlobalClock() {
        if (getView() == null) {
            return;
        }

        DateTimeView clock = getView().findViewById(R.id.global_time);
        clock.showDate(false);
        clock.setVisibility(getPlayerData().isGlobalClockEnabled() ? View.VISIBLE : View.GONE);
    }

    private void initializeGlobalEndingTime() {
        if (getView() == null) {
            return;
        }

        EndingTimeView endingTime = getView().findViewById(R.id.global_ending_time);
        endingTime.setVisibility(getPlayerData().isGlobalEndingTimeEnabled() ? View.VISIBLE : View.GONE);
    }

    private void initializePixelRatio() {
        setPixelRatio(getPlayerTweaksData().getPixelRatio());
    }

    private void refreshTouchOptions() {
        if (mYouTubeOverlay == null || !isAdded()) return;
        boolean tablet = com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(requireContext());
        mYouTubeOverlay.seekSeconds(tablet ? TouchControls.seconds(requireContext()) : getPlayerData().getSeekIncrementMs() / 1_000);
        mYouTubeOverlay.setReducedMotion(tablet && TabletTheme.duration(mYouTubeOverlay,1) == 0);
    }

    private void initializeDoubleTapHandler() {
        if (getContext() == null || getView() == null || !Helpers.isTouchSupported(getContext())) {
            return;
        }

        if (mYouTubeOverlay == null) {
            ViewStub youTubeOverlayStub = getView().findViewById(R.id.youtube_overlay_stub);
            if (youTubeOverlayStub != null) {
                mYouTubeOverlay = (YouTubeOverlay) youTubeOverlayStub.inflate();
            } else {
                mYouTubeOverlay = getView().findViewById(R.id.youtube_overlay);
            }
        }

        refreshTouchOptions();
        mDoubleTapPlayerAdapter = new DoubleTapPlayerAdapter(getView());
        mDoubleTapPlayerAdapter.onSingleTap(event -> toggleVideoControls());
        mDoubleTapPlayerAdapter.controller(mYouTubeOverlay);
        mYouTubeOverlay
                .player(mPlayer)
                .playerView(mDoubleTapPlayerAdapter)
                .performListener(new PerformListener() {
            @Override
            public void onAnimationStart() {
                mYouTubeOverlay.setVisibility(View.VISIBLE);
            }

            @Override
            public void onAnimationEnd() {
                mYouTubeOverlay.setVisibility(View.GONE);
            }

            @Override
            public Boolean shouldForward(@NonNull Player player, @NonNull DoubleTapPlayerView playerView, float posX) {
                Boolean direction = null;
                if (isAdded() && player.getPlaybackState() != Player.STATE_IDLE && player.isCurrentWindowSeekable()
                        && (!com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(requireContext())
                        || TouchControls.enabled(requireContext(),"doubleSeek"))) {
                    direction = com.liskovsoft.smartyoutubetv2.common.app.presenters.TabletPolicy.seekDirection(
                            posX,playerView.getPlayerWidth(),player.getCurrentPosition(),player.getDuration());
                }
                if (direction == null) playerView.cancelInDoubleTapMode();
                return direction;
            }
        });
    }

    private void createMediaSession() {
        if (VERSION.SDK_INT <= 19 || getContext() == null) {
            // Fix Android 4.4 bug: java.lang.IllegalArgumentException: MediaButtonReceiver component may not be null
            return;
        }

        // NOTE: No way to disable only a notifications. We need to disable the media session instead.
        boolean disableNotifications = getPlayerTweaksData().isPlaybackNotificationsDisabled();
        mMediaSession = new MediaSessionCompat(getContext().getApplicationContext(), getContext().getPackageName()); // NOTE: mem leak fix (SegmentTimelineElement)
        mMediaSession.setActive(!disableNotifications);
        mMediaSessionConnector = new MediaSessionConnector(mMediaSession);

        try {
            mMediaSessionConnector.setPlayer(mPlayer);
        } catch (NoSuchMethodError e) {
            // Android 9, Sony
            // No virtual method setState(IJFJ)Landroid/media/session/PlaybackState$Builder;
            // in class Landroid/media/session/PlaybackState$Builder;
            return;
        }

        // NOTE: Don't set to null. This won't disable a notifications but makes them empty.
        mMediaSessionConnector.setMediaMetadataProvider(player -> {
            if (getVideo() == null) {
                return null;
            }

            MediaMetadataCompat.Builder metadataBuilder = new MediaMetadataCompat.Builder();

            com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.VideoStateController privacy =
                    mPlaybackPresenter.getController(com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.VideoStateController.class);
            if (PrivateSession.active() || privacy != null && privacy.isPrivateSession())
                return metadataBuilder.putString(MediaMetadataCompat.METADATA_KEY_TITLE,"SmartTube").build();
            metadataBuilder.putString(MediaMetadataCompat.METADATA_KEY_MEDIA_ID, getVideo().videoId);
            metadataBuilder.putString(MediaMetadataCompat.METADATA_KEY_TITLE, getVideo().getTitleFull());
            metadataBuilder.putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_TITLE, getVideo().getTitleFull());
            metadataBuilder.putString(MediaMetadataCompat.METADATA_KEY_ARTIST, getVideo().getAuthor());
            metadataBuilder.putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_SUBTITLE, Helpers.toString(getVideo().getSecondTitleFull()));
            metadataBuilder.putString(MediaMetadataCompat.METADATA_KEY_ALBUM_ART_URI, getVideo().getCardImageUrl());
            metadataBuilder.putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON_URI, getVideo().getCardImageUrl());
            metadataBuilder.putLong(MediaMetadataCompat.METADATA_KEY_DURATION, getDurationMs());

            return metadataBuilder.build();
        });

        mMediaSessionConnector.setQueueNavigator(new BackboneQueueNavigator() {
            @Override
            public long getSupportedQueueNavigatorActions(Player player) {
                return PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS | PlaybackStateCompat.ACTION_SKIP_TO_NEXT;
            }

            @Override
            public void onSkipToPrevious(Player player, ControlDispatcher controlDispatcher) {
                mPlaybackPresenter.onPreviousClicked();
            }

            @Override
            public void onSkipToNext(Player player, ControlDispatcher controlDispatcher) {
                mPlaybackPresenter.onNextClicked();
            }
        });

        if (!disableNotifications && getActivity() instanceof PlaybackActivity
                && com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(requireContext())) {
            PlaybackNotice.attach(requireActivity(),mMediaSession,mMediaSessionConnector);
        }

        // Fix exoplayer pause when switching AFR. The code seems buggy.
        mMediaSessionConnector.setControlDispatcher(new DefaultControlDispatcher() {
            @Override
            public boolean dispatchSetPlayWhenReady(Player player, boolean playWhenReady) {
                // Fix exoplayer pause after activity is resumed (AFR switching).
                // It's tied to activity state transitioning because window has different mode.
                // NOTE: may be a problems with background playback or bluetooth button events
                if (System.currentTimeMillis() - getPlayerData().getAfrSwitchTimeMs() < 5_000) {
                    return false;
                }

                return super.dispatchSetPlayWhenReady(player, playWhenReady);
            }
        });
    }

    private void initializePlayerRows() {
        mRowsSupportFragment = (RowsSupportFragment) getChildFragmentManager().findFragmentById(
                R.id.playback_controls_dock);

        /*
         * To add a new row to the mPlayerAdapter and not lose the controls row that is provided by the
         * glue, we need to compose a new row with the controls row and our related videos row.
         *
         * We start by creating a new {@link ClassPresenterSelector}. Then add the controls row from
         * the media player glue, then add the related videos row.
         */
        ClassPresenterSelector presenterSelector = new ClassPresenterSelector();
        presenterSelector.addClassPresenter(
                mPlayerGlue.getControlsRow().getClass(), mPlayerGlue.getPlaybackRowPresenter());
        presenterSelector.addClassPresenter(ListRow.class, mRowPresenter);

        mRowsAdapter = new ArrayObjectAdapter(presenterSelector);

        // player controls row
        mRowsAdapter.add(mPlayerGlue.getControlsRow());

        setAdapter(mRowsAdapter);
        if (com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(requireContext())
                && mRowsSupportFragment != null && mRowsSupportFragment.getVerticalGridView() != null) {
            mRowsSupportFragment.getVerticalGridView().setPreserveTouchScroll(true);
            androidx.leanback.widget.VerticalGridView rows = mRowsSupportFragment.getVerticalGridView();
            int originalTop = rows.getPaddingTop();
            boolean originalClip = rows.getClipToPadding();
            rows.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
                if (!isAdded() || mRowsSupportFragment == null || mRowsSupportFragment.getVerticalGridView() != rows) return;
                boolean suggestions = touchRows() && isSuggestionsShown();
                int top = suggestions ? Math.max(originalTop,Math.round(76*getResources().getDisplayMetrics().density)) : originalTop;
                if (rows.getPaddingTop() != top) {
                    rows.setClipToPadding(suggestions || originalClip);
                    rows.setPaddingRelative(rows.getPaddingStart(),top,rows.getPaddingEnd(),rows.getPaddingBottom());
                }
            });
            mRowsSupportFragment.getVerticalGridView().addOnScrollListener(rowScroll);
        }
    }

    private void initPresenters() {
        mRowPresenter = new CustomListRowPresenter() {
            @Override
            protected void onBindRowViewHolder(RowPresenter.ViewHolder holder, Object item) {
                super.onBindRowViewHolder(holder, item);

                focusPendingSuggestedItem(holder);
            }

            @Override
            protected void onRowViewSelected(RowPresenter.ViewHolder holder, boolean selected) {
                super.onRowViewSelected(holder, selected);

                updatePlayerBackground();

                // Don't select the pending item here because multiple items will be focused.
                //if (selected) {
                //    focusPendingSuggestedItem();
                //}
            }
        };
        mRowPresenter.enableChildRoundedCorners(getMainUIData().isUiTweakEnabled(MainUIData.UI_TWEAK_ROUNDED_CORNERS));

        mCardPresenter = new VideoCardPresenter();
        mShortsPresenter = new ShortsCardPresenter();
    }

    private void setupEventListeners() {
        setOnItemViewClickedListener(new ItemViewClickedListener());
        setOnItemViewSelectedListener(new ItemViewSelectedListener());
        mCardPresenter.setOnItemViewLongPressedListener(new ItemViewLongPressedListener());
        mShortsPresenter.setOnItemViewLongPressedListener(new ItemViewLongPressedListener());
    }

    private final class ItemViewLongPressedListener implements OnItemLongPressedListener {
        @Override
        public void onItemLongPressed(
                Presenter.ViewHolder itemViewHolder,
                Object item) {

            if (item instanceof Video) {
                mPlaybackPresenter.onSuggestionItemLongClicked((Video) item);
            }
        }
    }

    private final class ItemViewClickedListener implements androidx.leanback.widget.OnItemViewClickedListener {
        @Override
        public void onItemClicked(
                Presenter.ViewHolder itemViewHolder,
                Object item,
                RowPresenter.ViewHolder rowViewHolder,
                Row row) {

            if (item instanceof Video) {
                mPlaybackPresenter.onSuggestionItemClicked((Video) item);
            }
        }
    }

    private final class ItemViewSelectedListener implements OnItemViewSelectedListener {
        @Override
        public void onItemSelected(Presenter.ViewHolder itemViewHolder, Object item,
                                   RowPresenter.ViewHolder rowViewHolder, Row row) {
            if (item instanceof Video) {
                mBackgroundManager.setBackgroundFrom((Video) item);

                checkScrollEnd((Video)item);
            }
        }

        private void checkScrollEnd(Video item) {
            for (VideoGroupObjectAdapter adapter : mVideoGroupAdapters.values()) {
                int index = adapter.indexOf(item);

                if (index != -1) {
                    int size = adapter.size();
                    if (index > (size - 4)) {
                        mPlaybackPresenter.onScrollEnd(item);
                    }
                    break;
                }
            }
        }
    }

    private class PlayerActionListener implements VideoPlayerGlue.OnActionClickedListener {
        @Override
        public void onPrevious() {
            mPlaybackPresenter.onPreviousClicked();
        }

        @Override
        public void onNext() {
            mPlaybackPresenter.onNextClicked();
        }

        @Override
        public void onPlay() {
            mPlaybackPresenter.onPlayClicked();
        }

        @Override
        public void onPause() {
            mPlaybackPresenter.onPauseClicked();
        }

        @Override
        public void onAction(int actionId, int actionIndex) {
            mPlaybackPresenter.onButtonClicked(actionId, actionIndex);
        }

        @Override
        public void onLongAction(int actionId, int actionIndex) {
            mPlaybackPresenter.onButtonLongClicked(actionId, actionIndex);
        }

        @Override
        public void onTopEdgeFocused() {
            showOverlay(false);
        }

        @Override
        public boolean onKeyDown(int keyCode) {
            return mPlaybackPresenter.onKeyDown(keyCode);
        }
    }

    // Begin Ui events

    @Override
    public void setVideo(Video video) {
        clearPlaybackFailure();
        mExoPlayerController.setVideo(video);
        if (mMediaSessionConnector != null) mMediaSessionConnector.invalidateMediaSessionMetadata();
        if (touchRows() && getView() != null) getView().requestLayout();

        if (mPlayerGlue != null && video != null) {
            // Preserve player formatting
            mPlayerGlue.setTitle(video.getTitleFull() != null ? video.getTitleFull() : "...");
            mPlayerGlue.setSubtitle(video.getSecondTitleFull() != null ? createSubtitle(video) : "...");
            mPlayerGlue.setVideo(video);
        }
    }

    @Override
    public void showBackground(String url) {
        mBackgroundManager.showBackground(url);
    }

    @Override
    public void showBackgroundColor(int colorResId) {
        mBackgroundManager.showBackgroundColor(colorResId);
    }

    private CharSequence createSubtitle(Video video) {
        CharSequence result = video.getSecondTitleFull();

        if (getContext() != null && video.isLive) {
            result = TextUtils.concat( result, " ", Video.TERTIARY_TEXT_DELIM, " ", Utils.color(getContext().getString(R.string.badge_live), ContextCompat.getColor(getContext(), R.color.red)));
        }

        if (getContext() != null && video.likeCount != null) {
            result = TextUtils.concat(result, " ", Video.TERTIARY_TEXT_DELIM, " ", video.likeCount, Helpers.NON_BREAKING_SPACE, Helpers.THUMB_UP); // color of thumb cannot be changed
        }

        if (getContext() != null && video.dislikeCount != null) {
            result = TextUtils.concat(result, " ", Video.TERTIARY_TEXT_DELIM, " ", video.dislikeCount, Helpers.NON_BREAKING_SPACE, Helpers.THUMB_DOWN); // color of thumb cannot be changed
        }

        if (getContext() != null && video.subscriberCount != null) {
            result = TextUtils.concat(result, " ", Video.TERTIARY_TEXT_DELIM, " ", video.subscriberCount.replace(" ", Helpers.NON_BREAKING_SPACE));
        }

        return result;
    }

    private CharSequence createNextTitle(Video video) {
        CharSequence result = null;

        if (video != null) {
            result = YouTubeHelper.createInfo(video.getTitle(), video.getAuthor());
        }

        return result;
    }

    @Override
    public void loadStoryboard() {
        if (mPlayerGlue.getSeekProvider() instanceof StoryboardSeekDataProvider) {
            ((StoryboardSeekDataProvider) mPlayerGlue.getSeekProvider()).init(getVideo(), mExoPlayerController.getDurationMs());
        }
    }

    @Override
    public void setTitle(String title) {
        mPlayerGlue.setTitle(title);
    }

    @Override
    public void showProgressBar(boolean show) {
        if (getProgressBarManager() == null) {
            return;
        }

        // Fix interrupted progress (by suggestions, etc). The video player can handle these states correctly.
        if (mExoPlayerController.isLoading() || mExoPlayerController.isBuffering()) {
            return;
        }

        if (show) {
            getProgressBarManager().show();
        } else {
            getProgressBarManager().hide();
        }
    }

    @Override
    public void setSeekBarSegments(List<SeekBarSegment> segments) {
        if (mPlayerGlue != null) {
            mPlayerGlue.setSeekBarSegments(segments);
        }
    }

    @Override
    public void updateEndingTime() {
        if (getView() != null) {
            EndingTimeView endingTime = getView().findViewById(R.id.global_ending_time);
            endingTime.update();
        }
    }

    @Override
    public void setChatReceiver(ChatReceiver chatReceiver) {
        if (getView() != null) {
            LiveChatView liveChat = getView().findViewById(R.id.live_chat);
            liveChat.setChatReceiver(chatReceiver);
        }
    }

    // End Ui events

    // Begin Engine Events

    @Override
    public void openSabr(MediaItemFormatInfo formatInfo) {
        mExoPlayerController.openSabr(formatInfo);
    }

    @Override
    public void openDash(MediaItemFormatInfo formatInfo) {
        mExoPlayerController.openDash(formatInfo);
    }

    @Override
    public void openDash(InputStream dashManifest) {
        mExoPlayerController.openDash(dashManifest);
    }

    @Override
    public void openDashUrl(String dashManifestUrl) {
        mExoPlayerController.openDashUrl(dashManifestUrl);
    }

    @Override
    public void openHlsUrl(String hlsPlaylistUrl) {
        mExoPlayerController.openHlsUrl(hlsPlaylistUrl);
    }

    @Override
    public void openUrlList(List<String> urlList) {
        mExoPlayerController.openUrlList(urlList);
    }

    @Override
    public void openMerged(MediaItemFormatInfo formatInfo, String hlsPlaylistUrl) {
        mExoPlayerController.openMerged(formatInfo, hlsPlaylistUrl);
    }

    @Override
    public void openMerged(InputStream dashManifest, String hlsPlaylistUrl) {
        mExoPlayerController.openMerged(dashManifest, hlsPlaylistUrl);
    }

    @Override
    public long getPositionMs() {
        return mExoPlayerController.getPositionMs();
    }

    @Override
    public void setPositionMs(long positionMs) {
        mExoPlayerController.setPositionMs(positionMs);
    }

    @Override
    public long getDurationMs() {
        return mExoPlayerController.getDurationMs();
    }

    @Override
    public void setPlayWhenReady(boolean play) {
        mExoPlayerController.setPlayWhenReady(play);
    }

    @Override
    public boolean getPlayWhenReady() {
        return mExoPlayerController.getPlayWhenReady();
    }

    @Override
    public boolean isPlaying() {
        return mExoPlayerController.isPlaying();
    }

    @Override
    public boolean isLoading() {
        return mExoPlayerController.isLoading();
    }

    @Override
    public List<FormatItem> getVideoFormats() {
        return mExoPlayerController.getVideoFormats();
    }

    @Override
    public List<FormatItem> getAudioFormats() {
        return mExoPlayerController.getAudioFormats();
    }

    @Override
    public List<FormatItem> getSubtitleFormats() {
        return mExoPlayerController.getSubtitleFormats();
    }

    @Override
    public void setFormat(FormatItem formatItem) {
        // Android 4.4 fix for format selection dialog (player destroyed when dialog is focused)
        mExoPlayerController.selectFormat(formatItem);
    }

    @Override
    public FormatItem getVideoFormat() {
        return mExoPlayerController.getVideoFormat();
    }

    @Override
    public FormatItem getAudioFormat() {
        return mExoPlayerController.getAudioFormat();
    }

    @Override
    public FormatItem getSubtitleFormat() {
        return mExoPlayerController.getSubtitleFormat();
    }

    @Override
    public boolean isEngineInitialized() {
        return mPlayer != null;
    }

    @Override
    public void blockEngine(boolean block) {
        mIsEngineBlocked = block;
    }

    @Override
    public boolean isEngineBlocked() {
        return mIsEngineBlocked;
    }

    @Override
    public boolean isInPIPMode() {
        PlaybackActivity playbackActivity = (PlaybackActivity) getActivity();

        if (playbackActivity == null) {
            return false;
        }

        // Old api fix
        return playbackActivity.isInPipMode();
    }

    @Override
    public boolean containsMedia() {
        return mExoPlayerController.containsMedia();
    }

    @Override
    public float getSpeed() {
        return mExoPlayerController.getSpeed();
    }

    @Override
    public void setSpeed(float speed) {
        mExoPlayerController.setSpeed(speed);
        // NOTE: Real speed isn't changed immediately, so use supplied speed data
        setButtonState(R.id.action_video_speed, speed != 1.0f ? PlayerUI.BUTTON_ON : PlayerUI.BUTTON_OFF);
    }

    @Override
    public float getPitch() {
        return mExoPlayerController.getPitch();
    }

    @Override
    public void setPitch(float pitch) {
        mExoPlayerController.setPitch(pitch);
    }

    @Override
    public float getVolume() {
        return mExoPlayerController.getVolume();
    }

    private float shortVolume = .5f;

    void toggleShortMute() {
        if (!isAdded() || getVideo() == null) return;
        boolean mute = getVolume() > 0;
        if (mute) shortVolume = getVolume();
        requireContext().getSharedPreferences("tablet_ui",0).edit().putBoolean("shortsMuted",mute).apply();
        mExoPlayerController.setVolume(mute ? 0 : shortVolume);
    }

    @Override
    public void setVolume(float volume) {
        Video video = getVideo();
        if (volume > 0 && isAdded() && video != null && (video.isShorts || video.belongsToShorts())
                && com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(requireContext())
                && requireContext().getSharedPreferences("tablet_ui",0).getBoolean("shortsMuted",false)) {
            shortVolume = volume;
            volume = 0;
        }
        mExoPlayerController.setVolume(volume);
    }

    @Override
    public int getResizeMode() {
        return getResize();
    }

    @Override
    public void setResizeMode(int mode) {
        setResize(mode);
    }

    @Override
    public void setZoomPercents(int percents) {
        setZoom(percents);
    }

    @Override
    public void setAspectRatio(float ratio) {
        setAspect(ratio);
    }

    @Override
    public void setRotationAngle(int angle) {
        setRotation(angle);
    }

    @Override
    public void setVideoFlipEnabled(boolean enabled) {
        setFlipEnabled(enabled);
    }

    @Override
    public void setVideoGravity(int gravity) {
        setGravity(gravity);
    }

    @Override
    public Throwable getUnthrownError() {
        return mExoPlayerController.getUnthrownError();
    }

    // End Engine Events

    @Override
    public void onDestroy() {
        clearPlaybackFailure();
        super.onDestroy();

        Log.d(TAG, "Destroying PlaybackFragment...");

        // Fix situations when engine didn't properly destroyed.
        // E.g. after closing dialogs.
        releasePlayer();

        if (mPlaybackPresenter.getView() == this) {
            mPlaybackPresenter.onViewDestroyed();
        }
    }

    @Override
    public Video getVideo() {
        if (mExoPlayerController == null) {
            return null;
        }

        return mExoPlayerController.getVideo();
    }

    @Override
    public void finish() {
        LeanbackActivity activity = getLeanbackActivity();

        if (activity != null) {
            activity.finish();
        }
    }

    /**
     * Force finish (PIP etc)
     */
    @Override
    public void finishReally() {
        LeanbackActivity activity = getLeanbackActivity();

        if (activity != null) {
            activity.finishReally();
        }
    }

    @Override
    public boolean isOverlayShown() {
        return isControlsOverlayVisible();
    }

    @Override
    public boolean isSuggestionsShown() {
        return isControlsOverlayVisible() && (browsingRows || !touchRows() && getPlayerRowIndex() != 0);
    }

    @Override
    public boolean isControlsShown() {
        return isControlsOverlayVisible() && !isSuggestionsShown();
    }

    private boolean animateControls() {
        View view = getView();
        return mIsUIAnimationsEnabled && (view == null ||
                !com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(view.getContext()) || TabletTheme.duration(view,1) > 0);
    }

    @Override
    public void showControlsOverlay(boolean runAnimation) {
        super.showControlsOverlay(animateControls());
        if (getActivity() != null) getActivity().getWindow().getDecorView().requestLayout();

        // Do throttle. Called so many times. Rely on boxing because initial state is unknown.
        if (mIsControlsShownPreviously != null && mIsControlsShownPreviously) {
            return;
        }

        updatePlayerBackground();

        if (mPlayerGlue != null) {
            mPlayerGlue.setControlsVisibility(true);
        }

        if (mPlaybackPresenter != null) {
            mPlaybackPresenter.onControlsShown(true);
        }

        mIsControlsShownPreviously = true;
    }

    @Override
    public void hideControlsOverlay(boolean runAnimation) {
        browsingRows = false;
        super.hideControlsOverlay(animateControls());
        if (getActivity() != null) getActivity().getWindow().getDecorView().requestLayout();

        // Do throttle. Called so many times. Rely on boxing because initial state is unknown.
        if (mIsControlsShownPreviously != null && !mIsControlsShownPreviously) {
            return;
        }

        if (mPlayerGlue != null) {
            mPlayerGlue.setControlsVisibility(false);
        }

        if (mPlaybackPresenter != null) {
            mPlaybackPresenter.onControlsShown(false);
        }

        mIsControlsShownPreviously = false;
    }

    /**
     * Show controls or suggestions: depending what has been shown last.
     */
    @Override
    public void showOverlay(boolean show) {
        if (forbidShowOverlay(show)) {
            return;
        }

        if (show) {
            showControlsOverlay(true);
        } else {
            hideControlsOverlay(true);
        }
    }

    @Override
    public void showSuggestions(boolean show) {
        if (forbidShowOverlay(show)) {
            return;
        }

        showOverlay(show);

        if (show && !isSuggestionsShown() && !isSuggestionsEmpty()) {
            if (touchRows()) browsingRows = true;
            setPlayerRowIndex(1);
            updatePlayerBackground();
            if (getView() != null) getView().requestLayout();
        }
    }

    /**
     * The same as {@link #showOverlay(boolean)} but scrolls from suggestions to controls if needed.
     */
    @Override
    public void showControls(boolean show) {
        if (forbidShowOverlay(show)) {
            return;
        }

        browsingRows = false;
        showOverlay(show);

        setPlayerRowIndex(0);
    }

    @Override
    public int getButtonState(int buttonId) {
        if (mPlayerGlue == null) {
            return -1;
        }

        return mPlayerGlue.getButtonState(buttonId);
    }

    @Override
    public void setButtonState(int buttonId, int buttonState) {
        if (mPlayerGlue != null) {
            mPlayerGlue.setButtonState(buttonId, buttonState);
        }
    }

    @Override
    public void setChannelIcon(String iconUrl) {
        if (mPlayerGlue != null) {
            mPlayerGlue.setChannelIcon(iconUrl);
        }
    }

    @Override
    public void setSeekPreviewTitle(String title) {
        if (mPlayerGlue != null) {
            mPlayerGlue.setSeekPreviewTitle(title); // seeking ui
            // NOTE: setBody re-renders ui on change
            //mPlayerGlue.setBody(title); // full ui
        }
    }

    @Override
    public void setNextTitle(Video nextVideo) {
        if (mPlayerGlue != null) {
            mPlayerGlue.setNextTitle(createNextTitle(nextVideo));
        }
    }

    @Override
    public void showDebugInfo(boolean show) {
        createDebugManager();
        if (mDebugInfoManager != null) {
            mDebugInfoManager.show(show);
        }
    }

    @Override
    public void showSubtitles(boolean show) {
        createSubtitleManager();
        if (mSubtitleManager != null) {
            mSubtitleManager.show(show);
        }
    }

    public boolean isDebugInfoShown() {
        createDebugManager();
        return mDebugInfoManager != null && mDebugInfoManager.isShown();
    }

    @Override
    public void updateSuggestions(VideoGroup group) {
        if (mRowsAdapter == null) {
            Log.e(TAG, "Related videos row not initialized yet.");
            return;
        }

        if (group == null || group.isEmpty()) {
            Log.e(TAG, "Suggestions row is empty!");
            return;
        }

        if (group.getAction() == VideoGroup.ACTION_SYNC) {
            VideoGroupObjectAdapter adapter = mVideoGroupAdapters.get(group.getId());
            if (adapter != null) {
                adapter.sync(group);
            }
            return;
        } else if (group.getAction() == VideoGroup.ACTION_REPLACE) {
            VideoGroupObjectAdapter adapter = mVideoGroupAdapters.get(group.getId());
            if (adapter != null) {
                adapter.clear();
                adapter.add(group);
                return;
            }
        }

        VideoGroupObjectAdapter existingAdapter = GridFragmentHelper.findRelatedAdapter(mVideoGroupAdapters, group, this::freeze);

        if (existingAdapter == null) {
            HeaderItem rowHeader = new HeaderItem(group.getTitle());
            int videoGroupId = group.getId(); // Create unique int from category.

            VideoGroupObjectAdapter videoGroupAdapter = new VideoGroupObjectAdapter(group,
                    group.isChapters() && touchRows() ? chapterCards : group.isShorts() ? mShortsPresenter : mCardPresenter);

            mVideoGroupAdapters.put(videoGroupId, videoGroupAdapter);

            ListRow row = new ListRow(rowHeader, videoGroupAdapter);

            int newPosition = group.getPosition() + SUGGESTIONS_START_INDEX;
            if (group.getPosition() == -1 || newPosition > mRowsAdapter.size()) {
                mRowsAdapter.add(row);
            } else {
                mRowsAdapter.add(newPosition, row);
            }
        } else {
            Log.d(TAG, "Continue row %s %s", group.getTitle(), System.currentTimeMillis());

            freeze(true);

            existingAdapter.add(group); // continue

            freeze(false);
        }
    }

    @Override
    public void removeSuggestions(VideoGroup group) {
        if (group == null) {
            return;
        }

        VideoGroupObjectAdapter adapter = mVideoGroupAdapters.get(group.getId());

        if (adapter != null) {
            adapter.remove(group);

            if (adapter.isEmpty()) {
                int position = getSuggestionsIndex(group);
                if (position != -1) {
                    mVideoGroupAdapters.remove(group.getId());
                    mRowsAdapter.removeItems(position + SUGGESTIONS_START_INDEX, 1);
                }
            }
        }
    }

    @Override
    public int getSuggestionsIndex(VideoGroup group) {
        if (mRowsAdapter == null) {
            Log.e(TAG, "Related videos row not initialized yet.");
            return -1;
        }

        VideoGroupObjectAdapter existingAdapter = mVideoGroupAdapters.get(group.getId());

        int index = getRowAdapterIndex(existingAdapter);

        return index != -1 ? index - SUGGESTIONS_START_INDEX : -1;
    }

    private int getRowAdapterIndex(VideoGroupObjectAdapter adapter) {
        int index = -1;

        for (int i = 0; i < mRowsAdapter.size(); i++) {
            Object row = mRowsAdapter.get(i);

            if (row instanceof ListRow) {
                ObjectAdapter current = ((ListRow) row).getAdapter();

                if (current == adapter) {
                    index = mRowsAdapter.indexOf(row);
                    break;
                }
            }
        }

        return index;
    }

    @Override
    public VideoGroup getSuggestionsByIndex(int rowIndex) {
        if (getVideo() == null || !getVideo().hasVideo()) {
            return null;
        }

        // NOTE: skip first row. It's PlaybackControlsRow
        int realIndex = rowIndex + SUGGESTIONS_START_INDEX;
        Object row = mRowsAdapter != null && mRowsAdapter.size() > realIndex ? mRowsAdapter.get(realIndex) : null;

        VideoGroup result = null;

        if (row instanceof ListRow) {
            VideoGroupObjectAdapter adapter = (VideoGroupObjectAdapter) ((ListRow) row).getAdapter();
            result = VideoGroup.from(adapter.getAll());
        }

        return result;
    }

    @Override
    public void focusSuggestedItem(int index) {
        if (mRowsSupportFragment != null) {
            ViewHolder vh = mRowsSupportFragment.getRowViewHolder(SUGGESTIONS_START_INDEX);
            // Skip PlaybackRowPresenter.ViewHolder
            if (vh instanceof ListRowPresenter.ViewHolder) {
                ((ListRowPresenter.ViewHolder) vh).getGridView().setSelectedPosition(index);
            }
        }
    }

    @Override
    public void focusSuggestedItem(Video video) {
        if (mPendingFocus != null || video == null || video.getGroup() == null) {
            return;
        }

        mPendingFocus = video;

        focusPendingSuggestedItem(null);
    }

    private void focusPendingSuggestedItem(ViewHolder holder) {
        if (mPendingFocus == null || mPendingFocus.getGroup() == null || mRowsSupportFragment == null) {
            return;
        }

        VideoGroupObjectAdapter existingAdapter = mVideoGroupAdapters.get(mPendingFocus.getGroup().getId());

        if (existingAdapter == null) {
            mPendingFocus = null; // probably a leftover from the previous player instance
            return;
        }

        ViewHolder rowViewHolder;

        if (holder != null && holder.getRow() instanceof ListRow && ((ListRow) holder.getRow()).getAdapter() == existingAdapter) {
            rowViewHolder = holder;
        } else {
            int rowIndex = getRowAdapterIndex(existingAdapter);
            rowViewHolder = mRowsSupportFragment.getRowViewHolder(rowIndex);
        }

        // Skip PlaybackRowPresenter.ViewHolder
        if (rowViewHolder instanceof ListRowPresenter.ViewHolder) {
            int index = existingAdapter.indexOf(mPendingFocus);
            ((ListRowPresenter.ViewHolder) rowViewHolder).getGridView().setSelectedPosition(index);
            mPendingFocus = null;
        }
    }

    @Override
    public void resetSuggestedPosition() {
        setPlayerRowIndex(0);
    }

    @Override
    public void clearSuggestions() {
        if (mRowsAdapter != null && mRowsAdapter.size() > 1) {
            mRowsAdapter.removeItems(SUGGESTIONS_START_INDEX, mRowsAdapter.size() - 1);
        }

        mVideoGroupAdapters.clear();
        mPendingFocus = null;
    }

    @Override
    public boolean isSuggestionsEmpty() {
        // Ignore first row. It's player controls row.
        return mRowsAdapter == null || mRowsAdapter.size() <= SUGGESTIONS_START_INDEX;
    }

    /**
     * Disable scrolling on partially updated rows. This prevent controls from misbehaving.
     */
    private void freeze(boolean freeze) {
        // Disable scrolling on partially updated rows. This prevent controls from misbehaving.
        if (mRowPresenter != null && mRowsSupportFragment != null) {
            ViewHolder vh = mRowsSupportFragment.getRowViewHolder(mRowsSupportFragment.getSelectedPosition());
            // Skip PlaybackRowPresenter.ViewHolder
            if (vh instanceof ListRowPresenter.ViewHolder) {
                mRowPresenter.freeze(vh, freeze);
            }
        }
    }

    /* End PlayerController */

    private LeanbackActivity getLeanbackActivity() {
        return (LeanbackActivity) getActivity();
    }

    /**
     * Simply recreates exoplayer objects (silently) if prev track (current from this perspective) isn't empty<br/>
     * Fixes video artifacts when switching to the next video.<br/>
     * Also could help with memory leaks(??)<br/>
     * Without this also you'll have problems with track quality switching(??).
     */
    @Override
    public void resetPlayerState() {
        mExoPlayerController.resetPlayerState();
        // Hide last frame of the previous video
        showBackgroundColor(R.color.player_background);
        setChatReceiver(null);
        setSeekBarSegments(null);
        setSeekPreviewTitle(null);
    }

    @Override
    public boolean isEmbed() {
        return false;
    }

    @Override
    public boolean isEmbedMuted() {
        return false;
    }

    /**
     * PIP mode fix
     */
    private void showHideWidgets(boolean show) {
        View root = getView();

        if (root != null) {
            View overlay = root.findViewById(R.id.player_overlay_wrapper);

            if (overlay != null) {
                overlay.setVisibility(show ? View.VISIBLE : View.GONE);
            }

            View liveChat = root.findViewById(R.id.live_chat_wrapper);

            if (liveChat != null) {
                liveChat.setVisibility(show ? View.VISIBLE : View.GONE);
            }
        }
    }

    /**
     * UI couldn't be properly displayed in PIP mode<br/>
     * Also UI may auto hide if user holds seek (< or > buttons).
     */
    private boolean forbidShowOverlay(boolean show) {
        boolean showUiInPip = show && isInPIPMode();
        boolean hideUiSeeking = !show && mPlayerGlue != null && mPlayerGlue.isSeeking();
        return showUiInPip || hideUiSeeking;
    }

    private MainUIData getMainUIData() {
        return MainUIData.instance(getContext());
    }

    private PlayerData getPlayerData() {
        return PlayerData.instance(getContext());
    }

    private PlayerTweaksData getPlayerTweaksData() {
        return PlayerTweaksData.instance(getContext());
    }
}
