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
    private static final class Request {
        final Context app;final boolean hardwareOnly;final int epoch;
        final java.util.List<Consumer<Result>> callbacks=new java.util.ArrayList<>();
        Request(Context app,boolean hardwareOnly,int epoch){this.app=app;this.hardwareOnly=hardwareOnly;this.epoch=epoch;}
    }
    private static Request running;
    private static final java.util.ArrayDeque<Request> queue=new java.util.ArrayDeque<>();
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
        if(running!=null&&running.epoch==epoch&&running.hardwareOnly==hardwareOnly){
            if(running.callbacks.size()<16){running.callbacks.add(callback);return;}
        }
        for(Request pending:queue){
            if(pending.epoch==epoch&&pending.hardwareOnly==hardwareOnly&&pending.callbacks.size()<16){
                pending.callbacks.add(callback);return;
            }
        }
        if(queue.size()>=4){callback.accept(new Result(null,0,"Too many root requests."));return;}
        Request request=new Request(app,hardwareOnly,epoch);request.callbacks.add(callback);queue.add(request);next();
    }
    private static void next(){
        if(running!=null)return;
        while(running==null&&!queue.isEmpty()){
            Request request=queue.remove();
            if(request.epoch!=epoch||!AccessMode.root(request.app)){
                deliver(request,new Result(null,0,"Access mode changed."));continue;
            }
            running=request;
            new Thread(()->{
                Result result;
                try{result=new Result(BatteryReport.parse(request.hardwareOnly?ProbeCommand.readHardware():ProbeCommand.read(),true),System.currentTimeMillis(),null);}
                catch(Exception | LinkageError failure){result=new Result(null,0,"Root read unavailable. Check authorization.");}
                Result finished=result;MAIN.post(()->complete(request,finished));
            },"IonRootSnapshot").start();
            return;
        }
    }
    private static void complete(Request request,Result result){
        if(running!=request)return;
        if(request.epoch!=epoch||!AccessMode.root(request.app))result=new Result(null,0,"Access mode changed.");
        else if(result.report!=null){
            long now=android.os.SystemClock.elapsedRealtime();
            if(!request.hardwareOnly){cached=result;cachedElapsed=now;}
            if(request.hardwareOnly||!result.report.sensors.isEmpty()){hardware=result;hardwareElapsed=now;}
        }
        // Release the completed request before callbacks; next() guards re-entrant requests.
        java.util.List<Consumer<Result>> callbacks=new java.util.ArrayList<>(request.callbacks);
        request.callbacks.clear();running=null;
        for(Consumer<Result> callback:callbacks){
            try{callback.accept(request.epoch==epoch&&AccessMode.root(request.app)?result:new Result(null,0,"Access mode changed."));}catch(RuntimeException failure){android.util.Log.w("IonRootSnapshot","Callback failed",failure);}
        }
        next();
    }
    private static void deliver(Request request,Result result){
        for(Consumer<Result> callback:request.callbacks){
            try{callback.accept(result);}catch(RuntimeException failure){android.util.Log.w("IonRootSnapshot","Callback failed",failure);}
        }
    }
}
