package com.ion.batterymonitor.monitoring;

import static org.junit.Assert.*;
import org.junit.Test;

public final class BatteryUsageTest {
    private static final long HOUR=3600000;
    private BatteryUsage report(DrainSummary d,double level,int design,double... estimates) {
        return new BatteryUsage(d,d,d,null,level,new HealthReport(design,estimates));
    }

    @Test public void scenariosUseCoveredChargeAndMixedUsesObservedLevel() {
        DrainSummary d=new DrainSummary();
        d.add(3*HOUR,90,78,HOUR,2*HOUR,HOUR,2*HOUR,500,100,HOUR,2*HOUR);
        BatteryUsage usage=report(d,50,7550,5000);
        assertEquals(750,usage.remaining(0,false));
        assertEquals(300,usage.remaining(1,false));
        assertEquals(3000,usage.remaining(2,false));
        assertEquals(600,usage.remaining(1,true));
        assertEquals(6000,usage.remaining(2,true));
        assertEquals(5000,usage.capacity,0);
        assertEquals(100,d.sleepPercent(),.0001);
    }

    @Test public void sleepIsWeightedByScreenOffTimeAndSkipsUnclassifiedIntervals(){
        DrainSummary d=new DrainSummary();
        d.add(2*HOUR,90,80,HOUR,HOUR,0,0,0,0,5*HOUR/4,3*HOUR/4);
        assertEquals(75,d.sleepPercent(),0);
        assertEquals(3*HOUR/4,d.sleep());
        // The second row has another hour of unknown screen state, all suspended.
        ScreenOffTime recorded=new ScreenOffTime(4*HOUR,4*HOUR,0,3*HOUR,2*HOUR,2*HOUR,2*HOUR,HOUR);
        d.add(4*HOUR,80,75,0,3*HOUR,0,0,0,0,4*HOUR,recorded);
        assertEquals(7*HOUR/4,d.sleep());
        assertEquals(43.75,d.sleepPercent(),0);
        d.add(2*HOUR,75,70,0,HOUR,0,0,0,0,HOUR,HOUR);
        assertTrue(Double.isNaN(d.sleepPercent()));
        assertEquals(7*HOUR/4,d.sleep());
    }

    @Test public void unknownSleepIsNotZero(){
        DrainSummary d=new DrainSummary();
        d.add(2*HOUR,90,80,0,HOUR,0,0,0,0,HOUR,HOUR);
        assertEquals(-1,d.sleep());
        assertTrue(Double.isNaN(d.sleepPercent()));
        DrainSummary onOnly=new DrainSummary();
        onOnly.add(HOUR,90,80,HOUR,0,0,0,0,0,HOUR,0);
        assertEquals(0,onOnly.sleep());
        assertTrue(Double.isNaN(onOnly.sleepPercent()));
    }

    @Test public void unknownCapacityDoesNotHideMixedUse() {
        DrainSummary d=new DrainSummary();
        d.add(HOUR,90,80,HOUR,0,HOUR,0,500,0,HOUR,0);
        BatteryUsage usage=report(d,50,0);
        assertEquals(300,usage.remaining(0,false));
        assertEquals(-1,usage.remaining(1,false));
        assertEquals(-1,usage.remaining(2,false));
        assertEquals(-1,report(d,Double.NaN,5000).remaining(1,false));
        assertEquals(600,report(d,Double.NaN,5000).remaining(1,true));
    }

    @Test public void sparseCoverageTinyChangesAndShortSessionsHaveNoForecast() {
        DrainSummary d=new DrainSummary();
        d.add(4*HOUR,80,78,2*HOUR,2*HOUR,HOUR-1,HOUR,120,24,2*HOUR,2*HOUR);
        BatteryUsage usage=report(d,78,5000);
        for(int i=0;i<3;i++) assertEquals(-1,usage.remaining(i,true));
        d=new DrainSummary();
        d.add(600000,80,75,600000,0,600000,0,250,0,600000,0);
        usage=report(d,75,5000);
        assertEquals(-1,usage.remaining(0,false));
        assertEquals(-1,usage.remaining(1,false));
    }

    @Test public void capacityFallbackRequiresPlausibleSustainedDischarges() {
        DrainSummary d=new DrainSummary();
        d.observeCapacity(HOUR,90,80,4500000,4000000);
        d.observeCapacity(HOUR,80,70,4000000,4500000);
        d.observeCapacity(50000,80,70,4000000,3500000);
        d.observeCapacity(HOUR,80,70,Double.NaN,3500000);
        assertTrue(Double.isNaN(d.dischargeCapacity()));
        d.observeCapacity(HOUR,80,60,4000000,3000000);
        assertEquals(5000,report(d,60,0).capacity,0);
        assertEquals(5100,report(d,60,5100).capacity,0);
        assertEquals(4900,report(d,60,5100,4900).capacity,0);
    }

    @Test public void uninterruptedIdleEndpointsDoNotRelaxHealthOrMixedIntervals() {
        com.ion.batterymonitor.telemetry.BatterySnapshot a=sample(1,3000000);
        com.ion.batterymonitor.telemetry.BatterySnapshot b=sample(1+2*HOUR,2900000);
        BatteryAnalysis analysis=new BatteryAnalysis(a,1,false);
        analysis.add(a,b,20000,false,-1L);
        assertEquals(100,analysis.offMah,0);
        assertEquals(2*HOUR,analysis.offCounterMs);
        assertFalse(analysis.counterReliable);
        analysis.add(b,sample(1+4*HOUR,2800000),40000,true,4*HOUR-100);
        assertEquals(2*HOUR,analysis.offCounterMs);
        assertEquals(0,analysis.onCounterMs);
    }

    private com.ion.batterymonitor.telemetry.BatterySnapshot sample(long t,long q) {
        return new com.ion.batterymonitor.telemetry.BatterySnapshot(t,-50000,q,60,-50,4,30,"Discharging","test","µA");
    }
}
