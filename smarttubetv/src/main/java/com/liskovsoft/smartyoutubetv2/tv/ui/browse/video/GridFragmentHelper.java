package com.liskovsoft.smartyoutubetv2.tv.ui.browse.video;

import com.liskovsoft.smartyoutubetv2.tv.util.TabletUi;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Rect;
import android.os.Build.VERSION;
import android.util.DisplayMetrics;
import android.util.Pair;
import android.view.WindowManager;

import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.app.views.ViewManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.adapter.VideoGroupObjectAdapter;

import java.util.HashMap;
import java.util.Map;

public class GridFragmentHelper {
    private static final Map<Integer, Pair<Integer, Integer>> sCardDimensPx = new HashMap<>();
    private static final Map<Integer, Float> sMaxColsNum = new HashMap<>();
    private static final Runnable sInvalidate = GridFragmentHelper::invalidate;
    private static final int MIN_ADAPTER_SIZE = 6;

    private static void invalidate() {
        sCardDimensPx.clear();
        sMaxColsNum.clear();
    }

    /**
     * Max number of cards that could fit horizontally
     */
    public static int getMaxColsNum(Context context, int cardWidthResId) {
        return getMaxColsNum(context, cardWidthResId, 1.0f);
    }

    /**
     * Max number of cards that could fit horizontally
     */
    public static int getMaxColsNum(Context context, int cardWidthResId, float cardScale) {
        return Math.max(1, (int) getMaxColsNumFloat(context, cardWidthResId, cardScale));
    }

    private static float getMaxColsNumFloat(Context context, int cardWidthResId, float cardScale) {
        if (TabletUi.enabled(context)) return getMaxColsNumFloatInt(context, cardWidthResId, cardScale);
        Float maxColsNum = sMaxColsNum.get(cardWidthResId);

        if (maxColsNum != null) {
            return maxColsNum;
        }

        ViewManager.instance(context).addOnFinish(sInvalidate);

        maxColsNum = getMaxColsNumFloatInt(context, cardWidthResId, cardScale);

        sMaxColsNum.put(cardWidthResId, maxColsNum);

        return maxColsNum;
    }

    private static float getMaxColsNumFloatInt(Context context, int cardWidthResId, float cardScale) {
        float uiScale = MainUIData.instance(context).getUIScale();

        Resources res = context.getResources();
        int displayWidthPx;

        // Take into the account screen orientation (e.g. when running on phone)
        if (VERSION.SDK_INT >= 30 && Helpers.isCutoutMode(context)) {
            // Take into the account screen cutout/notch area
            Rect bounds = context.getSystemService(WindowManager.class)
                    .getCurrentWindowMetrics().getBounds();

            displayWidthPx = Math.max(bounds.width(), bounds.height());
        } else {
            // Use regular display metrics
            DisplayMetrics displayMetrics = res.getDisplayMetrics();
            displayWidthPx = Math.max(displayMetrics.widthPixels, displayMetrics.heightPixels);
        }

        if (TabletUi.enabled(context)) {
            displayWidthPx = VERSION.SDK_INT >= 30
                    ? context.getSystemService(WindowManager.class).getCurrentWindowMetrics().getBounds().width()
                    : res.getDisplayMetrics().widthPixels;
        }
        float cardWidthPx = res.getDimensionPixelSize(cardWidthResId) * cardScale;
        float cardSpacingPx = res.getDimensionPixelSize(R.dimen.grid_item_horizontal_spacing);

        // Get into consideration space from grid sides
        return (displayWidthPx - displayWidthPx * 0.1f * uiScale) / (cardWidthPx + cardSpacingPx);
    }

    public static Pair<Integer, Integer> getCardDimensPx(Context context, int cardWidthResId, int cardHeightResId, float cardScale) {
        return getCardDimensPx(context, cardWidthResId, cardHeightResId, cardScale, false);
    }

    public static Pair<Integer, Integer> getCardDimensPx(Context context, int cardWidthResId, int cardHeightResId, float cardScale, boolean isSingleColumn) {
        if (TabletUi.enabled(context)) {
            return getCardDimensPxInt(context, cardWidthResId, cardHeightResId, cardScale, isSingleColumn);
        }
        Pair<Integer, Integer> cardDimensPx = sCardDimensPx.get(cardWidthResId);
        if (cardDimensPx != null) {
            return cardDimensPx;
        }

        cardDimensPx = getCardDimensPxInt(context, cardWidthResId, cardHeightResId, cardScale, isSingleColumn);

        sCardDimensPx.put(cardWidthResId, cardDimensPx);

        return cardDimensPx;
    }

    /**
     * Calculate card dimension depending on card scale param<br/>
     * Trying to not leave empty space (useful in grids).
     */
    private static Pair<Integer, Integer> getCardDimensPxInt(Context context, int cardWidthResId, int cardHeightResId, float cardScale, boolean isSingleColumn) {
        Resources res = context.getResources();

        float cardWidthPx = res.getDimensionPixelSize(cardWidthResId) * cardScale;
        float cardHeightPx = res.getDimensionPixelSize(cardHeightResId) * cardScale;

        // Get into consideration the space from the grid sides
        float colsNum = getMaxColsNumFloat(context, cardWidthResId, cardScale);
        int colsNumRounded = Math.max(1, (int) colsNum);
        float colsReminder = (colsNum - colsNumRounded) / colsNumRounded;

        float width = cardWidthPx + cardWidthPx * colsReminder;
        float height = cardHeightPx + cardHeightPx * colsReminder;

        if (isSingleColumn) { // single column grids have a huge margin
            width -= res.getDimensionPixelSize(R.dimen.grid_horizontal_margin);
        }

        return new Pair<>((int) width, (int) height);
    }

    /** Size a fixed-column tablet grid from its viewport, independent of display metrics. */
    public static void fitTabletGrid(android.view.View viewport, androidx.leanback.widget.VerticalGridView grid,
            androidx.leanback.widget.VerticalGridPresenter presenter,
            com.liskovsoft.smartyoutubetv2.tv.presenter.VideoCardPresenter cards,
            boolean shorts, android.view.View sideColumn) {
        fitTabletGrid(viewport, grid, presenter, cards, shorts, sideColumn, () -> true);
    }

    public interface Enabled { boolean get(); }

    public static void fitTabletGrid(android.view.View viewport, androidx.leanback.widget.VerticalGridView grid,
            androidx.leanback.widget.VerticalGridPresenter presenter,
            com.liskovsoft.smartyoutubetv2.tv.presenter.VideoCardPresenter cards,
            boolean shorts, android.view.View sideColumn, Enabled enabled) {
        if (!TabletUi.enabled(viewport.getContext())) return;
        grid.setColumnsFitViewport(true);
        grid.setClipToPadding(true);
        Runnable fit = new Runnable() {
            int lastWidth, lastHeight;

            @Override public void run() {
                if (!enabled.get() || !grid.isAttachedToWindow() || grid.getVisibility() == android.view.View.GONE) return;
                int available = viewport.getWidth() - viewport.getPaddingLeft() - viewport.getPaddingRight()
                        - grid.getPaddingLeft() - grid.getPaddingRight();
                if (sideColumn != null) {
                    if (sideColumn.getWidth() == 0) return;
                    available -= sideColumn.getWidth();
                }
                if (available <= 0) return;
                TabletCardLayout layout = new TabletCardLayout(grid.getContext(), available,
                        grid.getHorizontalSpacing(), shorts);
                if (lastWidth == layout.width && lastHeight == layout.height &&
                        presenter.getNumberOfColumns() == layout.columns) return;
                lastWidth = layout.width;
                lastHeight = layout.height;
                cards.setGridSize(layout.width, layout.height);
                presenter.setNumberOfColumns(layout.columns);
                grid.setNumColumns(layout.columns);
                grid.setColumnWidth(layout.width);
                if (grid.getAdapter() != null) grid.getAdapter().notifyDataSetChanged();
            }
        };
        android.view.View.OnLayoutChangeListener resize = (v, l, t, r, b, ol, ot, or, ob) -> {
            grid.removeCallbacks(fit);
            grid.post(fit);
        };
        viewport.addOnLayoutChangeListener(resize);
        grid.addOnLayoutChangeListener(resize);
        if (sideColumn != null) sideColumn.addOnLayoutChangeListener(resize);
    }

    public interface RowFreezer {
        void freeze(boolean freeze);
    }

    public static VideoGroupObjectAdapter findRelatedAdapter(Map<Integer, VideoGroupObjectAdapter> mediaGroupAdapters, VideoGroup group, RowFreezer freezer) {
        if (group == null || mediaGroupAdapters == null) {
            return null;
        }

        int mediaGroupId = group.getId();

        VideoGroupObjectAdapter existingAdapter = mediaGroupAdapters.get(mediaGroupId);

        // Find out could we continue an existing one (vertical scroll YouTube layout)
        if (existingAdapter == null) {
            Float value = sMaxColsNum.get(group.isShorts() ? R.dimen.shorts_card_width : R.dimen.card_width);
            int minAdapterSize = value != null ? value.intValue() : MIN_ADAPTER_SIZE;

            for (VideoGroupObjectAdapter adapter : mediaGroupAdapters.values()) {
                if (canMergeWithGroup(adapter, group)) {
                    // Remain other rows of the same type untitled (usually the such rows share the same titles)
                    group.setTitle(null);

                    if (adapter.size() < minAdapterSize && group.getSize() < minAdapterSize) {
                        int missingCount = minAdapterSize - adapter.size();
                        if (group.getSize() > missingCount) {
                            // Split the group to match 'minAdapterSize'
                            VideoGroup missingGroup = VideoGroup.from(group.getVideos().subList(0, missingCount));
                            missingGroup.setId(missingGroup.hashCode());
                            group.removeAllBefore(missingCount);
                            freezer.freeze(true);
                            adapter.add(missingGroup);
                            freezer.freeze(false);
                        } else {
                            existingAdapter = adapter; // continue inside a caller
                        }
                        break;
                    }
                }
            }
        }

        return existingAdapter;
    }

    private static boolean canMergeWithGroup(VideoGroupObjectAdapter adapter, VideoGroup group) {
        if (adapter.isEmpty())
            return false;

        VideoGroup lastGroup = adapter.getAll().get(adapter.size() - 1).getGroup();
        boolean matchedRowFound = lastGroup != null
                && lastGroup.getMediaGroup() != null
                && lastGroup.getMediaGroup().getNextPageKey() == null
                && group.getMediaGroup() != null
                && group.getMediaGroup().getNextPageKey() == null
                && lastGroup.getType() == group.getType()
                && lastGroup.isShorts() == group.isShorts()
                && (Helpers.equals(lastGroup.getTitle(), group.getTitle())
                    || lastGroup.getTitle() == null); // we could set title to null in the previous iteration
        return matchedRowFound;
    }
}
