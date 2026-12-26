package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONException;
import org.json.JSONObject;

/** Portable proportions only. Absolute screen coordinates and transient playback state stay local. */
public final class TabletLayout {
    private final float side, bottom, landscape, portrait;
    private final boolean atRight, atBottom, muted;

    private TabletLayout(float side, float bottom, float landscape, float portrait,
                         boolean atRight, boolean atBottom, boolean muted) {
        this.side = side;
        this.bottom = bottom;
        this.landscape = landscape;
        this.portrait = portrait;
        this.atRight = atRight;
        this.atBottom = atBottom;
        this.muted = muted;
    }

    public static JSONObject export(Context context) throws JSONException {
        SharedPreferences ui = context.getSharedPreferences("tablet_ui",0);
        SharedPreferences floating = context.getSharedPreferences("floating",0);
        float scale = floating.getFloat("scale",1f);
        return new JSONObject()
                .put("sideFraction",ui.getFloat("sideFraction",.34f))
                .put("bottomFraction",ui.getFloat("bottomFraction",.52f))
                .put("shortsMuted",ui.getBoolean("shortsMuted",false))
                .put("landscapeScale",floating.getFloat("landscapeScale",scale))
                .put("portraitScale",floating.getFloat("portraitScale",scale))
                .put("right",floating.getBoolean("right",true))
                .put("bottom",floating.getBoolean("bottom",true));
    }

    public static TabletLayout read(JSONObject data) throws JSONException {
        return new TabletLayout(number(data,"sideFraction",.28f,.65f),
                number(data,"bottomFraction",.28f,.65f),
                number(data,"landscapeScale",.5f,2f),
                number(data,"portraitScale",.5f,2f),
                flag(data,"right"),flag(data,"bottom"),flag(data,"shortsMuted"));
    }

    private static boolean flag(JSONObject data,String key) throws JSONException {
        if (!(data.get(key) instanceof Boolean)) throw new JSONException(key);
        return data.getBoolean(key);
    }

    private static float number(JSONObject data,String key,float min,float max) throws JSONException {
        if (!(data.get(key) instanceof Number)) throw new JSONException(key);
        float value = (float)data.getDouble(key);
        if (!(value >= min && value <= max)) throw new JSONException(key);
        return value;
    }

    public void apply(Context context) {
        context.getSharedPreferences("tablet_ui",0).edit().putFloat("sideFraction",side)
                .putFloat("bottomFraction",bottom).putBoolean("shortsMuted",muted).apply();
        context.getSharedPreferences("floating",0).edit().putFloat("landscapeScale",landscape)
                .putFloat("portraitScale",portrait).putBoolean("right",atRight).putBoolean("bottom",atBottom).apply();
    }

    public static void reset(Context context) {
        context.getSharedPreferences("tablet_ui",0).edit().remove("sideFraction")
                .remove("bottomFraction").remove("phoneFraction").remove("shortsMuted").apply();
        context.getSharedPreferences("floating",0).edit().remove("landscapeScale").remove("portraitScale")
                .remove("scale").remove("right").remove("bottom").apply();
    }
}
