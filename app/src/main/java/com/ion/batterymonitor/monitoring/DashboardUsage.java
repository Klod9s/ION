package com.ion.batterymonitor.monitoring;

/** One monitoring run. Proportional estimates are for display, never capacity or app attribution. */
public final class DashboardUsage {
    public static final int TOTAL=0, ON=1, OFF=2, AWAKE=3, SLEEP=4;
    private final long[] duration=new long[5], covered=new long[5], levelTime=new long[5];
    private final double[] charge=new double[5], change=new double[5];
    private final long[] idle=new long[5];
    public final int direction;

    public static final DashboardUsage EMPTY=new DashboardUsage("Idle");
    // Snapshot the cumulative counters only at a mode change. New rate windows
    // subtract that baseline, while the four recording totals keep accumulating.
    private static final class Baseline {
        final long[] duration,covered,idle;
        final double[] charge;
        Baseline(DashboardUsage d){
            duration=d.duration.clone();idle=d.idle.clone();covered=d.covered.clone();charge=d.charge.clone();
        }
    }
    private Baseline baseline;
    private boolean sawCharge,sawDischarge,usedSleepHistory;
    private double sessionPoints;
    private long sessionLevelTime;
    private final double[] gained=new double[5], used=new double[5];
    private final boolean[] hasGain=new boolean[5], hasUse=new boolean[5];
    public boolean mixed(){return sawCharge && sawDischarge;}
    public boolean usedSleepHistory(){return usedSleepHistory;}
    public static final class WakeReadings {
        public final int count,unchanged;
        public final long beforeMs,afterMs;
        public final double beforeMah,afterMah;
        private WakeReadings(WakeReadings prev,long off,long before,long on,long after){
            count=prev==null?1:prev.count+1;
            unchanged=(prev==null?0:prev.unchanged)+(before==0?1:0);
            boolean largest=prev==null || after/1000.0>prev.afterMah;
            beforeMs=largest?off:prev.beforeMs;
            beforeMah=largest?before/1000.0:prev.beforeMah;
            afterMs=largest?on:prev.afterMs;
            afterMah=largest?after/1000.0:prev.afterMah;
        }
    }
    private WakeReadings wakes;
    public WakeReadings wakeReadings(){return wakes;}
    void recordWake(long off,long before,long on,long after){
        wakes=new WakeReadings(wakes,off,before,on,after);
    }

    DashboardUsage(String status){direction=SessionMode.direction(status);}
    DashboardUsage(DashboardUsage other){
        direction=other.direction;
        copyTotals(other);
        baseline=other.baseline;
        sessionPoints=other.sessionPoints;
        sessionLevelTime=other.sessionLevelTime;
    }

    void carryFrom(DashboardUsage other){
        copyTotals(other);
        baseline=new Baseline(other);
        sessionPoints=0;
        sessionLevelTime=0;
    }
    private void copyTotals(DashboardUsage other){
        sawCharge=other.sawCharge;sawDischarge=other.sawDischarge;
        usedSleepHistory=other.usedSleepHistory;
        wakes=other.wakes;
        for(int i=0;i<duration.length;i++){
            idle[i]=other.idle[i];
            gained[i]=other.gained[i];used[i]=other.used[i];
            hasGain[i]=other.hasGain[i];hasUse[i]=other.hasUse[i];
            duration[i]=other.duration[i];covered[i]=other.covered[i];levelTime[i]=other.levelTime[i];
            charge[i]=other.charge[i];change[i]=other.change[i];
        }
    }

    void add(long dt,long on,long off,long uptime,double points,double mah){
        add(dt,on,off,uptime,points,mah,Double.NaN);
    }
    void add(long dt,long on,long off,long uptime,double points,double mah,double sleepMa){
        if(dt<=0)return;
        sawCharge|=direction>0;
        sawDischarge|=direction<0;
        if(direction!=0 && Double.isFinite(points)){
            sessionPoints+=direction*points;
            sessionLevelTime+=dt;
        }
        include(TOTAL,dt,dt,points,mah);
        if(on<0||off<0||on+off!=dt)return;
        double offMah=off==dt?mah:mah*off/dt;
        include(ON,on,dt,points,mah-offMah);
        include(OFF,off,dt,points,offMah);
        if(off==0||uptime<0||uptime>dt+5)return;
        // Elapsed time includes suspend. Uptime excludes it. Bound suspend to screen-off time.
        long sleep=Math.min(off,Math.max(0,dt-uptime));
        double sleeping=SleepDrain.sleepMah(offMah,off,sleep,direction<0?sleepMa:Double.NaN);
        if(sleep<off && sleeping<offMah*sleep/off)usedSleepHistory=true;
        include(AWAKE,off-sleep,dt,points,offMah-sleeping);
        include(SLEEP,sleep,dt,points,sleeping);
    }
    void addPluggedIdle(long dt,long on,long off,long uptime){
        if(dt<=0)return;
        long awakeBefore=duration[AWAKE],sleepBefore=duration[SLEEP];
        add(dt,on,off,uptime,Double.NaN,Double.NaN);
        idle[TOTAL]+=dt;
        if(on+off==dt){idle[ON]+=on;idle[OFF]+=off;}
        idle[AWAKE]+=duration[AWAKE]-awakeBefore;
        idle[SLEEP]+=duration[SLEEP]-sleepBefore;
    }
    private long active(int state){return duration[state]-idle[state];}
    private long activeSession(int state){
        return sessionDuration(state)-idle[state]+(baseline==null?0:baseline.idle[state]);
    }
    void addUnknown(long dt){if(dt>0)duration[TOTAL]+=dt;}
    // TOTAL already includes this interval. Only the suspended time is identifiable.
    void recordUnclassifiedSuspend(long ms){
        duration[OFF]+=ms;
        duration[SLEEP]+=ms;
    }
    private void include(int i,long ms,long dt,double points,double mah){
        if(ms==0)return;
        duration[i]+=ms;
        if(direction==0)return;
        if(Double.isFinite(points)){
            levelTime[i]+=ms;
            change[i]+=direction*points*ms/dt;
        }
        if(Double.isFinite(mah)){
            covered[i]+=ms;
            charge[i]+=mah;
            if(mah>=0){
                if(direction>0){gained[i]+=mah;hasGain[i]=true;}
                else{used[i]+=mah;hasUse[i]=true;}
            }
        }
    }
    public long duration(int i){return duration[i];}
    MonitorCharge snapshotCharge(){
        return new MonitorCharge(covered[TOTAL],covered[ON],covered[OFF],sessionLevelTime,
                charge[TOTAL],charge[ON],charge[OFF]);
    }
    public double observedMah(int i){return covered[i]>0?charge[i]:Double.NaN;}
    public double counterCoverage(int i){return active(i)>0?100.0*covered[i]/active(i):Double.NaN;}
    public double gainedMah(){return gainedMah(TOTAL);}
    public double usedMah(){return usedMah(TOTAL);}
    public double gainedMah(int i){return hasGain[i]?gained[i]:Double.NaN;}
    public double usedMah(int i){return hasUse[i]?used[i]:Double.NaN;}
    public double mah(int i){return covered[i]>0&&covered[i]==active(i)?charge[i]:Double.NaN;}
    public double points(int i){return levelTime[i]>0&&levelTime[i]==active(i)&&change[i]>=0?change[i]:Double.NaN;}
    public long sessionDuration(int state){
        return duration[state]-(baseline==null?0:baseline.duration[state]);
    }
    /** Refresh a missing capacity when this discharge can qualify for the history fallback. */
    public int capacityStage(){
        if(direction>=0 || sessionLevelTime<1800000 || sessionPoints<10)return 0;
        return sessionPoints>=20?2:1;
    }
    /** A level change is meaningful across the whole session, never for a single screen state. */
    public double rate(){
        long ms=activeSession(TOTAL);
        return ms>=60000 && sessionLevelTime==ms && sessionPoints>=0 ? sessionPoints*3600000/ms : Double.NaN;
    }
    public double overallRate(double capacityMah){
        double levelRate=rate();
        if(direction<0 && levelRate>0)return levelRate;
        double estimated=rate(TOTAL,capacityMah);
        return Double.isFinite(estimated)?estimated:levelRate;
    }
    /** Tolerate a brief counter interruption for display only. Never fill in missing mAh. */
    public double dischargeReference(){
        if(direction>=0 || mixed())return Double.NaN;
        return DischargeScale.monitorReference(duration[TOTAL],sessionLevelTime,sessionPoints,
                duration[ON],duration[OFF],covered[TOTAL],covered[ON],covered[OFF],
                charge[ON]+charge[OFF],charge[TOTAL]);
    }
    private double displayScale(double fallback){
        double reference=dischargeReference();
        return Double.isFinite(reference)?reference:fallback;
    }
    public double rate(int state,double capacityMah){
        if(state==TOTAL && Double.isFinite(dischargeReference()))return rate();
        capacityMah=displayScale(capacityMah);
        if(direction==0 || !(capacityMah>=500 && capacityMah<=30000))return Double.NaN;
        long measured=covered[state]-(baseline==null?0:baseline.covered[state]);
        if(measured<60000 || measured*2<activeSession(state))return Double.NaN;
        double amount=charge[state]-(baseline==null?0:baseline.charge[state]);
        return amount*3600000/measured*100/capacityMah;
    }
    /** Keep measured subtotals visible, without treating an unclassified interval as a known zero. */
    public boolean knownTime(int state){
        if(duration[TOTAL]==0 || state==TOTAL || duration[state]>0)return true;
        if(duration[ON]+duration[OFF]<duration[TOTAL])return false;
        return state==ON || state==OFF || duration[AWAKE]+duration[SLEEP]==duration[OFF];
    }
    public double displayPoints(int state,double capacityMah){
        if(mixed() || !knownTime(state))return Double.NaN;
        if(state==TOTAL && Double.isFinite(points(TOTAL)))return points(TOTAL);
        capacityMah=displayScale(capacityMah);
        if(!(capacityMah>=500 && capacityMah<=30000))return Double.NaN;
        return observedMah(state)*100/capacityMah;
    }
    public double sleepShare(){
        return duration[OFF]>0&&duration[SLEEP]+duration[AWAKE]==duration[OFF]
                ?100.0*duration[SLEEP]/duration[OFF]:Double.NaN;
    }
}
