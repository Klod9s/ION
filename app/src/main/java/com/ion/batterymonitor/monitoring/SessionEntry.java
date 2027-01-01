package com.ion.batterymonitor.monitoring;

/** Immutable presentation record; raw session identity and full analysis share one query. */
public final class SessionEntry {
    public final SessionSummary summary;
    public final String levels;
    public final long startChargeUah;
    public final double offAwakeMs,offSleepMs;
    private final String curveData,timingData;
    private final MonitorCharge monitor;
    // A damaged optional series should not hide the rest of a saved session.
    // Archive imports still use the strict decoders directly.
    public long rateTime(){return summary.plug==null?summary.levelMs:summary.plug.sampleMs;}
    public double levelRate(){
        if(summary.plug!=null)return summary.plug.rate();
        return summary.levelMs>0?(endLevel-startLevel)*3600000/summary.levelMs:Double.NaN;
    }
    public ChargeTiming timing(){
        try{return ChargeTiming.decode(timingData,rateTime());}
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
        this(summary,levels,startLevel,endLevel,counterChange,onMs,offMs,sleepMs,awakeMs,onCovered,
                offCovered,onMah,offMah,peakW,maxTemp,capacity,curveData,timingData,offAwake,offSleep,0,null);
    }
    SessionEntry(SessionSummary summary,String levels,double startLevel,double endLevel,double counterChange,
                 double onMs,double offMs,double sleepMs,double awakeMs,double onCovered,double offCovered,
                 double onMah,double offMah,double peakW,double maxTemp,double capacity,String curveData,String timingData,
                  double offAwake,double offSleep,long startChargeUah,MonitorCharge monitor){
        this.startChargeUah=startChargeUah;
        this.timingData=timingData;
        this.summary=summary;this.levels=levels;this.curveData=curveData;
        this.startLevel=startLevel;this.endLevel=endLevel;this.counterChange=counterChange;
        this.onMs=onMs;this.sleepMs=sleepMs;this.awakeMs=awakeMs;
        this.onCovered=onCovered;this.offCovered=offCovered;this.onMah=onMah;this.offMah=offMah;
        this.monitor=monitor!=null && directional() && monitor.valid(summary.levelMs,onMs,offMs)?monitor:null;
        this.peakW=peakW;this.maxTemp=maxTemp;this.capacity=capacity;

        ScreenOffTime split=new ScreenOffTime(summary.duration,summary.levelMs,onMs,offMs,
                awakeMs,sleepMs,offAwake,offSleep);
        this.offMs=offMs+split.recoveredMs;
        offAwakeMs=split.awake;
        offSleepMs=split.sleep;
    }

    public double offSleepPercent(){
        return ScreenOffTime.percent(offMs,offAwakeMs,offSleepMs);
    }

    /** Display subtotals only. Never extrapolate a short reading across gaps. */
    public double drainMah(boolean screenOn) {
        return "Discharging".equals(summary.mode)?screenMah(screenOn):Double.NaN;
    }

    public double screenCovered(boolean screenOn){
        if(monitor!=null)return screenOn?monitor.onCovered:monitor.offCovered;
        return screenOn?onCovered:offCovered;
    }

    public boolean hasSharedReadings(){
        return monitor!=null && (monitor.onCovered>onCovered || monitor.offCovered>offCovered);
    }

    public double screenMah(boolean screenOn){
        if(monitor==null)return exclusiveMah(screenOn);
        if(screenCovered(screenOn)>0)return screenOn?monitor.on:monitor.off;
        return (screenOn?onMs:offMs)==0 && onMs+offMs==summary.duration?0:Double.NaN;
    }

    /** Strict counters are retained for diagnostics and never include estimated splits. */
    public double exclusiveMah(boolean screenOn) {
        double time=screenOn?onMs:offMs;
        double covered=screenOn?onCovered:offCovered;
        double charge=screenOn?onMah:offMah;
        if(!directional() || !(covered>0 && covered<=time
                && time<=summary.duration && charge>=0 && Double.isFinite(charge)))
            return Double.NaN;
        return charge;
    }

    public double dischargeReference(){
        if(monitor!=null && "Discharging".equals(summary.mode))
            return DischargeScale.monitorReference(summary.duration,monitor.levelMs,startLevel-endLevel,
                    onMs,offMs,monitor.covered,monitor.onCovered,monitor.offCovered,
                    monitor.on+monitor.off,monitor.total);
        if(!"Discharging".equals(summary.mode) || !(onMs+offMs<=summary.duration
                && onCovered>=0 && onCovered<=onMs && offCovered>=0 && offCovered<=offMs
                && onMah>=0 && offMah>=0))return Double.NaN;
        return DischargeScale.reference(summary.duration,summary.levelMs,onCovered+offCovered,
                startLevel-endLevel,onMah+offMah,-counterChange);
    }

    public double totalChange(){
        if(Double.isFinite(counterChange) || monitor==null || monitor.covered==0
                || monitor.covered!=rateTime())return counterChange;
        // A long missed transition can still have a fully covered whole-phone counter.
        return SessionMode.direction(summary.mode)*monitor.total;
    }

    // Presentation only. Use the same observed span for charge and time, never the
    // entire plugged-in duration or the subset covered by power samples.
    // A partial current describes only measured intervals. Do not feed it to
    // totals, capacity, charge timing or screen-state attribution.
    public long counterTime(){
        long ms=rateTime();
        if(ms==summary.levelMs && Double.isFinite(counterChange))return ms;
        if(monitor==null || monitor.covered>ms || ms-monitor.covered>30000
                || monitor.covered<ms*.95)return 0;
        return monitor.covered;
    }
    public double counterCurrentMa(){
        long ms=counterTime();
        if(!directional() || ms<60000 || rateTime()>summary.levelMs || summary.levelMs>summary.duration)
            return Double.NaN;
        double mah=SessionMode.direction(summary.mode)*counterChange;
        // Endpoints across a pause can include idle drift. Only fully covered
        // matching intervals contribute to the average.
        if(ms!=summary.levelMs || !Double.isFinite(mah))
            mah=monitor!=null && monitor.covered==ms?monitor.total:Double.NaN;
        double ma=mah*3600000.0/ms;
        return ma>0 && ma<=30000?ma:Double.NaN;
    }

    public double averageCurrentMa(){
        double ma=counterCurrentMa();
        if(Double.isFinite(ma))return ma;
        return directional() && summary.covered>0 && summary.covered<=summary.samplingDuration()
                ?summary.mah*3600000.0/summary.covered:Double.NaN;
    }

    public boolean limitedSampling(){
        return directional() && summary.covered<summary.samplingDuration()*0.5;
    }

    public long projectedMinutes() {
        // Live Monitor uses the current uninterrupted run. Never extrapolate a paused connection.
        if(summary.plug!=null && summary.plug.sampleMs!=summary.levelMs)return -1;
        return "Recording".equals(summary.state)
                ? SessionProjection.minutes(summary.mode,startLevel,endLevel,summary.duration) : -1;
    }

    public boolean directional() {
        return SessionMode.direction(summary.mode) != 0;
    }
}
