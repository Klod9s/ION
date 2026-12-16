package com.ion.batterymonitor.monitoring;

import com.ion.batterymonitor.telemetry.BatterySnapshot;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.ion.batterymonitor.monitoring.DashboardUsage.*;

public final class DashboardUsageTest {
    @Test public void screenOnEstimatesExcludeOffTimeAndUseSignedCurrent(){
        DashboardUsage d=new DashboardUsage("Discharging");
        d.add(1800000,1800000,0,1800000,-4,200);
        d.add(1800000,0,1800000,1000,-1,25);
        assertEquals(8,d.screenOnRate(),.001);
        assertEquals(-400,d.screenOnCurrentMa(),.001);
        DashboardUsage charging=new DashboardUsage("Charging");
        charging.add(120000,60000,60000,90000,1,20);
        assertEquals(30,charging.screenOnRate(),.001);
        assertEquals(600,charging.screenOnCurrentMa(),.001);
    }

    @Test public void screenOnEstimatesRespectCoverageAndDirection(){
        DashboardUsage d=new DashboardUsage("Discharging");
        d.add(30000,30000,0,30000,0,5);
        assertTrue(Double.isNaN(d.screenOnRate()));
        assertTrue(Double.isNaN(d.screenOnCurrentMa()));
        d.add(30000,30000,0,30000,0,5);
        d.add(60000,60000,0,60000,-1,Double.NaN);
        assertEquals(-600,d.screenOnCurrentMa(),.001);
        assertEquals(30,d.screenOnRate(),.001);
        d.add(1000,1000,0,1000,0,Double.NaN);
        assertTrue(Double.isNaN(d.screenOnCurrentMa()));
        d.add(120000,120000,0,120000,-1,10);
        DashboardUsage mixed=new DashboardUsage("Charging");
        mixed.carryFrom(d);
        assertTrue(Double.isNaN(mixed.screenOnRate()));
        assertTrue(Double.isNaN(mixed.screenOnCurrentMa()));
    }

    @Test public void screenOffIncludesBothAwakeAndDeepSleep(){
        DashboardUsage d=new DashboardUsage("Discharging");
        long minute=60000L;
        d.add(60*minute,0,60*minute,10*minute,-1,30);
        assertEquals(0,d.duration(ON));
        assertEquals(60*minute,d.duration(OFF));
        assertEquals(10*minute,d.duration(AWAKE));
        assertEquals(50*minute,d.duration(SLEEP));
        assertEquals(100.0*50/60,d.sleepShare(),.001);
    }

    @Test public void splitPreservesTotalsAndBoundsSleepToOffTime(){
        DashboardUsage d=new DashboardUsage("Discharging");
        d.add(600000,120000,480000,240000,-5,100);
        assertEquals(30,d.rate(),.001);
        assertEquals(75,d.sleepShare(),.001);
        assertEquals(120000,d.duration(AWAKE));
        assertEquals(360000,d.duration(SLEEP));
        assertEquals(20,d.mah(ON),.001);
        assertEquals(d.mah(TOTAL),d.mah(ON)+d.mah(OFF),.001);
        assertEquals(d.mah(OFF),d.mah(AWAKE)+d.mah(SLEEP),.001);
        assertEquals(3,d.points(SLEEP),.001);
    }

    @Test public void unknownAndPartialIntervalsAreNotReportedAsZero(){
        DashboardUsage d=new DashboardUsage("Discharging");
        d.add(10000,0,0,0,-1,3);
        assertTrue(Double.isNaN(d.sleepShare()));
        assertTrue(Double.isNaN(d.mah(OFF)));
        assertTrue(Double.isNaN(d.rate()));
        d.add(50000,0,50000,-1,Double.NaN,Double.NaN);
        assertTrue(Double.isNaN(d.mah(TOTAL)));
        assertTrue(Double.isNaN(d.points(TOTAL)));
        assertTrue(Double.isNaN(d.sleepShare()));
    }

    @Test public void chargingSnapshotIsIndependent(){
        DashboardUsage d=new DashboardUsage("Charging");
        d.add(120000,120000,0,120000,1,30);
        DashboardUsage snapshot=new DashboardUsage(d);
        d.add(120000,0,120000,0,2,60);
        assertEquals(30,snapshot.rate(),0);
        assertEquals(45,d.rate(),0);
        assertEquals(100,d.sleepShare(),0);
        assertEquals(30,snapshot.mah(TOTAL),0);
    }

    @Test public void wakeEstimateNeverChangesMeasuredScreenCounters(){
        BatterySnapshot a=sample(1000,4000000,80),b=sample(3601500,3900000,78);
        BatteryAnalysis analysis=new BatteryAnalysis(a,1000,false);
        analysis.add(a,b,2500,true,3601000L);
        DashboardUsage d=analysis.dashboard;
        assertEquals(3600000,d.duration(OFF));
        assertEquals(3599000,d.duration(SLEEP));
        assertEquals(100,d.mah(TOTAL),.001);
        assertEquals(0,analysis.offCounterMs+analysis.onCounterMs);
    }

    @Test public void modeSwitchKeepsRunTotalsButRestartStartsEmpty(){
        DashboardUsage first=new DashboardUsage("Discharging");
        first.add(60000,60000,0,60000,-1,30);
        DashboardUsage next=new DashboardUsage("Charging");
        next.carryFrom(first);
        next.add(60000,0,60000,30000,2,60);
        DashboardUsage frozen=new DashboardUsage(next);
        assertTrue(frozen.mixed());
        assertEquals(3,frozen.points(TOTAL),0);
        assertEquals(90,frozen.mah(TOTAL),0);
        assertEquals(60000,frozen.duration(ON));
        assertEquals(30000,frozen.duration(SLEEP));
        assertEquals(0,EMPTY.duration(TOTAL));
        assertEquals(0,new DashboardUsage("Charging").duration(TOTAL));
        assertEquals(120000,frozen.duration(TOTAL));
    }

    @Test public void partialCoverageAndDirectionTotalsRemainAvailable(){
        DashboardUsage first=new DashboardUsage("Discharging");
        first.add(60000,60000,0,60000,-1,30);
        first.add(60000,60000,0,60000,-1,Double.NaN);
        assertTrue(Double.isNaN(first.mah(TOTAL)));
        assertEquals(30,first.observedMah(TOTAL),0);
        assertEquals(50,first.counterCoverage(TOTAL),0);
        DashboardUsage next=new DashboardUsage("Charging");next.carryFrom(first);
        next.add(60000,60000,0,60000,2,50);
        DashboardUsage frozen=new DashboardUsage(next);
        assertEquals(30,frozen.usedMah(),0);assertEquals(50,frozen.gainedMah(),0);
        assertEquals(80,frozen.observedMah(TOTAL),0);
        assertEquals(200.0/3,frozen.counterCoverage(TOTAL),.001);
    }
    private static BatterySnapshot sample(long t,long q,double level){
        return new BatterySnapshot(t,-100000,q,level,-100,4,30,"Discharging","test","µA");
    }
}
