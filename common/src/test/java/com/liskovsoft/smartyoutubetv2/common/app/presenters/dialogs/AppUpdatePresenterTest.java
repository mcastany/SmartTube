package com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs;

import android.content.Context;
import com.liskovsoft.sharedutils.helpers.AppInfoHelpers;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class AppUpdatePresenterTest {
    @Test public void dismissOnlyHidesTheBannerAndOldBuildsDoNotOfferInstallation() {
        Context host = RuntimeEnvironment.getApplication();
        int build = AppInfoHelpers.getAppVersionCode(host);
        AppUpdatePresenter.updatePrefs(host).edit().putInt(AppUpdatePresenter.UPDATE_READY, build)
                .putString("available_version", "33.3.0").apply();
        assertEquals("33.3.0", AppUpdatePresenter.availableVersion(host));
        AppUpdatePresenter.dismiss(host, "33.3.0");
        assertEquals("", AppUpdatePresenter.availableVersion(host));
        assertEquals("33.3.0", AppUpdatePresenter.readyVersion(host));
        AppUpdatePresenter.updatePrefs(host).edit().putInt(AppUpdatePresenter.UPDATE_READY, build - 1).apply();
        assertEquals("", AppUpdatePresenter.readyVersion(host));
    }
}
