package com.ion.batterymonitor.monitoring;

import static org.junit.Assert.*;
import org.junit.Test;

public final class AppUsageTest {
    private static AppUsage.Row find(AppUsage result,String name) {
        for (AppUsage.Row row : result.rows) if (row.packageName.equals(name)) return row;
        throw new AssertionError(name);
    }

    @Test public void servicesAreUnionedPerPackageOnlyDuringObservedScreenOff() {
        UsageTimeline t=new UsageTimeline(1000,10000,true);
        t.event(100,15,null,null);
        t.event(500,1,"game","main");
        t.event(800,19,"music","player");
        t.event(3000,16,null,null);
        t.event(4000,19,"music","download");
        t.event(5000,20,"music","player");
        t.event(7000,15,null,null);
        t.event(8000,20,"music","download");
        AppUsage usage=t.finish("day",true);
        assertEquals(5000,usage.screenOn);
        assertEquals(4000,usage.screenOff);
        assertEquals(0,usage.unknown);
        assertEquals(2000,find(usage,"game").foreground());
        assertEquals(0,find(usage,"game").serviceWhileOff());
        assertEquals(4000,find(usage,"music").serviceWhileOff());
        assertEquals(0,find(usage,"music").foreground());
    }

    @Test public void rebootAndMissingEventsDoNotInventScreenOffActivity() {
        UsageTimeline t=new UsageTimeline(0,12000,true);
        t.event(1000,19,"music","player");
        t.event(2000,16,null,null);
        t.event(3000,26,null,null);
        t.event(4000,27,null,null);
        t.event(6000,16,null,null);
        AppUsage usage=t.finish("day",true);
        assertEquals(1000,find(usage,"music").serviceWhileOff());
        assertEquals(5000,usage.unknown);
        assertEquals(7000,usage.screenOff);
    }

    @Test public void onlyCompleteExclusiveGaugeWindowsCount() {
        DrainWindows windows=new DrainWindows();
        for(int i=0;i<4;i++) windows.add("uid",1000+i*30000,31000+i*30000,30000,1000);
        UsageTimeline t=new UsageTimeline(1000,121000,true,windows.new Cursor("uid"));
        t.event(1000,1,"a","main");
        t.event(34000,1,"b","main");
        t.event(58000,2,"b","main");
        t.event(75000,2,"a","main");
        t.event(75000,1,"b","main");
        AppUsage usage=t.finish("day",true);
        assertEquals(1,find(usage,"a").observedMah(),0);
        assertEquals(1,find(usage,"b").observedMah(),0);
        assertEquals(30000,find(usage,"a").coverage());
        assertEquals(30000,find(usage,"b").coverage());
    }

    @Test public void switchesGapsUnrelatedSessionsAndClockChangesStayUnassigned() {
        DrainWindows windows=new DrainWindows();
        windows.add("other",1000,31000,30000,2000);
        windows.add("s",31000,46000,15000,200);
        windows.boundary();
        windows.add("s",46000,61000,15000,300);
        windows.add("s",61000,121000,30000,300);
        windows.add("s",121000,151000,30000,-40);
        UsageTimeline t=new UsageTimeline(1000,151000,true,windows.new Cursor("s"));
        t.event(1000,1,"a","main");
        AppUsage.Row row=find(t.finish("day",true),"a");
        assertEquals(0,row.coverage());
        assertTrue(Double.isNaN(row.observedMah()));
    }

    @Test public void ringBoundsAndClipping() {
        DrainWindows windows=new DrainWindows();
        for(int i=0;i<2100;i++) windows.add("s",1+i*30000,30001+i*30000,30000,100);
        UsageTimeline t=new UsageTimeline(1,63000001,true,windows.new Cursor(null));
        t.event(1,1,"app","main");
        assertEquals(2048*30000L,find(t.finish("day",true),"app").coverage());
        UsageTimeline clipped=new UsageTimeline(62971001,63000001,true,windows.new Cursor(null));
        clipped.event(62970001,1,"app","main");
        assertEquals(0,find(clipped.finish("day",true),"app").coverage());
    }

    @Test public void reportingSnapshotIsIndependentOfLiveRing(){
        DrainWindows live=new DrainWindows();live.add("s",1000,31000,30000,1000);
        DrainWindows copy=live.snapshot();
        live.add("s",31000,61000,30000,1000);
        UsageTimeline t=new UsageTimeline(1000,61000,true,copy.new Cursor("s"));
        t.event(1000,1,"a","main");
        assertEquals(30000,find(t.finish("day",true),"a").coverage());
    }
    @Test public void legacyEventsAndNoHistoryStayExplicit() {
        UsageTimeline t=new UsageTimeline(0,10000,false);
        t.event(1000,1,"app","main");
        t.event(2500,2,"app","main");
        AppUsage usage=t.finish("day",false);
        assertEquals(1500,find(usage,"app").foreground());
        assertEquals(10000,usage.unknown);
        assertFalse(usage.serviceEvents);
        assertFalse(AppUsage.unavailable("Denied").available);
    }
}
