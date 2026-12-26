package com.liskovsoft.smartyoutubetv2.tv.ui.browse.video;

import android.os.Bundle;
import androidx.annotation.Nullable;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.interfaces.VideoGroupPresenter;

public class VideoRowsFragment extends MultipleRowsFragment {
    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (getMainFragmentAdapter().getFragmentHost() != null) {
            getMainFragmentAdapter().getFragmentHost().notifyDataReady(getMainFragmentAdapter());
        }
    }

    private PhoneFeed phoneFeed;

    @Override public android.view.View onCreateView(android.view.LayoutInflater inflater,
            android.view.ViewGroup container, Bundle state) {
        android.view.View grid = super.onCreateView(inflater,container,state);
        if (!com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.phone(requireContext())) return grid;
        android.widget.FrameLayout frame = new android.widget.FrameLayout(requireContext());
        frame.addView(grid,-1,-1);
        phoneFeed = new PhoneFeed(requireContext(),getAdapter());
        phoneFeed.setVisibility(android.view.View.GONE);
        frame.addView(phoneFeed,-1,-1);
        return frame;
    }

    public void phoneHome(boolean home) {
        if (phoneFeed == null || getVerticalGridView() == null) return;
        boolean show = home && getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT;
        int top = Math.max(getVerticalGridView().getPaddingTop(),Math.round(70*getResources().getDisplayMetrics().density));
        if (phoneFeed.getPaddingTop() != top) phoneFeed.setPadding(0,top,0,0);
        phoneFeed.setVisibility(show ? android.view.View.VISIBLE : android.view.View.GONE);
        getVerticalGridView().setVisibility(show ? android.view.View.INVISIBLE : android.view.View.VISIBLE);
    }

    @Override public void onDestroyView() {
        phoneFeed = null;
        super.onDestroyView();
    }

    @Override
    protected VideoGroupPresenter getMainPresenter() {
        return BrowsePresenter.instance(getContext());
    }

    @Override
    public void setExpand(boolean expand) {
        // force expand by default
        super.setExpand(true);
    }
}
