package com.ion.batterymonitor.monitoring;

/** Level-based exposure indicators. No chemistry-specific lifetime model or hardware cycle counts. */
public final class ChargeWear {
    private double gained,above80;
    private int charges,highFinishes;
    public static ChargeWear forSession(SessionEntry entry){
        ChargeWear wear=new ChargeWear();
        PlugTimes plug=entry.summary.plug;
        if(plug!=null)wear.addGain(plug.gain,plug.highGain,entry.endLevel);
        else if("Charging".equals(entry.summary.mode))
            wear.add(entry.startLevel,entry.endLevel,entry.summary.levelMs);
        return wear;
    }
    void add(double start,double end,long observedMs){
        if(observedMs<=0 || !(start>=0 && end<=100 && end>start))return;
        addGain(end-start,Math.max(0,end-Math.max(start,80)),end);
    }
    void addGain(double gain,double high,double end){
        if(!(gain>0 && high>=0 && high<=gain+1e-8))return;
        gained+=gain;
        above80+=high;
        charges++;
        if(end>80)highFinishes++;
    }
    /** Only report a duration when the 80% crossing or the high starting level was observed. */
    public static double timeFrom80(SessionEntry e){
        if(!"Charging".equals(e.summary.mode))return Double.NaN;
        PlugTimes plug=e.summary.plug;
        if(plug!=null)return plug.gain>0 && plug.highMs>=0 ? plug.highMs : Double.NaN;
        // Older status-based sessions contain only one charging run.
        if(!(e.startLevel>=0 && e.endLevel>e.startLevel
                && e.endLevel<=100 && e.rateTime()>0))return Double.NaN;
        if(e.endLevel<80)return 0;
        long from=e.startLevel>=80?0:e.timing().observedAt(80);
        return from<0?Double.NaN:e.rateTime()-from;
    }
    public int count(){return charges;}
    public int highFinishes(){return highFinishes;}
    public double fullCharges(){return charges==0?Double.NaN:gained/100;}
    public double highShare(){return charges==0?Double.NaN:100*above80/gained;}
    public double highPoints(){return charges==0?Double.NaN:above80;}
}
