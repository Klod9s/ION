package com.ion.batterymonitor.monitoring;

import com.ion.batterymonitor.telemetry.BatterySnapshot;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.ion.batterymonitor.monitoring.DashboardUsage.*;

public final class SleepDrainTest {
    private static final long MINUTE=60000,HOUR=60*MINUTE;

    private static BatterySnapshot sample(long time,long charge){
        return new BatterySnapshot(time,-10000,charge,80,-10,4,30,"Discharging","test","µA");
    }

    @Test public void priorSleepReadingsOnlyRedistributeTheMixedOffInterval(){
        BatterySnapshot prev=sample(0,4000000);
        BatteryAnalysis a=new BatteryAnalysis(prev,0,false);
        for(int i=1;i<=3;i++){
            BatterySnapshot next=sample(i*HOUR,4000000-9000L*i);
            a.add(prev,next,0,false,-1L);
            prev=next;
        }
        DashboardUsage frozen=new DashboardUsage(a.dashboard);
        BatterySnapshot wake=sample(4*HOUR,prev.chargeUah-50000);
        a.add(prev,wake,20*MINUTE,true,wake.elapsedMs);
        DashboardUsage d=new DashboardUsage(a.dashboard);
        assertFalse(frozen.usedSleepHistory());
        assertEquals(27,frozen.observedMah(SLEEP),0);
        assertTrue(d.usedSleepHistory());
        assertEquals(33,d.observedMah(SLEEP),.001);
        assertEquals(44,d.observedMah(AWAKE),.001);
        assertEquals(77,d.usedMah(OFF),.001);
        assertEquals(d.usedMah(OFF),d.usedMah(AWAKE)+d.usedMah(SLEEP),.001);
        assertEquals(77,a.offMah,.001);
        assertEquals(4*HOUR,a.offCounterMs);
        assertEquals(20*MINUTE,d.duration(AWAKE));
        assertEquals(220*MINUTE,d.duration(SLEEP));
    }

    @Test public void batteryEventsDoNotFragmentStrictSleepEvidence(){
        BatterySnapshot prev=sample(0,4000000);
        BatteryAnalysis a=new BatteryAnalysis(prev,0,false);
        for(int i=1;i<=9;i++){
            BatterySnapshot next=sample(i*10*MINUTE,prev.chargeUah-1500);
            a.add(prev,next,0,false,-1L);
            if(i<9)assertTrue(Double.isNaN(a.sleepDrain.currentMa()));
            prev=next;
        }
        assertEquals(9,a.sleepDrain.currentMa(),.001);
        BatterySnapshot wake=sample(prev.elapsedMs+HOUR,prev.chargeUah-50000);
        a.add(prev,wake,20*MINUTE,true,wake.elapsedMs);
        assertTrue(a.dashboard.usedSleepHistory());
        assertEquals(19.5,a.dashboard.observedMah(SLEEP),.001);
        assertEquals(63.5,a.dashboard.observedMah(OFF),.001);
        assertEquals(63.5,a.offMah,.001);
    }

    @Test public void screenTransitionsBreakShortWindowsEvenAtTheSameTimestamp(){
        BatterySnapshot prev=sample(0,4000000);
        BatteryAnalysis a=new BatteryAnalysis(prev,0,false);
        for(int i=1;i<=8;i++){
            BatterySnapshot next=sample(i*20*MINUTE,prev.chargeUah-3000);
            a.add(prev,next,0,false,-1L);
            a.add(next,next,0,true,next.elapsedMs);
            a.add(next,next,0,false,next.elapsedMs);
            prev=next;
        }
        assertTrue(Double.isNaN(a.sleepDrain.currentMa()));
        assertEquals(24,a.offMah,.001);
    }

    @Test public void chargingAndMissingUptimeDoNotUseSleepEvidence(){
        DashboardUsage charge=new DashboardUsage("Charging");
        charge.add(HOUR,0,HOUR,15*MINUTE,1,100,9);
        assertEquals(75,charge.gainedMah(SLEEP),0);
        assertFalse(charge.usedSleepHistory());
        DashboardUsage d=new DashboardUsage("Discharging");
        d.add(HOUR,0,HOUR,-1,-1,30,9);
        assertEquals(30,d.usedMah(OFF),0);
        assertTrue(Double.isNaN(d.usedMah(SLEEP)));
        assertFalse(d.usedSleepHistory());
    }

    @Test public void requiresRepeatedConsistentSleepDominatedReadings(){
        SleepDrain history=new SleepDrain();
        for(int i=0;i<4;i++){
            history.observe(HOUR,50*MINUTE,HOUR,8);
            history.observe(HOUR,HOUR,HOUR/2,8);
            history.observe(MINUTE,MINUTE,MINUTE,8);
            history.observe(HOUR,HOUR,HOUR,Double.NaN);
            history.observe(HOUR,HOUR,HOUR,0);
        }
        history.observe(HOUR,HOUR,HOUR,8);
        history.observe(HOUR,HOUR,HOUR,9);
        history.observe(HOUR,HOUR,HOUR,90);
        assertTrue(Double.isNaN(history.currentMa()));
        history.observe(HOUR,HOUR,HOUR,8);
        assertEquals(8.5,history.currentMa(),.001);
    }

    @Test public void mixedPeriodUsesEvidenceWithoutChangingMeasuredOrPureStates(){
        long off=70*MINUTE,sleep=55*MINUTE;
        assertEquals(39.286,SleepDrain.sleepMah(50,off,sleep,Double.NaN),.001);
        assertEquals(8,SleepDrain.sleepMah(50,off,sleep,8*60.0/55),.001);
        assertEquals(50,SleepDrain.sleepMah(50,off,off,8),0);
        assertEquals(0,SleepDrain.sleepMah(50,off,0,8),0);
        assertEquals(0,SleepDrain.sleepMah(0,off,sleep,8),0);
        assertTrue(Double.isNaN(SleepDrain.sleepMah(Double.NaN,off,sleep,8)));
        assertEquals(39.286,SleepDrain.sleepMah(50,off,sleep,100),.001);
        assertTrue(SleepDrain.sleepMah(1000,HOUR,HOUR-MINUTE,8)>=500);
    }
}
