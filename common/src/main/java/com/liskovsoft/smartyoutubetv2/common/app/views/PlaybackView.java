package com.liskovsoft.smartyoutubetv2.common.app.views;

import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerManager;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.listener.PlayerEventListener;

public interface PlaybackView extends PlayerManager {
    void showProgressBar(boolean show);
    default boolean showShortEnd() { return false; }
    default boolean showNextCountdown(com.liskovsoft.smartyoutubetv2.common.app.models.data.Video next, Runnable play) { return false; }
}
