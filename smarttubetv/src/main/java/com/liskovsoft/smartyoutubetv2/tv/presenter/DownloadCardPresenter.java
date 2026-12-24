package com.liskovsoft.smartyoutubetv2.tv.presenter;

import com.liskovsoft.smartyoutubetv2.tv.util.TabletUi;
import android.app.AlertDialog;
import android.content.Context;
import android.util.Pair;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.Card;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.complexcardview.ComplexImageCardView;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

public final class DownloadCardPresenter extends VideoCardPresenter {
    @Override public ViewHolder onCreateViewHolder(android.view.ViewGroup parent) {
        ViewHolder holder = super.onCreateViewHolder(parent);
        Context context = parent.getContext();
        if (TabletUi.enabled(context)) {
            ComplexImageCardView card = (ComplexImageCardView) holder.view;
            card.enableTextAutoScroll(false);
            card.setTitleLinesNum(2);
        }
        return holder;
    }

    @Override public void onBindViewHolder(ViewHolder holder, Object item) {
        Card card = (Card) item;
        ComplexImageCardView view = (ComplexImageCardView) holder.view;
        Context context = view.getContext();
        Pair<Integer, Integer> size = getCardDimensPx(context);
        view.setMainImageDimensions(size.first, size.second);
        styleTabletCard(view);
        view.setTitleText(card.title);
        view.setContentText((card.size.isEmpty() ? statusLabel(context, card.status) : card.size) + (card.channel.isEmpty() ? "" : " • " + card.channel));
        view.setBadgeText(card.duration);
        view.setBadgeColor(0xe6000000);
        view.setProgress(card.status.endsWith("%")
                ? Integer.parseInt(card.status.substring(0, card.status.length() - 1)) : card.watched);
        Glide.with(context).load(card.thumbnail.isFile() ? card.thumbnail : null)
                .apply(ViewUtil.glideOptions()).override(size.first, size.second)
                .placeholder(R.drawable.card_placeholder).error(R.drawable.card_placeholder)
                .diskCacheStrategy(DiskCacheStrategy.NONE).skipMemoryCache(true)
                .into(view.getMainImageView());
        view.setOnLongClickListener(v -> {
            String action = card.active ? context.getString(R.string.tablet_cancel) : context.getString(R.string.tablet_delete);
            String[] options = card.active ? new String[]{context.getString(R.string.tablet_pause), action}
                    : card.size.isEmpty() ? new String[]{card.paused ? context.getString(R.string.tablet_resume) : context.getString(R.string.tablet_retry), action}
                    : new String[]{context.getString(R.string.tablet_details), action};
            new AlertDialog.Builder(context).setTitle(card.title).setItems(options, (dialog, index) -> {
                if (index == options.length - 1) {
                    new AlertDialog.Builder(context)
                            .setTitle(card.active ? context.getString(R.string.tablet_cancel_prompt) : context.getString(R.string.tablet_delete_prompt))
                            .setMessage(card.title).setNegativeButton(context.getString(R.string.tablet_keep), null)
                            .setPositiveButton(action, (d, which) -> card.remove(context)).show();
                } else if (card.active || card.size.isEmpty()) {
                    card.toggle(context);
                } else {
                    new AlertDialog.Builder(context).setTitle(card.title).setMessage(card.details)
                            .setPositiveButton(context.getString(R.string.tablet_close), null).show();
                }
            }).show();
            return true;
        });
    }

    public static String statusLabel(Context context, String status) {
        switch (status) {
            case "Paused": return context.getString(R.string.tablet_paused);
            case "Queued": return context.getString(R.string.tablet_queued);
            case "Waiting for network": return context.getString(R.string.tablet_waiting);
            case "Starting…": return context.getString(R.string.tablet_starting);
            case "Finalizing…": return context.getString(R.string.tablet_ending);
            case "Failed": return context.getString(R.string.tablet_failed);
            case "Unavailable": return context.getString(R.string.tablet_unavailable);
            case "Pausing…": return context.getString(R.string.tablet_pausing);
            case "Cancelling…": return context.getString(R.string.tablet_cancelling);
            default: return status;
        }
    }

    @Override public void onUnbindViewHolder(ViewHolder holder) {
        holder.view.setOnLongClickListener(null);
        super.onUnbindViewHolder(holder);
    }
}
