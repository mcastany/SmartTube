package com.liskovsoft.smartyoutubetv2.common.app.models.errors;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.YTSignInPresenter;

public class SignInError implements ErrorFragmentData {
    private final Context mContext;

    public SignInError(Context context) {
        mContext = context;
    }

    @Override
    public void onAction() {
        if (hasSavedAccounts()) {
            com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.AccountSettingsPresenter.instance(mContext).show();
        } else {
            YTSignInPresenter.instance(mContext).start();
        }
    }

    private boolean hasSavedAccounts() {
        if (!"app.smarttube.fdroid".equals(mContext.getPackageName())) return false;
        java.util.List<?> accounts = com.liskovsoft.youtubeapi.service.YouTubeServiceManager.instance()
                .getSignInService().getAccounts();
        return accounts != null && !accounts.isEmpty();
    }

    @Override
    public String getMessage() {
        return mContext.getString(R.string.library_signin_to_show_more);
    }

    @Override
    public String getActionText() {
        return mContext.getString(hasSavedAccounts() ? R.string.dialog_account_list :
                "app.smarttube.fdroid".equals(mContext.getPackageName()) ? R.string.pad_sign_in : R.string.action_signin);
    }
}
