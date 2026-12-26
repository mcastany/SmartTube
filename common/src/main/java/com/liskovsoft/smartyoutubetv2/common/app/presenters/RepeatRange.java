package com.liskovsoft.smartyoutubetv2.common.app.presenters;

/** A repeat interval is bound to the exact playback item, even if the same ID is reopened. */
public final class RepeatRange {
    private Object owner;
    private long start, end;

    public boolean set(Object item, long from, long to, long duration) {
        if (item == null || from < 0 || from >= duration || to > duration || to - from < 500) return false;
        start = from;
        end = to;
        owner = item;
        return true;
    }

    public void clear() { owner = null; }
    public boolean active(Object item) { return item != null && item == owner; }
    public long start() { return start; }
    public long end() { return end; }
    public long delay(long position, float speed) {
        return Math.max(30, Math.min(500, Math.round((end-position)/Math.max(.1f,speed))));
    }
}
