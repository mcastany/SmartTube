package com.liskovsoft.smartyoutubetv2.common.app.presenters;

/** Decisions shared by tablet playback history and offline storage. */
final class TabletPolicy {
    private TabletPolicy() {}

    static boolean isContinueWatching(String title, String localizedTitle) {
        if (title == null) return false;
        String name = title.trim();
        return name.equalsIgnoreCase(localizedTitle) || name.equalsIgnoreCase("Continue watching")
                || name.equalsIgnoreCase("Seguir viendo");
    }

    static boolean unfinished(long positionMs, long durationMs) {
        return durationMs > 0 && positionMs >= 10_000 && positionMs < durationMs * .95;
    }

    static boolean expired(long completedMs, int retentionDays, long nowMs) {
        return retentionDays > 0 && completedMs > 0 && completedMs <= nowMs - retentionDays * 86400000L;
    }

    // Approximate combined stream bitrates. The transfer enforces the limit using actual lengths.
    static long estimateBytes(long seconds, int height) {
        if (seconds <= 0) return 0;
        int kbps = height <= 360 ? 650 : height <= 480 ? 1100 : height <= 720 ? 2500 : 5000;
        return seconds * kbps * 125L;
    }

    static long remainingBytes(long limit, long used, long temporary) {
        return limit <= 0 ? Long.MAX_VALUE : Math.max(0, limit - Math.max(0, used - temporary));
    }

    static long untilWindow(java.util.Calendar now, int start, int end) {
        if (start == end) return 0;
        int hour = now.get(java.util.Calendar.HOUR_OF_DAY);
        if (start < end ? hour >= start && hour < end : hour >= start || hour < end) return 0;
        java.util.Calendar next = (java.util.Calendar)now.clone();
        if (hour >= start) next.add(java.util.Calendar.DATE,1);
        next.set(java.util.Calendar.HOUR_OF_DAY,start);
        next.set(java.util.Calendar.MINUTE,0);
        next.set(java.util.Calendar.SECOND,0);
        next.set(java.util.Calendar.MILLISECOND,0);
        return Math.max(0,next.getTimeInMillis()-now.getTimeInMillis());
    }

    static boolean fitsQuality(int height, int maximum) {
        return height > 0 && height <= maximum;
    }
}
