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
    private final boolean retryHome;

    public CategoryEmptyError(Context context, @Nullable Throwable error) {
        this(context, error, false);
    }

    public CategoryEmptyError(Context context, @Nullable Throwable error, boolean retryHome) {
        this.retryHome = retryHome;
        mContext = context;
        mError = error;
    }

    @Override
    public void onAction() {
        if (retryHome) {
            BrowsePresenter.instance(mContext).refresh(false);
        } else if (OfflineVideos.disconnected(mContext)) {
            BrowsePresenter.instance(mContext).selectSection(OfflineVideos.SECTION);
        } else {
            YTSignInPresenter.instance(mContext).start();
        }
    }

    @Override
    public String getMessage() {
        if (retryHome) return mContext.getString(R.string.tablet_offline);
        return OfflineVideos.disconnected(mContext) ? mContext.getString(R.string.tablet_offline) :
                mContext.getString(R.string.msg_cant_load_content);
    }

    @Override
    public String getActionText() {
        if (retryHome) return mContext.getString(R.string.tablet_retry);
        if (OfflineVideos.disconnected(mContext)) return mContext.getString(R.string.pad_open_downloads);
        return mError != null && Helpers.startsWith(mError.getMessage(), "AuthError") ? mContext.getString(R.string.action_signin) : null;
    }
}
