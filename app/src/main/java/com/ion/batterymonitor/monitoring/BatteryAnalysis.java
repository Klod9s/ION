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
    final SleepDrain sleepDrain=new SleepDrain();
    boolean counterReliable = true, endpointReliable = true;
    final IdlePeriods idle;
    private final long baseElapsed;
    private long lastUptime;
    // A small reverse step must be paid back before any new directional charge.
    private long reboundUah;
    private long reverseAnchor;
    private long wakeOffMs,wakeDropUah,wakeElapsed;
    private boolean possibleSuspend(long dt,long du){
        return du<0 || du>dt+5 || dt-du>5;
    }
    private boolean lastInteractive;
    BatteryAnalysis(BatterySnapshot first, long uptime, boolean interactive) {
        this(first,uptime,interactive,first.status);
    }
    BatteryAnalysis(BatterySnapshot first,long uptime,boolean interactive,String mode){
        dashboard=new DashboardUsage(mode);
        baseElapsed=first.elapsedMs;
        idle="Discharging".equals(mode)?new IdlePeriods():null;
        lastUptime = uptime; lastInteractive = interactive;
        counterReliable = endpointReliable = validCounter(first.chargeUah);
        observePeak(first);
    }
    static boolean validCounter(long q) {
        return q != CurrentCalibration.MISSING && q > 0 && q <= 100_000_000L;
    }
    // 30 A maximum plus allowance for gauge quantization. Exclude reverse drift.
    static boolean validStep(long dt,long delta,int flow){
        return dt>0 && dt<=MAX_COUNTER_GAP && delta!=Long.MIN_VALUE
                && Math.abs((double)delta)<=30000.0*dt/3600.0+5000
                && flow!=0 && (flow>0?delta>=0:delta<=0);
    }
    private void observePeak(BatterySnapshot s) {
        int flow = SessionMode.direction(s.status);
        boolean direction = flow != 0 && flow==dashboard.direction && flow * s.milliamps >= 0;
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
        add(a,b,uptime,interactive,boundaryMs,true);
    }
    void add(BatterySnapshot a,BatterySnapshot b,long uptime,boolean interactive,long boundaryMs,boolean measure){
        long dt = b.elapsedMs - a.elapsedMs, du = uptime - lastUptime;
        // A transition can coincide with a periodic read. Keep the new screen state
        // and peak readings, but don't break counter continuity for an identical gauge.
        if(dt==0 && validCounter(a.chargeUah) && a.chargeUah==b.chargeUah
                && a.percent==b.percent && a.status.equals(b.status)){
            if(interactive!=lastInteractive || boundaryMs!=-1){
                sleepDrain.breakWindow();
                wakeOffMs=0;
            }
            advance(a,b,uptime,interactive);
            return;
        }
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
        if(!measure){
            // Keep screen clocks for the entire connection. Idle charge and counter drift
            // never enter the active measurements, including after a charging pause.
            reboundUah=0;
            reverseAnchor=0;
            endpointReliable=false;
            counterReliable=validCounter(b.chargeUah);
            dashboard.addPluggedIdle(dt,onMs-oldOn,offMs-oldOff,du);
            advance(a,b,uptime,interactive);
            return;
        }
        int flow = PlugSession.finalStep(a,b) ? 1 : SessionMode.direction(b.status);
        long delta = validCounter(a.chargeUah) && validCounter(b.chargeUah)
                ? b.chargeUah - a.chargeUah : Long.MIN_VALUE;
        // Never count the return from a gauge glitch as fresh charge or drain.
        // Discard both the excursion and the interval crossing the trusted value.
        if(reverseAnchor!=0){
            if(validCounter(b.chargeUah) && flow*(b.chargeUah-reverseAnchor)>=0)reverseAnchor=0;
            delta=Long.MIN_VALUE;
        }else if(delta!=Long.MIN_VALUE && flow*delta < -5000){
            reverseAnchor=a.chargeUah;
        }
        boolean valid = validStep(dt,delta,flow);
        if (!valid) counterReliable = false;
        // An uninterrupted screen-off discharge can have hours between level broadcasts.
        // Use gauge endpoints for that state only. Keep the tighter health and power guards.
        boolean longDischarge = flow<0 && dt>MAX_COUNTER_GAP
                && dt<=12*3600000L && delta!=Long.MIN_VALUE && delta<=0
                && -delta<=30000.0*dt/3600+5000;
        boolean idleEndpoints = longDischarge && sameScreen && !interactive;
        // A wake broadcast can precede the read by a few milliseconds. Keep that
        // estimate separate from the stricter measured screen counters below.
        boolean wakeEndpoint=longDischarge && split && !lastInteractive;
        // Minor gauge drift does not invalidate a net endpoint measurement.
        // Health qualification and screen allocation retain their original strict direction guards.
        boolean endpoint=dt>0&&dt<=MAX_COUNTER_GAP&&delta!=Long.MIN_VALUE
                && Math.abs((double)delta)<=30000.0*dt/3600.0+5000
                && flow*delta>=-5000;
        // Net average only. Never allocate a long charging gap to screen time,
        // sampled power or health. Require corroborating level and gauge gains.
        boolean chargeGap=dt>MAX_COUNTER_GAP && dt<=45*60000L && sameScreen && !interactive
                && a.plugged>0 && b.plugged>0 && PlugSession.charging(a) && PlugSession.charging(b)
                && b.percent<100 && b.percent>a.percent && a.percent>=0
                && delta>0 && delta<=30000.0*dt/3600
                && delta>=5000*(b.percent-a.percent) && delta<=300000*(b.percent-a.percent);
        if(!endpoint&&!idleEndpoints&&!wakeEndpoint&&!chargeGap)endpointReliable=false;
        // A missing display event does not invalidate the suspend clock. The awake
        // portion and the interval's charge cannot be assigned to either screen state.
        long suspended=onMs==oldOn && offMs==oldOff && du>=0 && dt-du>5 ? dt-du : 0;
        boolean gapEndpoints=longDischarge && suspended>=dt*.5
                && SessionMode.direction(a.status)<0 && b.percent<=a.percent;
        boolean usable=valid||idleEndpoints||wakeEndpoint||gapEndpoints;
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
        long off=offMs-oldOff;
        dashboard.add(dt,onMs-oldOn,off,du,b.percent-a.percent,measured,sleepDrain.currentMa());
        if(suspended>0){
            offMs+=suspended;
            dashboard.recordUnclassifiedSuspend(suspended);
        }
        // Use only known off time. Allow the same prompt wake tolerance as the
        // wake diagnostic, without moving charge into the strict screen totals.
        if(idle!=null){
            boolean promptWake=split && interactive && off>=60000 && dt-off<=500;
            boolean exclusive=off==dt && (sameScreen || split);
            if(dt>0 && (exclusive || promptWake) && flow<0 && !recovering && Double.isFinite(measured)
                    && a.plugged<=0 && b.plugged<=0 && du>=0 && du<=dt+5
                    && !(b.percent>a.percent)){
                idle.add(a.elapsedMs-baseElapsed,a.elapsedMs-baseElapsed+off,-delta);
            }else if(!lastInteractive || boundaryMs==-2 || dt<=0 || recovering || !valid
                    || (off>500 && !interactive))idle.close();
        }
        // Learn only from the raw counter across known screen-off time, never the split estimate.
        if(flow<0 && !recovering && off==dt && du>=0 && du<=dt && Double.isFinite(measured)){
            sleepDrain.append(off,dt-du,-delta);
            if(interactive)sleepDrain.breakWindow();
        }else sleepDrain.breakWindow();
        // Follow unchanged screen-on readings until the first step or 30 s.
        // A counter step here may include real screen use. Never move charge.
        if(wakeOffMs>0){
            long sinceWake=b.elapsedMs-wakeElapsed;
            if(!sameScreen || !interactive || !valid || recovering || flow>=0 || sinceWake>35000){
                wakeOffMs=0;
            }else if(delta<0 || sinceWake>=30000){
                dashboard.recordWake(wakeOffMs,wakeDropUah,sinceWake,-delta);
                wakeOffMs=0;
            }
        }
        if(flow<0 && !recovering && split && interactive && off>=60000
                && dt-off<=500 && Double.isFinite(measured)){
            wakeOffMs=off;
            wakeDropUah=-delta;
            wakeElapsed=b.elapsedMs;
        }
        // A rebound may span apps or screen states. Its recovery is never exclusive.
        if(recovering){valid=false;idleEndpoints=false;wakeEndpoint=false;}
        if (idleEndpoints || (valid && sameScreen) || ((valid || wakeEndpoint) && split && boundaryMs == b.elapsedMs)
                || (valid && split && boundaryMs == a.elapsedMs)) {
            double mah = Math.abs(delta) / 1000.0;
            if (split && boundaryMs == a.elapsedMs ? interactive : lastInteractive) { onMah += mah; onCounterMs += dt; }
            else { offMah += mah; offCounterMs += dt; }
        }
        advance(a,b,uptime,interactive);
    }
    private void advance(BatterySnapshot a,BatterySnapshot b,long uptime,boolean interactive){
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
