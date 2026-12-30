package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.smartyoutubetv2.common.app.presenters.TabletKeys;
import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.DownloadLibraries;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.DownloadStorage;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineCaptions;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.ChannelDownloads;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.SmartLibrary;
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
        categories.add(new SettingsItem(text(R.string.offline_music),this::music,android.R.drawable.ic_media_play));
        categories.add(new SettingsItem(text(R.string.tablet_downloads),this::downloads,android.R.drawable.stat_sys_download_done));
        if (!advanced.isEmpty()) categories.add(new SettingsItem(text(R.string.pad_advanced),this::advanced,android.R.drawable.ic_menu_manage));
        java.util.Collections.sort(categories,(a,b) -> rank(a.imageResId)-rank(b.imageResId));
    }

    private int rank(int id) {
        int[] order = {R.drawable.settings_app,R.drawable.settings_main_ui,R.drawable.settings_player,
                R.drawable.settings_subtitles,android.R.drawable.stat_sys_download_done,android.R.drawable.ic_media_play,R.drawable.settings_account,
                android.R.drawable.ic_lock_lock,R.drawable.settings_search,R.drawable.settings_language,
                R.drawable.settings_block,R.drawable.settings_dearrow,R.drawable.settings_backup,
                android.R.drawable.ic_menu_manage,R.drawable.settings_about};
        for (int i=0;i<order.length;i++) if (id == order[i]) return i;
        return order.length;
    }

    String hint(int icon) {
        if(icon==android.R.drawable.ic_media_play)return text(R.string.music_settings_hint);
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

    private void music(){
        AppDialogPresenter presenter=AppDialogPresenter.instance(host);
        android.content.SharedPreferences playback=host.getSharedPreferences("tablet_ui",0);
        presenter.appendSingleButton(UiOptionItem.from(text(R.string.music_import),text(R.string.music_import_hint),
                o->com.liskovsoft.smartyoutubetv2.common.app.presenters.LocalAudioImport.choose(host)));
        presenter.appendSingleButton(UiOptionItem.from(text(R.string.music_crossfade),
                o->com.liskovsoft.smartyoutubetv2.common.app.presenters.AudioLibrary.fadeSettings(host)));
        presenter.appendSingleSwitch(UiOptionItem.from(text(R.string.music_gapless),text(R.string.music_gapless_hint),
                o->playback.edit().putBoolean("gapless",o.isSelected()).apply(),playback.getBoolean("gapless",false)));
        presenter.appendSingleSwitch(UiOptionItem.from(text(R.string.music_car_offline),text(R.string.music_car_hint),
                o->playback.edit().putBoolean("carOffline",o.isSelected()).apply(),playback.getBoolean("carOffline",false)));
        presenter.appendSingleButton(UiOptionItem.from(text(R.string.pad_seek_step),playback.getInt("seekSeconds",10)+" s",o->{
            int[] seconds={5,10,15,20,30,60};
            String[] labels=new String[seconds.length];
            int selected=0;
            for(int i=0;i<seconds.length;i++){
                labels[i]=seconds[i]+" s";
                if(seconds[i]==playback.getInt("seekSeconds",10))selected=i;
            }
            new android.app.AlertDialog.Builder(host,R.style.TabletDialog).setTitle(R.string.pad_seek_step)
                    .setSingleChoiceItems(labels,selected,(d,i)->{playback.edit().putInt("seekSeconds",seconds[i]).apply();d.dismiss();refresh.run();}).show();
        }));
        presenter.showDialog(text(R.string.offline_music));
    }

    private void downloads() {
        AppDialogPresenter presenter = AppDialogPresenter.instance(host);
        android.content.SharedPreferences playback = host.getSharedPreferences("tablet_ui",0);
        presenter.appendSingleSwitch(UiOptionItem.from(text(R.string.offline_background),text(R.string.music_background_hint),
                o -> playback.edit().putBoolean("offlineBackground",o.isSelected()).apply(),playback.getBoolean("offlineBackground",true)));
        presenter.appendSingleSwitch(UiOptionItem.from(text(R.string.offline_lock),text(R.string.music_lock_hint),
                o -> playback.edit().putBoolean("offlineLock",o.isSelected()).apply(),playback.getBoolean("offlineLock",true)));
        presenter.appendSingleSwitch(UiOptionItem.from(text(R.string.music_restart),
                o -> playback.edit().putBoolean("restartSongs",o.isSelected()).apply(),playback.getBoolean("restartSongs",false)));
        boolean personal = DownloadLibraries.personal(host);
        presenter.appendSingleSwitch(UiOptionItem.from(text(R.string.pad_personal_downloads),
                text(personal ? R.string.pad_personal_detail : R.string.pad_shared_detail),o -> {
                    OfflineVideos.personalLibrary(host,o.isSelected());
                    refresh.run();
                },personal));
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
        String cc = OfflineCaptions.languages(host);
        presenter.appendSingleButton(UiOptionItem.from(text(R.string.pad_caption_downloads),
                cc.isEmpty() ? text(R.string.pad_auto_cc) : "off".equals(cc) ? text(R.string.tablet_off) :
                cc.replace(",",", ").toUpperCase(java.util.Locale.ROOT),o -> captionOptions(cc)));
        destination(presenter);
        transferOption(presenter,true);
        transferOption(presenter,false);
        presenter.appendSingleButton(UiOptionItem.from(text(R.string.smart_channels),text(R.string.smart_channel_hint),
                o -> SmartLibrary.choose(host,true)));
        presenter.appendSingleButton(UiOptionItem.from(text(R.string.smart_playlists),text(R.string.smart_help),
                o -> SmartLibrary.choose(host,false)));
        presenter.appendSingleButton(UiOptionItem.from(text(R.string.smart_sync),o -> SmartLibrary.check(host)));
        presenter.appendSingleSwitch(UiOptionItem.from(text(R.string.smart_cleanup),text(R.string.smart_cleanup_hint),
                o -> OfflineVideos.makeRoom(host,o.isSelected()),OfflineVideos.makeRoom(host)));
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
                            host.getString(R.string.pad_per_check,ChannelDownloads.limit(host,id)),
                            v -> channelLimit(id,channels.get(id))));
                    pane.showDialog(text(R.string.pad_auto_channels));
                }));
        int days = OfflineVideos.retention(host);
        long limit = OfflineVideos.storageLimit(host);
        presenter.appendSingleButton(download(R.string.tablet_cleanup,days == 0 ? text(R.string.tablet_never) : days + "d",1));
        presenter.appendSingleButton(download(R.string.pad_limit,limit == 0 ? text(R.string.pad_unlimited) : Formatter.formatFileSize(host,limit),3));
        presenter.appendSingleButton(download(R.string.tablet_storage,host.getString(R.string.tablet_space,
                Formatter.formatFileSize(host,OfflineVideos.used(host)),Formatter.formatFileSize(host,DownloadStorage.free(host))),2));
        presenter.appendSingleButton(UiOptionItem.from(text(R.string.pad_channel_usage),
                text(R.string.tablet_downloads),o -> channelUsage()));
        presenter.showDialog(text(R.string.tablet_downloads));
    }

    private void captionOptions(String current) {
        java.util.List<String> codes = new ArrayList<>(java.util.Arrays.asList(java.util.Locale.getISOLanguages()));
        java.util.Set<String> chosen = new java.util.LinkedHashSet<>();
        if (!current.isEmpty() && !"off".equals(current)) chosen.addAll(java.util.Arrays.asList(current.split(",")));
        java.text.Collator collator = java.text.Collator.getInstance();
        codes.sort((a,b) -> collator.compare(new java.util.Locale(a).getDisplayLanguage(),new java.util.Locale(b).getDisplayLanguage()));
        codes.removeAll(chosen);
        codes.addAll(0,chosen);
        android.widget.LinearLayout panel = new android.widget.LinearLayout(host);
        panel.setOrientation(android.widget.LinearLayout.VERTICAL);
        android.widget.EditText query = new android.widget.EditText(host);
        query.setHint(R.string.pad_find_cc);
        query.setSingleLine();
        panel.addView(query,-1,-2);
        android.widget.ListView list = new android.widget.ListView(host);
        list.setChoiceMode(android.widget.ListView.CHOICE_MODE_MULTIPLE);
        panel.addView(list,new android.widget.LinearLayout.LayoutParams(-1,0,1));
        List<String> visible = new ArrayList<>();
        java.util.Map<String,String> labels = new java.util.LinkedHashMap<>();
        labels.put("",text(R.string.pad_auto_cc));
        labels.put("off",text(R.string.tablet_off));
        for (String code : codes) {
            java.util.Locale language = new java.util.Locale(code);
            String display = language.getDisplayLanguage();
            String nativeName = language.getDisplayLanguage(language);
            labels.put(code,display.equalsIgnoreCase(nativeName) ? display : display+" · "+nativeName);
        }
        boolean[] disabled = {"off".equals(current)};
        android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<>(host,
                android.R.layout.simple_list_item_multiple_choice,new ArrayList<>());
        list.setAdapter(adapter);
        Runnable check = () -> {
            list.clearChoices();
            for (int i=0;i<visible.size();i++) {
                String code = visible.get(i);
                list.setItemChecked(i,code.isEmpty() ? chosen.isEmpty() && !disabled[0] :
                        "off".equals(code) ? disabled[0] : chosen.contains(code));
            }
        };
        Runnable filter = () -> {
            String term = query.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
            visible.clear();
            adapter.setNotifyOnChange(false);
            adapter.clear();
            for (String code : labels.keySet()) {
                String label = labels.get(code);
                if (term.equals(code) || label.toLowerCase(java.util.Locale.ROOT).contains(term)) {
                    visible.add(code);
                    adapter.add(label);
                }
            }
            adapter.notifyDataSetChanged();
            check.run();
            list.setSelection(0);
        };
        query.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {}
            public void afterTextChanged(android.text.Editable s) { filter.run(); }
        });
        list.setOnItemClickListener((parent,view,i,id) -> {
            String code = visible.get(i);
            disabled[0] = "off".equals(code);
            if (code.isEmpty() || disabled[0]) chosen.clear();
            else if (!chosen.remove(code)) {
                if (chosen.size()<OfflineCaptions.MAX_TRACKS) chosen.add(code);
                else android.widget.Toast.makeText(host,R.string.pad_cc_limit,android.widget.Toast.LENGTH_SHORT).show();
            }
            check.run();
            list.invalidateViews();
        });
        filter.run();
        new android.app.AlertDialog.Builder(host).setTitle(R.string.pad_cc_limit)
                .setView(panel).setPositiveButton(R.string.pad_save,(dialog,i) -> {
                    OfflineCaptions.languages(host,disabled[0] ? "off" : android.text.TextUtils.join(",",chosen));
                    refresh.run();
                }).setNegativeButton(android.R.string.cancel,null).show();
    }

    private void channelUsage() {
        java.util.Map<String,Long> totals = new java.util.LinkedHashMap<>();
        for (SettingsItem item : OfflineVideos.library(host)) {
            OfflineVideos.Card card = (OfflineVideos.Card)item;
            if (card.bytes <= 0) continue;
            String name = card.channel.isEmpty() ? text(R.string.pad_unknown_author) : card.channel;
            totals.put(name,totals.getOrDefault(name,0L)+card.bytes);
        }
        List<String> names = new ArrayList<>(totals.keySet());
        names.sort((a,b) -> Long.compare(totals.get(b),totals.get(a)));
        List<String> lines = new ArrayList<>();
        for (String name : names) lines.add(name+"   ·   "+Formatter.formatFileSize(host,totals.get(name)));
        android.app.AlertDialog.Builder dialog = new android.app.AlertDialog.Builder(host)
                .setTitle(R.string.pad_channel_usage).setPositiveButton(android.R.string.ok,null);
        if (lines.isEmpty()) dialog.setMessage(R.string.tablet_empty_title);
        else dialog.setItems(lines.toArray(new String[0]),null);
        dialog.show();
    }

    private void channelLimit(String id,String name) {
        String[] labels = new String[10];
        for (int i=0;i<labels.length;i++) labels[i] = host.getString(R.string.pad_per_check,i+1);
        new android.app.AlertDialog.Builder(host).setTitle(name)
                .setSingleChoiceItems(labels,ChannelDownloads.limit(host,id)-1,(dialog,i) -> {
                    ChannelDownloads.limit(host,id,i+1);
                    dialog.dismiss();
                    refresh.run();
                }).setNegativeButton(android.R.string.cancel,null)
                .setNeutralButton(R.string.pad_unfollow_downloads,(dialog,i) ->
                        new android.app.AlertDialog.Builder(host)
                                .setTitle(R.string.pad_unfollow_downloads).setMessage(name)
                                .setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok,(confirm,j) -> {
                                    ChannelDownloads.remove(host,id);
                                    refresh.run();
                                }).show()).show();
    }

    private void destination(AppDialogPresenter presenter) {
        List<java.io.File> roots = DownloadStorage.roots(host);
        int selected = roots.indexOf(DownloadStorage.selected(host));
        String[] labels = new String[roots.size()];
        for (int i=0;i<roots.size();i++) {
            java.io.File root = roots.get(i);
            String name = text(i == 0 ? R.string.pad_internal_volume : R.string.pad_external_volume);
            if (i > 0 && android.os.Build.VERSION.SDK_INT >= 24) {
                android.os.storage.StorageManager storage = host.getSystemService(android.os.storage.StorageManager.class);
                android.os.storage.StorageVolume volume = storage.getStorageVolume(root.getParentFile());
                if (volume != null) name = volume.getDescription(host);
            }
            long free = (root.exists() ? root : root.getParentFile()).getUsableSpace();
            labels[i] = name+" · "+host.getString(R.string.pad_volume_free,Formatter.formatFileSize(host,free));
        }
        String detail = selected < 0 ? text(R.string.pad_missing_volume) : labels[selected];
        presenter.appendSingleButton(UiOptionItem.from(text(R.string.pad_destination),
                detail+"\n"+text(R.string.pad_volume_hint),o ->
                new android.app.AlertDialog.Builder(host).setTitle(R.string.pad_destination)
                        .setSingleChoiceItems(labels,selected,(dialog,index) -> {
                            if (!DownloadStorage.choose(host,roots.get(index)))
                                android.widget.Toast.makeText(host,R.string.pad_missing_volume,android.widget.Toast.LENGTH_LONG).show();
                            dialog.dismiss();
                            refresh.run();
                        }).setNegativeButton(android.R.string.cancel,null).show()));
    }

    private void transferOption(AppDialogPresenter presenter,boolean quality) {
        int title = quality ? R.string.pad_quality_default : R.string.pad_bandwidth;
        int value = quality ? OfflineVideos.preset(host) : OfflineVideos.bandwidth(host);
        int[] values = quality ? OfflineVideos.qualities() : OfflineVideos.speeds();
        String[] labels = new String[values.length];
        for (int i=0;i<values.length;i++) labels[i] = quality ? OfflineVideos.qualityLabel(host,values[i]) :
                values[i] == 0 ? text(R.string.pad_unlimited) : values[i]+" KiB/s";
        int index = Math.max(0,java.util.Arrays.binarySearch(values,value));
        presenter.appendSingleButton(UiOptionItem.from(text(title),labels[index],o ->
                new android.app.AlertDialog.Builder(host).setTitle(title)
                        .setSingleChoiceItems(labels,index,(dialog,i) -> {
                            OfflineVideos.configureTransfer(host,quality ? values[i] : OfflineVideos.preset(host),
                                    quality ? OfflineVideos.bandwidth(host) : values[i]);
                            dialog.dismiss();
                            refresh.run();
                        }).setNegativeButton(android.R.string.cancel,null).show()));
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
        new android.app.AlertDialog.Builder(host)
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

    private OptionItem cardSize(MainUIData ui,String label,float value) {
        return UiOptionItem.from(label,o -> {
            if (!o.isSelected() || Math.abs(ui.getVideoGridScale()-value) < .001f) return;
            ui.setVideoGridScale(value);
            host.getWindow().getDecorView().post(() -> {
                if (!host.isFinishing() && !host.isDestroyed()) {
                    host.getIntent().putExtra(TabletSettingsFragment.REOPEN_APPEARANCE,true);
                    host.recreate();
                }
            });
        },Math.abs(ui.getVideoGridScale()-value) < .001f);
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
            rows.add(OptionCategory.singleSwitch(UiOptionItem.from(text(R.string.pad_preload),
                    text(R.string.pad_preload_hint),o -> touch.edit().putBoolean("shortPrefetch",o.isSelected()).apply(),
                    touch.getBoolean("shortPrefetch",true))));
            rows.add(OptionCategory.singleSwitch(UiOptionItem.from(text(R.string.touch_frames),
                    text(R.string.touch_frame_hint),o -> touch.edit().putBoolean("shortFrames",o.isSelected()).apply(),
                    touch.getBoolean("shortFrames",true))));
            rows.add(OptionCategory.singleSwitch(UiOptionItem.from(text(R.string.pad_short_network),
                    text(R.string.pad_short_saving),o -> touch.edit().putBoolean("shortUnmetered",o.isSelected()).apply(),
                    touch.getBoolean("shortUnmetered",true))));
            com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData tweaks =
                    com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData.instance(host);
            rows.add(OptionCategory.singleSwitch(UiOptionItem.from(text(R.string.pad_normalize),
                    text(R.string.pad_normalize_detail),o -> tweaks.setPlayerAutoVolumeEnabled(o.isSelected()),
                    tweaks.isPlayerAutoVolumeEnabled())));
            if (!com.liskovsoft.smartyoutubetv2.common.app.presenters.PrivateSession.active()) {
                rows.add(OptionCategory.singleButton(UiOptionItem.from(text(R.string.pad_channel_playback),
                        text(R.string.pad_channel_help),
                        o -> new com.liskovsoft.smartyoutubetv2.tv.ui.playback.ChannelPlaybackDialog(host).manage())));
            }
            com.liskovsoft.smartyoutubetv2.tv.ui.playback.TouchControls.settings(host,rows);
        } else if (icon == R.drawable.settings_main_ui) {
            android.content.SharedPreferences touch = host.getSharedPreferences("tablet_ui",0);
            rows.add(OptionCategory.singleSwitch(UiOptionItem.from(text(R.string.pad_vibrate),
                    o -> touch.edit().putBoolean("haptics",o.isSelected()).apply(),touch.getBoolean("haptics",false))));
            rows.add(OptionCategory.singleSwitch(UiOptionItem.from(text(R.string.pad_hide_shorts),
                    text(R.string.pad_hide_short_hint),o -> {
                        touch.edit().putBoolean("hideShorts",o.isSelected()).apply();
                        host.getWindow().getDecorView().post(() -> {
                            if (!host.isFinishing() && !host.isDestroyed()) {
                                host.getIntent().putExtra(TabletSettingsFragment.REOPEN_APPEARANCE,true);
                                host.recreate();
                            }
                        });
                    },touch.getBoolean("hideShorts",false))));
            if (!com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.phone(host))
                rows.add(OptionCategory.singleSwitch(UiOptionItem.from(text(R.string.touch_dock),
                        o -> touch.edit().putBoolean("dockPlayer",o.isSelected()).apply(),touch.getBoolean("dockPlayer",false))));
            rows.add(OptionCategory.singleSwitch(UiOptionItem.from(text(R.string.pad_reduce_motion),
                    o -> touch.edit().putBoolean("reduceMotion",o.isSelected()).apply(),touch.getBoolean("reduceMotion",false))));
            rows.add(OptionCategory.singleSwitch(UiOptionItem.from(text(R.string.pad_dim_seen),
                    o -> touch.edit().putBoolean("dimSeen",o.isSelected()).apply(),touch.getBoolean("dimSeen",false))));
            rows.add(OptionCategory.singleSwitch(UiOptionItem.from(text(R.string.pad_short_titles),
                    o -> touch.edit().putBoolean("compactTitles",o.isSelected()).apply(),touch.getBoolean("compactTitles",false))));
            MainUIData ui = MainUIData.instance(host);
            int mode = com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme.mode(host);
            int[] modes = {R.string.pad_classic_theme,R.string.pad_black_theme,R.string.pad_light_theme,R.string.pad_system_theme};
            List<OptionItem> appearance = new ArrayList<>();
            for (int i=0;i<modes.length;i++) {
                int choice = i;
                appearance.add(UiOptionItem.from(text(modes[i]),o -> {
                    if (!o.isSelected() || choice == mode) return;
                    touch.edit().putInt("appearanceMode",choice).apply();
                    host.getWindow().getDecorView().post(() -> {
                        if (host.isFinishing() || host.isDestroyed()) return;
                        host.getIntent().putExtra(TabletSettingsFragment.REOPEN_APPEARANCE,true);
                        host.recreate();
                    });
                },mode == choice));
            }
            rows.add(OptionCategory.radioList(text(R.string.pad_theme_mode),appearance));
            if (mode == 0) rows.add(action(R.string.color_scheme,text(ui.getColorScheme().nameResId),1));
            rows.add(action(R.string.tablet_order,text(R.string.pad_home_hint),0));
            rows.add(OptionCategory.singleSwitch(UiOptionItem.from(text(R.string.pad_hold_preview),
                    text(R.string.pad_hold_hint),o -> touch.edit().putBoolean("holdPreview",o.isSelected()).apply(),
                    touch.getBoolean("holdPreview",false))));
            int[] labels = {R.string.pad_compact,R.string.pad_default_cards,R.string.pad_roomy,R.string.pad_large_cards};
            float[] values = {.82f,1f,1.22f,1.55f};
            List<OptionItem> sizes = new ArrayList<>();
            for (int i=0;i<values.length;i++) {
                float value = values[i];
                sizes.add(cardSize(ui,text(labels[i]),value));
            }
            for (float value : new float[]{.5f,.6f,.7f,.8f,.9f,1.1f,1.2f,1.25f,1.3f,1.35f,1.4f,1.5f}) {
                sizes.add(cardSize(ui,java.text.NumberFormat.getInstance().format(value)+"×",value));
            }
            rows.add(OptionCategory.radioList(text(R.string.pad_card_size),sizes));
        } else if (icon == R.drawable.settings_backup) {
            rows.add(OptionCategory.singleButton(UiOptionItem.from(text(R.string.pad_daily_backup),
                    TabletBackupWorker.status(host),o -> TabletBackupWorker.configure(host,refresh))));
            rows.add(OptionCategory.singleButton(UiOptionItem.from(text(R.string.pad_sync),
                    TabletOptions.syncStatus(host),o -> TabletOptions.sync(host,refresh))));
            rows.add(action(R.string.tablet_export,text(R.string.pad_tablet_transfer),3));
            rows.add(action(R.string.tablet_import,text(R.string.pad_tablet_transfer),4));
        } else if (icon == R.drawable.settings_about) {
            AppUpdatePresenter updater = AppUpdatePresenter.instance(host);
            String version = AppUpdatePresenter.readyVersion(host);
            if (!version.isEmpty()) {
                long bytes = AppUpdatePresenter.updatePrefs(host).getLong("apk_bytes",0);
                rows.add(OptionCategory.singleButton(UiOptionItem.from(text(R.string.install_update),
                        host.getString(R.string.touch_ready,version) +
                                (bytes > 0 ? " · " + android.text.format.Formatter.formatFileSize(host,bytes) : ""),
                        option -> AppUpdatePresenter.instance(host).installReady(version))));
            }
            rows.add(action(R.string.check_for_updates,TabletSettings.status(host,AppUpdatePresenter.updatePrefs(host),updater),5));
            rows.add(OptionCategory.singleButton(UiOptionItem.from(text(R.string.pad_update_channel),
                    text(updater.previewChannel() ? R.string.pad_preview_channel : R.string.pad_stable_channel), o -> {
                        boolean preview = !updater.previewChannel();
                        new android.app.AlertDialog.Builder(host).setTitle(R.string.pad_update_channel)
                                .setMessage(preview ? R.string.pad_preview_warning : R.string.pad_stable_warning)
                                .setPositiveButton(preview ? R.string.pad_preview_channel : R.string.pad_stable_channel,
                                        (dialog,index) -> { updater.setPreviewChannel(preview); refresh.run(); })
                                .setNegativeButton(android.R.string.cancel,null).show();
                    })));
            boolean enabled = updater.autoDownloadEnabled();
            com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData general =
                    com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData.instance(host);
            boolean dialog = general.isOldUpdateNotificationsEnabled();
            List<OptionItem> modes = new ArrayList<>();
            modes.add(UiOptionItem.from(text(R.string.option_disabled), o -> updater.autoDownload(false), !enabled));
            for (int i=0;i<2;i++) {
                boolean popup = i == 1;
                modes.add(UiOptionItem.from(text(popup ? R.string.pad_update_popup : R.string.pad_update_banner), o -> {
                    general.setOldUpdateNotificationsEnabled(popup);
                    if (!updater.autoDownloadEnabled()) updater.autoDownload(true);
                }, enabled && popup == dialog));
            }
            rows.add(OptionCategory.radioList(text(R.string.tablet_auto),modes));
            rows.add(OptionCategory.singleButton(UiOptionItem.from(text(R.string.pad_keys),"Ctrl + /",
                    o -> TabletKeys.show(host))));
            rows.add(OptionCategory.singleButton(UiOptionItem.from(text(R.string.pad_diagnostics),
                    text(R.string.pad_diagnostics_hint),o -> TabletDiagnostics.preview(host))));
            rows.add(action(R.string.tablet_news,null,6));
            rows.add(OptionCategory.singleButton(UiOptionItem.from(text(R.string.pad_updates_history),
                    o -> TabletOptions.history(host))));
        } else if (icon == android.R.drawable.ic_lock_lock) {
            ViewingLimitDialog limits = new ViewingLimitDialog(host);
            rows.add(OptionCategory.singleButton(UiOptionItem.from(text(R.string.pad_parental_limits),
                    limits.summary(),o -> limits.show(refresh))));
            rows.add(OptionCategory.singleSwitch(UiOptionItem.from(text(R.string.pad_measure),text(R.string.pad_stats_hint),
                    o -> ViewingStats.enabled(host,o.isSelected()),ViewingStats.enabled(host))));
            rows.add(OptionCategory.singleSwitch(UiOptionItem.from(text(R.string.pad_calendar),text(R.string.pad_calendar_hint),
                    o -> ViewingStats.calendarEnabled(host,o.isSelected()),ViewingStats.calendarEnabled(host))));
            rows.add(OptionCategory.singleButton(UiOptionItem.from(text(R.string.pad_stats),
                    host.getString(R.string.pad_stats_values,android.text.format.DateUtils.formatElapsedTime(ViewingStats.total(host)/1000),
                            ViewingStats.completed(host)),o -> new ViewingDashboard(host,refresh).show())));
            rows.add(OptionCategory.singleSwitch(UiOptionItem.from(text(R.string.pad_history_opt),text(R.string.pad_history_desc),
                    o -> com.liskovsoft.smartyoutubetv2.common.app.presenters.LocalHistory.enabled(host,o.isSelected()),
                    com.liskovsoft.smartyoutubetv2.common.app.presenters.LocalHistory.enabled(host))));
            rows.add(OptionCategory.singleButton(UiOptionItem.from(text(R.string.pad_local_history),
                    o -> new RecentTitles(host).show())));
            rows.add(action(R.string.pad_show_hidden,text(R.string.pad_personal),8));
            rows.add(OptionCategory.singleButton(UiOptionItem.from(text(R.string.pad_reset_hidden_home),
                    text(R.string.pad_here_only),o -> {
                        com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter.instance(host).restoreHiddenHome();
                        android.widget.Toast.makeText(host,R.string.pad_restored,android.widget.Toast.LENGTH_SHORT).show();
                    })));
        }
        for (OptionCategory group : source) {
            if (group == null || group.options == null || group.options.isEmpty()) continue;
            if (icon == R.drawable.settings_main_ui && matches(group.title,R.string.color_scheme)) continue;
            if (icon == R.drawable.settings_main_ui && matches(group.title,R.string.video_grid_scale)) continue;
            if (icon == R.drawable.settings_about && (matches(group.options.get(0).getTitle(),R.string.check_for_updates)
                    || matches(group.title,R.string.check_updates_auto))) continue;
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
                    if (!matches(item.getTitle(),R.string.player_loop_shorts) &&
                            !matches(item.getTitle(),R.string.player_auto_volume)) controls.add(item);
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
