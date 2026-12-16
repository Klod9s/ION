package com.ion.batterymonitor.monitoring;

/** Immutable presentation record; raw session identity and full analysis share one query. */
public final class SessionEntry {
    public final SessionSummary summary;
    public final String levels;
    private final String curveData,timingData;
    // A damaged optional series should not hide the rest of a saved session.
    // Archive imports still use the strict decoders directly.
    public ChargeTiming timing(){
        try{return ChargeTiming.decode(timingData,summary.levelMs);}
        catch(IllegalArgumentException invalid){return new ChargeTiming();}
    }
    public ChargeCurve chargeCurve(){
        try{return ChargeCurve.decode(curveData);}
        catch(IllegalArgumentException invalid){return new ChargeCurve();}
    }
    public final double startLevel,endLevel,counterChange,onMs,offMs,sleepMs,awakeMs,onCovered,offCovered,onMah,offMah,peakW,maxTemp,capacity;
    SessionEntry(SessionSummary summary,String levels,double startLevel,double endLevel,double counterChange,
                 double onMs,double offMs,double sleepMs,double awakeMs,double onCovered,double offCovered,
                 double onMah,double offMah,double peakW,double maxTemp,double capacity,String curveData){
        this(summary,levels,startLevel,endLevel,counterChange,onMs,offMs,sleepMs,awakeMs,onCovered,
                offCovered,onMah,offMah,peakW,maxTemp,capacity,curveData,null);
    }
    SessionEntry(SessionSummary summary,String levels,double startLevel,double endLevel,double counterChange,
                 double onMs,double offMs,double sleepMs,double awakeMs,double onCovered,double offCovered,
                 double onMah,double offMah,double peakW,double maxTemp,double capacity,String curveData,String timingData){
        this.timingData=timingData;
        this.summary=summary;this.levels=levels;this.curveData=curveData;
        this.startLevel=startLevel;this.endLevel=endLevel;this.counterChange=counterChange;
        this.onMs=onMs;this.offMs=offMs;this.sleepMs=sleepMs;this.awakeMs=awakeMs;
        this.onCovered=onCovered;this.offCovered=offCovered;this.onMah=onMah;this.offMah=offMah;
        this.peakW=peakW;this.maxTemp=maxTemp;this.capacity=capacity;
    }

    /** Use only counter intervals attributed to one screen state. */
    public double drainMahPerHour(boolean screenOn) {
        double time=screenOn?onMs:offMs;
        double covered=screenOn?onCovered:offCovered;
        double charge=screenOn?onMah:offMah;
        if(!"Discharging".equals(summary.mode) || !(covered>=60000 && covered<=time
                && time<=summary.duration && covered>=time*.5 && charge>=0 && Double.isFinite(charge)))
            return Double.NaN;
        return charge*3600000/covered;
    }

    public long projectedMinutes() {
        return "Recording".equals(summary.state)
                ? SessionProjection.minutes(summary.mode,startLevel,endLevel,summary.duration) : -1;
    }

    public boolean directional() {
        return SessionMode.direction(summary.mode) != 0;
    }
}
