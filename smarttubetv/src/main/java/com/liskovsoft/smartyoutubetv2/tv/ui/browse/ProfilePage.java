package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.VideoReminders;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PrivateSession;
import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.bumptech.glide.Glide;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.AccountSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.util.List;

/** A full tablet destination over the current feed, retaining its scroll position. */
final class ProfilePage extends ScrollView implements AppDialogPresenter.PageHost {
    private final Activity host;
    private final Runnable close;
    private final AppDialogPresenter presenter;
    private final LinearLayout layout, identity, controls;
    private Runnable finish;

    ProfilePage(Activity host, Runnable close) {
        super(host);
        this.host = host;
        this.close = close;
        presenter = new AppDialogPresenter(host,this);
        setBackgroundColor(TabletTheme.of(host).background);
        setFocusableInTouchMode(true);
        setClickable(true);
        LinearLayout body = column();
        addView(body);
        body.setPadding(dp(24),dp(26),dp(24),dp(40));
        TextView heading = label(host.getString(R.string.pad_profile_page),28,TabletTheme.of(host).text);
        heading.setTypeface(null,android.graphics.Typeface.BOLD);
        androidx.core.view.ViewCompat.setAccessibilityPaneTitle(this,heading.getText());
        androidx.core.view.ViewCompat.setAccessibilityHeading(heading,true);
        body.addView(heading);
        layout = new LinearLayout(host);
        body.addView(layout);
        identity = column();
        controls = column();
        layout.addView(identity);
        layout.addView(controls);
        addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            boolean wide = r-l >= dp(788) && r-l > b-t;
            if (r-l == or-ol && b-t == ob-ot) return;
            layout.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
            identity.setLayoutParams(new LinearLayout.LayoutParams(wide ? (r-l-dp(48))/3 : -1,-2));
            controls.setLayoutParams(new LinearLayout.LayoutParams(wide ? 0 : -1,-2,wide ? 1 : 0));
            controls.setPaddingRelative(wide ? dp(28) : 0,0,0,0);
        });
        Account account = MediaServiceManager.instance().getSelectedAccount();
        ImageView avatar = new ImageView(host);
        android.graphics.drawable.Drawable fallback = androidx.core.content.ContextCompat
                .getDrawable(host,R.drawable.browse_title_account).mutate();
        fallback.setTint(TabletTheme.of(host).accent);
        GradientDrawable disk = new GradientDrawable();
        disk.setShape(GradientDrawable.OVAL);
        disk.setColor(TabletTheme.of(host).selected);
        avatar.setBackground(disk);
        if (account == null) avatar.setPadding(dp(15),dp(15),dp(15),dp(15));
        Glide.with(host).load(account == null ? null : account.getAvatarImageUrl())
                .circleCrop().placeholder(fallback).error(fallback).into(avatar);
        LinearLayout.LayoutParams image = new LinearLayout.LayoutParams(dp(104),dp(104));
        image.gravity = Gravity.CENTER_HORIZONTAL;
        image.topMargin = dp(24);
        identity.addView(avatar,image);
        TextView name = label(account == null ? host.getString(R.string.tablet_guest) : account.getName(),22,TabletTheme.of(host).text);
        name.setGravity(Gravity.CENTER);
        identity.addView(name);
        if (!AccountsData.instance(host).isPasswordAccepted()) {
            Button unlock = new Button(host);
            unlock.setMinHeight(dp(48));
            unlock.setAllCaps(false);
            unlock.setText(R.string.pad_unlock_profile);
            unlock.setOnClickListener(v -> {
                close.run();
                new AccountSettingsPresenter(host).showCheckPasswordDialog();
            });
            controls.addView(unlock);
            Button change = new Button(host);
            change.setMinHeight(dp(48));
            change.setAllCaps(false);
            change.setText(R.string.dialog_account_list);
            change.setOnClickListener(v -> {
                close.run();
                com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AccountSelectionPresenter.instance(host).show(true);
            });
            controls.addView(change);
            return;
        }
        if (account!=null && account.getEmail()!=null && !account.getEmail().equals(account.getName())) {
            TextView detail = label(account.getEmail(),15,TabletTheme.of(host).muted);
            detail.setGravity(Gravity.CENTER);
            detail.setTextIsSelectable(true);
            identity.addView(detail);
        }
        if (account == null) {
            identity.addView(label(host.getString(R.string.profile_guest),16,TabletTheme.of(host).muted));
            layout.removeView(controls);
            layout.addView(controls,0);
        }
        TextView activityTitle = label(host.getString(R.string.profile_activity),18,TabletTheme.of(host).text);
        activityTitle.setPaddingRelative(dp(12),dp(20),0,dp(8));
        identity.addView(activityTitle);
        if (account!=null && host instanceof BrowseActivity &&
                !com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData.instance(host).isChildModeEnabled()) {
            Button subscriptions = new Button(host,null,android.R.attr.borderlessButtonStyle);
            subscriptions.setMinHeight(dp(48));
            subscriptions.setAllCaps(false);
            subscriptions.setTextColor(TabletTheme.of(host).accent);
            subscriptions.setText(R.string.header_subscriptions);
            subscriptions.setOnClickListener(v -> ((BrowseActivity)host).navigate(
                    com.liskovsoft.mediaserviceinterfaces.data.MediaGroup.TYPE_SUBSCRIPTIONS));
            identity.addView(subscriptions,-1,-2);
        }
        if (host instanceof BrowseActivity && !com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData.instance(host).isChildModeEnabled()) {
            Button privacy = new Button(host,null,android.R.attr.borderlessButtonStyle);
            privacy.setMinHeight(dp(48));
            privacy.setAllCaps(false);
            privacy.setTextColor(TabletTheme.of(host).purple);
            privacy.setText(PrivateSession.active() ? R.string.pad_private_end : R.string.pad_private_start);
            privacy.setOnClickListener(v -> ((BrowseActivity)host).togglePrivate());
            identity.addView(privacy,-1,-2);
        }
        if (VideoReminders.allowed(host)) {
            Button reminders = new Button(host,null,android.R.attr.borderlessButtonStyle);
            reminders.setMinHeight(dp(48));
            reminders.setTextColor(TabletTheme.of(host).accent);
            reminders.setAllCaps(false);
            reminders.setText(R.string.pad_reminders);
            reminders.setOnClickListener(v -> VideoReminders.inbox(host));
            identity.addView(reminders,-1,-2);
        }
        if (com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData.instance(host).getSettingsPassword() == null) {
            Button stats = new Button(host,null,android.R.attr.borderlessButtonStyle);
            stats.setMinHeight(dp(48));
            stats.setTextColor(TabletTheme.of(host).accent);
            stats.setAllCaps(false);
            stats.setText(R.string.pad_stats);
            stats.setOnClickListener(v -> new ViewingDashboard(host,() -> {}).show());
            identity.addView(stats,-1,-2);
            if (com.liskovsoft.smartyoutubetv2.common.app.presenters.LocalHistory.allowed(host)) {
                Button history = new Button(host,null,android.R.attr.borderlessButtonStyle);
                history.setMinHeight(dp(48));
                history.setTextColor(TabletTheme.of(host).accent);
                history.setAllCaps(false);
                history.setText(R.string.pad_local_history);
                history.setOnClickListener(v -> new RecentTitles(host).show());
                identity.addView(history,-1,-2);
                if (com.liskovsoft.smartyoutubetv2.common.app.presenters.LocalHistory.enabled(host)) {
                    java.util.List<com.liskovsoft.smartyoutubetv2.common.app.presenters.LocalHistory.Entry> recent =
                            com.liskovsoft.smartyoutubetv2.common.app.presenters.LocalHistory.entries(host,null);
                    int unfinished = 0;
                    for (com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.State state :
                            com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.instance(host).getStates()) {
                        if (com.liskovsoft.smartyoutubetv2.common.app.presenters.TabletPolicy.unfinished(state.positionMs,state.durationMs)) unfinished++;
                    }
                    TextView summary = label(host.getString(R.string.touch_summary,recent.size(),unfinished),15,TabletTheme.of(host).muted);
                    summary.setGravity(Gravity.CENTER);
                    identity.addView(summary,-1,-2);
                }
            }
        }
        if (!com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData.instance(host).isChildModeEnabled()) {
            Button resume = new Button(host,null,android.R.attr.borderlessButtonStyle);
            resume.setText(R.string.touch_receive);
            resume.setTextColor(TabletTheme.of(host).accent);
            resume.setMinHeight(dp(48));
            resume.setAllCaps(false);
            resume.setOnClickListener(v -> receive());
            identity.addView(resume,-1,-2);
        }
        for (int i=identity.indexOfChild(activityTitle)+1;i<identity.getChildCount();i++) {
            View v = identity.getChildAt(i);
            if (!(v instanceof Button)) continue;
            Button action = (Button)v;
            action.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            action.setPaddingRelative(dp(16),dp(8),dp(16),dp(8));
            action.setMinHeight(dp(52));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(14));
            bg.setColor(TabletTheme.of(host).surface);
            action.setBackground(new RippleDrawable(ColorStateList.valueOf(TabletTheme.of(host).ripple),bg,null));
            ((LinearLayout.LayoutParams)action.getLayoutParams()).bottomMargin=dp(6);
        }
        controls.addView(label(host.getString(R.string.pad_waiting_account),16,TabletTheme.of(host).muted));
    }

    private void receive() {
        android.widget.EditText field = new android.widget.EditText(host);
        field.setHint(R.string.touch_link_hint);
        field.setSingleLine();
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(host)
                .setTitle(R.string.touch_receive).setView(field)
                .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.tablet_play,null).show();
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            android.net.Uri uri = android.net.Uri.parse(field.getText().toString().trim());
            android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_VIEW,uri);
            boolean supported = "https".equals(uri.getScheme()) && java.util.Arrays.asList("youtu.be","youtube.com",
                    "www.youtube.com","m.youtube.com").contains(uri.getHost());
            String id = supported ? com.liskovsoft.smartyoutubetv2.common.utils.IntentExtractor.extractVideoId(intent) : null;
            long time = supported ? com.liskovsoft.smartyoutubetv2.common.utils.IntentExtractor.extractVideoTimeMs(intent) : -1;
            if (id == null || !id.matches("[A-Za-z0-9_-]{11}") || time < 0 || time > 604800000L) {
                field.setError(host.getString(R.string.touch_bad_link));
                return;
            }
            if (!AccountsData.instance(host).isPasswordAccepted()
                    || com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData.instance(host).isChildModeEnabled()) return;
            if (com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.localOnly(host)
                    || com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.disconnected(host)) {
                field.setError(host.getString(R.string.tablet_offline));
                return;
            }
            dialog.dismiss();
            com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter.instance(host)
                    .openVideo(id,false,time,com.liskovsoft.smartyoutubetv2.common.app.presenters.PrivateSession.active());
        });
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!AccountsData.instance(host).isPasswordAccepted()) return;
        new AccountSettingsPresenter(host).showWhenReady(action -> {
            if (isAttachedToWindow() && !host.isFinishing() && AccountsData.instance(host).isPasswordAccepted()) presenter.inPage(action);
        });
    }

    @Override protected void onDetachedFromWindow() {
        presenter.releasePage();
        if (finish != null) finish.run();
        super.onDetachedFromWindow();
    }

    @Override public void back() {
        if (isAttachedToWindow()) close.run();
    }

    @Override public void show(CharSequence title,List<OptionCategory> groups,Runnable finish) {
        this.finish = finish;
        controls.removeAllViews();
        LinearLayout removal = column();
        removal.setVisibility(GONE);
        boolean preferences = false;
        for (OptionCategory group : groups) {
            boolean toggle = group.type == OptionCategory.TYPE_SINGLE_SWITCH;
            boolean remove = group.type == OptionCategory.TYPE_STRING_LIST;
            boolean radio = group.type == OptionCategory.TYPE_RADIO_LIST;
            if (toggle && !preferences) {
                preferences = true;
                groupHeading(host.getString(R.string.pad_profile_preferences));
            }
            if (group.title != null && !remove) groupHeading(group.title);
            for (OptionItem item : group.options) {
                LinearLayout row = new LinearLayout(host);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPaddingRelative(dp(16),0,dp(16),0);
                row.setMinimumHeight(dp(60));
                boolean current = radio && item.isSelected();
                GradientDrawable shape = new GradientDrawable();
                shape.setCornerRadius(dp(16));
                shape.setColor(current ? TabletTheme.of(host).selected : TabletTheme.of(host).surface);
                row.setBackground(new RippleDrawable(ColorStateList.valueOf(TabletTheme.of(host).ripple),shape,null));
                row.addView(label(item.getTitle(),17,TabletTheme.of(host).text),new LinearLayout.LayoutParams(0,-2,1));
                if (toggle) {
                    Switch control = new Switch(host);
                    control.setChecked(item.isSelected());
                    TabletTheme.of(host).switchRow(row,control);
                    row.addView(control);
                    row.setOnClickListener(v -> {
                        item.onSelect(!control.isChecked());
                        control.setChecked(item.isSelected());
                    });
                } else {
                    TextView action = label(current ? host.getString(R.string.pad_active_profile) :
                            remove ? "−" : radio ? "›" : "+",current ? 15 : 24,TabletTheme.of(host).accent);
                    if (current) {
                        action.setPaddingRelative(dp(8),dp(8),0,dp(8));
                        row.setContentDescription(item.getTitle()+", "+host.getString(R.string.pad_active_profile));
                    }
                    action.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                    row.addView(action);
                    row.setSelected(current);
                    if (remove) row.setContentDescription(group.title + ", " + item.getTitle());
                    row.setOnClickListener(v -> {
                        if (current) back();
                        else item.onSelect(true);
                    });
                }
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1,-2);
                params.bottomMargin = dp(8);
                (remove ? removal : controls).addView(row,params);
            }
        }
        if (removal.getChildCount()>0) {
            Button manage = new Button(host,null,android.R.attr.borderlessButtonStyle);
            manage.setTextColor(TabletTheme.of(host).accent);
            manage.setAllCaps(false);
            manage.setMinHeight(dp(52));
            manage.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            manage.setText(R.string.pad_remove_accounts);
            manage.setOnClickListener(v -> {
                boolean open = removal.getVisibility()!=VISIBLE;
                removal.setVisibility(open ? VISIBLE : GONE);
                manage.setText(open ? R.string.pad_close_removal : R.string.pad_remove_accounts);
                if (open) removal.post(() -> removal.requestRectangleOnScreen(
                        new android.graphics.Rect(0,0,removal.getWidth(),Math.min(removal.getHeight(),dp(80))),false));
            });
            controls.addView(manage,-1,-2);
            controls.addView(removal,-1,-2);
        }
    }

    private void groupHeading(CharSequence title) {
        TextView heading = label(title,17,TabletTheme.of(host).muted);
        androidx.core.view.ViewCompat.setAccessibilityHeading(heading,true);
        controls.addView(heading);
    }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(host);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private TextView label(CharSequence text,int size,int color) {
        TextView view = new TextView(host);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setPadding(0,dp(14),0,dp(14));
        return view;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
