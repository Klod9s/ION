package com.ion.batterymonitor;

import java.util.Locale;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class ReadingFormatTest {
    @Test public void chargeAndDischargeKeepDirection() {
        assertEquals(String.format(Locale.getDefault(), "%.2f W", 12.5), ReadingFormat.power(12.5));
        assertEquals(String.format(Locale.getDefault(), "%.1f mA", 800.0), ReadingFormat.current(800));
        assertEquals(String.format(Locale.getDefault(), "%.2f W", -1.5), ReadingFormat.power(-1.5));
        assertEquals(String.format(Locale.getDefault(), "%.1f mA", -550.0), ReadingFormat.current(-550));
        assertEquals(String.format(Locale.getDefault(), "%.2f W", 0.0), ReadingFormat.power(-0.0));
        assertEquals("—", ReadingFormat.power(Double.NaN));
    }

    @Test public void voltageUsesVoltsAndPreservesMillivoltPrecision() {
        for (double v : new double[] { 4.121, 4.0, 3.905 }) {
            assertEquals(String.format(Locale.getDefault(), "%.3f V", v), ReadingFormat.voltage(v));
        }
        assertEquals("—", ReadingFormat.voltage(Double.NaN));
    }

    @Test public void sessionChangesFollowTheSameConvention() {
        for (double v : new double[] { 7.5, -7.5, 0 }) {
            assertEquals(String.format(Locale.getDefault(), "%.1f mAh", v), ReadingFormat.counterChange(v));
            assertEquals(String.format(Locale.getDefault(), "%.2f%%/h", v), ReadingFormat.levelRate(v));
        }
    }

    @Test public void durationFitsCardsAndSeparatesMissingFromZero() {
        assertEquals("—", ReadingFormat.time(Double.NaN));
        assertEquals("—", ReadingFormat.time(-1));
        assertEquals("0 min", ReadingFormat.time(0));
        assertEquals("59 s", ReadingFormat.time(59999));
        assertEquals("1 min", ReadingFormat.time(60000));
        assertEquals("1h", ReadingFormat.time(3600000));
        assertEquals("27h 5m", ReadingFormat.time(97500000));
    }
}
