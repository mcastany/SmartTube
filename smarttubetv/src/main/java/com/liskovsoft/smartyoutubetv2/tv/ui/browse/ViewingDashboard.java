package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme;
import android.app.Activity;
import android.app.AlertDialog;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.widget.*;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.ViewingStats;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.util.Calendar;

final class ViewingDashboard {
    private final Activity host;
    private final String owner;
    private final LinearLayout body;
    private final Runnable refresh;

    ViewingDashboard(Activity host,Runnable refresh) {
        this.host = host;
        this.refresh = refresh;
        owner = AppPrefs.instance(host).tabletAccountKey("viewing_stats");
        body = new LinearLayout(host);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20),dp(8),dp(20),dp(12));
    }

    private int dp(int size) { return Math.round(size*host.getResources().getDisplayMetrics().density); }
    private boolean current() { return owner.equals(AppPrefs.instance(host).tabletAccountKey("viewing_stats")); }

    private TextView line(String message,int size) {
        TextView text = new TextView(host);
        text.setText(message);
        text.setTextSize(size);
        text.setTextColor(TabletTheme.of(host).text);
        text.setPadding(0,dp(6),0,dp(6));
        body.addView(text,-1,-2);
        return text;
    }

    private String totals(long time,int completed) {
        return host.getString(R.string.pad_stats_values,DateUtils.formatElapsedTime(time/1000),completed);
    }

    private String date(Calendar day) {
        return DateUtils.formatDateTime(host,day.getTimeInMillis(),DateUtils.FORMAT_SHOW_DATE |
                DateUtils.FORMAT_SHOW_WEEKDAY | DateUtils.FORMAT_ABBREV_ALL);
    }

    private String detail(Calendar day) {
        return date(day)+"  ·  "+totals(ViewingStats.time(host,day),ViewingStats.count(host,day));
    }

    void show() {
        if (!com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData.instance(host).isPasswordAccepted()) return;
        ScrollView scroll = new ScrollView(host);
        scroll.addView(body);
        line(host.getString(R.string.pad_lifetime),15).setTextColor(TabletTheme.of(host).accent);
        line(totals(ViewingStats.total(host),ViewingStats.completed(host)),20);
        if (!ViewingStats.enabled(host) || !ViewingStats.calendarEnabled(host)) {
            line(host.getString(R.string.pad_calendar_help),16);
        } else {
            Calendar day = Calendar.getInstance();
            day.add(Calendar.DATE,-6);
            long[] times = new long[7];
            long week = 0, max = 1;
            int completed = 0;
            for (int i=0;i<7;i++,day.add(Calendar.DATE,1)) {
                times[i] = ViewingStats.time(host,day);
                max = Math.max(max,times[i]);
                week += times[i];
                completed += ViewingStats.count(host,day);
            }
            line(host.getString(R.string.pad_week),15).setTextColor(TabletTheme.of(host).accent);
            line(totals(week,completed),18);
            LinearLayout bars = new LinearLayout(host);
            bars.setGravity(Gravity.BOTTOM);
            body.addView(bars,-1,-2);
            TextView detail = new TextView(host);
            day.add(Calendar.DATE,-7);
            for (int i=0;i<7;i++,day.add(Calendar.DATE,1)) {
                Calendar date = (Calendar)day.clone();
                LinearLayout bar = new LinearLayout(host);
                bar.setOrientation(LinearLayout.VERTICAL);
                bar.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
                bar.setContentDescription(detail(date));
                bar.setFocusable(true);
                bar.setOnClickListener(v -> { if (current()) detail.setText(detail(date)); });
                android.view.View fill = new android.view.View(host);
                fill.setBackgroundColor(times[i]==0 ? 0xff777780 : TabletTheme.of(host).accent);
                bar.addView(fill,dp(22),dp(3)+(int)(dp(68)*((double)times[i]/max)));
                TextView label = new TextView(host);
                label.setText(new java.text.SimpleDateFormat("EEE",java.util.Locale.getDefault()).format(date.getTime()));
                label.setTextColor(TabletTheme.of(host).text);
                label.setGravity(Gravity.CENTER);
                label.setTextSize(13);
                bar.addView(label,-1,-2);
                bars.addView(bar,new LinearLayout.LayoutParams(0,dp(104),1));
            }
            detail.setTextColor(TabletTheme.of(host).text);
            detail.setTextSize(16);
            detail.setPadding(0,dp(12),0,dp(8));
            detail.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
            detail.setText(detail(Calendar.getInstance()));
            body.addView(detail);
            Button choose = new Button(host);
            choose.setAllCaps(false);
            choose.setText(R.string.pad_pick_day);
            choose.setOnClickListener(v -> {
                Calendar today = Calendar.getInstance();
                android.app.DatePickerDialog picker = new android.app.DatePickerDialog(host,(view,y,m,d) -> {
                    Calendar date = Calendar.getInstance();
                    date.set(y,m,d);
                    if (current()) detail.setText(detail(date));
                },today.get(Calendar.YEAR),today.get(Calendar.MONTH),today.get(Calendar.DATE));
                picker.getDatePicker().setMaxDate(System.currentTimeMillis());
                picker.show();
            });
            body.addView(choose,-1,-2);
        }
        AlertDialog dialog = new AlertDialog.Builder(host).setTitle(R.string.pad_stats)
                .setView(scroll).setPositiveButton(android.R.string.ok,null)
                .setNeutralButton(R.string.pad_clear_stats,null).show();
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v ->
                new AlertDialog.Builder(host).setTitle(R.string.pad_stats_reset)
                        .setNegativeButton(android.R.string.cancel,null)
                        .setPositiveButton(R.string.pad_clear_stats,(d,i) -> {
                            if (!current()) return;
                            ViewingStats.clear(host);
                            dialog.dismiss();
                            refresh.run();
                        }).show());
    }
}
