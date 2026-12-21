package com.ion.batterymonitor.monitoring;

import org.junit.Test;
import static org.junit.Assert.*;

public final class DrainWatchTest {
    private static final long W=DrainWatch.WINDOW;
    private DrainWatch baseline(int n){
        DrainWatch watch=new DrainWatch();
        for(int i=0;i<n;i++){
            watch.learn(true,W,W,i==0?500:200); // median 400 mA, one outlier
            watch.learn(false,W,W,10); // 20 mA
        }
        assertFalse(watch.evaluate(0,90,0,0,0,0));
        return watch;
    }
    @Test public void mixedUseIsWeightedByScreenTimeAndAlertIsLatchedAfterDelivery(){
        DrainWatch w=baseline(3);
        assertFalse(w.evaluate(W-1,84,W/2,W/2-1,200,10));
        assertTrue(w.evaluate(W,84,W/2,W/2,200,10));
        assertEquals(420,w.actualMa,0);
        assertEquals(210,w.usualMa,0);
        // Denied notifications may retry on the next complete window.
        assertTrue(w.evaluate(2*W,78,W,W,400,20));
        w.delivered();
        assertFalse(w.evaluate(3*W,70,2*W,W,900,20));
    }
    @Test public void inadequateOrUnmatchedHistoryNeverTriggers(){
        DrainWatch w=baseline(2);
        w.learn(true,W,W/2,100);
        w.learn(true,W,W,Double.NaN);
        w.learn(true,W,W,0);
        w.learn(true,10000,10000,1);
        assertEquals(2,w.count(true));
        assertFalse(w.evaluate(W,70,W,0,700,0));
        w.learn(true,W,W,200);
        assertFalse(w.evaluate(2*W,60,W+W/2,W/2,1200,50));
    }
    @Test public void screenOffNeedsRealDropAboveBothFloors(){
        DrainWatch w=baseline(3);
        assertFalse(w.evaluate(W,88,0,W,0,25));
        assertFalse(w.evaluate(2*W,87,0,2*W,0,75));
        assertTrue(w.evaluate(3*W,84,0,3*W,0,135));
    }
    @Test public void gapsAndCounterResetsAreExcluded(){
        DrainWatch w=baseline(3);
        assertFalse(w.evaluate(W,80,W/2,0,500,0));
        assertFalse(w.evaluate(2*W,70,W,0,450,0));
        assertFalse(w.evaluate(3*W,Double.NaN,2*W,0,975,0));
        assertFalse(w.evaluate(4*W,60,3*W,0,1500,0));
        assertFalse(w.evaluate(5*W,62,4*W,0,2100,0));
        assertFalse(w.evaluate(6*W,50,5*W,0,2499,0));
        assertTrue(w.evaluate(7*W,40,6*W,0,2900,0));
    }
    @Test public void countsAreBounded(){
        DrainWatch w=baseline(45);
        assertEquals(DrainWatch.LIMIT,w.count(false));
    }
}
