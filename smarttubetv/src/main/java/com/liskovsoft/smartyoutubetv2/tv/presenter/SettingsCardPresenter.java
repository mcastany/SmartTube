package com.liskovsoft.smartyoutubetv2.tv.presenter;

import com.liskovsoft.smartyoutubetv2.tv.util.TabletUi;
import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Build.VERSION;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import androidx.leanback.widget.Presenter;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

public class SettingsCardPresenter extends Presenter {
    public static boolean useList(Context context) {
        android.content.res.Configuration config = context.getResources().getConfiguration();
        return TabletUi.enabled(context) && (config.screenWidthDp < 600 || config.fontScale > 1.25f);
    }

    private int mDefaultBackgroundColor;
    private int mDefaultTextColor;
    private int mSelectedBackgroundColor;
    private int mSelectedTextColor;

    @Override
    public ViewHolder onCreateViewHolder(ViewGroup parent) {
        Context context = parent.getContext();

        mDefaultBackgroundColor =
                ContextCompat.getColor(context, Helpers.getThemeAttr(context, R.attr.cardDefaultBackground));
        mDefaultTextColor =
                ContextCompat.getColor(context, R.color.card_default_text);
        mSelectedBackgroundColor =
                ContextCompat.getColor(context, R.color.card_selected_background_white);
        mSelectedTextColor =
                ContextCompat.getColor(context, R.color.card_selected_text_grey);

        @SuppressLint("InflateParams")
        View container = LayoutInflater.from(context).inflate(R.layout.settings_card, parent, false);
        if (TabletUi.enabled(context)) container.setFocusableInTouchMode(false);
        container.setBackgroundColor(mDefaultBackgroundColor);
        //if (VERSION.SDK_INT >= 23 && MainUIData.instance(context).isUiTweakEnabled(MainUIData.UI_TWEAK_ROUNDED_CORNERS)) {
        //    container.setForeground(ContextCompat.getDrawable(context, R.drawable.lb_card_outline));
        //}

        TextView textView = container.findViewById(R.id.settings_title);
        textView.setBackgroundColor(mDefaultBackgroundColor);
        textView.setTextColor(mDefaultTextColor);
        if (TabletUi.enabled(context)) {
            float density = context.getResources().getDisplayMetrics().density;
            ImageView image = container.findViewById(R.id.settings_image);
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) image.getLayoutParams();
            lp.width = lp.height = Math.round(44 * density);
            lp.topMargin = Math.round(18 * density);
            lp.bottomMargin = Math.round(6 * density);
            image.setLayoutParams(lp);
            textView.setSingleLine(false);
            textView.setLines(2);
            textView.setGravity(android.view.Gravity.CENTER);
            textView.setTextSize(15);
            if (useList(context)) {
                android.widget.LinearLayout row = (android.widget.LinearLayout) container;
                row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                row.getLayoutParams().width = ViewGroup.LayoutParams.MATCH_PARENT;
                textView.setLayoutParams(new android.widget.LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f));
                row.setMinimumHeight(Math.round(68 * density));
                lp.width = lp.height = Math.round(30 * density);
                lp.setMargins(Math.round(12*density),0,Math.round(10*density),0);
                textView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
                textView.setGravity(android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL);
                textView.setMaxLines(4);
                textView.setMinLines(1);
            }
            textView.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
            if (VERSION.SDK_INT >= 23) container.setForeground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(0x33ffffff), null,
                    new android.graphics.drawable.ColorDrawable(0xffffffff)));
        }

        ViewUtil.setTextScrollSpeed(textView, getCardTextScrollSpeed(context));

        container.setOnFocusChangeListener((v, hasFocus) -> {
            int backgroundColor = hasFocus ? mSelectedBackgroundColor : mDefaultBackgroundColor;
            int textColor = hasFocus ? mSelectedTextColor : mDefaultTextColor;
            
            textView.setBackgroundColor(backgroundColor);
            textView.setTextColor(textColor);

            if (hasFocus) {
                ViewUtil.enableMarquee(textView);
            } else {
                ViewUtil.disableMarquee(textView);
            }
        });

        return new ViewHolder(container);
    }

    @Override
    public void onBindViewHolder(ViewHolder viewHolder, Object item) {
        SettingsItem settingsItem = (SettingsItem) item;

        TextView textView = viewHolder.view.findViewById(R.id.settings_title);

        textView.setText(settingsItem.title);
        if (settingsItem.imageResId > 0) {
            Context context = viewHolder.view.getContext();
            ImageView imageView = viewHolder.view.findViewById(R.id.settings_image);
            imageView.setImageDrawable(ContextCompat.getDrawable(context, settingsItem.imageResId));
            imageView.setVisibility(View.VISIBLE);
        }
    }

    @Override
    public void onUnbindViewHolder(ViewHolder viewHolder) {
    }

    protected boolean isCardTextAutoScrollEnabled(Context context) {
        return MainUIData.instance(context).isCardTextAutoScrollEnabled();
    }

    protected float getCardTextScrollSpeed(Context context) {
        return MainUIData.instance(context).getCardTextScrollSpeed();
    }
}
