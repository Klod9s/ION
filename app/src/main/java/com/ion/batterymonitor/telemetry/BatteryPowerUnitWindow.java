package com.ion.batterymonitor.telemetry;

import com.ion.batterymonitor.telemetry.CurrentCalibration.Unit;

/** Adapted from Klod9s/ONYX BatteryPowerUnitWindow for ION's existing worker.
 * CurrentCalibration filters missing, duplicate and sub-500 ms samples first. */
final class BatteryPowerUnitWindow {
    private long first = -1, last = -1;
    private int samples, ma, ua;

    void reset() {
        first = last = -1;
        samples = ma = ua = 0;
    }

    /** Only vote when one interpretation is plausible and the other is extreme. */
    static Unit vote(long raw, double volts, int flow) {
        if (!CurrentCalibration.valid(raw) || raw == 0 || flow == 0
                || !Double.isFinite(volts) || volts < 2 || volts > 12) return Unit.AUTO;
        double maWatts = Math.abs((double) raw) * volts / 1000;
        double uaWatts = maWatts / 1000;
        double plausibleMax = flow < 0 ? 20 : 60;
        double impossibleMax = flow < 0 ? 80 : 150;
        if (maWatts >= .25 && maWatts <= plausibleMax && uaWatts <= .01)
            return Unit.MILLIAMP;
        if (uaWatts >= .25 && uaWatts <= plausibleMax && maWatts >= impossibleMax)
            return Unit.MICROAMP;
        return Unit.AUTO;
    }

    static boolean possibleFastCharge(long raw,double volts,int flow){
        if(flow<=0 || !(volts>=2 && volts<=12))return false;
        double watts=Math.abs((double)raw)*volts/1000;
        return watts>10 && watts<=60;
    }

    Unit observe(Unit vote, long now) {
        // A gap can end the fast window without invalidating ION's slower counter evidence.
        if (first < 0 || now - last > 15_000) {
            reset();
            first = now;
        }
        last = now;
        samples++;
        if (vote == Unit.MILLIAMP) ma++;
        if (vote == Unit.MICROAMP) ua++;
        long span = now - first;
        if (span < 10_000 || (samples < 6 && span < 30_000)) return Unit.AUTO;
        Unit result = Unit.AUTO;
        if (samples >= 6 && ma * 5 >= samples * 4 && ua == 0) result = Unit.MILLIAMP;
        if (samples >= 6 && ua * 5 >= samples * 4 && ma == 0) result = Unit.MICROAMP;
        reset();
        return result;
    }
}
