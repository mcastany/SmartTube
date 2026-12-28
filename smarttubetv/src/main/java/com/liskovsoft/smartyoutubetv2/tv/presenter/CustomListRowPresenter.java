package com.liskovsoft.smartyoutubetv2.tv.presenter;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.Button;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.tv.R;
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
            private int previousWidth, previousHeight;
            private ObjectAdapter previousAdapter;

            @Override public void run() {
                if (!grid.isAttachedToWindow() || !(holder.getRow() instanceof ListRow)) return;
                ObjectAdapter adapter = ((ListRow) holder.getRow()).getAdapter();
                if (!(adapter instanceof VideoGroupObjectAdapter) || adapter.size() == 0) return;
                Presenter presenter = adapter.getPresenter(adapter.get(0));
                if (presenter.getClass() != VideoCardPresenter.class && !(presenter instanceof ShortsCardPresenter)) return;
                int available = grid.getWidth() - grid.getPaddingLeft() - grid.getPaddingRight();
                if (available <= 0) return;
                TabletCardLayout layout = new TabletCardLayout(grid.getContext(), available,
                        grid.getHorizontalSpacing(), presenter instanceof ShortsCardPresenter);
                if (previousWidth == layout.width && previousHeight == layout.height && previousAdapter == adapter) return;
                previousWidth = layout.width;
                previousHeight = layout.height;
                previousAdapter = adapter;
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
        holder.view.setVisibility(View.VISIBLE);
        Button toggle = header.findViewWithTag("home_fold");
        if (toggle != null) toggle.setVisibility(View.GONE);
        View previousAction = header.findViewWithTag("phone_all");
        if (previousAction != null) previousAction.setVisibility(View.GONE);
        ListRow row = (ListRow)item;
        ObjectAdapter adapter = row.getAdapter();
        if (!(adapter instanceof VideoGroupObjectAdapter) || row.getHeaderItem() == null) return;
        String title = row.getHeaderItem().getName();
        android.widget.TextView label = header.findViewById(androidx.leanback.R.id.row_header);
        if (label == null && header instanceof android.widget.TextView) label = (android.widget.TextView)header;
        if (label == null) return;
        label.setTextColor(com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme.of(context).text);
        label.setText(title);
        label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        androidx.core.view.ViewCompat.setAccessibilityHeading(label,true);
        header.setContentDescription(null);
        header.setClickable(false);
        if (header instanceof LinearLayout) {
            LinearLayout container = (LinearLayout) header;
            container.setOrientation(LinearLayout.HORIZONTAL);
            container.setGravity(android.view.Gravity.CENTER_VERTICAL);
            int unit = Math.round(48 * context.getResources().getDisplayMetrics().density);
            container.setMinimumHeight(unit);
            container.getLayoutParams().width = android.view.ViewGroup.LayoutParams.MATCH_PARENT;
            label.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
            label.setMaxLines(2);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            label.setTextSize(17);
            android.widget.TextView all = container.findViewWithTag("phone_all");
            if (all == null) {
                all = new android.widget.TextView(context);
                all.setTag("phone_all");
                all.setMinimumHeight(unit);
                all.setFocusable(true);
                com.liskovsoft.smartyoutubetv2.tv.util.TapGuard.install(all);
                all.setGravity(android.view.Gravity.CENTER);
                all.setTextSize(14);
                all.setTextColor(com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme.of(context).accent);
                all.setPaddingRelative(unit/6,0,unit/4,0);
                all.setText(context.getString(R.string.pad_all_row)+"  ›");
                container.addView(all,1,new LinearLayout.LayoutParams(-2,-2));
            }
            all.setVisibility(adapter.size() > 1 ? View.VISIBLE : View.GONE);
            all.setContentDescription(context.getString(R.string.pad_all_row)+" "+title);
            all.setOnClickListener(v ->
                    ((com.liskovsoft.smartyoutubetv2.tv.ui.browse.BrowseActivity)context)
                            .showShelf(title,(VideoGroupObjectAdapter)adapter));
        }
        if (header instanceof LinearLayout && BrowsePresenter.instance(context).isHomeSection()
                && !((com.liskovsoft.smartyoutubetv2.tv.ui.browse.BrowseActivity)context).searching()) {
            LinearLayout container = (LinearLayout)header;
            if (toggle == null) {
                container.setOrientation(LinearLayout.HORIZONTAL);
                container.setGravity(android.view.Gravity.CENTER_VERTICAL);
                int size = Math.round(48 * context.getResources().getDisplayMetrics().density);
                toggle = new Button(context,null,android.R.attr.borderlessButtonStyle);
                toggle.setTag("home_fold");
                toggle.setPadding(0,0,0,0);
                toggle.setTextColor(com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme.of(context).muted);
                toggle.setTextSize(21);
                container.addView(toggle,new LinearLayout.LayoutParams(size,size));
            }
            toggle.setVisibility(View.VISIBLE);
            String owner = AppPrefs.instance(context).tabletAccountKey("folded_rows");
            android.content.SharedPreferences prefs = context.getSharedPreferences(owner,0);
            Button fold = toggle;
            Runnable apply = () -> {
                boolean collapsed = prefs.getBoolean(title,false);
                holder.view.setVisibility(collapsed ? View.GONE : View.VISIBLE);
                fold.setText(collapsed ? "+" : "−");
                fold.setContentDescription(context.getString(collapsed ? R.string.pad_expand_home :
                        R.string.pad_collapse_home,title));
            };
            apply.run();
            fold.setOnClickListener(v -> {
                if (!owner.equals(AppPrefs.instance(context).tabletAccountKey("folded_rows"))) return;
                if (prefs.getBoolean(title,false)) prefs.edit().remove(title).apply();
                else prefs.edit().putBoolean(title,true).apply();
                int[] before = new int[2];
                header.getLocationInWindow(before);
                apply.run();
                android.view.ViewParent ancestor = header.getParent();
                while (ancestor != null && !(ancestor instanceof androidx.leanback.widget.VerticalGridView))
                    ancestor = ancestor.getParent();
                if (ancestor instanceof androidx.leanback.widget.VerticalGridView) {
                    androidx.leanback.widget.VerticalGridView rows = (androidx.leanback.widget.VerticalGridView)ancestor;
                    rows.postOnAnimation(() -> rows.postOnAnimation(() -> {
                        if (!header.isAttachedToWindow() || holder.getRow()!=row) return;
                        int[] after = new int[2];
                        header.getLocationInWindow(after);
                        rows.scrollBy(0,after[1]-before[1]);
                    }));
                }
            });
        }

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
