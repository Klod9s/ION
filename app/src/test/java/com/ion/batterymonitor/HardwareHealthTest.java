package com.ion.batterymonitor;

import com.ion.batterymonitor.telemetry.ChargeCounter;
import java.io.BufferedReader;
import java.io.StringReader;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public final class HardwareHealthTest {
    @Test public void onlyFactoryRatingIsReadFromSupplyProperties() throws Exception {
        String properties="POWER_SUPPLY_CHARGE_COUNTER=5368000\nPOWER_SUPPLY_CHARGE_FULL=5772000\n";
        assertEquals(0,HardwareHealth.readDesign(new BufferedReader(new StringReader(properties)),true));
        assertEquals(6000,HardwareHealth.readDesign(new BufferedReader(new StringReader(
                properties+"POWER_SUPPLY_CHARGE_FULL_DESIGN=6000000\n")),true));
        assertEquals(6000,HardwareHealth.readDesign(new BufferedReader(new StringReader("6000\n")),false));
    }
    @Test public void gaugeEstimateUsesNormalizedRemainingChargeAndRejectsWeakEvidence(){
        for(long raw:new long[]{5368,5368000}){
            long q=ChargeCounter.microampHours(raw,93,ChargeCounter.Unit.UNKNOWN);
            assertEquals(5772.04,HardwareHealth.gaugeMah(q,93),.01);
        }
        assertEquals(5000,HardwareHealth.gaugeMah(1000000,20),0);
        for(double level:new double[]{0,19,101,Double.NaN})
            assertTrue(Double.isNaN(HardwareHealth.gaugeMah(1000000,level)));
        for(long q:new long[]{Long.MIN_VALUE,0,10000,40000000})
            assertTrue(Double.isNaN(HardwareHealth.gaugeMah(q,93)));
    }
    @Test public void noRootOrMissingSensorsStayUnavailable(){
        HardwareHealth h=HardwareHealth.from(null);
        assertTrue(Double.isNaN(h.full));assertTrue(Double.isNaN(h.design));
        assertTrue(Double.isNaN(h.cycles));assertTrue(Double.isNaN(h.retention));
    }
    @Test public void completeSourceWinsAndZeroCyclesAreValid(){
        Map<String,Double> values=new HashMap<>();
        values.put("battery.charge_full",4000d);
        values.put("bms.charge_full",7200d);values.put("bms.charge_full_design",7500d);values.put("bms.cycle_count",0d);
        HardwareHealth h=HardwareHealth.from(values);
        assertEquals("bms",h.source);assertEquals(7200,h.full,0);assertEquals(96,h.retention,.001);assertEquals(0,h.cycles,0);
    }
    @Test public void neverCombineDifferentCapacitySources(){
        Map<String,Double> values=new HashMap<>();
        values.put("battery.charge_full",4000d);values.put("bms.charge_full_design",7500d);
        HardwareHealth h=HardwareHealth.from(values);
        assertTrue(Double.isNaN(h.retention));assertTrue(Double.isNaN(h.design));
    }
}
