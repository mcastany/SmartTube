package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import android.content.Context;
import android.content.SharedPreferences;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import java.util.ArrayList;
import java.util.List;

public final class TouchControls {
    private static final String[] KEYS = {"doubleSeek","swipeSeek","boost","lightSwipe","soundSwipe",
            "showRows","minimize","shortSwipe","shortDismiss","shortLike"};
    private static final int[] LABELS = {R.string.pad_double_seek,R.string.pad_swipe_seek,R.string.pad_boost,
            R.string.pad_light_swipe,R.string.pad_sound_swipe,R.string.pad_rows_swipe,R.string.pad_mini_swipe,
            R.string.pad_short_swipe,R.string.pad_short_dismiss,R.string.pad_short_like};
    private static final int[] STEPS = {5,10,15,20,30,60};
    private static final int[] LEVELS = {50,75,100,125,150,200};

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("tablet_ui",0);
    }
    static boolean enabled(Context context,String key) { return prefs(context).getBoolean(key,!"shortDismiss".equals(key)); }
    static int seconds(Context context) { return prefs(context).getInt("seekSeconds",10); }
    static float sensitivity(Context context) { return prefs(context).getInt("gestureSensitivity",100)/100f; }

    public static void settings(Context context,List<OptionCategory> rows) {
        List<OptionItem> controls = new ArrayList<>();
        for (int i=0;i<KEYS.length;i++) {
            String key = KEYS[i];
            controls.add(UiOptionItem.from(context.getString(LABELS[i]),item ->
                    prefs(context).edit().putBoolean(key,item.isSelected()).apply(),enabled(context,key)));
        }
        rows.add(OptionCategory.checkedList(context.getString(R.string.pad_gestures),controls));
        rows.add(choices(context,R.string.pad_seek_step,"seekSeconds",10,STEPS," s"));
        rows.add(choices(context,R.string.pad_sensitivity,"gestureSensitivity",100,LEVELS,"%"));
    }

    private static OptionCategory choices(Context context,int title,String key,int fallback,int[] values,String unit) {
        List<OptionItem> items = new ArrayList<>();
        for (int value : values) items.add(UiOptionItem.from(value+unit,
                item -> prefs(context).edit().putInt(key,value).apply(),prefs(context).getInt(key,fallback) == value));
        return OptionCategory.radioList(context.getString(title),items);
    }

    public static void reset(Context context) {
        SharedPreferences.Editor edit = prefs(context).edit().remove("seekSeconds").remove("gestureSensitivity");
        for (String key : KEYS) edit.remove(key);
        edit.apply();
    }

    public static org.json.JSONObject export(Context context) throws org.json.JSONException {
        org.json.JSONObject data = new org.json.JSONObject();
        for (String key : KEYS) data.put(key,enabled(context,key));
        return data.put("seekSeconds",seconds(context)).put("gestureSensitivity",prefs(context).getInt("gestureSensitivity",100));
    }

    public static void restore(SharedPreferences.Editor edit,org.json.JSONObject data) {
        if (data == null) return;
        for (String key : KEYS) if (data.opt(key) instanceof Boolean) edit.putBoolean(key,data.optBoolean(key));
        for (int step : STEPS) if (step == data.optInt("seekSeconds")) edit.putInt("seekSeconds",step);
        for (int level : LEVELS) if (level == data.optInt("gestureSensitivity")) edit.putInt("gestureSensitivity",level);
    }
}
