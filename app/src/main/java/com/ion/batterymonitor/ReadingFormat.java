package com.ion.batterymonitor;

import java.util.Locale;

/** Display only. Preserve polarity without forcing a sign on positive readings. */
public final class ReadingFormat {
    private ReadingFormat() {}

    public static String power(double watts) { return number(watts, "%.2f W"); }
    static String voltage(double volts) { return number(volts, "%.3f V"); }
    static String current(double ma) { return number(ma, "%.1f mA"); }
    public static String counterChange(double mah) { return number(mah, "%.1f mAh"); }
    public static String levelRate(double rate) { return number(rate, "%.2f%%/h"); }

    private static String number(double value, String pattern) {
        return Double.isFinite(value) ? String.format(Locale.getDefault(), pattern, value == 0 ? 0 : value) : "—";
    }

    static String time(double ms) {
        if (!Double.isFinite(ms) || ms < 0) return "—";
        if (ms == 0) return "0 min";
        if (ms < 60000) return Math.max(1, (long)ms / 1000) + " s";
        long minutes = (long)ms / 60000;
        if (minutes < 60) return minutes + " min";
        return minutes / 60 + "h" + (minutes % 60 == 0 ? "" : " " + minutes % 60 + "m");
    }
}
