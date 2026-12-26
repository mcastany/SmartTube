package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.SharedPreferences;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class ChannelPlaybackTest {
    private final ChannelPlayback rule = new ChannelPlayback(720,150,30,1);

    @Test public void introOnlyOnFreshLongVideos() {
        assertEquals(30000,rule.introPosition(105000,250,false,false,false));
        assertEquals(0,rule.introPosition(105000,0,true,false,false));
        assertEquals(0,rule.introPosition(105000,15000,false,false,false));
        assertEquals(0,rule.introPosition(105000,0,false,true,false));
        assertEquals(0,rule.introPosition(105000,0,false,false,true));
        assertEquals(0,rule.introPosition(35000,0,false,false,false));
        assertEquals(0,rule.introPosition(-1,0,false,false,false));
    }

    @Test public void overridesAreScopedAndResettable() {
        SharedPreferences prefs = RuntimeEnvironment.getApplication().getSharedPreferences("rules",0);
        rule.save(prefs,"channel","Test");
        ChannelPlayback loaded = ChannelPlayback.load(prefs,"channel");
        assertEquals(150,loaded.speed);
        assertEquals(720,loaded.height);
        assertEquals(30,loaded.intro);
        assertTrue(loaded.normalize(false));
        assertFalse(new ChannelPlayback(0,0,0,2).normalize(true));
        assertSame(ChannelPlayback.NONE,ChannelPlayback.load(prefs,"other"));
        assertEquals(1,ChannelPlayback.channels(prefs).size());
        ChannelPlayback.NONE.save(prefs,"channel","Test");
        assertTrue(prefs.getAll().isEmpty());
        assertTrue(ChannelPlayback.load(prefs,"channel").normalize(true));
    }
}
