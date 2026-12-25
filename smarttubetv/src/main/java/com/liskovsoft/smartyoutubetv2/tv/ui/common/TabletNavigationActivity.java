package com.liskovsoft.smartyoutubetv2.tv.ui.common;

import android.view.View;
import android.widget.ImageView;
import android.widget.Button;
import com.bumptech.glide.Glide;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import android.widget.LinearLayout;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.service.SidebarService;
import com.liskovsoft.smartyoutubetv2.tv.R;

/** Common navigation for tablet browsing and search. */
public abstract class TabletNavigationActivity extends LeanbackActivity {
    protected static final int MENU = Integer.MIN_VALUE;
    protected static final int SEARCH = Integer.MIN_VALUE + 1;
    protected static final int PROFILE = Integer.MIN_VALUE + 2;
    protected abstract void navigate(int destination);
    protected abstract int activeDestination();
    protected void updateHeader() {}

    @Override
    protected boolean installBrowseNavigation(LinearLayout bar) {
        View top = new View(this);
        bar.addView(top, new LinearLayout.LayoutParams(0, 0));
        Button menu = destination(bar, getString(R.string.tablet_menu), R.drawable.tablet_menu);
        Button home = destination(bar, getString(R.string.header_home), R.drawable.tablet_home);
        Button search = destination(bar, getString(R.string.title_search), android.R.drawable.ic_menu_search);
        Button subscriptions = destination(bar, getString(R.string.header_subscriptions), R.drawable.icon_subscriptions);
        search.setOnClickListener(v -> navigate(SEARCH));
        subscriptions.setOnClickListener(v -> navigate(MediaGroup.TYPE_SUBSCRIPTIONS));
        Button downloads = destination(bar, getString(R.string.tablet_downloads), R.drawable.tablet_download);
        android.widget.TextView count = new android.widget.TextView(this);
        count.setGravity(android.view.Gravity.CENTER);
        count.setTextSize(11);
        count.setTextColor(0xff17171a);
        android.graphics.drawable.GradientDrawable bubble = new android.graphics.drawable.GradientDrawable();
        bubble.setColor(0xffff8279);
        bubble.setCornerRadius(dp(10));
        count.setBackground(bubble);
        bar.getOverlay().add(count);
        Runnable badge = () -> {
            int active = OfflineVideos.activeCount();
            int right = downloads.getRight();
            int topEdge = downloads.getTop();
            count.layout(right - dp(21),topEdge,right,topEdge + dp(18));
            count.setText(active > 99 ? "99+" : String.valueOf(active));
            count.setVisibility(active == 0 ? View.GONE : View.VISIBLE);
            if (android.os.Build.VERSION.SDK_INT >= 30)
                downloads.setStateDescription(active == 0 ? null : getString(R.string.pad_queue_count,active));
        };
        downloads.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> badge.run());
        OfflineVideos.observe(downloads,badge);
        Button settings = destination(bar, getString(R.string.header_settings), R.drawable.icon_settings);
        settings.setVisibility(SidebarService.instance(this).isSettingsSectionEnabled()
                ? android.view.View.VISIBLE : android.view.View.GONE);
        settings.setOnClickListener(v -> navigate(MediaGroup.TYPE_SETTINGS));
        menu.setOnClickListener(v -> navigate(MENU));
        home.setOnClickListener(v -> navigate(MediaGroup.TYPE_HOME));
        downloads.setOnClickListener(v -> navigate(OfflineVideos.SECTION));
        View bottom = new View(this);
        bar.addView(bottom, new LinearLayout.LayoutParams(0, 0));
        profile = new ImageView(this);
        profile.setPadding(dp(9), dp(9), dp(9), dp(9));
        profile.setBackgroundResource(android.R.drawable.list_selector_background);
        // Cycling past the last account selects "None". Only switch on explicit selection.
        profile.setOnClickListener(v -> navigate(PROFILE));
        profile.setOnLongClickListener(v -> {
            if (guest) return v.performClick();
            com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AccountSelectionPresenter.instance(this).show(true);
            return true;
        });
        bar.addView(profile, new LinearLayout.LayoutParams(dp(48), dp(48)));
        bar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            boolean rail = bar.getOrientation() == LinearLayout.VERTICAL;
            boolean compact = rail || r - l < dp(900);
            float weight = rail && profile.getVisibility() == View.VISIBLE ? 1f : 0f;
            if (((LinearLayout.LayoutParams) top.getLayoutParams()).weight != weight) {
                top.setLayoutParams(new LinearLayout.LayoutParams(0, 0, weight));
                bottom.setLayoutParams(new LinearLayout.LayoutParams(0, 0, weight));
            }
            int size = rail ? dp(48) : Math.min(dp(48), (r - l) / 7);
            LinearLayout.LayoutParams avatar = (LinearLayout.LayoutParams) profile.getLayoutParams();
            int inset = rail ? dp(12) : 0;
            if (avatar.bottomMargin != inset || avatar.width != size) {
                avatar.bottomMargin = inset;
                avatar.width = size;
                profile.setLayoutParams(avatar);
            }
            boolean narrow = !rail && r - l < dp(400);
            for (Button button : new Button[]{menu, home, search, subscriptions, downloads, settings}) {
                LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) button.getLayoutParams();
                int margin = narrow ? 0 : dp(4);
                if (params.getMarginStart() != margin) {
                    params.setMarginStart(margin);
                    params.setMarginEnd(margin);
                    button.setLayoutParams(params);
                }
                int padding = compact ? Math.max(0, (size - dp(20)) / 2) : dp(10);
                String text = compact ? "" : button.getContentDescription().toString();
                if (!android.text.TextUtils.equals(button.getText(), text)) button.setText(text);
                int gap = compact ? 0 : dp(8);
                if (button.getCompoundDrawablePadding() != gap) button.setCompoundDrawablePadding(gap);
                int width = compact ? size : -2;
                if (button.getLayoutParams().width != width) {
                    button.getLayoutParams().width = width;
                    button.requestLayout();
                }
                if (button.getPaddingStart() != padding) button.setPaddingRelative(padding, 0, padding, 0);
            }
        });
        bar.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            int active = activeDestination();
            highlight(menu, active == MENU);
            highlight(home, active == MediaGroup.TYPE_HOME);
            highlight(search, active == SEARCH);
            highlight(subscriptions, active == MediaGroup.TYPE_SUBSCRIPTIONS);
            highlight(downloads, active == OfflineVideos.SECTION);
            highlight(settings, active == MediaGroup.TYPE_SETTINGS);
            boolean selected = active == PROFILE;
            if (profile.isSelected() != selected) {
                profile.setSelected(selected);
                android.graphics.drawable.GradientDrawable circle = new android.graphics.drawable.GradientDrawable();
                circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                circle.setColor(selected ? 0xff412427 : 0x00000000);
                if (selected) circle.setStroke(dp(2),0xffff8279);
                profile.setBackground(new android.graphics.drawable.RippleDrawable(
                        android.content.res.ColorStateList.valueOf(0x33ffffff),circle,null));
            }
            updateHeader();
        });
        return true;
    }

    private ImageView profile;
    protected boolean guest;
    private final MediaServiceManager.AccountChangeListener accountListener =
            account -> runOnUiThread(this::refreshProfile);

    @Override protected void onResume() {
        super.onResume();
        if (profile == null) return;
        MediaServiceManager.instance().addAccountListener(accountListener);
        refreshProfile();
    }

    @Override protected void onPause() {
        if (profile != null) MediaServiceManager.instance().removeAccountListener(accountListener);
        super.onPause();
    }

    private void refreshProfile() {
        if (isDestroyed() || isFinishing()) return;
        boolean enabled = MainUIData.instance(this).isTopButtonEnabled(MainUIData.TOP_BUTTON_BROWSE_ACCOUNTS);
        profile.setVisibility(enabled ? View.VISIBLE : View.GONE);
        if (!enabled) return;
        Account account = MediaServiceManager.instance().getSelectedAccount();
        guest = account == null;
        String label = getString(R.string.pad_profile_page);
        if (guest) label += ", " + getString(R.string.tablet_guest);
        if (account != null && account.getName() != null) label += ", " + account.getName();
        profile.setContentDescription(label);
        android.graphics.drawable.Drawable fallback = androidx.core.content.ContextCompat
                .getDrawable(this, R.drawable.browse_title_account).mutate();
        fallback.setTint(0xffc7c7cd);
        Glide.with(this).load(account == null ? null : account.getAvatarImageUrl())
                .circleCrop().placeholder(fallback)
                .error(fallback).into(profile);
    }

    private Button destination(LinearLayout bar, String label, int image) {
        Button button = textAction(bar, label, 100);
        button.setContentDescription(label);
        if (android.os.Build.VERSION.SDK_INT >= 26) button.setTooltipText(label);
        button.setOnTouchListener((view,event) -> {
            if (event.getActionMasked() == android.view.MotionEvent.ACTION_UP &&
                    getSharedPreferences("tablet_ui",0).getBoolean("haptics",false))
                view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            return false;
        });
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
