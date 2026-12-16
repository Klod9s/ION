package com.ion.batterymonitor.monitoring;

/** Current monitoring run only. Proportional estimates never enter history, capacity or app attribution. */
public final class DashboardUsage {
    public static final int TOTAL=0, ON=1, OFF=2, AWAKE=3, SLEEP=4;
    private final long[] duration=new long[5], covered=new long[5], levelTime=new long[5];
    private final double[] charge=new double[5], change=new double[5];
    public final int direction;

    public static final DashboardUsage EMPTY=new DashboardUsage("Idle");
    // Snapshot the cumulative counters only at a mode change. New rate windows
    // subtract that baseline, while the four recording totals keep accumulating.
    private static final class Baseline {
        final long[] duration,covered;
        final double[] charge;
        Baseline(DashboardUsage d){
            duration=d.duration.clone();covered=d.covered.clone();charge=d.charge.clone();
        }
    }
    private Baseline baseline;
    private boolean sawCharge,sawDischarge;
    private double sessionPoints;
    private long sessionLevelTime;
    private double chargeGained,chargeUsed;
    private long chargingCovered,dischargingCovered;
    public boolean mixed(){return sawCharge && sawDischarge;}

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
        chargeGained=other.chargeGained;chargeUsed=other.chargeUsed;
        chargingCovered=other.chargingCovered;dischargingCovered=other.dischargingCovered;
        sawCharge=other.sawCharge;sawDischarge=other.sawDischarge;
        for(int i=0;i<duration.length;i++){
            duration[i]=other.duration[i];covered[i]=other.covered[i];levelTime[i]=other.levelTime[i];
            charge[i]=other.charge[i];change[i]=other.change[i];
        }
    }

    void add(long dt,long on,long off,long uptime,double points,double mah){
        if(dt<=0)return;
        sawCharge|=direction>0;
        sawDischarge|=direction<0;
        if(direction!=0 && Double.isFinite(points)){
            sessionPoints+=direction*points;
            sessionLevelTime+=dt;
        }
        include(TOTAL,dt,dt,points,mah);
        if(Double.isFinite(mah)&&mah>=0){
            if(direction>0){chargeGained+=mah;chargingCovered+=dt;}
            else if(direction<0){chargeUsed+=mah;dischargingCovered+=dt;}
        }
        if(on<0||off<0||on+off!=dt)return;
        include(ON,on,dt,points,mah);
        include(OFF,off,dt,points,mah);
        if(uptime<0||uptime>dt+5)return;
        // Elapsed time includes suspend. Uptime excludes it. Bound suspend to screen-off time.
        long sleep=Math.min(off,Math.max(0,dt-uptime));
        include(AWAKE,off-sleep,dt,points,mah);
        include(SLEEP,sleep,dt,points,mah);
    }
    void addUnknown(long dt){if(dt>0)duration[TOTAL]+=dt;}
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
            charge[i]+=mah*ms/dt;
        }
    }
    public long duration(int i){return duration[i];}
    public double observedMah(int i){return covered[i]>0?charge[i]:Double.NaN;}
    public double counterCoverage(int i){return duration[i]>0?100.0*covered[i]/duration[i]:Double.NaN;}
    public double gainedMah(){return chargingCovered>0?chargeGained:Double.NaN;}
    public double usedMah(){return dischargingCovered>0?chargeUsed:Double.NaN;}
    public double mah(int i){return covered[i]>0&&covered[i]==duration[i]?charge[i]:Double.NaN;}
    public double points(int i){return levelTime[i]>0&&levelTime[i]==duration[i]&&change[i]>=0?change[i]:Double.NaN;}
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
        long ms=sessionDuration(TOTAL);
        return ms>=60000 && sessionLevelTime==ms && sessionPoints>=0 ? sessionPoints*3600000/ms : Double.NaN;
    }
    public double overallRate(double capacityMah){
        double estimated=rate(TOTAL,capacityMah);
        return Double.isFinite(estimated)?estimated:rate();
    }
    public double chargingSpeed(double capacityMah){
        return direction>0?overallRate(capacityMah):Double.NaN;
    }
    public double rate(int state,double capacityMah){
        if(direction==0 || !(capacityMah>=500 && capacityMah<=30000))return Double.NaN;
        long measured=covered[state]-(baseline==null?0:baseline.covered[state]);
        if(measured<60000 || measured*2<sessionDuration(state))return Double.NaN;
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
        if(!(capacityMah>=500 && capacityMah<=30000))return Double.NaN;
        return observedMah(state)*100/capacityMah;
    }
    public double sleepShare(){
        return duration[OFF]>0&&duration[SLEEP]+duration[AWAKE]==duration[OFF]
                ?100.0*duration[SLEEP]/duration[OFF]:Double.NaN;
    }
}
