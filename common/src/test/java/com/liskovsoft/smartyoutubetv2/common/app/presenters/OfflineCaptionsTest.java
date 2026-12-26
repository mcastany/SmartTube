package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class OfflineCaptionsTest {
    private final List<String> codes = Arrays.asList("pt-BR","en-US","es","en-GB","fr");
    @Test public void prioritizesUserOrderAndLimitsToThreeDistinctTracks() {
        assertEquals(Arrays.asList(2,1,0),OfflineCaptions.choose(codes,"es,en,en,pt,fr","fr"));
    }
    @Test public void automaticUsesDeviceOrFirstAvailable() {
        assertEquals(Arrays.asList(1),OfflineCaptions.choose(codes,"","en"));
        assertEquals(Arrays.asList(0),OfflineCaptions.choose(codes,"","de"));
    }
    @Test public void unsupportedAndDisabledNeverFetchUnwantedLanguages() {
        assertTrue(OfflineCaptions.choose(codes,"off","en").isEmpty());
        assertTrue(OfflineCaptions.choose(codes,"de","en").isEmpty());
        assertTrue(OfflineCaptions.choose(Collections.emptyList(),"","en").isEmpty());
    }
}
