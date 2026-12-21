package com.ion.batterymonitor.monitoring;

/** Presentation snapshot. The original single-state counters remain the measurement record. */
final class MonitorCharge {
    static final String[] FIELDS={"monitor_counter_ms","monitor_on_counter_ms","monitor_off_counter_ms",
            "monitor_level_ms","monitor_mah","monitor_on_mah","monitor_off_mah"};
    static final String SELECT=String.join(",",FIELDS);
    final long covered,onCovered,offCovered,levelMs;
    final double total,on,off;

    MonitorCharge(long covered,long onCovered,long offCovered,long levelMs,double total,double on,double off){
        this.covered=covered;this.onCovered=onCovered;this.offCovered=offCovered;this.levelMs=levelMs;
        this.total=total;this.on=on;this.off=off;
    }

    boolean valid(long observedMs,double onMs,double offMs){
        return covered>=0 && covered<=observedMs && levelMs>=0 && levelMs<=observedMs
                && onCovered>=0 && onCovered<=onMs && offCovered>=0 && offCovered<=offMs
                && onCovered+offCovered<=covered && onMs+offMs<=observedMs
                && on>=0 && off>=0 && total>=0 && on+off<=total+1e-6
                && (onCovered>0 || on==0) && (offCovered>0 || off==0)
                && (covered>0 || total==0) && total<=70000.0*covered/3600000+5;
    }
}
