package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.widget.*;
import com.liskovsoft.sharedutils.helpers.AppInfoHelpers;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AppUpdatePresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;

final class TabletSettings {
    static String status(Activity host, SharedPreferences prefs, AppUpdatePresenter updater) {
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
