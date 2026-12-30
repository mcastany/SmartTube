package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.app.*;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.IBinder;
import android.support.v4.media.session.MediaSessionCompat;
import android.text.TextUtils;
import com.google.android.exoplayer2.ext.mediasession.MediaSessionConnector;
import com.google.android.exoplayer2.Player;
import com.google.android.exoplayer2.ControlDispatcher;
import android.support.v4.media.session.PlaybackStateCompat;
import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
import com.liskovsoft.smartyoutubetv2.common.R;

/** Mirrors the active touch player's session. Android Auto owns a separate session. */
@android.annotation.TargetApi(21)
public final class PlaybackNotice extends Service {
    private static final String CHANNEL = "touch_playback";
    private static final int ID = 31724;
    private static MediaSession.Token owner;
    private MediaController controller;
    private String image;
    private Bitmap cover;
    private CustomTarget<Bitmap> request;
    private boolean foreground;
    private final MediaController.Callback callback = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState state) { render(); }
        @Override public void onMetadataChanged(MediaMetadata metadata) { render(); }
        @Override public void onSessionDestroyed() {
            if (controller != null && controller.getSessionToken().equals(owner)) stopSelf();
        }
    };

    public static boolean locked(Context context) {
        android.os.PowerManager power = (android.os.PowerManager)context.getSystemService(POWER_SERVICE);
        KeyguardManager keyguard = (KeyguardManager)context.getSystemService(KEYGUARD_SERVICE);
        return !power.isInteractive() || keyguard.isKeyguardLocked();
    }

    static int step(Context c){return c.getSharedPreferences("tablet_ui",0).getInt("seekSeconds",10);}
    static String jumpTitle(int seconds){return (seconds<0?"−":"+")+Math.abs(seconds)+" s";}
    static int jumpIcon(int seconds){return seconds<0?android.R.drawable.ic_media_rew:android.R.drawable.ic_media_ff;}
    private static MediaSessionConnector.CustomActionProvider jump(Context context,int seconds) {
        String id = "smarttube.jump."+seconds;
        PlaybackStateCompat.CustomAction action = new PlaybackStateCompat.CustomAction.Builder(id,
                jumpTitle(seconds),jumpIcon(seconds)).build();
        return new MediaSessionConnector.CustomActionProvider() {
            @Override public PlaybackStateCompat.CustomAction getCustomAction(Player player) {
                return player.isCurrentWindowSeekable() && player.getDuration() > 0 ? action : null;
            }

            @Override public void onCustomAction(Player player,ControlDispatcher dispatcher,String name,android.os.Bundle extras) {
                if (!id.equals(name) || getCustomAction(player) == null) return;
                long position = Math.max(0,Math.min(player.getDuration(),player.getCurrentPosition()+seconds*1000L));
                dispatcher.dispatchSeekTo(player,player.getCurrentWindowIndex(),position);
            }
        };
    }

    public static void attach(Activity host, MediaSessionCompat session, MediaSessionConnector connector) {
        int seconds=step(host);
        connector.setRewindIncrementMs(seconds*1000);
        connector.setFastForwardIncrementMs(seconds*1000);
        connector.setCustomActionProviders(jump(host,-seconds),jump(host,seconds));
        MediaSession.Token token = (MediaSession.Token)session.getSessionToken().getToken();
        updateReopen(host,session);
        owner = token;
        try {
            host.startService(new Intent(host,PlaybackNotice.class).putExtra("session",token));
        } catch (IllegalStateException unavailable) {
            owner = null;
        }
    }

    static void updateReopen(Activity host, MediaSessionCompat session) {
        Intent reopen = new Intent(host,host.getClass()).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (host instanceof OfflinePlayer) {
            reopen.putExtras(host.getIntent());
        }
        session.setSessionActivity(PendingIntent.getActivity(host,ID,reopen,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
    }

    public static void detach(Context context, MediaSessionCompat session) {
        if (owner != null && owner.equals(session.getSessionToken().getToken())) {
            owner = null;
            context.stopService(new Intent(context,PlaybackNotice.class));
        }
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        MediaSession.Token token = intent == null ? null : intent.getParcelableExtra("session");
        if (token == null || !token.equals(owner)) {
            if (owner == null) stopSelf();
            return START_NOT_STICKY;
        }
        if (controller == null || !token.equals(controller.getSessionToken())) {
            clear();
            controller = new MediaController(this,token);
            controller.registerCallback(callback);
        }
        MediaController.TransportControls controls = controller.getTransportControls();
        String action = intent.getAction();
        if ("play".equals(action)) controls.play();
        else if ("pause".equals(action)) controls.pause();
        else if ("back".equals(action)) controls.rewind();
        else if ("forward".equals(action)) controls.fastForward();
        render();
        return START_NOT_STICKY;
    }

    private PendingIntent command(String action) {
        return PendingIntent.getService(this,ID,new Intent(this,PlaybackNotice.class).setAction(action)
                .putExtra("session",controller.getSessionToken()),PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private void artwork(String uri) {
        if (TextUtils.equals(image,uri)) return;
        image = uri;
        cover = null;
        if (request != null) Glide.with(this).clear(request);
        request = null;
        if (TextUtils.isEmpty(uri)) return;
        request = new CustomTarget<Bitmap>(480,270) {
            @Override public void onResourceReady(Bitmap bitmap,Transition<? super Bitmap> transition) {
                if (request == this) { cover = bitmap; render(); }
            }
            @Override public void onLoadCleared(android.graphics.drawable.Drawable placeholder) { cover = null; }
        };
        Glide.with(this).asBitmap().load(uri).into(request);
    }

    private void render() {
        if (controller == null || !controller.getSessionToken().equals(owner)) return;
        PlaybackState state = controller.getPlaybackState();
        MediaMetadata data = controller.getMetadata();
        int value = state == null ? PlaybackState.STATE_NONE : state.getState();
        boolean playing = value == PlaybackState.STATE_PLAYING || value == PlaybackState.STATE_BUFFERING;
        if (data == null || !playing && value != PlaybackState.STATE_PAUSED) {
            stopForeground(true);
            foreground = false;
            manager().cancel(ID);
            return;
        }
        boolean hidden = PrivateSession.active();
        artwork(hidden ? null : data.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI));
        CharSequence title = hidden ? null : data.getText(MediaMetadata.METADATA_KEY_TITLE);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            manager().createNotificationChannel(new NotificationChannel(CHANNEL,getString(R.string.touch_playback_channel),
                    NotificationManager.IMPORTANCE_LOW));
            b = new Notification.Builder(this,CHANNEL);
        } else b = new Notification.Builder(this);
        b.setSmallIcon(R.drawable.player_play).setContentTitle(TextUtils.isEmpty(title) ? "SmartTube" : title)
                .setContentText(hidden ? null : data.getText(MediaMetadata.METADATA_KEY_ARTIST))
                .setContentIntent(controller.getSessionActivity()).setLargeIcon(cover)
                .setOnlyAlertOnce(true).setShowWhen(false).setOngoing(playing)
                .setVisibility(hidden ? Notification.VISIBILITY_SECRET : Notification.VISIBILITY_PUBLIC)
                .setCategory(Notification.CATEGORY_TRANSPORT)
                .addAction(jumpIcon(-1),jumpTitle(-step(this)),command("back"))
                .addAction(playing ? R.drawable.player_pause : R.drawable.player_play,
                        getString(playing ? R.string.tablet_pause : R.string.tablet_play),command(playing ? "pause" : "play"))
                .addAction(jumpIcon(1),jumpTitle(step(this)),command("forward"))
                .setStyle(new Notification.MediaStyle().setMediaSession(controller.getSessionToken()).setShowActionsInCompactView(0,1,2));
        Notification notice = b.build();
        if (playing && !foreground) {
            try {
                startForeground(ID,notice);
                foreground = true;
            } catch (IllegalStateException unavailable) {
                manager().notify(ID,notice);
            }
        } else {
            if (!playing && foreground) { stopForeground(false); foreground = false; }
            manager().notify(ID,notice);
        }
    }

    private NotificationManager manager() { return (NotificationManager)getSystemService(NOTIFICATION_SERVICE); }

    private void clear() {
        if (controller != null) controller.unregisterCallback(callback);
        controller = null;
        artwork(null);
        stopForeground(true);
        foreground = false;
        manager().cancel(ID);
    }

    @Override public void onDestroy() {
        clear();
        super.onDestroy();
    }
}
