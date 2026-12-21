package com.ion.batterymonitor.monitoring;

import com.ion.batterymonitor.telemetry.BatterySnapshot;
import org.junit.Test;
import static org.junit.Assert.*;

public final class WidgetUpdatesTest {
    private static BatterySnapshot sample(long time,double level,String status,int plug){
        return new BatterySnapshot(time,0,0,level,500,4,30,status,"test","µA · Manual",plug);
    }
    @Test public void normalSamplesAreBoundedAndForcedUpdatesAreImmediate(){
        WidgetUpdates gate=new WidgetUpdates();
        assertTrue(gate.accept(sample(0,50,"Discharging",0),false));
        assertFalse(gate.accept(sample(14999,50,"Discharging",0),false));
        assertTrue(gate.accept(sample(15000,50,"Discharging",0),false));
        assertTrue(gate.accept(sample(15200,50,"Discharging",0),true));
        assertFalse(gate.accept(sample(30000,50,"Discharging",0),false));
        assertTrue(gate.accept(sample(30200,50,"Discharging",0),false));
    }
    @Test public void levelStatusAndCableChangesBypassThrottle(){
        WidgetUpdates gate=new WidgetUpdates();
        assertTrue(gate.accept(sample(0,99,"Charging",1),false));
        assertTrue(gate.accept(sample(1,100,"Charging",1),false));
        assertTrue(gate.accept(sample(2,100,"Full",1),false));
        assertTrue(gate.accept(sample(3,100,"Full",0),false));
        assertTrue(gate.accept(sample(4,Double.NaN,"Full",0),false));
        assertFalse(gate.accept(sample(5,Double.NaN,"Full",0),false));
        assertTrue(gate.accept(sample(6,100,"Full",0),false));
    }
    @Test public void mergeNearbyWakeUnlockAndTickButKeepBatteryChanges(){
        WidgetUpdates gate=new WidgetUpdates();
        assertTrue(gate.needsSnapshot(20,false));
        assertTrue(gate.accept(sample(21,50,"Charging",1),true));
        assertFalse(gate.needsSnapshot(22,false));
        assertTrue(gate.needsSnapshot(22,true));
        assertTrue(gate.needsSnapshot(3021,false));
        assertTrue(gate.needsSnapshot(60000,false));
    }
}
