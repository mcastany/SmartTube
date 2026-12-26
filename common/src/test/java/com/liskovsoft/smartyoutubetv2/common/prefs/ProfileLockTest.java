package com.liskovsoft.smartyoutubetv2.common.prefs;

import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class ProfileLockTest {
    private Account account(String name,String email) {
        return new Account() {
            public int getId() { return 0; }
            public String getName() { return name; }
            public String getEmail() { return email; }
            public String getAvatarImageUrl() { return null; }
            public boolean isSelected() { return true; }
            public boolean isEmpty() { return false; }
        };
    }

    private static class Profiles implements AccountsData.Accounts {
        final java.util.List<Account> list = new java.util.ArrayList<>();
        Account selected;
        public Account selected() { return selected; }
        public java.util.List<Account> all() { return list; }
    }

    @Test public void migrateDuplicateNamesAndRemoveOnlyTheSelectedLock() {
        android.content.Context context = org.robolectric.RuntimeEnvironment.getApplication();
        AppPrefs prefs = AppPrefs.instance(context);
        String legacy = com.liskovsoft.sharedutils.helpers.Helpers.mergeObj("Home","legacy-test");
        prefs.setData("accounts_data",com.liskovsoft.sharedutils.helpers.Helpers.mergeData(false,null,null,
                com.liskovsoft.sharedutils.helpers.Helpers.mergeArray(new String[]{legacy})));
        Profiles profiles = new Profiles();
        profiles.list.add(account("Home","first@example.org"));
        profiles.list.add(account("Home","second@example.org"));
        profiles.selected = profiles.list.get(0);
        AccountsData data = new AccountsData(context,profiles);
        assertTrue(data.hasAccountPassword());
        assertFalse(data.isPasswordAccepted());
        assertNull(data.request(AccountsData.Operation.CREATE));
        AccountsData.PasswordRequest unlock = data.request(AccountsData.Operation.UNLOCK);
        assertNull(unlock.prepare("incorrect"));
        assertTrue(prefs.getData("accounts_data").contains("legacy-test"));
        unlock.prepare("legacy-test").run();
        assertTrue(data.isPasswordAccepted());
        assertFalse(prefs.getData("accounts_data").contains("legacy-test"));
        profiles.selected = profiles.list.get(1);
        assertFalse(data.isPasswordAccepted());
        data = new AccountsData(context,profiles);
        assertTrue(data.hasAccountPassword());
        data.request(AccountsData.Operation.REMOVE).prepare("legacy-test").run();
        assertFalse(data.hasAccountPassword());
        profiles.selected = profiles.list.get(0);
        data = new AccountsData(context,profiles);
        assertTrue(data.hasAccountPassword());
        assertFalse(data.isPasswordAccepted());
    }

    @Test public void canceledOrStaleWorkCannotChangeAnAccount() {
        android.content.Context context = org.robolectric.RuntimeEnvironment.getApplication();
        Profiles profiles = new Profiles();
        profiles.selected = account("Sample","a@example.org");
        AccountsData data = new AccountsData(context,profiles);
        AccountsData.PasswordRequest create = data.request(AccountsData.Operation.CREATE);
        Runnable commit = create.prepare("test-only");
        assertFalse(data.hasAccountPassword());
        data.onAccountChanged(null);
        data.onAccountChanged(profiles.selected);
        assertFalse(create.current());
        commit.run();
        assertFalse(data.hasAccountPassword());
        data.request(AccountsData.Operation.CREATE).prepare("test-only").run();
        assertTrue(data.hasAccountPassword());
        data.resetPasswordAcceptance();
        Runnable accept = data.request(AccountsData.Operation.UNLOCK).prepare("test-only");
        profiles.selected = account("Sample","b@example.org");
        accept.run();
        assertFalse(data.hasAccountPassword());
        profiles.selected = account("Sample","a@example.org");
        assertFalse(data.isPasswordAccepted());
        profiles.selected = null;
        assertNull(data.request(AccountsData.Operation.CREATE));
    }

    @Test public void pageIdentifiersSeparateChannelsSharingEmail() {
        Account a = new com.liskovsoft.googlecommon.service.oauth.YouTubeAccount() {
            @Override public String getPageIdToken() { return "one"; }
            @Override public String getEmail() { return "shared@example.org"; }
        };
        Account b = new com.liskovsoft.googlecommon.service.oauth.YouTubeAccount() {
            @Override public String getPageIdToken() { return "two"; }
            @Override public String getEmail() { return "shared@example.org"; }
        };
        assertNotEquals(ProfileLock.owner(a),ProfileLock.owner(b));
        assertEquals(ProfileLock.owner(account("Home",null)),ProfileLock.owner(account("Home",null)));
        assertNotEquals(ProfileLock.owner(account("Home",null)),ProfileLock.owner(account("Work",null)));
    }

    @Test public void renameDoesNotRemoveLockOrJoinUnrelatedAccounts() {
        assertNull(ProfileLock.owner(null));
        String owner = ProfileLock.owner(account("Home","a@example.org"));
        assertEquals(owner,ProfileLock.owner(account("Renamed","a@example.org")));
        assertNotEquals(owner,ProfileLock.owner(account("Home","b@example.org")));
        assertFalse(owner.contains("@"));
    }

    @Test public void saltAndVerifyIncludingNonAscii() {
        String verifier = ProfileLock.encode("Tést-only-93");
        assertNotEquals(verifier,ProfileLock.encode("Tést-only-93"));
        assertTrue(ProfileLock.matches(verifier,"Tést-only-93"));
        assertFalse(ProfileLock.matches(verifier,"wrong"));
        assertFalse(ProfileLock.matches("malformed","wrong"));
    }
}
