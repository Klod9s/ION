package com.ion.batterymonitor;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.util.function.Consumer;

/** Main-thread cache of explicitly requested root snapshots. No resident worker or periodic reads. */
final class RootSnapshots {
    static final class Result {
        final BatteryReport report;
        final long time;
        final String error;
        Result(BatteryReport report,long time,String error){this.report=report;this.time=time;this.error=error;}
    }
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static Result cached,hardware;
    private static boolean busy;
    private static long cachedElapsed=-1,hardwareElapsed=-1;
    static boolean fresh(){return cached!=null&&cachedElapsed>=0&&android.os.SystemClock.elapsedRealtime()-cachedElapsed<300000;}
    private static int epoch;
    private RootSnapshots(){}
    static Result cached(){return cached;}
    static Result hardware(){return hardware;}
    static boolean hardwareFresh(){return hardware!=null&&hardwareElapsed>=0&&android.os.SystemClock.elapsedRealtime()-hardwareElapsed<300000;}
    static void clear(){cached=null;hardware=null;cachedElapsed=hardwareElapsed=-1;epoch++;}
    static void read(Context context,Consumer<Result> callback){read(context,callback,false);}
    static void readHardware(Context context,Consumer<Result> callback){read(context,callback,true);}
    private static void read(Context context,Consumer<Result> callback,boolean hardwareOnly){
        Context app=context.getApplicationContext();
        if(!AccessMode.root(app)){callback.accept(new Result(null,0,"Root mode is off."));return;}
        if(busy){callback.accept(new Result(null,0,"Another root read is running."));return;}
        busy=true;
        int ticket=epoch;
        new Thread(()->{
            Result result;
            try{result=new Result(BatteryReport.parse(hardwareOnly?ProbeCommand.readHardware():ProbeCommand.read(),true),System.currentTimeMillis(),null);}
            catch(Exception | LinkageError failure){result=new Result(null,0,"Root read unavailable. Check authorization.");}
            Result finished=result;
            MAIN.post(()->{
                busy=false;
                if(ticket!=epoch||!AccessMode.root(app)){callback.accept(new Result(null,0,"Access mode changed."));return;}
                if(finished.report!=null){
                    long now=android.os.SystemClock.elapsedRealtime();
                    if(!hardwareOnly){cached=finished;cachedElapsed=now;}
                    if(hardwareOnly||!finished.report.sensors.isEmpty()){hardware=finished;hardwareElapsed=now;}
                }
                callback.accept(finished);
            });
        },"IonRootSnapshot").start();
    }
}
