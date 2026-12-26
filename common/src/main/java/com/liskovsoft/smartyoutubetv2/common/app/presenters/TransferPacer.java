package com.liskovsoft.smartyoutubetv2.common.app.presenters;

/** Share a monotonic download budget across concurrent video and audio streams. */
final class TransferPacer {
    private long next;
    private int rate;

    synchronized long reserve(long now, int bytes, int kibPerSecond) {
        if (rate != kibPerSecond) {
            rate = kibPerSecond;
            next = now;
        }
        if (rate <= 0) return 0;
        next = Math.max(next, now) + bytes * 1_000_000_000L / (1024L * rate);
        return next - now;
    }
}
