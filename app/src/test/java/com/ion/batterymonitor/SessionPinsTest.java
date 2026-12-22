package com.ion.batterymonitor;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public final class SessionPinsTest {
    @Test public void orderedPinsSwitchBetweenPairAndGroup() {
        SessionPins pins=new SessionPins();
        pins.toggle("first");
        assertEquals("A",pins.badge("first"));
        assertFalse(pins.canCompare());
        pins.toggle("second");
        assertTrue(pins.canCompare());
        assertEquals("B",pins.badge("second"));
        pins.toggle("third");
        assertFalse(pins.canCompare());
        assertEquals("1",pins.badge("first"));
        assertEquals("3",pins.badge("third"));
        pins.toggle("second");
        assertTrue(pins.canCompare());
        assertEquals(Arrays.asList("first","third"),pins.snapshot());
        assertEquals("B",pins.badge("third"));
    }
    @Test public void removingDeletedPinsAndClearingPreservesOrder() {
        SessionPins pins=new SessionPins();
        pins.toggle("first");pins.toggle("second");pins.toggle("third");
        assertTrue(pins.remove(Collections.singleton("first")));
        assertEquals("A",pins.badge("second"));
        assertTrue(pins.retain(Collections.singleton("third")));
        assertEquals("A",pins.badge("third"));
        pins.clear();
        assertEquals(0,pins.size());
        assertNull(pins.badge("third"));
    }
}
