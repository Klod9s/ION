package com.ion.batterymonitor.monitoring;

import com.ion.batterymonitor.telemetry.BatterySnapshot;
import org.junit.Test;
import static org.junit.Assert.*;

public final class AccountingRegressionTest {
    private static BatterySnapshot sample(long t,long q,String mode){
        return new BatterySnapshot(t,-360000,q,50,-360,4,30,mode,"test","µA · Manual");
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
        assertEquals(20000,a.sleepMs);assertEquals(0,a.onMs+a.offMs);
        assertEquals(0,a.onCounterMs);
        assertEquals(3,a.dashboard.usedMah(),0);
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
