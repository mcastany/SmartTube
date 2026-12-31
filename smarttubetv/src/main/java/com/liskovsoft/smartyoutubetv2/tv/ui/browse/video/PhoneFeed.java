package com.liskovsoft.smartyoutubetv2.tv.ui.browse.video;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.leanback.widget.ListRow;
import androidx.leanback.widget.ObjectAdapter;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme;
import java.util.ArrayList;
import java.util.List;

/** A phone presentation of the existing Home shelves. The presenter still owns paging and selection. */
final class PhoneFeed extends RecyclerView {
    private final ObjectAdapter shelves;
    private final List<ObjectAdapter> observed = new ArrayList<>();
    private final List<Object> rows = new ArrayList<>();
    private final TabletTheme colors;
    private android.os.Bundle scroll;
    private boolean restorePending;
    private final Runnable fallback=()->restoreAnchor(true);
    private void cancelRestore(){
        restorePending=false;
        removeCallbacks(fallback);
    }
    void bindHome(android.os.Bundle state){
        if(scroll==state)return;
        scroll=state;
        cancelRestore();
        if(state==null){
            resumeAnchor=null;
            resumeOffset=0;
            return;
        }
        resumeAnchor=state.getString("resume");
        resumeOffset=state.getInt("resumeOffset");
        restorePending=state.containsKey("position");
        observer.onChanged();
    }
    private void saveAnchor(LinearLayoutManager layout){
        if(scroll==null || !isShown())return;
        int pos=layout.findFirstVisibleItemPosition();
        View child=layout.findViewByPosition(pos);
        if(child==null || pos<0 || pos>=rows.size())return;
        scroll.putInt("position",pos);
        scroll.putString("shelf",rows.get(pos) instanceof ObjectAdapter?null:shelf(pos));
        scroll.putInt("top",child.getTop()-getPaddingTop());
        Object row=rows.get(pos);
        scroll.putString("id",row instanceof Video?((Video)row).videoId:null);
        scroll.putString("next",nearby(pos,1));
        scroll.putString("previous",nearby(pos,-1));
    }
    private String nearby(int pos,int delta){
        for(int i=pos+delta;i>=0 && i<rows.size();i+=delta)
            if(rows.get(i) instanceof Video)return ((Video)rows.get(i)).videoId;
        return null;
    }
    private String shelf(int pos){
        for(int i=pos;i>=0;i--)if(rows.get(i) instanceof ListRow){
            ListRow row=(ListRow)rows.get(i);
            return row.getHeaderItem()==null?null:row.getHeaderItem().getName();
        }
        return null;
    }
    private int match(String id){
        String title=scroll.getString("shelf");
        int best=-1,score=Integer.MIN_VALUE;
        String current=null;
        for(int i=0;i<rows.size();i++){
            Object row=rows.get(i);
            if(row instanceof ListRow)current=shelf(i);
            if(id==null ? !(row instanceof ListRow) : !(row instanceof Video) || !id.equals(((Video)row).videoId))continue;
            boolean same=title!=null && title.equals(current);
            if(title!=null && !same)continue;
            int rank=same?4:0;
            if(scroll.getString("next")!=null && scroll.getString("next").equals(nearby(i,1)))rank++;
            if(scroll.getString("previous")!=null && scroll.getString("previous").equals(nearby(i,-1)))rank++;
            if(rank>score || (rank==score && Math.abs(i-scroll.getInt("position"))<Math.abs(best-scroll.getInt("position")))){
                best=i;
                score=rank;
            }
        }
        return best;
    }
    private int locate(String id){
        return id==null ? -1 : match(id);
    }
    private void restoreAnchor(boolean settled){
        if(scroll==null || !restorePending || rows.isEmpty())return;
        String id=scroll.getString("id");
        int pos=id==null && scroll.getString("shelf")==null?scroll.getInt("position"):match(id);
        if(settled && pos<0)pos=locate(scroll.getString("next"));
        if(settled && pos<0)pos=locate(scroll.getString("previous"));
        if(pos>=0 && pos<rows.size()){
            ((LinearLayoutManager)getLayoutManager()).scrollToPositionWithOffset(pos,scroll.getInt("top"));
            cancelRestore();
        }else if(!settled){
            removeCallbacks(fallback);
            postDelayed(fallback,1200);
        }
        // Keep waiting for the actual title if every known neighbour is absent.

    }
    private String resumeAnchor;
    private int resumeOffset;
    private Video failedPage;
    private final Object retry = new Object();
    private final Runnable rebuild = this::rebuild;
    private final ObjectAdapter.DataObserver observer = new ObjectAdapter.DataObserver() {
        @Override public void onChanged() {
            removeCallbacks(rebuild);
            post(rebuild);
        }
    };

    interface Loader { void load(Video video,Runnable failed); }
    private final Loader loader;
    private Video requested;
    @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
        super.onLayout(changed,left,top,right,bottom);
        if(!canScrollVertically(1) && !canScrollVertically(-1))post(fill);
    }
    private final Runnable fill=()->{
        if(isAttachedToWindow() && isShown() && getHeight()>0 && !canScrollVertically(1) && !canScrollVertically(-1))
            requestPage((LinearLayoutManager)getLayoutManager());
    };
    private void requestPage(LinearLayoutManager layout){
        int end = rows.size() - 1;
        if (end < 0 || layout.findLastVisibleItemPosition() < end - 3) return;
        Object last = rows.get(end);
        if (last instanceof Video && last != requested) {
            com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup group=((Video)last).getGroup();
            if(group==null || TextUtils.isEmpty(group.getNextPageKey()))return;
            requested = (Video) last;
            Video target = requested;
            loader.load(target, () -> {
                if (isAttachedToWindow() && !rows.isEmpty() && rows.get(rows.size()-1) == target) {
                    failedPage = target;
                    observer.onChanged();
                }
            });
        }
    }

    PhoneFeed(Context context, ObjectAdapter shelves) {
        this(context,shelves,(target,failed)->BrowsePresenter.instance(context).loadShelfPage(target,failed));
    }

    PhoneFeed(Context context, ObjectAdapter shelves, Loader loader) {
        super(context);
        this.loader=loader;
        this.shelves = shelves;
        colors = TabletTheme.of(context);
        setBackgroundColor(colors.background);
        LinearLayoutManager layout = new LinearLayoutManager(context);
        setLayoutManager(layout);
        addOnScrollListener(new OnScrollListener() {

            @Override public void onScrollStateChanged(RecyclerView view,int state){
                if(state==SCROLL_STATE_DRAGGING)cancelRestore();
            }
            @Override public void onScrolled(RecyclerView view, int dx, int dy) {
                if(dy!=0){cancelRestore();saveAnchor(layout);}
                if(dy>0)requestPage(layout);
            }
        });
        setItemAnimator(null);
        setAdapter(new Adapter<Holder>() {
            @Override public int getItemCount() { return rows.size(); }
            @Override public Holder onCreateViewHolder(ViewGroup parent, int type) {
                LinearLayout box = new LinearLayout(context);
                box.setOrientation(LinearLayout.VERTICAL);
                box.setLayoutParams(new RecyclerView.LayoutParams(-1,-2));
                box.setPadding(dp(16),dp(6),dp(16),dp(10));
                return new Holder(box);
            }
            @Override public void onBindViewHolder(Holder holder, int position) {
                LinearLayout box = (LinearLayout) holder.itemView;
                box.removeAllViews();
                Object item = rows.get(position);
                if (item == retry) {
                    Button button = new Button(context);
                    button.setText(R.string.tablet_retry);
                    button.setOnClickListener(v -> {
                        Video target = failedPage;
                        if (target == null) return;
                        failedPage = null;
                        observer.onChanged();
                        loader.load(target, () -> {
                            if (isAttachedToWindow()) { failedPage = target; observer.onChanged(); }
                        });
                    });
                    box.addView(button);
                } else if (item instanceof ListRow) header(box,(ListRow)item);
                else if (item instanceof ObjectAdapter) resume(box,(ObjectAdapter)item);
                else card(box,(Video)item,false);
            }
        });
    }

    private static final class Holder extends RecyclerView.ViewHolder {
        Holder(View view) { super(view); }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        shelves.registerObserver(observer);
        observer.onChanged();
    }

    private void unsubscribe() {
        for (ObjectAdapter adapter : observed) adapter.unregisterObserver(observer);
        observed.clear();
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(rebuild);
        removeCallbacks(fill);
        requested=null;
        removeCallbacks(fallback);
        shelves.unregisterObserver(observer);
        unsubscribe();
        super.onDetachedFromWindow();
    }

    private void rebuild() {
        unsubscribe();
        rows.clear();
        for (int i=0; i<shelves.size(); i++) {
            if (!(shelves.get(i) instanceof ListRow)) continue;
            ListRow row = (ListRow) shelves.get(i);
            ObjectAdapter videos = row.getAdapter();
            if (!observed.contains(videos)) {
                observed.add(videos);
                videos.registerObserver(observer);
            }
            if (videos.size()==0) continue;
            String title = row.getHeaderItem() == null ? null : row.getHeaderItem().getName();
            if (!TextUtils.isEmpty(title)) rows.add(row);
            if (getContext().getString(R.string.tablet_continue).equals(title)) rows.add(videos);
            else for (int j=0; j<videos.size(); j++) {
                Object video = videos.get(j);
                if (video instanceof Video) rows.add(video);
            }
        }
        if (failedPage != null && !rows.isEmpty() && rows.get(rows.size()-1) == failedPage) rows.add(retry);
        else failedPage = null;
        getAdapter().notifyDataSetChanged();
        restoreAnchor(false);
    }

    private int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }

    private TextView label(CharSequence text, int size, boolean bold) {
        TextView view = new TextView(getContext());
        view.setText(text);
        view.setTextColor(bold ? colors.text : colors.muted);
        view.setTextSize(size);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setMaxLines(bold ? 2 : 1);
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }

    private void header(LinearLayout box,ListRow row) {
        String title = row.getHeaderItem().getName();
        LinearLayout line = new LinearLayout(getContext());
        line.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading = label(title,21,true);
        heading.setPaddingRelative(0,0,dp(14),0);
        androidx.core.view.ViewCompat.setAccessibilityHeading(heading,true);
        line.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        if (row.getAdapter().size() > 1 && row.getAdapter() instanceof com.liskovsoft.smartyoutubetv2.tv.adapter.VideoGroupObjectAdapter
                && getContext() instanceof com.liskovsoft.smartyoutubetv2.tv.ui.browse.BrowseActivity) {
            TextView all = label(getContext().getString(R.string.pad_all_row),14,true);
            all.setTextColor(colors.accent);
            all.setGravity(Gravity.CENTER);
            all.setMinWidth(dp(64));
            all.setContentDescription(title + " · " + all.getText());
            com.liskovsoft.smartyoutubetv2.tv.util.TapGuard.install(all);
            all.setOnClickListener(v -> ((com.liskovsoft.smartyoutubetv2.tv.ui.browse.BrowseActivity)getContext())
                    .showShelf(title,(com.liskovsoft.smartyoutubetv2.tv.adapter.VideoGroupObjectAdapter)row.getAdapter()));
            all.setMinHeight(dp(48));
            line.addView(all,-2,-2);
        }
        box.addView(line,-1,-2);
    }

    private void resume(LinearLayout box, ObjectAdapter videos) {
        HorizontalScrollView scroll = new HorizontalScrollView(getContext());
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(getContext());
        scroll.addView(row);
        int width = Math.max(dp(110),(getWidth()-dp(44))/2);
        for (int i=0; i<videos.size(); i++) {
            if (!(videos.get(i) instanceof Video)) continue;
            LinearLayout tile = new LinearLayout(getContext());
            tile.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(width,-2);
            if (i>0) lp.setMarginStart(dp(12));
            row.addView(tile,lp);
            card(tile,(Video)videos.get(i),true);
        }
        final int stride = width + dp(12);
        String anchor = resumeAnchor;
        int offset = resumeOffset;
        scroll.getViewTreeObserver().addOnScrollChangedListener(() -> {
            int x = scroll.getScrollX();
            int index = x / stride;
            if (index >= 0 && index < videos.size() && videos.get(index) instanceof Video) {
                resumeAnchor = ((Video)videos.get(index)).videoId;
                resumeOffset = x % stride;
                if(this.scroll!=null){
                    this.scroll.putString("resume",resumeAnchor);
                    this.scroll.putInt("resumeOffset",resumeOffset);
                }
            }
        });
        box.addView(scroll,-1,-2);
        if (anchor != null) scroll.post(() -> {
            for (int i=0; i<videos.size(); i++) {
                if (videos.get(i) instanceof Video && anchor.equals(((Video)videos.get(i)).videoId)) {
                    scroll.scrollTo(i * stride + offset,0);
                    break;
                }
            }
        });
    }

    private void card(LinearLayout parent, Video video, boolean compact) {
        Context context = getContext();
        LinearLayout tile = new LinearLayout(context);
        tile.setOrientation(LinearLayout.VERTICAL);
        parent.addView(tile,-1,-2);
        FrameLayout art = new FrameLayout(context) {
            @Override protected void onMeasure(int w,int h) {
                super.onMeasure(w,MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(w)*9/16,MeasureSpec.EXACTLY));
            }
        };
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(colors.surface);
        bg.setCornerRadius(dp(12));
        art.setBackground(bg);
        art.setClipToOutline(true);
        tile.addView(art,-1,-2);
        ImageView image = new ImageView(context);
        art.addView(image,-1,-1);
        Glide.with(image).load(video.getCardImageUrl()).centerCrop().into(image);
        long duration = video.getDurationMs();
        String subtitle = video.getSecondTitle() == null ? video.getAuthor() : video.getSecondTitle().toString();
        if (compact && video.videoId != null) {
            VideoStateService.State state = com.liskovsoft.smartyoutubetv2.common.app.presenters.ResumeLibrary.position(
                    context,video.videoId,VideoStateService.instance(context).getByVideoId(video.videoId));
            if (state != null && state.durationMs > state.positionMs) {
                duration = state.durationMs;
                subtitle = context.getString(R.string.phone_left,DateUtils.formatElapsedTime((duration-state.positionMs)/1000));
            }
        }
        String badge = duration > 0 ? DateUtils.formatElapsedTime(duration/1000) : video.badge;
        if (!TextUtils.isEmpty(badge)) {
            TextView time = label(badge,12,true);
            time.setTextColor(0xffffffff);
            time.setBackgroundColor(0xcc000000);
            time.setPadding(dp(4),0,dp(4),0);
            FrameLayout.LayoutParams badgeLp = new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END);
            badgeLp.setMarginEnd(dp(6));
            badgeLp.bottomMargin=dp(7);
            art.addView(time,badgeLp);
        }
        if (video.percentWatched>0) {
            ProgressBar progress = new ProgressBar(context,null,android.R.attr.progressBarStyleHorizontal);
            progress.setProgressTintList(android.content.res.ColorStateList.valueOf(colors.accent));
            progress.setProgress(Math.round(video.percentWatched));
            art.addView(progress,new FrameLayout.LayoutParams(-1,dp(5),Gravity.BOTTOM));
        }
        LinearLayout info = new LinearLayout(context);
        tile.addView(info,-1,-2);
        LinearLayout labels = new LinearLayout(context);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPadding(0,dp(7),0,0);
        info.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        labels.addView(label(video.getTitle(),compact ? 15 : 17,true));
        labels.addView(label(subtitle,13,false));
        com.liskovsoft.smartyoutubetv2.tv.util.TapGuard.install(tile);
        tile.setOnClickListener(v -> BrowsePresenter.instance(context).onVideoItemClicked(video));
        tile.setOnLongClickListener(v -> {
            BrowsePresenter.instance(context).onVideoItemLongClicked(video);
            return true;
        });
        if (!compact) {
            TextView menu = label("⋮",23,true);
            menu.setContentDescription(context.getString(R.string.phone_more));
            menu.setGravity(Gravity.CENTER);
            menu.setOnClickListener(v -> tile.performLongClick());
            info.addView(menu,dp(48),dp(48));
        }
    }
}
