package com.ion.batterymonitor.monitoring;

/** No scheduled screen-off work. Delays are measured after the last read. */
public final class SamplingPolicy {
    private SamplingPolicy() {}
    public static long delay(boolean visible, boolean recording, boolean interactive, boolean charging) {
        if (!interactive || (!visible && !recording)) return -1;
        if (visible) return 1000;
        return charging ? 5000 : 30000;
    }
    public static boolean canIntegrate(long dt, long plannedDelay, boolean sameCalibration) {
        return sameCalibration && plannedDelay > 0 && dt > 0 && dt <= plannedDelay + 3000;
    }
}
