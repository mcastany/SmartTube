package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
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
        return "";
    }

    private String text(int id) { return host.getString(id); }

    private void advanced() {
        AppDialogPresenter presenter = AppDialogPresenter.instance(host);
        for (SettingsItem item : advanced)
            presenter.appendSingleButton(UiOptionItem.from(item.title,o -> item.onClick.run()));
        com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.GeneralSettingsPresenter
                .instance(host).appendKeyRemappingCategory(presenter);
        presenter.showDialog(text(R.string.pad_advanced));
    }

    private void downloads() {
        AppDialogPresenter presenter = AppDialogPresenter.instance(host);
        presenter.appendSingleSwitch(UiOptionItem.from(text(R.string.tablet_wifi),text(R.string.pad_wifi_hint),
                o -> OfflineVideos.setWifiOnly(host,o.isSelected()),OfflineVideos.wifiOnly(host)));
        int days = OfflineVideos.retention(host);
        long limit = OfflineVideos.storageLimit(host);
        presenter.appendSingleButton(download(R.string.tablet_cleanup,days == 0 ? text(R.string.tablet_never) : days + "d",1));
        presenter.appendSingleButton(download(R.string.pad_limit,limit == 0 ? text(R.string.pad_unlimited) : Formatter.formatFileSize(host,limit),3));
        presenter.appendSingleButton(download(R.string.tablet_storage,host.getString(R.string.tablet_space,
                Formatter.formatFileSize(host,OfflineVideos.used(host)),Formatter.formatFileSize(host,host.getFilesDir().getUsableSpace())),2));
        presenter.showDialog(text(R.string.tablet_downloads));
    }

    private OptionItem download(int id,String detail,int index) {
        return UiOptionItem.from(text(id),detail,o -> TabletOptions.downloadControl(host,index,refresh));
    }

    private OptionCategory action(int id,String detail,int index) {
        return OptionCategory.singleButton(UiOptionItem.from(text(id),detail,o -> TabletOptions.select(host,index)));
    }

    private boolean matches(CharSequence title,int id) { return TextUtils.equals(title,text(id)); }

    List<OptionCategory> organize(int icon,List<OptionCategory> source) {
        List<OptionCategory> rows = new ArrayList<>();
        if (icon == R.drawable.settings_player) {
            com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs prefs =
                    com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(host);
            rows.add(OptionCategory.singleSwitch(UiOptionItem.from(text(R.string.pad_auto_shorts),
                    text(R.string.pad_auto_shorts_hint),option -> prefs.autoAdvanceShorts(option.isSelected()),prefs.autoAdvanceShorts())));
        } else if (icon == R.drawable.settings_main_ui) {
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
            rows.add(action(R.string.tablet_export,text(R.string.pad_tablet_transfer),3));
            rows.add(action(R.string.tablet_import,text(R.string.pad_tablet_transfer),4));
        } else if (icon == R.drawable.settings_about) {
            AppUpdatePresenter updater = AppUpdatePresenter.instance(host);
            rows.add(action(R.string.check_for_updates,TabletSettings.status(host,AppUpdatePresenter.updatePrefs(host),updater),5));
            rows.add(OptionCategory.singleSwitch(UiOptionItem.from(text(R.string.tablet_auto),
                    o -> TabletOptions.select(host,7),updater.autoDownloadEnabled())));
            rows.add(action(R.string.tablet_news,null,6));
        } else if (icon == android.R.drawable.ic_lock_lock) {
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
