package com.liskovsoft.smartyoutubetv2.tv.ui.browse.dialog;

import com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme;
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
import com.liskovsoft.smartyoutubetv2.common.app.presenters.DownloadLibraries;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.LocalHistory;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos;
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
            detail.setTextColor(TabletTheme.of(host).text);
            detail.setGravity(Gravity.CENTER);
            detail.setTextSize(18);
            detail.setPadding(0,0,0,unit*2);
            body.addView(detail);
            action(body,getString(R.string.tablet_retry),mDialogData::onAction,true,unit);
            action(body,getString(R.string.pad_open_downloads),() -> BrowsePresenter.instance(host)
                    .selectSection(OfflineVideos.SECTION),false,unit);
            recentDownloads(host,body,unit);
            return scroll;
        }
        if (mDialogData instanceof SignInError && getActivity() instanceof BrowseActivity && TabletUi.enabled(requireContext())) {
            BrowsePresenter presenter = BrowsePresenter.instance(requireContext());
            boolean home = presenter.isHomeSection();
            int section = presenter.getCurrentSection() == null ? -1 : presenter.getCurrentSection().getId();
            if (section == MediaGroup.TYPE_TRENDING) {
                BrowseActivity host = (BrowseActivity)getActivity();
                int unit = Math.round(8*getResources().getDisplayMetrics().density);
                ScrollView scroll = new ScrollView(host);
                scroll.setFillViewport(true);
                LinearLayout body = new LinearLayout(host);
                body.setOrientation(LinearLayout.VERTICAL);
                body.setGravity(Gravity.CENTER);
                body.setPadding(unit*3,unit*10,unit*3,unit*3);
                scroll.addView(body);
                TextView hint = new TextView(host);
                hint.setText(R.string.pad_trend_fallback);
                hint.setTextColor(TabletTheme.of(requireContext()).text);
                hint.setTextSize(18);
                hint.setGravity(Gravity.CENTER);
                body.addView(hint);
                for (int id : new int[]{R.string.header_music,R.string.header_gaming,R.string.header_sports}) {
                    String query = getString(R.string.header_trending)+" "+getString(id);
                    action(body,query,() -> com.liskovsoft.smartyoutubetv2.common.app.presenters.SearchPresenter
                            .instance(host).startSearch(query),false,unit);
                }
                action(body,getString(R.string.tablet_retry),() -> presenter.refresh(false),true,unit);
                return scroll;
            }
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
        body.setPadding(unit * 3, unit * 10, unit * 3, unit * 4);
        scroll.addView(body);
        TextView title = new TextView(host);
        title.setGravity(Gravity.CENTER);
        title.setText(home ? R.string.pad_discover : playlists ? R.string.header_playlists : R.string.pad_follow);
        title.setTextSize(24);
        title.setTextColor(TabletTheme.of(requireContext()).text);
        body.addView(title);
        TextView detail = new TextView(host);
        detail.setText(home ? R.string.pad_guest_home : playlists ? R.string.pad_guest_lists : R.string.pad_guest_subs);
        detail.setTextSize(16);
        detail.setGravity(Gravity.CENTER);
        detail.setTextColor(TabletTheme.of(requireContext()).muted);
        detail.setPadding(0, unit, 0, unit * 2);
        body.addView(detail);
        if (home) {
            action(body, getString(R.string.pad_find), host::findVideos, true, unit);
            action(body, mDialogData.getActionText(), mDialogData::onAction, false, unit);
            com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData general =
                    com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData.instance(host);
            if (!general.isChildModeEnabled()) {
                action(body,getString(R.string.pad_open_downloads),
                        () -> BrowsePresenter.instance(host).selectSection(OfflineVideos.SECTION),false,unit);
                action(body,getString(R.string.header_trending),host::trends,false,unit);
                if (general.getSettingsPassword()==null &&
                        com.liskovsoft.smartyoutubetv2.common.app.presenters.LocalHistory.allowed(host))
                    action(body,getString(R.string.pad_local_history),host::recentTitles,false,unit);
            }
        }
        else if (playlists) action(body, getString(R.string.touch_saved_here),
                () -> com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlayerPanel.library(host), false, unit);
        else action(body, getString(R.string.pad_channels), host::findVideos, false, unit);
        if (!home) action(body, mDialogData.getActionText(), mDialogData::onAction, true, unit);
        else {
            // Keep the two primary actions together and let secondary actions flow into columns.
            android.widget.GridLayout extra = new android.widget.GridLayout(host);
            while (body.getChildCount() > 4) {
                View item = body.getChildAt(4);
                body.removeView(item);
                android.widget.GridLayout.LayoutParams lp = new android.widget.GridLayout.LayoutParams();
                lp.setMargins(unit/2,unit,unit/2,0);
                lp.setGravity(Gravity.FILL_HORIZONTAL);
                extra.addView(item,lp);
            }
            body.addView(extra);
            scroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
                int width = 24*unit;
                for (int i=0;i<extra.getChildCount();i++) {
                    Button item = (Button)extra.getChildAt(i);
                    width = Math.max(width,(int)Math.ceil(item.getPaint().measureText(item.getText().toString()))+6*unit);
                }
                int cols = Math.max(1,Math.min(extra.getChildCount(),(r-l-6*unit)/(width+unit)));
                if (extra.getColumnCount() != cols) {
                    // GridLayout resolves implicit indices during measurement. Reset them before shrinking.
                    for (int i=0;i<extra.getChildCount();i++) {
                        View child = extra.getChildAt(i);
                        android.widget.GridLayout.LayoutParams params = (android.widget.GridLayout.LayoutParams)child.getLayoutParams();
                        params.columnSpec = android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED,android.widget.GridLayout.FILL);
                        params.rowSpec = android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED);
                        child.setLayoutParams(params);
                    }
                    extra.setColumnCount(cols);
                }
            });
        }
        if (home) recentDownloads(host,body,unit);
        return scroll;
    }

    private void recentDownloads(BrowseActivity host,LinearLayout body,int unit) {
        com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData settings =
                com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData.instance(host);
        if (settings.isChildModeEnabled() || settings.getSettingsPassword()!=null ||
                !com.liskovsoft.smartyoutubetv2.common.app.presenters.LocalHistory.allowed(host)) return;
        android.widget.HorizontalScrollView strip=new android.widget.HorizontalScrollView(host);
        LinearLayout row=new LinearLayout(host);
        strip.addView(row);
        String scope=DownloadLibraries.current(host), owner=LocalHistory.owner(host);
        android.content.Context app=host.getApplicationContext();
        body.addView(strip);
        int[] generation={0};
        OfflineVideos.observe(strip,()->{
            int ticket=++generation[0];
            android.os.AsyncTask.THREAD_POOL_EXECUTOR.execute(()->{
            java.util.List<OfflineVideos.Card> saved=OfflineVideos.recent(app,scope);
            host.runOnUiThread(()->{
                if(ticket!=generation[0] || !strip.isAttachedToWindow())return;
                row.removeAllViews();
                if (!isAdded() || host.isDestroyed() || getView()!=body.getParent()
                        || !scope.equals(DownloadLibraries.current(host)) || !owner.equals(LocalHistory.owner(host)) || settings.isChildModeEnabled()
                        || settings.getSettingsPassword()!=null || !LocalHistory.allowed(host)) return;
                for (OfflineVideos.Card card:saved) {
                    if (row.getChildCount()>=5) break;
                    action(row,(card.audioOnly ? "♫  " : "▶  ")+card.title,()->host.startActivity(new android.content.Intent(host,
                            com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflinePlayer.class).putExtra("file",card.key())),false,unit);
                    Button button=(Button)row.getChildAt(row.getChildCount()-1);
                    button.setMaxWidth(unit*32);
                    button.setMaxLines(2);
                    button.setEllipsize(android.text.TextUtils.TruncateAt.END);
                }
                strip.setVisibility(saved.isEmpty()?View.GONE:View.VISIBLE);
            });
            });
        });
    }

    private void action(LinearLayout parent, String label, Runnable handler, boolean primary, int unit) {
        Button button = new Button(parent.getContext());
        button.setAllCaps(false);
        button.setText(label);
        button.setTextSize(16);
        button.setTextColor(primary ? 0xff241210 : TabletTheme.of(requireContext()).text);
        button.setPadding(unit * 3, 0, unit * 3, 0);
        button.setMinWidth(unit * 24);
        button.setMinHeight(unit * 6);
        android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
        pill.setColor(primary ? 0xffff8279 : TabletTheme.of(requireContext()).surface);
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
