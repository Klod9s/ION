package com.ion.batterymonitor.monitoring;

import com.ion.batterymonitor.telemetry.BatterySnapshot;

/** A valid interval contributes sampled energy only; gaps never extrapolate watts. */
final class EnergyInterval {
    final long durationMs;
    final double mah, wh;
    private static final EnergyInterval EMPTY = new EnergyInterval(0,0,0);
    private EnergyInterval(long durationMs,double mah,double wh) {
        this.durationMs=durationMs; this.mah=mah; this.wh=wh;
    }
    static EnergyInterval empty() { return EMPTY; }
    static EnergyInterval between(BatterySnapshot a,BatterySnapshot b,long delay,boolean charging) {
        long dt=b.elapsedMs-a.elapsedMs;
        boolean direction=charging?a.milliamps>=0&&b.milliamps>=0:a.milliamps<=0&&b.milliamps<=0;
        if(!a.status.equals(b.status)||!CalibrationAccounting.trusted(a.calibration)||!CalibrationAccounting.trusted(b.calibration)
                ||!SamplingPolicy.canIntegrate(dt,delay,a.calibration.equals(b.calibration))
                ||!direction||!Double.isFinite(a.watts)||!Double.isFinite(b.watts)) return EMPTY;
        return new EnergyInterval(dt,(Math.abs(a.milliamps)+Math.abs(b.milliamps))*.5*dt/3600000.0,
                (Math.abs(a.watts)+Math.abs(b.watts))*.5*dt/3600000.0);
    }
}
