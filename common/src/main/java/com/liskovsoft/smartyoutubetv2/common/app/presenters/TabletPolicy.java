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

    static boolean fitsQuality(int height, int maximum) {
        return height > 0 && height <= maximum;
    }
}
