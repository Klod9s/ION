package com.ion.batterymonitor.monitoring;

/** Current monitoring run only. Proportional estimates never enter history, capacity or app attribution. */
public final class DashboardUsage {
    public static final int TOTAL=0, ON=1, OFF=2, AWAKE=3, SLEEP=4;
    private final long[] duration=new long[5], covered=new long[5], levelTime=new long[5];
    private final double[] charge=new double[5], change=new double[5];
    public final int direction;

    public static final DashboardUsage EMPTY=new DashboardUsage("Idle");
    private boolean mixed;
    private double chargeGained,chargeUsed;
    private long chargingCovered,dischargingCovered;
    public boolean mixed(){return mixed;}

    DashboardUsage(String status){direction=SessionMode.direction(status);}
    DashboardUsage(DashboardUsage other){
        direction=other.direction;
        carryFrom(other);
    }

    // Only dashboard totals cross session boundaries. The next interval uses its own direction.
    void carryFrom(DashboardUsage other){
        chargeGained=other.chargeGained;chargeUsed=other.chargeUsed;
        chargingCovered=other.chargingCovered;dischargingCovered=other.dischargingCovered;
        mixed=other.mixed || (other.duration[TOTAL]>0 && other.direction!=direction);
        for(int i=0;i<duration.length;i++){
            duration[i]=other.duration[i];covered[i]=other.covered[i];levelTime[i]=other.levelTime[i];
            charge[i]=other.charge[i];change[i]=other.change[i];
        }
    }

    void add(long dt,long on,long off,long uptime,double points,double mah){
        if(dt<=0)return;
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
    public double rate(){return !mixed&&duration[TOTAL]>=60000?points(TOTAL)*3600000/duration[TOTAL]:Double.NaN;}
    public double screenOnRate(){
        return !mixed && duration[ON]>=60000 ? points(ON)*3600000/duration[ON] : Double.NaN;
    }
    public double screenOnCurrentMa(){
        // Only divide by time with counter readings. Keep the live graph's polarity.
        if(mixed || covered[ON]<60000 || covered[ON]*2<duration[ON])return Double.NaN;
        return direction*charge[ON]*3600000/covered[ON];
    }
    public double sleepShare(){
        return duration[OFF]>0&&duration[SLEEP]+duration[AWAKE]==duration[OFF]
                ?100.0*duration[SLEEP]/duration[OFF]:Double.NaN;
    }
}
