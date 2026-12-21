package com.ion.batterymonitor;

import java.util.Locale;
import org.junit.Test;
import static org.junit.Assert.*;

public final class TimeSplitTest {
    private String pct(int n){return String.format(Locale.getDefault(),"%d%%",n);}
    @Test public void sharesUseTheWholeSessionAndKeepUnknownTime(){
        TimeSplit split=new TimeSplit(1000,200,700);
        assertEquals(pct(20),split.left);
        assertEquals(pct(70),split.right);
        assertEquals(pct(10),split.gap);
        assertEquals(100,split.unknown,0);
        TimeSplit allUnknown=new TimeSplit(60000,0,0);
        assertEquals(pct(100),allUnknown.gap);
    }
    @Test public void coverageRoundsTogetherAndKeepsTinyGapsVisible(){
        TimeSplit half=new TimeSplit(200,101,99);
        assertEquals(pct(51),half.left);
        assertEquals(pct(49),half.right);
        assertEquals("",half.gap);
        TimeSplit almost=new TimeSplit(10000,9999,1);
        assertEquals(">99%",almost.left);
        assertEquals("<1%",almost.right);
        assertEquals(pct(100),new TimeSplit(100,100,0).left);
        assertEquals(pct(0),new TimeSplit(100,100,0).right);
    }
    @Test public void overnightSleepShareKeepsTheAwakeRemainderVisible(){
        TimeSplit overnight=new TimeSplit(31017678,30880911,136767);
        assertEquals(">99%",TimeSplit.percent(100.0*30880911/31017678));
        assertEquals(">99%",overnight.left);
        assertEquals("<1%",overnight.right);
        assertEquals(pct(99),TimeSplit.percent(99.49));
        assertEquals(">99%",TimeSplit.percent(99.5));
        assertEquals(pct(100),TimeSplit.percent(100));
        assertEquals("<1%",TimeSplit.percent(.49));
        assertEquals(pct(0),TimeSplit.percent(0));
        assertEquals("—",TimeSplit.percent(Double.NaN));
    }
    @Test public void halfPointRoundingAgreesWithStandaloneSleepLabels(){
        TimeSplit split=new TimeSplit(200,29,171);
        assertEquals(pct(15),split.left);
        assertEquals(TimeSplit.percent(14.5),split.left);
        assertEquals(pct(85),split.right);
    }
    @Test public void absentOrImpossibleDurationsAreNotZeroPercent(){
        assertEquals("—",new TimeSplit(0,0,0).left);
        assertEquals("—",new TimeSplit(10,8,3).right);
        assertEquals("—",new TimeSplit(10,Double.NaN,5).left);
    }
}
