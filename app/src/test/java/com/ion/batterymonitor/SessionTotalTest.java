package com.ion.batterymonitor;

import org.junit.Test;
import static org.junit.Assert.*;

public final class SessionTotalTest {
    @Test public void validCountersTakePriorityForBothDirections(){
        SessionTotal used=new SessionTotal(false,17-45,-1580,false);
        assertEquals("Total used",used.label);
        assertEquals(DrainDisplay.percent(28)+"\n"+ReadingFormat.counterChange(1580),used.value(6000));
        SessionTotal gained=new SessionTotal(true,80-20,3420,false);
        assertEquals("Total gained",gained.label);
        assertEquals(DrainDisplay.percent(60)+"\n"+ReadingFormat.counterChange(3420),gained.value(6000));
    }

    @Test public void honorMissingEndpointUsesExplicitEstimateOnlyWithCapacity(){
        SessionTotal total=new SessionTotal(false,-28,Double.NaN,false);
        assertEquals(DrainDisplay.percent(28),total.value(Double.NaN));
        double gauge=HardwareHealth.gaugeMah(2591000,45);
        assertEquals(DrainDisplay.percent(28)+"\nEst. "+ReadingFormat.counterChange(1612.2),total.value(gauge));
    }

    @Test public void flatMissingAndReversedReadingsKeepTheirMeaning(){
        assertEquals(DrainDisplay.percent(0),new SessionTotal(true,0,Double.NaN,false).value(6000));
        assertEquals(ReadingFormat.counterChange(17),new SessionTotal(false,Double.NaN,-17,false).value(6000));
        SessionTotal reversed=new SessionTotal(true,-2,10,true);
        assertEquals("Total used (partial)",reversed.label);
        assertEquals(DrainDisplay.percent(2),reversed.value(Double.NaN));
        assertEquals("—",new SessionTotal(false,Double.NaN,Double.NaN,false).value(6000));
    }
}
