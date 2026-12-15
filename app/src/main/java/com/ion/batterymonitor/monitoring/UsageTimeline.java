package com.ion.batterymonitor.monitoring;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Ordered UsageEvents, clipped to a requested window. Pre-window events only seed state. */
final class UsageTimeline {
    private static final int RESUME=1, PAUSE=2, ON=15, OFF=16, SERVICE_START=19,
            SERVICE_STOP=20, STOP=23, SHUTDOWN=26, STARTUP=27;
    private final long start,end;
    private final boolean screenEvents;
    private final DrainWindows.Cursor measurements;
    private final Map<String,Set<String>> active=new HashMap<>(), services=new HashMap<>();
    private final Map<String,AppUsage.Row> rows=new HashMap<>();
    private boolean screenKnown,interactive;
    private long previous=Long.MIN_VALUE, on, off, exclusiveSince;
    private String exclusive;
    // UsageEvents exposes a class name shared by multiple activity instances.
    // A STOP following PAUSE -> RESUME can belong to the earlier instance.
    private final Map<String,Set<String>> paused=new HashMap<>(), ambiguous=new HashMap<>();

    UsageTimeline(long start,long end,boolean screenEvents) {
        this(start,end,screenEvents,null);
    }
    UsageTimeline(long start,long end,boolean screenEvents, DrainWindows.Cursor measurements) {
        this.start=start; this.end=end; this.screenEvents=screenEvents;
        this.measurements=measurements;
    }

    private AppUsage.Row row(String pkg) { return rows.computeIfAbsent(pkg,AppUsage.Row::new); }

    private void advance(long at) {
        long dt=at-Math.max(previous,start);
        if (dt>0) {
            if (screenKnown) {
                if (interactive) on+=dt;
                else off+=dt;
            }
            if (!screenEvents || (screenKnown && interactive)) {
                for (String pkg:active.keySet()) row(pkg).onMs+=dt;
            } else if (screenKnown) {
                for (String pkg:services.keySet()) row(pkg).serviceOffMs+=dt;
            }
            // A foreground service can run while another app is visible, or while the screen is off.
            // Never infer unreported jobs/process time, or classify unknown screen intervals.
            if(screenKnown)for(String pkg:services.keySet()){
                if(!interactive||!active.containsKey(pkg))row(pkg).backgroundServiceMs+=dt;
            }
        }
        previous=at;
    }

    private void changeExclusive(String pkg,long at) {
        if (measurements==null || java.util.Objects.equals(exclusive,pkg)) return;
        if (exclusive!=null && at>exclusiveSince)
            measurements.assign(exclusiveSince,at,row(exclusive));
        exclusive=pkg;
        exclusiveSince=Math.max(start,at);
    }

    void event(long at,int type,String pkg,String cls) {
        if (at>end || at<previous) return;
        if (type!=RESUME && type!=PAUSE && type!=ON && type!=OFF && type!=STOP && type!=SERVICE_START
                && type!=SERVICE_STOP && type!=SHUTDOWN && type!=STARTUP) return;
        advance(at);
        if (type==SHUTDOWN || type==STARTUP) {
            clearActivities(); services.clear(); screenKnown=false;
        } else if (type==ON || type==OFF) {
            screenKnown=true; interactive=type==ON;
            if (!interactive) clearActivities();
        } else if (pkg!=null && !pkg.isEmpty()) {
            String key=cls==null?"":cls;
            if (type==SERVICE_START || type==SERVICE_STOP) {
                update(services,pkg,key,type==SERVICE_START);
            } else if (type==RESUME) {
                if (screenEvents && !screenKnown) { screenKnown=true; interactive=true; }
                if (!screenEvents || interactive) {
                    update(ambiguous,pkg,key,false);
                    update(active,pkg,key,true);
                }
            } else if(type==PAUSE){
                if(contains(active,pkg,key))update(paused,pkg,key,true);
                update(active,pkg,key,false);
                update(ambiguous,pkg,key,false);
            } else {
                if(contains(paused,pkg,key)&&contains(active,pkg,key))
                    update(ambiguous,pkg,key,true);
                else update(ambiguous,pkg,key,false);
                update(paused,pkg,key,false);
                update(active,pkg,key,false);
            }
        }
        changeExclusive(ambiguous.isEmpty() && active.size()==1 ? active.keySet().iterator().next() : null,at);
    }

    private void clearActivities(){
        active.clear(); paused.clear(); ambiguous.clear();
    }
    private static boolean contains(Map<String,Set<String>> map,String pkg,String key){
        Set<String> set=map.get(pkg);
        return set!=null&&set.contains(key);
    }
    private static void update(Map<String,Set<String>> set,String pkg,String key,boolean adding) {
        if (adding) set.computeIfAbsent(pkg,p->new HashSet<>()).add(key);
        else {
            Set<String> entries=set.get(pkg);
            if (entries!=null) {
                entries.remove(key);
                if (entries.isEmpty()) set.remove(pkg);
            }
        }
    }

    AppUsage finish(String label, boolean serviceEvents) {
        advance(end);
        changeExclusive(null,end);
        long[] eligible=measurements==null?new long[2]:measurements.eligible(start,end);
        return new AppUsage(label,rows,on,off,end-start,screenEvents,serviceEvents,eligible[0],eligible[1]);
    }

    Map<String,Long> totals() {
        Map<String,Long> values=new HashMap<>();
        for (AppUsage.Row row:rows.values()) if (row.onMs>0) values.put(row.packageName,row.onMs);
        return values;
    }
}
