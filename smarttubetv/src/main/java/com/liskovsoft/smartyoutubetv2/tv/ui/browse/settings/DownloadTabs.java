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
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.DownloadStorage;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.Card;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.presenter.DownloadCardPresenter;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlayerPanel;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.DownloadedPlaylist;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.DownloadLibraries;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;

final class DownloadTabs extends LinearLayout {
    interface Play { void open(Card card); }
    private final Activity host;
    private final ObjectAdapter library;
    private final Play play;
    private final TabletTheme colors;
    private final TextView storage, all, videos, playlists, heading;
    private final ImageButton repair;
    private final LinearLayout filters, detail, actions;
    private final Button removeAllFailed;
    private final HorizontalScrollView filterStrip;
    private final View gridDock;
    private final boolean phone;
    private final Map<String,Card> files = new LinkedHashMap<>();
    private final List<String> names = new ArrayList<>();
    private Map<String,List<Video>> groups = java.util.Collections.emptyMap();
    private String selected, data, scope;
    private boolean browsing;
    private int overviewPosition;
    private long revision = -1;
    private final GridLayoutManager layout;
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

    DownloadTabs(Activity host, ObjectAdapter library, Play play, View gridDock, boolean phone) {
        super(host);
        this.host = host;
        this.gridDock = gridDock;
        this.phone = phone;
        this.library = library;
        this.play = play;
        colors = TabletTheme.of(host);
        if (phone) setBackgroundColor(colors.background);
        setPadding(dp(phone ? 16 : 32),dp(78),dp(phone ? 16 : 32),0);
        setOrientation(VERTICAL);
        storage = text(14,false);
        addView(storage,-1,-2);
        meter = new ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal);
        meter.setProgressTintList(android.content.res.ColorStateList.valueOf(colors.accent));
        addView(meter,-1,dp(16));
        storage.setVisibility(phone ? VISIBLE : GONE);
        filters = new LinearLayout(host);
        filters.setGravity(Gravity.CENTER_VERTICAL);
        filterStrip = new HorizontalScrollView(host);
        filterStrip.addView(filters,-2,-1);
        actions = new LinearLayout(host);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.addView(filterStrip,new LayoutParams(0,dp(54),1));
        removeAllFailed = new Button(host,null,android.R.attr.borderlessButtonStyle);
        removeAllFailed.setAllCaps(false);
        removeAllFailed.setTextColor(colors.accent);
        removeAllFailed.setMinHeight(dp(48));
        removeAllFailed.setMaxLines(2);
        removeAllFailed.setVisibility(GONE);
        removeAllFailed.setOnClickListener(v -> {
            List<Card> failed = new ArrayList<>();
            for (Card card : rows) if (card.failed()) failed.add(card);
            DownloadCardPresenter.confirmRemoval(host,failed);
        });
        actions.addView(removeAllFailed,-2,dp(54));
        actions.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (r <= l) return;
            boolean stack = phone && r-l < dp(480);
            int orientation = stack ? VERTICAL : HORIZONTAL;
            if (actions.getOrientation() == orientation) return;
            actions.setOrientation(orientation);
            filterStrip.setLayoutParams(new LayoutParams(stack ? -1 : 0,dp(54),stack ? 0 : 1));
            removeAllFailed.setLayoutParams(new LayoutParams(stack ? -1 : -2,dp(54)));
        });
        addView(actions,-1,-2);
        all = chip(filters,phone ? R.string.phone_all : R.string.touch_download_videos,() -> switchTab(false,false));
        videos = chip(filters,R.string.phone_saved,() -> switchTab(false,true));
        videos.setVisibility(phone ? VISIBLE : GONE);
        playlists = chip(filters,R.string.touch_lists_tab,() -> switchTab(true,false));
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
        link.setPadding(0,0,0,0);
        link.setText("⋮");
        link.setTextSize(22);
        link.setContentDescription(host.getString(R.string.phone_lists));
        link.setLayoutParams(new LayoutParams(dp(48),dp(48)));
        link.setBackground(null);
        link.setTextColor(colors.accent);
        detail = new LinearLayout(host);
        detail.setGravity(Gravity.CENTER_VERTICAL);
        addView(detail,-1,-2);
        ImageButton back = new ImageButton(host,null,android.R.attr.borderlessButtonStyle);
        back.setImageResource(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        back.setColorFilter(colors.text);
        back.setContentDescription(host.getString(R.string.tablet_back));
        back.setOnClickListener(v -> backToLists());
        detail.addView(back,dp(48),dp(48));
        heading = text(17,true);
        detail.addView(heading,new LayoutParams(0,-2,1));
        Button start = new Button(host,null,android.R.attr.borderlessButtonStyle);
        start.setTextColor(colors.accent);
        start.setAllCaps(false);
        start.setText(R.string.pad_all_videos);
        start.setOnClickListener(v -> playFrom(0));
        start.setMaxWidth(dp(145));
        detail.addView(start);
        repair = new ImageButton(host,null,android.R.attr.borderlessButtonStyle);
        repair.setImageResource(R.drawable.tablet_download);
        repair.setColorFilter(colors.accent);
        repair.setOnClickListener(v -> {
            if (currentList()) OfflineVideos.repair(host,missingTracks());
        });
        detail.addView(repair,dp(48),dp(48));
        list = new RecyclerView(host);
        layout = new GridLayoutManager(host,1);
        list.setLayoutManager(layout);
        list.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (r-l != or-ol) list.post(this::updateColumns);
        });
        list.setItemAnimator(null);
        list.setAdapter(new RecyclerView.Adapter<Row>() {
            @Override public int getItemCount() {
                if (!browsing) return rows.size();
                return selected == null ? names.size() : groups.get(selected).size();
            }
            @Override public Row onCreateViewHolder(ViewGroup parent,int type) { return new Row(new LinearLayout(host)); }
            @Override public void onBindViewHolder(Row row,int position) {
                if (!browsing) row.bind(rows.get(position));
                else if (selected == null) row.playlist(names.get(position));
                else row.track(groups.get(selected).get(position),position);
            }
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
        view.setSingleLine();
        view.setPaddingRelative(dp(16),0,dp(16),0);
        view.setMinWidth(dp(64));
        LayoutParams lp = new LayoutParams(-2,-1);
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

    private void switchTab(boolean showLists,boolean completed) {
        browsing = showLists;
        readyOnly = completed;
        selected = null;
        refresh();
        list.scrollToPosition(0);
    }

    boolean canBack() { return browsing && selected != null && isShown(); }

    void backToLists() {
        selected = null;
        refresh();
        list.scrollToPosition(Math.max(0,overviewPosition));
    }

    private List<Video> missingTracks() {
        Map<String,Video> missing = new LinkedHashMap<>();
        if (groups.containsKey(selected)) for (Video video : groups.get(selected))
            if (!files.containsKey(video.videoId)) missing.put(video.videoId,video);
        return new ArrayList<>(missing.values());
    }

    private boolean currentList() {
        if (groups.containsKey(selected) && TextUtils.equals(scope,DownloadLibraries.current(host))
                && TextUtils.equals(data,DownloadedPlaylist.data(host))) return true;
        refresh();
        Toast.makeText(host,R.string.touch_library_changed,Toast.LENGTH_SHORT).show();
        return false;
    }

    private void playFrom(int index) {
        if (!currentList()) return;
        List<Video> tracks = groups.get(selected);
        if (index >= tracks.size()) return;
        OfflineVideos.playSaved(host,tracks.subList(index,tracks.size()));
    }

    private void updateColumns() {
        int count = phone || selected != null ? 1 : Math.max(1,list.getWidth()/dp(380));
        if (layout.getSpanCount() != count) layout.setSpanCount(count);
    }

    void checkLists() {
        if (revision != DownloadedPlaylist.revision()) refresh();
    }

    void invalidateLists() { revision = -1; }

    private void refresh() {
        if (!isAttachedToWindow()) return;
        rows.clear();
        Map<String,Card> available = new LinkedHashMap<>();
        long bytes=0;
        int ready=0, failed=0;
        for (int i=0;i<library.size();i++) {
            if (!(library.get(i) instanceof Card)) continue;
            Card card=(Card)library.get(i);
            if (card.failed()) failed++;
            if (!card.size.isEmpty()) {
                bytes+=card.bytes;
                ready++;
                available.put(card.key().replaceFirst("[.]mp4$",""),card);
            }
            if (!readyOnly || !card.size.isEmpty()) rows.add(card);
        }
        String current = DownloadLibraries.current(host);
        long version = DownloadedPlaylist.revision();
        String raw = version != revision || !TextUtils.equals(scope,current) ? DownloadedPlaylist.data(host) : data;
        revision = version;
        if (!TextUtils.equals(scope,current)) selected = null;
        if (!TextUtils.equals(data,raw) || !files.keySet().equals(available.keySet()) || !TextUtils.equals(scope,current)) {
            data = raw;
            scope = current;
            groups = DownloadedPlaylist.available(data,available.keySet());
            names.clear();
            names.addAll(groups.keySet());
        }
        files.clear();
        files.putAll(available);
        if (groups.isEmpty()) browsing = false;
        if (!groups.containsKey(selected)) selected = null;
        playlists.setVisibility(groups.isEmpty() ? GONE : VISIBLE);
        boolean showRemoval = failed > 0 && !readyOnly && !browsing;
        removeAllFailed.setVisibility(showRemoval ? VISIBLE : GONE);
        if (showRemoval) removeAllFailed.setText(host.getString(R.string.touch_remove_all_failed,failed));
        filterStrip.setVisibility(phone || !groups.isEmpty() ? VISIBLE : GONE);
        actions.setVisibility(phone || !groups.isEmpty() || showRemoval ? VISIBLE : GONE);
        detail.setVisibility(selected != null ? VISIBLE : GONE);
        heading.setText(selected);
        int missing = missingTracks().size();
        repair.setVisibility(missing > 0 ? VISIBLE : GONE);
        repair.setContentDescription(host.getString(R.string.touch_repair_list,missing));
        list.setVisibility(phone || browsing ? VISIBLE : GONE);
        if (!phone) {
            gridDock.setVisibility(browsing ? INVISIBLE : VISIBLE);
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams)gridDock.getLayoutParams();
            int offset = actions.getVisibility() == GONE ? 0 : dp(54);
            if (lp.topMargin != offset) { lp.topMargin = offset; gridDock.setLayoutParams(lp); }
        }
        long free = DownloadStorage.free(host);
        storage.setText(host.getString(R.string.phone_storage, ready, Formatter.formatShortFileSize(host,bytes),
                Formatter.formatShortFileSize(host,free)));
        java.io.File volume = DownloadStorage.selected(host);
        long total = volume == null ? 0 : volume.getTotalSpace();
        meter.setVisibility(phone && total > 0 ? VISIBLE : GONE);
        if (total > 0) meter.setProgress((int)Math.round(100.0 * (total - free) / total));
        meter.setContentDescription(host.getString(R.string.touch_disk,meter.getProgress()));
        style(all,!browsing && !readyOnly);
        style(videos,!browsing && readyOnly);
        style(playlists,browsing);
        videos.setEnabled(ready>0);
        if (ready==0 && readyOnly) { readyOnly=false; refresh(); return; }
        updateColumns();
        list.getAdapter().notifyDataSetChanged();
    }

    private final class Row extends RecyclerView.ViewHolder {
        final ImageView image = new ImageView(host);
        final ImageButton remove = new ImageButton(host,null,android.R.attr.borderlessButtonStyle);
        final TextView title = text(16,true), channel=text(13,false), size=text(13,false), duration=text(12,true), menu=text(22,true);
        Row(LinearLayout row) {
            super(row);
            com.liskovsoft.smartyoutubetv2.tv.util.TapGuard.install(row);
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
            int width = phone ? Math.min(dp(170),list.getWidth()*43/100) : dp(150);
            row.addView(thumb,width,width*9/16);
            LinearLayout info=new LinearLayout(host);
            info.setOrientation(VERTICAL);
            info.setPadding(dp(12),0,0,0);
            info.addView(title);
            info.addView(channel);
            info.addView(size);
            row.addView(info,new LayoutParams(0,-2,1));
            remove.setImageResource(android.R.drawable.ic_menu_delete);
            remove.setColorFilter(colors.accent);
            row.addView(remove,dp(48),dp(48));
            menu.setText("⋮");
            menu.setGravity(Gravity.CENTER);
            menu.setContentDescription(host.getString(R.string.phone_more));
            row.addView(menu,dp(48),dp(60));
        }
        void playlist(String name) {
            remove.setVisibility(GONE);
            List<Video> tracks = groups.get(name);
            int count = 0;
            Card cover = null;
            for (Video track : tracks) {
                Card file = files.get(track.videoId);
                if (file != null) {
                    count++;
                    if (cover == null) cover = file;
                }
            }
            Glide.with(image).load(cover == null ? null : cover.thumbnail).centerCrop().error(R.drawable.card_placeholder).into(image);
            title.setText(name);
            channel.setVisibility(GONE);
            duration.setText("☰  "+tracks.size());
            size.setText(host.getString(R.string.pad_available_offline,count,tracks.size()));
            size.setTextColor(colors.muted);
            menu.setVisibility(GONE);
            itemView.setAlpha(1f);
            itemView.setOnLongClickListener(null);
            itemView.setOnClickListener(v -> {
                overviewPosition = layout.findFirstVisibleItemPosition();
                selected = name;
                refresh();
                list.scrollToPosition(0);
            });
        }

        void track(Video video,int index) {
            remove.setVisibility(GONE);
            Card file = files.get(video.videoId);
            if (file != null) {
                bind(file);
                itemView.setOnClickListener(v -> playFrom(index));
            } else {
                Glide.with(image).clear(image);
                image.setImageResource(R.drawable.card_placeholder);
                duration.setText("");
                channel.setVisibility(GONE);
                size.setText(host.getString(R.string.touch_not_downloaded)+" · "+host.getString(R.string.tablet_download_one));
                size.setTextColor(colors.accent);
                menu.setVisibility(GONE);
                itemView.setAlpha(1f);
                itemView.setOnClickListener(v -> {
                    if (currentList()) OfflineVideos.repair(host,java.util.Collections.singletonList(video));
                });
                itemView.setOnLongClickListener(null);
            }
            String label = video.getTitle();
            title.setText((index+1)+". "+(!TextUtils.isEmpty(label) ? label : file != null ? file.title : video.videoId));
        }

        void bind(Card card) {
            DownloadCardPresenter.bindRemoval(remove,card);
            itemView.setAlpha(1f);
            menu.setVisibility(VISIBLE);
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
