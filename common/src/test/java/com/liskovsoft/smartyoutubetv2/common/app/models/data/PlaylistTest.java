package com.liskovsoft.smartyoutubetv2.common.app.models.data;

import android.os.Looper;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class PlaylistTest {
    @Test public void visibleCopiesRefreshAfterQueueChangesAndDetach() {
        Playlist queue = Playlist.instance();
        queue.clear();
        Video playing = Video.from("playing");
        Video next = Video.from("next");
        AtomicInteger updates = new AtomicInteger();
        Runnable one = updates::incrementAndGet;
        Runnable two = updates::incrementAndGet;
        queue.observe(one);
        queue.observe(two);
        try {
            queue.setCurrent(playing);
            queue.add(next);
            queue.add(Video.from("next"));
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(2,updates.get());
            assertEquals(playing,queue.getCurrent());
            assertTrue(queue.containsAfterCurrent(Video.from("next")));
            queue.unobserve(two);
            queue.remove(next);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(3,updates.get());
            assertFalse(queue.containsAfterCurrent(next));
            queue.replaceUpcoming(Arrays.asList(next,playing));
            assertEquals(next,queue.getNext());
        } finally {
            queue.unobserve(one);
            queue.unobserve(two);
            queue.clear();
        }
    }

    @Test public void capacityDoesNotEvictCurrentOrPlayNext() {
        Playlist queue = Playlist.instance();
        queue.clear();
        Video playing = Video.from("playing");
        Video next = Video.from("first");
        queue.setCurrent(playing);
        for (int i=0;i<320;i++) queue.add(Video.from("queued"+i));
        queue.next(next);
        assertEquals(playing,queue.getCurrent());
        assertEquals(next,queue.getNext());
        assertTrue(queue.getAll().size() <= 300);
        queue.clear();
    }
}
