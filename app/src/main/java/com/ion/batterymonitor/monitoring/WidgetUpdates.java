package com.ion.batterymonitor.monitoring;

import com.ion.batterymonitor.telemetry.BatterySnapshot;

/** Worker-owned gate for launcher updates. Uses the existing sampling clock. */
final class WidgetUpdates {
    private long last=-1;
    private String status;
    private int level,plugged;
    private static int level(double percent){
        return percent>=0 && percent<=100?(int)Math.round(percent):-1;
    }
    boolean accept(BatterySnapshot sample,boolean force){
        long age=sample.elapsedMs-last;
        if(!force && last>=0 && age>=0 && age<15000 && level==level(sample.percent)
                && plugged==sample.plugged && sample.status.equals(status))return false;
        last=sample.elapsedMs;
        level=level(sample.percent);
        status=sample.status;
        plugged=sample.plugged;
        return true;
    }
    boolean needsSnapshot(long now,boolean batteryChanged){
        // Unlock and a minute tick often arrive immediately after the same screen-on.
        return batteryChanged || last<0 || now<last || now-last>=3000;
    }
}
