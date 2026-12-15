package com.ion.batterymonitor.monitoring;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A single local event query. Rows are frozen once handed to the UI. */
public final class AppUsage {
    public static final class Row {
        public final String packageName;
        long onMs, serviceOffMs, backgroundServiceMs, drainUah, coveredMs;

        Row(String pkg) { packageName = pkg; }
        public long foreground() { return onMs; }
        public long serviceWhileOff() { return serviceOffMs; }
        /** Observed foreground-service time outside foreground activity; not all background work. */
        public long background() { return backgroundServiceMs; }
        public long coverage() { return coveredMs; }
        public double coveragePercent(){
            return onMs>0 && coveredMs<=onMs ? 100.0*coveredMs/onMs : Double.NaN;
        }
        /** Whole-device current during exclusive matches. Suppress short or sparse samples. */
        public double averageMa(){
            if(coveredMs<60000 || !(coveragePercent()>=50) || drainUah<=0)return Double.NaN;
            double rate=drainUah*3600.0/coveredMs;
            return rate<=30000?rate:Double.NaN;
        }
        public double observedMah() { return coveredMs > 0 ? drainUah / 1000.0 : Double.NaN; }
    }

    public final String title;
    public final List<Row> rows;
    public final long screenOn, screenOff, unknown;
    public final boolean screenEvents, serviceEvents, available;
    private final long eligibleMs,eligibleUah,matchedMs,matchedUah;

    AppUsage(String title, Map<String,Row> apps, long on, long off, long duration,
             boolean screenEvents, boolean serviceEvents) {
        this(title,apps,on,off,duration,screenEvents,serviceEvents,0,0);
    }
    AppUsage(String title,Map<String,Row> apps,long on,long off,long duration,boolean screenEvents,boolean serviceEvents,long eligibleMs,long eligibleUah){
        this.title = title;
        this.eligibleMs=eligibleMs;this.eligibleUah=eligibleUah;
        available = duration > 0;
        this.screenOn = on;
        this.screenOff = off;
        this.unknown = Math.max(0,duration-on-off);
        this.screenEvents = screenEvents;
        this.serviceEvents = serviceEvents;
        rows = new ArrayList<>(apps.values());
        rows.removeIf(r -> r.onMs == 0 && r.serviceOffMs == 0 && r.backgroundServiceMs == 0);
        long ms=0,charge=0;
        for(Row r:rows){ms+=r.coveredMs;charge+=r.drainUah;}
        matchedMs=ms;matchedUah=charge;
        rows.sort((a,b) -> {
            int order = Long.compare(b.onMs,a.onMs);
            if (order == 0) order = Long.compare(b.serviceOffMs,a.serviceOffMs);
            return order == 0 ? a.packageName.compareTo(b.packageName) : order;
        });
    }

    public double eligibleMah(){return eligibleMs>0?eligibleUah/1000.0:Double.NaN;}
    public double unassignedMah(){return eligibleMs>0&&matchedUah<=eligibleUah?(eligibleUah-matchedUah)/1000.0:Double.NaN;}
    public double attributionCoverage(){return eligibleMs>0&&matchedMs<=eligibleMs?100.0*matchedMs/eligibleMs:Double.NaN;}
    public long eligibleDuration(){return eligibleMs;}
    public long matchedDuration(){return matchedMs;}
    static AppUsage unavailable(String message) {
        return new AppUsage(message,java.util.Collections.emptyMap(),0,0,0,false,false);
    }
}
