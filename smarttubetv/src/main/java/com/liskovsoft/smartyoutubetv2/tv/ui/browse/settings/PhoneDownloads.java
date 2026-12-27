package com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.leanback.widget.ObjectAdapter;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.DownloadStorage;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.Card;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.presenter.DownloadCardPresenter;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlayerPanel;
import java.util.ArrayList;
import java.util.List;

final class PhoneDownloads extends LinearLayout {
    interface Play { void open(Card card); }
    private final Activity host;
    private final ObjectAdapter library;
    private final Play play;
    private final TabletTheme colors;
    private final TextView storage, all, videos;
    private final ProgressBar meter;
    private final List<Card> rows = new ArrayList<>();
    private final RecyclerView list;
    private boolean readyOnly;
    private final Runnable render = this::refresh;
    private final ObjectAdapter.DataObserver observer = new ObjectAdapter.DataObserver() {
        @Override public void onChanged() {
            removeCallbacks(render);
            post(render);
        }
    };

    PhoneDownloads(Activity host, ObjectAdapter library, Play play) {
        super(host);
        this.host = host;
        this.library = library;
        this.play = play;
        colors = TabletTheme.of(host);
        setBackgroundColor(colors.background);
        setPadding(dp(16),dp(78),dp(16),0);
        setOrientation(VERTICAL);
        storage = text(14,false);
        addView(storage,-1,-2);
        meter = new ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal);
        meter.setProgressTintList(android.content.res.ColorStateList.valueOf(colors.accent));
        addView(meter,-1,dp(16));
        LinearLayout filters = new LinearLayout(host);
        addView(filters,-1,dp(54));
        all = chip(filters,R.string.phone_all,() -> { readyOnly=false; refresh(); });
        videos = chip(filters,R.string.phone_saved,() -> { readyOnly=true; refresh(); });
        TextView link = chip(filters,R.string.phone_lists,() -> {
            if (OfflineVideos.localOnly(host)) { PlayerPanel.offlineLists(host,java.util.Collections.emptyList(),null); return; }
            new android.app.AlertDialog.Builder(host).setTitle(R.string.phone_lists)
                    .setItems(new String[]{host.getString(R.string.touch_yt_lists),host.getString(R.string.pad_offline_lists)},
                            (dialog,index) -> {
                                if (index == 0) com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter.instance(host)
                                        .selectSection(com.liskovsoft.mediaserviceinterfaces.data.MediaGroup.TYPE_USER_PLAYLISTS);
                                else PlayerPanel.offlineLists(host,java.util.Collections.emptyList(),null);
                            }).show();
        });
        link.setBackground(null);
        link.setTextColor(colors.accent);
        list = new RecyclerView(host);
        list.setLayoutManager(new LinearLayoutManager(host));
        list.setItemAnimator(null);
        list.setAdapter(new RecyclerView.Adapter<Row>() {
            @Override public int getItemCount() { return rows.size(); }
            @Override public Row onCreateViewHolder(ViewGroup parent,int type) { return new Row(new LinearLayout(host)); }
            @Override public void onBindViewHolder(Row row,int position) { row.bind(rows.get(position)); }
        });
        addView(list,new LayoutParams(-1,0,1));
    }

    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
    private TextView text(int size,boolean bold) {
        TextView view = new TextView(host);
        view.setTextColor(bold ? colors.text : colors.muted);
        view.setTextSize(size);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setMaxLines(bold ? 2 : 1);
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }

    private TextView chip(LinearLayout parent,int id,Runnable action) {
        TextView view = text(14,true);
        view.setText(id);
        view.setGravity(Gravity.CENTER);
        view.setOnClickListener(v -> action.run());
        style(view,false);
        LayoutParams lp = new LayoutParams(0,-1,1);
        lp.setMarginEnd(dp(6));
        parent.addView(view,lp);
        return view;
    }

    private void style(TextView chip,boolean selected) {
        chip.setSelected(selected);
        chip.setTextColor(selected ? colors.background : colors.text);
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(22));
        shape.setColor(selected ? colors.text : colors.surface);
        chip.setBackground(new android.graphics.drawable.InsetDrawable(shape,0,dp(7),0,dp(7)));
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        library.registerObserver(observer);
        observer.onChanged();
    }

    @Override protected void onDetachedFromWindow() {
        library.unregisterObserver(observer);
        removeCallbacks(render);
        super.onDetachedFromWindow();
    }

    private void refresh() {
        rows.clear();
        long bytes=0;
        int ready=0;
        for (int i=0;i<library.size();i++) {
            if (!(library.get(i) instanceof Card)) continue;
            Card card=(Card)library.get(i);
            if (!card.size.isEmpty()) { bytes+=card.bytes; ready++; }
            if (!readyOnly || !card.size.isEmpty()) rows.add(card);
        }
        long free = DownloadStorage.free(host);
        storage.setText(host.getString(R.string.phone_storage, ready, Formatter.formatShortFileSize(host,bytes),
                Formatter.formatShortFileSize(host,free)));
        java.io.File volume = DownloadStorage.selected(host);
        long total = volume == null ? 0 : volume.getTotalSpace();
        meter.setVisibility(total > 0 ? VISIBLE : GONE);
        if (total > 0) meter.setProgress((int)Math.round(100.0 * (total - free) / total));
        meter.setContentDescription(host.getString(R.string.touch_disk,meter.getProgress()));
        style(all,!readyOnly);
        style(videos,readyOnly);
        videos.setEnabled(ready>0);
        if (ready==0 && readyOnly) { readyOnly=false; refresh(); return; }
        list.getAdapter().notifyDataSetChanged();
    }

    private final class Row extends RecyclerView.ViewHolder {
        final ImageView image = new ImageView(host);
        final TextView title = text(16,true), channel=text(13,false), size=text(13,false), duration=text(12,true), menu=text(22,true);
        Row(LinearLayout row) {
            super(row);
            row.setLayoutParams(new RecyclerView.LayoutParams(-1,-2));
            row.setPadding(0,dp(8),0,dp(8));
            row.setGravity(Gravity.CENTER_VERTICAL);
            FrameLayout thumb = new FrameLayout(host);
            GradientDrawable shape = new GradientDrawable();
            shape.setCornerRadius(dp(10));
            shape.setColor(colors.surface);
            thumb.setBackground(shape);
            thumb.setClipToOutline(true);
            thumb.addView(image,-1,-1);
            duration.setTextColor(0xffffffff);
            duration.setBackgroundColor(0xbb000000);
            duration.setPadding(dp(4),0,dp(4),0);
            thumb.addView(duration,new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END));
            int width = Math.min(dp(170),list.getWidth()*43/100);
            row.addView(thumb,width,width*9/16);
            LinearLayout info=new LinearLayout(host);
            info.setOrientation(VERTICAL);
            info.setPadding(dp(12),0,0,0);
            info.addView(title);
            info.addView(channel);
            info.addView(size);
            row.addView(info,new LayoutParams(0,-2,1));
            menu.setText("⋮");
            menu.setGravity(Gravity.CENTER);
            menu.setContentDescription(host.getString(R.string.phone_more));
            row.addView(menu,dp(48),dp(60));
        }
        void bind(Card card) {
            Glide.with(image).load(card.thumbnail).centerCrop().error(R.drawable.card_placeholder).into(image);
            title.setText(card.title);
            duration.setText(card.duration);
            channel.setText(card.channel);
            channel.setVisibility(TextUtils.isEmpty(card.channel) ? GONE : VISIBLE);
            size.setText(card.size.isEmpty() ? OfflineVideos.statusLabel(host,card.status) : (card.kept ? "★  " : "✓  ")+card.size);
            size.setTextColor(card.size.isEmpty() ? colors.accent : colors.muted);
            itemView.setOnClickListener(v -> play.open(card));
            itemView.setOnLongClickListener(v -> { DownloadCardPresenter.showActions(host,card); return true; });
            menu.setOnClickListener(v -> itemView.performLongClick());
        }
    }
}
