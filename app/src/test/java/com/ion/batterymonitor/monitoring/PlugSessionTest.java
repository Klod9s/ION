package com.ion.batterymonitor.monitoring;

import com.ion.batterymonitor.telemetry.BatterySnapshot;
import org.junit.Test;
import static org.junit.Assert.*;

public final class PlugSessionTest {
    private static final long MIN=60000;
    private BatterySnapshot last;
    private PlugSession plug;
    private BatteryAnalysis analysis;
    private void sample(int minute,String state,double percent,long q){
        long t=minute*MIN;
        BatterySnapshot s=new BatterySnapshot(t,0,q,percent,1000,4,32,state,"fixture","µA · Manual",1);
        if(last==null){
            plug=new PlugSession(s);
            analysis=new BatteryAnalysis(s,0,true,"Charging");
        }else{
            plug.advance(last,s,analysis.counterReliable);
            analysis.add(last,s,t,true,-1L,PlugSession.charging(last)&&PlugSession.charging(s));
        }
        last=s;
    }
    @Test public void chargerFlagControlsGroupingEvenWhenVendorStatusLags(){
        assertTrue(SessionMode.connected(2,"Full",false));
        assertTrue(SessionMode.connected(1,"Discharging",true));
        assertTrue(SessionMode.connected(4,"Not charging",false));
        assertTrue(SessionMode.connected(-1,"Unknown",true));
        assertFalse(SessionMode.connected(0,"Charging",true));
        assertFalse(SessionMode.connected(0,"Full",true));
        assertFalse(SessionMode.connected(0,"Not charging",true));
    }
    @Test public void fiftyThreePlusFiveKeepsSpeedHealthAndCounterIdentical(){
        for(int i=0;i<=52;i++)sample(i,"Charging",48+i,(48+i)*50000L);
        double speed=analysis.dashboard.rate(),average=analysis.dashboard.overallRate(5000);
        sample(53,"Full",100,5000000);
        sample(57,"Full",99,4900000);
        PlugTimes times=plug.snapshot(last,MIN);
        assertEquals(53*MIN,times.chargingMs);
        assertEquals(5*MIN,times.fullMs);
        assertEquals(0,times.pausedMs(58*MIN));
        assertEquals(60,times.rate(),1e-9);
        assertEquals(speed,analysis.dashboard.rate(),1e-9);
        assertEquals(average,analysis.dashboard.overallRate(5000),1e-9);
        assertEquals(2600,analysis.dashboard.gainedMah(),1e-9);
        assertEquals(5000,plug.finish(last,analysis.counterReliable).capacity(),0);
        assertEquals(-1,plug.projection(last));
    }
    @Test public void topUpCannotChangeQualifiedHealthAndPausedLevelStepsAreExcluded(){
        sample(0,"Charging",40,2000000);
        sample(10,"Charging",60,3000000);
        sample(11,"Not charging",60,3000000);
        sample(40,"Discharging",54,2700000);
        sample(41,"Charging",54,2700000);
        sample(46,"Charging",64,3200000);
        PlugTimes p=plug.snapshot(last,0);
        assertEquals(16*MIN,p.chargingMs);
        assertEquals(30*MIN,p.pausedMs(46*MIN));
        assertEquals(15*MIN,p.sampleMs);
        assertEquals(120,p.rate(),0);
        assertEquals(30,p.gain,0);
        assertEquals(1500,analysis.dashboard.gainedMah(),0);
        assertEquals(5000,plug.finish(last,analysis.counterReliable).capacity(),0);
    }
    @Test public void idleTimeAndSeparateShortChargesNeverQualifyTogether(){
        sample(0,"Charging",40,2000000);
        sample(5,"Charging",55,2750000);
        sample(6,"Not charging",55,2750000);
        sample(70,"Charging",55,2750000);
        sample(75,"Charging",70,3500000);
        sample(76,"Full",70,3500000);
        assertNull(plug.finish(last,analysis.counterReliable));
        assertEquals(180,plug.snapshot(last,0).rate(),0);
    }
    @Test public void fullFromStartAndCounterLossDontCreateHealth(){
        sample(0,"Full",100,5000000);
        sample(5,"Full",100,4900000);
        assertTrue(Double.isNaN(plug.snapshot(last,0).rate()));
        sample(6,"Charging",50,2500000);
        sample(11,"Charging",60,0);
        sample(16,"Charging",70,3500000);
        assertNull(plug.finish(last,analysis.counterReliable));
    }
    @Test public void chargeCurveClockStopsDuringPause(){
        sample(0,"Charging",70,3500000);
        sample(1,"Charging",71,3550000);
        sample(2,"Not charging",71,3550000);
        sample(62,"Charging",71,3550000);
        for(int i=1;i<=4;i++)sample(62+i,"Charging",71+i,3550000+50000L*i);
        assertEquals(60,plug.timing.rate(70),0);
        assertEquals(5*MIN,plug.timing.observedAt(75));
        assertEquals(5*MIN,plug.snapshot(last,0).sampleMs);
    }
    @Test public void onlyLargestQualifiedRunContributesToHealth(){
        sample(0,"Charging",40,2000000);
        sample(10,"Charging",60,3000000);
        sample(11,"Not charging",60,3000000);
        sample(120,"Charging",60,3000000);
        sample(130,"Charging",90,4350000);
        sample(131,"Full",90,4350000);
        PlugSession.Evidence best=plug.finish(last,analysis.counterReliable);
        assertEquals(30,best.gain(),0);
        assertEquals(4500,best.capacity(),0);
    }
    @Test public void percentageAloneDoesNotEndCharging(){
        sample(0,"Charging",99,4950000);
        sample(1,"Charging",100,4980000);
        sample(3,"Full",100,5000000);
        PlugTimes times=plug.snapshot(last,2*MIN);
        assertEquals(3*MIN,times.chargingMs);
        assertEquals(2*MIN,times.fullMs);
        assertEquals(100,analysis.dashboard.counterCoverage(DashboardUsage.TOTAL),0);
        assertEquals(60,times.rate(),0);
    }
    @Test public void invalidTimesRejected(){
        assertFalse(new PlugTimes(5,2,5,1,1).valid(6,6,0));
        assertFalse(new PlugTimes(5,2,6,1,1).valid(7,7,0));
        assertFalse(new PlugTimes(5,2,5,1,2).valid(7,7,0));
        assertTrue(new PlugTimes(5,2,4,1,1).valid(7,6,3));
    }
}
