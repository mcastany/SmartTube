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
        tags.genre = edits.getString(key+".music.genre",tags.genre);
        tags.year = edits.getString(key+".music.year",tags.year);
        tags.track = edits.getInt(key+".music.track",0);
        return tags;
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
        ScrollView scroll = new ScrollView(context);
        scroll.addView(form);
        new AlertDialog.Builder(context,R.style.TabletDialog).setTitle(R.string.music_edit).setView(scroll)
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.pad_save,(d,which) -> {
                    if (!owner.equals(DownloadLibraries.current(context)) || !DownloadLibraries.visible(context,key)) return;
                    SharedPreferences.Editor editor = prefs(context).edit();
                    for (int i=0;i<fields.length;i++) {
                        String value = inputs[i].getText().toString().trim();
                        String field = key+".music."+fields[i];
                        if (i==5) editor.putInt(field,value.matches("[0-9]{1,4}") ? Integer.parseInt(value) : 0);
                        else if (i==0 && value.isEmpty()) editor.remove(field);
                        else editor.putString(field,value);
                    }
                    editor.apply();
                    if (saved!=null) saved.run();
                    OfflineVideos.changed();
                }).show();
    }
}
