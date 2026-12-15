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
        public double observedMah() { return coveredMs > 0 ? drainUah / 1000.0 : Double.NaN; }
    }

    public final String title;
    public final List<Row> rows;
    public final long screenOn, screenOff, unknown;
    public final boolean screenEvents, serviceEvents, available;

    AppUsage(String title, Map<String,Row> apps, long on, long off, long duration,
             boolean screenEvents, boolean serviceEvents) {
        this.title = title;
        available = duration > 0;
        this.screenOn = on;
        this.screenOff = off;
        this.unknown = Math.max(0,duration-on-off);
        this.screenEvents = screenEvents;
        this.serviceEvents = serviceEvents;
        rows = new ArrayList<>(apps.values());
        rows.removeIf(r -> r.onMs == 0 && r.serviceOffMs == 0 && r.backgroundServiceMs == 0);
        rows.sort((a,b) -> {
            int order = Long.compare(b.onMs,a.onMs);
            if (order == 0) order = Long.compare(b.serviceOffMs,a.serviceOffMs);
            return order == 0 ? a.packageName.compareTo(b.packageName) : order;
        });
    }

    static AppUsage unavailable(String message) {
        return new AppUsage(message,java.util.Collections.emptyMap(),0,0,0,false,false);
    }
}
