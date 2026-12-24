package com.liskovsoft.smartyoutubetv2.tv.ui.common;

import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos;
import com.liskovsoft.smartyoutubetv2.tv.R;

/** Common navigation for tablet browsing and search. */
public abstract class TabletNavigationActivity extends LeanbackActivity {
    protected static final int MENU = Integer.MIN_VALUE;
    protected static final int SEARCH = Integer.MIN_VALUE + 1;
    protected abstract void navigate(int destination);
    protected abstract int activeDestination();
    protected void updateHeader() {}

    @Override
    protected boolean installBrowseNavigation(LinearLayout bar) {
        Button back = addTouchKey(bar, "", getString(R.string.tablet_back), android.view.KeyEvent.KEYCODE_BACK);
        icon(back, R.drawable.tablet_back);
        Button menu = destination(bar, getString(R.string.tablet_menu), R.drawable.tablet_menu);
        Button home = destination(bar, getString(R.string.header_home), R.drawable.tablet_home);
        Button search = destination(bar, getString(R.string.title_search), android.R.drawable.ic_menu_search);
        Button subscriptions = destination(bar, getString(R.string.header_subscriptions), R.drawable.icon_subscriptions);
        search.setOnClickListener(v -> navigate(SEARCH));
        subscriptions.setOnClickListener(v -> navigate(MediaGroup.TYPE_SUBSCRIPTIONS));
        Button downloads = destination(bar, getString(R.string.tablet_downloads), R.drawable.tablet_download);
        menu.setOnClickListener(v -> navigate(MENU));
        home.setOnClickListener(v -> navigate(MediaGroup.TYPE_HOME));
        downloads.setOnClickListener(v -> navigate(OfflineVideos.SECTION));
        View spacer = new View(this);
        bar.addView(spacer, dp(48), dp(48));
        bar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            boolean rail = bar.getOrientation() == LinearLayout.VERTICAL;
            int visibility = !rail && r - l < dp(336) ? View.GONE : View.VISIBLE;
            if (spacer.getVisibility() != visibility) spacer.setVisibility(visibility);
            boolean compact = rail || r - l < dp(720);
            boolean narrow = !rail && r - l < dp(376);
            for (Button button : new Button[]{menu, home, search, subscriptions, downloads}) {
                LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) button.getLayoutParams();
                int margin = narrow ? 0 : dp(4);
                if (params.getMarginStart() != margin) {
                    params.setMarginStart(margin);
                    params.setMarginEnd(margin);
                    button.setLayoutParams(params);
                }
                int padding = dp(compact ? 14 : 10);
                String text = compact ? "" : button.getContentDescription().toString();
                if (!android.text.TextUtils.equals(button.getText(), text)) button.setText(text);
                int gap = compact ? 0 : dp(8);
                if (button.getCompoundDrawablePadding() != gap) button.setCompoundDrawablePadding(gap);
                int width = compact ? dp(48) : -2;
                if (button.getLayoutParams().width != width) {
                    button.getLayoutParams().width = width;
                    button.requestLayout();
                }
                if (button.getPaddingStart() != padding) button.setPaddingRelative(padding, 0, padding, 0);
            }
        });
        bar.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            int active = activeDestination();
            back.setVisibility(showPageBack() ? View.VISIBLE : View.INVISIBLE);
            highlight(menu, active == MENU);
            highlight(home, active == MediaGroup.TYPE_HOME);
            highlight(search, active == SEARCH);
            highlight(subscriptions, active == MediaGroup.TYPE_SUBSCRIPTIONS);
            highlight(downloads, active == OfflineVideos.SECTION);
            updateHeader();
        });
        return true;
    }

    private Button destination(LinearLayout bar, String label, int image) {
        Button button = textAction(bar, label, 100);
        button.setContentDescription(label);
        button.setMinWidth(0);
        button.setMinimumWidth(dp(48));
        icon(button, image);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, dp(48));
        params.setMarginStart(dp(4));
        params.setMarginEnd(dp(4));
        button.setLayoutParams(params);
        button.setSelected(true);
        highlight(button, false);
        return button;
    }

    private void highlight(Button button, boolean selected) {
        if (button.isSelected() == selected) return;
        button.setSelected(selected);
        int color = selected ? 0xffff8279 : 0xffc7c7cd;
        button.setTextColor(color);
        button.getCompoundDrawablesRelative()[0].setTint(color);
        android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
        pill.setCornerRadius(dp(24));
        pill.setColor(selected ? 0xff412427 : 0x00000000);
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33ffffff), pill, null));
    }

}
