package com.liskovsoft.smartyoutubetv2.tv.ui.common;

import com.liskovsoft.smartyoutubetv2.common.app.presenters.PrivateSession;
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
    protected static final int MUSIC = Integer.MIN_VALUE + 3;
    protected static final int MENU = Integer.MIN_VALUE;
    protected static final int SEARCH = Integer.MIN_VALUE + 1;
    protected static final int PROFILE = Integer.MIN_VALUE + 2;
    protected abstract void navigate(int destination);
    protected abstract int activeDestination();
    protected void updateHeader() {}

    @Override
    protected boolean installBrowseNavigation(LinearLayout bar) {
        phoneNavigation = com.liskovsoft.smartyoutubetv2.tv.util.TabletUi.phone(this);
        if (phoneNavigation) return phoneBar(bar);
        android.widget.TextView top = connection = new android.widget.TextView(this);
        top.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        top.setTextSize(11);
        top.setTextColor(TabletTheme.of(this).warning);
        top.setPadding(0,dp(12),0,0);
        top.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        top.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        bar.addView(top, new LinearLayout.LayoutParams(0, 0));
        Button menu = destination(bar, getString(R.string.tablet_menu), R.drawable.tablet_menu);
        Button home = destination(bar, getString(R.string.header_home), R.drawable.tablet_home);
        Button search = destination(bar, getString(R.string.title_search), android.R.drawable.ic_menu_search);
        Button subscriptions = destination(bar, getString(R.string.header_subscriptions), R.drawable.icon_subscriptions);
        search.setOnClickListener(v -> navigate(SEARCH));
        subscriptions.setOnClickListener(v -> navigate(MediaGroup.TYPE_SUBSCRIPTIONS));
        Button music=destination(bar,getString(R.string.offline_music),android.R.drawable.ic_media_play);
        music.setOnClickListener(v->navigate(MUSIC));
        Button downloads = downloadButton = destination(bar, getString(R.string.tablet_downloads), R.drawable.tablet_download);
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
            int active = OfflineVideos.activeCount(this);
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
        boolean allowSettings = SidebarService.instance(this).isSettingsSectionEnabled();
        settings.setVisibility(allowSettings ? View.VISIBLE : View.GONE);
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
                top.setLayoutParams(new LinearLayout.LayoutParams(rail ? -1 : 0, 0, weight));
                bottom.setLayoutParams(new LinearLayout.LayoutParams(0, 0, weight));
            }
            boolean room = rail && weight > 0 && b-t >= dp(500);
            if (room != spaceForStatus) {
                spaceForStatus = room;
                updateConnection();
            }
            // Settings stays in the drawer if seven touch targets cannot fit.
            int span = rail ? b-t : r-l;
            boolean showSettings = allowSettings && span >= dp(rail ? 348 : 336);
            settings.setVisibility(showSettings ? View.VISIBLE : View.GONE);
            boolean showMusic=span>=dp(rail ? 410 : 390);
            music.setVisibility(showMusic ? View.VISIBLE : View.GONE);
            int slots = (showSettings ? 7 : 6)+(showMusic ? 1 : 0);
            int size = rail ? dp(48) : Math.min(dp(48), span / slots);
            LinearLayout.LayoutParams avatar = (LinearLayout.LayoutParams) profile.getLayoutParams();
            int inset = rail ? dp(12) : 0;
            if (avatar.bottomMargin != inset || avatar.width != size) {
                avatar.bottomMargin = inset;
                avatar.width = size;
                profile.setLayoutParams(avatar);
            }
            boolean narrow = !rail && r - l < dp(600);
            for (Button button : new Button[]{menu, home, search, subscriptions, music, downloads, settings}) {
                LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) button.getLayoutParams();
                int margin = narrow ? Math.max(0, (span/slots - size)/2) : dp(4);
                int groupGap = rail && span >= dp(430) && (button == subscriptions || button == settings) ? dp(16) : 0;
                if (params.getMarginStart() != margin || params.topMargin != groupGap) {
                    params.topMargin = groupGap;
                    params.setMarginStart(margin);
                    params.setMarginEnd(margin);
                    button.setLayoutParams(params);
                }
                int padding = compact ? Math.max(0, (size - dp(20)) / 2) : dp(10);
                String text = compact ? "" : button == downloads ? getString(R.string.tablet_downloads) : button.getContentDescription().toString();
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
            highlight(music,active==MUSIC);
            highlight(downloads, active == OfflineVideos.SECTION);
            highlight(settings, active == MediaGroup.TYPE_SETTINGS);
            boolean selected = active == PROFILE;
            if (profile.isSelected() != selected) {
                profile.setSelected(selected);
                android.graphics.drawable.GradientDrawable circle = new android.graphics.drawable.GradientDrawable();
                circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                circle.setColor(selected ? TabletTheme.of(this).selected : 0x00000000);
                if (selected) circle.setStroke(dp(2),0xffff8279);
                profile.setBackground(new android.graphics.drawable.RippleDrawable(
                        android.content.res.ColorStateList.valueOf(TabletTheme.of(this).ripple),circle,null));
            }
            updateHeader();
        });
        return true;
    }

    private boolean phoneBar(LinearLayout bar) {
        int[] sections = {MediaGroup.TYPE_HOME, SEARCH, MediaGroup.TYPE_SUBSCRIPTIONS, MUSIC, OfflineVideos.SECTION};
        int[] icons = {R.drawable.tablet_home, android.R.drawable.ic_menu_search, R.drawable.icon_subscriptions, android.R.drawable.ic_media_play, R.drawable.tablet_download};
        int[] titles = {R.string.phone_home, R.string.phone_search, R.string.phone_channels, R.string.offline_music, R.string.phone_downloads};
        for (int i = 0; i < sections.length; i++) {
            int destination = sections[i];
            Button button = new Button(this, null, android.R.attr.borderlessButtonStyle);
            button.setAllCaps(false);
            button.setText(titles[i]);
            if (destination == MediaGroup.TYPE_SUBSCRIPTIONS) button.setContentDescription(getString(R.string.header_subscriptions));
            button.setTextSize(12);
            button.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
                if(r<=l)return;
                android.text.TextPaint paint=new android.text.TextPaint(button.getPaint());
                paint.setTextSize(100);
                float natural=android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,12,getResources().getDisplayMetrics());
                float fit=100f*(r-l-dp(2))/Math.max(1f,paint.measureText(button.getText().toString()));
                android.graphics.Paint.FontMetrics fm=paint.getFontMetrics();
                int remaining=b-t-button.getPaddingTop()-button.getPaddingBottom()
                        -button.getCompoundDrawablePadding()-button.getCompoundDrawables()[1].getBounds().height();
                float vertical=100f*(remaining-dp(1))/(fm.bottom-fm.top);
                float size=Math.max(dp(10),Math.min(vertical,Math.min(natural,fit)));
                if(Math.abs(size-button.getTextSize())>.5f)button.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,size);
            });
            button.setMinWidth(0);
            button.setMinimumWidth(0);
            button.setSingleLine();
            button.setEllipsize(android.text.TextUtils.TruncateAt.END);
            button.setPadding(0, dp(6), 0, dp(5));
            button.setGravity(android.view.Gravity.CENTER);
            android.graphics.drawable.Drawable icon = getDrawable(icons[i]).mutate();
            icon.setBounds(0, 0, dp(23), dp(23));
            button.setCompoundDrawables(null, icon, null, null);
            button.setCompoundDrawablePadding(dp(3));
            button.setOnClickListener(v -> navigate(destination));
            bar.addView(button, new LinearLayout.LayoutParams(0, -1, 1));
            if (destination == OfflineVideos.SECTION) downloadButton = button;
        }
        profile = new ImageView(this);
        profile.setPadding(dp(8),dp(8),dp(8),dp(8));
        profile.setOnClickListener(v -> navigate(PROFILE));
        profile.setOnLongClickListener(v -> {
            if (guest) return v.performClick();
            com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AccountSelectionPresenter.instance(this).show(true);
            return true;
        });
        bar.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            int active = activeDestination();
            for (int i = 0; i < sections.length; i++) {
                Button button = (Button) bar.getChildAt(i);
                boolean selected = active == sections[i];
                int color = selected ? TabletTheme.of(this).accent : TabletTheme.of(this).muted;
                if (button.getTag() == null || button.isSelected() != selected) {
                    button.setTag(sections[i]);
                    button.setSelected(selected);
                    button.setTextColor(color);
                    button.getCompoundDrawables()[1].setTint(color);
                }
            }
            updateHeader();
        });
        return true;
    }

    private boolean phoneNavigation;

    protected void attachPhoneHeader(android.widget.TextView heading) {
        if (profile == null || heading == null || !phoneNavigation) return;
        LinearLayout row = (LinearLayout) heading.getParent();
        if (profile.getParent() == row) return;
        if (profile.getParent() != null) ((android.view.ViewGroup)profile.getParent()).removeView(profile);
        ImageView menu = new ImageView(this);
        menu.setImageResource(R.drawable.tablet_menu);
        menu.setColorFilter(TabletTheme.of(this).text);
        menu.setPadding(dp(11),dp(11),dp(11),dp(11));
        menu.setContentDescription(getString(R.string.tablet_menu));
        menu.setOnClickListener(v -> navigate(MENU));
        row.addView(menu, row.indexOfChild(heading), new LinearLayout.LayoutParams(dp(48),dp(48),0));
        row.getLayoutParams().width = android.view.ViewGroup.LayoutParams.MATCH_PARENT;
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.addView(new View(this), row.indexOfChild(heading)+1, new LinearLayout.LayoutParams(0,1,1));
        row.addView(profile, row.indexOfChild(row.findViewById(R.id.tablet_section_action)) + 1,
                new LinearLayout.LayoutParams(dp(48),dp(48)));
        row.setPaddingRelative(0,0,dp(10),0);
        heading.setTextSize(21);

        heading.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
    }

    private android.widget.TextView connection;
    private Button downloadButton;
    private boolean spaceForStatus;
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener offlineChange = (prefs,key) -> {
        if ("localBrowsing".equals(key)) updateConnection();
    };

    private final android.content.BroadcastReceiver connectivity = new android.content.BroadcastReceiver() {
        @Override public void onReceive(android.content.Context context,android.content.Intent intent) {
            updateConnection();
        }
    };
    private boolean watchingConnectivity;

    protected void updateConnection() {
        if (downloadButton == null || isDestroyed()) return;
        if (connection == null) {
            refreshProfile();
            boolean offline = OfflineVideos.localOnly(this) || OfflineVideos.disconnected(this);
            downloadButton.setContentDescription(getString(R.string.phone_downloads)
                    + (offline ? ", " + getString(R.string.pad_no_network) : ""));
            return;
        }
        boolean local = OfflineVideos.localOnly(this);
        boolean offline = local || OfflineVideos.disconnected(this);
        String status = offline ? getString(local ? R.string.pad_local_status : R.string.pad_no_network) : "";
        if (PrivateSession.active()) {
            status = getString(R.string.pad_private_status)+(offline ? "\n"+status : "");
        }
        connection.setTextColor(PrivateSession.active() ? TabletTheme.of(this).purple : TabletTheme.of(this).warning);
        connection.setText(spaceForStatus ? status : "");
        if (profile != null) {
            if (PrivateSession.active()) profile.setColorFilter(0x88c7baff,android.graphics.PorterDuff.Mode.SRC_ATOP);
            else profile.clearColorFilter();
            refreshProfile();
        }
        String label = getString(R.string.tablet_downloads)+(offline ? ", "+status : "");
        downloadButton.setContentDescription(label);
        if (android.os.Build.VERSION.SDK_INT >= 26) downloadButton.setTooltipText(label);
        icon(downloadButton,offline && !spaceForStatus ? R.drawable.tablet_cloud_off : R.drawable.tablet_download);
        downloadButton.getCompoundDrawablesRelative()[0].setTint(offline && !spaceForStatus ? TabletTheme.of(this).warning :
                downloadButton.isSelected() ? TabletTheme.of(this).accent : TabletTheme.of(this).muted);
    }

    private ImageView profile;
    protected boolean guest;
    private final MediaServiceManager.AccountChangeListener accountListener =
            account -> runOnUiThread(this::refreshProfile);

    @Override protected void onResume() {
        super.onResume();
        if (profile == null) return;
        getSharedPreferences("offline",0).registerOnSharedPreferenceChangeListener(offlineChange);
        updateConnection();
        if (!watchingConnectivity) {
            registerReceiver(connectivity,new android.content.IntentFilter(android.net.ConnectivityManager.CONNECTIVITY_ACTION));
            watchingConnectivity = true;
        }
        MediaServiceManager.instance().addAccountListener(accountListener);
        refreshProfile();
    }

    @Override protected void onPause() {
        if (watchingConnectivity) {
            unregisterReceiver(connectivity);
            watchingConnectivity = false;
        }
        getSharedPreferences("offline",0).unregisterOnSharedPreferenceChangeListener(offlineChange);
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
        if (PrivateSession.active()) label += ", "+getString(R.string.pad_private_status);
        profile.setContentDescription(label);
        android.graphics.drawable.Drawable fallback = androidx.core.content.ContextCompat
                .getDrawable(this, R.drawable.browse_title_account).mutate();
        fallback.setTint(TabletTheme.of(this).muted);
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
        int color = selected ? TabletTheme.of(this).accent : TabletTheme.of(this).muted;
        button.setTextColor(color);
        button.getCompoundDrawablesRelative()[0].setTint(color);
        android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
        pill.setCornerRadius(dp(24));
        pill.setColor(selected ? TabletTheme.of(this).selected : 0x00000000);
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(TabletTheme.of(this).ripple), pill, null));
    }

}
