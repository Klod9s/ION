package com.ion.batterymonitor.monitoring;

import org.junit.Test;
import static org.junit.Assert.*;

public final class AlertPolicyTest {
    @Test public void highAlertRearmsOnlyAfterHysteresisOrUnplug(){
        AlertPolicy p=new AlertPolicy();
        assertEquals(0,p.evaluate(79,30,true,80,20,45));
        assertEquals(AlertPolicy.HIGH,p.evaluate(80,30,true,80,20,45));
        assertEquals(0,p.evaluate(79,30,true,80,20,45));
        assertEquals(0,p.evaluate(80,30,true,80,20,45));
        assertEquals(0,p.evaluate(77,30,true,80,20,45));
        assertEquals(AlertPolicy.HIGH,p.evaluate(80,30,true,80,20,45));
        assertEquals(0,p.evaluate(80,30,false,80,20,45));
        assertEquals(AlertPolicy.HIGH,p.evaluate(80,30,true,80,20,45));
    }
    @Test public void lowAndHotAreIndependentAndMissingValuesDoNotTrigger(){
        AlertPolicy p=new AlertPolicy();
        assertEquals(0,p.evaluate(Double.NaN,Double.NaN,false,80,20,45));
        assertEquals(AlertPolicy.LOW|AlertPolicy.HOT,p.evaluate(19,46,false,80,20,45));
        assertEquals(0,p.evaluate(18,47,false,80,20,45));
        assertEquals(0,p.evaluate(24,43,false,80,20,45));
        assertEquals(AlertPolicy.LOW,p.evaluate(20,44,false,80,20,45));
        assertEquals(AlertPolicy.HOT,p.evaluate(20,45,false,80,20,45));
    }
    @Test public void changingOneThresholdDoesNotRearmOtherAlerts(){
        AlertPolicy p=new AlertPolicy();
        assertEquals(AlertPolicy.HIGH|AlertPolicy.HOT,p.evaluate(80,46,true,80,20,45));
        p.reset(AlertPolicy.LOW);
        assertEquals(0,p.evaluate(80,46,true,80,25,45));
        p.reset(AlertPolicy.HIGH);
        assertEquals(AlertPolicy.HIGH,p.evaluate(80,46,true,75,25,45));
        assertEquals(0,p.evaluate(80,46,true,75,25,45));
    }
    @Test public void disabledAlertsDoNotTrigger(){
        assertEquals(0,new AlertPolicy().evaluate(100,60,true,0,0,0));
    }
    @Test public void batteryModesKeepIdleStatesSeparate(){
        assertEquals("Full",SessionMode.of("Full"));
        assertEquals("Not charging",SessionMode.of("Not charging"));
        assertEquals("Unknown",SessionMode.of(null));
        assertEquals(0,SessionMode.direction("Full"));
        assertEquals(0,SessionMode.direction("Not charging"));
        assertEquals(1,SessionMode.direction("Charging"));
        assertEquals(-1,SessionMode.direction("Discharging"));
    }
}
