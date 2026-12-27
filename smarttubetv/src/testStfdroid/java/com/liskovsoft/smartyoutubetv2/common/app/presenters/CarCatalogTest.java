package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import org.junit.Test;
import static org.junit.Assert.*;

public class CarCatalogTest {
    @Test public void newestPlaybackWinsIncludingOfflineCompletionAndLegacyRecords() {
        assertTrue(CarCatalog.preferFile(0,0,0));
        assertFalse(CarCatalog.preferFile(300,100,200));
        assertTrue(CarCatalog.preferFile(300,400,0));
        assertTrue(CarCatalog.preferFile(300,0,400));
    }

    @Test public void stableSelectionsAreScopedToOneAccountAndLibrary() {
        String token = CarSelections.key("a/shared","id");
        assertEquals(token,CarSelections.key("a/shared","id"));
        assertNotEquals(token,CarSelections.key("b/shared","id"));
        assertNotEquals(token,CarSelections.key("a/personal","id"));
        assertNotEquals(token,CarSelections.key("a/shared","other"));
    }

    @Test public void exactTitleBeatsPartialDownload() {
        assertTrue(CarCatalog.matchRank("ANDROID","android") < CarCatalog.matchRank("Android news","android"));
        assertTrue(CarCatalog.matchRank("Android news","android") < CarCatalog.matchRank("All about Android","android"));
    }

    @Test public void prioritizesLocalAudioWhenLinkIsWeakOrUnvalidated() {
        assertTrue(CarCatalog.preferDownloads(false, 5000));
        assertTrue(CarCatalog.preferDownloads(true, 128));
        assertFalse(CarCatalog.preferDownloads(true, 0));
        assertFalse(CarCatalog.preferDownloads(true, 512));
    }

    @Test public void recognizesChannelRequestsWithoutRewritingOrdinarySearch() {
        assertEquals("Android Developers", CarCatalog.latestChannel("Play the latest episode from Android Developers"));
        assertEquals("Ruta libre", CarCatalog.latestChannel("Reproducí el último episodio de Ruta libre"));
        assertNull(CarCatalog.latestChannel("Latest news"));
        assertNull(CarCatalog.latestChannel("podcast"));
    }

    @Test public void favorsSpokenAudioAndMusicOverVisualResults() {
        assertEquals(2, CarCatalog.listeningScore("Entrevista con Ana", false, 120000));
        assertEquals(2, CarCatalog.listeningScore("Música clásica", false, 120000));
        assertEquals(1, CarCatalog.listeningScore("Long feature", false, 1800000));
        assertEquals(-1, CarCatalog.listeningScore("Podcast shorts", true, 60000));
        assertEquals(-1, CarCatalog.listeningScore("Gameplay episode", false, 3600000));
    }

    @Test public void readsElapsedTimesStoredByDownloads() {
        assertEquals(105000, CarCatalog.parseDuration("01:45"));
        assertEquals(7310000, CarCatalog.parseDuration("2:01:50"));
        assertEquals(0, CarCatalog.parseDuration("2:99"));
        assertEquals(0, CarCatalog.parseDuration(""));
    }
}
