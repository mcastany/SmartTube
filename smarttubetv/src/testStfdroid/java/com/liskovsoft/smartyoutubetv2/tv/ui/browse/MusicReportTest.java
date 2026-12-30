package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.view.View;
import android.widget.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=android.app.Application.class,qualifiers="land")
public class MusicReportTest {
    @Test public void filterRecoversAfterNoMatchesAndResizesForKeyboard(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        MusicPage page=new MusicPage(host,()->{});
        LinearLayout body=(LinearLayout)page.reportView("Summary\nOne.mp3\nTwo.aac\nThree.mp3");
        EditText filter=(EditText)body.getChildAt(1);
        ListView rows=(ListView)body.getChildAt(3);
        assertEquals(3,rows.getCount());
        filter.setText("missing");
        assertEquals(View.VISIBLE,rows.getEmptyView().getVisibility());
        filter.setText("MP3");
        assertEquals(2,rows.getCount());
        assertEquals(View.GONE,rows.getEmptyView().getVisibility());
        int width=View.MeasureSpec.makeMeasureSpec(640,View.MeasureSpec.EXACTLY);
        body.measure(width,View.MeasureSpec.makeMeasureSpec(160,View.MeasureSpec.AT_MOST));
        assertTrue(rows.getMeasuredHeight()>0 && body.getMeasuredHeight()<=160);
        filter.setText("");
        assertEquals(3,rows.getCount());
    }
}
