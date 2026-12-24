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
        String storage = activity.getString(R.string.tablet_space, Formatter.formatFileSize(activity, size),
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
            else builder.setItems(rows, (d, i) -> cards.get(i).onClick.run());
            if (size > 0) builder.setNeutralButton(activity.getString(R.string.tablet_select), (d, i) -> show(activity, true));
            builder.setPositiveButton(activity.getString(R.string.tablet_sort), (dialog, index) -> new AlertDialog.Builder(activity)
                    .setItems(new String[]{activity.getString(R.string.tablet_newest), activity.getString(R.string.tablet_largest), activity.getString(R.string.tablet_longest)}, (d, order) -> {
                        OfflineVideos.sort(activity, order);
                        show(activity, false);
                    }).show());
        }
        builder.show();
    }
}
