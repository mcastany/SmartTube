package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class ChannelChoicesTest {
    @Test public void disambiguatesSameNameWithoutChangingSavedName() {
        ChannelChoices choices = new ChannelChoices();
        choices.add("second","News");
        choices.add("first","news");
        choices.add("first",null);
        choices.add("sport","Sport");
        assertEquals(Arrays.asList("first","second","sport"),choices.sortedKeys());
        assertArrayEquals(new String[]{"news · first","News · second","Sport"},choices.labels(choices.sortedKeys()));
        assertEquals("news",choices.name("first"));
    }

    @Test public void missingMetadataRetainsPriorMembershipAndStableFallback() {
        ChannelChoices choices = new ChannelChoices();
        choices.add("old","Previously loaded");
        choices.add("old","");
        choices.add(null,"unknown");
        choices.add("new",null);
        choices.add("name","name");
        assertEquals(Arrays.asList("name","new","old"),choices.sortedKeys());
        assertArrayEquals(new String[]{"name","new","Previously loaded"},choices.labels(choices.sortedKeys()));
    }
}
