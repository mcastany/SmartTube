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

    private android.os.Bundle homeState;
    private androidx.recyclerview.widget.RecyclerView boundGrid;
    private final androidx.recyclerview.widget.RecyclerView.OnScrollListener homeListener=
            new androidx.recyclerview.widget.RecyclerView.OnScrollListener(){
        @Override public void onScrolled(androidx.recyclerview.widget.RecyclerView view,int dx,int dy){
            if(homeState==null || dy==0 || !view.isShown() || view.getChildCount()==0)return;
            int pos=view.getChildAdapterPosition(view.getChildAt(0));
            if(pos>=0)homeState.putInt("row",pos);
        }
    };
    public void bindHome(android.os.Bundle state){
        if(getVerticalGridView()==null)return;
        if(boundGrid!=getVerticalGridView()){
            boundGrid=getVerticalGridView();
            boundGrid.addOnScrollListener(homeListener);
        }
        if(homeState!=state && state!=null && state.containsKey("row"))setPosition(state.getInt("row"));
        homeState=state;
        if(phoneFeed!=null)phoneFeed.bindHome(state);
    }
    private PhoneFeed phoneFeed;
    private android.widget.Button recovery;
    private boolean waiting;
    private final Runnable offerRetry = () -> {
        if (recovery == null || !isAdded() || !isEmpty()) return;
        recovery.setText(com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.disconnected(requireContext())
                ? com.liskovsoft.smartyoutubetv2.tv.R.string.tablet_offline
                : com.liskovsoft.smartyoutubetv2.tv.R.string.touch_home_missing);
        recovery.setEnabled(true);
    };

    private void waitForHome() {
        waiting = true;
        recovery.setVisibility(android.view.View.VISIBLE);
        recovery.setText(com.liskovsoft.smartyoutubetv2.tv.R.string.loading);
        recovery.setEnabled(false);
        recovery.removeCallbacks(offerRetry);
        recovery.postDelayed(offerRetry,2500);
    }

    @Override public android.view.View onCreateView(android.view.LayoutInflater inflater,
            android.view.ViewGroup container, Bundle state) {
        android.view.View grid = super.onCreateView(inflater,container,state);
        if (!com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.phone(requireContext())) return grid;
        android.widget.FrameLayout frame = new android.widget.FrameLayout(requireContext());
        frame.addView(grid,-1,-1);
        phoneFeed = new PhoneFeed(requireContext(),getAdapter());
        phoneFeed.setVisibility(android.view.View.GONE);
        frame.addView(phoneFeed,-1,-1);
        recovery = new android.widget.Button(requireContext());
        recovery.setVisibility(android.view.View.GONE);
        recovery.setAllCaps(false);
        recovery.setOnClickListener(v -> {
            waitForHome();
            BrowsePresenter.instance(requireContext()).refresh(false);
        });
        frame.addView(recovery,new android.widget.FrameLayout.LayoutParams(-2,-2,android.view.Gravity.CENTER));
        return frame;
    }

    public boolean onlyResume() {
        if (getAdapter() == null || getAdapter().size() != 1 || !isAdded()) return false;
        Object row = getAdapter().get(0);
        if (!(row instanceof androidx.leanback.widget.ListRow)) return false;
        androidx.leanback.widget.HeaderItem header = ((androidx.leanback.widget.ListRow)row).getHeaderItem();
        return header != null && getString(com.liskovsoft.smartyoutubetv2.tv.R.string.tablet_continue).equals(header.getName());
    }

    public void phoneHome(boolean home) {
        if (phoneFeed == null || getVerticalGridView() == null) return;
        if (home && isEmpty()) {
            if (!waiting) waitForHome();
        } else if (waiting) {
            waiting = false;
            recovery.removeCallbacks(offerRetry);
            recovery.setVisibility(android.view.View.GONE);
        }
        boolean show = home && getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT;
        int top = Math.max(getVerticalGridView().getPaddingTop(),Math.round(70*getResources().getDisplayMetrics().density));
        if (phoneFeed.getPaddingTop() != top) phoneFeed.setPadding(0,top,0,0);
        phoneFeed.setVisibility(show ? android.view.View.VISIBLE : android.view.View.GONE);
        getVerticalGridView().setVisibility(show ? android.view.View.INVISIBLE : android.view.View.VISIBLE);
    }

    @Override public void onDestroyView() {
        if (recovery != null) recovery.removeCallbacks(offerRetry);
        waiting = false;
        recovery = null;
        if(boundGrid!=null)boundGrid.removeOnScrollListener(homeListener);
        boundGrid=null;
        homeState=null;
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
