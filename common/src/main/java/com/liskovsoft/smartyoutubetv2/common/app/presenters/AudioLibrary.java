package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import com.liskovsoft.smartyoutubetv2.common.R;
import org.json.JSONObject;

/** Keep user edits and favorites local to the active library. Source metadata stays intact. */
public final class AudioLibrary {
    private AudioLibrary() {}

    static SharedPreferences prefs(Context context) {
        return DownloadLibraries.state(context,DownloadLibraries.current(context));
    }

    static MusicTags tags(Context context,String key) {
        JSONObject data = new OfflineMetadata(context,key).data;
        String id = DownloadKey.source(key);
        String title = context.getSharedPreferences("offline",0).getString(key,data.optString("Title",id));
        MusicTags tags = new MusicTags(title,data.optString("Channel"),data.optString("Category"),
                data.optString("Description"),data.optString("Subtitle"),data.optString("Views"),
                data.optString("Published"),data.optString("Uploaded"),id);
        SharedPreferences edits = prefs(context);
        tags.title = edits.getString(key+".music.title",tags.title);
        tags.artist = edits.getString(key+".music.artist",tags.artist);
        tags.album = edits.getString(key+".music.album",tags.album);
        tags.genre = edits.getString(key+".music.genre",data.optString("Genre",tags.genre));
        tags.year = edits.getString(key+".music.year",data.optString("Year",tags.year));
        tags.track = edits.getInt(key+".music.track",data.optInt("Track",0));
        tags.cleared=edits.getInt(key+".music.cleared",0);
        if(key.startsWith("local_")){
            for(int i=3;i<=5;i++){
                String field=i==3?"Genre":i==4?"Year":"Track";
                String value=i==3?tags.genre:i==4?tags.year:String.valueOf(tags.track);
                if(data.has(field) && data.optString(field).equals(value))tags.preserve|=1<<i;
            }
        }
        return tags;
    }

    public static void fadeSettings(Context c){
        SharedPreferences p=prefs(c);
        new AlertDialog.Builder(c,R.style.TabletDialog).setTitle(R.string.music_crossfade)
                .setSingleChoiceItems(new String[]{c.getString(R.string.music_off),"2 s","4 s","6 s"},
                        p.getInt("fadeMs",0)/2000,(d,i)->{p.edit().putInt("fadeMs",i*2000).apply();d.dismiss();}).show();
    }

    static boolean spoken(Context context,String key) {
        String genre=tags(context,key).genre.toLowerCase(java.util.Locale.ROOT);
        return prefs(context).getBoolean(key+".music.spoken",genre.contains("podcast")
                || genre.contains("audiobook") || genre.contains("lecture") || genre.contains("audiolibro"));
    }

    static long threshold(long duration){
        return duration>0?Math.max(1,Math.min(30000,duration/2)):30000;
    }
    static void recent(Context c,String key){
        if(!LocalHistory.allowed(c) || !DownloadLibraries.visible(c,key))return;
        stats(c).edit().putLong(key+".recent",System.currentTimeMillis()).apply();
        OfflineVideos.changed();
    }
    static void listened(Context c,String key) {
        if (!LocalHistory.allowed(c) || !DownloadLibraries.visible(c,key)) return;
        SharedPreferences p=stats(c);
        p.edit().putInt(key+".plays",p.getInt(key+".plays",0)+1).apply();
        OfflineVideos.changed();
    }
    static SharedPreferences stats(Context c) {
        return c.getSharedPreferences("music."+LocalHistory.owner(c)+"."+DownloadLibraries.current(c),0);
    }
    public static long score(Context c,String key,boolean recent) {
        if (!LocalHistory.allowed(c)) return 0;
        return recent ? stats(c).getLong(key+".recent",0) : stats(c).getInt(key+".plays",0);
    }

    public static boolean favorite(Context context,String key) {
        return prefs(context).getBoolean(key+".music.favorite",false);
    }

    public static void toggle(Context context,String key) {
        if (!DownloadLibraries.visible(context,key)) return;
        prefs(context).edit().putBoolean(key+".music.favorite",!favorite(context,key)).apply();
        OfflineVideos.changed();
    }

    public static void edit(Context context,String key) { edit(context,key,null); }

    static void edit(Context context,String key,Runnable saved) {
        if (!DownloadLibraries.visible(context,key)) return;
        String owner = DownloadLibraries.current(context);
        MusicTags tags = tags(context,key);
        String[] values = {tags.title,tags.artist,tags.album,tags.genre,tags.year,tags.track > 0 ? ""+tags.track : ""};
        int[] labels = {R.string.music_title,R.string.music_artist,R.string.music_album,R.string.music_genre,R.string.music_year,R.string.music_track};
        String[] fields = {"title","artist","album","genre","year","track"};
        LinearLayout form = new LinearLayout(context);
        form.setOrientation(LinearLayout.VERTICAL);
        int gap = Math.round(context.getResources().getDisplayMetrics().density*20);
        form.setPadding(gap,gap/2,gap,0);
        EditText[] inputs = new EditText[fields.length];
        for (int i=0;i<fields.length;i++) {
            android.widget.TextView label = new android.widget.TextView(context);
            label.setText(labels[i]);
            form.addView(label);
            EditText input = inputs[i] = new EditText(context);
            input.setId(android.view.View.generateViewId());
            label.setLabelFor(input.getId());
            input.setSingleLine();
            if (i >= 4) {
                input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
                input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4)});
            }
            input.setText(values[i]);
            form.addView(input);
        }
        android.widget.CheckBox spoken=new android.widget.CheckBox(context);
        spoken.setText(R.string.spoken_preset);
        spoken.setChecked(spoken(context,key));
        form.addView(spoken);
        if(!PrivateSession.active())for(boolean reset:new boolean[]{false,true}){
            android.widget.Button button=new android.widget.Button(context);
            button.setText(reset?R.string.music_reset_art:R.string.music_cover);
            button.setOnClickListener(v->{
                if(PrivateSession.active() || !owner.equals(DownloadLibraries.current(context)) || !DownloadLibraries.visible(context,key))return;
                if(reset){
                    MusicArtwork.reset(context,DownloadStorage.file(context,key));
                    OfflineVideos.changed();
                    if(saved!=null)saved.run();
                }else context.startActivity(new android.content.Intent(context,MusicArtwork.class)
                        .putExtra("key",key).putExtra("library",owner).putExtra("account",LocalHistory.owner(context)));
            });
            form.addView(button);
        }
        ScrollView scroll = new ScrollView(context);
        scroll.addView(form);
        new AlertDialog.Builder(context,R.style.TabletDialog).setTitle(R.string.music_edit).setView(scroll)
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.pad_save,(d,which) -> {
                    if (!owner.equals(DownloadLibraries.current(context)) || !DownloadLibraries.visible(context,key)) return;
                    SharedPreferences.Editor editor = prefs(context).edit();
                    int cleared=tags.cleared;
                    for (int i=0;i<fields.length;i++) {
                        String value = inputs[i].getText().toString().trim();
                        String field = key+".music."+fields[i];
                        if(value.equals(values[i]))continue;
                        if(value.isEmpty() || i==5 && "0".equals(value))cleared|=1<<i;
                        else cleared&=~(1<<i);
                        if (i==5) editor.putInt(field,value.matches("[0-9]{1,4}") ? Integer.parseInt(value) : 0);
                        else if (i==0 && value.isEmpty()) editor.remove(field);
                        else editor.putString(field,value);
                    }
                    editor.putInt(key+".music.cleared",cleared).putBoolean(key+".music.edited",true);
                    editor.putBoolean(key+".music.spoken",spoken.isChecked()).apply();
                    if (saved!=null) saved.run();
                    OfflineVideos.changed();
                }).show();
    }
}
