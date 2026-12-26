package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.*;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AppUpdatePresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.*;
import com.liskovsoft.smartyoutubetv2.tv.R;

/** Reset named controls only. Never erase accounts, credentials, history, local media or playlists. */
final class TabletDefaults {
    private TabletDefaults() {}

    static int summary(int icon) {
        if (icon == R.drawable.settings_app) return R.string.pad_reset_general;
        if (icon == R.drawable.settings_main_ui) return R.string.pad_reset_look;
        if (icon == R.drawable.settings_player) return R.string.pad_reset_player;
        if (icon == R.drawable.settings_subtitles) return R.string.pad_reset_cc;
        if (icon == android.R.drawable.stat_sys_download_done) return R.string.pad_reset_download;
        if (icon == R.drawable.settings_account) return R.string.pad_reset_account;
        if (icon == android.R.drawable.ic_lock_lock) return R.string.pad_reset_privacy;
        if (icon == R.drawable.settings_search) return R.string.pad_reset_search;
        if (icon == R.drawable.settings_language) return R.string.pad_reset_locale;
        if (icon == R.drawable.settings_block) return R.string.pad_reset_block;
        if (icon == R.drawable.settings_dearrow) return R.string.pad_reset_dearrow;
        if (icon == android.R.drawable.ic_menu_manage) return R.string.pad_reset_display;
        if (icon == R.drawable.settings_backup) return R.string.pad_reset_backup;
        if (icon == R.drawable.settings_about) return R.string.pad_reset_updates;
        return 0;
    }

    static void apply(Activity host,int icon) {
        PlayerData player = PlayerData.instance(host);
        if (icon == R.drawable.settings_app) {
            GeneralData general = GeneralData.instance(host);
            general.setAppExitShortcut(GeneralData.EXIT_DOUBLE_BACK);
            general.setReturnToLauncherEnabled(false);
            general.setScreensaverTimeoutMs(60000);
            general.setScreensaverDimmingPercents(80);
        } else if (icon == R.drawable.settings_main_ui) {
            MainUIData ui = MainUIData.instance(host);
            ui.setVideoGridScale(1f);
            ui.setColorScheme(ui.getColorSchemes().get(1));
            BrowsePresenter.instance(host).orderHome(java.util.Collections.emptyList());
            host.getSharedPreferences("tablet_ui",0).edit().remove("reduceMotion").remove("appearanceMode").remove("haptics").remove("holdPreview").remove("dimSeen").remove("compactTitles").remove("hideShorts").apply();
        } else if (icon == R.drawable.settings_player) {
            com.liskovsoft.smartyoutubetv2.tv.ui.playback.TouchControls.reset(host);
            TabletLayout.reset(host);
            AppPrefs.instance(host).autoAdvanceShorts(true);
            host.getSharedPreferences("tablet_ui",0).edit().remove("countdown").remove("shortPrefetch").remove("shortUnmetered").apply();
            player.setSpeedPerChannelEnabled(true);
            player.setSpeed(1f);
            player.setZoomPercents(-1);
            player.setAudioDelayMs(0);
            player.setPlayerVolume(1f);
        } else if (icon == R.drawable.settings_subtitles) {
            player.setSubtitlePosition(.1f);
            player.setSubtitleScale(1f);
            player.setSubtitlesPerChannelEnabled(true);
            player.setSubtitleStyle(player.getSubtitleStyles().get(4));
        } else if (icon == android.R.drawable.stat_sys_download_done) {
            OfflineVideos.localOnly(host,false);
            OfflineVideos.setRetention(host,0);
            OfflineVideos.storageLimit(host,0);
            OfflineVideos.configureTransfer(host,720,0);
            com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineCaptions.languages(host,"");
            DownloadWorker.configure(host,false,0,0);
            OfflineVideos.setWifiOnly(host,false);
            OfflineVideos.sort(host,0);
        } else if (icon == R.drawable.settings_account) {
            AccountsData.instance(host).selectAccountOnBoot(false);
        } else if (icon == android.R.drawable.ic_lock_lock) {
            ViewingStats.enabled(host,false);
            ViewingStats.calendarEnabled(host,false);
            com.liskovsoft.smartyoutubetv2.common.app.presenters.LocalHistory.enabled(host,false);
        } else if (icon == R.drawable.settings_search) {
            SearchData search = SearchData.instance(host);
            search.setInstantVoiceSearchEnabled(false);
            search.setKeyboardAutoShowEnabled(false);
            search.setKeyboardFixEnabled(false);
            search.setTypingCorrectionDisabled(false);
            search.setFocusOnResultsEnabled(true);
            search.setSpeechRecognizerType(SearchData.SPEECH_RECOGNIZER_SYSTEM);
            search.setSearchOptions(0);
        } else if (icon == R.drawable.settings_language) {
            com.liskovsoft.sharedutils.locale.LocaleUpdater locale = new com.liskovsoft.sharedutils.locale.LocaleUpdater(host);
            locale.setPreferredLanguage("");
            locale.setPreferredCountry("");
        } else if (icon == R.drawable.settings_block) {
            SponsorBlockData data = SponsorBlockData.instance(host);
            data.setSponsorBlockEnabled(android.os.Build.VERSION.SDK_INT > 19);
            data.setIgnoredDurationMs(5000);
            data.setDontSkipSegmentAgainEnabled(false);
            data.setPaidContentNotificationEnabled(false);
        } else if (icon == R.drawable.settings_dearrow) {
            DeArrowData data = DeArrowData.instance(host);
            data.setDeArrowEnabled(false);
            data.setReplaceTitlesEnabled(false);
            data.setReplaceThumbnailsEnabled(false);
        } else if (icon == android.R.drawable.ic_menu_manage) {
            player.setAfrEnabled(false);
            player.setAfrFpsCorrectionEnabled(true);
            player.setAfrResSwitchEnabled(false);
        } else if (icon == R.drawable.settings_backup) {
            TabletBackupWorker.stop(host);
        } else if (icon == R.drawable.settings_about) {
            AppUpdatePresenter.instance(host).autoDownload(true);
        }
    }
}
