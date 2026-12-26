package com.liskovsoft.smartyoutubetv2.tv.ui.browse.video;

import android.view.View;
import androidx.leanback.widget.VerticalGridView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, qualifiers = "port")
public class VerticalGridScrollTest {
    @Test public void fittedPortraitColumnsOnlyScrollVertically() {
        VerticalGridView grid = new VerticalGridView(RuntimeEnvironment.getApplication());
        grid.setNumColumns(3);
        grid.setColumnWidth(100);
        grid.setColumnsFitViewport(true);
        grid.measure(View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY));
        assertFalse(grid.getLayoutManager().canScrollHorizontally());
        assertTrue(grid.getLayoutManager().canScrollVertically());
        grid.setColumnsFitViewport(false);
        assertTrue(grid.getLayoutManager().canScrollHorizontally());
    }
}
