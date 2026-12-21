package com.ion.batterymonitor.monitoring;

/** Level-based exposure indicators. No chemistry-specific lifetime model or hardware cycle counts. */
public final class ChargeWear {
    private double gained,above80;
    private int charges,highFinishes;
    public static ChargeWear forSession(SessionEntry entry){
        ChargeWear wear=new ChargeWear();
        if("Charging".equals(entry.summary.mode))
            wear.add(entry.startLevel,entry.endLevel,entry.summary.levelMs);
        return wear;
    }
    void add(double start,double end,long observedMs){
        if(observedMs<=0 || !(start>=0 && end<=100 && end>start))return;
        gained+=end-start;
        above80+=Math.max(0,end-Math.max(start,80));
        charges++;
        if(end>80)highFinishes++;
    }
    /** Only report a duration when the 80% crossing or the high starting level was observed. */
    public static double timeFrom80(SessionEntry e){
        if(!"Charging".equals(e.summary.mode) || !(e.startLevel>=0 && e.endLevel>e.startLevel
                && e.endLevel<=100 && e.summary.levelMs>0))return Double.NaN;
        if(e.endLevel<80)return 0;
        long from=e.startLevel>=80?0:e.timing().observedAt(80);
        return from<0?Double.NaN:e.summary.levelMs-from;
    }
    public int count(){return charges;}
    public int highFinishes(){return highFinishes;}
    public double fullCharges(){return charges==0?Double.NaN:gained/100;}
    public double highShare(){return charges==0?Double.NaN:100*above80/gained;}
    public double highPoints(){return charges==0?Double.NaN:above80;}
}
