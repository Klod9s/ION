package com.ion.batterymonitor.monitoring;

import com.ion.batterymonitor.telemetry.BatterySnapshot;
import com.ion.batterymonitor.telemetry.CurrentCalibration;
import java.util.Arrays;

/** Pure accounting. Only a single observed screen boundary can split an interval. */
final class BatteryAnalysis {
    static final long MAX_COUNTER_GAP = 15 * 60 * 1000L;
    long onMs, offMs, onCounterMs, offCounterMs, sleepMs, awakeMs;
    double onMah, offMah, peakWatts = Double.NaN, maxTemp = Double.NaN;
    final DashboardUsage dashboard;
    boolean counterReliable = true, endpointReliable = true;
    private long lastUptime;
    // A small reverse step must be paid back before any new directional charge.
    private long reboundUah;
    private boolean possibleSuspend(long dt,long du){
        return du<0 || du>dt+5 || dt-du>5;
    }
    private boolean lastInteractive;
    BatteryAnalysis(BatterySnapshot first, long uptime, boolean interactive) {
        dashboard=new DashboardUsage(first.status);
        lastUptime = uptime; lastInteractive = interactive;
        counterReliable = endpointReliable = validCounter(first.chargeUah);
        observePeak(first);
    }
    static boolean validCounter(long q) {
        return q != CurrentCalibration.MISSING && q > 0 && q <= 100_000_000L;
    }
    private void observePeak(BatterySnapshot s) {
        int flow = SessionMode.direction(s.status);
        boolean direction = flow != 0 && flow * s.milliamps >= 0;
        if (CalibrationAccounting.trusted(s.calibration) && direction && Double.isFinite(s.watts))
            peakWatts = Double.isFinite(peakWatts) ? Math.max(peakWatts, Math.abs(s.watts)) : Math.abs(s.watts);
        if (Double.isFinite(s.celsius))
            maxTemp = Double.isFinite(maxTemp) ? Math.max(maxTemp, s.celsius) : s.celsius;
    }
    /** A prompt screen-off read can close an awake whole-phone integration interval.
     * This does not qualify mixed screen-state charge for either screen bucket. */
    boolean canSampleInterval(BatterySnapshot a,BatterySnapshot b,long uptime,boolean interactive,long boundary){
        if(lastInteractive&&interactive&&boundary==-1)return !possibleSuspend(b.elapsedMs-a.elapsedMs,uptime-lastUptime);
        long dt=b.elapsedMs-a.elapsedMs,du=uptime-lastUptime;
        return lastInteractive&&!interactive&&dt>0&&du>=dt-5&&du<=dt+5
                &&boundary>=a.elapsedMs&&boundary<=b.elapsedMs&&b.elapsedMs-boundary<=500;
    }
    void add(BatterySnapshot a, BatterySnapshot b, long uptime, boolean interactive, boolean screenBoundary) {
        add(a, b, uptime, interactive, screenBoundary ? -2L : -1L);
    }
    void add(BatterySnapshot a, BatterySnapshot b, long uptime, boolean interactive, long boundaryMs) {
        long dt = b.elapsedMs - a.elapsedMs, du = uptime - lastUptime;
        if (dt > 0 && du >= 0 && du <= dt + 5) {
            long awake = Math.min(dt, du);
            awakeMs += awake; sleepMs += dt - awake;
        }
        long oldOn=onMs, oldOff=offMs;
        boolean sameScreen = boundaryMs == -1 && interactive == lastInteractive
                && (!interactive || !possibleSuspend(dt,du));
        // With no periodic screen-off polling, the next sample may be screen-on.
        // Split time at receipt of a single matching broadcast. Mixed counter deltas
        // remain unassigned unless the boundary coincides with the endpoint.
        boolean split = interactive != lastInteractive && boundaryMs >= a.elapsedMs
                && boundaryMs <= b.elapsedMs;
        if (dt > 0 && (sameScreen || split)) {
            long before = split ? boundaryMs - a.elapsedMs : dt;
            long on = lastInteractive ? before : dt - before;
            // A delayed transition cannot put suspended time in the screen-on bucket.
            if(on==0 || (du>=on-5 && du<=dt+5)){
                onMs += on;
                offMs += dt - on;
            } else split=false;
        }
        int flow = SessionMode.direction(b.status);
        long delta = validCounter(a.chargeUah) && validCounter(b.chargeUah)
                ? b.chargeUah - a.chargeUah : Long.MIN_VALUE;
        // 30 A maximum plus allowance for gauge quantization; reverse drift is not qualified.
        boolean valid = dt > 0 && dt <= MAX_COUNTER_GAP && delta != Long.MIN_VALUE
                && Math.abs((double)delta) <= 30000.0 * dt / 3600.0 + 5000
                && flow != 0 && (flow > 0 ? delta >= 0 : delta <= 0);
        if (!valid) counterReliable = false;
        // An uninterrupted screen-off discharge can have hours between level broadcasts.
        // Use gauge endpoints for that state only. Keep the tighter health and power guards.
        boolean idleEndpoints = sameScreen && !interactive && flow<0 && dt>MAX_COUNTER_GAP
                && dt<=12*3600000L && delta!=Long.MIN_VALUE && delta<=0
                && -delta<=30000.0*dt/3600+5000;
        // A wake broadcast can precede the read by a few milliseconds. Keep that
        // estimate separate from the stricter measured screen counters below.
        boolean wakeEndpoint=split && !lastInteractive && flow<0 && dt>MAX_COUNTER_GAP
                && dt<=12*3600000L && delta!=Long.MIN_VALUE && delta<=0
                && -delta<=30000.0*dt/3600+5000;
        // Minor gauge drift does not invalidate a net endpoint measurement.
        // Health qualification and screen allocation retain their original strict direction guards.
        boolean endpoint=dt>0&&dt<=MAX_COUNTER_GAP&&delta!=Long.MIN_VALUE
                && Math.abs((double)delta)<=30000.0*dt/3600.0+5000
                && flow*delta>=-5000;
        if(!endpoint&&!idleEndpoints&&!wakeEndpoint)endpointReliable=false;
        boolean usable=valid||idleEndpoints||wakeEndpoint;
        boolean recovering=reboundUah>0;
        double measured=Double.NaN;
        if (endpoint && flow!=0 && flow*delta<0) {
            reboundUah-=flow*delta;
        } else if (usable) {
            long amount=Math.abs(delta);
            long correction=Math.min(reboundUah,amount);
            reboundUah-=correction;
            if(!recovering || amount>correction)measured=(amount-correction)/1000.0;
        } else {
            // Lost continuity. Start fresh at the next pair of plausible endpoints.
            reboundUah=0;
        }
        dashboard.add(dt,onMs-oldOn,offMs-oldOff,du,b.percent-a.percent,measured);
        // A rebound may span apps or screen states. Its recovery is never exclusive.
        if(recovering){valid=false;idleEndpoints=false;wakeEndpoint=false;}
        if (idleEndpoints || (valid && sameScreen) || ((valid || wakeEndpoint) && split && boundaryMs == b.elapsedMs)
                || (valid && split && boundaryMs == a.elapsedMs)) {
            double mah = Math.abs(delta) / 1000.0;
            if (split && boundaryMs == a.elapsedMs ? interactive : lastInteractive) { onMah += mah; onCounterMs += dt; }
            else { offMah += mah; offCounterMs += dt; }
        }
        if (!CalibrationAccounting.sameScaleAndSign(a.calibration,b.calibration)) peakWatts=Double.NaN;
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
