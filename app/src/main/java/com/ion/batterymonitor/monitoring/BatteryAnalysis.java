package com.ion.batterymonitor.monitoring;

import com.ion.batterymonitor.telemetry.BatterySnapshot;
import com.ion.batterymonitor.telemetry.CurrentCalibration;
import java.util.Arrays;

/** Pure accounting. Screen transition intervals are unknown, not assigned to either state. */
final class BatteryAnalysis {
    static final long MAX_COUNTER_GAP = 15 * 60 * 1000L;
    long onMs, offMs, onCounterMs, offCounterMs, sleepMs, awakeMs;
    double onMah, offMah, peakWatts = Double.NaN, maxTemp = Double.NaN;
    boolean counterReliable = true;
    private boolean stablePowerCalibration = true;
    private long lastUptime;
    private boolean lastInteractive;
    BatteryAnalysis(BatterySnapshot first, long uptime, boolean interactive) {
        lastUptime = uptime; lastInteractive = interactive;
        counterReliable = validCounter(first.chargeUah);
        observePeak(first);
    }
    static boolean validCounter(long q) {
        return q != CurrentCalibration.MISSING && q > 0 && q <= 100_000_000L;
    }
    private void observePeak(BatterySnapshot s) {
        int flow = SessionMode.direction(s.status);
        boolean direction = flow != 0 && flow * s.milliamps >= 0;
        if (stablePowerCalibration && direction && Double.isFinite(s.watts))
            peakWatts = Double.isFinite(peakWatts) ? Math.max(peakWatts, Math.abs(s.watts)) : Math.abs(s.watts);
        if (Double.isFinite(s.celsius))
            maxTemp = Double.isFinite(maxTemp) ? Math.max(maxTemp, s.celsius) : s.celsius;
    }
    void add(BatterySnapshot a, BatterySnapshot b, long uptime, boolean interactive, boolean screenBoundary) {
        long dt = b.elapsedMs - a.elapsedMs, du = uptime - lastUptime;
        if (dt > 0 && du >= 0 && du <= dt + 5) {
            long awake = Math.min(dt, du);
            awakeMs += awake; sleepMs += dt - awake;
        }
        boolean sameScreen = !screenBoundary && interactive == lastInteractive;
        if (dt > 0 && sameScreen) {
            if (interactive) onMs += dt; else offMs += dt;
        }
        int flow = SessionMode.direction(b.status);
        long delta = validCounter(a.chargeUah) && validCounter(b.chargeUah)
                ? b.chargeUah - a.chargeUah : Long.MIN_VALUE;
        // 30 A maximum plus allowance for gauge quantization; reverse drift is not qualified.
        boolean valid = dt > 0 && dt <= MAX_COUNTER_GAP && delta != Long.MIN_VALUE
                && Math.abs((double)delta) <= 30000.0 * dt / 3600.0 + 5000
                && flow != 0 && (flow > 0 ? delta >= 0 : delta <= 0);
        if (!valid) counterReliable = false;
        if (valid && sameScreen) {
            double mah = Math.abs(delta) / 1000.0;
            if (interactive) { onMah += mah; onCounterMs += dt; }
            else { offMah += mah; offCounterMs += dt; }
        }
        if (!a.calibration.equals(b.calibration)) { stablePowerCalibration=false; peakWatts=Double.NaN; }
        lastUptime = uptime; lastInteractive = interactive; observePeak(b);
    }
    static double capacity(double start, double end, long startQ, long endQ, long duration, boolean reliable) {
        double span = end - start;
        if (!reliable || !Double.isFinite(span) || start < 0 || end > 100 || span < 20
                || duration < 600000 || !validCounter(startQ) || !validCounter(endQ) || endQ <= startQ)
            return Double.NaN;
        double value = (endQ-startQ)/1000.0*100/span;
        return value >= 500 && value <= 30000 ? value : Double.NaN;
    }
    static double median(double[] values) {
        if (values.length == 0) return Double.NaN;
        double[] copy=values.clone(); Arrays.sort(copy);
        int i=copy.length/2;
        return copy.length%2==0 ? (copy[i-1]+copy[i])/2 : copy[i];
    }
}
