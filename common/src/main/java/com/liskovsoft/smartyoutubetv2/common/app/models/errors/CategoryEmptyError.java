package com.liskovsoft.smartyoutubetv2.common.app.models.errors;

import android.content.Context;

import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.YTSignInPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;

public class CategoryEmptyError implements ErrorFragmentData {
    private final Context mContext;
    private final Throwable mError;

    public CategoryEmptyError(Context context, @Nullable Throwable error) {
        mContext = context;
        mError = error;
    }

    @Override
    public void onAction() {
        if (OfflineVideos.disconnected(mContext)) {
            BrowsePresenter.instance(mContext).selectSection(OfflineVideos.SECTION);
        } else {
            YTSignInPresenter.instance(mContext).start();
        }
    }

    @Override
    public String getMessage() {
        return OfflineVideos.disconnected(mContext) ? "You’re offline" :
                mContext.getString(R.string.msg_cant_load_content);
    }

    @Override
    public String getActionText() {
        if (OfflineVideos.disconnected(mContext)) return "Open Downloads";
        return mError != null && Helpers.startsWith(mError.getMessage(), "AuthError") ? mContext.getString(R.string.action_signin) : null;
    }
}
