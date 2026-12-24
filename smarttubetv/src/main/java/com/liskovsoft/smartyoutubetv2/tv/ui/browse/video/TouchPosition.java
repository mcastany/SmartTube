package com.liskovsoft.smartyoutubetv2.tv.ui.browse.video;

import android.view.View;
import android.view.ViewGroup;
import androidx.leanback.widget.BaseGridView;
import androidx.leanback.widget.HorizontalGridView;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;

/** Restore touch offsets independently of Leanback's keyboard focus. */
final class TouchPosition {
    private final int index, offset;
    private final boolean horizontal;
    private final List<TouchPosition> rows = new ArrayList<>();
    private int row;
    private Object anchorRow;
    private Object childRow;

    private static Object rowItem(BaseGridView grid, View child) {
        RecyclerView.ViewHolder holder = grid.getChildViewHolder(child);
        return holder instanceof androidx.leanback.widget.ItemBridgeAdapter.ViewHolder
                ? ((androidx.leanback.widget.ItemBridgeAdapter.ViewHolder) holder).getItem() : null;
    }

    private static int rowIndex(androidx.leanback.widget.ObjectAdapter rows, Object row, int fallback) {
        if (row != null && rows != null) {
            for (int i = 0; i < rows.size(); i++) if (rows.get(i) == row) return i;
        }
        return fallback;
    }

    private TouchPosition(BaseGridView grid) {
        horizontal = grid instanceof HorizontalGridView;
        View first = grid.getChildAt(0);
        index = grid.getChildAdapterPosition(first);
        offset = horizontal ? first.getLeft() : first.getTop();
        if (horizontal) return;
        anchorRow = rowItem(grid, first);
        for (int i = 0; i < grid.getChildCount(); i++) {
            View child = grid.getChildAt(i);
            TouchPosition position = capture(findRow(child));
            if (position != null) {
                position.row = grid.getChildAdapterPosition(child);
                position.childRow = rowItem(grid, child);
                rows.add(position);
            }
        }
    }

    static TouchPosition capture(BaseGridView grid) {
        if (grid == null || grid.getChildCount() == 0) return null;
        return new TouchPosition(grid);
    }

    private static HorizontalGridView findRow(View view) {
        if (view instanceof HorizontalGridView) return (HorizontalGridView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                HorizontalGridView result = findRow(group.getChildAt(i));
                if (result != null) return result;
            }
        }
        return null;
    }

    void restore(BaseGridView grid) {
        restore(grid, null);
    }

    void restore(BaseGridView grid, androidx.leanback.widget.ObjectAdapter adapter) {
        if (grid == null || index < 0 || grid.getAdapter() == null) return;
        int target = rowIndex(adapter, anchorRow, index);
        if (target >= grid.getAdapter().getItemCount()) return;
        if (grid.findViewHolderForAdapterPosition(target) == null) grid.setSelectedPosition(target);
        grid.postOnAnimation(() -> {
            if (!grid.isAttachedToWindow() || grid.getScrollState() == RecyclerView.SCROLL_STATE_DRAGGING) return;
            RecyclerView.ViewHolder anchor = grid.findViewHolderForAdapterPosition(rowIndex(adapter, anchorRow, target));
            if (anchor == null) return;
            grid.stopScroll();
            if (horizontal) grid.scrollBy(anchor.itemView.getLeft() - offset, 0);
            else grid.scrollBy(0, anchor.itemView.getTop() - offset);
            for (TouchPosition position : rows) {
                RecyclerView.ViewHolder holder = grid.findViewHolderForAdapterPosition(rowIndex(adapter, position.childRow, position.row));
                if (holder != null) position.restore(findRow(holder.itemView));
            }
        });
    }
}
