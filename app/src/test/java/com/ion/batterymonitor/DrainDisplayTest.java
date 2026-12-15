package com.ion.batterymonitor;

import org.junit.Test;
import static org.junit.Assert.*;

public final class DrainDisplayTest {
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
