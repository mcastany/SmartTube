package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Ordered snapshot in the same account library used by the player and Android Auto. */
public final class DownloadedPlaylist {
    private DownloadedPlaylist() {}
    private static volatile long revision;
    public static long revision() { return revision; }

    public static synchronized void store(Context context,String key,String json) {
        AppPrefs.instance(context).setData(key,json);
        revision++;
    }

    public static String data(Context context) {
        return AppPrefs.instance(context).getData(owner(context));
    }

    /** Keep unavailable entries for the numbered detail view, but hide entirely online lists. */
    public static Map<String,List<Video>> available(String data,Set<String> downloaded) {
        Map<String,List<Video>> result = new LinkedHashMap<>();
        if (data == null || downloaded.isEmpty()) return result;
        try {
            JSONObject lists = new JSONObject(data);
            for (Iterator<String> it = lists.keys();it.hasNext();) {
                String name = it.next();
                JSONArray entries = lists.optJSONArray(name);
                if (entries == null) continue;
                List<Video> tracks = new ArrayList<>();
                boolean playable = false;
                for (int i=0;i<entries.length();i++) {
                    Video video = Video.fromString(entries.optString(i));
                    if (video == null || video.videoId == null || !video.videoId.matches("[a-zA-Z0-9_-]+")) continue;
                    tracks.add(video);
                    playable |= downloaded.contains(video.videoId);
                }
                if (playable) result.put(name,tracks);
            }
        } catch (JSONException malformed) {
            android.util.Log.w("DownloadedPlaylist","Cannot read local playlists");
        }
        return result;
    }

    static String owner(Context context) {
        return AppPrefs.instance(context).tabletAccountKey("tablet_local_playlists");
    }

    // Older snapshots already contain playlist IDs when YouTube supplied them.
    // Never infer identity from the display name alone.
    static String existing(String raw,String source) {
        List<String> names = matchingLists(raw,source);
        return names.isEmpty() ? null : names.get(0);
    }

    static List<String> matchingLists(String raw,String source) {
        List<String> names = new ArrayList<>();
        if (raw == null || source == null || source.isEmpty()) return names;
        try {
            JSONObject lists = new JSONObject(raw);
            for (Iterator<String> it = lists.keys();it.hasNext();) {
                String name = it.next();
                JSONArray entries = lists.optJSONArray(name);
                if (entries == null || entries.length() == 0) continue;
                boolean same = true;
                for (int i=0;i<entries.length();i++) {
                    Video item = Video.fromString(entries.optString(i));
                    if (item == null || !source.equals(item.playlistId)) { same = false; break; }
                }
                if (same) names.add(name);
            }
        } catch (JSONException ignored) { }
        return names;
    }

    static synchronized boolean save(Context context,String owner,String title,List<Video> tracks,
                        String original,String replace,boolean copy) {
        return saveNamed(context,owner,title,tracks,original,replace,copy)!=null;
    }

    static synchronized String saveNamed(Context context,String owner,String title,List<Video> tracks,
                        String original,String replace,boolean copy) {
        String saved=replace;
        if (PrivateSession.active() || !owner.equals(owner(context)) || tracks.isEmpty()) return null;
        AppPrefs prefs = AppPrefs.instance(context);
        String raw = prefs.getData(owner);
        try {
            JSONObject lists = raw == null || raw.isEmpty() ? new JSONObject() : new JSONObject(raw);
            if (replace != null && !copy) {
                if (!java.util.Objects.equals(original,raw) || !lists.has(replace)) return null;
                replace(lists,replace,tracks);
            } else {
                saved=put(lists,title,tracks,copy);
            }
            store(context,owner,lists.toString());
            return saved;
        } catch (JSONException malformed) {
            return null;
        }
    }

    static void put(JSONObject lists,String title,List<Video> tracks) throws JSONException {
        put(lists,title,tracks,false);
    }

    static String put(JSONObject lists,String title,List<Video> tracks,boolean forceCopy) throws JSONException {
        String name = title;
        for (int suffix=2;lists.has(name);suffix++) {
            if (!forceCopy && matches(lists.optJSONArray(name),tracks)) return name;
            name = title+" ("+suffix+")";
        }
        replace(lists,name,tracks);
        return name;
    }

    static void replace(JSONObject lists,String name,List<Video> tracks) throws JSONException {
        JSONArray rows = new JSONArray();
        for (Video track : tracks) rows.put(track.toString());
        lists.put(name,rows);
    }

    private static boolean matches(JSONArray rows,List<Video> tracks) {
        if (rows == null || rows.length() != tracks.size()) return false;
        for (int i=0;i<rows.length();i++) {
            Video existing = Video.fromString(rows.optString(i));
            if (existing == null || !tracks.get(i).videoId.equals(existing.videoId)
                    || !java.util.Objects.equals(tracks.get(i).offlineAudio,existing.offlineAudio)
                    || !java.util.Objects.equals(tracks.get(i).playlistId,existing.playlistId)) return false;
        }
        return true;
    }
}
