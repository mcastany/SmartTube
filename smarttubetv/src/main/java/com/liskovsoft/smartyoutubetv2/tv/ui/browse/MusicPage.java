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
    private final ListView list;
    private final TextView empty,title,searchButton;
    private final HorizontalScrollView strip;
    private boolean compact,split;
    private final EditText search;
    private final LinearLayout filters;
    private int mode,generation;
    private final Runnable reload=this::load;

    MusicPage(Activity h,Runnable back) {
        super(h);
        host=h;
        colors=TabletTheme.of(h);
        scope=DownloadLibraries.current(h);
        setBackgroundColor(colors.background);
        setClickable(true);
        setOrientation(VERTICAL);
        setPadding(dp(12),dp(8),dp(12),0);
        LinearLayout bar=new LinearLayout(h);
        addView(bar,-1,-2);
        action(bar,"‹",back).setContentDescription(h.getString(android.R.string.cancel));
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
        searchButton=action(bar,"⌕",this::searchToggle);
        searchButton.setContentDescription(h.getString(R.string.music_search));
        action(bar,"⋮",this::menu).setContentDescription(h.getString(R.string.music_options));
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable s){filter();}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
        });
        strip=new HorizontalScrollView(h);
        filters=new LinearLayout(h);
        strip.setHorizontalScrollBarEnabled(false);
        strip.addView(filters);
        addView(strip,-1,-2);
        for(int key:new int[]{R.string.music_songs,R.string.music_recent,R.string.music_most,
                R.string.music_favorites,R.string.music_artists,R.string.music_albums}) {
            int i=filters.getChildCount();
            action(filters,h.getString(key),()->{mode=i;filter();listTop();});
        }
        empty=label(16);
        empty.setGravity(Gravity.CENTER);
        empty.setOnClickListener(v->{mode=0;search.setText("");});
        addView(empty,-1,-2);
        list=new ListView(h);
        list.setAdapter(adapter);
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
        if(split!=sideBySide){
            split=sideBySide;
            setOrientation(split?HORIZONTAL:VERTICAL);
            setPadding(dp(12),split?0:dp(8),dp(12),0);
            getChildAt(0).setLayoutParams(split?new LayoutParams(0,-2,1):new LayoutParams(-1,-2));
            empty.setLayoutParams(split?new LayoutParams(0,-1,1):new LayoutParams(-1,-2));
            list.setLayoutParams(split?new LayoutParams(0,-1,1):new LayoutParams(-1,0,1));
            list.invalidateViews();
        }
        super.onMeasure(width,height);
    }
    private void hideKeyboard(){
        ((android.view.inputmethod.InputMethodManager)host.getSystemService(Activity.INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(getWindowToken(),0);
    }
    private void listTop(){list.setSelection(0);}
    private void searchToggle(){
        boolean open=search.getVisibility()!=VISIBLE;
        title.setVisibility(open?GONE:VISIBLE);
        searchButton.setText(open?"×":"⌕");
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
        new Thread(()->{
            ArrayList<Card> result=new ArrayList<>();
            for(Object item:OfflineVideos.library(host.getApplicationContext())) if(item instanceof Card){
                Card card=(Card)item;
                if(card.audioOnly && !card.size.isEmpty()) result.add(card);
            }
            host.runOnUiThread(()->{
                if(ticket!=generation || !isAttachedToWindow() || !scope.equals(DownloadLibraries.current(host))) return;
                songs.clear();songs.addAll(result);filter();
            });
        },"Music library").start();
    }
    private void filter(){
        for(int i=0;i<filters.getChildCount();i++){
            TextView v=(TextView)filters.getChildAt(i);
            if(i==mode && !v.isSelected())v.post(()->v.requestRectangleOnScreen(
                    new android.graphics.Rect(0,0,v.getWidth(),v.getHeight()),true));
            v.setSelected(i==mode);
            v.setTextColor(i==mode?colors.accent:colors.muted);
        }
        String term=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        shown.clear();
        Map<String,Long> rank=new HashMap<>();
        for(Card c:songs){
            if(!(c.title+" "+c.channel+" "+c.album).toLowerCase(Locale.ROOT).contains(term)) continue;
            if(mode==3 && !AudioLibrary.favorite(host,c.key()))continue;
            if(mode==1 || mode==2){
                long n=AudioLibrary.score(host,c.key(),mode==1);
                if(n==0)continue;
                rank.put(c.key(),n);
            }
            shown.add(c);
        }
        Collections.sort(shown,(a,b)->{
            if(mode==1 || mode==2)return Long.compare(rank.get(b.key()),rank.get(a.key()));
            return order(a).compareToIgnoreCase(order(b));
        });
        empty.setText(songs.isEmpty()?R.string.music_empty:R.string.music_clear);
        adapter.notifyDataSetChanged();
    }
    private String order(Card c){return (mode==4?c.channel:mode==5?c.album:"")+" "+c.title;}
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
        if(ListeningQueue.available(host))m.getMenu().add(R.string.music_resume).setOnMenuItemClickListener(i->{ListeningQueue.resume(host);return true;});
        if(!shown.isEmpty())for(boolean shuffle:new boolean[]{false,true})
            m.getMenu().add(shuffle?R.string.audio_shuffle:R.string.music_play_all).setOnMenuItemClickListener(i->{
                if(!shown.isEmpty())play(shown.get(0),shuffle);return true;});
        m.getMenu().add(R.string.music_crossfade).setOnMenuItemClickListener(i->{AudioLibrary.fadeSettings(host);return true;});
        m.getMenu().add(R.string.music_storage).setOnMenuItemClickListener(i->{DownloadRemoval.storage(host);return true;});
        m.show();
    }
    private final BaseAdapter adapter=new BaseAdapter(){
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
                lines.addView(label(16),-1,-2);
                lines.addView(label(13),-1,-2);
                row.addView(lines,new LayoutParams(0,-2,1));
                action(row,"⋮",()->{});
            }
            ImageView image=(ImageView)row.getChildAt(0);
            image.setVisibility(split?GONE:VISIBLE);
            Glide.with(image).load(c.thumbnail).centerCrop().error(MusicArtwork.placeholder(host,c.channel,c.title)).into(image);
            LinearLayout lines=(LinearLayout)row.getChildAt(1);
            ((TextView)lines.getChildAt(0)).setText(c.title);
            TextView meta=(TextView)lines.getChildAt(1);
            meta.setVisibility(split?GONE:VISIBLE);
            meta.setTextColor(colors.muted);
            meta.setText(c.channel+(c.album.isEmpty()?"":" · "+c.album));
            row.setOnClickListener(v->{hideKeyboard();play(c,false);});
            View more=row.getChildAt(2);
            more.setContentDescription(host.getString(R.string.music_options)+" "+c.title);
            more.setOnClickListener(v->DownloadCardPresenter.showActions(host,c));
            return row;
        }
    };
}
