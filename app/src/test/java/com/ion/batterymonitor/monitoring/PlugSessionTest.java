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
            boolean measure=plug.advance(last,s);
            analysis.add(last,s,t,true,-1L,measure);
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
        assertEquals(5000,plug.finish(last).capacity(),0);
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
        assertEquals(5000,plug.finish(last).capacity(),0);
    }
    @Test public void idleTimeAndSeparateShortChargesNeverQualifyTogether(){
        sample(0,"Charging",40,2000000);
        sample(5,"Charging",55,2750000);
        sample(6,"Not charging",55,2750000);
        sample(70,"Charging",55,2750000);
        sample(75,"Charging",70,3500000);
        sample(76,"Full",70,3500000);
        assertNull(plug.finish(last));
        assertEquals(180,plug.snapshot(last,0).rate(),0);
    }
    @Test public void fullFromStartAndCounterLossDontCreateHealth(){
        sample(0,"Full",100,5000000);
        sample(5,"Full",100,4900000);
        assertTrue(Double.isNaN(plug.snapshot(last,0).rate()));
        sample(6,"Charging",50,2500000);
        sample(11,"Charging",60,0);
        sample(16,"Charging",70,3500000);
        assertNull(plug.finish(last));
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
        PlugSession.Evidence best=plug.finish(last);
        assertEquals(30,best.gain(),0);
        assertEquals(4500,best.capacity(),0);
    }
    @Test public void validStretchesSurviveButNeverBridgeMissingReadings(){
        sample(0,"Charging",20,1000000);
        sample(10,"Charging",40,2000000);
        sample(11,"Charging",41,0);
        sample(12,"Charging",42,2100000);
        sample(22,"Charging",66,3300000);
        PlugSession.Evidence best=plug.finish(last);
        assertEquals(42,best.from,0);
        assertEquals(24,best.gain(),0);
        assertEquals(5000,best.capacity(),0);
    }
    @Test public void chargingGapCanSupportNetCurrentOnly(){
        BatterySnapshot a=new BatterySnapshot(0,0,1000000,20,1000,4,30,"Charging","test","test",1);
        BatterySnapshot b=new BatterySnapshot(30*MIN,0,2500000,50,1000,4,30,"Charging","test","test",1);
        BatteryAnalysis x=new BatteryAnalysis(a,0,false);
        PlugSession p=new PlugSession(a);
        x.add(a,b,MIN,false,-1,p.advance(a,b));
        assertTrue(x.endpointReliable);
        assertEquals(0,x.offCounterMs);
        assertNull(p.finish(b));
        BatteryAnalysis awake=new BatteryAnalysis(a,0,true);
        awake.add(a,b,30*MIN,true,-1,true);
        assertFalse(awake.endpointReliable);
    }
    private SessionEntry partial(long ms,long missing){
        SessionSummary s=new SessionSummary(1,"Discharging","Stopped",0,ms,60000,10,0,"uid");
        MonitorCharge m=new MonitorCharge(ms-missing,ms-missing,0,ms,95,95,0);
        return new SessionEntry(s,"",80,78,Double.NaN,ms,0,0,ms,0,0,0,0,0,0,0,null,null,0,0,0,m);
    }
    @Test public void counterReboundIsNotNewConsumptionOrCharge(){
        for(int flow:new int[]{1,-1})for(long spike:new long[]{60000,80000}){
            String state=flow>0?"Charging":"Discharging";
            BatterySnapshot prev=new BatterySnapshot(0,0,4000000,80,360*flow,4,30,state,"test","test",flow>0?1:0);
            BatteryAnalysis x=new BatteryAnalysis(prev,0,true);
            for(int i=1;i<=60;i++){
                long q=4000000+flow*(1000L*i-(i==30?spike:0));
                BatterySnapshot next=new BatterySnapshot(i*10000L,0,q,80+flow*i/60.,360*flow,4,30,state,"test","test",flow>0?1:0);
                x.add(prev,next,next.elapsedMs,true,-1,true);
                prev=next;
            }
            MonitorCharge m=x.dashboard.snapshotCharge();
            assertFalse(x.endpointReliable);
            assertEquals(580000,m.covered);
            assertEquals(360,m.total*3600000/m.covered,.001);
            assertEquals(58,x.onMah,.001);
        }
    }
    @Test public void frozenTailRetainsOnlyBackedGain(){
        sample(0,"Charging",75,3750000);
        sample(10,"Charging",95,4750000);
        for(int i=1;i<=4;i++)sample(10+i,"Charging",95+i,4750000);
        sample(15,"Full",100,4750000);
        PlugSession.Evidence e=plug.finish(last);
        assertEquals(95,e.to,0);
        assertEquals(5000,e.capacity(),0);
    }
    @Test public void onePointLagCannotQualifyUntilItCatchesUp(){
        sample(0,"Charging",75,3750000);
        sample(10,"Charging",94,4700000);
        sample(11,"Charging",95,4700000);
        assertNull(plug.finish(last));
    }
    @Test public void quantizedGaugeCanCatchUp(){
        sample(0,"Charging",75,3750000);
        sample(10,"Charging",94,4700000);
        sample(11,"Charging",95,4700000);
        sample(12,"Charging",96,4800000);
        assertEquals(5000,plug.finish(last).capacity(),0);
    }
    @Test public void partialCounterUsesMeasuredTimeOnly(){
        SessionEntry e=partial(600000,30000);
        assertEquals(600,e.counterCurrentMa(),.001);
        assertTrue(Double.isNaN(e.totalChange()));
        assertTrue(Double.isNaN(partial(1200000,30001).counterCurrentMa()));
        assertTrue(Double.isNaN(partial(300000,20000).counterCurrentMa()));
        assertTrue(Double.isNaN(partial(60000,1000).counterCurrentMa()));
    }
    @Test public void plugTimerDefersSessionBoundariesToStore(){
        sample(0,"Charging",99,4950000);
        sample(1,"Charging",100,4980000);
        sample(3,"Full",100,5000000);
        PlugTimes times=plug.snapshot(last,2*MIN);
        assertEquals(3*MIN,times.chargingMs);
        assertEquals(2*MIN,times.fullMs);
        assertEquals(100,analysis.dashboard.counterCoverage(DashboardUsage.TOTAL),0);
        assertEquals(60,times.rate(),0);
    }
    @Test public void directFullClosesAtLastPointAndQualifiesExactlyOnce(){
        sample(0,"Charging",80,4000000);
        sample(9,"Charging",99,4950000);
        sample(10,"Full",100,5000000);
        sample(30,"Full",99,4950000);
        PlugTimes p=plug.snapshot(last,0);
        assertEquals(20,p.gain,0);
        assertEquals(20,p.highGain,0);
        assertEquals(10*MIN,p.sampleMs);
        assertEquals(20*MIN,p.fullMs);
        assertEquals(10*MIN,plug.timing.observedAt(100));
        assertEquals(120,p.rate(),0);
        assertEquals(1000,analysis.dashboard.gainedMah(),0);
        assertEquals(5000,plug.finish(last).capacity(),0);
    }
    private double highTime(double start){
        PlugTimes p=plug.snapshot(last,0);
        long duration=last.elapsedMs;
        SessionSummary summary=new SessionSummary(1,"Charging","Stopped",0,duration,0,0,0,"uid",duration,duration,p);
        SessionEntry entry=new SessionEntry(summary,"",start,last.percent,0,0,0,0,0,0,0,0,0,0,0,0,null,plug.timing.encode());
        return ChargeWear.timeFrom80(entry);
    }
    @Test public void rechargingBelowThresholdDoesNotInflateHighTime(){
        sample(0,"Charging",79,3950000);
        sample(1,"Charging",80,4000000);
        sample(4,"Charging",83,4150000);
        sample(5,"Not charging",83,4150000);
        sample(45,"Charging",75,3750000);
        sample(50,"Charging",80,4000000);
        sample(52,"Charging",82,4100000);
        assertEquals(5*MIN,highTime(79),0);
        assertEquals(11*MIN,plug.snapshot(last,0).sampleMs);
    }
    @Test public void topUpAfterFullCanFinishBelowFirstLevel(){
        sample(0,"Charging",98,4900000);
        sample(2,"Full",100,5000000);
        sample(42,"Charging",78,3900000);
        sample(43,"Charging",79,3950000);
        assertEquals(2*MIN,highTime(98),0);
    }
    @Test public void resumedRunWithSkippedCrossingHasUnknownHighTime(){
        sample(0,"Charging",82,4100000);
        sample(2,"Charging",84,4200000);
        sample(3,"Not charging",84,4200000);
        sample(42,"Charging",78,3900000);
        sample(48,"Charging",85,4250000);
        assertTrue(Double.isNaN(highTime(82)));
    }
    @Test public void staleFullCounterCannotQualifyAnOtherwiseShortGain(){
        sample(0,"Charging",80,4000000);
        sample(9,"Charging",99,4950000);
        sample(10,"Full",100,4950000);
        assertEquals(20,plug.snapshot(last,0).gain,0);
        assertNull(plug.finish(last));
    }
    @Test public void longFinalGapPreservesEarlierReliableHealthEndpoint(){
        sample(0,"Charging",79,3950000);
        sample(1,"Charging",80,4000000);
        sample(10,"Charging",99,4950000);
        sample(30,"Full",100,5000000);
        PlugSession.Evidence e=plug.finish(last);
        assertEquals(99,e.to,0);
        assertEquals(5000,e.capacity(),0);
        assertEquals(21,plug.snapshot(last,0).gain,0);
    }
    @Test public void fullAtLimitOrAfterUnplugIsNotAnExtraChargingSample(){
        sample(0,"Charging",75,3750000);
        sample(4,"Charging",79,3950000);
        assertFalse(PlugSession.finalStep(last,new BatterySnapshot(5*MIN,0,5000000,100,
                0,4,32,"Full","fixture","µA · Manual",0)));
        sample(5,"Full",80,4000000);
        assertEquals(4,plug.snapshot(last,0).gain,0);
        assertEquals(0,highTime(75),0);
    }
    @Test public void resumedAboveThresholdUsesOnlyMeasuredTime(){
        sample(0,"Charging",78,3900000);
        sample(1,"Charging",79,3950000);
        sample(2,"Not charging",79,3950000);
        sample(12,"Charging",85,4250000);
        sample(14,"Charging",87,4350000);
        assertEquals(2*MIN,highTime(78),0);
    }
    @Test public void invalidTimesRejected(){
        assertFalse(new PlugTimes(5,2,4,1,1,5).valid(7,6,3));
        assertTrue(new PlugTimes(5,2,4,1,1,4).valid(7,6,3));
        assertFalse(new PlugTimes(5,2,5,1,1).valid(6,6,0));
        assertFalse(new PlugTimes(5,2,6,1,1).valid(7,7,0));
        assertFalse(new PlugTimes(5,2,5,1,2).valid(7,7,0));
        assertTrue(new PlugTimes(5,2,4,1,1).valid(7,6,3));
    }
}
