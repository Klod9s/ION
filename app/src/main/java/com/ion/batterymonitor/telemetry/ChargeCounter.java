package com.ion.batterymonitor.telemetry;

/** Normalize the remaining charge independently of the instantaneous current unit. */
public final class ChargeCounter {
    private ChargeCounter() {}
    public enum Unit { UNKNOWN, UAH, MAH }

    // Below 10%, a nearly empty standard gauge can look like an mAh gauge.
    // A previously recognized format is useful there, but never guess from current.
    static Unit detect(long raw,double percent) {
        if(raw<=0 || raw>100_000_000)return Unit.UNKNOWN;
        if(raw>30_000)return Unit.UAH;
        if(percent>=10 && percent<=100){
            double fullMah=raw*100.0/percent;
            if(fullMah>=500 && fullMah<=30_000)return Unit.MAH;
        }
        return Unit.UNKNOWN;
    }

    public static long microampHours(long raw,double percent,Unit known) {
        Unit unit=detect(raw,percent);
        if(unit==Unit.UNKNOWN){
            if(raw<=0 || raw>30_000 || percent>=10)return CurrentCalibration.MISSING;
            unit=known;
        }
        if(unit==Unit.UAH)return raw;
        if(unit==Unit.MAH)return raw*1000;
        return CurrentCalibration.MISSING;
    }
}
