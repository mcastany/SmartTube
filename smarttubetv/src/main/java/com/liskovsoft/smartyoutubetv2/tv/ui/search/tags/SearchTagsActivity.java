package com.liskovsoft.smartyoutubetv2.tv.ui.search.tags;

import android.os.Bundle;
import android.view.KeyEvent;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletNavigationActivity;

public class SearchTagsActivity extends TabletNavigationActivity {
    private SearchTagsFragment mFragment;
    private boolean mDownPressed;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.fragment_search_tags);
        mFragment = (SearchTagsFragment) getSupportFragmentManager()
                .findFragmentById(R.id.search_tags_fragment);
    }

    @Override protected int activeDestination() { return SEARCH; }

    @Override protected void navigate(int section) {
        if (section == SEARCH) {
            mFragment.focusOnSearchField();
            return;
        }
        android.content.Intent intent = new android.content.Intent(this,
                com.liskovsoft.smartyoutubetv2.tv.ui.browse.BrowseActivity.class);
        intent.putExtra(com.liskovsoft.smartyoutubetv2.tv.ui.browse.BrowseActivity.DESTINATION, section);
        getViewManager().removeTop(this);
        mFragment.onFinish();
        startActivity(intent);
        finishAndRemoveTask();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        // If there are no results found, press the left key to reselect the microphone
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && !mFragment.hasResults()) {
            mFragment.focusOnSearchField();
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void finishReally() {
        super.finishReally();

        mFragment.onFinish();
    }
}
