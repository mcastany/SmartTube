package com.liskovsoft.smartyoutubetv2.common.prefs;

import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import org.junit.Test;
import static org.junit.Assert.*;

public class TabletAccountTest {
    private static Account account(String name, String email) {
        return new Account() {
            public int getId() { return 0; }
            public String getName() { return name; }
            public String getEmail() { return email; }
            public String getAvatarImageUrl() { return null; }
            public boolean isSelected() { return true; }
            public boolean isEmpty() { return false; }
        };
    }

    @Test public void guestAndAccountsWithDefaultIdsStaySeparate() {
        for (String key : new String[]{"tablet_local_playlists", "hidden_resume_ids"}) {
            String first = AppPrefs.tabletAccountKey(key, account("Home", "one@example.org"));
            assertNotEquals(first, AppPrefs.tabletAccountKey(key, null));
            assertNotEquals(first, AppPrefs.tabletAccountKey(key, account("Home", "two@example.org")));
            assertNotEquals(first, AppPrefs.tabletAccountKey(key, account("Work", "one@example.org")));
            assertEquals(first, AppPrefs.tabletAccountKey(key, account("Home", "one@example.org")));
            assertFalse(first.contains("Home"));
            assertFalse(first.contains("@"));
        }
    }

    @Test public void playlistAndResumeStoresAreIndependent() {
        Account profile = account("Channel", null);
        assertNotEquals(AppPrefs.tabletAccountKey("tablet_local_playlists", profile),
                AppPrefs.tabletAccountKey("hidden_resume_ids", profile));
    }
}
