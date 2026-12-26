package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;
import java.io.File;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowEnvironment;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class DownloadLibrariesTest {
    private static final String NAME = "clip.mp4";

    @Test public void existingInternalDownloadCanBeAddedAfterDestinationChanges() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        for (File root : c.getExternalFilesDirs(null)) ShadowEnvironment.setExternalStorageState(root,Environment.MEDIA_MOUNTED);
        File original = new File(DownloadStorage.roots(c).get(0),NAME);
        assertTrue(original.createNewFile());
        assertTrue(DownloadStorage.choose(c,DownloadStorage.roots(c).get(1)));
        assertFalse(DownloadLibraries.visible(c,NAME,"alice"));
        assertTrue(OfflineVideos.reuse(c,NAME,"alice"));
        assertTrue(DownloadLibraries.visible(c,NAME,"alice"));
        assertTrue(DownloadLibraries.shared(c,NAME));
        assertEquals(original,DownloadStorage.file(c,NAME));
        assertFalse(new File(DownloadStorage.selected(c),NAME).exists());
        assertFalse(OfflineVideos.reuse(c,"missing.mp4","alice"));
    }

    @Test public void removingSharedEntryPreservesPersonalFileAndPosition() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        File original = new File(DownloadStorage.roots(c).get(0),NAME);
        assertTrue(original.createNewFile());
        DownloadLibraries.claim(c,NAME,"alice",true);
        SharedPreferences mine = DownloadLibraries.state(c,"alice");
        mine.edit().putInt(NAME+".position",8000).putBoolean(NAME+".keep",true).apply();
        DownloadLibraries.state(c,DownloadLibraries.SHARED).edit().putInt(NAME+".position",1000).apply();
        OfflineVideos.Card card = (OfflineVideos.Card)OfflineVideos.library(c).get(0);
        card.remove(c);
        assertTrue(original.isFile());
        assertFalse(OfflineVideos.saved(c,"clip"));
        assertTrue(OfflineVideos.library(c).isEmpty());
        assertEquals(8000,mine.getInt(NAME+".position",0));
        assertTrue(mine.getBoolean(NAME+".keep",false));
        assertFalse(DownloadLibraries.visible(c,NAME,"bob"));
        assertTrue(DownloadLibraries.visible(c,NAME,"alice"));
        assertFalse(DownloadLibraries.state(c,DownloadLibraries.SHARED).contains(NAME+".position"));
    }

    @Test public void personalDownloadsAreHiddenFromSharedLibrary() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        assertTrue(new File(DownloadStorage.roots(c).get(0),NAME).createNewFile());
        DownloadLibraries.claim(c,NAME,"alice",false);
        assertFalse(OfflineVideos.hasLibrary(c));
        assertFalse(OfflineVideos.hasSavedVideos(c));
        assertFalse(OfflineVideos.saved(c,"clip"));
        assertFalse(DownloadLibraries.shared(c,NAME));
    }
}
