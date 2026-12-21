package com.ion.batterymonitor.telemetry;

/** Immutable measurement. NaN means unavailable; watts are signed battery-side power. */
public final class BatterySnapshot {
    public final long elapsedMs, rawCurrent, chargeUah;
    public final double percent, milliamps, volts, celsius, watts;
    /** Android EXTRA_PLUGGED. Zero means disconnected and -1 means unavailable. */
    public final int plugged;
    public final String status, source, calibration;
    public BatterySnapshot(long elapsedMs, long rawCurrent, long chargeUah, double percent,
                           double milliamps, double volts, double celsius, String status,
                           String source, String calibration) {
        this(elapsedMs,rawCurrent,chargeUah,percent,milliamps,volts,celsius,status,source,calibration,-1);
    }
    public BatterySnapshot(long elapsedMs,long rawCurrent,long chargeUah,double percent,
                           double milliamps,double volts,double celsius,String status,
                           String source,String calibration,int plugged){
        this.plugged=plugged;
        this.elapsedMs = elapsedMs; this.rawCurrent = rawCurrent; this.chargeUah = chargeUah;
        this.percent = percent; this.milliamps = milliamps; this.volts = volts; this.celsius = celsius;
        this.watts = Double.isFinite(milliamps) && Double.isFinite(volts) ? milliamps * volts / 1000 : Double.NaN;
        this.status = status; this.source = source; this.calibration = calibration;
    }
}
