package com.liskovsoft.smartyoutubetv2.tv.ui.search.tags;

import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.presenter.base.LongClickPresenter;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme;
import com.liskovsoft.smartyoutubetv2.tv.util.TapGuard;

/** Keep the title alongside the thumbnail on short landscape screens. */
final class CompactResultPresenter extends LongClickPresenter {
    @Override public ViewHolder onCreateViewHolder(ViewGroup parent) {
        Context context = parent.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(true);
        row.setBackgroundColor(TabletTheme.of(context).rail);
        TapGuard.install(row);
        int width = Math.round(Math.min(480,context.getResources().getConfiguration().screenWidthDp-96)*density);
        row.setLayoutParams(new ViewGroup.LayoutParams(width,ViewGroup.LayoutParams.WRAP_CONTENT));
        ImageView thumb = new ImageView(context);
        row.addView(thumb,Math.round(104*density),Math.round(59*density));
        TextView title = new TextView(context);
        title.setTextSize(15);
        title.setTextColor(TabletTheme.of(context).text);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setPaddingRelative(Math.round(12*density),0,0,0);
        row.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView menu = new TextView(context);
        menu.setText("⋮");
        menu.setTextSize(22);
        menu.setTextColor(TabletTheme.of(context).text);
        menu.setGravity(Gravity.CENTER);
        menu.setOnClickListener(v -> row.performLongClick());
        row.addView(menu,Math.round(48*density),Math.round(48*density));
        return new ViewHolder(row);
    }

    @Override public void onBindViewHolder(ViewHolder holder,Object item) {
        super.onBindViewHolder(holder,item);
        LinearLayout row = (LinearLayout)holder.view;
        Video video = (Video)item;
        ((TextView)row.getChildAt(1)).setText(video.getTitle());
        row.getChildAt(2).setContentDescription(row.getContext().getString(R.string.pad_more_for,video.getTitle()));
        Glide.with(row).load(video.cardImageUrl).centerCrop().error(R.drawable.card_placeholder)
                .into((ImageView)row.getChildAt(0));
    }

    @Override public void onUnbindViewHolder(ViewHolder holder) {
        super.onUnbindViewHolder(holder);
        Glide.with(holder.view.getContext().getApplicationContext())
                .clear((ImageView)((LinearLayout)holder.view).getChildAt(0));
    }
}
