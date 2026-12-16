package com.ion.batterymonitor;

import org.junit.Test;
import static org.junit.Assert.*;

public final class LogoMotionTest {
    @Test public void glowPeaksWhenSweepEndsAndLoopsSmoothly() {
        assertEquals(3, LogoMotion.glowAlpha(0));
        assertEquals(255, LogoMotion.glowAlpha(2600));
        assertEquals(LogoMotion.glowAlpha(0), LogoMotion.glowAlpha(5200));
        for (int t = 0; t < 2600; t += 20) {
            assertTrue(LogoMotion.glowAlpha(t) <= LogoMotion.glowAlpha(t + 20));
            assertEquals(LogoMotion.glowAlpha(t), LogoMotion.glowAlpha(5200 - t));
        }
    }

    @Test public void sweepClearsTheCornersAndCentersOnBothHeaderSizes() {
        for (int w : new int[]{96, 190}) {
            float h = Math.round(w * .41f);
            float overhang = Math.abs(LogoMotion.SKEW) * h / 2;
            float band = LogoMotion.BAND_WIDTH * w;
            assertEquals(0, LogoMotion.bandLeft(0, w, h) + band + overhang, .001);
            assertEquals(w / 2f, LogoMotion.bandLeft(1300, w, h) + band / 2, .001);
            assertEquals(w, LogoMotion.bandLeft(2600, w, h) - overhang, .001);
        }
    }

    @Test public void blackBackdropIsTransparentAndOnlyGoldBreathes() {
        int[] metal = {0xff000000, 0xff050505, 0xff909090, 0xffffdf31};
        int[] glow = new int[metal.length];
        LogoMotion.split(metal, glow);
        for (int i = 0; i < 2; i++) {
            assertEquals(0, metal[i] >>> 24);
            assertEquals(0, glow[i] >>> 24);
        }
        assertEquals(0xff909090, metal[2]);
        assertEquals(0, glow[2] >>> 24);
        assertEquals(255, metal[3] >>> 24);
        assertTrue((glow[3] >>> 24) > 0);
        assertTrue(((glow[3] >>> 8) & 255) > ((metal[3] >>> 8) & 255));
        assertTrue(((glow[3] >>> 8) & 255) > (glow[3] & 255));
    }
}
