package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Context;
import android.os.Looper;
import com.google.android.exoplayer2.Player;
import java.lang.reflect.Proxy;
import java.util.Calendar;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class ViewingLimitsTest {
    private static Player fake(AtomicBoolean ready) {
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(),new Class<?>[]{Player.class},
                (player,method,args) -> {
                    switch (method.getName()) {
                        case "hashCode": return System.identityHashCode(player);
                        case "equals": return player==args[0];
                        case "getPlayWhenReady": return ready.get();
                        case "setPlayWhenReady": ready.set((Boolean)args[0]); return null;
                        default: throw new AssertionError(method.getName());
                    }
                });
    }

    @Test public void overnightWindowAndDaytimeEdges() {
        assertTrue(ViewingLimits.quiet(1260,1260,420));
        assertTrue(ViewingLimits.quiet(0,1260,420));
        assertFalse(ViewingLimits.quiet(420,1260,420));
        assertFalse(ViewingLimits.quiet(600,600,600));
        assertFalse(ViewingLimits.quiet(599,600,660));
        assertTrue(ViewingLimits.quiet(600,600,660));
        assertFalse(ViewingLimits.quiet(660,600,660));
    }

    @Test public void midnightOnlyCountsNewDay() {
        Calendar local = Calendar.getInstance();
        local.clear();
        local.set(2026,Calendar.JANUARY,1,0,0,3);
        assertEquals(3000,ViewingLimits.elapsedToday(local,5000));
        assertEquals(2000,ViewingLimits.elapsedToday(local,2000));
        int today = ViewingLimits.day(local);
        local.add(Calendar.SECOND,-5);
        assertNotEquals(today,ViewingLimits.day(local));
    }

    @Test public void dailyLimitPausesBothPlayersWithoutDoubleCounting() {
        Context context = RuntimeEnvironment.getApplication();
        ViewingLimits limits = new ViewingLimits(context);
        limits.configure(1,0,0);
        AtomicBoolean a = new AtomicBoolean(true), b = new AtomicBoolean(true);
        Player online = fake(a), offline = fake(b);
        assertTrue(limits.update(online,true));
        assertTrue(limits.update(offline,true));
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(20,TimeUnit.SECONDS);
        assertEquals(40000,limits.remaining(),50);
        limits.update(online,false);
        limits.update(offline,false);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(30,TimeUnit.SECONDS);
        assertEquals(40000,limits.remaining(),50);
        limits.update(online,true);
        limits.update(offline,true);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(41,TimeUnit.SECONDS);
        assertFalse(a.get());
        assertFalse(b.get());
        assertEquals(0,new ViewingLimits(context).remaining());
        a.set(true);
        assertFalse(limits.update(online,true));
        assertFalse(a.get());
        limits.configure(0,0,0);
        assertTrue(limits.update(online,true));
        assertFalse(context.getSharedPreferences("tablet_viewing_limits",0).contains("used"));
    }
}
