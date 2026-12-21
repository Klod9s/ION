package com.ion.batterymonitor;

import org.junit.Test;
import static org.junit.Assert.*;

public final class MonitorCapacityTest {
    @Test public void lateGaugeRefreshesDualCellScaleAndRejectsStaleLookup(){
        MonitorCapacity cache=new MonitorCapacity();
        double low=HardwareHealth.gaugeMah(1140000,19);
        CellCapacity before=CellCapacity.resolve(CellCapacity.Mode.DUAL,8200,0,0,6000,low);
        int first=cache.begin(1,0,low,before.counterDesign());
        assertEquals(3000,cache.value(),0);
        assertFalse(cache.needsLookup(1,0,low));

        double gauge=HardwareHealth.gaugeMah(1200000,20);
        assertTrue(cache.needsLookup(1,0,gauge));
        CellCapacity after=CellCapacity.resolve(CellCapacity.Mode.DUAL,8200,0,0,6000,gauge);
        int second=cache.begin(1,0,gauge,after.counterDesign());
        assertFalse(cache.complete(first,3000));
        assertEquals(1,DrainDisplay.share(60,cache.value()),0);
        assertTrue(cache.complete(second,6000));
        assertFalse(cache.usesGauge());
        assertFalse(cache.needsLookup(1,0,gauge));
        assertEquals(6000,cache.value(),0);
    }

    @Test public void gaugeFallbackAllowsHistoryToQualifyAndResetCancelsPendingResults(){
        MonitorCapacity cache=new MonitorCapacity();
        int initial=cache.begin(-1,0,5772,0);
        assertTrue(cache.complete(initial,Double.NaN));
        assertTrue(cache.usesGauge());
        assertEquals(5772,cache.value(),0);
        assertFalse(cache.needsLookup(-1,0,5772));
        assertTrue(cache.needsLookup(-1,1,5772));
        int history=cache.begin(-1,1,5772,0);
        assertTrue(cache.complete(history,5700));
        assertFalse(cache.usesGauge());
        assertEquals(5700,cache.value(),0);
        assertTrue(cache.needsLookup(1,0,5772));
        int pending=cache.begin(1,0,5772,6000);
        cache.reset();
        assertFalse(cache.complete(pending,5700));
        assertTrue(Double.isNaN(cache.value()));
        assertTrue(cache.needsLookup(1,0,5772));
    }
}
