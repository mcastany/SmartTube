package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import android.graphics.Color;
import android.graphics.Rect;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.util.ArrayList;
import java.util.List;

/** Scroll independently from the playback rows. The grip owns only gestures starting on it. */
final class PlayerSidePanel extends LinearLayout {
    private final PlaybackActivity host;
    private final PlaybackFragment player;
    private final LinearLayout body, items;
    private final ScrollView scroll;
    private final TextView grip, phoneTitle;
    private final Button related, chapters, details, tabPicker;
    private final int[] labels = {R.string.tablet_related,R.string.chapters,R.string.pad_video_info};
    private final Runnable tick = this::refresh;
    private Video current;
    private int tab, signature;
    private float fraction;
    private boolean side;
    private int width, height;

    PlayerSidePanel(PlaybackActivity host,PlaybackFragment player) {
        super(host);
        this.host = host;
        this.player = player;
        setBackgroundColor(0xff111115);
        setClickable(true);
        grip = text(22);
        grip.setGravity(Gravity.CENTER);
        grip.setContentDescription(host.getString(R.string.pad_resize_panel));
        grip.setFocusable(true);
        grip.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View view,AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(view,info);
                info.setClassName(SeekBar.class.getName());
                info.setScrollable(true);
                info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(
                        AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT,28,65,Math.round(fraction*100)));
                if (fraction < .65f) info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
                if (fraction > .28f) info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
            }
            @Override public boolean performAccessibilityAction(View view,int action,android.os.Bundle args) {
                if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) return adjust(.05f);
                if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) return adjust(-.05f);
                return super.performAccessibilityAction(view,action,args);
            }
        });
        grip.setOnTouchListener((v,e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                int size = side ? getRootView().getWidth() : getRootView().getHeight();
                float edge = side ? e.getRawX() : e.getRawY();
                fraction = Math.max(.28f,Math.min(.65f,1-edge/Math.max(1,size)));
                host.refreshTransport();
            }
            if (e.getActionMasked() == MotionEvent.ACTION_UP)
                host.getSharedPreferences("tablet_ui",0).edit().putFloat(key(),fraction).apply();
            return true;
        });
        addView(grip);
        body = new LinearLayout(host);
        body.setOrientation(VERTICAL);
        body.setPadding(0,0,dp(8),dp(10));
        addView(body);
        phoneTitle = text(17);
        phoneTitle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        phoneTitle.setMaxLines(2);
        phoneTitle.setEllipsize(TextUtils.TruncateAt.END);
        phoneTitle.setPadding(dp(16),0,dp(8),dp(4));
        phoneTitle.setVisibility(GONE);
        body.addView(phoneTitle,-1,-2);
        LinearLayout row = new LinearLayout(host);
        row.setGravity(Gravity.CENTER_VERTICAL);
        HorizontalScrollView strip = new HorizontalScrollView(host);
        strip.addView(row);
        LinearLayout header = new LinearLayout(host);
        header.addView(strip,new LayoutParams(0,-2,1));
        body.addView(header);
        related = button(row,R.string.tablet_related,() -> select(0));
        chapters = button(row,R.string.chapters,() -> select(1));
        details = button(row,R.string.pad_video_info,() -> select(2));
        tabPicker = button(header,labels[0],this::chooseTab);
        tabPicker.setText(host.getString(labels[0])+"  ▾");
        tabPicker.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        tabPicker.setLayoutParams(new LayoutParams(0,dp(56),1));
        tabPicker.setVisibility(GONE);
        Button dismiss = button(header,R.string.tablet_close,host::closeSidePanel);
        header.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            int required = dismiss.getMeasuredWidth();
            for (Button button : new Button[]{related,chapters,details}) {
                required += Math.max(dp(48), (int)Math.ceil(button.getPaint().measureText(button.getText().toString()))
                        + button.getPaddingLeft() + button.getPaddingRight());
            }
            boolean picker = r-l < required;
            strip.setVisibility(picker ? GONE : VISIBLE);
            tabPicker.setVisibility(picker ? VISIBLE : GONE);
        });
        dismiss.setLayoutParams(new LayoutParams(dp(48),dp(56)));
        dismiss.setPadding(0,0,0,0);
        dismiss.setText("×");
        dismiss.setTextSize(24);
        dismiss.setContentDescription(host.getString(R.string.tablet_close));
        scroll = new ScrollView(host);
        items = new LinearLayout(host);
        items.setOrientation(VERTICAL);
        scroll.addView(items);
        body.addView(scroll,new LayoutParams(-1,0,1));
        setVisibility(GONE);
    }

    private boolean adjust(float change) {
        float next = Math.max(.28f,Math.min(.65f,fraction+change));
        if (next == fraction) return false;
        fraction = next;
        host.getSharedPreferences("tablet_ui",0).edit().putFloat(key(),fraction).apply();
        host.refreshTransport();
        grip.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_SELECTED);
        return true;
    }

    private String key() { return side ? "sideFraction" : width < dp(600) ? "phoneFraction" : "bottomFraction"; }
    int extent(boolean landscape,int w,int h) {
        if (width != w || height != h || side != landscape) {
            side = landscape;
            width = w;
            height = h;
            boolean phone = Math.min(w,h) < dp(600);
            float initial = phone ? Math.max(.28f,Math.min(.65f,1f - dp(402)/(float)h)) : side ? .34f : .52f;
            fraction = host.getSharedPreferences("tablet_ui",0).getFloat(key(),initial);
            phoneTitle.setVisibility(phone && !side ? VISIBLE : GONE);
            for (Button tab : new Button[]{related,chapters,details}) {
                int inset = dp(phone ? 8 : 16);
                tab.setPadding(inset,0,inset,0);
                tab.setTextSize(phone ? 14 : 16);
            }
            setOrientation(side ? HORIZONTAL : VERTICAL);
            grip.setText(side ? "⋮" : "━");
            grip.setLayoutParams(new LayoutParams(side ? dp(48) : -1,side ? -1 : dp(48)));
            body.setLayoutParams(new LayoutParams(side ? 0 : -1,side ? -1 : 0,1f));
            signature = 0;
        }
        int size = side ? w : h;
        int minVideo = side ? (w < dp(780) ? 320 : 480) : (h >= dp(600) ? 320 : 200);
        int minPanel = side ? (w < dp(780) ? 276 : 300) : 180;
        int extent = Math.max(dp(minPanel),Math.min(size-dp(minVideo),Math.round(size*fraction)));
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams)getLayoutParams();
        if (lp.width != (side ? extent : -1) || lp.height != (side ? -1 : extent)) {
            lp.width = side ? extent : -1;
            lp.height = side ? -1 : extent;
            lp.gravity = side ? Gravity.RIGHT : Gravity.BOTTOM;
            setLayoutParams(lp);
        }
        return extent;
    }

    boolean contains(MotionEvent event) {
        Rect bounds = new Rect();
        return isShown() && getGlobalVisibleRect(bounds) && bounds.contains((int)event.getRawX(),(int)event.getRawY());
    }

    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
    private TextView text(int size) {
        TextView label = new TextView(host);
        label.setTextSize(size);
        label.setTextColor(Color.WHITE);
        return label;
    }

    private Button button(LinearLayout parent,int label,Runnable action) {
        Button b = new Button(host,null,android.R.attr.borderlessButtonStyle);
        b.setMinWidth(dp(48));
        b.setMinimumWidth(dp(48));
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(0xffff9588);
        b.setOnClickListener(v -> action.run());
        parent.addView(b,-2,dp(56));
        return b;
    }

    private void chooseTab() {
        PopupMenu popup = new PopupMenu(host,tabPicker);
        for (int i=0;i<labels.length;i++) popup.getMenu().add(0,i,0,labels[i]);
        popup.setOnMenuItemClickListener(item -> { select(item.getItemId()); return true; });
        popup.show();
    }

    void showRelated() { select(0); }

    private void select(int next) {
        tab = next;
        tabPicker.setText(host.getString(labels[next])+"  ▾");
        signature = 0;
        scroll.scrollTo(0,0);
        refresh();
    }

    @Override protected void onVisibilityChanged(View view,int visibility) {
        super.onVisibilityChanged(view,visibility);
        if (tick == null) return;
        removeCallbacks(tick);
        if (visibility == VISIBLE) post(tick);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    private void refresh() {
        removeCallbacks(tick);
        if (!isShown()) return;
        postDelayed(tick,1000);
        if (!player.isEngineInitialized()) return;
        Video playing = player.getVideo();
        if (playing == null) return;
        if (current != playing) {
            current = playing;
            signature = 0;
            scroll.scrollTo(0,0);
        }
        List<Video> entries = tab == 2 ? new ArrayList<>() : player.panelItems(tab == 1);
        int next = java.util.Objects.hash(playing.getTitle(),playing.description,entries.size(),tab);
        for (Video video : entries) next = 31*next + java.util.Objects.hash(video.videoId,video.title,video.startTimeMs);
        if (signature == next) return;
        signature = next;
        Button[] tabs = {related,chapters,details};
        for (int i=0;i<tabs.length;i++) {
            tabs[i].setTextColor(i == tab ? 0xffff9588 : 0xffc7c7cd);
            tabs[i].setSelected(i == tab);
        }
        int offset = scroll.getScrollY();
        items.removeAllViews();
        phoneTitle.setText(playing.getTitle());
        if (tab == 2) {
            if (phoneTitle.getVisibility() != VISIBLE) addText(playing.getTitle(),20);
            addText(playing.getAuthor(),16);
            LinearLayout actions = new LinearLayout(host);
            items.addView(actions);
            button(actions,R.string.pad_up_next,() -> PlayerPanel.open(host,player));
            if (!playing.isLive) button(actions,R.string.pad_mark,() -> PlayerPanel.bookmark(host,player));
            addText(playing.description,16);
        } else {
            if (tab == 1 && com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.captionSource(playing.videoId) != null)
                button(items,R.string.pad_transcript,() -> PlayerPanel.transcript(host,player));
            for (Video video : entries) {
                if (video.equals(playing) && tab == 0) continue;
                boolean chapter = tab == 1;
                LinearLayout line = new LinearLayout(host);
                line.setGravity(Gravity.CENTER_VERTICAL);
                line.setMinimumHeight(dp(64));
                line.setPadding(dp(6),dp(8),dp(6),dp(8));
                line.setBackgroundResource(android.R.drawable.list_selector_background);
                if (!chapter) {
                    ImageView image = new ImageView(host);
                    boolean narrow = side && getWidth() < dp(330);
                    line.addView(image,dp(narrow ? 76 : 104),dp(narrow ? 43 : 60));
                    Glide.with(host).load(video.getCardImageUrl()).centerCrop().into(image);
                }
                TextView title = text(15);
                title.setPadding(dp(10),0,dp(6),0);
                title.setMaxLines(3);
                title.setEllipsize(TextUtils.TruncateAt.END);
                title.setText((chapter ? android.text.format.DateUtils.formatElapsedTime(video.startTimeMs/1000)+"  " : "")+video.getTitle());
                line.addView(title,new LayoutParams(0,-2,1));
                line.setOnClickListener(v -> {
                    if (playing != player.getVideo()) return;
                    if (chapter) player.setPositionMs(video.startTimeMs);
                    else PlaybackPresenter.instance(host).onSuggestionItemClicked(video);
                });
                if (!chapter) line.setOnLongClickListener(v -> {
                    PlaybackPresenter.instance(host).onSuggestionItemLongClicked(video);
                    return true;
                });
                items.addView(line);
            }
            if (items.getChildCount() == 0) addText(host.getString(tab == 1 ? R.string.pad_no_chapters : R.string.pad_no_related),16);
        }
        scroll.post(() -> scroll.scrollTo(0,offset));
    }

    private void addText(String value,int size) {
        if (TextUtils.isEmpty(value)) return;
        TextView label = text(size);
        label.setText(value);
        label.setPadding(dp(12),dp(12),dp(12),dp(12));
        items.addView(label);
    }
}
