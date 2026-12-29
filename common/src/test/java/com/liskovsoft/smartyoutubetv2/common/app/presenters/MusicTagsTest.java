package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import org.junit.Test;
import static org.junit.Assert.*;

public class MusicTagsTest {
    @Test public void explicitCreditsAndReleaseDate() {
        MusicTags tags = new MusicTags("Demo","Label - Topic","Music",
                "Provided to YouTube by Test\n\nDemo · Luna · Sol\n\nOrbit\n\nReleased on: 2018-10-10",
                "","","","2024-01-02","test");
        assertEquals("Luna, Sol",tags.artist);
        assertEquals("Orbit",tags.album);
        assertEquals("2018",tags.year);
    }

    @Test public void structuredAlbumTakesPriority() {
        MusicTags tags = new MusicTags("Demo","Luna - Topic","Music",
                "Provided to YouTube by Test\n\nDemo · Luna\n\nOther",
                "Luna - Topic • Orbit • 123 views • 2022","123 views","2022","","test");
        assertEquals("Orbit",tags.album);
        assertEquals("Luna",tags.artist);
    }

    @Test public void preserveNonMusicalTitlesAndVersions() {
        MusicTags talk = new MusicTags("News - Episode 1","Channel","News","",
                "Channel • 123 views • yesterday","123 views","yesterday","","a");
        assertEquals("News - Episode 1",talk.title);
        assertEquals("",talk.album);
        MusicTags music = new MusicTags("Luna - Demo (Remix) [Official Audio]","Label","Music","","","","","","b");
        assertEquals("Demo (Remix)",music.title);
        assertEquals("Luna",music.artist);
    }
}
