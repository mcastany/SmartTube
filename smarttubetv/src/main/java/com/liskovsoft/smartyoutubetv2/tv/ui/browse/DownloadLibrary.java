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

final class DownloadLibrary {
    private DownloadLibrary() {}

    static void show(Activity activity, boolean select) {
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
                .setNegativeButton(activity.getString(R.string.tablet_grid), null);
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
            builder.setPositiveButton(activity.getString(R.string.tablet_sort), (dialog, index) -> new AlertDialog.Builder(activity)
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
        if (!cards.isEmpty()) panel.addView(query);
        List<Card> matches = new ArrayList<>(cards);
        android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<>(activity,
                android.R.layout.simple_list_item_1,new ArrayList<>(labels));
        query.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {}
            public void afterTextChanged(android.text.Editable s) {
                String term = s.toString().trim().toLowerCase(java.util.Locale.ROOT);
                matches.clear();
                adapter.clear();
                for (int i=0;i<cards.size();i++) {
                    if ((labels.get(i)+" "+cards.get(i).channel).toLowerCase(java.util.Locale.ROOT).contains(term)) {
                        matches.add(cards.get(i));
                        adapter.add(labels.get(i));
                    }
                }
                heading.setText(matches.isEmpty() ? activity.getString(R.string.pad_filter_none) : storageSummary);
            }
        });
        builder.setCustomTitle(panel).setAdapter(adapter,(d,i) -> matches.get(i).onClick.run()).show();
    }
}
