package com.ion.batterymonitor.monitoring;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageEvents.Event;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.os.Build;
import android.os.Process;

/** Explicit user-requested, bounded local query. No app polling or persisted package history. */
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
    static AppUsage read(Context c, SessionSummary session, boolean day, DrainWindows windows) {
        if (!allowed(c)) return AppUsage.unavailable("Usage Access required");
        UsageStatsManager service=c.getSystemService(UsageStatsManager.class);
        if (service==null) return AppUsage.unavailable("App events unavailable");
        long now=System.currentTimeMillis();
        long end=now, start=end-(day ? 86400000L : 3600000L);
        String window=day ? "Last 24 hours" : "Last hour";
        if (session!=null) {
            if (session.duration<=0 || session.start<0 || session.start>now
                    || session.endWall<=session.start || session.endWall>now
                    || Math.abs(session.endWall-session.start-session.duration)>1000)
                return AppUsage.unavailable("Session time unavailable on this device");
            end=session.endWall;
            start=Math.max(session.start,end-86400000L);
            window=start==session.start ? "This session" : "Last 24 hours of session";
        }
        return readWindow(c,start,end,window,windows,session==null?null:session.uid);
    }
    static AppUsage readSystemWindow(Context c,long start,long end){
        long now=System.currentTimeMillis();
        if(start<=0||end<=start||end>now||end-start>86400000L)return AppUsage.unavailable("System window exceeds usage history range");
        return readWindow(c,start,end,"System window",null,null);
    }
    private static AppUsage readWindow(Context c,long start,long end,String window,DrainWindows windows,String uid){
        if(!allowed(c))return AppUsage.unavailable("Usage Access required");
        UsageStatsManager service=c.getSystemService(UsageStatsManager.class);
        if(service==null)return AppUsage.unavailable("App events unavailable");
        // Seed already-running activities and services, clipping all totals at start.
        long from=Math.max(0,start-3600000L);
        UsageEvents events;
        if (Build.VERSION.SDK_INT>=35) {
            try {
                events=service.queryEvents(new android.app.usage.UsageEventsQuery.Builder(from,end)
                        .setEventTypes(Event.ACTIVITY_RESUMED,Event.ACTIVITY_PAUSED,
                                Event.SCREEN_INTERACTIVE,Event.SCREEN_NON_INTERACTIVE,
                                Event.FOREGROUND_SERVICE_START,Event.FOREGROUND_SERVICE_STOP,
                                Event.ACTIVITY_STOPPED,Event.DEVICE_SHUTDOWN,Event.DEVICE_STARTUP).build());
            } catch (IllegalArgumentException | UnsupportedOperationException unsupported) {
                events=service.queryEvents(from,end);
            }
        } else events=service.queryEvents(from,end);
        if (events==null) return AppUsage.unavailable("App events unavailable");
        UsageEvents.Event e=new UsageEvents.Event();
        UsageTimeline timeline=new UsageTimeline(start,end,Build.VERSION.SDK_INT>=28,
                windows==null ? null : windows.new Cursor(uid));
        int count=0;
        while(events.hasNextEvent() && count<20000) {
            if(!events.getNextEvent(e)) break;
            count++;
            timeline.event(e.getTimeStamp(),e.getEventType(),e.getPackageName(),e.getClassName());
        }
        if (events.hasNextEvent()) return AppUsage.unavailable("Too many events. Try a shorter session.");
        if (!allowed(c)) return AppUsage.unavailable("Usage Access revoked");
        return timeline.finish(window,Build.VERSION.SDK_INT>=29);
    }
}
