package com.liskovsoft.smartyoutubetv2.tv.ui.browse.video;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.EditText;
import android.widget.Toast;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.tv.R;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class SubscriptionFolders {
    interface Selection { void select(String name, JSONObject members); }
    private final AppPrefs prefs;
    private final String key;
    private JSONObject folders;

    SubscriptionFolders(Activity host) {
        prefs = AppPrefs.instance(host);
        key = owner();
        String raw = prefs.getData(key);
        try { folders = new JSONObject(raw == null ? "{}" : raw); }
        catch (JSONException ignored) { folders = new JSONObject(); }
    }

    private String owner() { return prefs.tabletAccountKey("subscription_folders"); }

    JSONObject members(String name) {
        return name == null || !key.equals(owner()) ? null : folders.optJSONObject(name);
    }

    private static List<String> keys(JSONObject object) {
        List<String> result = new ArrayList<>();
        for (java.util.Iterator<String> it = object.keys(); it.hasNext();) result.add(it.next());
        return result;
    }

    void show(Activity host, List<Video> videos, Selection callback) {
        if (!key.equals(owner())) return;
        List<String> names = keys(folders);
        Collections.sort(names,String.CASE_INSENSITIVE_ORDER);
        names.add(0,host.getString(R.string.pad_new_folder));
        new AlertDialog.Builder(host,R.style.TabletDialog).setTitle(R.string.pad_folders)
                .setItems(names.toArray(new String[0]),(d,i) -> {
                    if (i == 0) {
                        EditText input = new EditText(host);
                        input.setSingleLine();
                        input.setHint(R.string.pad_folder_name);
                        new AlertDialog.Builder(host,R.style.TabletDialog).setTitle(R.string.pad_new_folder).setView(input)
                                .setPositiveButton(android.R.string.ok,(dialog,n) -> {
                                    String name = input.getText().toString().trim();
                                    if (!name.isEmpty()) edit(host,name,videos,callback);
                                }).setNegativeButton(android.R.string.cancel,null).show();
                    } else edit(host,names.get(i),videos,callback);
                }).setNeutralButton(R.string.tablet_reset,(d,i) -> callback.select(null,null))
                .setNegativeButton(android.R.string.cancel,null).show();
    }

    private void edit(Activity host,String name,List<Video> videos,Selection callback) {
        JSONObject existing = members(name);
        com.liskovsoft.smartyoutubetv2.common.app.presenters.ChannelChoices channels =
                new com.liskovsoft.smartyoutubetv2.common.app.presenters.ChannelChoices();
        if (existing != null) for (String id : keys(existing)) channels.add(id,existing.optString(id));
        for (Video video : videos) channels.add(video.getChannelIdOrName(),video.getAuthor());
        List<String> ids = channels.sortedKeys();
        String[] labels = channels.labels(ids);
        boolean[] checked = new boolean[ids.size()];
        for (int i=0;i<ids.size();i++) checked[i] = existing != null && existing.has(ids.get(i));
        AlertDialog.Builder editor = new AlertDialog.Builder(host,R.style.TabletDialog).setTitle(name)
                .setMultiChoiceItems(labels,checked,(d,i,selected) -> checked[i]=selected)
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.pad_apply_folder,(dialog,index) -> {
                    if (!key.equals(owner())) return;
                    JSONObject selected = new JSONObject();
                    try {
                        for (int i=0;i<checked.length;i++) if (checked[i]) selected.put(ids.get(i),channels.name(ids.get(i)));
                        if (selected.length()==0) {
                            Toast.makeText(host,R.string.pad_pick_channel,Toast.LENGTH_SHORT).show();
                            return;
                        }
                        folders.put(name,selected);
                    } catch (JSONException ignored) { return; }
                    prefs.setData(key,folders.toString());
                    callback.select(name,selected);
                });
        if (existing != null) editor.setNeutralButton(R.string.tablet_delete,(d,i) ->
                new AlertDialog.Builder(host,R.style.TabletDialog).setTitle(name).setMessage(R.string.pad_delete_folder)
                    .setPositiveButton(R.string.tablet_delete,(dialog,index) -> {
                        if (!key.equals(owner())) return;
                        folders.remove(name);
                        prefs.setData(key,folders.toString());
                        callback.select(null,null);
                    }).setNegativeButton(android.R.string.cancel,null).show());
        editor.show();
    }
}
