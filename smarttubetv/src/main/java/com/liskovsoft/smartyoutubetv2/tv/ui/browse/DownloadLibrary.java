package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.tv.R;
import android.app.AlertDialog;
import android.text.format.Formatter;
import android.widget.ListView;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.Card;
import java.util.ArrayList;
import java.util.List;

public final class DownloadLibrary {
    private DownloadLibrary() {}

    static void show(Activity activity, boolean select) {
        show(activity,select,"");
    }

    public static void show(Activity activity, boolean select, String initial) {
        List<Card> cards = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        long size = 0;
        for (SettingsItem item : OfflineVideos.library(activity)) {
            if (!(item instanceof Card)) continue;
            Card card = (Card) item;
            size += card.bytes;
            if (select && card.bytes == 0) continue;
            cards.add(card);
            labels.add(card.title + "\n" + (card.bytes == 0 ? com.liskovsoft.smartyoutubetv2.tv.presenter.DownloadCardPresenter.statusLabel(activity, card.status) : card.size + "   " + card.duration));
        }
        long used = OfflineVideos.used(activity);
        long limit = OfflineVideos.storageLimit(activity);
        long free = activity.getFilesDir().getUsableSpace();
        String storage = activity.getString(R.string.tablet_space, Formatter.formatFileSize(activity, used),
                Formatter.formatFileSize(activity, activity.getFilesDir().getUsableSpace()));
        AlertDialog.Builder builder = new AlertDialog.Builder(activity)
                .setTitle(select ? activity.getString(R.string.tablet_selection) : storage)
                .setNegativeButton(activity.getString(R.string.tablet_close), null);
        String[] rows = labels.toArray(new String[0]);
        if (select) {
            builder.setMultiChoiceItems(rows, null, null).setPositiveButton(activity.getString(R.string.tablet_delete), (dialog, which) -> {
                ListView list = ((AlertDialog) dialog).getListView();
                List<Card> chosen = new ArrayList<>();
                for (int i = 0; i < cards.size(); i++) if (list.isItemChecked(i)) chosen.add(cards.get(i));
                if (!chosen.isEmpty()) new AlertDialog.Builder(activity)
                        .setTitle(activity.getString(R.string.tablet_delete_many, chosen.size()))
                        .setNegativeButton(activity.getString(R.string.tablet_keep), null)
                        .setPositiveButton(activity.getString(R.string.tablet_delete), (d, index) -> {
                            for (Card card : chosen) card.remove(activity);
                        }).show();
            });
        } else {
            if (cards.isEmpty()) builder.setMessage(activity.getString(R.string.tablet_empty));

            if (size > 0) builder.setNeutralButton(activity.getString(R.string.tablet_select), (d, i) -> show(activity, true));
            if (cards.size() > 1) builder.setPositiveButton(activity.getString(R.string.tablet_sort), (dialog, index) -> new AlertDialog.Builder(activity)
                    .setItems(new String[]{activity.getString(R.string.tablet_newest), activity.getString(R.string.tablet_largest), activity.getString(R.string.tablet_longest)}, (d, order) -> {
                        OfflineVideos.sort(activity, order);
                        show(activity, false);
                    }).show());
        }
        if (select) {
            builder.show();
            return;
        }
        android.widget.LinearLayout panel = new android.widget.LinearLayout(activity);
        panel.setOrientation(android.widget.LinearLayout.VERTICAL);
        int unit = Math.round(8 * activity.getResources().getDisplayMetrics().density);
        panel.setPadding(unit*2,unit,unit*2,unit);
        android.widget.TextView heading = new android.widget.TextView(activity);
        heading.setText(storage + (limit == 0 ? "" : "\n" + activity.getString(R.string.pad_limit)
                + " · " + Formatter.formatFileSize(activity,limit)));
        heading.setTextSize(15);
        panel.addView(heading);
        CharSequence storageSummary = heading.getText();
        android.widget.ProgressBar bar = new android.widget.ProgressBar(activity,null,android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.setProgress((int)Math.min(1000,used*1000d/Math.max(1L,limit > 0 ? limit : used+free)));
        panel.addView(bar,-1,unit*3);
        android.widget.EditText query = new android.widget.EditText(activity);
        query.setHint(R.string.pad_search_library);
        query.setSingleLine();
        final AlertDialog[] dialogRef = new AlertDialog[1];
        android.widget.Spinner status = new android.widget.Spinner(activity);
        if (!cards.isEmpty()) {
            String[] categories = {activity.getString(R.string.pad_any),activity.getString(R.string.pad_transferring),
                    activity.getString(R.string.pad_waiting_jobs),activity.getString(R.string.tablet_paused),
                    activity.getString(R.string.tablet_failed),activity.getString(R.string.pad_complete),
                    activity.getString(R.string.pad_cleanup_ready)};
            status.setAdapter(new android.widget.ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,categories));
            panel.addView(status,-1,unit*6);
            panel.addView(query);
            android.widget.LinearLayout actions = new android.widget.LinearLayout(activity);
            for (int action=0;action<2;action++) {
                boolean pause = action == 0;
                List<Card> targets = new ArrayList<>();
                for (Card card : cards) if (pause ? card.active && !card.paused : card.category() == 4) targets.add(card);
                if (targets.isEmpty()) continue;
                android.widget.Button button = new android.widget.Button(activity);
                button.setText(pause ? R.string.pad_pause_jobs : R.string.pad_retry_jobs);
                button.setAllCaps(false);
                button.setOnClickListener(v -> {
                    for (Card card : cards) if (pause ? card.active && !card.paused : card.category() == 4) card.toggle(activity);
                    dialogRef[0].dismiss();
                });
                actions.addView(button);
            }
            panel.addView(actions);
        }
        List<Card> matches = new ArrayList<>(cards);
        android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<>(activity,
                android.R.layout.simple_list_item_1,new ArrayList<>(labels));
        Runnable applyFilter = () -> {
                String term = query.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
                matches.clear();
                adapter.setNotifyOnChange(false);
                adapter.clear();
                for (int i=0;i<cards.size();i++) {
                    int group = status.getSelectedItemPosition();
                    Card card = cards.get(i);
                    if (group == 6 ? card.kept || card.watched < 95 || card.category() != 5 :
                            group > 0 && card.category() != group) continue;
                    if ((labels.get(i)+" "+cards.get(i).channel).toLowerCase(java.util.Locale.ROOT).contains(term)) {
                        matches.add(cards.get(i));
                        adapter.add(labels.get(i));
                    }
                }
                adapter.notifyDataSetChanged();
                heading.setText(matches.isEmpty() ? activity.getString(R.string.pad_filter_none) : storageSummary);
        };
        query.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {}
            public void afterTextChanged(android.text.Editable s) { applyFilter.run(); }
        });
        status.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(android.widget.AdapterView<?> parent) {}
            public void onItemSelected(android.widget.AdapterView<?> parent,android.view.View v,int index,long id) {
                applyFilter.run();
            }
        });
        if (!initial.isEmpty()) query.setText(initial);
        dialogRef[0] = builder.setCustomTitle(panel).setAdapter(adapter,(d,i) -> {
            if (i < 0 || i >= matches.size()) return;
            Card card = matches.get(i);
            if (card.category() == 5) card.onClick.run();
            else {
                AlertDialog.Builder job = new AlertDialog.Builder(activity).setTitle(card.title)
                        .setMessage(OfflineVideos.statusLabel(activity,card.status))
                        .setNegativeButton(android.R.string.cancel,null)
                        .setPositiveButton(card.active ? R.string.tablet_pause : R.string.tablet_retry,(a,n) -> card.toggle(activity));
                if (card.canPrioritize()) job.setNeutralButton(R.string.pad_prioritize,(a,n) -> card.prioritize());
                job.show();
            }
        }).show();
        if (!cards.isEmpty()) OfflineVideos.observe(panel,() -> {
            if (!panel.isAttachedToWindow()) return;
            List<Card> updated = new ArrayList<>();
            for (SettingsItem item : OfflineVideos.library(activity)) if (item instanceof Card) updated.add((Card)item);
            cards.clear();
            cards.addAll(updated);
            labels.clear();
            for (Card card : cards) labels.add(card.title + "\n" + (card.bytes == 0 ?
                    OfflineVideos.statusLabel(activity,card.status) : card.size + "   " + card.duration));
            applyFilter.run();
        });
    }
}
