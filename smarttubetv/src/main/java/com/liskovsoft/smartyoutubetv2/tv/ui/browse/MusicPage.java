package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.*;
import android.content.Intent;
import android.view.*;
import android.widget.*;
import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.*;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.OfflineVideos.Card;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.presenter.DownloadCardPresenter;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.TabletTheme;
import java.util.*;

final class MusicPage extends LinearLayout {
    private final Activity host;
    private final TabletTheme colors;
    private final String scope;
    private final List<Card> songs=new ArrayList<>(), shown=new ArrayList<>();
    private final GridView list;
    private String previousQuery="",groupTitle;
    private boolean previousSearch,grid;
    private int sort,displayMode,returnPosition,returnOffset;
    private boolean restoring;
    private final TextView sortLabel;
    private final List<String> letters=new ArrayList<>();
    private final List<Integer> starts=new ArrayList<>();
    private final TextView empty,title,searchButton,compactSort;
    private final HorizontalScrollView strip;
    private boolean compact,split;
    private final EditText search;
    private final LinearLayout filters;
    private int mode,generation,filterGeneration;
    private String group;
    private boolean overview;
    private final Map<String,Integer> counts=new HashMap<>();
    private final java.util.concurrent.ExecutorService worker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private final Runnable applyFilter=this::filter;
    private final Runnable reload=this::load;

    MusicPage(Activity h,Runnable back) {
        super(h);
        host=h;
        colors=TabletTheme.of(h);
        scope=DownloadLibraries.current(h);
        sort=h.getSharedPreferences("tablet_ui",0).getInt("musicSort."+scope,0);
        setBackgroundColor(colors.background);
        setClickable(true);
        setOrientation(VERTICAL);
        setPadding(dp(12),dp(8),dp(12),0);
        LinearLayout bar=new LinearLayout(h);
        addView(bar,-1,-2);
        action(bar,"‹",()->{if(!up())back.run();}).setContentDescription(h.getString(android.R.string.cancel));
        title=label(19);
        title.setText(R.string.offline_music);
        bar.addView(title,new LayoutParams(0,-1,1));
        search=new EditText(h);
        search.setSingleLine();
        search.setTextSize(15);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH |
                android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI |
                android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN);
        search.setOnEditorActionListener((v,id,event)->{
            hideKeyboard();
            listTop();
            return true;
        });
        search.setTextColor(colors.text);
        search.setHintTextColor(colors.muted);
        search.setHint(R.string.music_search);
        search.setVisibility(GONE);
        bar.addView(search,new LayoutParams(0,-2,1));
        compactSort=action(bar,"⇅",this::chooseSort);
        compactSort.setContentDescription(h.getString(R.string.ux_sort));
        searchButton=action(bar,"",this::searchToggle);
        searchIcon(false);
        searchButton.setContentDescription(h.getString(R.string.music_search));
        action(bar,"⋮",this::menu).setContentDescription(h.getString(R.string.music_options));
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable s){filterGeneration++;removeCallbacks(applyFilter);postDelayed(applyFilter,100);}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
        });
        strip=new HorizontalScrollView(h);
        filters=new LinearLayout(h);
        strip.setHorizontalScrollBarEnabled(false);
        strip.addView(filters);
        addView(strip,-1,-2);
        for(int key:new int[]{R.string.music_songs,R.string.music_recent,R.string.music_most,
                R.string.music_favorites,R.string.music_artists,R.string.music_albums,R.string.music_new}) {
            int i=filters.getChildCount();
            action(filters,h.getString(key),()->{mode=i;group=null;filter();listTop();});
        }
        sortLabel=label(13);
        sortLabel.setTextColor(colors.muted);
        sortLabel.setMinHeight(dp(48));
        sortLabel.setOnClickListener(v->chooseSort());
        sortLabel.setVisibility(GONE);
        addView(sortLabel,-1,-2);
        empty=label(16);
        empty.setGravity(Gravity.CENTER);
        empty.setOnClickListener(v->{
            if(search.length()>0)search.setText("");
            else if(group!=null)up();
            else{mode=0;filter();}
        });
        addView(empty,-1,-2);
        list=new GridView(h);
        list.setNumColumns(1);
        list.setHorizontalSpacing(dp(8));
        list.setFastScrollEnabled(true);
        list.setAdapter(adapter);
        list.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(r-l!=or-ol)list.post(this::layoutGrid);
        });
        list.setEmptyView(empty);
        addView(list,new LayoutParams(-1,0,1));
        OfflineVideos.observe(this,()->{removeCallbacks(reload);postDelayed(reload,150);});
        post(reload);
    }
    @Override protected void onMeasure(int width,int height){
        // Keep space for a full result even with the mini-player or keyboard open.
        compact=MeasureSpec.getMode(height)!=MeasureSpec.UNSPECIFIED && MeasureSpec.getSize(height)<dp(220);
        strip.setVisibility(compact?GONE:VISIBLE);
        boolean sideBySide=compact && MeasureSpec.getSize(height)<dp(124)
                && MeasureSpec.getSize(width)>=dp(480) && search.getVisibility()==VISIBLE;
        sortLabel.setVisibility(!overview && sort>0 && !compact?VISIBLE:GONE);
        compactSort.setVisibility(compact && !overview && !sideBySide?VISIBLE:GONE);
        if(split!=sideBySide){
            split=sideBySide;
            search.setHint(split?R.string.title_search:R.string.music_search);
            setOrientation(split?HORIZONTAL:VERTICAL);
            setPadding(dp(12),split?0:dp(8),dp(12),0);
            getChildAt(0).setLayoutParams(split?new LayoutParams(0,-2,1):new LayoutParams(-1,-2));
            empty.setLayoutParams(split?new LayoutParams(0,-1,1):new LayoutParams(-1,-2));
            list.setLayoutParams(split?new LayoutParams(0,-1,1):new LayoutParams(-1,0,1));
            list.invalidateViews();
        }
        super.onMeasure(width,height);
    }
    boolean up(){
        if(search.getVisibility()==VISIBLE){searchToggle();return true;}
        if(group==null)return false;
        group=null;
        restoring=true;
        if(previousSearch){
            searchToggle();
            search.setText(previousQuery);
            search.setSelection(search.length());
            hideKeyboard();
        }
        filter();
        return true;
    }
    private void searchIcon(boolean open){
        android.graphics.drawable.Drawable icon=host.getDrawable(open?android.R.drawable.ic_menu_close_clear_cancel:android.R.drawable.ic_menu_search);
        if(icon==null)return;
        icon=icon.mutate();
        icon.setTint(colors.text);
        icon.setBounds(0,0,dp(24),dp(24));
        searchButton.setPadding(dp(12),0,dp(12),0);
        searchButton.setCompoundDrawablesRelative(icon,null,null,null);
    }
    @Override protected void onDetachedFromWindow(){
        removeCallbacks(reload);
        removeCallbacks(applyFilter);
        generation++;
        filterGeneration++;
        worker.shutdownNow();
        super.onDetachedFromWindow();
    }
    private void hideKeyboard(){
        ((android.view.inputmethod.InputMethodManager)host.getSystemService(Activity.INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(getWindowToken(),0);
    }
    private void listTop(){list.setSelection(0);}
    private void searchToggle(){
        boolean open=search.getVisibility()!=VISIBLE;
        title.setVisibility(open?GONE:VISIBLE);
        searchIcon(open);
        searchButton.setContentDescription(host.getString(open?R.string.tablet_close:R.string.music_search));
        search.setVisibility(open?VISIBLE:GONE);
        android.view.inputmethod.InputMethodManager keyboard=(android.view.inputmethod.InputMethodManager)
                host.getSystemService(Activity.INPUT_METHOD_SERVICE);
        if(open){
            search.requestFocus();
            keyboard.showSoftInput(search,0);
        }else{
            hideKeyboard();
            search.setText("");
        }
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView label(int size){
        TextView v=new TextView(host);
        v.setTextColor(colors.text);
        v.setTextSize(size);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setPadding(dp(8),0,dp(8),0);
        v.setSingleLine();
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return v;
    }
    private TextView action(LinearLayout parent,String text,Runnable run){
        TextView v=label(text.length()==1?22:14);
        v.setText(text);
        v.setGravity(Gravity.CENTER);
        v.setMinWidth(dp(48));
        v.setMinHeight(dp(48));
        v.setOnClickListener(x->run.run());
        parent.addView(v,-2,-2);
        return v;
    }
    void resume(){
        removeCallbacks(reload);
        post(reload);
    }
    private void load(){
        int ticket=++generation;
        if(worker.isShutdown())return;
        worker.execute(()->{
            ArrayList<Card> result=new ArrayList<>();
            for(Object item:OfflineVideos.library(host.getApplicationContext())) if(item instanceof Card){
                Card card=(Card)item;
                if(card.audioOnly && !card.size.isEmpty()) result.add(card);
            }
            host.runOnUiThread(()->{
                if(ticket!=generation || !isAttachedToWindow() || !scope.equals(DownloadLibraries.current(host))) return;
                songs.clear();songs.addAll(result);filter();
            });
        });
    }
    private void filter(){
        for(int i=0;i<filters.getChildCount();i++){
            TextView v=(TextView)filters.getChildAt(i);
            if(i==mode && !v.isSelected())v.post(()->{
                if(!v.isSelected())return;
                int left=strip.getScrollX();
                if(v.getLeft()<left || v.getRight()>left+strip.getWidth())
                    strip.scrollTo(Math.max(0,v.getLeft()-(strip.getWidth()-v.getWidth())/2),0);
            });
            v.setSelected(i==mode);
            v.setTextColor(i==mode?colors.accent:colors.muted);
        }
        if(worker.isShutdown())return;
        int ticket=++filterGeneration,tab=mode;
        String selected=group;
        int order=sort;
        title.setText(selected==null?host.getString(R.string.offline_music):groupTitle);
        String term=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<Card> input=new ArrayList<>(songs);
        boolean grouped=(tab==4 || tab==5) && selected==null;
        worker.execute(()->{
            Map<String,Integer> totals=new LinkedHashMap<>();
            Map<String,Long> rank=new HashMap<>();
            List<Card> result=new ArrayList<>();
            for(Card card:input){
                if(Thread.currentThread().isInterrupted())return;
                if(!(card.title+" "+card.channel+" "+card.album).toLowerCase(Locale.ROOT).contains(term)) continue;
                if(tab==3 && !AudioLibrary.favorite(host,card.key()))continue;
                if(tab==1 || tab==2){
                    long n=AudioLibrary.score(host,card.key(),tab==1);
                    if(n==0)continue;
                    rank.put(card.key(),n);
                }
                if(order==5)rank.put(card.key(),AudioLibrary.score(host,card.key(),false));
                if(tab==4 || tab==5){
                    String key=collection(card,tab);
                    if(selected!=null && !selected.equals(key))continue;
                    if(grouped){
                        int count=totals.containsKey(key)?totals.get(key):0;
                        totals.put(key,count+1);
                        if(count>0)continue;
                    }
                }
                result.add(card);
            }
            Collections.sort(result,(a,b)->{
                if(grouped)return collection(a,tab).compareToIgnoreCase(collection(b,tab));
                if(order==2)return a.channel.compareToIgnoreCase(b.channel);
                if(order==3)return Long.compare(b.durationSeconds,a.durationSeconds);
                if(order==4)return Long.compare(b.downloadedAt,a.downloadedAt);
                if(order==5 || order==0 && (tab==1 || tab==2))return Long.compare(rank.get(b.key()),rank.get(a.key()));
                if(order==1)return a.title.compareToIgnoreCase(b.title);
                if(tab==4 && selected!=null){
                    int byAlbum=a.album.compareToIgnoreCase(b.album);
                    if(byAlbum!=0)return byAlbum;
                }
                if(tab==6)return Long.compare(b.downloadedAt,a.downloadedAt);
                return a.title.compareToIgnoreCase(b.title);
            });
            host.runOnUiThread(()->{
                if(ticket!=filterGeneration || !isAttachedToWindow() || !scope.equals(DownloadLibraries.current(host)))return;
                counts.clear();counts.putAll(totals);
                shown.clear();shown.addAll(result);
                overview=grouped;
                displayMode=tab;
                grid=grouped && tab==5;
                layoutGrid();
                sortLabel.setVisibility(!grouped && order>0 && !compact?VISIBLE:GONE);
                sortLabel.setText(host.getString(R.string.ux_sort)+" · "+host.getString(R.string.ux_order).split(",")[order]);
                letters.clear();
                starts.clear();
                boolean alphabetic=grouped || order==1 || order==2 || order==0 && (tab==0 || tab==3 || tab==5);
                if(alphabetic)for(int i=0;i<shown.size();i++){
                    Card song=shown.get(i);
                    String text=grouped?collection(song,tab):order==2?song.channel:song.title;
                    String initial=text.isEmpty()?"#":text.substring(0,text.offsetByCodePoints(0,1)).toUpperCase(Locale.getDefault());
                    if(letters.isEmpty() || !initial.equals(letters.get(letters.size()-1))){
                        letters.add(initial);starts.add(i);
                    }
                }
                int hint=songs.isEmpty()?R.string.music_empty:!term.isEmpty()?R.string.music_clear:
                        tab==1?R.string.music_empty_recent:tab==2?R.string.music_empty_most:
                        tab==3?R.string.music_empty_favorites:R.string.music_clear;
                empty.setSingleLine(false);
                empty.setMaxLines(4);
                if(selected!=null)empty.setText(host.getString(term.isEmpty()?R.string.ux_no_group:R.string.ux_no_match,groupTitle));
                else empty.setText(hint);
                adapter.notifyDataSetChanged();
                if(restoredIndex>=0 && !shown.isEmpty()){
                    list.setSelectionFromTop(Math.min(restoredIndex,shown.size()-1),restoredOffset);
                    restoredIndex=-1;
                }
                if(restoring && grouped){
                    restoring=false;
                    list.setSelectionFromTop(Math.min(returnPosition,Math.max(0,shown.size()-1)),returnOffset);
                }
            });
        });
    }
    private String collection(Card card,int tab){
        String key=tab==4?card.channel:card.album;
        String label=key==null || key.trim().isEmpty()?host.getString(R.string.music_unknown):key.trim();
        return tab==5?label+"\u0000"+card.channel.trim():label;
    }
    private void play(Card c,boolean shuffle){
        if(!scope.equals(DownloadLibraries.current(host)) || !shown.contains(c))return;
        ArrayList<String> keys=new ArrayList<>();
        for(Card song:shown)keys.add(song.key());
        ArrayList<String> original=new ArrayList<>(keys);
        if(shuffle)Collections.shuffle(keys);
        int index=shuffle?0:keys.indexOf(c.key());
        host.startActivity(ListeningQueue.attach(host,new Intent(host,OfflinePlayer.class)
                .putExtra("file",keys.get(index)).putExtra("queueIndex",index)
                .putExtra("shuffleQueue",shuffle),keys,shuffle?original:null));
    }
    private void chooseSort(){
            new AlertDialog.Builder(host,R.style.TabletDialog).setTitle(R.string.ux_sort)
                    .setSingleChoiceItems(host.getString(R.string.ux_order).split(","),sort,(d,i)->{
                        sort=i;
                        host.getSharedPreferences("tablet_ui",0).edit().putInt("musicSort."+scope,i).apply();
                        filter();listTop();d.dismiss();
                    }).show();
    }

    private void layoutGrid(){
        int width=list.getWidth()>0?list.getWidth():Math.max(0,getWidth()-dp(24));
        boolean landscape=getWidth()>getHeight();
        list.setHorizontalSpacing(dp(landscape?14:8));
        list.setVerticalSpacing(grid?dp(12):0);
        list.setNumColumns(grid?Math.max(1,width/dp(landscape?142:154)):1);
    }

    private int restoredIndex=-1,restoredOffset;
    android.os.Bundle snapshot(){
        android.os.Bundle b=new android.os.Bundle();
        b.putString("owner",LocalHistory.owner(host));
        b.putString("scope",scope);
        b.putInt("mode",mode);
        b.putString("group",group);
        b.putString("title",groupTitle);
        b.putBoolean("search",search.getVisibility()==VISIBLE);
        b.putString("query",search.getText().toString());
        b.putString("previous",previousQuery);
        b.putBoolean("previousSearch",previousSearch);
        b.putInt("returnPosition",returnPosition);
        b.putInt("returnOffset",returnOffset);
        b.putInt("index",list.getFirstVisiblePosition());
        b.putInt("offset",list.getChildCount()==0?0:list.getChildAt(0).getTop());
        return b;
    }
    void restore(android.os.Bundle b){
        if(!scope.equals(b.getString("scope")) || !LocalHistory.owner(host).equals(b.getString("owner")))return;
        mode=b.getInt("mode");
        group=b.getString("group");groupTitle=b.getString("title");
        previousQuery=b.getString("previous","");
        previousSearch=b.getBoolean("previousSearch");
        returnPosition=b.getInt("returnPosition");returnOffset=b.getInt("returnOffset");
        restoredIndex=b.getInt("index");restoredOffset=b.getInt("offset");
        if(b.getBoolean("search")){
            title.setVisibility(GONE);search.setVisibility(VISIBLE);searchIcon(true);
            searchButton.setContentDescription(host.getString(R.string.tablet_close));
            search.setText(b.getString("query",""));
            search.setSelection(search.length());
        }
    }

    private void menu(){
        LinearLayout bar=(LinearLayout)getChildAt(0);
        PopupMenu m=new PopupMenu(host,bar.getChildAt(bar.getChildCount()-1));
        if(compact){
            for(int i=0;i<filters.getChildCount();i++){
                TextView filter=(TextView)filters.getChildAt(i);
                m.getMenu().add(filter.getText()).setCheckable(true).setChecked(mode==i)
                        .setOnMenuItemClickListener(item->{filter.performClick();return true;});
            }
        }
        if(!overview)m.getMenu().add(R.string.ux_sort).setOnMenuItemClickListener(item->{
            chooseSort();
            return true;
        });
        if(ListeningQueue.available(host))m.getMenu().add(R.string.music_resume).setOnMenuItemClickListener(i->{ListeningQueue.resume(host);return true;});
        if(!overview && !shown.isEmpty())for(boolean shuffle:new boolean[]{false,true})
            m.getMenu().add(shuffle?R.string.audio_shuffle:R.string.music_play_all).setOnMenuItemClickListener(i->{
                if(!shown.isEmpty())play(shown.get(0),shuffle);return true;});
        m.getMenu().add(R.string.music_crossfade).setOnMenuItemClickListener(i->{AudioLibrary.fadeSettings(host);return true;});
        m.getMenu().add(R.string.music_import).setOnMenuItemClickListener(i->{LocalAudioImport.choose(host);return true;});
        String exported=AudioExportWorker.lastResult(host);
        if(exported!=null)m.getMenu().add(R.string.ux_export_report).setOnMenuItemClickListener(i->{
            new AlertDialog.Builder(host,R.style.TabletDialog).setTitle(R.string.ux_export_report)
                    .setView(reportView(exported,true)).setPositiveButton(android.R.string.ok,null).show();
            return true;
        });
        String report=LocalAudioImport.report(host);
        if(report!=null)m.getMenu().add(R.string.ux_report).setOnMenuItemClickListener(i->{
            AlertDialog dialog=new AlertDialog.Builder(host,R.style.TabletDialog).setTitle(R.string.ux_report).setView(reportView(report))
                    .setPositiveButton(android.R.string.ok,null).create();
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            dialog.show();
            return true;
        });
        m.getMenu().add(R.string.music_storage).setOnMenuItemClickListener(i->{DownloadRemoval.storage(host);return true;});
        m.show();
    }
    View reportView(String report){return reportView(report,false);}
    private View reportView(String report,boolean export){
        String owner=TransferReport.scope(host);
        boolean detailed=TransferReport.available(host,export);
        LinearLayout body=new LinearLayout(host);
        body.setOrientation(VERTICAL);
        body.setFocusableInTouchMode(true);
        body.requestFocus();
        body.setPadding(dp(16),0,dp(16),0);
        String[] lines=report.split("\n");
        TextView summary=label(15);
        summary.setMaxLines(5);
        summary.setText(lines[0]);
        body.addView(summary);
        if(export && AudioExportWorker.reportUnavailable(host)){
            TextView warning=label(15);
            warning.setText(detailed?R.string.export_prior_details:R.string.export_no_details);
            body.addView(warning);
        }
        if(lines.length<=1 && !detailed)return body;
        EditText filter=new EditText(host);
        filter.setSingleLine();
        filter.setHint(R.string.ux_report_search);
        body.addView(filter);
        TextView noMatches=label(15);
        noMatches.setText(R.string.ux_empty_filter);
        noMatches.setGravity(Gravity.CENTER);
        body.addView(noMatches,-1,-2);
        ListView rows=new ListView(host){
            @Override protected void onMeasure(int width,int height){
                int max=getResources().getDisplayMetrics().heightPixels/2;
                if(MeasureSpec.getMode(height)!=MeasureSpec.UNSPECIFIED)max=Math.min(max,MeasureSpec.getSize(height));
                super.onMeasure(width,MeasureSpec.makeMeasureSpec(max,MeasureSpec.AT_MOST));
            }
        };
        Button more=new Button(host);
        more.setText(R.string.ux_more_results);
        if(detailed)rows.addFooterView(more,null,true);
        rows.setEmptyView(noMatches);
        ArrayAdapter<String> entries=new ArrayAdapter<>(host,android.R.layout.simple_list_item_1,new ArrayList<>());
        rows.setAdapter(entries);
        body.addView(rows,new LayoutParams(-1,-2));
        filter.setOnFocusChangeListener((view,focused)->summary.setVisibility(focused && getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE?GONE:VISIBLE));
        class Results {
            volatile int generation;
            String term;
            final Runnable search=()->load(0);
            void filter(String text){
                if(text.equals(term))return;
                term=text;
                generation++;
                more.setEnabled(false);
                body.removeCallbacks(search);
                if(text.isEmpty())load(0);
                else body.postDelayed(search,220);
            }
            void load(int offset){
                int request=++generation;
                String query=term;
                more.setEnabled(false);
                if(worker.isShutdown())return;
                worker.execute(()->{
                    if(request!=generation)return;
                    List<String> page;
                    try{page=TransferReport.page(host,owner,export,query,offset,101);}
                    catch(java.io.IOException e){page=Collections.singletonList(host.getString(R.string.pad_transfer_error));}
                    List<String> values=page;
                    host.runOnUiThread(()->{
                        if(generation!=request || !owner.equals(TransferReport.scope(host)) || PrivateSession.active())return;
                        if(offset==0)entries.clear();
                        entries.addAll(values.subList(0,Math.min(100,values.size())));
                        more.setEnabled(true);
                        more.setVisibility(values.size()>100?VISIBLE:GONE);
                        boolean empty=entries.getCount()==0;
                        rows.setVisibility(empty?GONE:VISIBLE);
                        noMatches.setVisibility(empty?VISIBLE:GONE);
                        if(offset==0)rows.setSelection(0);
                    });
                });
            }
        }
        Results results=new Results();
        more.setOnClickListener(v->results.load(entries.getCount()));
        body.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){}
            public void onViewDetachedFromWindow(View v){
                results.generation++;
                body.removeCallbacks(results.search);
            }
        });
        filter.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(android.text.Editable s){
                String term=s.toString().trim().toLowerCase(Locale.ROOT);
                if(detailed){
                    results.filter(term);
                    return;
                }
                entries.setNotifyOnChange(false);
                entries.clear();
                for(int i=1;i<lines.length;i++)
                    if(!lines[i].isEmpty() && lines[i].toLowerCase(Locale.ROOT).contains(term))entries.add(lines[i]);
                entries.notifyDataSetChanged();
                rows.setSelection(0);
            }
        });
        filter.setText("");
        return body;
    }
    private final BaseAdapter adapter=new SongsAdapter();
    private final class SongsAdapter extends BaseAdapter implements SectionIndexer {
        public Object[] getSections(){return letters.toArray();}
        public int getPositionForSection(int section){
            return starts.isEmpty()?0:starts.get(Math.max(0,Math.min(section,starts.size()-1)));
        }
        public int getSectionForPosition(int position){
            int i=Collections.binarySearch(starts,position);
            return i<0?Math.max(0,-i-2):i;
        }
        public int getCount(){return shown.size();}
        public Card getItem(int i){return shown.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View recycled,ViewGroup parent){
            Card c=getItem(i);
            LinearLayout row=(LinearLayout)recycled;
            if(row==null){
                row=new LinearLayout(host);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0,dp(6),0,dp(6));
                row.addView(new ImageView(host),dp(52),dp(52));
                LinearLayout lines=new LinearLayout(host);
                lines.setOrientation(VERTICAL);
                lines.addView(label(13),-1,-2);
                lines.addView(label(16),-1,-2);
                lines.addView(label(13),-1,-2);
                row.addView(lines,new LayoutParams(0,-2,1));
                action(row,"⋮",()->{});
            }
            ImageView image=(ImageView)row.getChildAt(0);
            row.setOrientation(grid?VERTICAL:HORIZONTAL);
            int side=grid?Math.max(dp(112),list.getColumnWidth()-dp(8)):dp(52);
            image.setLayoutParams(new LayoutParams(grid?-1:side,side));
            image.setVisibility(split?GONE:VISIBLE);
            Glide.with(image).load(c.thumbnail).signature(new com.bumptech.glide.signature.ObjectKey(c.thumbnail.lastModified())).centerCrop().error(MusicArtwork.placeholder(host,c.channel,c.title)).into(image);
            LinearLayout lines=(LinearLayout)row.getChildAt(1);
            lines.setLayoutParams(grid?new LayoutParams(-1,-2):new LayoutParams(0,-2,1));
            TextView section=(TextView)lines.getChildAt(0);
            boolean albumStart=!overview && displayMode==4 && sort==0 && (i==0 || !shown.get(i-1).album.equals(c.album));
            section.setVisibility(albumStart?VISIBLE:GONE);
            if(albumStart){
                section.setText(collection(c,5).split("\u0000")[0]);
                section.setTextColor(colors.accent);
            }
            ((TextView)lines.getChildAt(1)).setText(c.title);
            TextView meta=(TextView)lines.getChildAt(2);
            meta.setVisibility(split?GONE:VISIBLE);
            meta.setTextColor(colors.muted);
            meta.setText(c.channel+(displayMode==4 && sort==0 || c.album.isEmpty()?"":" · "+c.album));
            View more=row.getChildAt(2);
            more.setVisibility(overview?GONE:VISIBLE);
            if(overview){
                String key=collection(c,displayMode);
                String caption=grid?key.substring(0,key.indexOf(0)):key;
                ((TextView)lines.getChildAt(1)).setText(caption);
                int count=counts.containsKey(key)?counts.get(key):0;
                String tracks=count==1?host.getString(R.string.ux_single):host.getString(R.string.ux_tracks,count);
                meta.setText((grid && !c.channel.isEmpty()?c.channel+" · ":"")+tracks);
                row.setOnClickListener(v->{
                    returnPosition=list.getFirstVisiblePosition();
                    returnOffset=list.getChildCount()==0?0:list.getChildAt(0).getTop();
                    previousSearch=search.getVisibility()==VISIBLE;
                    previousQuery=search.getText().toString();
                    if(previousSearch)searchToggle();
                    group=key;groupTitle=caption;filter();listTop();
                });
            }else row.setOnClickListener(v->{hideKeyboard();play(c,false);});
            more.setContentDescription(host.getString(R.string.music_options)+" "+c.title);
            more.setOnClickListener(v->DownloadCardPresenter.showActions(host,c));
            return row;
        }
    };
}
