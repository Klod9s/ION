package com.ion.batterymonitor.monitoring;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** One running and one pending report. A newer request displaces only a queued request. */
final class LatestReportQueue {
    private final ThreadPoolExecutor executor=new ThreadPoolExecutor(0,1,10,TimeUnit.SECONDS,new ArrayBlockingQueue<>(1));
    private static final class Job implements Runnable {
        final Runnable work,discard;
        Job(Runnable work,Runnable discard){this.work=work;this.discard=discard;}
        public void run(){work.run();}
    }
    synchronized void submit(Runnable work,Runnable discarded){
        Job job=new Job(work,discarded);
        try{executor.execute(job);}
        catch(RejectedExecutionException full){
            Runnable older=executor.getQueue().poll();
            if(older instanceof Job)((Job)older).discard.run();
            try{executor.execute(job);}catch(RejectedExecutionException unavailable){discarded.run();}
        }
    }
}
