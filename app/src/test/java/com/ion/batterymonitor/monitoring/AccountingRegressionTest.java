package com.ion.batterymonitor.monitoring;

import com.ion.batterymonitor.telemetry.BatterySnapshot;
import org.junit.Test;
import static org.junit.Assert.*;

public final class AccountingRegressionTest {
    private static BatterySnapshot sample(long t,long q,String mode){
        return new BatterySnapshot(t,-360000,q,50,-360,4,30,mode,"test","µA · Manual");
    }
    @Test public void simultaneousLockKeepsHealthAndMovesTheNextIntervalOffScreen(){
        BatterySnapshot start=new BatterySnapshot(0,6000,1000000,20,6000,4,30,"Charging","test","mA");
        BatterySnapshot mid=new BatterySnapshot(300000,6000,1500000,30,6000,4,30,"Charging","test","mA");
        BatterySnapshot end=new BatterySnapshot(600000,6000,2000000,40,6000,4,30,"Charging","test","mA");
        BatteryAnalysis a=new BatteryAnalysis(start,0,true);
        a.add(start,mid,300000,true,-1L);
        a.add(mid,mid,300000,false,300000L);
        a.add(mid,end,600000,false,-1L);
        assertTrue(a.endpointReliable);
        assertEquals(5000,BatteryAnalysis.capacity(start.percent,end.percent,start.chargeUah,
                end.chargeUah,end.elapsedMs,a.counterReliable),0);
        assertEquals(300000,a.onMs);
        assertEquals(300000,a.offMs);
        assertEquals(500,a.onMah,0);
        assertEquals(500,a.offMah,0);
        assertEquals(1000,a.dashboard.gainedMah(),0);
    }
    @Test public void sameTimeWithConflictingCountersStillBreaksContinuity(){
        BatterySnapshot first=sample(1000,4000000,"Discharging");
        BatteryAnalysis a=new BatteryAnalysis(first,1000,true);
        a.add(first,sample(1000,3999000,"Discharging"),1000,false,1000L);
        assertFalse(a.endpointReliable);
        assertFalse(a.counterReliable);
        assertEquals(0,a.dashboard.duration(DashboardUsage.TOTAL));
    }
    @Test public void reboundCannotChargeTheNextAppForRecovery(){
        for(int direction:new int[]{1,-1}){
            String mode=direction>0?"Charging":"Discharging";
            BatterySnapshot last=sample(0,4000000,mode);
            BatteryAnalysis a=new BatteryAnalysis(last,0,true);
            for(int i=1;i<=6;i++){
                BatterySnapshot next=sample(i*5000,last.chargeUah+direction*(i%2==1?-1000:2000),mode);
                a.add(last,next,next.elapsedMs,true,-1L);last=next;
            }
            assertTrue(a.endpointReliable);
            assertEquals(3,a.dashboard.observedMah(DashboardUsage.TOTAL),0);
            assertEquals(0,a.onCounterMs);
            a.add(last,sample(35000,last.chargeUah+direction*500,mode),35000,true,-1L);
            assertEquals(5000,a.onCounterMs);
            assertEquals(.5,a.onMah,0);
        }
    }
    @Test public void screenTimeAndSampleCoverageCanMatchThenDiverge(){
        BatterySnapshot first=sample(0,4000000,"Discharging");
        BatterySnapshot prompt=sample(1000,3999900,"Discharging");
        BatterySnapshot late=sample(11000,3998900,"Discharging");
        BatteryAnalysis a=new BatteryAnalysis(first,0,true);
        assertTrue(a.canSampleInterval(first,prompt,1000,true,-1));
        long covered=EnergyInterval.between(first,prompt,1000,false).durationMs;
        a.add(first,prompt,1000,true,-1L);
        assertEquals(1000,covered);
        assertEquals(a.onMs,covered);
        assertTrue(a.canSampleInterval(prompt,late,11000,true,-1));
        covered+=EnergyInterval.between(prompt,late,1000,false).durationMs;
        a.add(prompt,late,11000,true,-1L);
        assertEquals(11000,a.onMs);
        assertEquals(1000,covered);
        assertEquals(-1,SamplingPolicy.delay(false,true,false,false));
    }
    @Test public void suspendCannotBeScreenOnOrIntegrated(){
        BatterySnapshot first=sample(1000,4000000,"Discharging"),last=sample(31000,3997000,"Discharging");
        BatteryAnalysis a=new BatteryAnalysis(first,1000,true);
        assertFalse(a.canSampleInterval(first,last,11000,true,-1));
        a.add(first,last,11000,true,-1L);
        assertEquals(20000,a.sleepMs);assertEquals(20000,a.offMs);
        assertEquals(0,a.onMs);
        assertEquals(0,a.onCounterMs+a.offCounterMs);
        assertEquals(3,a.dashboard.usedMah(),0);
    }
    @Test public void honorExportRecoversOnlySuspendInHistoryAndReport(){
        long duration=39990751,on=9213571,off=26833503;
        SessionSummary session=new SessionSummary(1,"Discharging","Stopped",0,duration,9210512,1196.54,4.34,"test");
        SessionEntry e=new SessionEntry(session,"",45,17,Double.NaN,on,off,26064108,13926643,
                8950595,12146430,1237,43,7.91648,38,Double.NaN,null,null,4468410,22365093);
        assertEquals(26064108,e.offSleepMs,0);
        assertEquals(4468410,e.offAwakeMs,0);
        assertEquals(30532518,e.offMs,0);
        assertEquals(244662,duration-e.onMs-e.offMs,0);
        assertEquals(43,e.drainMah(false),0);
        assertTrue(Double.isNaN(e.counterChange));
        DrainSummary report=new DrainSummary();
        report.add(duration,45,17,on,off,8950595,12146430,1237,43,duration,
                new ScreenOffTime(duration,duration,on,off,13926643,26064108,4468410,22365093));
        assertEquals(e.offMs,report.screen(false),0);
        assertEquals(e.offSleepMs,report.sleep(),0);
        assertEquals(e.offSleepPercent(),report.sleepPercent(),.001);
        assertEquals(2.52,report.levelRate(),.005);
    }
    @Test public void lateStopCannotMakeAnotherAppExclusive(){
        DrainWindows w=new DrainWindows(3,5000);
        w.add("s",15000,20000,5000,500);w.add("s",20000,25000,5000,500);
        UsageTimeline t=new UsageTimeline(10000,25000,true,w.new Cursor("s"));
        t.event(10000,1,"a","Main");t.event(10100,1,"b","Main");
        t.event(11000,2,"a","Main");t.event(12000,1,"a","Main");
        t.event(13000,23,"a","Main");t.event(20000,2,"a","Main");
        AppUsage report=t.finish("test",true);
        assertEquals(5000,report.matchedDuration());assertEquals(.5,report.unassignedMah(),0);
    }
    @Test public void neutralStatesKeepNetReadingsWithoutDirectionalAlerts(){
        BatterySnapshot a=sample(1000,4000000,"Not charging");
        BatteryAnalysis x=new BatteryAnalysis(a,1000,true);
        x.add(a,sample(4000,3999000,"Not charging"),4000,true,-1L);
        assertTrue(x.endpointReliable);assertEquals(0,x.onCounterMs);
        AlertPolicy p=new AlertPolicy();
        assertEquals(0,p.evaluate(15,20,false,false,80,20,45));
        assertEquals(AlertPolicy.LOW,p.evaluate(15,20,false,true,80,20,45));
    }
    @Test public void unknownTailCannotLowerDrainRate(){
        DrainSummary d=new DrainSummary();
        d.add(5400000,80,77,1800000,0,1800000,0,225,0,1800000,0,1800000);
        assertEquals(6,d.levelRate(),0);assertEquals(5400000,d.duration());
        assertEquals(1000,new BatteryUsage(d,d,d,null,77,new HealthReport(7550,new double[0])).remaining(0,true));
    }
}
