package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import java.util.Arrays;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class ShortsNavigationTest {
    @Test public void filteringAndSortingDoNotMutateThePreviousPageOrItsSnapshot() {
        VideoGroup feed = VideoGroup.from(Arrays.asList(Video.from("z"),Video.from("b"),Video.from("a"),Video.from("c")));
        java.util.List<Video> original = feed.getVideos();
        feed.refinePage(1,v -> "c".equals(v.videoId),(a,b) -> a.videoId.compareTo(b.videoId));
        org.junit.Assert.assertEquals(4,original.size());
        org.junit.Assert.assertEquals(3,feed.getVideos().size());
        org.junit.Assert.assertEquals("z",feed.get(0).videoId);
        org.junit.Assert.assertEquals("a",feed.get(1).videoId);
        org.junit.Assert.assertEquals("b",feed.get(2).videoId);
    }

    private Video clip(String id) {
        Video video = Video.from(id);
        video.isShorts = true;
        return video;
    }

    @Test public void mixedFeedSkipsRegularAndUpcomingVideos() {
        Video first = clip("one"), second = clip("two"), upcoming = clip("upcoming");
        upcoming.isUpcoming = true;
        VideoGroup feed = VideoGroup.from(Arrays.asList(first,Video.from("regular"),upcoming,second));
        feed.setType(MediaGroup.TYPE_HOME);
        assertSame(second,VideoLoaderController.adjacentShort(first,true));
        assertSame(first,VideoLoaderController.adjacentShort(second,false));
        assertNull(VideoLoaderController.adjacentShort(first,false));
        assertNull(VideoLoaderController.adjacentShort(second,true));
    }

    @Test public void shortsFeedDoesNotNeedIndividualFlags() {
        Video first = Video.from("first"), last = Video.from("last");
        VideoGroup feed = VideoGroup.from(Arrays.asList(first,last));
        feed.setType(MediaGroup.TYPE_SHORTS);
        assertSame(last,VideoLoaderController.adjacentShort(first,true));
        assertSame(first,VideoLoaderController.adjacentShort(last,false));
    }

    @Test public void windowPrioritizesTwoPlayableShortsAndKeepsPrevious() {
        Video first = clip("a"), current = clip("b"), upcoming = clip("live");
        upcoming.isUpcoming = true;
        VideoGroup feed = VideoGroup.from(Arrays.asList(first,current,Video.from("regular"),
                upcoming,clip("c"),clip("d"),clip("e")));
        feed.setType(MediaGroup.TYPE_HOME);
        assertEquals(Arrays.asList("c","d","a"), VideoLoaderController.shortWindow(current));
    }

    @Test public void quickFlicksNeedLessDistanceButJitterNeverAdvances() {
        assertTrue(com.liskovsoft.smartyoutubetv2.common.app.presenters.ShortsPolicy.commitSwipe(32,32,1));
        assertFalse(com.liskovsoft.smartyoutubetv2.common.app.presenters.ShortsPolicy.commitSwipe(32,220,1));
        assertTrue(com.liskovsoft.smartyoutubetv2.common.app.presenters.ShortsPolicy.commitSwipe(60,300,1));
        assertFalse(com.liskovsoft.smartyoutubetv2.common.app.presenters.ShortsPolicy.commitSwipe(9,5,2));
    }

    @Test public void standaloneHasNoSourceNeighbor() {
        assertNull(VideoLoaderController.adjacentShort(clip("single"),true));
    }
}
