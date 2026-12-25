package com.liskovsoft.smartyoutubetv2.tv.ui.browse.dialog;

import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.view.Gravity;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.BrowseActivity;
import com.liskovsoft.smartyoutubetv2.tv.util.TabletUi;
import android.os.Handler;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.leanback.app.BrowseSupportFragment;
import androidx.leanback.app.BrowseSupportFragment.MainFragmentAdapter;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.app.models.errors.CategoryEmptyError;
import com.liskovsoft.smartyoutubetv2.common.app.models.errors.ErrorFragmentData;
import com.liskovsoft.smartyoutubetv2.common.app.models.errors.SignInError;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.mod.fragments.ErrorSupportFragment;

public class ErrorDialogFragment extends ErrorSupportFragment implements BrowseSupportFragment.MainFragmentAdapterProvider {
    private static final boolean TRANSLUCENT = true;
    private static final int TIMER_DELAY = 1000;
    // Override style value 'lb_error_message_max_lines'
    private static final int NORMAL_MAX_LINES = 7;
    private static final int EXPANDED_MAX_LINES = 15;

    private final Handler mHandler = new Handler();
    private final ErrorFragmentData mDialogData;
    private final MainFragmentAdapter<Fragment> mMainFragmentAdapter =
            new MainFragmentAdapter<Fragment>(this) {
                @Override
                public void setEntranceTransitionState(boolean state) {
                    //setEntranceTransitionState(state);
                }
            };

    public ErrorDialogFragment() {
        // "could not find Fragment constructor" fix
        this(null);
    }

    public ErrorDialogFragment(ErrorFragmentData dialogData) {
        mDialogData = dialogData;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    }

    @Override
    public void onStart() {
        super.onStart();

        setDialogContent();
    }

    @Override public View onCreateView(android.view.LayoutInflater inflater, android.view.ViewGroup container, Bundle state) {
        if (mDialogData instanceof CategoryEmptyError && getActivity() instanceof BrowseActivity
                && TabletUi.enabled(requireContext()) && getString(R.string.tablet_retry).equals(mDialogData.getActionText())) {
            BrowseActivity host = (BrowseActivity)getActivity();
            int unit = Math.round(8 * getResources().getDisplayMetrics().density);
            ScrollView scroll = new ScrollView(host);
            scroll.setFillViewport(true);
            LinearLayout body = new LinearLayout(host);
            body.setGravity(Gravity.CENTER);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(unit*3,unit*9,unit*3,unit*3);
            scroll.addView(body);
            TextView detail = new TextView(host);
            detail.setText(mDialogData.getMessage());
            detail.setGravity(Gravity.CENTER);
            detail.setTextSize(18);
            detail.setPadding(0,0,0,unit*2);
            body.addView(detail);
            action(body,getString(R.string.tablet_retry),mDialogData::onAction,true,unit);
            if (com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.used(host) > 0) {
                action(body,getString(R.string.pad_open_downloads),() -> BrowsePresenter.instance(host)
                        .selectSection(com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.SECTION),false,unit);
            }
            return scroll;
        }
        if (mDialogData instanceof SignInError && getActivity() instanceof BrowseActivity && TabletUi.enabled(requireContext())) {
            BrowsePresenter presenter = BrowsePresenter.instance(requireContext());
            boolean home = presenter.isHomeSection();
            int section = presenter.getCurrentSection() == null ? -1 : presenter.getCurrentSection().getId();
            if (home || section == MediaGroup.TYPE_SUBSCRIPTIONS || section == MediaGroup.TYPE_USER_PLAYLISTS) {
                return guestPage((BrowseActivity) getActivity(), home, section == MediaGroup.TYPE_USER_PLAYLISTS);
            }
        }
        return super.onCreateView(inflater, container, state);
    }

    private View guestPage(BrowseActivity host, boolean home, boolean playlists) {
        int unit = Math.round(8 * getResources().getDisplayMetrics().density);
        ScrollView scroll = new ScrollView(host);
        scroll.setFillViewport(true);
        LinearLayout body = new LinearLayout(host);
        body.setGravity(Gravity.CENTER);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(unit * 3, unit * 10, unit * 3, unit * 3);
        scroll.addView(body);
        TextView title = new TextView(host);
        title.setGravity(Gravity.CENTER);
        title.setText(home ? R.string.pad_discover : playlists ? R.string.header_playlists : R.string.pad_follow);
        title.setTextSize(24);
        title.setTextColor(0xffffffff);
        body.addView(title);
        TextView detail = new TextView(host);
        detail.setText(home ? R.string.pad_guest_home : playlists ? R.string.pad_guest_lists : R.string.pad_guest_subs);
        detail.setTextSize(16);
        detail.setGravity(Gravity.CENTER);
        detail.setTextColor(0xffc7c7cd);
        detail.setPadding(0, unit, 0, unit * 2);
        body.addView(detail);
        if (home) {
            action(body, getString(R.string.pad_find), host::findVideos, true, unit);
            action(body, getString(R.string.pad_explore), host::explore, false, unit);
        }
        else if (playlists) action(body, getString(R.string.pad_lists),
                () -> com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlayerPanel.library(host), false, unit);
        else action(body, getString(R.string.pad_channels), host::findVideos, false, unit);
        action(body, mDialogData.getActionText(), mDialogData::onAction, !home, unit);
        return scroll;
    }

    private void action(LinearLayout parent, String label, Runnable handler, boolean primary, int unit) {
        Button button = new Button(parent.getContext());
        button.setAllCaps(false);
        button.setText(label);
        button.setTextSize(16);
        button.setTextColor(primary ? 0xff241210 : 0xffffffff);
        button.setPadding(unit * 3, 0, unit * 3, 0);
        button.setMinWidth(unit * 24);
        button.setMinHeight(unit * 6);
        android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
        pill.setColor(primary ? 0xffff8279 : 0xff27272d);
        pill.setCornerRadius(unit * 3);
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33ffffff), pill, null));
        button.setOnClickListener(v -> handler.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = unit;
        parent.addView(button, lp);
    }

    private void setDialogContent() {
        if (getView() instanceof ScrollView) return;
        if (mDialogData == null || getActivity() == null) {
            return;
        }

        if (mDialogData instanceof CategoryEmptyError || mDialogData instanceof SignInError) {
            setImageDrawable(ContextCompat.getDrawable(getActivity(), R.drawable.lb_ic_sad_cloud));
        }

        setMessage(mDialogData.getMessage());

        TextView mTextView = (TextView) Helpers.getField(this, "mTextView");
        ImageView mImageView = (ImageView) Helpers.getField(this, "mImageView");
        if (mTextView != null && mImageView != null) {
            mTextView.setMaxLines(mImageView.getVisibility() == View.GONE ? EXPANDED_MAX_LINES : NORMAL_MAX_LINES);
        }

        if (mDialogData.getActionText() != null) {
            setButtonText(mDialogData.getActionText());
            setButtonClickListener(v -> mDialogData.onAction());
        } else {
            Button mButton = (Button) Helpers.getField(this, "mButton");

            if (mButton != null) {
                mButton.setVisibility(View.GONE);
            }
        }
    }

    @Override
    public MainFragmentAdapter<Fragment> getMainFragmentAdapter() {
        return mMainFragmentAdapter;
    }
}
