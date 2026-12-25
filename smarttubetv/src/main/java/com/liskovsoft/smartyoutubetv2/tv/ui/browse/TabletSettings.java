package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.*;
import com.liskovsoft.sharedutils.helpers.AppInfoHelpers;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AppUpdatePresenter;
import com.liskovsoft.smartyoutubetv2.common.misc.AppDataSourceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

final class TabletSettings {
    interface Action { void run(int index); }

    static void show(Activity host, boolean focus, Action select) {
        Dialog dialog = new Dialog(host, android.R.style.Theme_Material_NoActionBar);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        int unit = Math.round(8 * host.getResources().getDisplayMetrics().density);
        LinearLayout page = column(host);
        page.setBackgroundColor(0xff111115);
        page.setPadding(unit*2,unit,unit*2,unit);
        LinearLayout top = new LinearLayout(host);
        top.setGravity(Gravity.CENTER_VERTICAL);
        Button back = new Button(host, null, android.R.attr.borderlessButtonStyle);
        back.setText("←");
        back.setTextSize(22);
        back.setContentDescription(host.getString(android.R.string.cancel));
        back.setOnClickListener(v -> dialog.dismiss());
        top.addView(back, unit*8, unit*7);
        EditText search = new EditText(host);
        search.setSingleLine();
        search.setHint(R.string.pad_search_settings);
        search.setTextColor(Color.WHITE);
        search.setHintTextColor(0xffbababf);
        top.addView(search,new LinearLayout.LayoutParams(0,-2,1));
        page.addView(top);
        ScrollView scroll = new ScrollView(host);
        LinearLayout items = column(host);
        scroll.addView(items);
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        List<SettingsItem> legacy = AppDataSourceManager.instance().getSettingItems(host);
        MainUIData ui = MainUIData.instance(host);
        AppUpdatePresenter updater = AppUpdatePresenter.instance(host);
        SharedPreferences prefs = AppUpdatePresenter.updatePrefs(host);
        Runnable render = () -> {
            items.removeAllViews();
            String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            boolean separate = com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(host).isMultiProfilesEnabled();
            int[] groups = {separate ? R.string.pad_profile : R.string.pad_shared_appearance,
                    R.string.pad_personal,R.string.pad_device,R.string.pad_tools,R.string.pad_updates,R.string.pad_all};
            int[][] sections = {{0,1},{8},{2},{3,4},{5,7,6},{}};
            String[] labels = {host.getString(R.string.tablet_order),
                    host.getString(R.string.color_scheme) + " · " + host.getString(ui.getColorScheme().nameResId),
                    host.getString(R.string.tablet_download_options), host.getString(R.string.tablet_export),
                    host.getString(R.string.tablet_import), host.getString(R.string.check_for_updates) + "\n" + status(host,prefs,updater),
                    host.getString(R.string.tablet_news),host.getString(R.string.tablet_auto) + " · " +
                    host.getString(updater.autoDownloadEnabled() ? R.string.tablet_on : R.string.tablet_off),host.getString(R.string.pad_show_hidden)};
            for (int i=0;i<groups.length;i++) {
                String heading = host.getString(groups[i]);
                boolean all = heading.toLowerCase(Locale.ROOT).contains(query);
                LinearLayout section = column(host);
                for (int index : sections[i]) {
                    if (all || labels[index].toLowerCase(Locale.ROOT).contains(query)) {
                        add(section, labels[index], unit, () -> {
                            if (index == 3 || index == 4) dialog.dismiss();
                            select.run(index);
                        });
                    }
                }
                if (i == 0) {
                    String density = host.getString(R.string.pad_card_size);
                    String[] choices = {host.getString(R.string.pad_compact),host.getString(R.string.pad_default_cards),
                            host.getString(R.string.pad_roomy)};
                    if (all || (density + " " + java.util.Arrays.toString(choices)).toLowerCase(Locale.ROOT).contains(query)) {
                        float scale = ui.getVideoGridScale();
                        int checked = scale < 0.95f ? 0 : scale > 1.05f ? 2 : 1;
                        add(section,density + " · " + choices[checked],unit,() ->
                                new android.app.AlertDialog.Builder(host).setTitle(density)
                                        .setSingleChoiceItems(choices,checked,(d,n) -> {
                                            ui.setVideoGridScale(new float[]{0.82f,1f,1.22f}[n]);
                                            d.dismiss();
                                            dialog.dismiss();
                                            host.recreate();
                                        }).show());
                    }
                }
                if (groups[i] == R.string.pad_all) {
                    if (!query.isEmpty()) {
                        int[] controls = {R.string.tablet_wifi, R.string.tablet_cleanup, R.string.tablet_storage,
                                R.string.pad_limit, R.string.video_speed, R.string.subtitle_category_title};
                        int[] aliases = {R.string.pad_wifi_terms,R.string.pad_cleanup_terms,R.string.pad_storage_terms,
                                R.string.pad_limit_terms,R.string.pad_speed_terms,R.string.pad_sub_terms};
                        for (int j=0; j<controls.length; j++) {
                            int choice = j;
                            String title = host.getString(controls[j]);
                            String terms = title + " " + host.getString(aliases[j]);
                            if (!terms.toLowerCase(Locale.ROOT).contains(query)) continue;
                            String path = host.getString(j < 4 ? R.string.tablet_downloads : R.string.settings_player);
                            add(section, path + "  ›  " + title, unit, () -> {
                                if (choice < 4) TabletOptions.downloadControl(host,choice);
                                else if (choice == 4) com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.PlayerSettingsPresenter.instance(host).showSpeed();
                                else com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.SubtitleSettingsPresenter.instance(host).show();
                            });
                        }
                    }
                    for (SettingsItem entry : legacy) {
                        if (all || (entry.title.toLowerCase(Locale.ROOT).contains(query) && !entry.title.equals(host.getString(R.string.subtitle_category_title))))
                            add(section, entry.title, unit, entry.onClick);
                    }
                }
                if (section.getChildCount() == 0) continue;
                TextView header = new TextView(host);
                header.setText(heading);
                header.setTextColor(0xffff968e);
                header.setTextSize(15);
                header.setPadding(unit*2,unit*3,unit,unit);
                items.addView(header);
                items.addView(section);
            }
            if (items.getChildCount() == 0) {
                TextView empty = new TextView(host);
                empty.setText(R.string.pad_no_match);
                empty.setPadding(unit*2,unit*3,unit,unit);
                items.addView(empty);
            }
        };
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {}
            public void afterTextChanged(Editable s) {render.run(); scroll.scrollTo(0,0);}
        });
        SharedPreferences.OnSharedPreferenceChangeListener listener = (p,k) -> items.post(render);
        prefs.registerOnSharedPreferenceChangeListener(listener);
        dialog.setOnDismissListener(d -> {
            prefs.unregisterOnSharedPreferenceChangeListener(listener);
            items.removeCallbacks(render);
        });
        render.run();
        dialog.setContentView(page);
        dialog.getWindow().setSoftInputMode((focus ? android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                : android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
                | android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if (focus) search.requestFocus();
        dialog.show();
    }

    private static String status(Activity host, SharedPreferences prefs, AppUpdatePresenter updater) {
        String text = host.getString(R.string.pad_installed, AppInfoHelpers.getAppVersionName(host));
        long checked = prefs.getLong("last_check", 0);
        if (checked > 0) text += "\n" + host.getString(R.string.pad_checked, DateFormat.getDateTimeInstance(
                DateFormat.SHORT, DateFormat.SHORT).format(new Date(checked)));
        if (updater.checkingNow()) return text + "\n" + host.getString(R.string.touch_checking);
        if (prefs.getBoolean("check_failed", false)) return text + "\n" + host.getString(R.string.pad_failed);
        if (prefs.getInt(AppUpdatePresenter.UPDATE_READY,-1) == AppInfoHelpers.getAppVersionCode(host))
            text += "\n" + host.getString(R.string.pad_ready, prefs.getString("available_version",""));
        else if (checked > 0) text += "\n" + host.getString(R.string.update_not_found);
        return text;
    }

    private static LinearLayout column(Activity host) {
        LinearLayout view = new LinearLayout(host);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private static void add(LinearLayout parent, String label, int unit, Runnable action) {
        TextView item = new TextView(parent.getContext());
        item.setText(label);
        item.setTextColor(Color.WHITE);
        item.setTextSize(16);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(unit*2,unit,unit*2,unit);
        item.setMinHeight(unit*7);
        item.setFocusable(true);
        item.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33ffffff),
                new android.graphics.drawable.ColorDrawable(0xff222226),null));
        item.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1,-2);
        params.bottomMargin = 2;
        parent.addView(item,params);
    }

    static void preview(Activity host, MainUIData ui) {
        List<MainUIData.ColorScheme> colors = ui.getColorSchemes();
        String[] names = new String[colors.size()];
        for (int i=0;i<names.length;i++) names[i] = host.getString(colors.get(i).nameResId);
        int[] selected = {Math.max(0,colors.indexOf(ui.getColorScheme()))};
        LinearLayout panel = column(host);
        TextView title = new TextView(host);
        title.setTextSize(18);
        title.setGravity(Gravity.CENTER);
        TextView card = new TextView(host);
        card.setText(R.string.tablet_continue);
        card.setGravity(Gravity.CENTER);
        card.setTextColor(Color.WHITE);
        int unit = Math.round(host.getResources().getDisplayMetrics().density * 8);
        panel.setPadding(unit*2,unit,unit*2,unit*2);
        panel.addView(title,-1,unit*5);
        panel.addView(card,-1,unit*6);
        Runnable render = () -> {
            int theme = colors.get(selected[0]).browseThemeResId;
            ContextThemeWrapper context = new ContextThemeWrapper(host, theme > 0 ? theme : R.style.App_Theme_Leanback_Browse);
            TypedArray a = context.obtainStyledAttributes(new int[]{R.attr.shelfBackground,R.attr.brandAccentColor,R.attr.cardDefaultBackground});
            panel.setBackgroundColor(a.getColor(0, Color.BLACK));
            title.setTextColor(a.getColor(1,Color.WHITE));
            title.setText(names[selected[0]]);
            card.setBackgroundColor(a.getColor(2,0xff333333));
            a.recycle();
        };
        render.run();
        new AlertDialog.Builder(host).setCustomTitle(panel)
                .setSingleChoiceItems(names, selected[0], (dialog,i) -> {selected[0]=i;render.run();})
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.pad_save,(dialog,i) -> {
                    ui.setColorScheme(colors.get(selected[0]));
                    host.recreate();
                }).show();
    }
}
