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
    @Test public void fineWindowsKeepSwitchesStrictAndExposeUnassignedDrain(){
        DrainWindows live=new DrainWindows(0,5000),stored=new DrainWindows(6,5000);
        for(int i=0;i<6;i++){
            DrainWindows.Window w=live.add("s",1000+i*5000,6000+i*5000,5000,1000);
            assertNotNull(w);stored.restore(w);
        }
        UsageTimeline t=new UsageTimeline(1000,31000,true,stored.new Cursor("s"));
        t.event(1000,1,"a","main");
        t.event(13000,2,"a","main");t.event(13000,1,"b","main");
        AppUsage report=t.finish("session",true);
        assertEquals(2,find(report,"a").observedMah(),0);
        assertEquals(3,find(report,"b").observedMah(),0);
        assertEquals(6,report.eligibleMah(),0);
        assertEquals(1,report.unassignedMah(),0);
        assertEquals(30000,report.eligibleDuration());
        assertEquals(25000,report.matchedDuration());
        assertEquals(100.0*25/30,report.attributionCoverage(),1e-9);
    }
    @Test public void slowerSamplingCannotInventFineWindows(){
        DrainWindows live=new DrainWindows(0,5000);
        DrainWindows.Window w=live.add("s",1000,31000,30000,6000);
        assertNotNull(w);assertEquals(30000,w.duration);assertEquals(6000,w.uah);
        assertNull(live.flush());
    }
    @Test public void retainedDenominatorClipsAndFiltersSessions(){
        DrainWindows stored=new DrainWindows(4,5000);
        stored.restore(new DrainWindows.Window("other",1000,5000,9000));
        stored.restore(new DrainWindows.Window("s",6000,5000,2000));
        stored.restore(new DrainWindows.Window("s",11000,5000,0));
        stored.restore(new DrainWindows.Window("s",16000,5000,4000));
        UsageTimeline t=new UsageTimeline(1000,19000,true,stored.new Cursor("s"));
        t.event(11000,1,"app","main");
        AppUsage report=t.finish("session",true);
        assertEquals(2,report.eligibleMah(),0);
        assertEquals(2,report.unassignedMah(),0);
        assertEquals(0,find(report,"app").observedMah(),0);
        assertEquals(50,report.attributionCoverage(),0);
    }
    @Test public void largeReportRingDoesNotTruncateAt2048(){
        DrainWindows stored=new DrainWindows(3000,5000);
        for(int i=0;i<3000;i++)stored.restore(new DrainWindows.Window("s",1+i*5000,5000,1));
        UsageTimeline t=new UsageTimeline(1,15000001,true,stored.new Cursor("s"));
        t.event(1,1,"app","main");
        AppUsage report=t.finish("session",true);
        assertEquals(15000000,report.eligibleDuration());
        assertEquals(100,report.attributionCoverage(),0);
        assertEquals(3,report.eligibleMah(),0);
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

    @Test public void fifteenSecondsBeforeLockCountEvenWithoutACompleteMeasurement(){
        DrainWindows stored=new DrainWindows(2,5000);
        stored.restore(new DrainWindows.Window("s",1000,30000,3000));
        UsageTimeline t=new UsageTimeline(1000,46000,true,stored.new Cursor("s"));
        t.event(1000,1,"first","main");
        t.event(16000,2,"first","main");
        t.event(16000,1,"second","main");
        t.event(31000,16,null,null);
        AppUsage report=t.finish("session",true);
        assertEquals(15000,find(report,"second").foreground());
        assertEquals(15000,find(report,"first").foreground());
        assertEquals(15000,report.screenOff);
        assertEquals(0,report.matchedDuration());
        assertEquals(3,report.unassignedMah(),0);
    }

    @Test public void overlappingMeasurementsExcludeTheWholeConflictButKeepCleanNeighbors(){
        DrainWindows stored=new DrainWindows(8,5000);
        stored.restore(new DrainWindows.Window("s",1000,5000,1000));
        stored.restore(new DrainWindows.Window("s",6000,10000,2000));
        stored.restore(new DrainWindows.Window("other",7000,1000,3000));
        stored.restore(new DrainWindows.Window("other",15000,3000,4000));
        stored.restore(new DrainWindows.Window("s",18000,5000,500));
        UsageTimeline t=new UsageTimeline(1000,23000,true,stored.new Cursor(null));
        t.event(1000,1,"app","main");
        AppUsage report=t.finish("day",true);
        assertEquals(10000,report.eligibleDuration());
        assertEquals(10000,report.matchedDuration());
        assertEquals(1.5,find(report,"app").observedMah(),0);
    }

    @Test public void partialMeasurementIsVisibleWithoutChangingTheNextWindow(){
        DrainWindows live=new DrainWindows(4,5000);
        assertNull(live.add("s",1000,4000,3000,600));
        DrainWindows captured=live.snapshot();
        DrainWindows.Window complete=live.add("s",4000,6000,2000,400);
        assertNotNull(complete);
        assertEquals(5000,complete.duration);
        assertEquals(1000,complete.uah);
        assertEquals(3000,captured.new Cursor("s").eligible(1000,6000)[0]);
        assertEquals(600,captured.new Cursor("s").eligible(1000,6000)[1]);
        assertEquals(5000,live.snapshot().new Cursor("s").eligible(1000,6000)[0]);
    }
}
