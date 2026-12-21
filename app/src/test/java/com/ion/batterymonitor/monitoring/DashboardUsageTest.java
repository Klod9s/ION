package com.ion.batterymonitor.monitoring;

import com.ion.batterymonitor.telemetry.BatterySnapshot;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.ion.batterymonitor.monitoring.DashboardUsage.*;

public final class DashboardUsageTest {
    @Test public void hourlyEstimatesUseEachStatesTimeAndKeepScreenTotals(){
        DashboardUsage d=new DashboardUsage("Discharging");
        long minute=60000;
        d.add(30*minute,30*minute,0,30*minute,-4,200);
        d.add(15*minute,0,15*minute,15*minute,-1,50);
        d.add(120*minute,0,120*minute,0,-1,50);
        assertEquals(4,d.points(ON),.001);
        assertEquals(2,d.points(OFF),.001);
        assertEquals(135*minute,d.duration(OFF));
        assertEquals(8,d.rate(ON,5000),.001);
        assertEquals(4,d.rate(AWAKE,5000),.001);
        assertEquals(2.0/2.25,d.rate(OFF,5000),.001);
        assertEquals(.5,d.rate(SLEEP,5000),.001);
    }

    @Test public void averageFlowUsesThisModeOnlyAndFallsBackToLevel(){
        DashboardUsage charge=new DashboardUsage("Charging");
        charge.add(600000,600000,0,600000,4,250);
        assertEquals(30,charge.overallRate(5000),.001);
        assertEquals(24,charge.overallRate(Double.NaN),.001);
        DashboardUsage unplugged=new DashboardUsage("Discharging");
        unplugged.carryFrom(charge);
        unplugged.add(600000,0,600000,0,-1,50);
        assertEquals(6,unplugged.overallRate(5000),.001);
        DashboardUsage next=new DashboardUsage("Charging");
        next.carryFrom(unplugged);
        assertTrue(Double.isNaN(next.overallRate(5000)));
        next.add(600000,0,600000,0,2,Double.NaN);
        assertEquals(12,next.overallRate(5000),.001);
    }

    @Test public void estimatesNeedOneMinuteOfThatStateAndOneDirection(){
        DashboardUsage d=new DashboardUsage("Charging");
        d.add(60000,30000,30000,60000,1,50);
        assertTrue(Double.isNaN(d.rate(ON,5000)));
        assertTrue(Double.isNaN(d.rate(AWAKE,5000)));
        d.add(60000,30000,30000,60000,0,0);
        assertEquals(30,d.rate(ON,5000),.001);
        assertEquals(30,d.rate(AWAKE,5000),.001);
        assertTrue(Double.isNaN(d.rate(SLEEP,5000)));
        d.add(60000,0,60000,0,Double.NaN,Double.NaN);
        assertTrue(Double.isNaN(d.rate(SLEEP,5000)));
        DashboardUsage next=new DashboardUsage("Discharging");
        next.carryFrom(d);
        assertTrue(Double.isNaN(next.rate(ON,5000)));
        assertTrue(Double.isNaN(next.rate(AWAKE,5000)));
    }

    @Test public void wholeLevelStepCannotMoveAllDrainToLastScreenState(){
        DashboardUsage d=new DashboardUsage("Discharging");
        d.add(540000,540000,0,540000,0,45);
        d.add(60000,0,60000,60000,-1,5);
        assertEquals(6,d.rate(ON,5000),.001);
        assertEquals(6,d.rate(AWAKE,5000),.001);
        assertEquals(.9,d.displayPoints(ON,5000),.001);
        assertEquals(.1,d.displayPoints(OFF,5000),.001);
        assertEquals(6,d.rate(ON,Double.NaN),.001);
        assertEquals(6,d.rate(ON,0),.001);
        assertEquals(.9,d.displayPoints(ON,Double.NaN),.001);
    }

    @Test public void currentWindowRecoversAcrossFullAndOppositeDirection(){
        DashboardUsage initial=new DashboardUsage("Charging");
        initial.add(600000,600000,0,600000,10,500);
        DashboardUsage full=new DashboardUsage("Full");
        full.carryFrom(initial);
        full.add(30000,30000,0,30000,0,Double.NaN);
        DashboardUsage d=new DashboardUsage("Discharging");
        d.carryFrom(full);
        assertTrue(Double.isNaN(d.rate(ON,5000)));
        d.add(60000,60000,0,60000,0,5);
        DashboardUsage frozen=new DashboardUsage(d);
        d.add(60000,60000,0,60000,-1,10);
        assertEquals(6,frozen.rate(ON,5000),.001);
        assertEquals(9,d.rate(ON,5000),.001);
        assertTrue(frozen.mixed());
        assertEquals(690000,frozen.duration(TOTAL));
        assertEquals(500,frozen.gainedMah(),.001);
        assertEquals(5,frozen.usedMah(),.001);
        assertEquals(0,new DashboardUsage("Charging").duration(TOTAL));
    }

    @Test public void hourlyRatesRequireEnoughActualCounterCoverage(){
        DashboardUsage d=new DashboardUsage("Discharging");
        d.add(60000,60000,0,60000,-1,5);
        d.add(60000,60000,0,60000,0,Double.NaN);
        assertEquals(6,d.rate(ON,5000),.001);
        d.add(1000,1000,0,1000,0,Double.NaN);
        assertTrue(Double.isNaN(d.rate(ON,5000)));
        assertEquals(5,d.observedMah(ON),.001);
    }

    @Test public void unknownTimeAndMeasuredZeroAreDifferent(){
        DashboardUsage d=new DashboardUsage("Discharging");
        assertTrue(d.knownTime(OFF));
        d.add(180000,0,0,120000,-1,15);
        assertFalse(d.knownTime(ON));
        assertFalse(d.knownTime(OFF));
        assertFalse(d.knownTime(SLEEP));
        d.add(60000,0,60000,0,0,2);
        assertTrue(d.knownTime(OFF));
        assertTrue(d.knownTime(SLEEP));
        assertFalse(d.knownTime(ON));
        DashboardUsage on=new DashboardUsage("Discharging");
        on.add(60000,60000,0,60000,0,0);
        assertTrue(on.knownTime(OFF));
        assertTrue(on.knownTime(SLEEP));
        assertEquals(0,on.rate(ON,5000),0);
    }

    @Test public void compactEstimatesPartitionKnownScreenTimeAndCharge(){
        DashboardUsage d=new DashboardUsage("Discharging");
        d.add(600000,180000,420000,300000,-10,100);
        assertEquals(180000,d.duration(ON));
        assertEquals(120000,d.duration(AWAKE));
        assertEquals(300000,d.duration(SLEEP));
        assertEquals(30,d.observedMah(ON),.001);
        assertEquals(20,d.observedMah(AWAKE),.001);
        assertEquals(50,d.observedMah(SLEEP),.001);
        assertEquals(d.points(TOTAL),d.points(ON)+d.points(AWAKE)+d.points(SLEEP),.001);
    }

    @Test public void missingUptimeIsNotScreenOffAwake(){
        DashboardUsage d=new DashboardUsage("Discharging");
        d.add(120000,0,120000,-1,-1,10);
        assertEquals(120000,d.duration(OFF));
        assertFalse(d.knownTime(SLEEP));
        assertEquals(0,d.duration(AWAKE));
        assertEquals(0,d.duration(SLEEP));
        assertTrue(Double.isNaN(d.observedMah(AWAKE)));
        assertTrue(Double.isNaN(d.observedMah(SLEEP)));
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
        assertEquals(5,d.observedMah(AWAKE),.001);
        assertEquals(25,d.observedMah(SLEEP),.001);
        assertEquals(1.0/6,d.displayPoints(AWAKE,5000),.001);
        assertEquals(5.0/6,d.displayPoints(SLEEP,5000),.001);
        assertEquals(1,d.displayPoints(OFF,5000),.001);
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

    @Test public void firstCounterStepAfterWakeIsDiagnosticOnly(){
        BatterySnapshot start=sample(0,4000000,80),wake=sample(3600100,4000000,80);
        BatteryAnalysis a=new BatteryAnalysis(start,0,false);
        a.add(start,wake,1100,true,3600000L);
        BatterySnapshot flat=sample(3601100,4000000,80),step=sample(3602100,3994000,80);
        a.add(wake,flat,2100,true,-1L);
        DashboardUsage before=new DashboardUsage(a.dashboard);
        a.add(flat,step,3100,true,-1L);
        a.add(step,sample(3632100,3984000,80),33100,true,-1L);
        assertNull(before.wakeReadings());
        DashboardUsage.WakeReadings readings=new DashboardUsage(a.dashboard).wakeReadings();
        assertEquals(1,readings.count);
        assertEquals(1,readings.unchanged);
        assertEquals(3600000,readings.beforeMs);
        assertEquals(2000,readings.afterMs);
        assertEquals(6,readings.afterMah,0);
        assertEquals(16,a.dashboard.mah(TOTAL),0);
        assertEquals(16,a.onMah,0);
        assertEquals(0,a.dashboard.mah(OFF),0);
    }

    @Test public void interruptedOrLateWakeChecksAreDiscarded(){
        BatterySnapshot start=sample(0,4000000,80),wake=sample(3600100,3990000,80);
        for(long dt:new long[]{1000,36000}){
            BatteryAnalysis a=new BatteryAnalysis(start,0,false);
            a.add(start,wake,1100,true,3600000L);
            a.add(wake,sample(wake.elapsedMs+dt,3989000,80),1100+dt,dt>1000,
                    dt>1000?-1L:wake.elapsedMs+dt);
            assertNull(a.dashboard.wakeReadings());
        }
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
