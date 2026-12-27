package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.ConnectivityManager;
import android.view.TextureView;
import android.view.ViewGroup;
import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.ExoPlaybackException;
import com.google.android.exoplayer2.ExoPlayerFactory;
import com.google.android.exoplayer2.Player;
import com.google.android.exoplayer2.SimpleExoPlayer;
import com.google.android.exoplayer2.trackselection.DefaultTrackSelector;
import com.google.android.exoplayer2.video.VideoListener;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.ShortsPolicy;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.ExoMediaSourceFactory;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;

/** One silent, paused decoder, released as soon as the first frame reaches the texture. */
final class ShortFrame {
    private final ViewGroup parent;
    private TextureView texture;
    private SimpleExoPlayer decoder;
    private String id, owner;
    private Bitmap frame;
    private int generation;
    private final Runnable timeout = this::stop;

    ShortFrame(ViewGroup parent) { this.parent = parent; }

    private String profile() {
        return AppPrefs.instance(parent.getContext()).tabletAccountKey("shortPrefetch");
    }

    private boolean allowed() {
        Context c = parent.getContext();
        ActivityManager memory = (ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE);
        ConnectivityManager network = (ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE);
        return parent.isAttachedToWindow() && parent.isShown() && memory != null && !memory.isLowRamDevice()
                && network != null && !network.isActiveNetworkMetered() && ShortsPolicy.automatic(c,true)
                && c.getSharedPreferences("tablet_ui",0).getBoolean("shortFrames",true);
    }

    Bitmap get(String target) {
        return frame != null && target.equals(id) && profile().equals(owner) && allowed() ? frame : null;
    }

    void warm(MediaItemFormatInfo info) {
        if (!allowed() || (!info.containsDashFormats() && !info.containsSabrFormats())) return;
        if (info.getVideoId().equals(id) && profile().equals(owner) && (frame != null || decoder != null)) return;
        clear();
        id = info.getVideoId();
        owner = profile();
        int request = generation;
        Context c = parent.getContext();
        try {
            texture = new TextureView(c);
            texture.setAlpha(.001f);
            texture.setImportantForAccessibility(TextureView.IMPORTANT_FOR_ACCESSIBILITY_NO);
            parent.addView(texture,0,new android.widget.FrameLayout.LayoutParams(180,320));
            DefaultTrackSelector tracks = new DefaultTrackSelector();
            decoder = ExoPlayerFactory.newSimpleInstance(c,tracks);
            DefaultTrackSelector.ParametersBuilder params = tracks.buildUponParameters()
                    .setMaxVideoSize(360,640).setForceLowestBitrate(true);
            for (int i=0;i<decoder.getRendererCount();i++)
                params.setRendererDisabled(i,decoder.getRendererType(i)!=C.TRACK_TYPE_VIDEO);
            tracks.setParameters(params);
            decoder.setVolume(0);
            decoder.setPlayWhenReady(false);
            decoder.setVideoTextureView(texture);
            decoder.addVideoListener(new VideoListener() {
                @Override public void onRenderedFirstFrame() {
                    parent.postOnAnimation(() -> {
                        if (request != generation) return;
                        try {
                            if (texture.isAvailable() && allowed() && owner.equals(profile())) frame = texture.getBitmap();
                        } catch (RuntimeException unavailable) {
                            frame = null;
                        } finally { stop(); }
                    });
                }
            });
            decoder.addListener(new Player.EventListener() {
                @Override public void onPlayerError(ExoPlaybackException error) {
                    parent.post(() -> { if (request == generation) stop(); });
                }
            });
            ExoMediaSourceFactory factory = new ExoMediaSourceFactory(c);
            parent.postDelayed(timeout,4000);
            decoder.prepare(info.containsDashFormats() ? factory.fromDashFormatInfo(info) : factory.fromSabrFormatInfo(info));
        } catch (RuntimeException unavailable) { stop(); }
    }

    void stop() {
        generation++;
        parent.removeCallbacks(timeout);
        if (decoder != null) {
            decoder.release();
            decoder = null;
        }
        if (texture != null) {
            parent.removeView(texture);
            texture = null;
        }
    }

    void clear() {
        stop();
        frame = null;
        owner = id = null;
    }
}
