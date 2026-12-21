package com.ion.batterymonitor.monitoring;

/** Shared interpretation for history, comparisons and Health, including pre-v9 rows. */
final class ScreenOffTime {
    final double awake,sleep;
    final long recoveredMs;

    ScreenOffTime(long duration,long measuredMs,double onMs,double offMs,
                  double awakeMs,double sleepMs,double offAwake,double offSleep){
        // Older sessions can have a complete suspend clock but a missed display event.
        // Only extend an explicit, complete off split; never infer the awake remainder.
        double extra=sleepMs-offSleep;
        recoveredMs=measuredMs<=duration && onMs>=0 && offMs>=0 && offAwake>=0 && offSleep>=0
                && offAwake+offSleep==offMs && awakeMs+sleepMs==measuredMs
                && extra>5 && extra<=measuredMs-onMs-offMs ? (long)extra : 0;
        offMs+=recoveredMs;
        offSleep+=recoveredMs;
        // Legacy totals only identify the split if both clocks and the display
        // account for the entire measured interval. Exclude any unmeasured tail.
        if(Double.isNaN(offAwake)&&Double.isNaN(offSleep)
                &&onMs>=0&&offMs>=0&&sleepMs>=0&&awakeMs>=0
                &&onMs+offMs==measuredMs&&awakeMs+sleepMs==measuredMs
                &&(offMs==0||sleepMs<=offMs)){
            offSleep=Math.min(offMs,sleepMs);
            offAwake=offMs-offSleep;
        }
        boolean valid=offAwake>=0&&offSleep>=0&&offAwake+offSleep<=offMs;
        boolean complete=valid&&offAwake+offSleep==offMs&&(offMs>0||onMs==duration);
        awake=valid&&(complete||offAwake>0)?offAwake:Double.NaN;
        sleep=valid&&(complete||offSleep>0)?offSleep:Double.NaN;
    }

    static double percent(double offMs,double awake,double sleep){
        return offMs>0 && sleep+awake==offMs?100*sleep/offMs:Double.NaN;
    }
}
