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
        Runnable resizeRows = () -> {
            if (getView() != view || getAdapter() == null) return;
            int count = getAdapter().size();
            int visible = count;
            for (int i = 0; i < count; i++) {
                if (isHidden((Row) getAdapter().get(i))) visible--;
            }
            if (visible == 0) return;
            float density = grid.getResources().getDisplayMetrics().density;
            int available = grid.getHeight() - grid.getPaddingTop() - grid.getPaddingBottom();
            int height = Math.max(Math.round(36 * density),
                    Math.min(Math.round(80 * density), available / visible));
            if (height == mRowHeight) {
                // Leanback can retain a short window's scroll offset after resizing.
                if (visible * height <= available && grid.getChildCount() > 0) {
                    View first = grid.getChildAt(0);
                    int position = grid.getChildAdapterPosition(first);
                    if (position < 0) return;
                    int offset = grid.getPaddingTop() - first.getTop();
                    for (int i = 0; i < position; i++) {
                        if (!isHidden((Row) getAdapter().get(i))) offset += height;
                    }
                    if (offset > 0) {
                        grid.stopScroll();
                        grid.scrollBy(0, -offset);
                    }
                }
                return;
            }
            mRowHeight = height;
            for (int i = 0; i < grid.getChildCount(); i++) {
                View child = grid.getChildAt(i);
                if (child.getVisibility() == View.VISIBLE) {
                    ItemBridgeAdapter.ViewHolder holder = (ItemBridgeAdapter.ViewHolder) grid.getChildViewHolder(child);
                    holder.getViewHolder().view.setMinimumHeight(height);
                }
            }
        };
        grid.addOnLayoutChangeListener((v, l, t, right, bottom, oldL, oldT, oldR, oldB) -> {
            grid.removeCallbacks(resizeRows);
            grid.post(resizeRows);
        });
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
