package com.ion.batterymonitor;

import java.util.HashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public final class HardwareHealthTest {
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
