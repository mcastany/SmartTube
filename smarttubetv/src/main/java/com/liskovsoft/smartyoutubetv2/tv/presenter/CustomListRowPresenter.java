package com.liskovsoft.smartyoutubetv2.tv.presenter;

import androidx.leanback.widget.ListRowPresenter;
import androidx.leanback.widget.HorizontalGridView;
import androidx.leanback.widget.ListRow;
import androidx.leanback.widget.ObjectAdapter;
import androidx.leanback.widget.Presenter;
import androidx.leanback.widget.RowPresenter;
import com.liskovsoft.smartyoutubetv2.tv.adapter.VideoGroupObjectAdapter;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.TabletCardLayout;
import com.liskovsoft.smartyoutubetv2.tv.util.TabletUi;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

public class CustomListRowPresenter extends ListRowPresenter {
    @Override protected void initializeRowViewHolder(RowPresenter.ViewHolder holder) {
        super.initializeRowViewHolder(holder);
        if (!TabletUi.enabled(holder.view.getContext())) return;
        HorizontalGridView grid = ((ViewHolder) holder).getGridView();
        Runnable fit = new Runnable() {
            private int previousWidth;
            private ObjectAdapter previousAdapter;

            @Override public void run() {
                if (!grid.isAttachedToWindow() || !(holder.getRow() instanceof ListRow)) return;
                ObjectAdapter adapter = ((ListRow) holder.getRow()).getAdapter();
                if (!(adapter instanceof VideoGroupObjectAdapter) || adapter.size() == 0) return;
                Presenter presenter = adapter.getPresenter(adapter.get(0));
                if (presenter.getClass() != VideoCardPresenter.class && !(presenter instanceof ShortsCardPresenter)) return;
                int available = grid.getWidth() - grid.getPaddingLeft() - grid.getPaddingRight();
                if (available <= 0 || (previousWidth == available && previousAdapter == adapter)) return;
                previousWidth = available;
                previousAdapter = adapter;
                TabletCardLayout layout = new TabletCardLayout(grid.getContext(), available,
                        grid.getHorizontalSpacing(), presenter instanceof ShortsCardPresenter);
                ((VideoCardPresenter) presenter).setGridSize(layout.width, layout.height);
                grid.setClipToPadding(true);
                if (grid.getAdapter() != null) grid.getAdapter().notifyDataSetChanged();
            }
        };
        grid.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            grid.removeCallbacks(fit);
            grid.post(fit);
        });
    }

    @Override protected void onBindRowViewHolder(RowPresenter.ViewHolder holder,Object item) {
        super.onBindRowViewHolder(holder,item);
        if (!(item instanceof ListRow) || holder.getHeaderViewHolder() == null) return;
        android.view.View header = holder.getHeaderViewHolder().view;
        android.content.Context context = header.getContext();
        if (!(context instanceof com.liskovsoft.smartyoutubetv2.tv.ui.browse.BrowseActivity) || !TabletUi.enabled(context)) return;
        ListRow row = (ListRow)item;
        ObjectAdapter adapter = row.getAdapter();
        if (!(adapter instanceof VideoGroupObjectAdapter) || row.getHeaderItem() == null) return;
        String title = row.getHeaderItem().getName();
        android.widget.TextView label = header.findViewById(androidx.leanback.R.id.row_header);
        if (label == null && header instanceof android.widget.TextView) label = (android.widget.TextView)header;
        if (label == null) return;
        label.setText(title + "    ›  " + context.getString(com.liskovsoft.smartyoutubetv2.tv.R.string.pad_all_row));
        header.setOnClickListener(v ->
                ((com.liskovsoft.smartyoutubetv2.tv.ui.browse.BrowseActivity)context)
                        .showShelf(title,(VideoGroupObjectAdapter)adapter));
    }

    public CustomListRowPresenter() {
        this(false);
    }

    public CustomListRowPresenter(boolean touch) {
        super(touch ? androidx.leanback.widget.FocusHighlight.ZOOM_FACTOR_NONE : ViewUtil.FOCUS_ZOOM_FACTOR,
                !touch && ViewUtil.FOCUS_DIMMER_ENABLED);
        setSelectEffectEnabled(ViewUtil.ROW_SELECT_EFFECT_ENABLED);
    }
}
