package com.ion.batterymonitor.monitoring;

import org.junit.Test;
import static org.junit.Assert.*;

public final class HealthReportTest {
    @Test public void emptyHistoryIsNotZeroCapacity(){
        HealthReport r=new HealthReport(5000,new double[0]);
        assertEquals(0,r.count);assertTrue(Double.isNaN(r.median));assertTrue(Double.isNaN(r.retention));
    }
    @Test public void medianAndRangePreserveNewestFirst(){
        double[] source={4900,5000,4800,5100,4950};
        HealthReport r=new HealthReport(5000,source);
        source[0]=1;
        assertEquals(4900,r.estimate(0),0);assertEquals(4950,r.median,0);
        assertEquals(4800,r.min,0);assertEquals(5100,r.max,0);assertEquals(99,r.retention,0);
        assertEquals("Consistent estimates",r.confidence);
    }
    @Test public void missingDesignCapacityDoesNotHideMeasuredEstimate(){
        HealthReport r=new HealthReport(0,new double[]{4900});
        assertEquals(4900,r.median,0);assertTrue(Double.isNaN(r.retention));
        assertEquals("Preliminary",r.confidence);
    }
    @Test public void highSpreadHasLimitedConfidence(){
        HealthReport r=new HealthReport(5000,new double[]{4000,5000,6000,5000,5000});
        assertEquals("Limited confidence",r.confidence);
    }
}
