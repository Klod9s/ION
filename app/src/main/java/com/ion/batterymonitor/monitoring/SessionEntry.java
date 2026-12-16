package com.ion.batterymonitor.monitoring;

/** Immutable presentation record; raw session identity and full analysis share one query. */
public final class SessionEntry {
    public final SessionSummary summary;
    public final String levels;
    public final double offAwakeMs,offSleepMs;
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
        this(summary,levels,startLevel,endLevel,counterChange,onMs,offMs,sleepMs,awakeMs,onCovered,
                offCovered,onMah,offMah,peakW,maxTemp,capacity,curveData,timingData,Double.NaN,Double.NaN);
    }
    SessionEntry(SessionSummary summary,String levels,double startLevel,double endLevel,double counterChange,
                 double onMs,double offMs,double sleepMs,double awakeMs,double onCovered,double offCovered,
                 double onMah,double offMah,double peakW,double maxTemp,double capacity,String curveData,String timingData,
                 double offAwake,double offSleep){
        this.timingData=timingData;
        this.summary=summary;this.levels=levels;this.curveData=curveData;
        this.startLevel=startLevel;this.endLevel=endLevel;this.counterChange=counterChange;
        this.onMs=onMs;this.offMs=offMs;this.sleepMs=sleepMs;this.awakeMs=awakeMs;
        this.onCovered=onCovered;this.offCovered=offCovered;this.onMah=onMah;this.offMah=offMah;
        this.peakW=peakW;this.maxTemp=maxTemp;this.capacity=capacity;

        ScreenOffTime split=new ScreenOffTime(summary.duration,summary.levelMs,onMs,offMs,
                awakeMs,sleepMs,offAwake,offSleep);
        offAwakeMs=split.awake;
        offSleepMs=split.sleep;
    }

    public double offSleepPercent(){
        return ScreenOffTime.percent(offMs,offAwakeMs,offSleepMs);
    }

    /** Recorded subtotal only. Never extrapolate a short reading across gaps. */
    public double drainMah(boolean screenOn) {
        double time=screenOn?onMs:offMs;
        double covered=screenOn?onCovered:offCovered;
        double charge=screenOn?onMah:offMah;
        if(!"Discharging".equals(summary.mode) || !(covered>0 && covered<=time
                && time<=summary.duration && charge>=0 && Double.isFinite(charge)))
            return Double.NaN;
        return charge;
    }

    public long projectedMinutes() {
        return "Recording".equals(summary.state)
                ? SessionProjection.minutes(summary.mode,startLevel,endLevel,summary.duration) : -1;
    }

    public boolean directional() {
        return SessionMode.direction(summary.mode) != 0;
    }
}
