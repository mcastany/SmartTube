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

    @Test public void standaloneHasNoSourceNeighbor() {
        assertNull(VideoLoaderController.adjacentShort(clip("single"),true));
    }
}
