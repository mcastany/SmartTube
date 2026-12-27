package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.State;
import java.io.File;
import java.util.Collections;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = android.app.Application.class)
public class CarRecoveryTest {
    @Test public void persistedProgressKeepsPlaybackTime() {
        State saved = new State(Video.from("sample"),35000,120000,1.25f);
        State restored = State.from(saved.toString());
        assertEquals(saved.timestamp,restored.timestamp);
        assertEquals(35000,restored.positionMs);
        assertEquals(0,State.from("sample&si;35000&si;120000&si;1.0").timestamp);
    }

    @Test public void oldLocalTrackSurvivesFilteringAndServiceRestart() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        OfflineVideos.localOnly(context,true);
        CarCatalog catalog = new CarCatalog(context);
        String owner = catalog.scope();
        assertNotNull(owner);
        CarCatalog.Page resume = new CarCatalog.Page();
        for (int i=0;i<=CarCatalog.LIMIT;i++) resume.add(Video.from("episode"+i));
        String last = "episode"+CarCatalog.LIMIT;
        File file = new File(context.getDir("offline",0),last+".mp4");
        assertTrue(file.createNewFile());
        CarCatalog.Page filtered = catalog.load(CarCatalog.RESUME,null,null,resume);
        assertEquals(1,filtered.tracks.size());
        assertEquals(last,filtered.tracks.get(0).videoId);
        CarSelections.remember(context,owner,filtered);
        String token = CarSelections.key(owner,last);
        CarCatalog restarted = new CarCatalog(context);
        assertEquals(last,restarted.restore(owner,token).tracks.get(0).videoId);
        assertTrue(restarted.restore(owner+"other",token).tracks.isEmpty());
        assertTrue(file.delete());
        assertTrue(restarted.restore(owner,token).tracks.isEmpty());
    }

    @Test public void foldersCanBeBrowsedRepeatedlyPastFifty() {
        Context context = RuntimeEnvironment.getApplication();
        CarCatalog catalog = new CarCatalog(context);
        CarCatalog.Page source = new CarCatalog.Page();
        for (int i=0;i<51;i++) source.folder("list"+i,"List "+i,null);
        for (int i=0;i<2;i++) {
            CarCatalog.Page page = catalog.describe(source,"lists","owner",Collections.emptyMap());
            assertEquals(50,page.items.size());
            assertNotNull(page.more);
            assertEquals("list50",page.folders.get(50).items.get(0).getMediaId());
        }
    }
}
