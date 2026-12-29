package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme;
import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.DownloadStorage;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.DownloadLibraries;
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
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlayerPanel;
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
    private final Set<String> selected = new LinkedHashSet<>();
    private final DownloadCardPresenter presenter = new DownloadCardPresenter();
    private final Cards adapter = new Cards();
    private final TextView summary, emptyLabel;
    private final LinearLayout empty;
    private final Button clearFilters;
    private final EditText search;
    private final Spinner status;
    private final Button select, delete, eraseAll, protect, playlists, order, pause, retry, resume, removeFailed;
    private final ProgressBar usage;
    private boolean selecting;
    static final class Position {
        String query = "", anchor, scope;
        int status, offset;
        void clear() { query = ""; anchor = null; status = offset = 0; }
    }

    private final Position position;
    private final GridLayoutManager layout;

    @Override protected void onDetachedFromWindow() {
        if (position != null) {
            position.query = search.getText().toString();
            position.status = status.getSelectedItemPosition();
            int first = layout.findFirstVisibleItemPosition();
            View top = layout.findViewByPosition(first);
            position.anchor = first >= 0 && first < matches.size() ? matches.get(first).key() : null;
            position.offset = top == null ? 0 : layout.getDecoratedTop(top);
        }
        super.onDetachedFromWindow();
    }

    DownloadLibrary(Activity host,String initial,boolean selecting,Runnable back,String key) {
        super(host);
        if (key != null) selected.add(key);
        this.host = host;
        this.selecting = selecting;
        position = host instanceof BrowseActivity && initial.isEmpty() && key == null ?
                ((BrowseActivity)host).libraryPosition : null;
        if (position != null) {
            String scope = DownloadLibraries.current(host);
            if (!scope.equals(position.scope)) position.clear();
            position.scope = scope;
        }
        setOrientation(VERTICAL);
        setPadding(dp(16),dp(8),dp(16),0);
        setClickable(true);
        setFocusableInTouchMode(true);
        setBackgroundColor(TabletTheme.of(host).background);
        LinearLayout header = new LinearLayout(host);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageButton up = new ImageButton(host,null,android.R.attr.borderlessButtonStyle);
        up.setImageResource(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        up.setColorFilter(TabletTheme.of(host).text);
        up.setContentDescription(host.getString(R.string.tablet_back));
        up.setOnClickListener(v -> back.run());
        header.addView(up,dp(48),dp(48));
        TextView title = new TextView(host);
        title.setText(host.getString(R.string.tablet_manage)+" · "+host.getString(
                DownloadLibraries.personal(host) ? R.string.pad_personal_label : R.string.pad_shared_label));
        androidx.core.view.ViewCompat.setAccessibilityHeading(title,true);
        title.setTextSize(20);
        title.setTextColor(TabletTheme.of(host).text);
        header.addView(title,new LayoutParams(0,-2,1));
        addView(header,-1,-2);
        summary = new TextView(host);
        summary.setTextColor(TabletTheme.of(host).muted);
        addView(summary);
        usage = new ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal);
        usage.setMax(1000);
        addView(usage,-1,dp(12));

        LinearLayout filters = new LinearLayout(host);
        filters.setGravity(Gravity.CENTER_VERTICAL);
        search = new EditText(host);
        search.setHint(R.string.pad_search_library);
        search.setTextColor(TabletTheme.of(host).text);
        search.setHintTextColor(TabletTheme.of(host).muted);
        search.setSingleLine();
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI
                | android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN);
        search.setMinHeight(dp(48));
        search.setText(position == null ? initial : position.query);
        filters.addView(search,new LayoutParams(0,-2,1));
        ContextThemeWrapper spinnerTheme = new ContextThemeWrapper(host,TabletTheme.of(host).light ?
                android.R.style.Theme_Material_Light : android.R.style.Theme_Material);
        status = new Spinner(spinnerTheme,Spinner.MODE_DROPDOWN);
        String[] types = {str(R.string.pad_any),str(R.string.pad_transferring),str(R.string.pad_waiting_jobs),
                str(R.string.tablet_paused),str(R.string.tablet_failed),str(R.string.pad_complete),str(R.string.pad_cleanup_ready),str(R.string.pad_due_soon)};
        status.setAdapter(new ArrayAdapter<>(spinnerTheme,
                android.R.layout.simple_spinner_dropdown_item,types));
        if (position != null) status.setSelection(position.status);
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
        playlists = button(actions,R.string.pad_offline_lists,() -> {
            List<Card> chosen = new ArrayList<>();
            for (String id : selected) for (Card card : all) {
                if (id.equals(card.key()) && card.category() == 5) chosen.add(card);
            }
            PlayerPanel.offlineLists(host,chosen,() -> {
                selected.clear();
                this.selecting = false;
                filter();
            });
        });
        protect = button(actions,R.string.pad_keep,() -> confirmSelection(true));
        delete = button(actions,R.string.tablet_delete,() -> confirmSelection(false));
        button(actions,R.string.tablet_sort,() -> {
            String[] options = {str(R.string.tablet_newest),str(R.string.tablet_largest),str(R.string.tablet_longest),str(R.string.pad_by_channel)};
            new AlertDialog.Builder(host).setTitle(R.string.tablet_sort)
                    .setItems(options,(dialog,i) -> { OfflineVideos.sort(host,i); refresh(); }).show();
        });
        order = button(actions,R.string.pad_download_order,() -> {
            List<Card> queued = new ArrayList<>();
            for (Card card : all) if (card.canPrioritize()) queued.add(card);
            new com.liskovsoft.smartyoutubetv2.common.app.presenters.OrderEditor<>(host,queued,card -> card.title,false)
                    .show(host,R.string.pad_download_order,draft -> {
                        OfflineVideos.reorder(host,draft);
                        refresh();
                    },null);
        });
        pause = button(actions,R.string.pad_pause_jobs,() -> bulk(1));
        resume = button(actions,R.string.pad_resume_all,() -> bulk(3));
        retry = button(actions,R.string.pad_retry_jobs,() -> bulk(4));
        removeFailed = button(actions,R.string.touch_remove_failed,() -> {
            List<Card> failed = new ArrayList<>();
            for (Card card : matches) if (card.failed()) failed.add(card);
            DownloadCardPresenter.confirmRemoval(host,failed);
        });
        eraseAll = button(header,R.string.context_menu,this::libraryActions);
        eraseAll.setText("⋮");
        eraseAll.setContentDescription(str(R.string.context_menu));
        eraseAll.setTextSize(22);
        eraseAll.setPadding(0,0,0,0);
        eraseAll.setLayoutParams(new LayoutParams(dp(48),dp(48)));

        RecyclerView grid = new RecyclerView(host);
        layout = new GridLayoutManager(host,1);
        grid.setLayoutManager(layout);
        grid.setItemAnimator(null);
        grid.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (r-l <= 0 || r-l == or-ol) return;
            TabletCardLayout cards = new TabletCardLayout(host,r-l,dp(12),false);
            presenter.setGridSize(cards.width,cards.height);
            layout.setSpanCount(cards.columns);
            grid.post(() -> {
                if (grid.getAdapter() == null) {
                    grid.setAdapter(adapter);
                    if (position != null && position.anchor != null) {
                        for (int i=0;i<matches.size();i++) if (position.anchor.equals(matches.get(i).key())) {
                            layout.scrollToPositionWithOffset(i,position.offset);
                            break;
                        }
                    }
                } else adapter.notifyDataSetChanged();
                grid.requestLayout();
            });
        });
        FrameLayout results = new FrameLayout(host);
        results.addView(grid,-1,-1);
        empty = new LinearLayout(host);
        empty.setOrientation(VERTICAL);
        empty.setGravity(Gravity.CENTER);
        empty.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        emptyLabel = new TextView(host);
        emptyLabel.setGravity(Gravity.CENTER);
        emptyLabel.setTextSize(18);
        emptyLabel.setTextColor(TabletTheme.of(host).text);
        empty.addView(emptyLabel);
        clearFilters = button(empty,R.string.pad_reset_filters,() -> {
            search.setText("");
            status.setSelection(0);
            requestFocus();
            ((android.view.inputmethod.InputMethodManager)host.getSystemService(Activity.INPUT_METHOD_SERVICE))
                    .hideSoftInputFromWindow(getWindowToken(),0);
            filter();
        });
        results.addView(empty,-1,-1);
        addView(results,new LayoutParams(-1,0,1));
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
        b.setTextColor(TabletTheme.of(host).accent);
        b.setAllCaps(false);
        b.setMinHeight(dp(48));
        b.setOnClickListener(v -> action.run());
        row.addView(b);
        return b;
    }

    private void refresh() {
        all.clear();
        int queued = 0;
        boolean running = false, failed = false, paused = false;
        for (SettingsItem item : OfflineVideos.library(host)) if (item instanceof Card) {
            Card card = (Card)item;
            all.add(card);
            if (card.canPrioritize()) queued++;
            running |= card.category() == 1 || card.category() == 2;
            failed |= card.category() == 4;
            paused |= card.paused;
        }
        order.setVisibility(queued > 1 ? VISIBLE : GONE);
        pause.setVisibility(running ? VISIBLE : GONE);
        resume.setVisibility(paused ? VISIBLE : GONE);
        retry.setVisibility(failed ? VISIBLE : GONE);
        filter();
    }

    private void bulk(int category) {
        List<Card> jobs = new ArrayList<>();
        for (Card card : all) if (card.category() == category || category == 1 && card.category() == 2) jobs.add(card);
        if (jobs.isEmpty()) return;
        int label = category == 1 ? R.string.pad_pause_jobs : category == 3 ? R.string.pad_resume_all : R.string.pad_retry_jobs;
        int hidden = 0;
        for (Card card : jobs) if (!matches.contains(card)) hidden++;
        String scope = host.getString(R.string.pad_all_jobs,jobs.size());
        if (hidden > 0) scope += "\n" + host.getString(R.string.pad_hidden_jobs,hidden);
        new AlertDialog.Builder(host,R.style.TabletDialog).setTitle(label)
                .setMessage(scope)
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(label,(dialog,index) -> {
                    for (Card card : jobs) card.applyBulk(host,category);
                    refresh();
                }).show();
    }

    private List<String> selectedTitles(List<Card> chosen) {
        List<String> titles = new ArrayList<>();
        for (Card card : chosen) titles.add(card.title);
        return titles;
    }

    private void libraryActions() {
        PopupMenu menu = new PopupMenu(host,eraseAll);
        menu.getMenu().add(R.string.touch_erase_all);
        menu.setOnMenuItemClickListener(item -> { confirmEraseAll(); return true; });
        menu.show();
    }

    private void confirmEraseAll() {
        if (eraseAll.getVisibility() != VISIBLE || all.isEmpty()) return;
        String scope = DownloadLibraries.current(host);
        Set<String> keys = new LinkedHashSet<>();
        for (Card card : all) keys.add(card.key());
        AlertDialog confirm = new AlertDialog.Builder(host,R.style.TabletDialog)
                .setTitle(host.getString(R.string.touch_erase_confirm,keys.size()))
                .setMessage(R.string.touch_erase_detail)
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.touch_erase_all,(dialog,which) -> {
                    android.content.Context context = host.getApplicationContext();
                    new Thread(() -> OfflineVideos.eraseDownloads(context,scope,keys),"Erase downloads").start();
                }).show();
        confirm.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(TabletTheme.of(host).text);
        confirm.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(TabletTheme.of(host).light ? 0xffb3261e : 0xffff8279);
    }

    private void confirmSelection(boolean keep) {
        List<Card> chosen = new ArrayList<>();
        for (Card card : all) if (selected.contains(card.key()) && card.category() == 5 && (!keep || !card.kept)) chosen.add(card);
        if (chosen.isEmpty()) return;
        new AlertDialog.Builder(host)
                .setTitle(host.getString(keep ? R.string.pad_keep_many : R.string.tablet_delete_many,chosen.size()))
                .setMessage(android.text.TextUtils.join("\n", selectedTitles(chosen)))
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(keep ? R.string.pad_keep : R.string.tablet_delete,(dialog,which) -> {
                    for (Card card : chosen) {
                        if (keep) card.toggleKeep(host);
                        else card.remove(host);
                    }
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
            if (group == 7 ? !card.dueSoon : group == 6 ? card.kept || !card.completed :
                    group > 0 && card.category() != group) continue;
            if (!(card.title+" "+card.channel+" "+card.album).toLowerCase(Locale.ROOT).contains(term)) continue;
            matches.add(card);
            if (card.category() == 5) visible.add(card.key());
        }
        Set<String> existing = new HashSet<>();
        for (Card card : all) if (card.category() == 5) existing.add(card.key());
        selected.retainAll(existing);
        boolean hasFailure = false;
        for (Card card : matches) if (card.failed()) { hasFailure = true; break; }
        removeFailed.setVisibility(hasFailure && !selecting ? VISIBLE : GONE);
        select.setVisibility(visible.isEmpty() && !selecting ? GONE : VISIBLE);
        select.setText(selecting ? android.R.string.cancel : R.string.tablet_select);
        boolean canKeep = false;
        int due = 0;
        for (Card card : all) {
            if (card.dueSoon) due++;
            if (!card.kept && selected.contains(card.key())) canKeep = true;
        }
        playlists.setText(selecting ? R.string.pad_add_list : R.string.pad_offline_lists);
        playlists.setEnabled(!selecting || !selected.isEmpty());
        protect.setVisibility(selecting && canKeep ? VISIBLE : GONE);
        eraseAll.setVisibility(!selecting && term.isEmpty() && group <= 0 && !all.isEmpty() ? VISIBLE : GONE);
        delete.setVisibility(selecting ? VISIBLE : GONE);
        delete.setEnabled(!selected.isEmpty());
        delete.setText(str(R.string.tablet_delete)+" ("+selected.size()+")");
        long used = OfflineVideos.used(host), limit = OfflineVideos.storageLimit(host), free = DownloadStorage.free(host);
        usage.setProgress((int)Math.min(1000,used*1000d/Math.max(1L,limit > 0 ? limit : used+free)));
        long remaining = OfflineVideos.queueSeconds(host);
        empty.setVisibility(matches.isEmpty() ? VISIBLE : GONE);
        clearFilters.setVisibility(all.isEmpty() ? GONE : VISIBLE);
        if (matches.isEmpty()) emptyLabel.setText(all.isEmpty() ? str(R.string.tablet_empty_title)+"\n"+
                str(OfflineVideos.disconnected(host) ? R.string.tablet_empty_offline : R.string.tablet_empty) :
                str(R.string.pad_filter_none));
        summary.setText((remaining > 0 ? host.getString(R.string.pad_queue_time,
                        android.text.format.DateUtils.formatElapsedTime(remaining))+" · " : "")
                + (due > 0 ? host.getString(R.string.pad_cleanup_warning,due)+" · " : "")
                + host.getString(R.string.tablet_space,Formatter.formatFileSize(host,used),Formatter.formatFileSize(host,free))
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
            holder.card.view.setContentDescription(item.title+" · "+(item.dueSoon ? item.cleanupLabel+" · " : "")+(selected.contains(item.key()) ?
                    str(android.R.string.ok) : OfflineVideos.statusLabel(host,item.status)));
            com.liskovsoft.smartyoutubetv2.tv.util.TapGuard.install(holder.card.view);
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
