package com.ion.batterymonitor.monitoring;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.os.Build;
import android.os.Process;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Explicit user-requested, bounded local query. No polling, persistence or app energy attribution. */
public final class UsageHistory {
    private UsageHistory() {}
    public static boolean allowed(Context c) {
        AppOpsManager ops=c.getSystemService(AppOpsManager.class);
        if (ops==null) return false;
        try {
            return (Build.VERSION.SDK_INT>=29
                    ? ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),c.getPackageName())
                    : ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),c.getPackageName()))
                    == AppOpsManager.MODE_ALLOWED;
        } catch (RuntimeException e) { return false; }
    }
    static String read(Context c) {
        if (!allowed(c)) return "Usage Access not granted.";
        UsageStatsManager service=c.getSystemService(UsageStatsManager.class);
        if(service==null) return "Usage events unavailable.";
        long end=System.currentTimeMillis(), start=end-3600000L;
        UsageEvents events=service.queryEvents(start,end);
        if(events==null) return "Usage events unavailable.";
        UsageEvents.Event e=new UsageEvents.Event();
        UsageTimeline timeline=new UsageTimeline(start,end,Build.VERSION.SDK_INT>=28);
        int count=0;
        while(events.hasNextEvent() && count<20000) {
            if(!events.getNextEvent(e)) break;
            count++;
            timeline.event(e.getTimeStamp(), e.getEventType(),e.getPackageName(),e.getClassName());
        }
        if(events.hasNextEvent()) return "Too many usage events; history not shown.";
        if(!allowed(c)) return "Usage Access revoked.";
        Map<String,Long> totals=timeline.totals();
        List<Map.Entry<String,Long>> rows=new ArrayList<>(totals.entrySet());
        rows.sort((a,b)->Long.compare(b.getValue(),a.getValue()));
        if(rows.isEmpty()) return "No complete observed foreground intervals in the last hour.";
        StringBuilder out=new StringBuilder("Last hour · observed activity only");
        if(Build.VERSION.SDK_INT<28) out.append("\nScreen state unavailable on this Android version.");
        for(int i=0;i<Math.min(15,rows.size());i++){
            Map.Entry<String,Long> row=rows.get(i);
            out.append('\n').append(row.getKey()).append(" · ")
                    .append(String.format(Locale.getDefault(),"%.1f min",row.getValue()/60000.0));
        }
        out.append("\nNot per-app battery consumption. Overlapping activities may count separately.");
        return out.toString();
    }
}
