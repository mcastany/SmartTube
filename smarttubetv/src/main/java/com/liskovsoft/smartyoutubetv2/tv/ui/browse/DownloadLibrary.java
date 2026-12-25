package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.text.format.Formatter;
import android.view.*;
import android.widget.*;
import androidx.leanback.widget.Presenter;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.presenter.DownloadCardPresenter;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.TabletCardLayout;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.Card;
import java.util.*;

public final class DownloadLibrary extends LinearLayout {
    static void show(Activity host,boolean select) { show(host,select,""); }
    public static void show(Activity host,boolean select,String query) {
        if (host instanceof BrowseActivity) ((BrowseActivity)host).openLibrary(query,select);
        else if (OfflineVideos.hasLibrary(host)) {
            android.app.Dialog page = new android.app.Dialog(host,android.R.style.Theme_Material_NoActionBar);
            page.setContentView(new DownloadLibrary(host,query,select,page::dismiss,null));
            page.show();
        }
    }

    private final Activity host;
    private final List<Card> all = new ArrayList<>(), matches = new ArrayList<>();
    private final Set<String> selected = new HashSet<>();
    private final DownloadCardPresenter presenter = new DownloadCardPresenter();
    private final Cards adapter = new Cards();
    private final TextView summary;
    private final EditText search;
    private final Spinner status;
    private final Button select, delete, pause, retry;
    private final ProgressBar usage;
    private boolean selecting;

    DownloadLibrary(Activity host,String initial,boolean selecting,Runnable back,String key) {
        super(host);
        if (key != null) selected.add(key);
        this.host = host;
        this.selecting = selecting;
        setOrientation(VERTICAL);
        setPadding(dp(16),dp(8),dp(16),0);
        setClickable(true);
        setFocusableInTouchMode(true);
        setBackgroundColor(0xff0c0c10);
        LinearLayout header = new LinearLayout(host);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageButton up = new ImageButton(host,null,android.R.attr.borderlessButtonStyle);
        up.setImageResource(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        up.setColorFilter(Color.WHITE);
        up.setContentDescription(host.getString(R.string.tablet_back));
        up.setOnClickListener(v -> back.run());
        header.addView(up,dp(48),dp(48));
        TextView title = new TextView(host);
        title.setText(R.string.tablet_manage);
        title.setTextSize(20);
        title.setTextColor(Color.WHITE);
        header.addView(title,new LayoutParams(0,-2,1));
        addView(header,-1,-2);
        summary = new TextView(host);
        summary.setTextColor(0xffdadade);
        addView(summary);
        usage = new ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal);
        usage.setMax(1000);
        addView(usage,-1,dp(12));

        LinearLayout filters = new LinearLayout(host);
        filters.setGravity(Gravity.CENTER_VERTICAL);
        search = new EditText(host);
        search.setHint(R.string.pad_search_library);
        search.setTextColor(Color.WHITE);
        search.setHintTextColor(0xffafafb8);
        search.setSingleLine();
        search.setText(initial);
        filters.addView(search,new LayoutParams(0,-2,1));
        status = new Spinner(host,Spinner.MODE_DROPDOWN);
        String[] types = {str(R.string.pad_any),str(R.string.pad_transferring),str(R.string.pad_waiting_jobs),
                str(R.string.tablet_paused),str(R.string.tablet_failed),str(R.string.pad_complete),str(R.string.pad_cleanup_ready)};
        status.setAdapter(new ArrayAdapter<>(new ContextThemeWrapper(host,android.R.style.Theme_Material),
                android.R.layout.simple_spinner_dropdown_item,types));
        filters.addView(status,new LayoutParams(0,dp(50),1));
        addView(filters);
        HorizontalScrollView strip = new HorizontalScrollView(host);
        LinearLayout actions = new LinearLayout(host);
        strip.addView(actions);
        addView(strip,-1,-2);
        select = button(actions,R.string.tablet_select,() -> {
            this.selecting = !this.selecting;
            selected.clear();
            filter();
        });
        delete = button(actions,R.string.tablet_delete,this::confirmDelete);
        button(actions,R.string.tablet_sort,() -> {
            String[] options = {str(R.string.tablet_newest),str(R.string.tablet_largest),str(R.string.tablet_longest),str(R.string.pad_by_channel)};
            new AlertDialog.Builder(host,R.style.TabletDialog).setTitle(R.string.tablet_sort)
                    .setItems(options,(dialog,i) -> { OfflineVideos.sort(host,i); refresh(); }).show();
        });
        pause = button(actions,R.string.pad_pause_jobs,() -> bulk(true));
        retry = button(actions,R.string.pad_retry_jobs,() -> bulk(false));

        RecyclerView grid = new RecyclerView(host);
        GridLayoutManager layout = new GridLayoutManager(host,1);
        grid.setLayoutManager(layout);
        grid.setItemAnimator(null);
        grid.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (r-l <= 0 || r-l == or-ol) return;
            TabletCardLayout cards = new TabletCardLayout(host,r-l,dp(12),false);
            presenter.setGridSize(cards.width,cards.height);
            layout.setSpanCount(cards.columns);
            grid.post(() -> {
                if (grid.getAdapter() == null) grid.setAdapter(adapter);
                else adapter.notifyDataSetChanged();
                grid.requestLayout();
            });
        });
        addView(grid,new LayoutParams(-1,0,1));
        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {}
            public void afterTextChanged(android.text.Editable s) { filter(); }
        });
        status.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> parent) {}
            public void onItemSelected(AdapterView<?> parent,View v,int index,long id) { filter(); }
        });
        OfflineVideos.observe(this,this::refresh);
    }

    private int dp(int px) { return Math.round(px*getResources().getDisplayMetrics().density); }
    private String str(int id) { return host.getString(id); }
    private Button button(LinearLayout row,int label,Runnable action) {
        Button b = new Button(host,null,android.R.attr.borderlessButtonStyle);
        b.setText(label);
        b.setTextColor(0xffff928a);
        b.setAllCaps(false);
        b.setOnClickListener(v -> action.run());
        row.addView(b);
        return b;
    }

    private void refresh() {
        all.clear();
        boolean running = false, failed = false;
        for (SettingsItem item : OfflineVideos.library(host)) if (item instanceof Card) {
            Card card = (Card)item;
            all.add(card);
            running |= card.active && !card.paused;
            failed |= card.category() == 4;
        }
        pause.setVisibility(running ? VISIBLE : GONE);
        retry.setVisibility(failed ? VISIBLE : GONE);
        filter();
    }

    private void bulk(boolean pause) {
        for (Card card : all) if (pause ? card.active && !card.paused : card.category() == 4) card.toggle(host);
    }

    private void confirmDelete() {
        List<Card> chosen = new ArrayList<>();
        for (Card card : matches) if (selected.contains(card.key()) && card.category() == 5) chosen.add(card);
        if (chosen.isEmpty()) return;
        new AlertDialog.Builder(host,R.style.TabletDialog)
                .setTitle(host.getString(R.string.tablet_delete_many,chosen.size()))
                .setNegativeButton(R.string.tablet_keep,null)
                .setPositiveButton(R.string.tablet_delete,(dialog,which) -> {
                    for (Card card : chosen) card.remove(host);
                    selected.clear();
                    selecting = false;
                    refresh();
                }).show();
    }

    private void filter() {
        String term = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        int group = status.getSelectedItemPosition();
        matches.clear();
        Set<String> visible = new HashSet<>();
        for (Card card : all) {
            if (group == 6 ? card.kept || card.watched < 95 || card.category() != 5 :
                    group > 0 && card.category() != group) continue;
            if (!(card.title+" "+card.channel).toLowerCase(Locale.ROOT).contains(term)) continue;
            matches.add(card);
            if (card.category() == 5) visible.add(card.key());
        }
        selected.retainAll(visible);
        select.setVisibility(visible.isEmpty() && !selecting ? GONE : VISIBLE);
        select.setText(selecting ? android.R.string.cancel : R.string.tablet_select);
        delete.setVisibility(selecting ? VISIBLE : GONE);
        delete.setEnabled(!selected.isEmpty());
        delete.setText(str(R.string.tablet_delete)+" ("+selected.size()+")");
        long used = OfflineVideos.used(host), limit = OfflineVideos.storageLimit(host), free = host.getFilesDir().getUsableSpace();
        usage.setProgress((int)Math.min(1000,used*1000d/Math.max(1L,limit > 0 ? limit : used+free)));
        summary.setText(matches.isEmpty() ? str(all.isEmpty() ? R.string.tablet_empty_title : R.string.pad_filter_none)
                : host.getString(R.string.tablet_space,Formatter.formatFileSize(host,used),Formatter.formatFileSize(host,free))
                + (limit > 0 ? " · "+str(R.string.pad_limit)+" "+Formatter.formatFileSize(host,limit) : ""));
        adapter.notifyDataSetChanged();
    }

    private static final class Holder extends RecyclerView.ViewHolder {
        final Presenter.ViewHolder card;
        final CheckBox check;
        Holder(FrameLayout frame,Presenter.ViewHolder card,CheckBox check) {
            super(frame);
            this.card = card;
            this.check = check;
            frame.addView(card.view,-1,-2);
            card.view.setActivated(true);
            frame.addView(check,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.END));
            check.setClickable(false);
            check.setFocusable(false);
            check.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
    }

    private final class Cards extends RecyclerView.Adapter<Holder> {
        @Override public int getItemCount() { return matches.size(); }
        @Override public Holder onCreateViewHolder(ViewGroup parent,int type) {
            FrameLayout frame = new FrameLayout(host);
            RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(-1,-2);
            int gap = dp(6);
            params.setMargins(gap,gap,gap,gap);
            frame.setLayoutParams(params);
            return new Holder(frame,presenter.onCreateViewHolder(frame),new CheckBox(host));
        }
        @Override public void onBindViewHolder(Holder holder,int index) {
            Card item = matches.get(index);
            presenter.onBindViewHolder(holder.card,item);
            holder.check.setVisibility(selecting && item.category() == 5 ? VISIBLE : GONE);
            holder.check.setChecked(selected.contains(item.key()));
            holder.card.view.setContentDescription(item.title+" · "+(selected.contains(item.key()) ?
                    str(android.R.string.ok) : OfflineVideos.statusLabel(host,item.status)));
            holder.card.view.setOnClickListener(v -> {
                if (selecting) {
                    if (item.category() != 5) return;
                    if (!selected.add(item.key())) selected.remove(item.key());
                    filter();
                } else if (item.category() == 5) item.onClick.run();
                else v.performLongClick();
            });
        }
        @Override public void onViewRecycled(Holder holder) { presenter.onUnbindViewHolder(holder.card); }
        @Override public void onViewAttachedToWindow(Holder holder) { presenter.onViewAttachedToWindow(holder.card); }
        @Override public void onViewDetachedFromWindow(Holder holder) { presenter.onViewDetachedFromWindow(holder.card); }
    }
}
