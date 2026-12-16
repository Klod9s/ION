package com.ion.batterymonitor;

import com.ion.batterymonitor.telemetry.BatterySnapshot;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.ion.batterymonitor.CellCapacity.Mode.*;

public class CellCapacityTest {
    @Test public void corroboratedSeriesPack(){
        CellCapacity c=CellCapacity.resolve(AUTO,8100,2500,5000,0,2390);
        assertTrue(c.series);
        assertEquals(5000,c.designMah);
        assertEquals(2500,c.counterDesign());
        assertEquals(4800,c.capacity(2400),0);
        assertEquals(96,100*c.capacity(2400)/c.designMah,0);
        assertEquals(4700,c.full(2350,2500),0);
        assertEquals(4700,c.full(4700,5000),0);
    }
    @Test public void voltageAloneIsInsufficient(){
        assertFalse(CellCapacity.resolve(AUTO,8200,5000,5000,0,4900).series);
        assertFalse(CellCapacity.resolve(AUTO,4000,2500,5000,0,2400).series);
        assertFalse(CellCapacity.resolve(AUTO,0,2500,5000,0,2400).series);
        assertFalse(CellCapacity.resolve(AUTO,8200,2500,0,0,2400).series);
        assertFalse(CellCapacity.resolve(AUTO,11500,2500,5000,0,2400).series);
    }
    @Test public void normalizedCountersStayNative(){
        CellCapacity c=CellCapacity.resolve(AUTO,8300,2500,5000,0,4800);
        assertEquals(5000,c.counterDesign());
        assertEquals(2450,c.capacity(2450),0);
        assertEquals(4800,c.capacity(4800),0);
        assertEquals(4800,CellCapacity.resolve(DUAL,4100,5000,5000,5000,4800).capacity(4800),0);
        assertEquals(4800,CellCapacity.resolve(DUAL,4100,0,5000,5000,Double.NaN).capacity(4800),0);
    }
    @Test public void manualModesAndUnknownReadings(){
        CellCapacity c=CellCapacity.resolve(DUAL,4100,0,0,5000,Double.NaN);
        assertEquals(4800,c.capacity(2400),0);
        assertEquals(2500,c.counterDesign());
        assertTrue(Double.isNaN(c.capacity(Double.NaN)));
        assertEquals(5000,CellCapacity.resolve(DUAL,0,2500,0,5000,2400).designMah);
        CellCapacity single=CellCapacity.resolve(SINGLE,8200,2500,5000,5100,2400);
        assertEquals(5100,single.designMah);
        assertEquals(2400,single.capacity(2400),0);
        assertEquals(0,CellCapacity.resolve(AUTO,0,0,0,0,Double.NaN).designMah);
    }
    @Test public void loneDriverRatingIsNotDoubled(){
        CellCapacity c=CellCapacity.resolve(DUAL,8100,5000,0,0,4800);
        assertEquals(5000,c.designMah);
        assertEquals(5000,c.counterDesign());
        assertEquals(4800,c.full(4800,5000),0);
        assertEquals(4800,c.capacity(4800),0);
        assertEquals(2500,CellCapacity.resolve(DUAL,8100,2500,0,0,2400).designMah);
    }
    @Test public void matchingRatedValuesWithMissingGaugeKeepNativeUnits(){
        CellCapacity c=CellCapacity.resolve(DUAL,8200,5000,0,5000,Double.NaN);
        assertEquals(5000,c.counterDesign());
        assertEquals(3100,c.capacity(3100),0);
        CellCapacity split=CellCapacity.resolve(DUAL,4100,2500,0,5000,Double.NaN);
        assertEquals(2500,split.counterDesign());
        assertEquals(4800,split.capacity(2400),0);
    }
    @Test public void equivalentCurrentAndVoltageGiveSameSignedPower(){
        BatterySnapshot pack=new BatterySnapshot(0,0,0,50,-1000,8,25,"Discharging","","");
        BatterySnapshot normalized=new BatterySnapshot(0,0,0,50,-2000,4,25,"Discharging","","");
        assertEquals(-8,pack.watts,0);
        assertEquals(pack.watts,normalized.watts,0);
    }
}
