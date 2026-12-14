package com.ion.batterymonitor.monitoring;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Platform event values 1/2 are resume/pause on all supported SDKs.
 * Count only closed intervals; never assume a foreground package before the first event. */
final class UsageTimeline {
    private final long start,end;
    private final boolean screenEvents;
    private boolean screenKnown,interactive;
    private long previous;
    private final Map<String,Set<String>> active=new HashMap<>();
    private final Map<String,Long> totals=new HashMap<>();
    UsageTimeline(long start,long end,boolean screenEvents) {
        this.start=start;this.end=end;this.screenEvents=screenEvents;previous=start;
    }
    void event(long at,int type,String pkg,String cls) {
        if(at<start||at>end||at<previous)return;
        if(type!=1&&type!=2&&type!=15&&type!=16&&type!=23&&type!=26&&type!=27)return;
        if(!screenEvents || (screenKnown&&interactive)) {
            long dt=at-previous;
            if(dt>0)for(String p:active.keySet())totals.merge(p,dt,Long::sum);
        }
        previous=at;
        // Screen-off and shutdown/startup invalidate the active set.
        if(type==15||type==16){screenKnown=true;interactive=type==15;if(!interactive)active.clear();return;}
        if(type==26||type==27){active.clear();screenKnown=false;return;}
        if(pkg==null||pkg.isEmpty())return;
        String key=cls==null?"":cls;
        if(type==1){
            // Resume is evidence of interaction if no screen event was observed yet.
            // Do not override an explicit non-interactive event.
            if(screenEvents&&!screenKnown){screenKnown=true;interactive=true;}
            if(!screenEvents||interactive)active.computeIfAbsent(pkg,p->new HashSet<>()).add(key);
        }else{
            // ACTIVITY_STOPPED is a fallback if the corresponding pause was missing.
            Set<String> set=active.get(pkg);
            if(set!=null){set.remove(key);if(set.isEmpty())active.remove(pkg);}
        }
    }
    Map<String,Long> totals(){return new HashMap<>(totals);}
}
