package com.ion.batterymonitor.monitoring;

import android.app.Application;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;
import com.ion.batterymonitor.telemetry.BatteryReader;
import com.ion.batterymonitor.telemetry.BatterySnapshot;
import com.ion.batterymonitor.telemetry.CurrentCalibration;
import java.util.List;
import java.util.Collections;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** One process-wide worker, one reader, one pending periodic sample. No wake locks. */
public final class MonitoringEngine {
    public static MonitoringEngine get(Context c) {
        return ((IonApplication) c.getApplicationContext()).monitoringEngine();
    }
    private final ScheduledThreadPoolExecutor worker = new ScheduledThreadPoolExecutor(1);
    // No resident reporting thread: one on-demand worker, one queued report, idle timeout.
    private final LatestReportQueue reports=new LatestReportQueue();
    private final java.util.concurrent.ThreadPoolExecutor archiveIo=new java.util.concurrent.ThreadPoolExecutor(0,1,10,TimeUnit.SECONDS,new java.util.concurrent.ArrayBlockingQueue<>(1));
    private final java.util.concurrent.atomic.AtomicBoolean archiveBusy=new java.util.concurrent.atomic.AtomicBoolean();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final PowerManager power;
    private final Application context;
    private final BatteryWidget.Publisher widget=new BatteryWidget.Publisher();
    private BatteryReader reader;
    private BatteryAlerts alerts;
    private SessionStore store;
    private ScheduledFuture<?> pending;
    private Consumer<BatterySnapshot> listener;
    private BatterySnapshot latest;
    private boolean recording;
    private volatile boolean recordingVisible;
    private long plannedDelay = -1;
    private boolean intervalValid;
    private long screenBoundary = -1;
    private volatile long projectedMinutes = -1;
    // Main thread replaces the holder on start. Queued worker samples belong to their old run.
    private static final class Run {
        volatile DashboardUsage snapshot=DashboardUsage.EMPTY;
    }
    private Run currentRun=new Run();
    private Run workerRun;
    public DashboardUsage dashboard(){return currentRun.snapshot;}

    public long projectedMinutes() { return recordingVisible ? projectedMinutes : -1; }
    private volatile long recordingGeneration;
    private long activeGeneration;
    private final java.util.concurrent.atomic.AtomicReference<Delivery> latestDelivery=new java.util.concurrent.atomic.AtomicReference<>();
    private final java.util.concurrent.atomic.AtomicBoolean deliveryPending=new java.util.concurrent.atomic.AtomicBoolean();
    private static final class Delivery {
        final Consumer<BatterySnapshot> target;final BatterySnapshot sample;
        Delivery(Consumer<BatterySnapshot> target,BatterySnapshot sample){this.target=target;this.sample=sample;}
    }
    private final Runnable deliverLatest=new Runnable(){
        @Override public void run(){
            Delivery next=latestDelivery.getAndSet(null);
            deliveryPending.set(false);
            if(latestDelivery.get()!=null&&deliveryPending.compareAndSet(false,true))main.post(this);
            if(next!=null)next.target.accept(next.sample);
        }
    };
    private void publish(Consumer<BatterySnapshot> target,BatterySnapshot sample){
        latestDelivery.set(new Delivery(target,sample));
        if(deliveryPending.compareAndSet(false,true))main.post(deliverLatest);
    }
    MonitoringEngine(Application c) {
        context = c; power = c.getSystemService(PowerManager.class);
        worker.setRemoveOnCancelPolicy(true);
        worker.execute(() -> { reader = new BatteryReader(context); alerts = new BatteryAlerts(context); });
    }
    void refreshWidget(boolean providerRequest,boolean batteryChanged,Runnable finished){
        worker.execute(()->{
            try{
                long now=android.os.SystemClock.elapsedRealtime();
                if(providerRequest){
                    if(!widget.detect(context,recording))return;
                }else if(recording || listener!=null || power==null || !power.isInteractive()
                        || !widget.needsSnapshot(now,batteryChanged))return;
                // Widget-only samples never enter calibration windows, session accounting or alerts.
                BatterySnapshot snapshot=providerRequest && latest!=null && now-latest.elapsedMs<1000
                        ?latest:new BatteryReader(context).read();
                widget.publish(context,snapshot,true,recording);
            }catch(RuntimeException e){Log.w("IonMonitor","Widget refresh unavailable",e);}
            finally{finished.run();}
        });
    }
    private void ensureStore() {
        if (store == null) {
            SessionStore candidate = new SessionStore(context);
            try{candidate.recover();store=candidate;}catch(RuntimeException failure){
                try{candidate.close();}catch(RuntimeException close){failure.addSuppressed(close);}throw failure;
            }
        }
    }
    public boolean isRecording() { return recordingVisible; }

    // Main thread only. Service and notification actions update the switch without polling.
    private Runnable recordingObserver;
    public void observeRecording(Runnable observer) { recordingObserver=observer; }
    public void removeRecordingObserver(Runnable observer) {
        if(recordingObserver==observer)recordingObserver=null;
    }
    private void publishRecording(boolean enabled) {
        recordingVisible=enabled;
        if(!enabled)projectedMinutes=-1;
        if(recordingObserver!=null)recordingObserver.run();
    }
    public void attach(Consumer<BatterySnapshot> l) {
        worker.execute(() -> { listener = l; reschedule(true); });
    }
    public void detach(Consumer<BatterySnapshot> l) {
        worker.execute(() -> {
            if(listener!=l)return;
            listener=null;
            latestDelivery.set(null);
            // Finish an already scheduled recording interval before using the slower cadence.
            // Never cancel an event sample queued for a screen transition.
            if(!recording)reschedule(false);
        });
    }
    public void drainSettingChanged(){worker.execute(()->alerts.clearDrain());}
    public void drainHistory(java.util.function.BiConsumer<Integer,Integer> callback){
        worker.execute(()->{
            try{
                ensureStore();
                DrainWatch history=store.drainHistory();
                main.post(()->callback.accept(history.count(true),history.count(false)));
            }catch(RuntimeException e){Log.w("IonMonitor","Drain history unavailable",e);}
        });
    }
    public void chargeTargetChanged(int target){
        worker.execute(()->alerts.targetChanged(target));
    }
    public void setRecording(boolean enabled) {
        if(enabled&&!recordingVisible)currentRun=new Run();
        Run run=currentRun;
        publishRecording(enabled);
        final long generation=++recordingGeneration;
        worker.execute(() -> {
            activeGeneration=generation;
            if(!enabled){BatteryAlerts.silenceTarget(context);alerts.clearDrain();}
            if (recording == enabled) {refreshTile();return;}
            try {
                if (enabled) { intervalValid=false; workerRun=run; ensureStore(); alerts.reset(); screenBoundary=-1; }
                else if (store != null) {
                    // Capture background samples even if the Monitor tab was detached.
                    DashboardUsage last=store.dashboard();
                    if(latest!=null&&android.os.SystemClock.elapsedRealtime()-latest.elapsedMs>=500){
                        BatterySnapshot finalSample=null;
                        try{finalSample=reader.read();}catch(RuntimeException e){Log.w("IonMonitor","Final read unavailable",e);}
                        if(finalSample!=null){
                            boolean interactive=power!=null&&power.isInteractive();
                            DashboardUsage closed=store.stopWithSample(finalSample,intervalValid?plannedDelay:-1,
                                    android.os.SystemClock.uptimeMillis(),interactive,screenBoundary);
                            if(closed!=null)last=closed;
                            latest=finalSample;
                        }
                    }
                    store.finish("Stopped");
                    intervalValid=false;
                    if(last!=null)run.snapshot=last;
                    main.post(()->{
                        if(currentRun==run&&!recordingVisible&&recordingObserver!=null)recordingObserver.run();
                    });
                }
                recording = enabled;
                widget.observe(context,recording);
            } catch (RuntimeException e) { Log.e("IonMonitor","Session storage error",e); failRecording(generation); }
            refreshTile();
            reschedule(enabled);
        });
    }
    private void refreshTile(){
        try{android.service.quicksettings.TileService.requestListeningState(context,new android.content.ComponentName(context,MonitorTile.class));}
        catch(RuntimeException e){Log.w("IonMonitor","QS update unavailable",e);}
    }
    /** Worker-only cleanup. A stale failure must not stop a newer recording request. */
    private void failRecording(long generation){
        BatteryAlerts.silenceTarget(context);
        alerts.clearDrain();
        recording=false;intervalValid=false;plannedDelay=-1;screenBoundary=-1;
        widget.observe(context,false);
        if(store!=null){
            SessionStore failed=store;store=null;
            try{failed.finish("Interrupted");}catch(RuntimeException e){Log.w("IonMonitor","Finish failed",e);}
            try{failed.close();}catch(RuntimeException e){Log.w("IonMonitor","Close failed",e);}
        }
        main.post(()->{
            if(generation!=recordingGeneration)return;
            publishRecording(false);
            refreshTile();
            context.stopService(new android.content.Intent(context,BatteryMonitorService.class));
        });
    }
    public void event(long screenEventMs) { event(screenEventMs, null); }
    /** Keep screen and charger broadcasts pending until the boundary sample is stored. */
    public void event(long screenEventMs, Runnable finished) {
        worker.execute(() -> {
            try {
                if (!recording && listener == null) return;
                boolean screen = screenEventMs >= 0;
                if (screen) {
                    // Multiple transitions before a sample have no reliable split.
                    screenBoundary = screenBoundary == -1 ? screenEventMs : -2;
                    // A single prompt screen-off sample may close the previous awake interval.
                    // SessionStore validates actual elapsed/uptime and boundary before integration.
                    if(screenBoundary==-2){intervalValid=false;plannedDelay=-1;}
                    reader.pauseEvidence();
                }
                // A transition must be sampled immediately: the device can suspend
                // before a coalesced read runs, and the boundary would then be lost
                // when the screen wakes again.
                reschedule(true, screen || finished!=null);
            } finally {
                if (finished != null) finished.run();
            }
        });
    }
    public void setUnit(CurrentCalibration.Unit u) {
        worker.execute(() -> { reader.setUnit(u); intervalValid = false; plannedDelay = -1; reschedule(true); });
    }
    public void resetCalibration() {
        worker.execute(() -> { reader.reset(); intervalValid = false; plannedDelay = -1; reschedule(true); });
    }
    public void history(Consumer<List<SessionEntry>> callback) {readHistory(null,null,callback);}
    public void analysis(String first,String second,Consumer<List<SessionEntry>> callback){
        if(first==null){main.post(()->callback.accept(Collections.emptyList()));return;}
        readHistory(first,second,callback);
    }
    private void readHistory(String first,String second,Consumer<List<SessionEntry>> callback) {
        worker.execute(() -> {
            List<SessionEntry> rows;
            try { ensureStore(); rows = first==null?store.history():store.history(first,second); }
            catch (RuntimeException e) { Log.e("IonMonitor","History error",e); rows = null; }
            final List<SessionEntry> result = rows;
            main.post(() -> callback.accept(result));
        });
    }
    /** Reuse Battery usage capacity selection without reading any sensors or checkpointing a session. */
    public void monitorCapacity(int design,java.util.function.DoubleConsumer callback){
        // Monitor applies its gauge fallback at render time so history can still qualify later.
        monitorCapacity(null,design,Double.NaN,callback);
    }
    public void monitorCapacity(SessionSummary session,int design,double gaugeMah,java.util.function.DoubleConsumer callback){
        worker.execute(()->{
            double capacity=Double.NaN;
            try{
                ensureStore();
                if(session==null || store.localUsage(session)
                        || context.getSharedPreferences("ui",Context.MODE_PRIVATE).getBoolean("include_restored",false))
                    capacity=store.batteryUsage(Double.NaN,design,gaugeMah).capacity;
            }catch(RuntimeException e){Log.w("IonMonitor","Capacity unavailable",e);}
            double result=capacity;
            main.post(()->callback.accept(result));
        });
    }
    public void batteryUsage(Consumer<BatteryUsage> callback) {
        batteryUsage(-1,Double.NaN,callback);
    }
    public void batteryUsage(int designOverride,double gaugeMah,Consumer<BatteryUsage> callback) {
        worker.execute(() -> {
            try {
                ensureStore();
                int design = designOverride>=0?designOverride:context.getSharedPreferences("ui",Context.MODE_PRIVATE).getInt("design_mah",0);
                double level = latest==null ? Double.NaN : latest.percent;
                if (latest==null || android.os.SystemClock.elapsedRealtime()-latest.elapsedMs>30000) {
                    android.os.BatteryManager manager=context.getSystemService(android.os.BatteryManager.class);
                    try {
                        int current=manager==null ? -1 : manager.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY);
                        level=current>=0 && current<=100 ? current : Double.NaN;
                    } catch (RuntimeException unavailable) { level=Double.NaN; }
                }
                BatteryUsage report = store.batteryUsage(level,design,gaugeMah);
                main.post(() -> callback.accept(report));
            } catch (RuntimeException e) {
                Log.w("IonMonitor","Battery usage unavailable",e);
                main.post(() -> callback.accept(null));
            }
        });
    }
    private void report(java.util.function.Supplier<AppUsage> task,Consumer<AppUsage> callback){
        reports.submit(()->{
            AppUsage result;
            try{result=task.get();}catch(RuntimeException failure){result=AppUsage.unavailable("Usage events unavailable");}
            AppUsage value=result;main.post(()->callback.accept(value));
        },()->main.post(()->callback.accept(AppUsage.unavailable("A newer report was requested. Reopen to try again."))));
    }
    public void systemAppUsage(long start,long end,Consumer<AppUsage> callback){
        report(()->UsageHistory.readSystemWindow(context,start,end),callback);
    }
    public void appUsage(SessionSummary session, boolean day, Consumer<AppUsage> callback) {
        worker.execute(() -> {
            long now=System.currentTimeMillis();
            java.util.function.Supplier<DrainWindows> data=null;
            try{
                ensureStore();
                if(!store.localUsage(session)){
                    main.post(()->callback.accept(AppUsage.unavailable("App usage unavailable for this restored session")));return;
                }
                data=store.windowSnapshot(session,day,now);
            }catch(RuntimeException failure){
                Log.w("IonMonitor","Stored drain windows unavailable",failure);
                if(session!=null){main.post(()->callback.accept(AppUsage.unavailable("Session origin unavailable")));return;}
            }
            final java.util.function.Supplier<DrainWindows> snapshot=data;
            report(()->UsageHistory.read(context,session,day,snapshot==null?null:snapshot.get(),now),callback);
        });
    }
    public void trends(Consumer<UsageTrends> callback){
        worker.execute(()->{
            Runnable failed=()->main.post(()->callback.accept(null));
            try{
                ensureStore();
                java.util.function.Supplier<UsageTrends> source=store.trends();
                reports.submit(()->{
                    try{
                        UsageTrends result=source.get();
                        main.post(()->callback.accept(result));
                    }catch(RuntimeException e){failed.run();}
                },failed);
            }catch(RuntimeException e){failed.run();}
        });
    }
    public void health(int designMah, java.util.function.BiConsumer<HealthReport,Integer> callback) {
        worker.execute(() -> {
            HealthReport result;
            try { ensureStore(); result=store.health(designMah); }
            catch (RuntimeException e) { Log.e("IonMonitor","Health unavailable",e);result=null; }
            final HealthReport value=result;
            int cycles=reader==null ? -1 : reader.readCycleCount();
            main.post(() -> callback.accept(value,cycles));
        });
    }
    public void summaries(Consumer<List<SessionSummary>> callback) {
        worker.execute(() -> {
            List<SessionSummary> rows;
            try { ensureStore(); rows=store.summaries(); }
            catch(RuntimeException e){ Log.e("IonMonitor","Summaries unavailable",e); rows=Collections.emptyList(); }
            final List<SessionSummary> result=rows;
            main.post(()->callback.accept(result));
        });
    }
    public void finishedIds(Consumer<List<String>> callback){
        worker.execute(()->{
            try{
                ensureStore();
                List<String> ids=store.finishedIds();
                main.post(()->callback.accept(ids));
            }catch(RuntimeException e){
                Log.e("IonMonitor","Cannot read saved sessions",e);
                main.post(()->callback.accept(null));
            }
        });
    }
    public void deleteSessions(List<String> ids,Consumer<Boolean> callback){
        worker.execute(()->{
            try{
                ensureStore();
                store.deleteSessions(ids);
                main.post(()->callback.accept(true));
            }catch(RuntimeException e){
                Log.e("IonMonitor","Delete failed",e);
                main.post(()->callback.accept(false));
            }
        });
    }
    public void deleteSession(String id,Consumer<Boolean> callback){
        worker.execute(()->{
            boolean deleted=false;
            try{ensureStore();deleted=store.deleteSession(id);}catch(RuntimeException e){Log.e("IonMonitor","Delete failed",e);}
            final boolean result=deleted;main.post(()->callback.accept(result));
        });
    }
    public void archive(android.net.Uri uri,boolean restore,boolean csv,Consumer<String> callback){
        if(!archiveBusy.compareAndSet(false,true)){
            main.post(()->callback.accept("Another archive operation is running."));return;
        }
        if(restore){
            if(recordingVisible){archiveDone(callback,"Turn monitoring off before restoring.");return;}
            archiveIo.execute(()->{
                java.io.File staged=null;
                try{
                    staged=java.io.File.createTempFile("ion-restore-",".tmp",context.getCacheDir());
                    try(java.io.InputStream in=context.getContentResolver().openInputStream(uri);
                        java.io.OutputStream out=new java.io.BufferedOutputStream(new java.io.FileOutputStream(staged))){
                        if(in==null)throw new java.io.IOException("Input unavailable");
                        copyArchive(in,out);
                    }
                    java.io.File file=staged;
                    worker.execute(()->{
                        try{
                            if(recording||recordingVisible){archiveDone(callback,"Turn monitoring off before restoring.");return;}
                            ensureStore();
                            int count;
                            try(java.io.InputStream in=new java.io.BufferedInputStream(new java.io.FileInputStream(file))){count=store.restoreFrom(in);}
                            archiveDone(callback,"Imported sessions: "+count);
                        }catch(java.io.IOException|org.json.JSONException|RuntimeException e){archiveFailed(callback,e);}
                        finally{file.delete();}
                    });
                }catch(java.io.IOException|RuntimeException e){if(staged!=null)staged.delete();archiveFailed(callback,e);}
            });
        }else{
            worker.execute(()->{
                java.io.File staged=null;
                try{
                    ensureStore();
                    staged=java.io.File.createTempFile("ion-export-",".tmp",context.getCacheDir());
                    try(java.io.OutputStream out=new java.io.BufferedOutputStream(new java.io.FileOutputStream(staged))){
                        store.exportTo(out,csv);
                    }
                    java.io.File file=staged;
                    archiveIo.execute(()->{
                        try(java.io.InputStream in=new java.io.BufferedInputStream(new java.io.FileInputStream(file));
                            java.io.OutputStream out=context.getContentResolver().openOutputStream(uri,"wt")){
                            if(out==null)throw new java.io.IOException("Output unavailable");
                            copyArchive(in,out);out.flush();
                        }catch(java.io.IOException|RuntimeException e){archiveFailed(callback,e);return;}
                        finally{file.delete();}
                        archiveDone(callback,"Export completed. Only finished sessions are included.");
                    });
                }catch(java.io.IOException|org.json.JSONException|RuntimeException e){if(staged!=null)staged.delete();archiveFailed(callback,e);}
            });
        }
    }
    private static void copyArchive(java.io.InputStream in,java.io.OutputStream out)throws java.io.IOException{
        byte[] buffer=new byte[8192];int n,total=0;
        while((n=in.read(buffer))!=-1){
            if(n>12*1024*1024-total)throw new java.io.IOException("Archive exceeds size limit");
            out.write(buffer,0,n);total+=n;
        }
    }
    private void archiveDone(Consumer<String> callback,String result){
        archiveBusy.set(false);main.post(()->callback.accept(result));
    }
    private void archiveFailed(Consumer<String> callback,Exception e){
        Log.w("IonMonitor","Archive operation failed",e);
        archiveDone(callback,"Archive operation failed. Check file format, size, access and monitoring state.");
    }
    private long delay(boolean interactive) {
        return SamplingPolicy.delay(listener != null, recording, interactive, latest != null && "Charging".equals(latest.status));
    }
    private void reschedule(boolean readNow) { reschedule(readNow, false); }
    private void reschedule(boolean readNow, boolean immediate) {
        if (pending != null) { pending.cancel(false); pending = null; }
        if (readNow && (recording || listener != null)) {
            // Coalesce near-simultaneous lifecycle and battery events.
            long age = latest == null ? Long.MAX_VALUE : android.os.SystemClock.elapsedRealtime()-latest.elapsedMs;
            if (immediate || age >= 500) sample();
            else pending = worker.schedule(this::sample,500-Math.max(0,age),TimeUnit.MILLISECONDS);
        } else { intervalValid = false; scheduleNext(); }
    }
    private void sample() {
        pending = null;
        if (!recording && listener == null) { intervalValid = false; plannedDelay = -1; reader.pauseEvidence(); return; }
        boolean interactive=power!=null&&power.isInteractive();
        try {
            BatterySnapshot s = reader.read();
            latest = s;
            boolean screenOn=interactive && screenBoundary>=0;
            if (recording) {
                try {
                    boolean started=store.accept(s,intervalValid ? plannedDelay : -1, android.os.SystemClock.uptimeMillis(),
                            interactive,screenBoundary);
                    // Publish the new session even when Monitor is detached, before notifying the UI.
                    projectedMinutes = store.projectedMinutes();
                    if(started || listener!=null)workerRun.snapshot=store.dashboard();
                    if(started){
                        Run run=workerRun;
                        main.post(()->{
                            if(currentRun==run&&recordingVisible&&recordingObserver!=null)recordingObserver.run();
                        });
                    }
                    screenBoundary = -1;
                    try { alerts.observe(s); } catch (RuntimeException e) { Log.w("IonMonitor","Battery alert unavailable",e); }
                    try { alerts.checkDrain(s,store,started); }
                    catch(RuntimeException e){Log.w("IonMonitor","Drain alert unavailable",e);}
                    if (!interactive) store.checkpoint();
                } catch (RuntimeException storageError) {
                    Log.e("IonMonitor","Recording stopped after storage error",storageError);
                    failRecording(activeGeneration);
                }
            }
            try{if(interactive)widget.publish(context,s,screenOn,recording);}
            catch(RuntimeException e){Log.w("IonMonitor","Widget update unavailable",e);}
            Consumer<BatterySnapshot> target = listener;
            if (target != null) publish(target,s);
            intervalValid = interactive;
        } catch (RuntimeException e) {
            Log.e("IonMonitor","Sample failed",e); intervalValid = false; plannedDelay = -1;
        }
        scheduleNext(interactive);
    }
    private void scheduleNext(){scheduleNext(power!=null&&power.isInteractive());}
    private void scheduleNext(boolean interactive) {
        long next = delay(interactive);
        // A gap invalidated by a lifecycle event stays invalid until a new sample.
        if (next < 0) { intervalValid = false; plannedDelay = -1; if (reader != null) reader.pauseEvidence(); return; }
        plannedDelay = next;
        pending = worker.schedule(this::sample,next,TimeUnit.MILLISECONDS);
    }
}
