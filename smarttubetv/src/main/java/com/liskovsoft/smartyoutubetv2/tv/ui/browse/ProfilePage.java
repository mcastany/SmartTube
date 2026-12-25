package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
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
        setBackgroundColor(0xff0b0b0e);
        setFocusableInTouchMode(true);
        setClickable(true);
        LinearLayout body = column();
        addView(body);
        body.setPadding(dp(24),dp(26),dp(24),dp(40));
        TextView heading = label(host.getString(R.string.pad_profile_page),28,Color.WHITE);
        heading.setTypeface(null,android.graphics.Typeface.BOLD);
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
        fallback.setTint(0xffff9588);
        GradientDrawable disk = new GradientDrawable();
        disk.setShape(GradientDrawable.OVAL);
        disk.setColor(0xff412427);
        avatar.setBackground(disk);
        if (account == null) avatar.setPadding(dp(15),dp(15),dp(15),dp(15));
        Glide.with(host).load(account == null ? null : account.getAvatarImageUrl())
                .circleCrop().placeholder(fallback).error(fallback).into(avatar);
        LinearLayout.LayoutParams image = new LinearLayout.LayoutParams(dp(78),dp(78));
        image.gravity = Gravity.CENTER_HORIZONTAL;
        image.topMargin = dp(24);
        identity.addView(avatar,image);
        TextView name = label(account == null ? host.getString(R.string.tablet_guest) : account.getName(),22,Color.WHITE);
        name.setGravity(Gravity.CENTER);
        identity.addView(name);
        controls.addView(label(host.getString(R.string.pad_waiting_account),16,0xffccccd2));
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        new AccountSettingsPresenter(host).showWhenReady(action -> {
            if (isAttachedToWindow() && !host.isFinishing()) presenter.inPage(action);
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
        boolean preferences = false;
        for (OptionCategory group : groups) {
            boolean toggle = group.type == OptionCategory.TYPE_SINGLE_SWITCH;
            boolean remove = group.type == OptionCategory.TYPE_STRING_LIST;
            boolean radio = group.type == OptionCategory.TYPE_RADIO_LIST;
            if (toggle && !preferences) {
                preferences = true;
                controls.addView(label(host.getString(R.string.pad_profile_preferences),17,0xffceced5));
            }
            if (group.title != null) controls.addView(label(group.title,17,remove ? 0xffff9489 : 0xffceced5));
            for (OptionItem item : group.options) {
                LinearLayout row = new LinearLayout(host);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPaddingRelative(dp(16),0,dp(16),0);
                row.setMinimumHeight(dp(60));
                boolean current = radio && item.isSelected();
                GradientDrawable shape = new GradientDrawable();
                shape.setCornerRadius(dp(15));
                shape.setColor(current ? 0xff412427 : 0xff1a1a20);
                row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),shape,null));
                row.addView(label(item.getTitle(),17,Color.WHITE),new LinearLayout.LayoutParams(0,-2,1));
                if (toggle) {
                    Switch control = new Switch(host);
                    control.setChecked(item.isSelected());
                    control.setContentDescription(item.getTitle());
                    control.setOnClickListener(v -> item.onSelect(control.isChecked()));
                    row.addView(control);
                    row.setOnClickListener(v -> control.performClick());
                } else {
                    TextView action = label(current ? "✓" : remove ? "−" : radio ? "›" : "+",24,0xffff9489);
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
                controls.addView(row,params);
            }
        }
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
