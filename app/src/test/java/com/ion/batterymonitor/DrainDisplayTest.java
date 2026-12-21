package com.ion.batterymonitor;

import org.junit.Test;
import static org.junit.Assert.*;

public final class DrainDisplayTest {
    @Test public void coverageDetailsDoNotRoundPartialReadingsToFullOrZero(){
        assertEquals("<100%",DrainDisplay.coverage(99.98));
        assertEquals("<1%",DrainDisplay.coverage(.2));
        assertEquals(String.format("%.0f%%",0d),DrainDisplay.coverage(0));
        assertEquals("—",DrainDisplay.coverage(Double.NaN));
    }
    @Test public void screenEstimatesDistinguishMissingSmallAndZeroReadings(){
        java.util.Locale locale=java.util.Locale.getDefault();
        assertEquals(String.format(locale,"%.1f%%",16.0),DrainDisplay.estimatedUse(1200,7500));
        assertEquals(String.format(locale,"%.2f%%/h",0.4),DrainDisplay.estimatedRate(0.4));
        assertEquals(String.format(locale,"%.1f%%",0.0),DrainDisplay.estimatedUse(0,7500));
        assertEquals(String.format(locale,"<%.1f%%",0.1),DrainDisplay.estimatedUse(0.5,7500));
        assertEquals(String.format(locale,"<%.2f%%/h",0.01),DrainDisplay.estimatedRate(0.001));
        assertEquals("—",DrainDisplay.estimatedUse(Double.NaN,7500));
        assertEquals("—",DrainDisplay.estimatedUse(100,Double.NaN));
        assertEquals("—",DrainDisplay.estimatedUse(100,0));
        assertEquals("—",DrainDisplay.estimatedRate(Double.NaN));
    }
    @Test public void totalsShowMeasuredChargeAndItsShareOfCapacity(){
        assertEquals(DrainDisplay.estimatedPercent(4)+" · "+ReadingFormat.counterChange(200),
                DrainDisplay.amount(200,5000));
        assertEquals(ReadingFormat.counterChange(200),DrainDisplay.amount(200,Double.NaN));
        assertEquals(ReadingFormat.counterChange(0),DrainDisplay.amount(0,0));
        assertEquals("<"+ReadingFormat.counterChange(.1),DrainDisplay.amount(.01,Double.NaN));
        assertEquals("—",DrainDisplay.amount(Double.NaN,5000));
        assertEquals("—",DrainDisplay.amount(-1,5000));
    }
    @Test public void sharesUseOnlyExplicitDenominator(){
        assertEquals(25,DrainDisplay.share(50,200),0);
        assertEquals(0,DrainDisplay.share(0,200),0);
        assertEquals(100,DrainDisplay.share(200,200),0);
    }
    @Test public void unavailableDenominatorsDoNotInventPercentages(){
        assertTrue(Double.isNaN(DrainDisplay.share(10,0)));
        assertTrue(Double.isNaN(DrainDisplay.share(10,Double.NaN)));
        assertTrue(Double.isNaN(DrainDisplay.share(Double.NaN,200)));
        assertTrue(Double.isNaN(DrainDisplay.share(-1,200)));
        assertEquals("—",DrainDisplay.format(10,0,true));
    }
}
