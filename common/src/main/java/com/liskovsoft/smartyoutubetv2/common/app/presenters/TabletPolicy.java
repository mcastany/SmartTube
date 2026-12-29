package com.liskovsoft.smartyoutubetv2.common.app.presenters;

/** Decisions shared by tablet playback history and offline storage. */
public final class TabletPolicy {
    private TabletPolicy() {}

    public static boolean enabled(android.content.Context context) {
        return "app.smarttube.fdroid".equals(context.getPackageName())
                && (context.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_TYPE_MASK)
                != android.content.res.Configuration.UI_MODE_TYPE_TELEVISION
                && context.getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_TOUCHSCREEN);
    }

    public static boolean connectionFailure(Throwable error) {
        for (int i=0; error != null && i<12; i++,error=error.getCause()) {
            if (error instanceof java.net.UnknownHostException || error instanceof java.net.ConnectException
                    || error instanceof java.net.NoRouteToHostException || error instanceof java.net.SocketTimeoutException) return true;
        }
        return false;
    }

    /** Window sizes in dp. Keep landscape navigation and the floating player in sync. */
    public static int railWidth(int width, int height) {
        if (width <= height || height < 320 || width < 600) return 0;
        return height < 600 ? 60 : width >= 740 ? 84 : 0;
    }

    public static boolean phonePanel(int width, int height, boolean shorts) {
        return !shorts && width >= 320 && width < 600 && height >= 600 && height > width;
    }

    public static int cardColumns(int windowDp, float availableDp, boolean shorts, int preferred) {
        if (windowDp < 600) return shorts && availableDp >= 276 ? 2 : 1;
        return Math.max(1,preferred);
    }

    /** The tap overlay uses false for rewind and null for no seek. */
    public static Boolean seekDirection(float x, int width, long position, long duration) {
        if (width <= 0 || duration <= 0 || position < 0 || x < 0 || x > width) return null;
        if (x < width * .35f && position > 0) return Boolean.FALSE;
        if (x > width * .65f && position < duration) return Boolean.TRUE;
        return null;
    }

    static boolean isContinueWatching(String title, String localizedTitle) {
        if (title == null) return false;
        String name = title.trim();
        return name.equalsIgnoreCase(localizedTitle) || name.equalsIgnoreCase("Continue watching")
                || name.equalsIgnoreCase("Seguir viendo");
    }

    public static boolean showInContinueWatching(long positionMs,long durationMs) {
        return unfinished(positionMs,durationMs) && durationMs-positionMs >= 10_000;
    }

    public static boolean unfinished(long positionMs, long durationMs) {
        return durationMs > 0 && positionMs >= 10_000 && positionMs < durationMs * .95;
    }

    static long cleanupAt(long completedMs,int days,boolean kept) {
        long delay = days * 86400000L;
        if (kept || days <= 0 || completedMs <= 0 || completedMs > Long.MAX_VALUE-delay) return 0;
        return completedMs + delay;
    }

    static boolean dueSoon(long deadline,long now) {
        return deadline > 0 && deadline - now <= 2L * 86400000L;
    }

    static boolean expired(long completedMs, int retentionDays, long nowMs) {
        long deadline = cleanupAt(completedMs,retentionDays,false);
        return deadline > 0 && deadline <= nowMs;
    }

    // Approximate combined stream bitrates. The transfer enforces the limit using actual lengths.
    static java.util.List<String> downloadOrder(String saved,java.util.Map<String,?> pending) {
        java.util.Set<String> result = new java.util.LinkedHashSet<>();
        for (String id : saved.split(",")) {
            Object value = pending.get(id);
            if (id.matches("[A-Za-z0-9_-]+") && value instanceof String && ((String)value).startsWith("Q"))
                result.add(id);
        }
        return new java.util.ArrayList<>(result);
    }

    static long queueSeconds(long currentSeconds,long queuedBytes,long bytesPerSecond) {
        if (currentSeconds <= 0 || queuedBytes <= 0 || bytesPerSecond <= 0) return 0;
        return currentSeconds + (long)Math.ceil((double)queuedBytes / bytesPerSecond);
    }

    // Non-positive presets are audio tracks, positive presets cap video height.
    static final int AUDIO_SMALL = -1;
    static final int AUDIO_BEST = 0;

    static boolean audioOnly(int preset) {
        return preset == AUDIO_SMALL || preset == AUDIO_BEST;
    }

    static boolean preferAudio(int preset, String candidateLanguage, String currentLanguage,
                               String preferred, int candidateRate, int currentRate) {
        boolean matches = preferred != null && !preferred.isEmpty() && preferred.equalsIgnoreCase(candidateLanguage);
        boolean selected = preferred != null && !preferred.isEmpty() && preferred.equalsIgnoreCase(currentLanguage);
        if (matches != selected) return matches;
        // Keep the original language when the preferred language isn't available.
        if (currentLanguage == null ? candidateLanguage != null : !currentLanguage.equalsIgnoreCase(candidateLanguage)) return false;
        if (!audioOnly(preset) || candidateRate <= 0) return false;
        return currentRate <= 0 || (preset == AUDIO_SMALL ? candidateRate < currentRate : candidateRate > currentRate);
    }

    static long estimateBytes(long seconds, int height) {
        if (seconds <= 0) return 0;
        int kbps = height == AUDIO_SMALL ? 48 : height == AUDIO_BEST ? 128 : height <= 360 ? 650 : height <= 480 ? 1100 : height <= 720 ? 2500 : 5000;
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
