package com.ion.batterymonitor.monitoring;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import com.ion.batterymonitor.telemetry.BatterySnapshot;
import com.ion.batterymonitor.telemetry.CurrentCalibration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** All operations are owned by MonitoringEngine's worker. */
final class SessionStore extends SQLiteOpenHelper {
    private static final int VERSION = 13;
    private final android.content.SharedPreferences preferences;
    private final String origin;
    private final android.content.SharedPreferences groups;
    private long id = -1, startWall, startElapsed, lastWall, covered, lastSaved, startQ;
    private double startLevel, mah, wh;
    private long closingElapsed=-1;
    private BatterySnapshot previous;
    private BatteryAnalysis analysis;
    private String mode, activeUid;
    private DrainWindows windows;
    private ChargeCurve chargeCurve;
    private PlugSession plug;
    private boolean healthRecorded;
    private final List<DrainWindows.Window> pendingWindows=new ArrayList<>();
    private long windowCount=-1;
    java.util.function.Supplier<DrainWindows> windowSnapshot(SessionSummary session,boolean day,long now){
        return DrainWindowStore.snapshot(getReadableDatabase(),session,day,pendingWindows,
                windows==null?null:windows.pendingWindow(),origin,now);
    }
    DrainWindows readWindows(SessionSummary session,boolean day){
        return windowSnapshot(session,day,System.currentTimeMillis()).get();
    }
    DashboardUsage dashboard(){return analysis==null?null:new DashboardUsage(analysis.dashboard);}
    SessionStore(Context c) { this(c,"ion_sessions.db"); }
    SessionStore(Context c,String name) { super(c,name,null,VERSION); origin=installationOrigin(c);preferences=c.getSharedPreferences("ui",Context.MODE_PRIVATE);groups=c.getSharedPreferences("session_groups",Context.MODE_PRIVATE);setWriteAheadLoggingEnabled(true); }
    private static synchronized String installationOrigin(Context context){
        android.content.SharedPreferences prefs=context.getSharedPreferences("archive_origin",Context.MODE_PRIVATE);
        String saved=prefs.getString("token",null);
        if(saved!=null)return saved;
        String token=java.util.UUID.randomUUID().toString().replace("-","");
        return prefs.edit().putString("token",token).commit()?token:null;
    }
    private void addOrigin(SQLiteDatabase db){
        db.execSQL("ALTER TABLE sessions ADD COLUMN usage_origin TEXT");
        // v5 cannot distinguish local recordings from older imports. Preserve existing history behavior.
        if(origin!=null){ContentValues v=new ContentValues();v.put("usage_origin",origin);db.update("sessions",v,null,null);}
    }
    boolean localUsage(SessionSummary session){
        if(session==null)return origin!=null;
        if(origin==null)return false;
        try(Cursor c=getReadableDatabase().rawQuery("SELECT usage_origin FROM sessions WHERE uid=?",new String[]{session.uid})){
            return c.moveToFirst()&&origin.equals(c.getString(0));
        }
    }
    // Restoring history never grants access to local app events. Only a user who
    // recognises a same-phone backup can include it in device-wide estimates.
    private String deviceFilter(){
        if(preferences.getBoolean("include_restored",false))return "";
        if(origin==null||!origin.matches("[0-9a-f]{32}"))return " AND 0";
        return " AND usage_origin='"+origin+"'";
    }
    private static void addLevelTime(SQLiteDatabase db){
        db.execSQL("ALTER TABLE sessions ADD COLUMN level_ms INTEGER");
        db.execSQL("CREATE INDEX session_time ON sessions(start_wall,_id)");
        // Older sessions already kept awake + sleep up to the last gauge reading.
        db.execSQL("UPDATE sessions SET level_ms=awake_ms+sleep_ms WHERE awake_ms>=0 AND sleep_ms>=0 AND awake_ms+sleep_ms BETWEEN covered_ms AND duration_ms");
    }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE sessions (_id INTEGER PRIMARY KEY, mode TEXT NOT NULL, start_wall INTEGER NOT NULL, end_wall INTEGER NOT NULL, duration_ms INTEGER NOT NULL, start_level REAL, end_level REAL, covered_ms INTEGER NOT NULL, mah REAL NOT NULL, wh REAL NOT NULL, start_q INTEGER, end_q INTEGER, state TEXT NOT NULL)");
        addAnalysisColumns(db); addIdentity(db); addCurve(db); DrainWindowStore.create(db); addOrigin(db); addLevelTime(db); addTiming(db); addScreenOffTimes(db);
        addMonitorCharge(db);addPlugTimes(db);addIdle(db);
    }
    private static void addAnalysisColumns(SQLiteDatabase db) {
        for(String column:new String[]{"on_ms INTEGER","off_ms INTEGER","sleep_ms INTEGER","awake_ms INTEGER",
                "on_counter_ms INTEGER","off_counter_ms INTEGER","on_mah REAL","off_mah REAL",
                "peak_w REAL","max_temp REAL","capacity_mah REAL"})
            db.execSQL("ALTER TABLE sessions ADD COLUMN "+column);
    }
    private static void addTiming(SQLiteDatabase db){
        db.execSQL("ALTER TABLE sessions ADD COLUMN charge_times TEXT");
    }
    private static void addScreenOffTimes(SQLiteDatabase db){
        db.execSQL("ALTER TABLE sessions ADD COLUMN off_awake_ms INTEGER");
        db.execSQL("ALTER TABLE sessions ADD COLUMN off_sleep_ms INTEGER");
    }
    private static void addMonitorCharge(SQLiteDatabase db){
        // Null on pre-v10 rows: a mixed reading's original split cannot be reconstructed.
        for(String field:MonitorCharge.FIELDS)
            db.execSQL("ALTER TABLE sessions ADD COLUMN "+field+(field.endsWith("_ms")?" INTEGER":" REAL"));
    }
    private static void addIdle(SQLiteDatabase db){
        db.execSQL("ALTER TABLE sessions ADD COLUMN idle_blocks TEXT");
    }
    private static void addPlugTimes(SQLiteDatabase db){
        for(String[] fields:new String[][]{PlugTimes.FIELDS,PlugTimes.HEALTH})
            for(String key:fields)db.execSQL("ALTER TABLE sessions ADD COLUMN "+key+
                    (key.endsWith("_ms")||key.endsWith("_q")?" INTEGER":" REAL"));
    }
    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if(oldVersion==1){addAnalysisColumns(db);oldVersion=2;}
        if(oldVersion==2){addIdentity(db);oldVersion=3;}
        if(oldVersion==3){addCurve(db);oldVersion=4;}
        if(oldVersion==4){DrainWindowStore.create(db);oldVersion=5;}
        if(oldVersion==5){addOrigin(db);oldVersion=6;}
        if(oldVersion==6){addLevelTime(db);oldVersion=7;}
        if(oldVersion==7){addTiming(db);oldVersion=8;}
        if(oldVersion==8){addScreenOffTimes(db);oldVersion=9;}
        if(oldVersion==9){addMonitorCharge(db);oldVersion=10;}
        if(oldVersion==10){addPlugTimes(db);oldVersion=12;}
        if(oldVersion==11){
            db.execSQL("ALTER TABLE sessions ADD COLUMN charge_high_ms INTEGER");
            oldVersion=12;
        }
        if(oldVersion==12){addIdle(db);oldVersion=13;}
        if(oldVersion!=newVersion)throw new IllegalStateException("No migration from " + oldVersion);
    }
    private static void addCurve(SQLiteDatabase db){db.execSQL("ALTER TABLE sessions ADD COLUMN charge_curve TEXT");}
    private static void addIdentity(SQLiteDatabase db){
        db.execSQL("ALTER TABLE sessions ADD COLUMN uid TEXT");
        db.execSQL("UPDATE sessions SET uid=lower(hex(randomblob(16))) WHERE uid IS NULL");
        db.execSQL("CREATE UNIQUE INDEX session_uid ON sessions(uid)");
    }
    void recover() {
        ContentValues v = new ContentValues(); v.put("state", "Interrupted"); v.putNull("capacity_mah");
        getWritableDatabase().update("sessions", v, "state=?", new String[]{"Recording"});
    }
    boolean atFull(){return id>=0 && "Full".equals(mode);}
    private String mode(BatterySnapshot s) {
        boolean full=id>=0 && "Full".equals(mode);
        if(SessionMode.connected(s.plugged,s.status,plug!=null || full)){
            // A one-point gauge fluctuation is not a new charging session.
            if(s.percent==100 || (full && !(s.percent<99)))return "Full";
            return "Charging";
        }
        if(s.plugged==0 && (full || plug!=null || (id>=0 && "Discharging".equals(mode)
                && ("Charging".equals(s.status)||"Full".equals(s.status)))))return "Discharging";
        // Some devices change the plug flag before updating the status.
        return "Charging".equals(s.status)||"Full".equals(s.status)?"Not charging":SessionMode.of(s.status);
    }
    private boolean includeBoundary(String next,BatterySnapshot s){
        // Preserve the final charging interval and known screen time at unplug.
        return (plug!=null && "Full".equals(next))
                || ("Full".equals(mode) && s.percent>=99);
    }
    /** True after a new session row is inserted, including a change of charging mode. */
    boolean accept(BatterySnapshot s, long plannedDelay, long uptime, boolean interactive, long screenBoundary) {
        String previousUid=activeUid;
        acceptAt(s,plannedDelay,uptime,interactive,screenBoundary,System.currentTimeMillis());
        return !java.util.Objects.equals(previousUid,activeUid);
    }
    void acceptAt(BatterySnapshot s,long plannedDelay,long uptime,boolean interactive,long screenBoundary,long now){
        String next = mode(s);
        if (id >= 0 && !mode.equals(next)) {
            if(includeBoundary(next,s)){
                // Use the boundary in both rows. The ending row owns the interval.
                append(s,plannedDelay,uptime,interactive,screenBoundary,now);
                finish("Completed");
            }else finishAt("Completed",s.elapsedMs,now);
        }
        if (id < 0) {
            if(!"Full".equals(next) && !"Charging".equals(next))healthRecorded=false;
            mode = next; closingElapsed=-1; startWall = lastWall = now;
            startElapsed = lastSaved = s.elapsedMs; startLevel = s.percent; startQ=s.chargeUah; previous = s;
            covered = 0; mah = wh = 0; analysis=new BatteryAnalysis(s,uptime,interactive,mode);
            if("Discharging".equals(mode))loadSleepHistory(analysis.sleepDrain,now);
            chargeCurve="Charging".equals(mode)?new ChargeCurve():null;
            plug=chargeCurve==null?null:new PlugSession(s);
            if(chargeCurve!=null)chargeCurve.add(s);
            ContentValues v = values(s, "Recording");
            v.put("mode", mode); v.put("start_wall", startWall);
            activeUid=java.util.UUID.randomUUID().toString().replace("-","");
            v.put("uid",activeUid);v.put("usage_origin",origin);
            putFinite(v,"start_level",startLevel); putCounter(v,"start_q",startQ);
            id = getWritableDatabase().insertOrThrow("sessions", null, v);
            return;
        }
        append(s,plannedDelay,uptime,interactive,screenBoundary,now);
        if (s.elapsedMs - lastSaved >= 30000) checkpoint();
    }
    private void append(BatterySnapshot s,long plannedDelay,long uptime,boolean interactive,long screenBoundary,long now){
        boolean measure=plug==null ? SessionMode.direction(mode)!=0 && mode.equals(s.status) && mode.equals(previous.status)
                : plug.advance(previous,s);
        EnergyInterval interval = !measure || !analysis.canSampleInterval(previous,s,uptime,interactive,screenBoundary) ? EnergyInterval.empty() : EnergyInterval.between(previous,s,plannedDelay,"Charging".equals(mode));
        // A correction may mean earlier integrated power used the wrong scale/sign.
        // Keep duration and counter analysis, but discard the questionable sampled totals.
        if (!CalibrationAccounting.sameScaleAndSign(previous.calibration,s.calibration)) {
            covered=0;mah=wh=0;
            if(chargeCurve!=null)chargeCurve.resetPower();
        }
        if(chargeCurve!=null)chargeCurve.add(s);
        covered += interval.durationMs; mah += interval.mah; wh += interval.wh;
        long beforeOn = analysis.onCounterMs;
        analysis.add(previous,s,uptime,interactive,screenBoundary,measure);
        if ("Discharging".equals(mode) && s.elapsedMs>previous.elapsedMs
                && analysis.onCounterMs-beforeOn == s.elapsedMs-previous.elapsedMs) {
            if (windows == null) windows = new DrainWindows(0,5000);
            long elapsed=s.elapsedMs-previous.elapsedMs;
            // Do not merge a previously measured short tail into a slower background sample.
            if(elapsed>=5000 || Math.abs(now-lastWall-elapsed)>1000)flushDrainTail();
            DrainWindows.Window completed=windows.add(activeUid,lastWall,now,elapsed,previous.chargeUah-s.chargeUah);
            if(completed!=null)pendingWindows.add(completed);
        } else if (windows != null) flushDrainTail();
        if(!interactive)flushDrainTail();
        previous = s; lastWall = now;
    }
    // One bounded lookup per discharge. Only use raw measurements from this installation.
    private void loadSleepHistory(SleepDrain history,long now){
        if(origin==null)return;
        String sql="SELECT off_ms,off_sleep_ms,off_counter_ms,off_mah FROM sessions "
                +"WHERE usage_origin=? AND mode='Discharging' AND state IN ('Stopped','Completed') "
                +"AND start_wall>=? AND end_wall BETWEEN start_wall AND ? "
                +"AND ABS(end_wall-start_wall-duration_ms)<60000 AND off_awake_ms+off_sleep_ms=off_ms "
                +"AND off_ms>=1800000 AND off_sleep_ms>=0.97*off_ms AND off_counter_ms>=0.95*off_ms "
                +"AND off_mah>0 ORDER BY start_wall DESC LIMIT "+SleepDrain.LIMIT;
        try(Cursor c=getReadableDatabase().rawQuery(sql,new String[]{origin,Long.toString(now-28*86400000L),Long.toString(now)})){
            c.moveToPosition(c.getCount()); // Feed the oldest first so it expires first.
            while(c.moveToPrevious())history.observe(c.getLong(0),c.getLong(1),c.getLong(2),c.getDouble(3));
        }
    }
    DrainWatch drainHistory(){
        DrainWatch result=new DrainWatch();
        if(origin==null)return result;
        long now=System.currentTimeMillis();
        String sql="SELECT on_ms,on_counter_ms,on_mah,off_ms,off_counter_ms,off_mah FROM sessions "
                +"WHERE usage_origin=? AND mode='Discharging' AND state IN ('Stopped','Completed') "
                +"AND start_wall>=? AND end_wall BETWEEN start_wall AND ? "
                +"AND ABS(end_wall-start_wall-duration_ms)<60000 AND duration_ms>=900000 "
                +"AND start_level>end_level ORDER BY start_wall DESC,_id DESC LIMIT "+DrainWatch.LIMIT;
        try(Cursor c=getReadableDatabase().rawQuery(sql,new String[]{origin,Long.toString(now-28*86400000L),Long.toString(now)})){
            while(c.moveToNext()){
                result.learn(true,c.getLong(0),c.getLong(1),number(c,2));
                result.learn(false,c.getLong(3),c.getLong(4),number(c,5));
            }
        }
        return result;
    }
    boolean unusualDrain(DrainWatch watch){
        return analysis!=null && "Discharging".equals(mode) &&
                watch.evaluate(previous.elapsedMs,previous.percent,analysis.onCounterMs,analysis.offCounterMs,
                        analysis.onMah,analysis.offMah);
    }
    long projectedMinutes() {
        if(plug!=null)return plug.projection(previous);
        return previous == null ? -1 : SessionProjection.minutes(mode, startLevel, previous.percent,
                previous.elapsedMs - startElapsed);
    }
    void checkpoint() {
        if (id < 0 || lastSaved == previous.elapsedMs) return;
        save("Recording");
        lastSaved = previous.elapsedMs;
    }
    /** Close at the next observed boundary, without inventing gauge or screen data for the gap. */
    private void finishAt(String reason,long elapsed,long wall){
        if(id<0)return;
        closingElapsed=Math.max(previous.elapsedMs,elapsed);
        long tail=closingElapsed-previous.elapsedMs;
        if(plug==null)analysis.dashboard.addUnknown(tail);
        else analysis.dashboard.addPluggedIdle(tail,0,0,-1);
        lastWall=wall;finish(reason);
    }
    DashboardUsage stopWithSample(BatterySnapshot s,long delay,long uptime,boolean interactive,long boundary){
        return stopAt(s,delay,uptime,interactive,boundary,System.currentTimeMillis());
    }
    DashboardUsage stopAt(BatterySnapshot s,long delay,long uptime,boolean interactive,long boundary,long now){
        if(id<0)return null;
        String next=mode(s);
        if(!mode.equals(next)){
            DashboardUsage d=analysis.dashboard;
            if(includeBoundary(next,s)){
                append(s,delay,uptime,interactive,boundary,now);
                finish("Stopped");
            }else finishAt("Stopped",s.elapsedMs,now);
            return new DashboardUsage(d);
        }
        acceptAt(s,delay,uptime,interactive,boundary,now);
        DashboardUsage d=dashboard();finish("Stopped");return d;
    }
    private void flushDrainTail(){
        if(windows!=null){DrainWindows.Window tail=windows.flush();if(tail!=null)pendingWindows.add(tail);}
    }
    void finish(String reason) {
        if (id < 0) return;
        flushDrainTail();
        save(reason);
        if(!"Completed".equals(reason))healthRecorded=false;
        id = -1; previous = null; analysis=null;chargeCurve=null;plug=null;closingElapsed=-1;
    }
    private void save(String state){
        SQLiteDatabase db=getWritableDatabase();
        ContentValues v=values(previous,state);
        if(pendingWindows.isEmpty()){
            if(db.update("sessions",v,"_id=?",new String[]{Long.toString(id)})!=1)throw new IllegalStateException("Active session missing");
            return;
        }
        long nextCount;
        db.beginTransaction();
        try{
            if(db.update("sessions",v,"_id=?",new String[]{Long.toString(id)})!=1)throw new IllegalStateException("Active session missing");
            nextCount=DrainWindowStore.write(db,pendingWindows,windowCount);db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        windowCount=nextCount;
        pendingWindows.clear();
    }
    private ContentValues values(BatterySnapshot s, String state) {
        ContentValues v = new ContentValues();
        long duration=Math.max(0,Math.max(s.elapsedMs,closingElapsed)-startElapsed);
        v.put("level_ms",Math.max(0,s.elapsedMs-startElapsed));
        v.put("end_wall",lastWall); v.put("duration_ms",duration);
        putFinite(v,"end_level",s.percent); putCounter(v,"end_q",analysis.endpointReliable?s.chargeUah:CurrentCalibration.MISSING);
        v.put("covered_ms",covered); v.put("mah",mah); v.put("wh",wh); v.put("state",state);
        v.put("on_ms",analysis.onMs); v.put("off_ms",analysis.offMs);
        v.put("sleep_ms",analysis.sleepMs); v.put("awake_ms",analysis.awakeMs);
        v.put("off_awake_ms",analysis.dashboard.sessionDuration(DashboardUsage.AWAKE));
        v.put("off_sleep_ms",analysis.dashboard.sessionDuration(DashboardUsage.SLEEP));
        v.put("on_counter_ms",analysis.onCounterMs); v.put("off_counter_ms",analysis.offCounterMs);
        if(analysis.idle!=null)v.put("idle_blocks",analysis.idle.encode());
        v.put("on_mah",analysis.onMah); v.put("off_mah",analysis.offMah);
        if(analysis.dashboard.direction!=0){
            MonitorCharge m=analysis.dashboard.snapshotCharge();
            v.put("monitor_counter_ms",m.covered);
            v.put("monitor_on_counter_ms",m.onCovered);v.put("monitor_off_counter_ms",m.offCovered);
            v.put("monitor_level_ms",m.levelMs);
            v.put("monitor_mah",m.total);
            v.put("monitor_on_mah",m.on);v.put("monitor_off_mah",m.off);
        }
        putFinite(v,"peak_w",analysis.peakWatts); putFinite(v,"max_temp",analysis.maxTemp);
        v.putNull("capacity_mah");
        if(plug!=null){
            PlugTimes times=plug.snapshot(s,Math.max(0,closingElapsed-s.elapsedMs));
            v.put("charging_ms",times.chargingMs);v.put("full_ms",times.fullMs);
            v.put("charge_sample_ms",times.sampleMs);
            if(times.highMs>=0)v.put("charge_high_ms",times.highMs);
            else v.putNull("charge_high_ms");
            putFinite(v,"charge_gain",times.gain);putFinite(v,"charge_high_gain",times.highGain);
            v.put("charge_curve",chargeCurve.encode());
            if(!plug.timing.encode().isEmpty())v.put("charge_times",plug.timing.encode());
            if("Stopped".equals(state)||"Completed".equals(state)){
                PlugSession.Evidence e=plug.finish(s);
                if(e!=null && !healthRecorded){
                    healthRecorded=true;
                    v.put("capacity_mah",e.capacity());v.put("health_start_level",e.from);v.put("health_end_level",e.to);
                    v.put("health_start_q",e.startQ);v.put("health_end_q",e.endQ);v.put("health_ms",e.ms);
                }
            }
        }
        return v;
    }
    private static void putFinite(ContentValues v,String k,double d) {
        if (Double.isFinite(d)) v.put(k,d); else v.putNull(k);
    }
    private static void putCounter(ContentValues v,String k,long q) {
        if (q == CurrentCalibration.MISSING) v.putNull(k); else v.put(k,q);
    }
    private static double number(Cursor c,int index){return c.isNull(index)?Double.NaN:c.getDouble(index);}
    private static PlugTimes readPlug(Cursor c,int i){
        return c.isNull(i)?null:new PlugTimes(c.getLong(i),c.getLong(i+1),c.getLong(i+2),
                number(c,i+3),number(c,i+4),c.isNull(i+5)?-1:c.getLong(i+5));
    }
    List<SessionEntry> history() {return history(null,null);}
    List<SessionEntry> history(String first,String second) {
        checkpoint();
        List<SessionEntry> rows = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT mode,start_wall,duration_ms,start_level,end_level,covered_ms,mah,wh,start_q,end_q,state,on_ms,off_ms,sleep_ms,awake_ms,on_counter_ms,off_counter_ms,on_mah,off_mah,peak_w,max_temp,capacity_mah,_id,uid,end_wall,COALESCE(level_ms,duration_ms),off_awake_ms,off_sleep_ms,"
                +MonitorCharge.SELECT+","+PlugTimes.SELECT+(first==null?"":",charge_curve,charge_times")+" FROM sessions"+(first==null?" ORDER BY start_wall DESC,_id DESC LIMIT 100":" WHERE uid IN (?,?)"),first==null?null:new String[]{first,second==null?first:second})) {
            int plugColumn=28+MonitorCharge.FIELDS.length,series=plugColumn+PlugTimes.FIELDS.length;
            while(c.moveToNext()) {
                long duration = c.getLong(2), coveredMs=c.getLong(5);
                String levels = c.isNull(3)||c.isNull(4) ? "Level unavailable" : String.format(Locale.US,"%.0f%% → %.0f%%",c.getDouble(3),c.getDouble(4));
                SessionSummary summary=new SessionSummary(c.getLong(22),c.getString(0),c.getString(10),c.getLong(1),duration,coveredMs,c.getDouble(6),c.getDouble(7),c.getString(23),c.getLong(24),c.getLong(25),
                        readPlug(c,plugColumn));
                rows.add(new SessionEntry(summary,levels,number(c,3),number(c,4),
                        (number(c,9)-number(c,8))/1000.0,number(c,11),number(c,12),number(c,13),number(c,14),
                        number(c,15),number(c,16),number(c,17),number(c,18),number(c,19),number(c,20),number(c,21),first==null?null:c.getString(series),first==null?null:c.getString(series+1),
                        number(c,26),number(c,27),c.getLong(8),c.isNull(28)?null:new MonitorCharge(
                                c.getLong(28),c.getLong(29),c.getLong(30),c.getLong(31),number(c,32),number(c,33),number(c,34))));
            }
        }
        return rows;
    }
    List<SessionSummary> summaries() {
        checkpoint();
        List<SessionSummary> result=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT _id,mode,state,start_wall,duration_ms,covered_ms,mah,wh,uid,end_wall,COALESCE(level_ms,duration_ms),"+PlugTimes.SELECT+" FROM sessions ORDER BY start_wall DESC,_id DESC LIMIT 100",null)){
            while(c.moveToNext())result.add(new SessionSummary(c.getLong(0),c.getString(1),c.getString(2),c.getLong(3),c.getLong(4),c.getLong(5),c.getDouble(6),c.getDouble(7),c.getString(8),c.getLong(9),c.getLong(10),
                    readPlug(c,11)));
        }
        return result;
    }
    List<String> groupIds(String group){return groupIds(group,groups.getAll());}
    private List<String> groupIds(String group,java.util.Map<String,?> membership){
        List<String> ids=new ArrayList<>();
        try(Cursor rows=getReadableDatabase().rawQuery("SELECT uid,mode,charging_ms FROM sessions WHERE state<>'Recording'",null)){
            while(rows.moveToNext()){
                String uid=rows.getString(0),mode=rows.getString(1);
                boolean charging="Charging".equals(mode)||"Full".equals(mode)||!rows.isNull(2);
                Object assigned=membership.get(uid);
                if("@charging".equals(group)?charging:"@discharging".equals(group)?"Discharging".equals(mode)&&!charging:
                        assigned instanceof String && group.equalsIgnoreCase((String)assigned))ids.add(uid);
            }
        }
        return ids;
    }
    List<String> finishedIds(){
        List<String> ids=new ArrayList<>();
        try(Cursor rows=getReadableDatabase().rawQuery("SELECT uid FROM sessions WHERE state<>?",new String[]{"Recording"})){
            while(rows.moveToNext())ids.add(rows.getString(0));
        }
        return ids;
    }

    // Delete only the snapshot selected before Undo, even if monitoring has since stopped.
    void deleteSessions(List<String> ids){
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try{
            for(String uid:ids)deleteSession(uid);
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    boolean deleteSession(String uid) {
        windowCount=-1;
        return getWritableDatabase().delete("sessions","uid=? AND state<>?",new String[]{uid,"Recording"})==1;
    }
    void exportTo(java.io.OutputStream output,boolean csv) throws java.io.IOException,org.json.JSONException {
        exportTo(output,csv,null);
    }
    void exportTo(java.io.OutputStream output,boolean csv,java.util.Set<String> ids) throws java.io.IOException,org.json.JSONException {
        checkpoint(); SessionArchive.write(getReadableDatabase(),output,csv,ids,groups.getAll());
    }
    boolean exportGroup(java.io.OutputStream output,boolean csv,String group) throws java.io.IOException,org.json.JSONException {
        checkpoint();
        java.util.Map<String,?> membership=groups.getAll();
        java.util.Set<String> ids=group.isEmpty()?null:new java.util.HashSet<>(groupIds(group,membership));
        if(ids!=null && ids.isEmpty())return false;
        SessionArchive.write(getReadableDatabase(),output,csv,ids,membership);
        return true;
    }
    int restoreFrom(java.io.InputStream input) throws java.io.IOException,org.json.JSONException {
        windowCount=-1;
        java.util.Map<String,String> restored=new java.util.HashMap<>();
        int count=SessionArchive.restore(getWritableDatabase(),input,restored);
        android.content.SharedPreferences.Editor edit=groups.edit();
        for(java.util.Map.Entry<String,String> entry:restored.entrySet())edit.putString(entry.getKey(),entry.getValue());
        edit.apply();return count;
    }
    BatteryUsage batteryUsage(double level,int design) {
        return batteryUsage(level,design,Double.NaN);
    }
    BatteryUsage batteryUsage(double level,int design,double gaugeMah) {
        // Do not checkpoint just to read a report. The live row is supplied from memory.
        DrainSummary recent = new DrainSummary();
        SessionSummary session = null;
        String filter=deviceFilter();
        long now = System.currentTimeMillis(), day = 86_400_000L;
        DrainSummary today = new DrainSummary(), week = new DrainSummary();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT start_wall,duration_ms,start_level,end_level,on_ms,off_ms,on_counter_ms,"
                + "off_counter_ms,on_mah,off_mah,awake_ms,sleep_ms,_id,uid,state,start_q,end_q,COALESCE(level_ms,duration_ms),off_awake_ms,off_sleep_ms FROM sessions "
                + "WHERE mode='Discharging' AND state IN ('Completed','Stopped') "+filter
                + " AND (start_wall >= ? OR _id=(SELECT _id FROM sessions WHERE mode='Discharging' "
                + "AND state IN ('Completed','Stopped') "+filter+" AND duration_ms>0 AND ABS(end_wall-start_wall-duration_ms)<60000 "
                + "AND end_wall BETWEEN start_wall AND ? ORDER BY start_wall DESC LIMIT 1)) "
                + "AND end_wall BETWEEN start_wall AND ? "
                + "AND duration_ms>0 AND ABS(end_wall-start_wall-duration_ms)<60000 ORDER BY start_wall DESC",
                new String[]{Long.toString(now-7*day), Long.toString(now), Long.toString(now)})) {
            while (c.moveToNext()) {
                if (session==null) {
                    addDischarge(recent,c);
                    session=new SessionSummary(c.getLong(12),"Discharging",c.getString(14),c.getLong(0),
                            c.getLong(1),0,0,0,c.getString(13));
                }
                if(c.getLong(0)<now-7*day) continue;
                addDischarge(week,c);
                week.observeCapacity(c.getLong(17),number(c,2),number(c,3),number(c,15),number(c,16));
                if (c.getLong(0) >= now-day) addDischarge(today,c);
            }
        }
        if (id>=0 && "Discharging".equals(mode)) {
            recent=new DrainSummary();
            long duration=previous.elapsedMs-startElapsed;
            addCurrent(recent,duration);
            session=new SessionSummary(id,mode,"Recording",startWall,duration,covered,mah,wh,activeUid);
            if (Math.abs(lastWall-startWall-duration)<60000) {
                if (startWall>=now-day) addCurrent(today,duration);
                if (startWall>=now-7*day) {
                    addCurrent(week,duration);
                    if(analysis.endpointReliable)week.observeCapacity(duration,startLevel,previous.percent,startQ,previous.chargeUah);
                }
            }
        }
        return new BatteryUsage(recent,today,week,session,level,health(design),gaugeMah);
    }

    private void addCurrent(DrainSummary summary,long duration) {
        summary.add(duration,startLevel,previous.percent,analysis.onMs,analysis.offMs,
                analysis.onCounterMs,analysis.offCounterMs,analysis.onMah,analysis.offMah,
                duration,new ScreenOffTime(duration,duration,analysis.onMs,analysis.offMs,
                        analysis.awakeMs,analysis.sleepMs,analysis.dashboard.sessionDuration(DashboardUsage.AWAKE),
                        analysis.dashboard.sessionDuration(DashboardUsage.SLEEP)),
                analysis.endpointReliable?(startQ-previous.chargeUah)/1000.0:Double.NaN);
    }

    private static void addDischarge(DrainSummary summary, Cursor c) {
        summary.add(c.getLong(1),number(c,2),number(c,3),c.getLong(4),c.getLong(5),c.getLong(6),
                c.getLong(7),number(c,8),number(c,9),c.getLong(17),
                new ScreenOffTime(c.getLong(1),c.getLong(17),number(c,4),number(c,5),
                        number(c,10),number(c,11),number(c,18),number(c,19)),
                (number(c,15)-number(c,16))/1000.0);
    }

    java.util.function.Supplier<UsageTrends> trends(){
        SQLiteDatabase db=getReadableDatabase();
        String filter=deviceFilter();
        long now=System.currentTimeMillis();
        // Snapshot the worker-owned tracker. No checkpoint or extra gauge read.
        String live=analysis!=null && analysis.idle!=null && origin!=null?analysis.idle.encode():null;
        String liveUid=live==null?null:activeUid;
        long liveStart=startWall, liveDuration=live==null?0:previous.elapsedMs-startElapsed;
        long liveOff=live==null?0:analysis.offMs;
        boolean aligned=lastWall<=now && Math.abs(lastWall-liveStart-liveDuration)<60000;
        return ()->{
            UsageTrends history=new UsageTrends(now);
            if(live!=null && aligned)IdlePeriods.read(live,liveDuration,liveOff,liveStart,history);
            String sql="SELECT start_wall,end_wall,mode,start_level,end_level,COALESCE(level_ms,duration_ms),"
                    +"max_temp,off_ms,off_counter_ms,off_mah,charging_ms,charge_gain,charge_high_gain,idle_blocks,uid FROM sessions "
                    +"WHERE end_wall>=? AND end_wall<=? AND duration_ms>0 "
                    +"AND ABS(end_wall-start_wall-duration_ms)<60000 AND state IN ('Stopped','Completed')"+filter;
            try(Cursor c=db.rawQuery(sql,new String[]{Long.toString(history.since()),Long.toString(now)})){
                while(c.moveToNext()){
                    if(c.getLong(0)>=history.since() && "Charging".equals(c.getString(2)) && c.getLong(1)>c.getLong(0)){
                        if(c.isNull(10))history.charging().add(number(c,3),number(c,4),c.getLong(5));
                        else history.charging().addGain(number(c,11),number(c,12),number(c,4));
                    }
                    boolean discharge="Discharging".equals(c.getString(2));
                    if(discharge && !c.isNull(13) && (liveUid==null || !liveUid.equals(c.getString(14))))
                        IdlePeriods.read(c.getString(13),c.getLong(5),c.getLong(7),c.getLong(0),history);
                    if(c.getLong(0)<history.since())continue;
                    history.add(c.getLong(0),c.getLong(1),discharge?number(c,3)-number(c,4):Double.NaN,
                            c.getLong(5),number(c,6),discharge && c.isNull(13)?c.getLong(7):0,c.getLong(8),number(c,9));
                }
            }
            return history;
        };
    }
    HealthReport health(int designMah) {
        double[] estimates=new double[20];long[] dates=new long[20];int n=0;
        try(Cursor c=getReadableDatabase().rawQuery("SELECT capacity_mah,start_wall FROM sessions WHERE capacity_mah IS NOT NULL AND mode='Charging' AND state IN ('Completed','Stopped') "+deviceFilter()+" ORDER BY start_wall DESC,_id DESC LIMIT 20",null)){
            while(c.moveToNext()){dates[n]=c.getLong(1);estimates[n++]=c.getDouble(0);}
        }
        return new HealthReport(designMah,java.util.Arrays.copyOf(estimates,n),java.util.Arrays.copyOf(dates,n));
    }
}
