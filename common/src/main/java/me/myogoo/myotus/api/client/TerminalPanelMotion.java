package me.myogoo.myotus.api.client;

/** Visual corrections only. The cursor, slot coordinates and saved drop target stay authoritative. */
final class TerminalPanelMotion {
    private static final long FOLLOW_NANOS = 40_000_000L;
    private static final long SNAP_SETTLE_NANOS = 120_000_000L;
    private static final long PREVIEW_NANOS = 80_000_000L;
    private static final int MAX_LAG = 5;

    private double offsetX, offsetY;
    private long movedAt;
    private boolean settling;
    private long releasedAt;
    private boolean hasPreview, fading;
    private int previewX, previewY;
    private int previousX, previousY;
    private long switchedAt;

    void reset() {
        offsetX = offsetY = 0;
        settling = false;
        hasPreview = fading = false;
    }

    void releaseSnap(long now) {
        releasedAt = now;
        settling = true;
    }

    boolean isSettling() { return settling; }

    float remainingLift(long now) {
        if (!settling) return 0;
        double progress = (now - releasedAt) / (double) SNAP_SETTLE_NANOS;
        if (progress >= 1) {
            settling = false;
            return 0;
        }
        return (float) (1 - ease(progress));
    }

    // Rebase at input time, not on each render/update hook. Fast drags never build a long trailing path.
    void dragBy(int dx, int dy, long now) {
        if (dx == 0 && dy == 0) return;
        double remaining = remaining(now);
        offsetX = limit(offsetX * remaining - dx);
        offsetY = limit(offsetY * remaining - dy);
        movedAt = now;
    }

    private static double limit(double delta) {
        return Math.max(-MAX_LAG, Math.min(MAX_LAG, delta));
    }

    private double remaining(long now) {
        double t = 1 - Math.max(0, Math.min(1, (now - movedAt) / (double) FOLLOW_NANOS));
        return t * t * t;
    }

    float offsetX(long now) { return (float) (offsetX * remaining(now)); }
    float offsetY(long now) { return (float) (offsetY * remaining(now)); }

    static double ease(double t) {
        return t * t * (3 - 2 * t);
    }

    void clearPreview() {
        hasPreview = fading = false;
    }

    // Cross-fade distant edges instead of showing a false landing place inside the terminal.
    float preview(int x, int y, long now) {
        if (hasPreview && (Math.abs(x - previewX) > 18 || Math.abs(y - previewY) > 18)) {
            previousX = previewX;
            previousY = previewY;
            switchedAt = now;
            fading = true;
        }
        previewX = x;
        previewY = y;
        hasPreview = true;
        if (!fading) return 1;
        double progress = (now - switchedAt) / (double) PREVIEW_NANOS;
        if (progress >= 1) {
            fading = false;
            return 1;
        }
        return (float) ease(progress);
    }

    static int previewColor(int alpha, float opacity) {
        return (Math.round(alpha * opacity) << 24) | 0x63c5ff;
    }

    int previousX() { return previousX; }
    int previousY() { return previousY; }
}
