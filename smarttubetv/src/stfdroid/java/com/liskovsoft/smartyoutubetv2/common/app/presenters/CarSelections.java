package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import android.content.SharedPreferences;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;

/** Resolve only IDs actually issued for this account, without treating controller input as a URL. */
final class CarSelections {
    private static final int KEEP = 12;
    static String key(String scope, String id) {
        return UUID.nameUUIDFromBytes((scope + "\n" + id).getBytes(StandardCharsets.UTF_8)).toString();
    }

    // A track can appear in Downloads and Resume in different positions.
    static String queueKey(String scope, List<Video> tracks) {
        StringBuilder ids = new StringBuilder();
        for (Video track : tracks) {
            ids.append(track.videoId);
            if (track.offlineAudio!=null) ids.append(track.offlineAudio ? "~a" : "~v");
            ids.append('/');
        }
        return key(scope,ids.toString());
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("auto_selection_cache",0);
    }

    static synchronized void remember(Context context, String scope, CarCatalog.Page page) {
        if (page.tracks.isEmpty() || !LocalHistory.allowed(context)) return;
        JSONArray data = new JSONArray();
        for (Video video : page.tracks) {
            data.put(new JSONArray().put(video.videoId).put(video.getTitle()).put(video.getAuthor()).put(video.offlineAudio));
        }
        SharedPreferences store = prefs(context);
        String owner = key(scope,"owner");
        int slot = (store.getInt("slot",-1)+1)%KEEP;
        store.edit().putString("owner"+slot,owner).putString("items"+slot,data.toString())
                .putString("queue"+slot,page.selectionKey)
                .putInt("slot",slot).apply();
    }

    static synchronized List<Video> lookup(Context context, String scope, String token, CarCatalog.Page page) {
        List<Video> restored = new ArrayList<>();
        if (token == null || scope == null || !LocalHistory.allowed(context)) return restored;
        SharedPreferences store = prefs(context);
        String owner = key(scope,"owner");
        for (int i=0;i<KEEP;i++) {
            int slot = (store.getInt("slot",-1)+KEEP-i)%KEEP;
            if (!owner.equals(store.getString("owner"+slot,null))) continue;
            try {
                JSONArray data = new JSONArray(store.getString("items"+slot,"[]"));
                // Older cache entries used the account scope directly.
                String queue = store.getString("queue"+slot,scope);
                boolean found = false;
                for (int j=0;j<data.length();j++) {
                    JSONArray row = data.getJSONArray(j);
                    String id = row.getString(0);
                    if (!id.matches("[a-zA-Z0-9_-]+")) continue;
                    Video video = Video.from(id);
                    video.title = row.optString(1,id);
                    video.author = row.optString(2,"");
                    if (!row.isNull(3)) video.offlineAudio=row.getBoolean(3);
                    restored.add(video);
                    found |= key(queue,id).equals(token);
                }
                if (found) {
                    page.selectionKey = queue;
                    return restored;
                }
            } catch (JSONException ignored) { }
            restored.clear();
        }
        return restored;
    }
}
