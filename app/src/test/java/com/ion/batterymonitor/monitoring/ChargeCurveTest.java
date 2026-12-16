package com.ion.batterymonitor.monitoring;

import com.ion.batterymonitor.telemetry.BatterySnapshot;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ChargeCurveTest {
    private static BatterySnapshot sample(double level,double current,double temp,String calibration){
        return new BatterySnapshot(1000,0,3000000,level,current,4,temp,"Charging","test",calibration);
    }
    @Test public void firstValidPointPerLevelAndRoundTrip(){
        ChargeCurve c=new ChargeCurve();
        c.add(sample(20,1000,31,"µA · Inferred"));
        c.add(sample(20,2000,35,"µA · Inferred"));
        c.add(sample(45,2000,36,"µA · Inferred"));
        ChargeCurve read=ChargeCurve.decode(c.encode());
        assertEquals(2,read.count());assertEquals(4,read.power(20),0);
        assertEquals(31,read.temperature(20),0);assertEquals(8,read.power(45),0);
        assertTrue(Double.isNaN(read.power(21)));
    }
    @Test public void unverifiedPowerAndCorrectionDoNotPoisonCurve(){
        ChargeCurve c=new ChargeCurve();
        c.add(sample(20,1000,31,"µA · Android default (unverified)"));
        assertTrue(Double.isNaN(c.power(20)));
        c.add(sample(20,2000,35,"mA · Inferred"));
        assertEquals(8,c.power(20),0);
        c.resetPower();
        assertTrue(Double.isNaN(c.power(20)));assertEquals(31,c.temperature(20),0);
        c.add(sample(22,500,Double.NaN,"µA · Manual"));
        assertEquals(2,c.count());c.resetPower();assertEquals(1,c.count());
    }
    private static SessionEntry saved(String curve,String timing){
        SessionSummary s=new SessionSummary(1,"Charging","Stopped",0,600000,0,0,0,"id");
        return new SessionEntry(s,"",20,24,100,600000,0,0,600000,0,0,0,0,4,30,5000,curve,timing);
    }
    @Test public void damagedOptionalSeriesDoesNotBreakAnalysisOrComparison(){
        SessionEntry a=saved("broken","20:1000;21:61000;22:121000;23:181000");
        SessionEntry b=saved("20:4:30","bad timing");
        assertEquals(0,a.chargeCurve().count());
        assertEquals(60,a.timing().rate(20),.001);
        assertEquals(4,b.chargeCurve().power(20),0);
        assertTrue(Double.isNaN(b.timing().rate(20)));
        assertThrows(IllegalArgumentException.class,()->ChargeCurve.decode("broken"));
        assertThrows(IllegalArgumentException.class,()->ChargeTiming.decode("bad timing",600000));
    }
    @Test public void invalidAndMissingData(){
        for(String invalid:new String[]{"101:5:30","10:301:30","10:4:121","20:3:30;20:5:31","2:-:-","1:NaN:2","1:4:30;"})
            assertThrows(IllegalArgumentException.class,()->ChargeCurve.decode(invalid));
        assertEquals(0,ChargeCurve.decode(null).count());
        ChargeCurve precise=ChargeCurve.decode("10:0.0000001:30.123456");
        ChargeCurve roundTrip=ChargeCurve.decode(precise.encode());
        assertEquals(0,roundTrip.power(10),0);assertEquals(30.1,roundTrip.temperature(10),0);
        ChargeCurve c=new ChargeCurve();
        c.add(sample(20,-100,Double.NaN,"µA · Manual"));
        assertNull(c.encode());
    }
    @Test public void boundedAtAllBatteryLevels(){
        ChargeCurve c=new ChargeCurve();
        for(int i=0;i<=100;i++)c.add(sample(i,1000,30,"µA · Manual"));
        assertEquals(101,c.count());assertTrue(c.encode().length()<4096);
        assertEquals(101,ChargeCurve.decode(c.encode()).count());
    }
}
