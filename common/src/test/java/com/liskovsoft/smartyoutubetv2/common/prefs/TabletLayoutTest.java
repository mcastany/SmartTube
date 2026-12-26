package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class TabletLayoutTest {
    @Test public void roundTripAndResetKeepOtherPreferences() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        SharedPreferences ui = context.getSharedPreferences("tablet_ui",0);
        SharedPreferences floating = context.getSharedPreferences("floating",0);
        ui.edit().putFloat("sideFraction",.28f).putFloat("bottomFraction",.65f)
                .putBoolean("shortsMuted",true).putBoolean("shortsIntro",true).apply();
        floating.edit().putFloat("scale",.8f).putFloat("portraitScale",1.4f)
                .putBoolean("bottom",false).putBoolean("right",false).apply();
        JSONObject saved = new JSONObject(TabletLayout.export(context).toString());
        assertFalse(saved.has("shortsIntro"));
        TabletLayout.reset(context);
        assertTrue(ui.getBoolean("shortsIntro",false));
        assertFalse(ui.contains("shortsMuted"));
        assertFalse(floating.contains("scale"));
        TabletLayout.read(saved).apply(context);
        assertEquals(.28f,ui.getFloat("sideFraction",0),0);
        assertEquals(.65f,ui.getFloat("bottomFraction",0),0);
        assertTrue(ui.getBoolean("shortsMuted",false));
        assertEquals(.8f,floating.getFloat("landscapeScale",0),0);
        assertEquals(1.4f,floating.getFloat("portraitScale",0),0);
        assertFalse(floating.getBoolean("right",true));
        assertFalse(floating.getBoolean("bottom",true));
    }

    @Test public void invalidLayoutFailsBeforeWrites() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        TabletLayout.reset(context);
        for (String key : new String[]{"portraitScale","bottomFraction","right","shortsMuted"}) {
            JSONObject bad = TabletLayout.export(context).put(key,3);
            try {
                TabletLayout.read(bad).apply(context);
                fail(key);
            } catch (JSONException expected) {
                assertFalse(context.getSharedPreferences("floating",0).contains("right"));
            }
        }
    }
}
