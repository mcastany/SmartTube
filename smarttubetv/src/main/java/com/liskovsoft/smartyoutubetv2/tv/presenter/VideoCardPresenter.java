package com.liskovsoft.smartyoutubetv2.tv.presenter;

import com.liskovsoft.smartyoutubetv2.tv.util.TabletUi;
import android.app.Activity;
import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.os.Build.VERSION;
import android.util.Pair;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.leanback.widget.Presenter;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.utils.ClickbaitRemover;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.presenter.base.LongClickPresenter;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.GridFragmentHelper;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.complexcardview.ComplexImageCardView;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

/*
 * A CardPresenter is used to generate Views and bind Objects to them on demand.
 * It contains an Image CardView
 */
public class VideoCardPresenter extends LongClickPresenter {
    private static final String TAG = VideoCardPresenter.class.getSimpleName();
    private int mDefaultBackgroundColor = -1;
    private int mDefaultTextColor = -1;
    private int mSelectedBackgroundColor = -1;
    private int mSelectedTextColor = -1;
    private int mCardPreviewType;
    private int mThumbQuality;
    private Pair<Integer, Integer> gridSize;

    public void setGridSize(int width, int height) {
        gridSize = new Pair<>(width, height);
    }

    protected final Pair<Integer, Integer> cardSize(Context context) {
        return gridSize != null ? gridSize : getCardDimensPx(context);
    }

    private int mWidth;
    private int mHeight;

    @Override
    public ViewHolder onCreateViewHolder(ViewGroup parent) {
        Context context = parent.getContext();

        mDefaultBackgroundColor =
            ContextCompat.getColor(context, Helpers.getThemeAttr(context, R.attr.cardDefaultBackground));
        mDefaultTextColor =
                ContextCompat.getColor(context, R.color.card_default_text);
        mSelectedBackgroundColor =
                ContextCompat.getColor(context, Helpers.getThemeAttr(context, R.attr.cardSelectedBackground));
        mSelectedTextColor =
                ContextCompat.getColor(context, R.color.card_selected_text_grey);

        mCardPreviewType = getCardPreviewType(context);
        mThumbQuality = getThumbQuality(context);

        boolean isCardMultilineTitleEnabled = isCardMultilineTitleEnabled(context);
        boolean isCardMultilineSubtitleEnabled = isCardMultilineSubtitleEnabled(context);
        boolean isCardTextAutoScrollEnabled = isCardTextAutoScrollEnabled(context);
        float cardTextScrollSpeed = getCardTextScrollSpeed(context);

        updateDimensions(context);

        ComplexImageCardView cardView = new ComplexImageCardView(context) {
            @Override
            public void setSelected(boolean selected) {
                updateCardBackgroundColor(this, selected);
                super.setSelected(selected);
            }
        };

        cardView.setTitleLinesNum(TabletUi.enabled(context) ? 3 : isCardMultilineTitleEnabled ? 2 : 1);
        cardView.setContentLinesNum(isCardMultilineSubtitleEnabled ? 2 : 1);
        cardView.enableTextAutoScroll(isCardTextAutoScrollEnabled);
        cardView.setTextScrollSpeed(cardTextScrollSpeed);
        cardView.setFocusable(true);
        cardView.setFocusableInTouchMode(!TabletUi.enabled(parent.getContext()));
        cardView.enableBadge(isBadgeEnabled());
        cardView.enableTitle(isTitleEnabled());
        cardView.enableContent(isContentEnabled());
        cardView.setBackgroundColor(mDefaultBackgroundColor); // background is temporarily visible during animations
        //if (VERSION.SDK_INT >= 23 && MainUIData.instance(context).isUiTweakEnabled(MainUIData.UI_TWEAK_ROUNDED_CORNERS)) {
        //    cardView.setForeground(ContextCompat.getDrawable(context, R.drawable.lb_card_outline));
        //}
        styleTabletCard(cardView);
        updateCardBackgroundColor(cardView, false);
        if (TabletUi.enabled(context)) {
            addOptions(cardView);
            android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
            shape.setCornerRadius(10 * context.getResources().getDisplayMetrics().density);
            shape.setColor(mDefaultBackgroundColor);
            cardView.setBackground(shape);
            cardView.setClipToOutline(true);
            if (android.os.Build.VERSION.SDK_INT >= 23) {
                cardView.setForeground(new android.graphics.drawable.RippleDrawable(
                        android.content.res.ColorStateList.valueOf(0x33ffffff), null, shape.getConstantState().newDrawable()));
            }
        }
        return new ViewHolder(cardView);
    }

    private void addOptions(ComplexImageCardView card) {
        Context context = card.getContext();
        android.widget.RelativeLayout image = card.findViewById(R.id.main_image_wrapper);
        int size = Math.round(52 * context.getResources().getDisplayMetrics().density);
        android.widget.TextView more = new android.widget.TextView(context);
        more.setTag("tablet_more");
        more.setText("⋮");
        more.setTextSize(22);
        more.setTextColor(0xffffffff);
        more.setGravity(android.view.Gravity.CENTER);
        more.setContentDescription(context.getString(R.string.context_menu));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        bg.setColor(0xb3000000);
        more.setBackground(new android.graphics.drawable.InsetDrawable(bg, size / 6));
        more.setOnClickListener(v -> card.performLongClick());
        android.widget.RelativeLayout.LayoutParams params =
                new android.widget.RelativeLayout.LayoutParams(size, size);
        params.addRule(android.widget.RelativeLayout.ALIGN_PARENT_END);
        image.addView(more, params);
        android.widget.TextView transfer = new android.widget.TextView(context);
        transfer.setTag("download_state");
        transfer.setTextSize(12);
        transfer.setTextColor(0xffffffff);
        transfer.setPadding(size/6,size/12,size/6,size/12);
        transfer.setBackgroundColor(0xdd17171a);
        android.widget.RelativeLayout.LayoutParams badge = new android.widget.RelativeLayout.LayoutParams(-2,-2);
        badge.addRule(android.widget.RelativeLayout.ALIGN_PARENT_BOTTOM);
        badge.addRule(android.widget.RelativeLayout.ALIGN_PARENT_START);
        image.addView(transfer,badge);
        OfflineVideos.observe(transfer, () -> renderTransfer(transfer));
    }

    private static void renderTransfer(android.widget.TextView label) {
        String id = (String) label.getTag(R.id.main_image_wrapper);
        String status = id != null ? OfflineVideos.progress(id) : null;
        Video item = (Video)label.getTag(R.id.title_text);
        Context context = label.getContext();
        java.util.List<String> badges = new java.util.ArrayList<>();
        if (status != null) badges.add("↓ " + OfflineVideos.statusLabel(context,status));
        else if (OfflineVideos.saved(context,id)) badges.add("↓ " + context.getString(R.string.pad_complete));
        if (item != null && item.percentWatched >= 95) badges.add("✓ " + context.getString(R.string.pad_seen));
        if (item != null && com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist.instance().containsAfterCurrent(item))
            badges.add(context.getString(R.string.tablet_queued));
        label.setVisibility(badges.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
        label.setMaxLines(1);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        label.setText(android.text.TextUtils.join(" · ",badges));
    }

    private void quickMenu(android.view.View anchor,ComplexImageCardView card,Video video) {
        Context context = anchor.getContext();
        if (!video.hasVideo() || video.isChapter || video.isPlaylistAsChannel() ||
                com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData.instance(context).isChildModeEnabled()) {
            card.performLongClick();
            return;
        }
        android.widget.PopupMenu popup = new android.widget.PopupMenu(new android.view.ContextThemeWrapper(
                context,android.R.style.Theme_Material),anchor);
        android.view.Menu menu = popup.getMenu();
        if (!video.isLive && !video.isUpcoming && !OfflineVideos.saved(context,video.videoId)
                && OfflineVideos.progress(video.videoId) == null)
            menu.add(R.string.tablet_download_one).setOnMenuItemClickListener(i -> {
                OfflineVideos.save(context,video);
                return true;
            });
        com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist queue =
                com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist.instance();
        if (!video.equals(queue.getCurrent()) && MainUIData.instance(context).isMenuItemEnabled(MainUIData.MENU_ITEM_ADD_TO_QUEUE)) {
            boolean queued = queue.containsAfterCurrent(video);
            menu.add(queued ? R.string.remove_from_playback_queue : R.string.add_to_playback_queue).setOnMenuItemClickListener(i -> {
                if (queued) queue.remove(video); else queue.add(video);
                android.widget.TextView badge = card.findViewWithTag("download_state");
                if (badge != null) renderTransfer(badge);
                return true;
            });
        }
        com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager manager =
                com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance();
        if (manager.getSelectedAccount() != null)
            menu.add(R.string.add_video_to_watch_later).setOnMenuItemClickListener(i -> {
                manager.addToWatchLaterPlaylist(video);
                return true;
            });
        menu.add(R.string.pad_more_actions).setOnMenuItemClickListener(i -> card.performLongClick());
        popup.show();
    }

    protected void styleTabletCard(ComplexImageCardView cardView) {
        if (TabletUi.enabled(cardView.getContext())) {
            TextView title = cardView.findViewById(R.id.title_text);
            TextView subtitle = cardView.findViewById(R.id.content_text);
            if (title != null) {
                title.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
                title.setTextSize(15);
                title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            }
            if (subtitle != null) subtitle.setTextSize(12);
            cardView.enableTextAutoScroll(false);
        }
    }

    private void updateCardBackgroundColor(ComplexImageCardView view, boolean selected) {
        boolean tablet = TabletUi.enabled(view.getContext());
        if (tablet && view.isInTouchMode()) selected = false;
        int backgroundColor = selected ? mSelectedBackgroundColor : mDefaultBackgroundColor;
        int textColor = selected ? mSelectedTextColor : mDefaultTextColor;

        // Both background colors should be set because the view's
        // background is temporarily visible during animations.
        // NOTE: has visual bug with rounded corners
        //view.setBackgroundColor(backgroundColor);

        View infoField = view.findViewById(R.id.info_field);
        if (infoField != null) {
            infoField.setBackgroundColor(backgroundColor);
        }

        TextView titleText = view.findViewById(R.id.title_text);
        if (titleText != null) {
            titleText.setTextColor(textColor);
        }
        TextView contentText = view.findViewById(R.id.content_text);
        if (contentText != null) {
            contentText.setTextColor(tablet && !selected ? 0xffb7b7bf : textColor);
        }
    }

    @Override
    public void onBindViewHolder(Presenter.ViewHolder viewHolder, Object item) {
        super.onBindViewHolder(viewHolder, item);

        if (TabletUi.enabled(viewHolder.view.getContext())) updateDimensions(viewHolder.view.getContext());
        Video video = (Video) item;

        ComplexImageCardView cardView = (ComplexImageCardView) viewHolder.view;
        Context context = cardView.getContext();

        styleTabletCard(cardView);
        cardView.setTitleText(video.getTitle());
        cardView.setContentText(video.getSecondTitle());
        if (TabletUi.enabled(context)) {
            android.widget.TextView transfer = cardView.findViewWithTag("download_state");
            if (transfer != null) {
                transfer.setTag(R.id.main_image_wrapper,video.videoId);
                transfer.setTag(R.id.title_text,video);
                renderTransfer(transfer);
            }
            android.view.View more = cardView.findViewWithTag("tablet_more");
            if (more != null) {
                more.setContentDescription(context.getString(R.string.pad_more_for, video.getTitle()));
                more.setOnClickListener(v -> quickMenu(v,cardView,video));
                if (android.os.Build.VERSION.SDK_INT >= 26) more.setTooltipText(context.getString(R.string.context_menu));
            }
            android.view.View metadata = cardView.findViewById(R.id.content_text);
            if (metadata != null) {
                boolean link = video.channelId != null && !video.channelId.isEmpty();
                metadata.setOnClickListener(link ? v ->
                        com.liskovsoft.smartyoutubetv2.common.app.presenters.ChannelPresenter.instance(context).openChannel(video) : null);
                metadata.setClickable(link);
            }
        }
        // Count progress that very close to zero. E.g. when user closed video immediately.
        cardView.setProgress(video.percentWatched > 0 && video.percentWatched < 1 ? 1 : Math.round(video.percentWatched));
        cardView.setBadgeText(
                video.hasNewContent ? context.getString(R.string.badge_new_content) :
                video.isLive ? context.getString(R.string.badge_live) :
                video.isShorts ? context.getString(R.string.header_shorts).toUpperCase() :
                video.badge
        );
        cardView.setBadgeColor(video.hasNewContent || video.isLive || video.isUpcoming ?
                ContextCompat.getColor(context, R.color.dark_red) : ContextCompat.getColor(context, R.color.black));

        if (mCardPreviewType != MainUIData.CARD_PREVIEW_DISABLED) {
            cardView.setPreview(video);
            cardView.setMute(mCardPreviewType == MainUIData.CARD_PREVIEW_MUTED);
        }

        cardView.setMainImageDimensions(mWidth, mHeight);

        if (context instanceof Activity && ((Activity) context).isDestroyed()) {
            // Glide.with(context): IllegalArgumentException: You cannot start a load for a destroyed activity
            return;
        }

        Glide.with(context)
                //.asBitmap() // disable animation (webp, gif)
                .load(ClickbaitRemover.updateThumbnail(video, mThumbQuality))
                //.placeholder(mDefaultCardImage)
                .apply(ViewUtil.glideOptions())
                // improve image compression on low end devices
                .override(mWidth, mHeight)
                // com.liskovsoft.smartyoutubetv2.tv.util.CacheGlideModule
                // Cache makes app crashing on old android versions
                .diskCacheStrategy(VERSION.SDK_INT > 21 ? DiskCacheStrategy.ALL : DiskCacheStrategy.NONE)
                .listener(mErrorListener)
                .error(
                    // Updated thumbnail url not found
                    Glide.with(context)
                        .load(video.cardImageUrl) // always working
                        //.placeholder(mDefaultCardImage)
                        .apply(ViewUtil.glideOptions())
                        .listener(mErrorListener)
                        .error(R.drawable.card_placeholder) // R.color.lb_grey
                )
                .into(cardView.getMainImageView());
    }

    @Override
    public void onUnbindViewHolder(Presenter.ViewHolder viewHolder) {
        super.onUnbindViewHolder(viewHolder);

        ComplexImageCardView cardView = (ComplexImageCardView) viewHolder.view;

        // Remove references to images so that the garbage collector can free up memory.
        cardView.setBadgeImage(null);
        cardView.setMainImage(null);

        // Cleanup Glide resources. https://chatgpt.com/share/682120c5-e428-8010-b848-371b2dec0cd5
        Glide.with(cardView.getContext().getApplicationContext()).clear(cardView.getMainImageView());
    }

    private void updateDimensions(Context context) {
        Pair<Integer, Integer> dimens = cardSize(context);

        mWidth = dimens.first;
        mHeight = dimens.second;
    }
    
    protected Pair<Integer, Integer> getCardDimensPx(Context context) {
        return GridFragmentHelper.getCardDimensPx(context, R.dimen.card_width, R.dimen.card_height, MainUIData.instance(context).getVideoGridScale());
    }

    protected boolean isCardTextAutoScrollEnabled(Context context) {
        return MainUIData.instance(context).isCardTextAutoScrollEnabled();
    }

    protected int getCardPreviewType(Context context) {
        return MainUIData.instance(context).getCardPreviewType();
    }

    protected boolean isCardMultilineTitleEnabled(Context context) {
        return MainUIData.instance(context).isCardMultilineTitleEnabled();
    }

    protected boolean isCardMultilineSubtitleEnabled(Context context) {
        return MainUIData.instance(context).isCardMultilineSubtitleEnabled();
    }

    protected float getCardTextScrollSpeed(Context context) {
        return MainUIData.instance(context).getCardTextScrollSpeed();
    }

    protected int getThumbQuality(Context context) {
        return MainUIData.instance(context).getThumbQuality();
    }

    protected boolean isContentEnabled() {
        return true;
    }

    protected boolean isTitleEnabled() {
        return true;
    }

    protected boolean isBadgeEnabled() {
        return true;
    }

    private final RequestListener<Drawable> mErrorListener = new RequestListener<Drawable>() {
        @Override
        public boolean onLoadFailed(@Nullable GlideException e, Object model, Target<Drawable> target, boolean isFirstResource) {
            Log.e(TAG, "Glide load failed: " + e);
            return false;
        }

        @Override
        public boolean onResourceReady(Drawable resource, Object model, Target<Drawable> target, DataSource dataSource, boolean isFirstResource) {
            return false;
        }
    };

    private final RequestListener<Bitmap> mErrorListener2 = new RequestListener<Bitmap>() {
        @Override
        public boolean onLoadFailed(@Nullable GlideException e, Object model, Target<Bitmap> target, boolean isFirstResource) {
            Log.e(TAG, "Glide load failed: " + e);
            return false;
        }

        @Override
        public boolean onResourceReady(Bitmap resource, Object model, Target<Bitmap> target, DataSource dataSource, boolean isFirstResource) {
            return false;
        }
    };
}
