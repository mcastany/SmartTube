package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.prefs.*;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;

public final class RecentQueries {
    private RecentQueries() {}
    private static String key(Context context) {
        return AppPrefs.instance(context).tabletAccountKey("queries");
    }
    private static boolean allowed(Context context) {
        return !PrivateSession.active() && !SearchData.instance(context).isSearchHistoryDisabled()
                && GeneralData.instance(context).getHistoryState() != GeneralData.HISTORY_DISABLED
                && AccountsData.instance(context).isPasswordAccepted();
    }

    public static List<String> list(Context context) {
        List<String> values = new ArrayList<>();
        if (!allowed(context)) return values;
        try {
            JSONArray array = new JSONArray(context.getSharedPreferences("tablet_recents",0).getString(key(context),"[]"));
            for (int i=0;i<array.length();i++) values.add(array.getString(i));
        } catch (org.json.JSONException ignored) { values.clear(); }
        return values;
    }

    public static void update(Context context,String query,boolean remove) {
        if (!allowed(context) || query == null || query.trim().isEmpty()) return;
        List<String> values = list(context);
        values.remove(query.trim());
        if (!remove) values.add(0,query.trim());
        while (values.size() > 12) values.remove(values.size()-1);
        context.getSharedPreferences("tablet_recents",0).edit().putString(key(context),new JSONArray(values).toString()).apply();
    }

    public static void clear(Context context) {
        context.getSharedPreferences("tablet_recents",0).edit().remove(key(context)).apply();
    }
}
