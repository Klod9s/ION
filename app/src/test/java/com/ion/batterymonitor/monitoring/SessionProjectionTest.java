package com.ion.batterymonitor.monitoring;

import com.ion.batterymonitor.telemetry.BatterySnapshot;
import org.junit.Test;
import static org.junit.Assert.*;

public final class SessionProjectionTest {
    @Test public void usesObservedRateOnlyWhenDirectionAndEvidenceAgree() {
        assertEquals(90, SessionProjection.minutes("Charging", 50, 55, 600000));
        assertEquals(90, SessionProjection.minutes("Discharging", 50, 45, 600000));
        assertEquals(-1, SessionProjection.minutes("Charging", 50, 45, 600000));
        assertEquals(-1, SessionProjection.minutes("Full", 95, 100, 600000));
        assertEquals(-1, SessionProjection.minutes("Charging", 50, 55, 599999));
        assertEquals(-1, SessionProjection.minutes("Discharging", 50, 48, 600000));
        assertEquals(-1, SessionProjection.minutes("Charging", 50, Double.NaN, 600000));
        assertEquals(-1, SessionProjection.minutes("Charging", 50, 100, 600000));
        assertEquals(-1, SessionProjection.minutes("Discharging", 100, 97, 86400000));
    }

    @Test public void reportsOnlyProjectActiveChargeOrDischarge() {
        SessionEntry charging=entry("Charging","Recording",55);
        assertTrue(charging.directional());
        assertEquals(90,charging.projectedMinutes());
        assertEquals(90,entry("Discharging","Recording",45).projectedMinutes());
        assertEquals(-1,entry("Charging","Completed",55).projectedMinutes());
        assertEquals(-1,entry("Discharging","Interrupted",45).projectedMinutes());
        assertFalse(entry("Full","Recording",100).directional());
    }

    @Test public void oldHistoryExcludesScreenOnAndTheUnmeasuredTail(){
        SessionSummary summary=new SessionSummary(1,"Discharging","Completed",0,660000,0,0,0,"test",660000,600000);
        SessionEntry e=new SessionEntry(summary,"",80,79,-50,300000,300000,240000,360000,
                0,0,0,0,0,30,Double.NaN,null);
        assertEquals(60000,e.offAwakeMs,0);
        assertEquals(240000,e.offSleepMs,0);
        assertEquals(80,e.offSleepPercent(),0);
    }

    @Test public void oldUnknownScreenTimeCannotBeAssignedToAwakeOrDeepSleep(){
        SessionSummary summary=new SessionSummary(1,"Discharging","Stopped",0,600000,0,0,0,"test");
        SessionEntry legacy=new SessionEntry(summary,"",80,79,-50,120000,300000,240000,360000,
                0,0,0,0,0,30,Double.NaN,null);
        assertTrue(Double.isNaN(legacy.offAwakeMs));
        assertTrue(Double.isNaN(legacy.offSleepMs));
        assertTrue(Double.isNaN(legacy.offSleepPercent()));
        SessionEntry recorded=new SessionEntry(summary,"",80,79,-50,120000,300000,240000,360000,
                0,0,0,0,0,30,Double.NaN,null,null,120000,180000);
        assertEquals(120000,recorded.offAwakeMs,0);
        assertEquals(240000,recorded.offSleepMs,0);
        assertEquals(360000,recorded.offMs,0);
        assertEquals(100*2.0/3,recorded.offSleepPercent(),.001);
    }

    @Test public void currentSessionSplitDoesNotCarryAcrossPowerChanges(){
        DashboardUsage old=new DashboardUsage("Charging");
        old.add(60000,0,60000,10000,1,50);
        DashboardUsage current=new DashboardUsage("Discharging");
        current.carryFrom(old);
        current.add(180000,60000,120000,90000,-1,50);
        assertEquals(30000,current.sessionDuration(DashboardUsage.AWAKE));
        assertEquals(90000,current.sessionDuration(DashboardUsage.SLEEP));
        assertEquals(40000,current.duration(DashboardUsage.AWAKE));
    }

    private static SessionEntry entry(String mode,String state,double end) {
        SessionSummary summary=new SessionSummary(1,mode,state,0,600000,0,0,0,"test");
        return new SessionEntry(summary,"",50,end,0,0,0,0,0,0,0,0,0,0,0,Double.NaN,null);
    }

    private static BatterySnapshot sample(long time, long q) {
        return new BatterySnapshot(time,-500000,q,50,-500,4,30,"Discharging","test","µA");
    }

    @Test public void longIdleUntilWakeSplitsAtObservedBoundaryWithoutInventingEnergy() {
        BatterySnapshot a=sample(1000,2000000), b=sample(3601500,1900000);
        BatteryAnalysis x=new BatteryAnalysis(a,1000,false);
        x.add(a,b,2500,true,3601000L);
        assertEquals(3600000, x.offMs);
        assertEquals(500, x.onMs);
        assertEquals(3599000, x.sleepMs);
        assertEquals(0, x.offCounterMs+x.onCounterMs);
        assertFalse(x.counterReliable);
    }

    @Test public void ambiguousTransitionsAreUnassignedAndEndpointIsCountedOnce() {
        BatterySnapshot a=sample(1000,2000000), b=sample(61000,1990000);
        for(long boundary:new long[]{-2,-1,500,65000}){
            BatteryAnalysis x=new BatteryAnalysis(a,1000,false);
            x.add(a,b,2000,true,boundary);
            assertEquals(59000,x.offMs);
            assertEquals(0,x.onMs+x.offCounterMs+x.onCounterMs);
        }
        BatteryAnalysis x=new BatteryAnalysis(a,1000,false);
        x.add(a,b,2000,true,61000L);
        assertEquals(60000, x.offMs);
        assertEquals(60000, x.offCounterMs);
        assertEquals(10, x.offMah,0);
        assertEquals(0, x.onMs+x.onCounterMs);
    }

    @Test public void longMissedWakeRecoversTimeAndOnlyWholePhoneCharge(){
        BatterySnapshot a=sample(0,2000000);
        for(long end:new long[]{1950000,0,2010000}){
            BatteryAnalysis x=new BatteryAnalysis(a,0,false);
            x.add(a,sample(3943677,end),244662,true,-1L);
            DashboardUsage d=x.dashboard;
            assertEquals(3699015,x.offMs);
            assertEquals(x.offMs,d.duration(DashboardUsage.OFF));
            assertEquals(x.offMs,d.duration(DashboardUsage.SLEEP));
            assertEquals(3943677,d.duration(DashboardUsage.TOTAL));
            assertEquals(0,x.onMs+x.onCounterMs+x.offCounterMs);
            assertTrue(Double.isNaN(d.usedMah(DashboardUsage.OFF)));
            assertEquals(end==1950000?50:Double.NaN,d.usedMah(),0);
            assertFalse(x.counterReliable);
            assertFalse(x.endpointReliable);
        }
    }
}
