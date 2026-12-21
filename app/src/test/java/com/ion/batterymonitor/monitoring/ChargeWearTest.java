package com.ion.batterymonitor.monitoring;

import org.junit.Test;
import static org.junit.Assert.*;

public final class ChargeWearTest {
    @Test public void onlyObservedPositiveGainsCount(){
        ChargeWear w=new ChargeWear();
        w.add(25,40,0);w.add(20,20,1000);w.add(80,70,1000);w.add(-1,90,1000);
        w.add(10,Double.NaN,1000);w.add(90,101,1000);
        assertEquals(0,w.count());
        assertTrue(Double.isNaN(w.fullCharges()));
        assertTrue(Double.isNaN(w.highShare()));
        w.add(20,80,1000);
        assertEquals(0,w.highShare(),0);
        assertEquals(0,w.highFinishes());
    }
    @Test public void highChargeIsWeightedByGainAndDoesNotCountTheStartingLevel(){
        ChargeWear w=new ChargeWear();
        w.add(40,90,600000);
        assertEquals(.5,w.fullCharges(),0);
        assertEquals(20,w.highShare(),0);
        w.add(85,95,300000);
        w.add(30,70,600000);
        assertEquals(1,w.fullCharges(),0);
        assertEquals(20,w.highPoints(),0);
        assertEquals(20,w.highShare(),0);
        assertEquals(2,w.highFinishes());
        assertEquals(3,w.count());
    }
    @Test public void fractionalLevelsRemainValid(){
        ChargeWear w=new ChargeWear();
        w.add(79.5,80.5,60000);
        assertEquals(50,w.highShare(),0);
        assertEquals(.01,w.fullCharges(),0);
    }
    private SessionEntry entry(double start,double end,String times){
        SessionSummary s=new SessionSummary(1,"Charging","Stopped",0,700000,0,0,0,"id",700000,600000);
        return new SessionEntry(s,"",start,end,0,0,0,0,0,0,0,0,0,0,0,0,null,times);
    }
    @Test public void timeStartsAtRecordedCrossingAndStopsAtLastLevelSample(){
        assertEquals(450000,ChargeWear.timeFrom80(entry(75,90,"80:150000")),0);
        assertEquals(600000,ChargeWear.timeFrom80(entry(85,90,null)),0);
        assertEquals(0,ChargeWear.timeFrom80(entry(45,65,null)),0);
        assertTrue(Double.isNaN(ChargeWear.timeFrom80(entry(79,90,"81:300000"))));
        assertTrue(Double.isNaN(ChargeWear.timeFrom80(entry(79,90,"80:999999"))));
        assertTrue(Double.isNaN(ChargeWear.timeFrom80(entry(90,89,null))));
    }
}
