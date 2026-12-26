package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme;
import android.graphics.Color;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.*;
import androidx.leanback.widget.ObjectAdapter;
import androidx.leanback.widget.Presenter;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.interfaces.VideoGroupPresenter;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.adapter.VideoGroupObjectAdapter;
import com.liskovsoft.smartyoutubetv2.tv.presenter.ShortsCardPresenter;
import com.liskovsoft.smartyoutubetv2.tv.presenter.VideoCardPresenter;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.TabletCardLayout;
import java.util.ArrayList;
import java.util.List;

/** Shares the shelf's data and continuation with Browse. Its horizontal viewport stays mounted. */
final class ShelfGrid extends LinearLayout {
    private final VideoGroupObjectAdapter source;
    private final List<Video> videos = new ArrayList<>();
    private final RecyclerView grid;
    private final GridLayoutManager layout;
    private final VideoCardPresenter presenter;
    private final VideoGroupPresenter browse;
    private int requested = -1;
    private final Button retry;
    private final Runnable sync = this::refresh;
    private final ObjectAdapter.DataObserver observer = new ObjectAdapter.DataObserver() {
        @Override public void onChanged() {
            removeCallbacks(sync);
            post(sync);
        }
    };

    ShelfGrid(BrowseActivity host,String title,VideoGroupObjectAdapter source,VideoGroupPresenter browse,Runnable back) {
        super(host);
        this.source = source;
        this.browse = browse;
        setBackgroundColor(TabletTheme.of(host).background);
        setClickable(true);
        setOrientation(VERTICAL);
        setPadding(dp(12),dp(10),dp(12),0);
        LinearLayout bar = new LinearLayout(host);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        ImageButton up = new ImageButton(host,null,android.R.attr.borderlessButtonStyle);
        up.setImageResource(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        up.setColorFilter(TabletTheme.of(host).text);
        up.setContentDescription(host.getString(R.string.tablet_back));
        up.setOnClickListener(v -> back.run());
        bar.addView(up,dp(52),dp(52));
        TextView heading = new TextView(host);
        heading.setText(title);
        heading.setTextSize(21);
        heading.setTextColor(TabletTheme.of(host).text);
        heading.setMaxLines(2);
        bar.addView(heading);
        addView(bar,-1,-2);

        boolean shorts = source.getPresenter(source.get(0)) instanceof ShortsCardPresenter;
        presenter = shorts ? new ShortsCardPresenter() : new VideoCardPresenter();
        presenter.setOnItemViewLongPressedListener((holder,item) -> browse.onVideoItemLongClicked((Video)item));
        grid = new RecyclerView(host);
        layout = new GridLayoutManager(host,1);
        grid.setLayoutManager(layout);
        grid.setItemAnimator(null);
        grid.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (r-l <= 0 || r-l == or-ol) return;
            TabletCardLayout cards = new TabletCardLayout(host,r-l-dp(12),dp(12),shorts);
            presenter.setGridSize(cards.width,cards.height);
            layout.setSpanCount(cards.columns);
            grid.post(() -> {
                if (!isAttachedToWindow()) return;
                if (grid.getAdapter() == null) grid.setAdapter(new Cards());
                else grid.getAdapter().notifyDataSetChanged();
                grid.requestLayout();
            });
        });
        retry = new Button(host);
        retry.setText(R.string.tablet_retry);
        retry.setVisibility(GONE);
        retry.setOnClickListener(v -> {
            retry.setVisibility(GONE);
            requested = -1;
            requestNext();
        });
        grid.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(RecyclerView view,int dx,int dy) {
                if (layout.findLastVisibleItemPosition() >= videos.size()-layout.getSpanCount()*2) requestNext();
            }
        });
        addView(grid,new LinearLayout.LayoutParams(-1,0,1));
        addView(retry,-1,-2);
    }

    private void requestNext() {
        if (videos.isEmpty() || requested == videos.size() || retry.getVisibility() == VISIBLE) return;
        Video last = videos.get(videos.size()-1);
        if (android.text.TextUtils.isEmpty(last.getNextPageKey())) return;
        int size = requested = videos.size();
        grid.post(() -> {
            if (!isAttachedToWindow() || requested != size) return;
            browse.loadShelfPage(last,() -> {
                if (isAttachedToWindow() && videos.size() == size) retry.setVisibility(VISIBLE);
            });
        });
    }

    private void refresh() {
        videos.clear();
        videos.addAll(source.getAll());
        if (requested != videos.size()) retry.setVisibility(GONE);
        if (grid.getAdapter() != null) grid.getAdapter().notifyDataSetChanged();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        source.registerObserver(observer);
        refresh();
    }

    @Override protected void onDetachedFromWindow() {
        source.unregisterObserver(observer);
        removeCallbacks(sync);
        super.onDetachedFromWindow();
    }

    private int dp(int size) { return Math.round(size*getResources().getDisplayMetrics().density); }

    private static final class Holder extends RecyclerView.ViewHolder {
        final Presenter.ViewHolder card;
        Holder(Presenter.ViewHolder card) {
            super(card.view);
            this.card = card;
        }
    }

    private final class Cards extends RecyclerView.Adapter<Holder> {
        @Override public int getItemCount() { return videos.size(); }
        @Override public Holder onCreateViewHolder(ViewGroup parent,int type) {
            Holder holder = new Holder(presenter.onCreateViewHolder(parent));
            RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(-1,-2);
            int gap = dp(6);
            params.setMargins(gap,gap,gap,gap);
            holder.itemView.setActivated(true);
            holder.itemView.setLayoutParams(params);
            return holder;
        }
        @Override public void onBindViewHolder(Holder holder,int position) {
            Video video = videos.get(position);
            presenter.onBindViewHolder(holder.card,video);
            holder.itemView.setOnClickListener(v -> browse.onVideoItemClicked(video));
        }
        @Override public void onViewRecycled(Holder holder) { presenter.onUnbindViewHolder(holder.card); }
        @Override public void onViewAttachedToWindow(Holder holder) { presenter.onViewAttachedToWindow(holder.card); }
        @Override public void onViewDetachedFromWindow(Holder holder) { presenter.onViewDetachedFromWindow(holder.card); }
    }
}
