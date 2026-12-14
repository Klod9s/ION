package com.ion.batterymonitor.monitoring;

/** Immutable presentation record; raw session identity and full analysis share one query. */
public final class SessionEntry {
    public final SessionSummary summary;
    public final String levels, detail;
    public final double startLevel,endLevel,counterChange,onMs,offMs,sleepMs,awakeMs,onCovered,offCovered,onMah,offMah,peakW,maxTemp,capacity;
    SessionEntry(SessionSummary summary,String levels,String detail,double startLevel,double endLevel,double counterChange,
                 double onMs,double offMs,double sleepMs,double awakeMs,double onCovered,double offCovered,
                 double onMah,double offMah,double peakW,double maxTemp,double capacity){
        this.summary=summary;this.levels=levels;this.detail=detail;
        this.startLevel=startLevel;this.endLevel=endLevel;this.counterChange=counterChange;
        this.onMs=onMs;this.offMs=offMs;this.sleepMs=sleepMs;this.awakeMs=awakeMs;
        this.onCovered=onCovered;this.offCovered=offCovered;this.onMah=onMah;this.offMah=offMah;
        this.peakW=peakW;this.maxTemp=maxTemp;this.capacity=capacity;
    }
}
