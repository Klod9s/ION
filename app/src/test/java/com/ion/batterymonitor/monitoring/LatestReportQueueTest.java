package com.ion.batterymonitor.monitoring;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;

public final class LatestReportQueueTest {
    @Test public void runningReportCompletesAndNewestQueuedReportWins() throws Exception {
        LatestReportQueue queue=new LatestReportQueue();
        CountDownLatch running=new CountDownLatch(1),release=new CountDownLatch(1),done=new CountDownLatch(1);
        AtomicBoolean oldRan=new AtomicBoolean();AtomicInteger discarded=new AtomicInteger();
        queue.submit(()->{
            running.countDown();
            try{release.await();}catch(InterruptedException e){Thread.currentThread().interrupt();}
        },()->{});
        try{
            assertTrue(running.await(3,TimeUnit.SECONDS));
            queue.submit(()->oldRan.set(true),discarded::incrementAndGet);
            queue.submit(done::countDown,()->{});
            assertEquals(1,discarded.get());
        }finally{release.countDown();}
        assertTrue(done.await(3,TimeUnit.SECONDS));
        assertFalse(oldRan.get());
    }
}
