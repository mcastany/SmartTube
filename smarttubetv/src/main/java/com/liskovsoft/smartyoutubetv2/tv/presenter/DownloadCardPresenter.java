package com.liskovsoft.smartyoutubetv2.tv.presenter;

import com.liskovsoft.smartyoutubetv2.tv.util.TabletUi;
import android.app.AlertDialog;
import android.content.Context;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.BrowseActivity;
import android.util.Pair;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos;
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
        Pair<Integer, Integer> size = cardSize(context);
        view.setMainImageDimensions(size.first, size.second);
        styleTabletCard(view);
        view.setTitleText(card.title);
        view.setContentText((card.dueSoon ? card.cleanupLabel+" · " : "") + (card.size.isEmpty() ? statusLabel(context, card.status) + (card.estimate.isEmpty() ? "" : " · " + card.estimate) : card.size + (card.tracks.isEmpty() ? "" : " · " + card.tracks)) + (card.channel.isEmpty() ? "" : " • " + card.channel));
        view.setBadgeText(card.kept ? "★ " + card.duration : card.duration);
        view.setBadgeColor(0xe6000000);
        view.setProgress(card.status.endsWith("%")
                ? Integer.parseInt(card.status.substring(0, card.status.length() - 1)) : card.watched);
        Glide.with(context).load(card.thumbnail.isFile() ? card.thumbnail : null)
                .apply(ViewUtil.glideOptions()).override(size.first, size.second)
                .placeholder(R.drawable.card_placeholder).error(R.drawable.card_placeholder)
                .diskCacheStrategy(DiskCacheStrategy.NONE).skipMemoryCache(true)
                .into(view.getMainImageView());
        view.setOnLongClickListener(v -> {
            showActions(context, card);
            return true;
        });
    }

    public static void showActions(Context context, Card card) {
            String action = card.active ? context.getString(R.string.tablet_cancel) : context.getString(R.string.tablet_delete);
            String[] options = card.canPrioritize() ? new String[]{context.getString(R.string.tablet_pause), context.getString(R.string.pad_prioritize), action}
                    : card.active ? new String[]{context.getString(R.string.tablet_pause),action}
                    : card.size.isEmpty() ? new String[]{card.paused ? context.getString(R.string.tablet_resume) : context.getString(R.string.tablet_retry), action}
                    : new String[]{context.getString(R.string.tablet_details), context.getString(card.kept ? R.string.pad_unkeep : R.string.pad_keep), context.getString(R.string.tablet_selection), action};
            new AlertDialog.Builder(context).setTitle(card.title).setItems(options, (dialog, index) -> {
                if (index == options.length - 1) {
                    new AlertDialog.Builder(context)
                            .setTitle(card.active ? context.getString(R.string.tablet_cancel_prompt) : context.getString(R.string.tablet_delete_prompt))
                            .setMessage(card.title).setNegativeButton(context.getString(R.string.tablet_keep), null)
                            .setPositiveButton(action, (d, which) -> card.remove(context)).show();
                } else if (card.canPrioritize() && index == 1) {
                    card.prioritize();
                } else if (index == 2 && context instanceof BrowseActivity) {
                    ((BrowseActivity)context).openLibrary("",true,card.key());
                } else if (card.active || card.size.isEmpty()) {
                    card.toggle(context);
                } else if (index == 1) {
                    card.toggleKeep(context);
                } else {
                    new AlertDialog.Builder(context).setTitle(card.title).setMessage(card.details)
                            .setPositiveButton(context.getString(R.string.tablet_close), null).show();
                }
            }).show();
    }

    public static String statusLabel(Context context, String status) {
        return OfflineVideos.statusLabel(context, status);
    }

    @Override public void onUnbindViewHolder(ViewHolder holder) {
        holder.view.setOnLongClickListener(null);
        super.onUnbindViewHolder(holder);
    }
}
