package com.liskovsoft.smartyoutubetv2.tv.ui.browse.video;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import androidx.leanback.widget.ArrayObjectAdapter;
import androidx.leanback.widget.HeaderItem;
import androidx.leanback.widget.ListRow;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=android.app.Application.class)
public class PhoneFeedPositionTest {
    @Test public void shortFeedRequestsNextPageOnceWithoutDragging(){
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        ArrayObjectAdapter shelves=new ArrayObjectAdapter(),tracks=new ArrayObjectAdapter();
        Video item=Video.from("one");
        com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup group=
                new com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup(){
                    @Override public String getNextPageKey(){return "page2";}
                };
        item.setGroup(group);
        tracks.add(item);
        shelves.add(new ListRow(new HeaderItem("Home"),tracks));
        java.util.List<Video> requests=new java.util.ArrayList<>();
        PhoneFeed feed=new PhoneFeed(activity,shelves,(target,failed)->requests.add(target));
        activity.setContentView(feed);
        for(int i=0;i<2;i++){
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            feed.measure(View.MeasureSpec.makeMeasureSpec(480,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(1000+i,View.MeasureSpec.EXACTLY));
            feed.layout(0,0,480,1000+i);
        }
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(java.util.Collections.singletonList(item),requests);
    }

    @Test public void restoresByVideoAfterANewItemAppears() {
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        ArrayObjectAdapter shelves=new ArrayObjectAdapter();
        ArrayObjectAdapter tracks=new ArrayObjectAdapter();
        for(int i=0;i<20;i++)if(i!=5)tracks.add(Video.from("track"+i));
        shelves.add(new ListRow(new HeaderItem("Home"),tracks));
        Bundle state=new Bundle();
        state.putInt("position",5);
        state.putString("id","track5");
        state.putInt("top",-24);
        PhoneFeed feed=new PhoneFeed(activity,shelves);
        activity.setContentView(feed);
        feed.bindHome(state);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        feed.measure(View.MeasureSpec.makeMeasureSpec(480,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(800,View.MeasureSpec.EXACTLY));
        feed.layout(0,0,480,800);
        LinearLayoutManager layout=(LinearLayoutManager)feed.getLayoutManager();
        assertEquals(0,layout.findFirstVisibleItemPosition());
        tracks.add(5,Video.from("track5"));
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        feed.measure(View.MeasureSpec.makeMeasureSpec(480,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(800,View.MeasureSpec.EXACTLY));
        feed.layout(0,0,480,800);
        assertEquals(6,layout.findFirstVisibleItemPosition());
        assertEquals(-24,layout.findViewByPosition(6).getTop());
    }
    @Test public void sameVideoTwoShelves() {
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        ArrayObjectAdapter shelves=new ArrayObjectAdapter();
        ArrayObjectAdapter tracks=new ArrayObjectAdapter();
        for(int i=0;i<20;i++)tracks.add(Video.from("track"+i));
        shelves.add(new ListRow(new HeaderItem("Home"),tracks));
        ArrayObjectAdapter other=new ArrayObjectAdapter();
        other.add(Video.from("track5"));
        shelves.add(0,new ListRow(new HeaderItem("Earlier"),other));
        Bundle state=new Bundle();
        state.putInt("position",8);
        state.putString("id","track5");
        state.putInt("top",-24);
        state.putString("next","track6");
        state.putString("previous","track4");
        PhoneFeed feed=new PhoneFeed(activity,shelves);
        activity.setContentView(feed);
        feed.bindHome(state);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        feed.measure(View.MeasureSpec.makeMeasureSpec(480,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(800,View.MeasureSpec.EXACTLY));
        feed.layout(0,0,480,800);
        LinearLayoutManager layout=(LinearLayoutManager)feed.getLayoutManager();
        assertEquals(8,layout.findFirstVisibleItemPosition());
        assertEquals(-24,layout.findViewByPosition(8).getTop());
    }
    @Test public void lateShelfWinsOverEarlierDuplicate() {
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        ArrayObjectAdapter shelves=new ArrayObjectAdapter();
        ArrayObjectAdapter tracks=new ArrayObjectAdapter();
        for(int i=0;i<20;i++)tracks.add(Video.from("track"+i));

        ArrayObjectAdapter other=new ArrayObjectAdapter();
        other.add(Video.from("track5"));
        shelves.add(0,new ListRow(new HeaderItem("Earlier"),other));
        Bundle state=new Bundle();
        state.putInt("position",8); state.putString("shelf","Home");
        state.putString("id","track5");
        state.putInt("top",-24);
        state.putString("next","track6");
        state.putString("previous","track4");
        PhoneFeed feed=new PhoneFeed(activity,shelves);
        activity.setContentView(feed);
        feed.bindHome(state);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        feed.measure(View.MeasureSpec.makeMeasureSpec(480,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(800,View.MeasureSpec.EXACTLY));
        feed.layout(0,0,480,800);
        LinearLayoutManager layout=(LinearLayoutManager)feed.getLayoutManager();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(1500,java.util.concurrent.TimeUnit.MILLISECONDS);
        feed.layout(0,0,480,800);
        shelves.add(new ListRow(new HeaderItem("Home"),tracks));
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        feed.measure(View.MeasureSpec.makeMeasureSpec(480,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(800,View.MeasureSpec.EXACTLY));
        feed.layout(0,0,480,800);
        assertEquals(8,layout.findFirstVisibleItemPosition());
        assertEquals(-24,layout.findViewByPosition(8).getTop());
    }
}
