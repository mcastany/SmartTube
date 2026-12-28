package com.liskovsoft.smartyoutubetv2.tv.ui.search.tags;

import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.presenter.base.LongClickPresenter;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme;
import com.liskovsoft.smartyoutubetv2.tv.util.TapGuard;

/** Keep the title alongside the thumbnail on short landscape screens. */
public final class CompactResultPresenter extends LongClickPresenter {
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
        FrameLayout artwork = new FrameLayout(context);
        artwork.addView(thumb,-1,-1);
        TextView duration = new TextView(context);
        duration.setTextColor(android.graphics.Color.WHITE);
        duration.setTextSize(11);
        duration.setBackgroundColor(0xcc000000);
        duration.setPadding(6,0,6,0);
        artwork.addView(duration,new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END));
        row.addView(artwork,Math.round(104*density),Math.round(59*density));
        LinearLayout info = new LinearLayout(context);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPaddingRelative(Math.round(12*density),0,0,0);
        TextView title = new TextView(context);
        title.setTextSize(15);
        title.setTextColor(TabletTheme.of(context).text);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(title,-1,-2);
        TextView author = new TextView(context);
        author.setTextColor(TabletTheme.of(context).muted);
        author.setTextSize(12);
        author.setSingleLine();
        author.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(author,-1,-2);
        row.addView(info,new LinearLayout.LayoutParams(0,-2,1));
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
        FrameLayout artwork = (FrameLayout)row.getChildAt(0);
        TextView duration = (TextView)artwork.getChildAt(1);
        String time = video.badge;
        if (!video.isChapter && video.getDurationMs() > 0)
            time = android.text.format.DateUtils.formatElapsedTime(video.getDurationMs()/1000);
        duration.setText(time);
        duration.setVisibility(TextUtils.isEmpty(time) ? android.view.View.GONE : android.view.View.VISIBLE);
        LinearLayout info = (LinearLayout)row.getChildAt(1);
        TextView title = (TextView)info.getChildAt(0);
        TextView author = (TextView)info.getChildAt(1);
        title.setText(video.getTitle());
        boolean showAuthor = !video.isChapter && !TextUtils.isEmpty(video.getAuthor());
        title.setMaxLines(showAuthor ? 1 : 2);
        author.setText(showAuthor ? video.getAuthor() : "");
        author.setVisibility(showAuthor ? android.view.View.VISIBLE : android.view.View.GONE);
        row.getChildAt(2).setVisibility(video.isChapter ? android.view.View.GONE : android.view.View.VISIBLE);
        row.getChildAt(2).setContentDescription(row.getContext().getString(R.string.pad_more_for,video.getTitle()));
        Glide.with(row).load(video.cardImageUrl).centerCrop().error(R.drawable.card_placeholder)
                .into((ImageView)artwork.getChildAt(0));
    }

    @Override public void onUnbindViewHolder(ViewHolder holder) {
        super.onUnbindViewHolder(holder);
        Glide.with(holder.view.getContext().getApplicationContext())
                .clear((ImageView)((FrameLayout)((LinearLayout)holder.view).getChildAt(0)).getChildAt(0));
    }
}
