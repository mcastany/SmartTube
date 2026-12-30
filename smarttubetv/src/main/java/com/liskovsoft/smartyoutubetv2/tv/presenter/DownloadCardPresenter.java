package com.liskovsoft.smartyoutubetv2.tv.presenter;

import com.liskovsoft.smartyoutubetv2.tv.util.TabletUi;
import android.app.AlertDialog;
import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AudioLibrary;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AudioExport;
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
            android.widget.RelativeLayout image = card.findViewById(R.id.main_image_wrapper);
            int size = Math.round(48 * context.getResources().getDisplayMetrics().density);
            android.widget.ImageButton remove = new android.widget.ImageButton(context);
            remove.setTag("remove_failed");
            remove.setImageResource(android.R.drawable.ic_menu_delete);
            remove.setColorFilter(android.graphics.Color.WHITE);
            android.graphics.drawable.GradientDrawable circle = new android.graphics.drawable.GradientDrawable();
            circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            circle.setColor(0xe6282024);
            remove.setBackground(new android.graphics.drawable.InsetDrawable(circle,size/8));
            remove.setVisibility(android.view.View.GONE);
            image.addView(remove,new android.widget.RelativeLayout.LayoutParams(size,size));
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
        android.view.View remove = view.findViewWithTag("remove_failed");
        if (remove != null) bindRemoval(remove,card);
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

    public static void bindRemoval(android.view.View remove,Card card) {
        remove.setVisibility(card.failed() ? android.view.View.VISIBLE : android.view.View.GONE);
        if (!card.failed()) {
            remove.setOnClickListener(null);
            return;
        }
        remove.setContentDescription(remove.getContext().getString(R.string.pad_remove,card.title));
        remove.setOnClickListener(v -> confirmRemoval(v.getContext(),java.util.Collections.singletonList(card)));
    }

    public static void confirmRemoval(Context context,java.util.List<Card> failed) {
        if (failed.isEmpty()) return;
        new AlertDialog.Builder(context,R.style.TabletDialog)
                .setTitle(context.getString(R.string.touch_remove_failed_prompt,failed.size()))
                .setMessage(failed.size() == 1 ? failed.get(0).title : null)
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.touch_remove_failed,(dialog,which) -> {
                    Context app = context.getApplicationContext();
                    new Thread(() -> {
                        for (Card card : failed) card.removeFailed(app);
                    },"Remove failed downloads").start();
                }).show();
    }

    public static void showActions(Context context, Card card) {
        showActions(context,card,null);
    }

    public static void showActions(Context context, Card card,Runnable select) {
            String action = card.active ? context.getString(R.string.tablet_cancel) : context.getString(R.string.tablet_delete);
            String[] options = card.canPrioritize() ? new String[]{context.getString(R.string.tablet_pause), context.getString(R.string.pad_prioritize), action}
                    : card.active ? new String[]{context.getString(R.string.tablet_pause),action}
                    : card.size.isEmpty() ? new String[]{card.paused ? context.getString(R.string.tablet_resume) : context.getString(R.string.tablet_retry), action}
                    : new String[]{context.getString(R.string.tablet_details), context.getString(card.kept ? R.string.pad_unkeep : R.string.pad_keep), context.getString(R.string.tablet_selection), action};
            java.util.List<String> entries = new java.util.ArrayList<>(java.util.Arrays.asList(options));
            if (card.audioOnly && context instanceof android.app.Activity) {
                entries.add(context.getString(R.string.music_edit));
                entries.add(context.getString(R.string.audio_export));
                entries.add(context.getString(AudioLibrary.favorite(context,card.key()) ? R.string.music_unfavorite : R.string.music_favorite));
            }
            if (!card.audioOnly && !card.active && !card.size.isEmpty() && context instanceof android.app.Activity)
                entries.add(context.getString(R.string.extract_aac));
            new AlertDialog.Builder(context).setTitle(card.title).setItems(entries.toArray(new String[0]), (dialog, index) -> {
                if (index >= options.length) {
                    if (!card.audioOnly) AudioExport.choose((android.app.Activity)context,new java.util.ArrayList<>(java.util.Collections.singletonList(card.key())));
                    else if (index == options.length) AudioLibrary.edit(context,card.key());
                    else if (index == options.length+1) AudioExport.choose((android.app.Activity)context,new java.util.ArrayList<>(java.util.Collections.singletonList(card.key())));
                    else AudioLibrary.toggle(context,card.key());
                    return;
                }
                if (index == options.length - 1) {
                    if (card.category()==5 && context instanceof android.app.Activity) {
                        com.liskovsoft.smartyoutubetv2.tv.ui.browse.DownloadRemoval.confirm((android.app.Activity)context,
                                java.util.Collections.singletonList(card),false,null);
                        return;
                    }
                    if (card.failed()) {
                        confirmRemoval(context,java.util.Collections.singletonList(card));
                        return;
                    }
                    new AlertDialog.Builder(context)
                            .setTitle(card.active ? context.getString(R.string.tablet_cancel_prompt) : context.getString(R.string.tablet_delete_prompt))
                            .setMessage(card.title).setNegativeButton(context.getString(R.string.tablet_keep), null)
                            .setPositiveButton(action, (d, which) -> card.remove(context)).show();
                } else if (card.canPrioritize() && index == 1) {
                    card.prioritize();
                } else if (index==2 && select!=null) {
                    select.run();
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
