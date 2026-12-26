package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class LocalHistoryTest {
    @Test public void consentRestrictionAndRemoval() {
        Context c = RuntimeEnvironment.getApplication();
        LocalHistory.record(c,"A","No consent",false);
        LocalHistory.enabled(c,true);
        LocalHistory.record(c,"B","Private",true);
        LocalHistory.record(c,"../path","Invalid",false);
        assertTrue(LocalHistory.entries(c,null).isEmpty());
        LocalHistory.record(c,"C","First",false);
        LocalHistory.record(c,"D","Second",false);
        LocalHistory.record(c,"C","Updated",false);
        assertEquals(2,LocalHistory.entries(c,null).size());
        assertEquals("Updated",LocalHistory.entries(c,null).get(0).title);
        LocalHistory.remove(c,LocalHistory.entries(c,null).get(0));
        assertEquals("D",LocalHistory.entries(c,null).get(0).id);
        LocalHistory.enabled(c,false);
        LocalHistory.clear(c);
        assertTrue(LocalHistory.entries(c,null).isEmpty());
    }
}
