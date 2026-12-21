package com.ion.batterymonitor.monitoring;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.ion.batterymonitor.monitoring.DashboardUsage.*;

public final class DischargeBreakdownTest {
    private static final long MINUTE=60000, HOUR=60*MINUTE;
    private static final long ON_MS=11375000, OFF_MS=8322000;

    @Test public void honorTwoPointDropWithBriefCounterGapUsesMeasuredShares(){
        DashboardUsage d=new DashboardUsage("Discharging");
        d.add(35*MINUTE,35*MINUTE,0,35*MINUTE,-2,110);
        d.add(5000,5000,0,5000,0,Double.NaN);
        d.add(MINUTE,0,MINUTE,MINUTE,0,5);
        d.add(59*MINUTE,0,59*MINUTE,0,0,20);
        assertTrue(d.counterCoverage(TOTAL)<100);
        assertEquals(1.6,d.displayPoints(ON,5800),.05);
        assertEquals(.4,d.displayPoints(OFF,5800),.05);
        assertEquals(2,d.displayPoints(ON,5800)+d.displayPoints(OFF,5800),1e-9);
        assertEquals(d.displayPoints(OFF,5800),d.displayPoints(AWAKE,5800)+d.displayPoints(SLEEP,5800),1e-9);
        assertEquals(135,d.usedMah(),0);
        assertTrue(Double.isNaN(d.mah(TOTAL)));
        assertEquals(d.rate(),d.overallRate(5800),1e-9);
    }

    @Test public void highOverallCoverageCannotHideAnUnmeasuredScreenState(){
        DashboardUsage d=new DashboardUsage("Discharging");
        d.add(HOUR,HOUR,0,HOUR,-2,110);
        d.add(5000,0,5000,0,0,Double.NaN);
        assertTrue(d.counterCoverage(TOTAL)>99.5);
        assertTrue(Double.isNaN(d.dischargeReference()));
        assertTrue(Double.isNaN(d.displayPoints(OFF,5800)));
        assertEquals(110*100.0/5800,d.displayPoints(ON,5800),1e-9);
    }

    @Test public void wholeSessionRateUsesLevelEvenWithMissingCounterTime(){
        DashboardUsage d=new DashboardUsage("Discharging");
        d.add(597*MINUTE,151*MINUTE,446*MINUTE,225*MINUTE,-26,1547);
        d.add(65*MINUTE,0,0,4*MINUTE,-1,Double.NaN);
        assertEquals(27*60.0/662,d.overallRate(5756),1e-9);
        assertTrue(Double.isNaN(d.dischargeReference()));
    }

    @Test public void redmiElevenPointDropKeepsScreenShares(){
        DashboardUsage d=new DashboardUsage("Discharging");
        d.add(98*MINUTE,98*MINUTE,0,98*MINUTE,-11,764);
        d.add(6*MINUTE,0,6*MINUTE,2*MINUTE,0,8);
        assertEquals(10.9,d.displayPoints(ON,7550),.05);
        assertEquals(.1,d.displayPoints(OFF,7550),.05);
    }

    private DashboardUsage withGap(long gapMs,double gapMah){
        DashboardUsage d=new DashboardUsage("Discharging");
        d.add(170*MINUTE,170*MINUTE,0,170*MINUTE,-16,1112);
        d.add(gapMs,0,0,gapMs,0,gapMah);
        d.add(196*MINUTE,0,196*MINUTE,98*MINUTE,-4,261);
        return d;
    }

    @Test public void tinyScreenGapKeepsPercentagesConsistentAndChargeUnassigned(){
        DashboardUsage d=withGap(MINUTE,3);
        assertEquals(16.2,d.displayPoints(ON,7550),.005);
        assertEquals(3.8,d.displayPoints(OFF,7550),.005);
        assertEquals(20,d.displayPoints(ON,7550)+d.displayPoints(OFF,7550),1e-9);
        assertEquals(d.displayPoints(OFF,7550),d.displayPoints(SLEEP,7550)+d.displayPoints(AWAKE,7550),1e-9);
        assertEquals(20*60.0/367,d.overallRate(7550),1e-9);
        assertEquals(1376,d.usedMah(),0);
        assertEquals(1373,d.usedMah(ON)+d.usedMah(OFF),0);
        assertEquals(MINUTE,d.duration(TOTAL)-d.duration(ON)-d.duration(OFF));
    }

    @Test public void shortGapsStillNeedReliableChargeAndLongGapsStillFallBack(){
        for(DashboardUsage d:new DashboardUsage[]{withGap(MINUTE,30),withGap(MINUTE,Double.NaN),
                withGap(10*MINUTE,3)}){
            assertTrue(Double.isNaN(d.dischargeReference()));
            assertEquals(1112*100.0/7550,d.displayPoints(ON,7550),1e-9);
        }
    }

    @Test public void reportsRequireCounterEndpointsToBridgeAScreenGap(){
        long on=170*MINUTE,off=196*MINUTE,ms=on+off+MINUTE;
        SessionSummary session=new SessionSummary(1,"Discharging","Stopped",0,ms,0,0,0,"test");
        for(double total:new double[]{1376,Double.NaN,1400,1300}){
            SessionEntry row=new SessionEntry(session,"",90,70,-total,on,off,0,ms,on,off,
                    1112,261,0,0,Double.NaN,null);
            DrainSummary summary=new DrainSummary();
            summary.add(ms,90,70,on,off,on,off,1112,261,ms,
                    new ScreenOffTime(ms,ms,on,off,ms,0,off,0),total);
            double expected=total==1376?withGap(MINUTE,3).dischargeReference():Double.NaN;
            assertEquals(expected,row.dischargeReference(),1e-9);
            assertEquals(expected,summary.dischargeReference(),1e-9);
        }
    }

    @Test public void completeDischargeSharesTheObservedDropAcrossAllCards(){
        DashboardUsage d=new DashboardUsage("Discharging");
        d.add(ON_MS,ON_MS,0,ON_MS,-21,1572);
        d.add(OFF_MS,0,OFF_MS,OFF_MS-55*MINUTE,-3,248);
        for(double capacity:new double[]{7200,7550,Double.NaN}){
            assertEquals(24,d.displayPoints(TOTAL,capacity),0);
            assertEquals(20.73,d.displayPoints(ON,capacity),.005);
            assertEquals(3.27,d.displayPoints(OFF,capacity),.005);
            assertEquals(24,d.displayPoints(ON,capacity)+d.displayPoints(OFF,capacity),1e-9);
            assertEquals(d.displayPoints(OFF,capacity),d.displayPoints(AWAKE,capacity)
                    +d.displayPoints(SLEEP,capacity),1e-9);
            assertEquals(4.39,d.overallRate(capacity),.005);
            assertEquals(6.56,d.rate(ON,capacity),.005);
            assertEquals(1.41,d.rate(OFF,capacity),.005);
        }
        assertEquals(1572,d.usedMah(ON),0);
        assertEquals(248,d.usedMah(OFF),0);
        assertEquals(1820,d.usedMah(),0);
    }

    @Test public void incompleteOrShortDischargesNeverScaleUpMissingCharge(){
        DashboardUsage d=new DashboardUsage("Discharging");
        d.add(30000,30000,0,30000,-1,10);
        assertEquals(.2,d.displayPoints(ON,5000),.001);
        d.add(270000,270000,0,270000,-2,90);
        d.add(10*MINUTE,0,10*MINUTE,0,0,Double.NaN);
        assertEquals(2,d.displayPoints(ON,5000),0);
        assertTrue(Double.isNaN(d.displayPoints(OFF,5000)));
        assertEquals(24,d.rate(ON,5000),0);
        DashboardUsage gap=new DashboardUsage("Discharging");
        gap.add(HOUR,HOUR,0,HOUR,-5,200);
        gap.add(MINUTE,0,0,0,-1,20);
        assertEquals(4,gap.displayPoints(ON,5000),0);
        assertFalse(gap.knownTime(OFF));
        DashboardUsage flat=new DashboardUsage("Discharging");
        flat.add(HOUR,0,HOUR,0,0,20);
        assertEquals(.4,flat.displayPoints(OFF,5000),1e-9);
        assertEquals(.4,flat.rate(OFF,5000),1e-9);
    }

    @Test public void reportAndMonitorUseSameRateWhenCompleteButNotForPartialReports(){
        DrainSummary d=new DrainSummary();
        d.add(ON_MS+OFF_MS,100,76,ON_MS,OFF_MS,ON_MS,OFF_MS,1572,248,ON_MS,OFF_MS);
        BatteryUsage report=new BatteryUsage(d,d,d,null,76,new HealthReport(7200,new double[0]));
        assertEquals(6.56,report.screenRate(d,true),.005);
        assertEquals(1.41,report.screenRate(d,false),.005);
        assertEquals(7200,report.capacity,0);
        d.add(HOUR,76,75,0,HOUR,0,0,0,0,0,HOUR);
        assertEquals(6.91,report.screenRate(d,true),.005);
    }
}
