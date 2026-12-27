package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Ordered snapshot in the same account library used by the player and Android Auto. */
final class DownloadedPlaylist {
    static String owner(Context context) {
        return AppPrefs.instance(context).tabletAccountKey("tablet_local_playlists");
    }

    static boolean save(Context context,String owner,String title,List<Video> tracks) {
        if (PrivateSession.active() || !owner.equals(owner(context)) || tracks.isEmpty()) return false;
        AppPrefs prefs = AppPrefs.instance(context);
        String raw = prefs.getData(owner);
        try {
            JSONObject lists = raw == null || raw.isEmpty() ? new JSONObject() : new JSONObject(raw);
            put(lists,title,tracks);
            prefs.setData(owner,lists.toString());
            return true;
        } catch (JSONException malformed) {
            return false;
        }
    }

    static void put(JSONObject lists,String title,List<Video> tracks) throws JSONException {
        String name = title;
        for (int suffix=2;lists.has(name);suffix++) {
            if (matches(lists.optJSONArray(name),tracks)) return;
            name = title+" ("+suffix+")";
        }
        JSONArray rows = new JSONArray();
        for (Video track : tracks) rows.put(track.toString());
        lists.put(name,rows);
    }

    private static boolean matches(JSONArray rows,List<Video> tracks) {
        if (rows == null || rows.length() != tracks.size()) return false;
        for (int i=0;i<rows.length();i++) {
            Video existing = Video.fromString(rows.optString(i));
            if (existing == null || !tracks.get(i).videoId.equals(existing.videoId)) return false;
        }
        return true;
    }
}
