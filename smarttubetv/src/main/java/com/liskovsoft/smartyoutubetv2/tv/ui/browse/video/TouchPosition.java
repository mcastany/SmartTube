package com.liskovsoft.smartyoutubetv2.tv.ui.browse.video;

import android.view.View;
import android.view.ViewGroup;
import androidx.leanback.widget.BaseGridView;
import androidx.leanback.widget.HorizontalGridView;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;

/** Restore touch offsets independently of Leanback's keyboard focus. */
public final class TouchPosition {
    /** Keep only coordinates between sections. Adapter rows can retain a whole feed and its activity. */
    public static void remember(View view,List<TouchPosition> saved) {
        if (view instanceof BaseGridView) {
            TouchPosition position = capture((BaseGridView)view);
            if (position != null) {
                position.anchorRow = null;
                for (TouchPosition child : position.rows) child.childRow = null;
            }
            saved.add(position);
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)view;
            for (int i=0;i<group.getChildCount();i++) remember(group.getChildAt(i),saved);
        }
    }

    public static void apply(View view,java.util.Iterator<TouchPosition> saved) {
        if (!saved.hasNext()) return;
        if (view instanceof BaseGridView) {
            BaseGridView grid = (BaseGridView)view;
            TouchPosition position = saved.next();
            if (position == null || position.index < 0) return;
            grid.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob) {
                    if (grid.getAdapter() == null || grid.getAdapter().getItemCount() == 0) return;
                    grid.removeOnLayoutChangeListener(this);
                    grid.post(() -> {
                        if (grid.isAttachedToWindow() && grid.getScrollState() == RecyclerView.SCROLL_STATE_IDLE)
                            position.restore(grid);
                    });
                }
            });
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)view;
            for (int i=0;i<group.getChildCount();i++) apply(group.getChildAt(i),saved);
        }
    }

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

    private TouchPosition(int index,int offset,int row,boolean horizontal) {
        this.index = index;
        this.offset = offset;
        this.row = row;
        this.horizontal = horizontal;
    }

    public static int[] saveRows(BaseGridView grid) {
        TouchPosition position = capture(grid);
        if (position == null || position.index < 0) return null;
        int[] values = new int[2+position.rows.size()*3];
        values[0] = position.index;
        values[1] = position.offset;
        int i = 2;
        for (TouchPosition child : position.rows) {
            values[i++] = child.index;
            values[i++] = child.offset;
            values[i++] = child.row;
        }
        return values;
    }

    public static void restoreRows(BaseGridView grid,int[] values) {
        if (grid == null || values == null || values.length < 2) return;
        TouchPosition position = new TouchPosition(values[0],values[1],0,false);
        for (int i=2;i+2<values.length;i+=3) {
            if (values[i]>=0 && values[i+2]>=0)
                position.rows.add(new TouchPosition(values[i],values[i+1],values[i+2],true));
        }
        position.afterLayout(grid,0);
    }

    // Leanback binds the row, measures the cards and posts a second layout for adaptive widths.
    private void afterLayout(BaseGridView grid,int pass) {
        if (grid == null || index < 0 || pass > 12) return;
        grid.postOnAnimation(() -> {
            if (!grid.isAttachedToWindow() || grid.getScrollState()!=RecyclerView.SCROLL_STATE_IDLE) return;
            if (pass < 2 || grid.isLayoutRequested() || grid.hasPendingAdapterUpdates() ||
                    grid.getAdapter() == null || grid.getAdapter().getItemCount()==0) {
                afterLayout(grid,pass+1);
                return;
            }
            int target = Math.min(index,grid.getAdapter().getItemCount()-1);
            grid.setSelectedPosition(target,holder -> grid.postOnAnimation(() -> {
                if (!grid.isAttachedToWindow() || grid.getScrollState()!=RecyclerView.SCROLL_STATE_IDLE ||
                        holder == null || holder.getAdapterPosition() != target) return;
                int delta = (horizontal ? holder.itemView.getLeft() : holder.itemView.getTop())-offset;
                if (delta != 0) grid.setSelectedPosition(target,delta);
                for (TouchPosition child : rows) {
                    RecyclerView.ViewHolder visible = grid.findViewHolderForAdapterPosition(child.row);
                    if (visible != null) child.afterLayout(findRow(visible.itemView),0);
                }
            }));
        });
    }

    private TouchPosition(BaseGridView grid) {
        horizontal = grid instanceof HorizontalGridView;
        View first = grid.getChildAt(0);
        // Leanback keeps the previously focused item attached even many screens offscreen.
        int edge = horizontal ? grid.getPaddingLeft() : grid.getPaddingTop();
        int nearest = Integer.MAX_VALUE;
        for (int i=0;i<grid.getChildCount();i++) {
            View child = grid.getChildAt(i);
            if (grid.getChildAdapterPosition(child) < 0 || child.getVisibility()!=View.VISIBLE) continue;
            int start = horizontal ? child.getLeft() : child.getTop();
            int end = horizontal ? child.getRight() : child.getBottom();
            if (end > edge && Math.abs(start-edge) < nearest) {
                first = child;
                nearest = Math.abs(start-edge);
            }
        }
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
