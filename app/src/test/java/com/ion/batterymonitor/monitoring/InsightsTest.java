package com.ion.batterymonitor.monitoring;

import org.junit.Test;
import java.util.Calendar;
import static org.junit.Assert.*;

public final class InsightsTest {
    @Test public void currentUsesMatchedDurationAndRejectsSparseEvidence(){
        AppUsage.Row app=new AppUsage.Row("test");
        app.onMs=120000;app.coveredMs=60000;app.drainUah=10000;
        assertEquals(50,app.coveragePercent(),0);
        assertEquals(600,app.averageMa(),0);
        app.onMs++;
        assertTrue(Double.isNaN(app.averageMa()));
        app.onMs=app.coveredMs=59999;
        assertTrue(Double.isNaN(app.averageMa()));
        app.onMs=app.coveredMs=120000;app.drainUah=0;
        assertTrue(Double.isNaN(app.averageMa()));
    }
    @Test public void observedChargeRatesRequireConsecutiveCrossings(){
        ChargeTiming t=new ChargeTiming();
        for(int i=0;i<=11;i++)t.add(19+i,i*60000);
        assertEquals(60,t.rate(20),0);
        assertEquals(60,ChargeTiming.decode(t.encode(),660000).rate(20),0);
        assertTrue(Double.isNaN(t.rate(30)));
        assertThrows(IllegalArgumentException.class,()->ChargeTiming.decode(t.encode(),650000));
        assertThrows(IllegalArgumentException.class,()->ChargeTiming.decode("20:1000;20:2000",60000));
        ChargeTiming sparse=ChargeTiming.decode("20:5;21:60000;23:180000;24:240000",250000);
        assertTrue(Double.isNaN(sparse.rate(20)));
        assertEquals(60000,sparse.observedAt(21));
        assertEquals(-1,sparse.observedAt(22));
        assertEquals(180000,sparse.observedAt(23));
        assertTrue(Double.isNaN(ChargeTiming.decode("20:5;21:60000;22:180000;23:2000000",2000000).rate(20)));
    }
    @Test public void trendsRespectLocalDatesAndMeasuredTime(){
        Calendar c=Calendar.getInstance();c.clear();c.set(2026,11,15,12,0);
        UsageTrends t=new UsageTrends(c.getTimeInMillis());
        assertTrue(Double.isNaN(t.equivalentCycles()));
        long hour=3600000L,midnight=t.day(0).start;
        t.add(midnight-2*hour,midnight+6*hour,4,8*hour,29,8*hour,4*hour,80);
        t.add(midnight+hour,midnight+2*hour,Double.NaN,hour,40,0,0,0);
        t.add(midnight+3*hour,midnight+5*hour,6,hour,35,0,0,0);
        assertEquals(1,t.idleSessions());assertEquals(20,t.idleCurrent(),0);
        assertEquals(40,t.day(0).peak(),0);assertEquals(6,t.day(0).rate(),0);
        assertEquals(4,t.day(1).points(),0);assertEquals(10.0/9,t.week(0).rate(),1e-8);
        assertEquals(.1,t.equivalentCycles(),0);
        assertTrue(Double.isNaN(t.week(1).rate()));
    }
    @Test public void legacyDaytimeIdleCountsButThinCoverageDoesNot(){
        long h=3600000;
        UsageTrends t=new UsageTrends(System.currentTimeMillis());
        long d=t.day(2).start;
        t.add(d+10*h,d+16*h,2,6*h,30,6*h,6*h,50);
        t.add(d,d+8*h,2,8*h,30,8*h,3*h,40);
        assertEquals(1,t.idleSessions());assertEquals(50.0/6,t.idleCurrent(),1e-8);
    }
    private SessionEntry discharge(String mode,long measured,double charge) {
        SessionSummary s=new SessionSummary(1,mode,"Stopped",0,7200000,60000,0,0,"test");
        return new SessionEntry(s,"",80,70,-500,3600000,3600000,0,7200000,
                measured,3600000,charge,50,2,30,Double.NaN,null);
    }

    @Test public void sessionDrainSeparatesScreenMeasurementsAndSampleCoverage(){
        SessionEntry e=discharge("Discharging",1800000,200);
        assertEquals(200,e.drainMah(true),.001);
        assertEquals(50,e.drainMah(false),.001);
        assertEquals(0,discharge("Discharging",3600000,0).drainMah(true),0);
        assertEquals(5,discharge("Discharging",30000,5).drainMah(true),0);
        assertTrue(Double.isNaN(discharge("Discharging",0,0).drainMah(true)));
        assertTrue(Double.isNaN(discharge("Discharging",3600001,200).drainMah(true)));
        assertTrue(Double.isNaN(discharge("Discharging",3600000,Double.NaN).drainMah(true)));
        assertTrue(Double.isNaN(discharge("Charging",3600000,200).drainMah(true)));
        assertEquals(200,discharge("Charging",3600000,200).screenMah(true),0);
        assertTrue(Double.isNaN(discharge("Charging",0,200).screenMah(true)));
        assertTrue(Double.isNaN(discharge("Full",3600000,200).screenMah(true)));
    }

    @Test public void screenRatesAndHealthDates(){
        DrainSummary d=new DrainSummary();
        d.add(7200000,80,69,3600000,3600000,3600000,3600000,500,50,3600000,3600000);
        HealthReport h=new HealthReport(5000,new double[]{5000},new long[]{1234});
        assertEquals(1234,h.date(0));
        BatteryUsage usage=new BatteryUsage(d,d,d,null,69,h);
        assertEquals(10,usage.screenRate(d,true),0);assertEquals(1,usage.screenRate(d,false),0);
    }
}
