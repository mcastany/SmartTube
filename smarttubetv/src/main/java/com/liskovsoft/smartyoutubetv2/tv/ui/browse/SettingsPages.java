package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.ChannelDownloads;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.DownloadWorker;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.ViewingStats;
import android.text.TextUtils;
import android.text.format.Formatter;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AppUpdatePresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.util.ArrayList;
import java.util.List;

final class SettingsPages {
    private final Activity host;
    private final Runnable refresh;
    final List<SettingsItem> categories = new ArrayList<>();
    private final List<SettingsItem> advanced = new ArrayList<>();

    SettingsPages(Activity host,List<SettingsItem> source,Runnable refresh) {
        this.host = host;
        this.refresh = refresh;
        for (SettingsItem item : source) {
            int icon = item.imageResId;
            if (icon == R.drawable.settings_cast || icon == R.drawable.settings_afr) {
                advanced.add(item);
                continue;
            }
            if (icon == R.drawable.settings_app)
                categories.add(new SettingsItem(text(R.string.pad_privacy_label),item.onClick,android.R.drawable.ic_lock_lock));
            int title = icon == R.drawable.settings_main_ui ? R.string.pad_appearance_label :
                    icon == R.drawable.settings_player ? R.string.pad_playback_label : 0;
            categories.add(title == 0 ? item : new SettingsItem(text(title),item.onClick,icon));
        }
        categories.add(new SettingsItem(text(R.string.tablet_downloads),this::downloads,android.R.drawable.stat_sys_download_done));
        if (!advanced.isEmpty()) categories.add(new SettingsItem(text(R.string.pad_advanced),this::advanced,android.R.drawable.ic_menu_manage));
        java.util.Collections.sort(categories,(a,b) -> rank(a.imageResId)-rank(b.imageResId));
    }

    private int rank(int id) {
        int[] order = {R.drawable.settings_app,R.drawable.settings_main_ui,R.drawable.settings_player,
                R.drawable.settings_subtitles,android.R.drawable.stat_sys_download_done,R.drawable.settings_account,
                android.R.drawable.ic_lock_lock,R.drawable.settings_search,R.drawable.settings_language,
                R.drawable.settings_block,R.drawable.settings_dearrow,R.drawable.settings_backup,
                android.R.drawable.ic_menu_manage,R.drawable.settings_about};
        for (int i=0;i<order.length;i++) if (id == order[i]) return i;
        return order.length;
    }

    String hint(int icon) {
        if (icon == R.drawable.settings_app) return text(R.string.pad_general_hint);
        if (icon == R.drawable.settings_main_ui) return text(R.string.pad_appearance_hint);
        if (icon == R.drawable.settings_player) return text(R.string.pad_playback_hint);
        if (icon == android.R.drawable.ic_lock_lock) return text(R.string.pad_privacy_hint);
        if (icon == android.R.drawable.ic_menu_manage) return text(R.string.pad_advanced_hint);
        if (icon == android.R.drawable.stat_sys_download_done) return text(R.string.pad_download_scope);
        if (icon == R.drawable.settings_account) return text(R.string.pad_profile_hint);
        if (icon == R.drawable.settings_subtitles) return text(R.string.pad_sub_hint);
        if (icon == R.drawable.settings_search) return text(R.string.pad_search_hint);
        if (icon == R.drawable.settings_backup) return text(R.string.pad_backup_hint);
        if (icon == R.drawable.settings_language) return text(R.string.pad_language_hint);
        if (icon == R.drawable.settings_block) return text(R.string.pad_block_hint);
        if (icon == R.drawable.settings_dearrow) return text(R.string.pad_dearrow_hint);
        if (icon == R.drawable.settings_about) return text(R.string.pad_about_hint);
        return "";
    }

    private String text(int id) { return host.getString(id); }

    private void advanced() {
        AppDialogPresenter presenter = AppDialogPresenter.instance(host);
        for (SettingsItem item : advanced)
            presenter.appendSingleButton(UiOptionItem.from(item.title,o -> item.onClick.run()));
        com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.GeneralSettingsPresenter
                .instance(host).appendKeyRemappingCategory(presenter);
        com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.AboutSettingsPresenter
                .instance(host).appendInstallBridge(presenter);
        presenter.showDialog(text(R.string.pad_advanced));
    }

    private void downloads() {
        AppDialogPresenter presenter = AppDialogPresenter.instance(host);
        presenter.appendSingleSwitch(UiOptionItem.from(text(R.string.pad_local_only),text(R.string.pad_local_only_detail),
                o -> OfflineVideos.localOnly(host,o.isSelected()),OfflineVideos.localOnly(host)));
        presenter.appendSingleSwitch(UiOptionItem.from(text(R.string.tablet_wifi),text(R.string.pad_wifi_hint),
                o -> OfflineVideos.setWifiOnly(host,o.isSelected()),OfflineVideos.wifiOnly(host)));
        presenter.appendSingleSwitch(UiOptionItem.from(text(R.string.pad_charging),
                o -> DownloadWorker.configure(host,o.isSelected(),DownloadWorker.start(host),DownloadWorker.end(host)),
                DownloadWorker.chargingOnly(host)));
        int start = DownloadWorker.start(host), end = DownloadWorker.end(host);
        presenter.appendSingleButton(UiOptionItem.from(text(R.string.pad_window),
                start == end ? text(R.string.pad_any_time) : String.format(java.util.Locale.ROOT,"%02d:00 – %02d:00",start,end),
                o -> window(start,end)));
        java.util.Map<String,String> channels = ChannelDownloads.channels(host);
        presenter.appendSingleButton(UiOptionItem.from(text(R.string.pad_auto_channels),
                channels.isEmpty() ? text(R.string.pad_auto_hint) : android.text.TextUtils.join(", ",channels.values()),
                o -> {
                    AppDialogPresenter pane = AppDialogPresenter.instance(host);
                    if (channels.isEmpty()) {
                        android.widget.Toast.makeText(host,R.string.pad_auto_hint,android.widget.Toast.LENGTH_LONG).show();
                        return;
                    }
                    for (String id : channels.keySet()) pane.appendSingleButton(UiOptionItem.from(channels.get(id),
                            text(R.string.pad_unfollow_downloads),v -> new android.app.AlertDialog.Builder(host,R.style.TabletDialog)
                            .setTitle(R.string.pad_unfollow_downloads).setMessage(channels.get(id))
                            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok,(dialog,i) -> {
                                ChannelDownloads.remove(host,id);
                                refresh.run();
                            }).show()));
                    pane.showDialog(text(R.string.pad_auto_channels));
                }));
        int days = OfflineVideos.retention(host);
        long limit = OfflineVideos.storageLimit(host);
        presenter.appendSingleButton(download(R.string.tablet_cleanup,days == 0 ? text(R.string.tablet_never) : days + "d",1));
        presenter.appendSingleButton(download(R.string.pad_limit,limit == 0 ? text(R.string.pad_unlimited) : Formatter.formatFileSize(host,limit),3));
        presenter.appendSingleButton(download(R.string.tablet_storage,host.getString(R.string.tablet_space,
                Formatter.formatFileSize(host,OfflineVideos.used(host)),Formatter.formatFileSize(host,host.getFilesDir().getUsableSpace())),2));
        presenter.showDialog(text(R.string.tablet_downloads));
    }

    private void window(int start,int end) {
        android.widget.LinearLayout hours = new android.widget.LinearLayout(host);
        hours.setGravity(android.view.Gravity.CENTER);
        android.widget.NumberPicker[] pickers = new android.widget.NumberPicker[2];
        for (int i=0;i<2;i++) {
            android.widget.NumberPicker picker = pickers[i] = new android.widget.NumberPicker(host);
            picker.setMinValue(0);
            picker.setMaxValue(23);
            picker.setValue(i == 0 ? start : end);
            picker.setFormatter(n -> String.format(java.util.Locale.ROOT,"%02d:00",n));
            hours.addView(picker,new android.widget.LinearLayout.LayoutParams(0,-2,1));
        }
        new android.app.AlertDialog.Builder(host,R.style.TabletDialog)
                .setTitle(R.string.pad_window).setMessage(R.string.pad_window_help).setView(hours)
                .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.pad_save,(d,i) -> {
                    hours.clearFocus();
                    DownloadWorker.configure(host,DownloadWorker.chargingOnly(host),pickers[0].getValue(),pickers[1].getValue());
                    refresh.run();
                }).show();
    }

    private OptionItem download(int id,String detail,int index) {
        return UiOptionItem.from(text(id),detail,o -> TabletOptions.downloadControl(host,index,refresh));
    }

    private OptionCategory action(int id,String detail,int index) {
        return OptionCategory.singleButton(UiOptionItem.from(text(id),detail,o -> TabletOptions.select(host,index)));
    }

    private boolean any(CharSequence title,int... ids) {
        for (int id : ids) if (matches(title,id)) return true;
        return false;
    }

    private int section(CharSequence title) {
        if (any(title,R.string.hide_shorts_everywhere,R.string.hide_shorts,R.string.hide_shorts_from_search,
                R.string.hide_shorts_from_home,R.string.hide_shorts_channel,R.string.hide_shorts_from_history,
                R.string.hide_shorts_from_trending)) return R.string.header_shorts;
        if (any(title,R.string.hide_watched_from_home,R.string.hide_watched_from_notifications,
                R.string.hide_watched_from_subscriptions,R.string.hide_watched_from_watch_later)) return R.string.pad_seen;
        if (any(title,R.string.action_like,R.string.action_dislike,R.string.action_channel,R.string.action_subscribe,
                R.string.open_chat,R.string.share_link,R.string.action_playlist_add,R.string.add_video_to_watch_later,
                R.string.add_remove_from_playback_queue,R.string.action_playback_queue)) return R.string.pad_account_actions;
        if (any(title,R.string.action_sound_off,R.string.video_rotate,R.string.video_flip,R.string.screen_dimming,
                R.string.auto_frame_rate,R.string.action_video_zoom,R.string.action_subtitles)) return R.string.pad_display_sound;
        if (any(title,R.string.action_play_pause,R.string.action_repeat_mode,R.string.seek_interval,R.string.action_video_speed,
                R.string.run_in_background,R.string.action_video_info,R.string.action_debug_info)) return R.string.pad_playback_label;
        return R.string.pad_other;
    }

    List<OptionCategory> sections(OptionCategory group) {
        java.util.Map<Integer,List<OptionItem>> sections = new java.util.LinkedHashMap<>();
        for (OptionItem option : group.options) {
            int id = section(option.getTitle());
            if (!sections.containsKey(id)) sections.put(id,new ArrayList<>());
            sections.get(id).add(option);
        }
        List<OptionCategory> result = new ArrayList<>();
        for (Integer id : sections.keySet())
            result.add(OptionCategory.checkedList(sections.size() == 1 ? null : text(id),sections.get(id)));
        return result;
    }

    private boolean matches(CharSequence title,int id) { return TextUtils.equals(title,text(id)); }

    List<OptionCategory> organize(int icon,List<OptionCategory> source) {
        List<OptionCategory> rows = new ArrayList<>();
        if (icon == R.drawable.settings_player) {
            com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs prefs =
                    com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(host);
            rows.add(OptionCategory.singleSwitch(UiOptionItem.from(text(R.string.pad_auto_shorts),
                    text(R.string.pad_auto_shorts_hint),option -> prefs.autoAdvanceShorts(option.isSelected()),prefs.autoAdvanceShorts())));
            android.content.SharedPreferences touch = host.getSharedPreferences("tablet_ui",0);
            rows.add(OptionCategory.singleSwitch(UiOptionItem.from(text(R.string.pad_autoplay_timer),
                    text(R.string.pad_autoplay_detail),o -> touch.edit().putBoolean("countdown",o.isSelected()).apply(),
                    touch.getBoolean("countdown",true))));
        } else if (icon == R.drawable.settings_main_ui) {
            android.content.SharedPreferences touch = host.getSharedPreferences("tablet_ui",0);
            rows.add(OptionCategory.singleSwitch(UiOptionItem.from(text(R.string.pad_vibrate),
                    o -> touch.edit().putBoolean("haptics",o.isSelected()).apply(),touch.getBoolean("haptics",false))));
            MainUIData ui = MainUIData.instance(host);
            rows.add(action(R.string.color_scheme,text(ui.getColorScheme().nameResId),1));
            rows.add(action(R.string.tablet_order,text(R.string.pad_home_hint),0));
            int[] labels = {R.string.pad_compact,R.string.pad_default_cards,R.string.pad_roomy};
            float[] values = {.82f,1f,1.22f};
            List<OptionItem> sizes = new ArrayList<>();
            for (int i=0;i<3;i++) {
                float value = values[i];
                sizes.add(UiOptionItem.from(text(labels[i]),o -> ui.setVideoGridScale(value),Math.abs(ui.getVideoGridScale()-value) < .001f));
            }
            rows.add(OptionCategory.radioList(text(R.string.pad_card_size),sizes));
        } else if (icon == R.drawable.settings_backup) {
            rows.add(OptionCategory.singleButton(UiOptionItem.from(text(R.string.pad_daily_backup),
                    TabletBackupWorker.status(host),o -> TabletBackupWorker.configure(host,refresh))));
            rows.add(action(R.string.tablet_export,text(R.string.pad_tablet_transfer),3));
            rows.add(action(R.string.tablet_import,text(R.string.pad_tablet_transfer),4));
        } else if (icon == R.drawable.settings_about) {
            AppUpdatePresenter updater = AppUpdatePresenter.instance(host);
            String version = AppUpdatePresenter.readyVersion(host);
            if (!version.isEmpty()) {
                rows.add(OptionCategory.singleButton(UiOptionItem.from(text(R.string.install_update),
                        host.getString(R.string.touch_ready,version),
                        option -> AppUpdatePresenter.instance(host).installReady(version))));
            }
            rows.add(action(R.string.check_for_updates,TabletSettings.status(host,AppUpdatePresenter.updatePrefs(host),updater),5));
            rows.add(OptionCategory.singleSwitch(UiOptionItem.from(text(R.string.tablet_auto),
                    o -> TabletOptions.select(host,7),updater.autoDownloadEnabled())));
            rows.add(action(R.string.tablet_news,null,6));
        } else if (icon == android.R.drawable.ic_lock_lock) {
            rows.add(OptionCategory.singleSwitch(UiOptionItem.from(text(R.string.pad_measure),text(R.string.pad_stats_hint),
                    o -> ViewingStats.enabled(host,o.isSelected()),ViewingStats.enabled(host))));
            rows.add(OptionCategory.singleButton(UiOptionItem.from(text(R.string.pad_stats),
                    host.getString(R.string.pad_stats_values,android.text.format.DateUtils.formatElapsedTime(ViewingStats.total(host)/1000),
                            ViewingStats.completed(host)),o -> new android.app.AlertDialog.Builder(host,R.style.TabletDialog)
                            .setTitle(R.string.pad_stats_reset).setNegativeButton(android.R.string.cancel,null)
                            .setPositiveButton(android.R.string.ok,(d,i) -> { ViewingStats.clear(host); refresh.run(); }).show())));
            rows.add(action(R.string.pad_show_hidden,text(R.string.pad_personal),8));
        }
        for (OptionCategory group : source) {
            if (group == null || group.options == null || group.options.isEmpty()) continue;
            if (icon == R.drawable.settings_main_ui && matches(group.title,R.string.color_scheme)) continue;
            if (icon == R.drawable.settings_main_ui && matches(group.title,R.string.video_grid_scale)) {
                // Preserve fine-grained scales alongside presets in a single choice list.
                for (OptionCategory row : rows) if (matches(row.title,R.string.pad_card_size)) {
                    for (OptionItem option : group.options) if (!"1.0x".contentEquals(option.getTitle())) row.options.add(option);
                }
                continue;
            }
            if (icon == R.drawable.settings_about && matches(group.options.get(0).getTitle(),R.string.check_for_updates)) continue;
            if (icon == R.drawable.settings_about && matches(group.title,R.string.donation)) {
                rows.add(OptionCategory.singleButton(UiOptionItem.from(group.title,o -> {
                    AppDialogPresenter pane = AppDialogPresenter.instance(host);
                    pane.appendCategory(group);
                    pane.showDialog(group.title.toString());
                })));
                continue;
            }
            if (icon == R.drawable.settings_player && group.type == OptionCategory.TYPE_CHECKBOX_LIST) {
                List<OptionItem> controls = new ArrayList<>();
                for (OptionItem item : group.options)
                    if (!matches(item.getTitle(),R.string.player_loop_shorts)) controls.add(item);
                if (!controls.isEmpty()) rows.add(OptionCategory.checkedList(group.title,controls));
                continue;
            }
            if (icon == R.drawable.settings_app || icon == android.R.drawable.ic_lock_lock) {
                if (matches(group.title,R.string.key_remapping)) continue;
                boolean privacy = icon == android.R.drawable.ic_lock_lock;
                if (group.type == OptionCategory.TYPE_CHECKBOX_LIST) {
                    List<OptionItem> items = new ArrayList<>();
                    for (OptionItem option : group.options) {
                        CharSequence title = option.getTitle();
                        boolean lock = matches(title,R.string.protect_settings_with_password) ||
                                matches(title,R.string.enable_master_password) || matches(title,R.string.child_mode);
                        if (privacy == lock) items.add(option);
                    }
                    if (!items.isEmpty()) rows.add(OptionCategory.checkedList(group.title,items));
                    continue;
                }
                if (privacy != matches(group.title,R.string.header_history)) continue;
            }
            rows.add(group);
        }
        return rows;
    }
}
