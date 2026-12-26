package com.liskovsoft.smartyoutubetv2.tv.ui.browse.video;

import android.content.Context;
import android.content.res.Resources;

import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.R;

/** One rounding rule for tablet grids and the first viewport of a carousel. */
public final class TabletCardLayout {
    public final int columns;
    public final int width;
    public final int height;

    public TabletCardLayout(Context context, int available, int gap, boolean shorts) {
        Resources res = context.getResources();
        int w = res.getDimensionPixelSize(shorts ? R.dimen.shorts_card_width : R.dimen.card_width);
        int h = res.getDimensionPixelSize(shorts ? R.dimen.shorts_card_height : R.dimen.card_height);
        float scale = MainUIData.instance(context).getVideoGridScale();
        scale *= Math.max(1f, Math.min(1.7f, res.getConfiguration().fontScale));
        columns = com.liskovsoft.smartyoutubetv2.common.app.presenters.TabletPolicy.cardColumns(
                res.getConfiguration().screenWidthDp, available / res.getDisplayMetrics().density, shorts,
                Math.round((available + gap) / (w * scale + gap)));
        width = Math.max(1, (available + gap) / columns - gap);
        height = Math.max(1, Math.round(width * (float) h / w));
    }
}
