package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import android.content.SharedPreferences;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** A separate opt-in store. Do not copy entries from shared resume data. */
public final class LocalHistory {
    private LocalHistory() {}
    public static final int LIMIT = 200;

    public static String owner(Context context) {
        return AppPrefs.instance(context).tabletAccountKey("recent_titles");
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(owner(context),0);
    }

    public static boolean allowed(Context context) {
        GeneralData general = GeneralData.instance(context);
        return !PrivateSession.active() && com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData.instance(context).isPasswordAccepted()
                && !general.isChildModeEnabled() && general.getHistoryState()!=GeneralData.HISTORY_DISABLED;
    }

    public static boolean enabled(Context context) {
        return prefs(context).getBoolean("enabled",false);
    }

    public static void enabled(Context context,boolean on) {
        prefs(context).edit().putBoolean("enabled",on).apply();
    }

    public static final class Entry {
        public final String id,title;
        public final long when;
        final int day;
        Entry(String id,String title,long when,int day) {
            this.id=id;
            this.title=title;
            this.when=when;
            this.day=day;
        }
    }

    static List<Entry> read(SharedPreferences prefs) {
        List<Entry> entries = new ArrayList<>();
        try {
            JSONArray rows = new JSONArray(prefs.getString("titles","[]"));
            for (int i=0;i<rows.length() && i<LIMIT;i++) {
                JSONObject row = rows.optJSONObject(i);
                if (row==null || !row.optString("id").matches("[a-zA-Z0-9_-]+")) continue;
                entries.add(new Entry(row.optString("id"),row.optString("title"),row.optLong("when"),row.optInt("day")));
            }
        } catch (JSONException ignored) {}
        return entries;
    }

    private static void write(SharedPreferences prefs,List<Entry> entries) {
        JSONArray rows = new JSONArray();
        try {
            for (Entry entry : entries) rows.put(new JSONObject().put("id",entry.id).put("title",entry.title)
                    .put("when",entry.when).put("day",entry.day));
            prefs.edit().putString("titles",rows.toString()).apply();
        } catch (JSONException ignored) {}
    }

    public static synchronized void record(Context context,String id,String title,boolean restricted) {
        if (restricted || id==null || !id.matches("[a-zA-Z0-9_-]+") || !enabled(context) || !allowed(context)) return;
        SharedPreferences store = prefs(context);
        List<Entry> entries = read(store);
        Calendar now = Calendar.getInstance();
        int day = ViewingStats.day(now);
        if (!entries.isEmpty() && id.equals(entries.get(0).id) && entries.get(0).day==day &&
                entries.get(0).title.equals(title) && now.getTimeInMillis()-entries.get(0).when < 30000) return;
        for (int i=entries.size()-1;i>=0;i--) {
            Entry old = entries.get(i);
            if (old.day==day && id.equals(old.id)) entries.remove(i);
        }
        String label = title==null || title.trim().isEmpty() ? id : title.substring(0,Math.min(title.length(),512));
        entries.add(0,new Entry(id,label,now.getTimeInMillis(),day));
        if (entries.size()>LIMIT) entries.remove(entries.size()-1);
        write(store,entries);
    }

    public static List<Entry> entries(Context context,Calendar date) {
        List<Entry> result = new ArrayList<>();
        if (!allowed(context)) return result;
        for (Entry entry : read(prefs(context)))
            if (date==null || ViewingStats.day(date)==entry.day) result.add(entry);
        return result;
    }

    public static synchronized void clear(Context context) {
        prefs(context).edit().remove("titles").apply();
        ListeningQueue.clear(context);
    }

    public static synchronized void remove(Context context,Entry target) {
        SharedPreferences store = prefs(context);
        List<Entry> entries = read(store);
        for (int i=entries.size()-1;i>=0;i--) {
            Entry item = entries.get(i);
            if (item.when == target.when && item.id.equals(target.id)) entries.remove(i);
        }
        write(store,entries);
    }
}
