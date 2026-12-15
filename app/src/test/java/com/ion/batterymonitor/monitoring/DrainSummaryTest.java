package com.ion.batterymonitor.monitoring;

import org.junit.Test;
import static org.junit.Assert.*;

public final class DrainSummaryTest {
    @Test public void ratesUseCoveredTimeInsteadOfAveragingSessionAverages() {
        DrainSummary report = new DrainSummary();
        report.add(3600000,80,70,3600000,0,3600000,0,300,0,3600000,0);
        report.add(7200000,60,55,1800000,5400000,1800000,3600000,75,30,1800000,5400000);
        assertEquals(5,report.levelRate(),0);
        assertEquals(250,report.screenRate(true),0);
        assertEquals(30,report.screenRate(false),0);
    }
    @Test public void unknownChargeAndReverseDriftAreExcluded() {
        DrainSummary report = new DrainSummary();
        report.add(3600000,60,65,3600000,0,3600000,0,Double.NaN,0,3600000,0);
        assertTrue(Double.isNaN(report.levelRate()));
        assertTrue(Double.isNaN(report.screenRate(true)));
        assertTrue(Double.isNaN(report.screenRate(false)));
        report.add(3600000,65,60,0,3600000,0,3600000,0,0,0,3600000);
        assertEquals(5,report.levelRate(),0);
        assertEquals(0,report.screenRate(false),0);
    }
}
