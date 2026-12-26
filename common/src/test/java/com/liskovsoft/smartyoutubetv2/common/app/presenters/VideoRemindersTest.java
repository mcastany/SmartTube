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
public class VideoRemindersTest {
    @Test public void replacedOrDeletedWorkCannotDeliver() {
        SharedPreferences prefs = RuntimeEnvironment.getApplication().getSharedPreferences("guest",0);
        prefs.edit().putString("token:first","clip").putString("id:clip","first").apply();
        assertTrue(VideoReminders.matches(prefs,"first"));
        prefs.edit().putString("token:second","clip").putString("id:clip","second").apply();
        assertFalse(VideoReminders.matches(prefs,"first"));
        assertTrue(VideoReminders.matches(prefs,"second"));
        assertFalse(VideoReminders.matches(RuntimeEnvironment.getApplication().getSharedPreferences("other",0),"second"));
        prefs.edit().remove("token:second").remove("id:clip").apply();
        assertFalse(VideoReminders.matches(prefs,"second"));
    }
}
