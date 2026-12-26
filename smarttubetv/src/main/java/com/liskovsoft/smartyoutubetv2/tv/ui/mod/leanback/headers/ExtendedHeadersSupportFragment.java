package com.liskovsoft.smartyoutubetv2.tv.ui.mod.leanback.headers;

import android.view.KeyEvent;
import android.view.View;
import android.view.View.OnLayoutChangeListener;
import androidx.leanback.app.HeadersSupportFragment;
import androidx.leanback.widget.ItemBridgeAdapter;
import androidx.leanback.widget.Row;
import androidx.leanback.widget.RowHeaderPresenter;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.helpers.KeyHelpers;

public class ExtendedHeadersSupportFragment extends HeadersSupportFragment {
    @Override
    public void onViewCreated(View view, android.os.Bundle state) {
        super.onViewCreated(view, state);
        if (!com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(view.getContext())) return;
        androidx.leanback.widget.VerticalGridView grid = getVerticalGridView();
        grid.addOnLayoutChangeListener((v, l, t, right, bottom, oldL, oldT, oldR, oldB) -> scheduleResize());
        scheduleResize();
    }

    private final Runnable resizeRows = this::resizeRows;

    public void scheduleResize() {
        androidx.leanback.widget.VerticalGridView grid = getVerticalGridView();
        if (grid == null) return;
        grid.removeCallbacks(resizeRows);
        grid.post(resizeRows);
    }

    private void resizeRows() {
        androidx.leanback.widget.VerticalGridView grid = getVerticalGridView();
        if (grid == null || !grid.isAttachedToWindow() || getAdapter() == null) return;
        int available = grid.getHeight() - grid.getPaddingTop() - grid.getPaddingBottom();
        if (available <= 0) return;
        int count = getAdapter().size();
        int visible = 0;
        for (int i = 0; i < count; i++) {
            if (!isHidden((Row) getAdapter().get(i))) visible++;
        }
        if (visible == 0) return;
        int minDp = grid.getResources().getConfiguration().smallestScreenWidthDp < 600 ? 48 : 36;
        int minimum = Math.round(minDp * grid.getResources().getDisplayMetrics().density);
        mRowHeight = Math.max(minimum, available / visible);
        boolean resized = false;
        // A cached holder can reattach without another bind after rotation.
        for (int i = 0; i < grid.getChildCount(); i++) {
            View child = grid.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            ItemBridgeAdapter.ViewHolder holder = (ItemBridgeAdapter.ViewHolder) grid.getChildViewHolder(child);
            View header = holder.getViewHolder().view;
            if (header.getMinimumHeight() != mRowHeight) {
                header.setMinimumHeight(mRowHeight);
                resized = true;
            }
        }
        if (resized || visible * mRowHeight > available || grid.getChildCount() == 0) return;
        // Clear any retained scroll offset once every row fits again.
        View first = grid.getChildAt(0);
        int position = grid.getChildAdapterPosition(first);
        if (position < 0 || position >= count) return;
        int offset = grid.getPaddingTop() - first.getTop();
        for (int i = 0; i < position; i++) {
            if (!isHidden((Row) getAdapter().get(i))) offset += mRowHeight;
        }
        if (offset > 0) {
            grid.stopScroll();
            grid.scrollBy(0, -offset);
        }
    }

    private int mRowHeight;

    private static boolean isHidden(Row row) {
        // Keep the Downloads PageRow index for direct navigation and offline startup.
        return row.getHeaderItem() != null && row.getHeaderItem().getId() ==
                com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.SECTION;
    }

    @Override
    public void setAlignment(int offset) {
        super.setAlignment(offset);
        androidx.leanback.widget.VerticalGridView grid = getVerticalGridView();
        if (grid != null && com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(grid.getContext())) {
            float density = grid.getResources().getDisplayMetrics().density;
            int inset = Math.round(10 * density);
            grid.setVerticalSpacing(0);
            grid.setPaddingRelative(grid.getPaddingStart(), inset, grid.getPaddingEnd(), inset);
            grid.setWindowAlignment(androidx.leanback.widget.VerticalGridView.WINDOW_ALIGN_BOTH_EDGE);
            grid.setFocusScrollStrategy(androidx.leanback.widget.VerticalGridView.FOCUS_SCROLL_ITEM);
            grid.setOverScrollMode(View.OVER_SCROLL_NEVER);
        }
    }

    @Override
    public void setOnHeaderViewSelectedListener(OnHeaderViewSelectedListener listener) {
        super.setOnHeaderViewSelectedListener(listener == null ? null : (holder, row) -> {
            View grid = getVerticalGridView();
            // Touch scrolling can recycle the focused row. Only taps should navigate.
            if (grid == null || !grid.isInTouchMode() ||
                    !com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(grid.getContext())) {
                listener.onHeaderSelected(holder, row);
            }
        });
    }

    public interface OnHeaderLongPressedListener {
        /**
         * Called when a header item has been long pressed.
         *
         * @param viewHolder Row ViewHolder object corresponding to the selected Header.
         * @param row Row object corresponding to the selected Header.
         */
        void onHeaderLongPressed(RowHeaderPresenter.ViewHolder viewHolder, Row row);
    }

    private OnHeaderLongPressedListener mOnHeaderLongPressedListener;

    public ExtendedHeadersSupportFragment() {
        Helpers.setField(this, "mAdapterListener", mCustomAdapterListener);
    }

    public void setOnHeaderLongPressedListener(OnHeaderLongPressedListener listener) {
        mOnHeaderLongPressedListener = listener;
    }

    private final ItemBridgeAdapter.AdapterListener mCustomAdapterListener =
            new ItemBridgeAdapter.AdapterListener() {
                @Override
                public void onBind(ItemBridgeAdapter.ViewHolder holder) {
                    if (!com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.enabled(holder.itemView.getContext())) return;
                    Row row = (Row) holder.getItem();
                    boolean hidden = isHidden(row);
                    holder.getViewHolder().view.setMinimumHeight(hidden ? 0 : mRowHeight);
                    holder.getViewHolder().view.setVisibility(hidden ? View.GONE : View.VISIBLE);
                    holder.itemView.setVisibility(hidden ? View.GONE : View.VISIBLE);
                }

                @Override
                public void onCreate(final ItemBridgeAdapter.ViewHolder viewHolder) {
                    ItemBridgeAdapter.Wrapper wrapper = (ItemBridgeAdapter.Wrapper) Helpers.getField(ExtendedHeadersSupportFragment.this, "mWrapper");
                    OnLayoutChangeListener layoutChangeListener = (OnLayoutChangeListener) Helpers.getField(ExtendedHeadersSupportFragment.this, "sLayoutChangeListener");

                    View headerView = viewHolder.getViewHolder().view;
                    headerView.setOnClickListener(v -> {
                        OnHeaderClickedListener onHeaderClickedListener =
                                (OnHeaderClickedListener) Helpers.getField(ExtendedHeadersSupportFragment.this, "mOnHeaderClickedListener");
                        if (onHeaderClickedListener != null) {
                            onHeaderClickedListener.onHeaderClicked(
                                    (RowHeaderPresenter.ViewHolder) viewHolder.getViewHolder(),
                                    (Row) viewHolder.getItem());
                        }
                    });

                    // NEW CODE
                    headerView.setOnLongClickListener(v -> {
                        if (mOnHeaderLongPressedListener != null) {
                            mOnHeaderLongPressedListener.onHeaderLongPressed(
                                    (RowHeaderPresenter.ViewHolder) viewHolder.getViewHolder(),
                                    (Row) viewHolder.getItem());
                            return true; // don't provoke single click event
                        }

                        return false; // work as usual
                    });

                    // NEW CODE
                    headerView.setOnKeyListener((v, keyCode, event) -> {
                        if (mOnHeaderLongPressedListener != null) {
                            if (KeyHelpers.isMenuKey(keyCode)) {
                                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                                    mOnHeaderLongPressedListener.onHeaderLongPressed(
                                            (RowHeaderPresenter.ViewHolder) viewHolder.getViewHolder(),
                                            (Row) viewHolder.getItem());
                                }
                            }
                        }

                        return false; // enable navigation events
                    });

                    if (wrapper != null) {
                        viewHolder.itemView.addOnLayoutChangeListener(layoutChangeListener);
                    } else {
                        headerView.addOnLayoutChangeListener(layoutChangeListener);
                    }
                }

            };
}
