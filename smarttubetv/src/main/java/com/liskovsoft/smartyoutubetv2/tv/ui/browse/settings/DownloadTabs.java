package com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings;

import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaylistSync;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AudioLibrary;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.BrowseActivity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.leanback.widget.ObjectAdapter;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.DownloadStorage;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.Card;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.presenter.DownloadCardPresenter;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlayerPanel;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.DownloadedPlaylist;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.DownloadLibraries;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;

final class DownloadTabs extends LinearLayout {
    interface Play { void open(Card card); }
    private boolean loadingCapacity,capacityDirty;
    private final TextView capacityLabel,waiting;
    private final Activity host;
    private final ObjectAdapter library;
    private final Play play;
    private final TabletTheme colors;
    private final TextView storage, all, videos, audio, playlists, heading, shuffle, playAll, sort, filter;
    private final Button start;
    private final HorizontalScrollView audioStrip;
    private final LinearLayout searchLine, selection;
    private final java.util.Set<String> chosen=new java.util.LinkedHashSet<>();
    private boolean localSearch, compact, tiny;
    private Boolean override;
    private final TextView selectionCount;
    private final ImageButton repair;
    private final LinearLayout filters, detail, actions;
    private final Button removeAllFailed;
    private final HorizontalScrollView filterStrip;
    private final View gridDock;
    private final boolean phone;
    private final Map<String,Card> files = new LinkedHashMap<>();
    private final List<String> names = new ArrayList<>();
    private Map<String,List<Video>> groups = java.util.Collections.emptyMap();
    private String selected, data, scope;
    private boolean browsing;
    private int overviewPosition;
    private long revision = -1;
    private final GridLayoutManager layout;
    private final ProgressBar meter;
    private final List<Card> rows = new ArrayList<>();
    private final RecyclerView list;
    private final EditText audioSearch;
    private final TextView noMatches;
    private String artistName, albumName;
    private final TextView failedFilter;
    private boolean failedOnly;
    private boolean favorites;
    private int audioSort;
    private boolean readyOnly, audioTab, shuffled, looping;
    private final LinearLayout audioActions;
    private final Runnable render = this::refresh;
    private final ObjectAdapter.DataObserver observer = new ObjectAdapter.DataObserver() {
        @Override public void onChanged() {
            removeCallbacks(render);
            post(render);
        }
    };

    DownloadTabs(Activity host, ObjectAdapter library, Play play, View gridDock, boolean phone) {
        super(host);
        this.host = host;
        this.gridDock = gridDock;
        this.phone = phone;
        this.library = library;
        this.play = play;
        colors = TabletTheme.of(host);
        if (phone) setBackgroundColor(colors.background);
        setPadding(dp(phone ? 16 : 32),dp(phone ? 78 : 110),dp(phone ? 16 : 32),0);
        com.liskovsoft.smartyoutubetv2.tv.ui.browse.BrowseActivity.insetBelowHeader(host,this,dp(4));
        setOrientation(VERTICAL);
        waiting=text(13,false);
        waiting.setText(R.string.ux_wait_account);
        waiting.setMaxLines(3);
        waiting.setVisibility(GONE);
        addView(waiting,-1,-2);
        waiting.addOnLayoutChangeListener((v,l,top,r,b,ol,ot,or,ob)->{
            if(b-top!=ob-ot)observer.onChanged();
        });
        storage = text(14,false);
        storage.setMaxLines(3);
        addView(storage,-1,-2);
        storage.setOnClickListener(v->com.liskovsoft.smartyoutubetv2.tv.ui.browse.DownloadRemoval.storage(host));
        meter = new ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal);
        meter.setProgressTintList(android.content.res.ColorStateList.valueOf(colors.accent));
        addView(meter,-1,dp(16));
        storage.setVisibility(phone ? VISIBLE : GONE);
        filters = new LinearLayout(host);
        filters.setGravity(Gravity.CENTER_VERTICAL);
        filterStrip = new HorizontalScrollView(host);
        filterStrip.addView(filters,-2,-1);
        actions = new LinearLayout(host);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.addView(filterStrip,new LayoutParams(0,dp(54),1));
        removeAllFailed = new Button(host,null,android.R.attr.borderlessButtonStyle);
        removeAllFailed.setAllCaps(false);
        removeAllFailed.setTextColor(colors.accent);
        removeAllFailed.setMinHeight(dp(48));
        removeAllFailed.setMaxLines(2);
        removeAllFailed.setVisibility(GONE);
        removeAllFailed.setOnClickListener(v -> {
            List<Card> failed = new ArrayList<>();
            for (Card card : rows) if (card.failed()) failed.add(card);
            DownloadCardPresenter.confirmRemoval(host,failed);
        });
        actions.addView(removeAllFailed,-2,dp(54));
        actions.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (r <= l) return;
            boolean stack = phone && r-l < dp(480);
            int orientation = stack ? VERTICAL : HORIZONTAL;
            if (actions.getOrientation() == orientation) return;
            actions.setOrientation(orientation);
            filterStrip.setLayoutParams(new LayoutParams(stack ? -1 : 0,dp(54),stack ? 0 : 1));
            removeAllFailed.setLayoutParams(new LayoutParams(stack ? -1 : -2,dp(54)));
        });
        addView(actions,-1,-2);
        all = chip(filters,R.string.phone_all,() -> switchTab(false,false));
        videos = chip(filters,R.string.touch_download_videos,() -> switchTab(false,true));
        audio = chip(filters,R.string.audio_tab,() -> switchTab(false,true,true));
        audioActions = new LinearLayout(host);
        audioStrip = new HorizontalScrollView(host);
        audioStrip.addView(audioActions,-2,-1);
        addView(audioStrip,-1,dp(54));
        audioStrip.setVisibility(GONE);
        playAll=chip(audioActions,R.string.music_play_all,() -> { if (!rows.isEmpty()) playAudio(rows.get(0)); });
        shuffle = chip(audioActions,R.string.audio_shuffle,this::toggleShuffle);
        sort=chip(audioActions,R.string.tablet_sort,this::sortAudio);
        chip(audioActions,R.string.library_more,this::moreAudio);
        failedFilter=chip(filters,R.string.music_failed,()->{
            switchTab(false,false);
            failedOnly=true;
            refresh();
        });
        playlists = chip(filters,R.string.touch_lists_tab,() -> switchTab(true,false));
        searchLine=new LinearLayout(host);
        searchLine.setGravity(Gravity.CENTER_VERTICAL);
        filter=chip(searchLine,R.string.music_songs,this::audioFilter);
        audioSearch = new EditText(host);
        audioSearch.setSingleLine();
        audioSearch.setHint(R.string.music_search);
        audioSearch.setHintTextColor(colors.muted);
        audioSearch.setTextColor(colors.text);
        audioSearch.setTextSize(15);
        audioSearch.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH |
                android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI | android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN);
        audioSearch.setOnEditorActionListener((v,id,event)->{ hideKeyboard(); return true; });
        searchLine.addView(audioSearch,new LayoutParams(0,dp(48),1));
        TextView clear=chip(searchLine,R.string.library_clear,this::clearFilters);
        clear.setContentDescription(host.getString(R.string.library_clear));
        clear.setText("×");
        clear.setTextSize(22);
        clear.setMinWidth(dp(48));
        addView(searchLine,-1,dp(48));
        selection=new LinearLayout(host);
        selection.setGravity(Gravity.CENTER_VERTICAL);
        selectionCount=chip(selection,android.R.string.cancel,this::endSelection);
        chip(selection,R.string.pad_add_list,()->PlayerPanel.offlineLists(host,selectionCards(),this::endSelection));
        chip(selection,R.string.library_more,this::selectionMenu);
        HorizontalScrollView selectionStrip=new HorizontalScrollView(host);
        selectionStrip.addView(selection);
        addView(selectionStrip,-1,dp(52));
        audioSearch.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {}
            public void afterTextChanged(android.text.Editable s) { if (audioTab || localSearch) observer.onChanged(); }
        });
        noMatches = text(16,false);
        noMatches.setGravity(Gravity.CENTER);
        noMatches.setText(R.string.music_clear);
        noMatches.setOnClickListener(v -> clearFilters());
        noMatches.setVisibility(GONE);
        addView(noMatches,-1,dp(60));
        TextView link = chip(filters,R.string.phone_lists,() -> {
            if (OfflineVideos.localOnly(host)) { PlayerPanel.offlineLists(host,java.util.Collections.emptyList(),null); return; }
            new android.app.AlertDialog.Builder(host).setTitle(R.string.phone_lists)
                    .setItems(new String[]{host.getString(R.string.touch_yt_lists),host.getString(R.string.pad_offline_lists)},
                            (dialog,index) -> {
                                if (index == 0) com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter.instance(host)
                                        .selectSection(com.liskovsoft.mediaserviceinterfaces.data.MediaGroup.TYPE_USER_PLAYLISTS);
                                else PlayerPanel.offlineLists(host,java.util.Collections.emptyList(),null);
                            }).show();
        });
        link.setText(R.string.manage_lists);
        filterStrip.addOnLayoutChangeListener((v,l,top,r,b,ol,ot,or,ob)->{
            boolean narrow=r-l<dp(420) || getResources().getConfiguration().fontScale>1.3f;
            link.setText(narrow?R.string.tablet_manage_short:R.string.manage_lists);
            int pad=dp(narrow?6:16);
            link.setPaddingRelative(pad,0,pad,0);
        });
        link.setContentDescription(host.getString(R.string.manage_lists));
        link.setLayoutParams(new LayoutParams(-2,dp(48)));
        link.setBackground(null);
        link.setTextColor(colors.accent);
        detail = new LinearLayout(host);
        detail.setGravity(Gravity.CENTER_VERTICAL);
        addView(detail,-1,-2);
        capacityLabel=text(13,false);
        capacityLabel.setVisibility(GONE);
        addView(capacityLabel,-1,-2);
        ImageButton back = new ImageButton(host,null,android.R.attr.borderlessButtonStyle);
        back.setImageResource(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        back.setColorFilter(colors.text);
        back.setContentDescription(host.getString(R.string.tablet_back));
        back.setOnClickListener(v -> backToLists());
        detail.addView(back,dp(48),dp(48));
        heading = text(17,true);
        heading.setFocusable(true);
        heading.setMinHeight(dp(48));
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setOnClickListener(v -> chooseFormat());
        detail.addView(heading,new LayoutParams(0,-2,1));
        start = new Button(host,null,android.R.attr.borderlessButtonStyle);
        start.setTextColor(colors.accent);
        start.setAllCaps(false);
        start.setText(R.string.pad_all_videos);
        start.setOnClickListener(v -> {
            if (!currentList()) return;
            if (playable()) playFrom(0);
            else OfflineVideos.repair(host,missingTracks(),selected);
        });
        start.setMaxWidth(dp(145));
        detail.addView(start);
        repair = new ImageButton(host,null,android.R.attr.borderlessButtonStyle);
        repair.setImageResource(R.drawable.tablet_download);
        repair.setColorFilter(colors.accent);
        repair.setOnClickListener(v -> {
            if (currentList()) OfflineVideos.repair(host,missingTracks(),selected);
        });
        detail.addView(repair,dp(48),dp(48));
        list = new RecyclerView(host);
        layout = new GridLayoutManager(host,1);
        list.setLayoutManager(layout);
        list.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (r-l != or-ol) list.post(this::updateColumns);
        });
        list.setItemAnimator(null);
        list.setAdapter(new RecyclerView.Adapter<Row>() {
            @Override public int getItemCount() {
                if (!browsing) return rows.size();
                return selected == null ? names.size() : groups.get(selected).size();
            }
            @Override public Row onCreateViewHolder(ViewGroup parent,int type) { return new Row(new LinearLayout(host)); }
            @Override public void onBindViewHolder(Row row,int position) {
                row.itemView.setBackgroundColor(android.graphics.Color.TRANSPARENT);
                View thumb = ((View)row.image.getParent());
                int width = phone ? Math.min(dp(170),list.getWidth()*43/100) : dp(150);
                thumb.setLayoutParams(new LayoutParams(audioTab ? width*9/16 : width,width*9/16));
                if (!browsing) row.bind(rows.get(position));
                else if (selected == null) row.playlist(names.get(position));
                else row.track(groups.get(selected).get(position),position);
            }
        });
        addView(list,new LayoutParams(-1,0,1));
        addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            boolean shortScreen=b-t-getPaddingTop()-getPaddingBottom()<dp(340);
            boolean minimal=b-t-getPaddingTop()-getPaddingBottom()<dp(220);
            boolean dock=shortScreen && r-l>=dp(520);
            if (tiny==minimal && compact==shortScreen && (audioStrip.getParent()==actions)==dock) return;
            tiny=minimal;
            compact=shortScreen;
            ((ViewGroup)audioStrip.getParent()).removeView(audioStrip);
            if (dock) actions.addView(audioStrip,new LayoutParams(0,dp(52),1));
            else addView(audioStrip,indexOfChild(actions)+1,new LayoutParams(-1,dp(52)));
            observer.onChanged();
        });
    }

    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
    private TextView text(int size,boolean bold) {
        TextView view = new TextView(host);
        view.setTextColor(bold ? colors.text : colors.muted);
        view.setTextSize(size);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setMaxLines(bold ? 2 : 1);
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }

    private TextView chip(LinearLayout parent,int id,Runnable action) {
        TextView view = text(14,true);
        view.setText(id);
        view.setGravity(Gravity.CENTER);
        view.setOnClickListener(v -> action.run());
        style(view,false);
        view.setSingleLine();
        int gap=phone && getResources().getConfiguration().screenWidthDp<420 ? dp(9) : dp(16);
        view.setPaddingRelative(gap,0,gap,0);
        view.setMinWidth(dp(64));
        LayoutParams lp = new LayoutParams(-2,-1);
        lp.setMarginEnd(dp(6));
        parent.addView(view,lp);
        return view;
    }

    private void style(TextView chip,boolean selected) {
        chip.setSelected(selected);
        chip.setTextColor(selected ? colors.background : colors.text);
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(22));
        shape.setColor(selected ? colors.text : colors.surface);
        chip.setBackground(new android.graphics.drawable.InsetDrawable(shape,0,dp(7),0,dp(7)));
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        library.registerObserver(observer);
        observer.onChanged();
    }

    @Override protected void onDetachedFromWindow() {
        library.unregisterObserver(observer);
        removeCallbacks(render);
        super.onDetachedFromWindow();
    }

    private void switchTab(boolean showLists,boolean completed) {
        switchTab(showLists,completed,false);
    }

    private void switchTab(boolean showLists,boolean completed,boolean sound) {
        chosen.clear();
        localSearch=false;
        failedOnly=false;
        resetFormat();
        hideKeyboard();
        audioTab = sound;
        browsing = showLists;
        readyOnly = completed;
        selected = null;
        refresh();
        list.scrollToPosition(0);
    }

    void search(String query) {
        switchTab(false,false);
        localSearch=true;
        audioSearch.setText(query);
        hideKeyboard();
        observer.onChanged();
    }

    private void hideKeyboard() {
        ((android.view.inputmethod.InputMethodManager)host.getSystemService(Activity.INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(audioSearch.getWindowToken(),0);
        audioSearch.clearFocus();
    }

    private void clearFilters() {
        hideKeyboard();
        favorites=false;
        artistName=albumName=null;
        audioSearch.setText("");
        refresh();
    }
    private void audioFilter() {
        int[] labels={R.string.music_songs,R.string.music_artists,R.string.music_albums,R.string.music_favorites};
        String[] options=new String[labels.length];
        for (int i=0;i<labels.length;i++) options[i]=host.getString(labels[i]);
        new android.app.AlertDialog.Builder(host,R.style.TabletDialog).setTitle(R.string.audio_tab)
                .setItems(options,(dialog,i) -> {
                    if (i==0 || i==3) {
                        clearFilters();
                        favorites=i==3;
                        refresh();
                        return;
                    }
                    java.util.Set<String> groups=new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
                    for (int j=0;j<library.size();j++) {
                        if (!(library.get(j) instanceof Card)) continue;
                        Card card=(Card)library.get(j);
                        String name=i==1 ? card.channel : card.album;
                        if (card.audioOnly && !name.isEmpty()) groups.add(name);
                    }
                    if (groups.isEmpty()) { Toast.makeText(host,R.string.music_missing,Toast.LENGTH_SHORT).show(); return; }
                    String[] choices=groups.toArray(new String[0]);
                    new android.app.AlertDialog.Builder(host,R.style.TabletDialog).setTitle(labels[i])
                            .setItems(choices,(d,k) -> {
                                clearFilters();
                                if (i==1) artistName=choices[k]; else albumName=choices[k];
                                refresh();
                            }).show();
                }).show();
    }
    private void sortAudio() {
        String[] labels={host.getString(R.string.music_date),host.getString(R.string.music_title),
                host.getString(R.string.music_artist),host.getString(R.string.pad_info_duration),host.getString(R.string.music_size)};
        new android.app.AlertDialog.Builder(host,R.style.TabletDialog).setTitle(R.string.tablet_sort)
                .setSingleChoiceItems(labels,audioSort,(d,i) -> {
                    audioSort=i; refresh(); list.scrollToPosition(0); d.dismiss();
                }).show();
    }
    private void filterAudio() {
        String query=audioSearch.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
        filter.setText(artistName!=null ? artistName : albumName!=null ? albumName :
                host.getString(favorites ? R.string.music_favorites : R.string.music_songs));
        filter.setMaxWidth(dp(phone ? 118 : 190));
        for (java.util.Iterator<Card> it=rows.iterator();it.hasNext();) {
            Card track=it.next();
            if ((favorites && !AudioLibrary.favorite(host,track.key()))
                    || (artistName!=null && !artistName.equalsIgnoreCase(track.channel))
                    || (albumName!=null && !albumName.equalsIgnoreCase(track.album))
                    || !(track.title+" "+track.channel+" "+track.album).toLowerCase(java.util.Locale.ROOT).contains(query)) it.remove();
        }
        java.util.Collections.sort(rows,(left,right) -> {
            switch(audioSort) {
                case 1:return left.title.compareToIgnoreCase(right.title);
                case 2:return left.channel.compareToIgnoreCase(right.channel);
                case 3:return Long.compare(right.durationSeconds,left.durationSeconds);
                case 4:return Long.compare(right.bytes,left.bytes);
                default:return Long.compare(right.downloadedAt,left.downloadedAt);
            }
        });
    }

    private void toggleShuffle() { shuffled = !shuffled; style(shuffle,shuffled); }
    private void compactMenu() {
        new android.app.AlertDialog.Builder(host,R.style.TabletDialog).setItems(new String[]{
                host.getString(R.string.phone_all),host.getString(R.string.music_songs),host.getString(R.string.music_play_all),
                host.getString(R.string.audio_shuffle),host.getString(R.string.tablet_sort),host.getString(R.string.library_more)},(d,i)->{
            if (i==0) switchTab(false,false);
            if (i==1) audioFilter();
            if (i==2 && !rows.isEmpty()) playAudio(rows.get(0));
            if (i==3) toggleShuffle();
            if (i==4) sortAudio();
            if (i==5) moreAudio();
        }).show();
    }

    private void moreAudio() {
        String[] options={host.getString(R.string.audio_export),host.getString(R.string.audio_repeat)+"  "+(looping ? "✓" : ""),
                host.getString(R.string.pad_offline_lists)};
        new android.app.AlertDialog.Builder(host,R.style.TabletDialog).setItems(options,(d,i)->{
            if (i==0) exportAudio();
            else if (i==1) looping=!looping;
            else PlayerPanel.offlineLists(host,java.util.Collections.emptyList(),null);
        }).show();
    }

    private void toggleSelection(Card card) {
        if (!chosen.add(card.key())) chosen.remove(card.key());
        hideKeyboard();
        refresh();
    }
    private void endSelection() { chosen.clear(); refresh(); }
    private List<Card> selectionCards() {
        List<Card> result=new ArrayList<>();
        for (Card card:rows) if (chosen.contains(card.key())) result.add(card);
        return result;
    }
    private void selectionMenu() {
        List<Card> selectedCards=selectionCards();
        ArrayList<String> keys=new ArrayList<>();
        for (Card card:selectedCards) keys.add(card.key());
        String owner=scope;
        new android.app.AlertDialog.Builder(host,R.style.TabletDialog).setItems(new String[]{
                host.getString(R.string.pad_keep),host.getString(R.string.audio_export),host.getString(R.string.tablet_delete)},(d,i)-> {
            if (!owner.equals(DownloadLibraries.current(host))) return;
            if (i==0) {
                for (Card card:selectedCards) if (!card.kept) card.toggleKeep(host);
                endSelection();
            } else if (i==1) com.liskovsoft.smartyoutubetv2.common.app.presenters.AudioExport.choose(host,keys);
            else com.liskovsoft.smartyoutubetv2.tv.ui.browse.DownloadRemoval.confirm(host,selectedCards,false,this::endSelection);
        }).show();
    }

    private void playAudio(Card card) {
        if (!scope.equals(DownloadLibraries.current(host)) || !rows.contains(card)) return;
        ArrayList<String> queue = new ArrayList<>();
        for (Card track : rows) if (track.audioOnly) queue.add(track.key());
        if (!queue.contains(card.key())) return;
        ArrayList<String> original = new ArrayList<>(queue);
        if (shuffled) {
            queue.remove(card.key());
            java.util.Collections.shuffle(queue);
            queue.add(0,card.key());
        }
        host.startActivity(com.liskovsoft.smartyoutubetv2.common.app.presenters.ListeningQueue.attach(host,new android.content.Intent(host,com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflinePlayer.class)
                .putExtra("file",card.key()).putExtra("queueIndex",queue.indexOf(card.key()))
                .putExtra("shuffleQueue",shuffled)
                .putExtra("repeatQueue",looping),queue,shuffled ? original : null));
    }

    private void exportAudio() {
        if (!com.liskovsoft.smartyoutubetv2.common.app.presenters.AudioExportWorker.pending(host,this::newExport)) newExport();
    }

    private void newExport() {
        if (rows.isEmpty() || !audioTab || !DownloadLibraries.current(host).equals(scope)) return;
        List<Card> snapshot = new ArrayList<>(rows);
        String owner = scope;
        String[] titles = new String[snapshot.size()];
        boolean[] checked = new boolean[titles.length];
        for (int i=0;i<titles.length;i++) titles[i] = snapshot.get(i).title;
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(host,R.style.TabletDialog)
                .setTitle(R.string.audio_export)
                .setMultiChoiceItems(titles,checked,(d,i,on) -> checked[i]=on)
                .setNeutralButton(R.string.phone_all,null)
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.audio_folder,(d,i) -> {
                    if (!owner.equals(DownloadLibraries.current(host))) return;
                    ArrayList<String> files = new ArrayList<>();
                    for (int j=0;j<checked.length;j++) if (checked[j]) files.add(snapshot.get(j).key());
                    com.liskovsoft.smartyoutubetv2.common.app.presenters.AudioExport.choose(host,files);
                }).show();
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setEnabled(false);
        dialog.getListView().setOnItemClickListener((parent,v,i,id) -> {
            checked[i] = dialog.getListView().isItemChecked(i);
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setEnabled(dialog.getListView().getCheckedItemCount()>0);
        });
        dialog.getButton(android.content.DialogInterface.BUTTON_NEUTRAL).setOnClickListener(v -> {
            boolean select = dialog.getListView().getCheckedItemCount() != checked.length;
            for (int j=0;j<checked.length;j++) dialog.getListView().setItemChecked(j,checked[j]=select);
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setEnabled(select);
        });
    }

    boolean canBack() { return isShown() && (!chosen.isEmpty() || failedOnly || localSearch || browsing && selected != null); }

    void backToLists() {
        if (!chosen.isEmpty()) { endSelection(); return; }
        if(failedOnly){switchTab(false,false);return;}
        if (localSearch) { audioSearch.setText(""); switchTab(false,false); return; }
        resetFormat();
        selected = null;
        refresh();
        list.scrollToPosition(Math.max(0,overviewPosition));
    }

    private void chooseFormat() {
        if (!currentList()) return;
        String name=selected, snapshot=data;
        new android.app.AlertDialog.Builder(host,R.style.TabletDialog).setTitle(name)
                .setItems(new String[]{host.getString(R.string.audio_tab),host.getString(R.string.touch_download_videos),host.getString(R.string.saved_formats),host.getString(R.string.music_prefs)},(d,i)-> {
                    if (!name.equals(selected) || !currentList() || !TextUtils.equals(snapshot,data)) return;
                    if(i==3){com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaylistSync.settings(host,name);return;}
                    override=i==2 ? null : Boolean.valueOf(i==0);
                    groups=DownloadedPlaylist.available(data,files.keySet());
                    applyFormat();
                    refresh();
                }).show();
    }

    private void resetFormat() {
        if (override!=null) groups=DownloadedPlaylist.available(data,files.keySet());
        override=null;
    }

    private void applyFormat() {
        if (override!=null && groups.containsKey(selected))
            for (Video video:groups.get(selected)) video.offlineAudio=override;
    }

    private boolean playable() {
        for (Video video:groups.get(selected)) if (files.containsKey(formatKey(video))) return true;
        return false;
    }

    private static String formatKey(Video video) {
        return video.videoId+(video.offlineAudio==null ? "" : video.offlineAudio ? "~a" : "~v");
    }

    private List<Video> missingTracks() {
        Map<String,Video> missing = new LinkedHashMap<>();
        if (groups.containsKey(selected)) for (Video video : groups.get(selected))
            if (!files.containsKey(formatKey(video))) missing.put(formatKey(video),video);
        return new ArrayList<>(missing.values());
    }

    private boolean currentList() {
        if (groups.containsKey(selected) && TextUtils.equals(scope,DownloadLibraries.current(host))
                && TextUtils.equals(data,DownloadedPlaylist.data(host))) return true;
        refresh();
        Toast.makeText(host,R.string.touch_library_changed,Toast.LENGTH_SHORT).show();
        return false;
    }

    private void playFrom(int index) {
        if (!currentList()) return;
        List<Video> tracks = groups.get(selected);
        if (index >= tracks.size()) return;
        OfflineVideos.playSaved(host,tracks,index,selected);
    }

    private void updateColumns() {
        int count = phone || selected != null ? 1 : Math.max(1,list.getWidth()/dp(380));
        if (layout.getSpanCount() != count) layout.setSpanCount(count);
    }

    void checkLists() {
        if (revision != DownloadedPlaylist.revision()) refresh();
    }

    void invalidateLists() { revision = -1; }

    private long measuredRevision=-1, usedBytes;
    private void updateStorage(int ready,long free) {
        storage.setText(host.getResources().getQuantityString(R.plurals.phone_storage,ready,ready,
                measuredRevision<0 ? "…" : Formatter.formatFileSize(host,usedBytes),Formatter.formatFileSize(host,free)));
        long version=OfflineVideos.revision();
        if (measuredRevision==version) return;
        measuredRevision=version;
        android.content.Context app=host.getApplicationContext();
        android.os.AsyncTask.THREAD_POOL_EXECUTOR.execute(()->{
            long bytes=OfflineVideos.used(app);
            host.runOnUiThread(()->{
                if (version!=measuredRevision) return;
                usedBytes=bytes;
                if (isAttachedToWindow()) observer.onChanged();
            });
        });
    }

    private final Map<String,Card> transfers=new LinkedHashMap<>();
    private int reason(String name,Video v){
        Card job=transfers.get(formatKey(v));
        if(job!=null){
            if("Limit".equals(job.status))return R.string.ux_limit;
            if("Unavailable".equals(job.status))return R.string.tablet_unavailable;
            if(job.failed())return R.string.pad_transfer_error;
            if(job.paused)return R.string.tablet_paused;
            if(job.category()==2)return R.string.ux_pending;
            if(job.active)return R.string.ux_downloading;
        }
        return PlaylistSync.limited(host,name,v)?R.string.ux_limit:R.string.touch_not_downloaded;
    }

    private void refresh() {
        if (!isAttachedToWindow()) return;
        rows.clear();
        Map<String,Card> available = new LinkedHashMap<>();
        transfers.clear();
        long reserved=0;
        boolean unknown=false;
        int ready=0, failed=0, sounds=0;
        for (int i=0;i<library.size();i++) {
            if (!(library.get(i) instanceof Card)) continue;
            Card card=(Card)library.get(i);
            if (card.failed()) failed++;
            if(card.size.isEmpty()){
                long bytes=card.reservedBytes();
                if(bytes==1)unknown=true;
                else if(bytes>1)reserved+=bytes;
                transfers.put(card.transferKey(),card);
                transfers.put(com.liskovsoft.smartyoutubetv2.common.app.presenters.DownloadKey.source(card.key()),card);
            }
            if (!card.size.isEmpty()) {
                ready++;
                if (card.audioOnly) sounds++;
                String sourceId = com.liskovsoft.smartyoutubetv2.common.app.presenters.DownloadKey.source(card.key());
                available.put(sourceId+(card.audioOnly ? "~a" : "~v"),card);
                if (!card.audioOnly || !available.containsKey(sourceId)) available.put(sourceId,card);
            }
            if (!readyOnly || (!card.size.isEmpty() && card.audioOnly == audioTab)) rows.add(card);
        }
        failedFilter.setVisibility(failed>0?VISIBLE:GONE);
        if(failed==0)failedOnly=false;
        if(failedOnly)for(java.util.Iterator<Card> it=rows.iterator();it.hasNext();)if(!it.next().failed())it.remove();
        style(failedFilter,failedOnly);
        String current = DownloadLibraries.current(host);
        long version = DownloadedPlaylist.revision();
        String raw = version != revision || !TextUtils.equals(scope,current) ? DownloadedPlaylist.data(host) : data;
        revision = version;
        if (!TextUtils.equals(scope,current)) {
            selected=null;
            override=null;
            chosen.clear();
        }
        if (!TextUtils.equals(data,raw) || !files.keySet().equals(available.keySet()) || !TextUtils.equals(scope,current)) {
            data = raw;
            scope = current;
            groups = DownloadedPlaylist.available(data,available.keySet());
            applyFormat();
            names.clear();
            names.addAll(groups.keySet());
        }
        files.clear();
        files.putAll(available);
        if (groups.isEmpty()) browsing = false;
        if (!groups.containsKey(selected)) { selected = null; override=null; }
        playlists.setVisibility(groups.isEmpty() ? GONE : VISIBLE);
        boolean showRemoval = failed > 0 && !localSearch && !readyOnly && !browsing;
        removeAllFailed.setVisibility(showRemoval ? VISIBLE : GONE);
        if (showRemoval) removeAllFailed.setText(host.getString(R.string.touch_remove_all_failed,failed));
        audio.setVisibility(sounds>0 ? VISIBLE : GONE);
        ((View)audioActions.getParent()).setVisibility(audioTab ? VISIBLE : GONE);
        videos.setVisibility(ready>sounds && (phone || sounds>0) ? VISIBLE : GONE);
        filterStrip.setVisibility(phone || failed>0 || sounds>0 || !groups.isEmpty() ? VISIBLE : GONE);
        actions.setVisibility(phone || sounds>0 || !groups.isEmpty() || showRemoval ? VISIBLE : GONE);
        int waitMessage=com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaylistBatch.waitingMessage(host);
        if(waitMessage!=0)waiting.setText(waitMessage);
        waiting.setVisibility(waitMessage!=0 && !tiny?VISIBLE:GONE);
        detail.setVisibility(selected != null ? VISIBLE : GONE);
        if(selected==null)capacityLabel.setVisibility(GONE);
        if (selected!=null) {
            List<Video> tracks=groups.get(selected);
            Boolean mode=tracks.get(0).offlineAudio;
            for (Video track:tracks) if (!java.util.Objects.equals(mode,track.offlineAudio)) { mode=null; break; }
            String label=mode==null ? selected : selected+" · "+host.getString(mode ? R.string.audio_tab : R.string.touch_download_videos);
            String name=selected;
            heading.setMaxLines(2);
            if(!label.equals(heading.getTag())){
                heading.setTag(label);
                heading.setText("▾ "+label);
                heading.setContentDescription(label);
                capacityLabel.setVisibility(GONE);
            }
            if(loadingCapacity)capacityDirty=true;
            else {
                capacityDirty=false;
                loadingCapacity=true;
                String owner=data;
                android.os.AsyncTask.THREAD_POOL_EXECUTOR.execute(()->{
                    long left=PlaylistSync.remaining(host,name);
                    host.runOnUiThread(()->{
                        loadingCapacity=false;
                        if(!isAttachedToWindow() || selected==null)return;
                        if(capacityDirty || !name.equals(selected) || !label.equals(heading.getTag()) ||
                                !TextUtils.equals(owner,data) || !current.equals(DownloadLibraries.current(host))){
                            observer.onChanged();
                            return;
                        }
                        capacityLabel.setVisibility(left<0?GONE:VISIBLE);
                        if(left>=0)capacityLabel.setText(host.getString(R.string.ux_capacity,Formatter.formatFileSize(host,left)));
                    });
                });
            }
        }
        int missing = missingTracks().size();
        boolean playable=selected!=null && playable();
        if (selected!=null) start.setText(playable ? host.getString(R.string.music_play_all) : host.getString(R.string.library_repair,missing));
        repair.setVisibility(missing>0 && playable ? VISIBLE : GONE);
        repair.setContentDescription(host.getString(R.string.touch_repair_list,missing));
        list.setVisibility(phone || failedOnly || localSearch || readyOnly || browsing ? VISIBLE : GONE);
        if (!phone) {
            gridDock.setVisibility(browsing || failedOnly || localSearch || readyOnly ? INVISIBLE : VISIBLE);
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams)gridDock.getLayoutParams();
            int offset = (actions.getVisibility() == GONE ? 0 : dp(74))+(waiting.getVisibility()==VISIBLE?waiting.getHeight():0);
            if (lp.topMargin != offset) { lp.topMargin = offset; gridDock.setLayoutParams(lp); }
        }
        long free = DownloadStorage.free(host);
        storage.setVisibility(!compact && (phone || browsing && (reserved>0 || unknown)) ? VISIBLE : GONE);
        if (storage.getVisibility()==VISIBLE) {
            updateStorage(ready,free);
            if(reserved>0 || unknown)storage.append("\n"+(unknown?host.getString(R.string.ux_unknown_remaining):
                    host.getString(R.string.ux_after_queue,Formatter.formatFileSize(host,Math.max(0,free-reserved)))));
        }
        java.io.File volume = DownloadStorage.selected(host);
        long total = volume == null ? 0 : volume.getTotalSpace();
        meter.setVisibility(phone && !compact && total > 0 ? VISIBLE : GONE);
        if (total > 0) meter.setProgress((int)Math.round(100.0 * (total - free) / total));
        meter.setContentDescription(host.getString(R.string.touch_disk,meter.getProgress()));
        style(all,!failedOnly && !browsing && !readyOnly);
        style(videos,!browsing && readyOnly && !audioTab);
        style(audio,audioTab);
        style(playlists,browsing);
        videos.setEnabled(ready>sounds);
        if (rows.isEmpty() && readyOnly) { readyOnly=false; audioTab=false; refresh(); return; }
        if (audioTab) filterAudio();
        if (localSearch) {
            String term=audioSearch.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
            for (java.util.Iterator<Card> it=rows.iterator();it.hasNext();) {
                Card card=it.next();
                if (!(card.title+" "+card.channel+" "+card.album).toLowerCase(java.util.Locale.ROOT).contains(term)) it.remove();
            }
        }
        if (!chosen.isEmpty()) {
            java.util.Set<String> valid=new java.util.HashSet<>();
            for (Card card:rows) if (!card.size.isEmpty()) valid.add(card.key());
            chosen.retainAll(valid);
        }
        boolean selecting=!chosen.isEmpty();
        ((View)selection.getParent()).setVisibility(selecting ? VISIBLE : GONE);
        selectionCount.setText(host.getString(android.R.string.cancel)+" · "+chosen.size());
        searchLine.setVisibility((audioTab || localSearch) && !selecting ? VISIBLE : GONE);
        audioSearch.setHint(audioTab ? R.string.music_search : R.string.tablet_downloads);
        filter.setVisibility(audioTab ? VISIBLE : GONE);
        audioStrip.setVisibility(audioTab && !selecting && !tiny ? VISIBLE : GONE);
        if (tiny && (audioTab || localSearch || selecting || selected!=null)) actions.setVisibility(GONE);
        if (tiny && audioTab && !selecting) {
            filter.setText(R.string.library_more);
            filter.setOnClickListener(v -> compactMenu());
        } else filter.setOnClickListener(v -> audioFilter());
        for (TextView button:new TextView[]{playAll,shuffle,sort}) {
            button.setEnabled(!rows.isEmpty());
            button.setAlpha(rows.isEmpty() ? .4f : 1f);
        }
        noMatches.setVisibility((localSearch || audioTab) && rows.isEmpty() ? VISIBLE : GONE);
        updateColumns();
        list.getAdapter().notifyDataSetChanged();
    }

    private final class Row extends RecyclerView.ViewHolder {
        final ImageView image = new ImageView(host);
        final ImageButton remove = new ImageButton(host,null,android.R.attr.borderlessButtonStyle);
        final TextView title = text(16,true), channel=text(13,false), size=text(13,false), duration=text(12,true), menu=text(22,true);
        Row(LinearLayout row) {
            super(row);
            com.liskovsoft.smartyoutubetv2.tv.util.TapGuard.install(row);
            row.setLayoutParams(new RecyclerView.LayoutParams(-1,-2));
            row.setPadding(0,dp(8),0,dp(8));
            row.setGravity(Gravity.CENTER_VERTICAL);
            FrameLayout thumb = new FrameLayout(host);
            GradientDrawable shape = new GradientDrawable();
            shape.setCornerRadius(dp(10));
            shape.setColor(colors.surface);
            thumb.setBackground(shape);
            thumb.setClipToOutline(true);
            thumb.addView(image,-1,-1);
            duration.setTextColor(0xffffffff);
            duration.setBackgroundColor(0xbb000000);
            duration.setPadding(dp(4),0,dp(4),0);
            thumb.addView(duration,new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END));
            int width = phone ? Math.min(dp(170),list.getWidth()*43/100) : dp(150);
            row.addView(thumb,width,width*9/16);
            LinearLayout info=new LinearLayout(host);
            info.setOrientation(VERTICAL);
            info.setPadding(dp(12),0,0,0);
            info.addView(title);
            info.addView(channel);
            info.addView(size);
            row.addView(info,new LayoutParams(0,-2,1));
            remove.setImageResource(android.R.drawable.ic_menu_delete);
            remove.setColorFilter(colors.accent);
            row.addView(remove,dp(48),dp(48));
            menu.setText("⋮");
            menu.setGravity(Gravity.CENTER);
            menu.setContentDescription(host.getString(R.string.phone_more));
            row.addView(menu,dp(48),dp(60));
        }
        private void artwork(boolean square) {
            View thumb=(View)image.getParent();
            int width=phone ? Math.min(dp(170),list.getWidth()*43/100) : dp(150);
            boolean large=phone && getResources().getConfiguration().fontScale>=1.4f;
            if(tiny)width=Math.min(width,dp(92));
            else if(large)width=Math.min(width,dp(100));
            int size=Math.min(dp(tiny ? 52 : large ? 64 : 92),width);
            thumb.setLayoutParams(new LayoutParams(square ? size : width,square ? size : width*9/16));
        }
        void playlist(String name) {
            artwork(false);
            remove.setVisibility(GONE);
            List<Video> tracks = groups.get(name);
            int count = 0;
            long bytes=0,seconds=0;
            boolean limited=false,downloading=false;
            java.util.Set<String> counted=new java.util.HashSet<>();
            Card cover = null;
            for (Video track : tracks) {
                Card file = files.get(formatKey(track));
                if (file != null) {
                    count++;
                    seconds+=Math.max(0,file.durationSeconds);
                    if(counted.add(file.key()))bytes+=file.bytes;
                    if (cover == null) cover = file;
                }else{
                    int why=reason(name,track);
                    limited|=why==R.string.ux_limit;
                    downloading|=why==R.string.ux_downloading;
                }
            }
            java.io.File artwork=com.liskovsoft.smartyoutubetv2.common.app.presenters.MusicArtwork.listCover(host,name);
            Glide.with(image).load(artwork!=null?artwork:cover==null?null:cover.thumbnail).centerCrop().error(R.drawable.card_placeholder).into(image);
            title.setMaxLines(tiny?1:2);
            size.setVisibility(VISIBLE);
            title.setText(name);
            String sync=PlaylistSync.status(host,name,count==tracks.size());
            channel.setVisibility(VISIBLE);
            channel.setMaxLines(2);
            String totals=android.text.format.DateUtils.formatElapsedTime(seconds)+" · "+Formatter.formatFileSize(host,bytes);
            channel.setText(totals+(sync.isEmpty() || limited || downloading || PlaylistSync.failed(host,name)?"":" · "+sync));
            duration.setVisibility(VISIBLE);
            duration.setText((count*100/Math.max(1,tracks.size()))+"%");
            boolean complete=count==tracks.size();
            size.setMaxLines(2);
            int state=complete?(PlaylistSync.failed(host,name)?R.string.music_sync_failed:R.string.ux_synced):limited?R.string.ux_limit:downloading?R.string.ux_downloading:R.string.ux_partial;
            size.setText(host.getString(state)+" · "+count+"/"+tracks.size());
            size.setTextColor(complete?colors.muted:colors.accent);
            menu.setVisibility(GONE);
            itemView.setAlpha(1f);
            itemView.setOnLongClickListener(null);
            itemView.setOnClickListener(v -> {
                overviewPosition = layout.findFirstVisibleItemPosition();
                selected = name;
                refresh();
                list.scrollToPosition(0);
            });
        }

        void track(Video video,int index) {
            artwork(false);
            remove.setVisibility(GONE);
            Card file = files.get(formatKey(video));
            if (file != null) {
                bind(file);
                itemView.setOnClickListener(v -> playFrom(index));
            } else {
                Glide.with(image).clear(image);
                image.setImageResource(R.drawable.card_placeholder);
                duration.setVisibility(GONE);
                duration.setText("");
                channel.setVisibility(GONE);
                title.setMaxLines(tiny?1:2);
                size.setVisibility(VISIBLE);
                int why=reason(selected,video);
                size.setMaxLines(2);
                Card transfer=transfers.get(formatKey(video));
                String status=transfer==null?host.getString(why):transfer.waitingReason(host);
                if(transfer!=null && transfer.paused)status=host.getString(R.string.tablet_paused);
                int action=transfer!=null && transfer.paused?R.string.tablet_resume:
                        why==R.string.touch_not_downloaded?R.string.tablet_download_one:R.string.ux_retry_action;
                size.setText(status+(why==R.string.ux_downloading || why==R.string.ux_pending?"":" · "+host.getString(action)));
                size.setTextColor(colors.accent);
                menu.setVisibility(GONE);
                itemView.setAlpha(1f);
                itemView.setOnClickListener(v -> {
                    if(!currentList())return;
                    int current=reason(selected,video);
                    if(current==R.string.ux_downloading || current==R.string.ux_pending)return;
                    Card latest=transfers.get(formatKey(video));
                    if(latest!=null && latest.paused){latest.toggle(host);return;}
                    OfflineVideos.repair(host,java.util.Collections.singletonList(video),selected);
                });
                itemView.setOnLongClickListener(null);
            }
            String label = video.getTitle();
            title.setText((index+1)+". "+(!TextUtils.isEmpty(label) ? label : file != null ? file.title : video.videoId));
        }

        void bind(Card card) {
            artwork(card.audioOnly);
            DownloadCardPresenter.bindRemoval(remove,card);
            itemView.setAlpha(1f);
            menu.setVisibility(VISIBLE);
            Glide.with(image).load(card.thumbnail).centerCrop().error(card.audioOnly ?
                    com.liskovsoft.smartyoutubetv2.common.app.presenters.MusicArtwork.placeholder(host,card.channel,card.title) :
                    host.getResources().getDrawable(R.drawable.card_placeholder)).into(image);
            itemView.setBackgroundColor(chosen.contains(card.key()) ? colors.selected : android.graphics.Color.TRANSPARENT);
            title.setMaxLines(tiny ? 1 : 2);
            channel.setMaxLines(tiny ? 1 : 2);
            size.setVisibility(tiny && !card.size.isEmpty() ? GONE : VISIBLE);
            title.setText((chosen.contains(card.key()) ? "✓  " : "")+(card.audioOnly && AudioLibrary.favorite(host,card.key()) ? "★  " : "")+card.title);
            duration.setText(card.duration);
            duration.setVisibility(TextUtils.isEmpty(card.duration)?GONE:VISIBLE);
            channel.setText(card.channel);
            channel.setVisibility(TextUtils.isEmpty(card.channel) ? GONE : VISIBLE);
            size.setText(card.size.isEmpty() ? card.waitingReason(host) : (card.kept ? "★  " : "✓  ")+card.size);
            size.setTextColor(card.size.isEmpty() ? colors.accent : colors.muted);
            size.setMaxLines(card.audioOnly ? 2 : 1);
            if (card.audioOnly && !card.size.isEmpty()) {
                size.setText(card.size+" · "+card.tracks);
                channel.setText(card.channel+(card.album.isEmpty() ? "" : " · "+card.album));
            }
            itemView.setOnClickListener(v -> { if (!chosen.isEmpty() && !card.size.isEmpty()) toggleSelection(card); else if (card.audioOnly && !browsing) playAudio(card); else play.open(card); });
            itemView.setOnLongClickListener(v -> {
                if (!browsing && !card.size.isEmpty()) toggleSelection(card);
                else DownloadCardPresenter.showActions(host,card);
                return true;
            });
            menu.setOnClickListener(v -> DownloadCardPresenter.showActions(host,card,
                    browsing ? null : ()->toggleSelection(card)));
        }
    }
}
