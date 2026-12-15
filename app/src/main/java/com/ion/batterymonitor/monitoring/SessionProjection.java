package com.ion.batterymonitor.monitoring;

/** A rough extrapolation from the current uninterrupted battery state only. */
final class SessionProjection {
    private SessionProjection() {}

    static long minutes(String mode, double start, double level, long durationMs) {
        int direction = SessionMode.direction(mode);
        double change = (level - start) * direction;
        if (durationMs < 600_000 || !Double.isFinite(change) || change < 3
                || start < 0 || start > 100 || level < 0 || level > 100) return -1;
        double remaining = direction > 0 ? 100 - level : level;
        double minutes = durationMs / 60_000.0 * remaining / change;
        if (minutes <= 0 || minutes > 7 * 24 * 60) return -1;
        return Math.max(1, Math.round(minutes));
    }
}
