package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.text.format.DateUtils;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.LocalHistory;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

final class RecentTitles {
    private final Activity host;
    private final String owner;
    private Calendar date;
    private String query = "";

    RecentTitles(Activity host) {
        this.host = host;
        owner = LocalHistory.owner(host);
    }

    private boolean current() {
        return !host.isFinishing() && !host.isDestroyed() && owner.equals(LocalHistory.owner(host));
    }

    void show() {
        if (!current()) return;
        if (com.liskovsoft.smartyoutubetv2.common.app.presenters.PrivateSession.active()) {
            android.widget.Toast.makeText(host,R.string.pad_private_no_history,android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        List<LocalHistory.Entry> entries = LocalHistory.entries(host,date);
        String title = host.getString(R.string.pad_local_history);
        if (date!=null) title += " · "+DateUtils.formatDateTime(host,date.getTimeInMillis(),DateUtils.FORMAT_SHOW_DATE);
        AlertDialog.Builder page = new AlertDialog.Builder(host).setTitle(title)
                .setPositiveButton(android.R.string.ok,null)
                .setNegativeButton(R.string.pad_clear_local,(d,i) -> confirmClear());
        if (LocalHistory.allowed(host)) page.setNeutralButton(date==null ? R.string.pad_pick_day : R.string.pad_all_dates,
                (dialog,index) -> {
                    if (date!=null) { date=null; show(); return; }
                    Calendar now = Calendar.getInstance();
                    DatePickerDialog picker = new DatePickerDialog(host,(v,y,m,day) -> {
                        date=Calendar.getInstance();
                        date.set(y,m,day);
                        show();
                    },now.get(Calendar.YEAR),now.get(Calendar.MONTH),now.get(Calendar.DATE));
                    picker.getDatePicker().setMaxDate(now.getTimeInMillis());
                    picker.setOnCancelListener(d -> show());
                    picker.show();
                });
        if (entries.isEmpty()) page.setMessage(!LocalHistory.allowed(host) ? R.string.pad_history_disabled :
                LocalHistory.enabled(host) ? R.string.pad_history_empty : R.string.pad_history_off);
        else {
            String[] labels = new String[entries.size()];
            for (int i=0;i<entries.size();i++) {
                LocalHistory.Entry entry = entries.get(i);
                labels[i] = entry.title+"\n"+DateUtils.formatDateTime(host,entry.when,
                        DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME);
            }
            android.widget.LinearLayout body = new android.widget.LinearLayout(host);
            body.setOrientation(android.widget.LinearLayout.VERTICAL);
            android.widget.EditText search = new android.widget.EditText(host);
            search.setHint(R.string.touch_history_search);
            search.setSingleLine(true);
            search.setText(query);
            body.addView(search,-1,-2);
            android.widget.ListView list = new android.widget.ListView(host);
            body.addView(list,-1,-2);
            android.widget.TextView empty = new android.widget.TextView(host);
            empty.setText(R.string.pad_no_results);
            empty.setGravity(android.view.Gravity.CENTER);
            body.addView(empty,-1,-2);
            list.setEmptyView(empty);
            java.util.List<LocalHistory.Entry> visible = new java.util.ArrayList<>();
            android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<>(host,android.R.layout.simple_list_item_1);
            list.setAdapter(adapter);
            Runnable filter = () -> {
                query = search.getText().toString();
                String key = query.trim().toLowerCase(java.util.Locale.ROOT);
                visible.clear();
                adapter.setNotifyOnChange(false);
                adapter.clear();
                if (current() && LocalHistory.allowed(host)) for (int i=0;i<entries.size();i++) {
                    if (entries.get(i).title.toLowerCase(java.util.Locale.ROOT).contains(key)) {
                        visible.add(entries.get(i));
                        adapter.add(labels[i]);
                    }
                }
                adapter.notifyDataSetChanged();
            };
            search.addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
                public void onTextChanged(CharSequence s,int start,int before,int count) {}
                public void afterTextChanged(android.text.Editable text) { filter.run(); }
            });
            filter.run();
            AlertDialog dialog = page.setView(body).create();
            list.setOnItemClickListener((parent,v,i,id) -> {
                dialog.dismiss();
                if (current() && LocalHistory.allowed(host)) options(visible.get(i));
            });
            dialog.show();
            return;
        }
        page.show();
    }

    private void confirmClear() {
        if (!current()) return;
        new AlertDialog.Builder(host).setMessage(R.string.pad_clear_local_prompt)
                .setNegativeButton(android.R.string.cancel,(d,i) -> show())
                .setPositiveButton(R.string.pad_clear_local,(d,i) -> {
                    if (current()) LocalHistory.clear(host);
                    show();
                }).show();
    }

    private void options(LocalHistory.Entry entry) {
        if (!current()) return;
        new AlertDialog.Builder(host).setTitle(entry.title)
                .setNegativeButton(android.R.string.cancel,(d,i) -> show())
                .setNeutralButton(R.string.tablet_delete,(d,i) -> {
                    if (current()) LocalHistory.remove(host,entry);
                    show();
                }).setPositiveButton(R.string.tablet_play,(d,i) -> {
                    if (!current() || !LocalHistory.allowed(host)) return;
                    Video video = Video.from(entry.id);
                    video.title = entry.title;
                    if (OfflineVideos.saved(host,entry.id) || OfflineVideos.localOnly(host) || OfflineVideos.disconnected(host))
                        OfflineVideos.playSaved(host,Collections.singletonList(video));
                    else PlaybackPresenter.instance(host).openVideo(video);
                }).show();
    }
}
