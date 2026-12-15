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
import java.text.DateFormat;
import java.util.Date;

/** All operations are owned by MonitoringEngine's worker. */
final class SessionStore extends SQLiteOpenHelper {
    private static final int VERSION = 3;
    private long id = -1, startWall, startElapsed, lastWall, covered, lastSaved, startQ;
    private double startLevel, mah, wh;
    private BatterySnapshot previous;
    private BatteryAnalysis analysis;
    private String mode, activeUid;
    private DrainWindows windows;
    DrainWindows windows() { return windows; }
    long onMinutes() { return analysis==null ? 0 : analysis.onMs/60000; }
    long offMinutes() { return analysis==null ? 0 : analysis.offMs/60000; }
    long sleepMinutes() { return analysis==null ? 0 : analysis.sleepMs/60000; }
    SessionStore(Context c) { super(c, "ion_sessions.db", null, VERSION); }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE sessions (_id INTEGER PRIMARY KEY, mode TEXT NOT NULL, start_wall INTEGER NOT NULL, end_wall INTEGER NOT NULL, duration_ms INTEGER NOT NULL, start_level REAL, end_level REAL, covered_ms INTEGER NOT NULL, mah REAL NOT NULL, wh REAL NOT NULL, start_q INTEGER, end_q INTEGER, state TEXT NOT NULL)");
        addAnalysisColumns(db); addIdentity(db);
    }
    private static void addAnalysisColumns(SQLiteDatabase db) {
        for(String column:new String[]{"on_ms INTEGER","off_ms INTEGER","sleep_ms INTEGER","awake_ms INTEGER",
                "on_counter_ms INTEGER","off_counter_ms INTEGER","on_mah REAL","off_mah REAL",
                "peak_w REAL","max_temp REAL","capacity_mah REAL"})
            db.execSQL("ALTER TABLE sessions ADD COLUMN "+column);
    }
    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if(oldVersion==1){addAnalysisColumns(db);oldVersion=2;}
        if(oldVersion==2){addIdentity(db);oldVersion=3;}
        if(oldVersion!=newVersion)throw new IllegalStateException("No migration from " + oldVersion);
    }
    private static void addIdentity(SQLiteDatabase db){
        db.execSQL("ALTER TABLE sessions ADD COLUMN uid TEXT");
        db.execSQL("UPDATE sessions SET uid=lower(hex(randomblob(16))) WHERE uid IS NULL");
        db.execSQL("CREATE UNIQUE INDEX session_uid ON sessions(uid)");
    }
    void recover() {
        ContentValues v = new ContentValues(); v.put("state", "Interrupted"); v.putNull("capacity_mah");
        getWritableDatabase().update("sessions", v, "state=?", new String[]{"Recording"});
    }
    private static String mode(BatterySnapshot s) {
        return SessionMode.of(s.status);
    }
    void accept(BatterySnapshot s, long plannedDelay, long uptime, boolean interactive, long screenBoundary) {
        String next = mode(s);
        if (id >= 0 && !mode.equals(next)) finish("Completed");
        if (id < 0) {
            mode = next; startWall = lastWall = System.currentTimeMillis();
            startElapsed = lastSaved = s.elapsedMs; startLevel = s.percent; startQ=s.chargeUah; previous = s;
            covered = 0; mah = wh = 0; analysis=new BatteryAnalysis(s,uptime,interactive);
            ContentValues v = values(s, "Recording");
            v.put("mode", mode); v.put("start_wall", startWall);
            activeUid=java.util.UUID.randomUUID().toString().replace("-","");
            v.put("uid",activeUid);
            putFinite(v,"start_level",startLevel); putCounter(v,"start_q",startQ);
            id = getWritableDatabase().insertOrThrow("sessions", null, v);
            return;
        }
        EnergyInterval interval = SessionMode.direction(mode) == 0 ? EnergyInterval.empty() : EnergyInterval.between(previous,s,plannedDelay,"Charging".equals(mode));
        // A correction may mean earlier integrated power used the wrong scale/sign.
        // Keep duration and counter analysis, but discard the questionable sampled totals.
        if (!CalibrationAccounting.sameScaleAndSign(previous.calibration,s.calibration)) {
            covered=0;mah=wh=0;
        }
        covered += interval.durationMs; mah += interval.mah; wh += interval.wh;
        long beforeOn = analysis.onCounterMs;
        analysis.add(previous,s,uptime,interactive,screenBoundary);
        long now = System.currentTimeMillis();
        if (interactive && screenBoundary == -1 && "Discharging".equals(mode)
                && analysis.onCounterMs > beforeOn) {
            if (windows == null) windows = new DrainWindows();
            windows.add(activeUid,lastWall,now,s.elapsedMs-previous.elapsedMs,previous.chargeUah-s.chargeUah);
        } else if (windows != null) windows.boundary();
        previous = s; lastWall = now;
        if (s.elapsedMs - lastSaved >= 30000) checkpoint();
    }
    long projectedMinutes() {
        return previous == null ? -1 : SessionProjection.minutes(mode, startLevel, previous.percent,
                previous.elapsedMs - startElapsed);
    }
    void checkpoint() {
        if (id < 0 || lastSaved == previous.elapsedMs) return;
        if(getWritableDatabase().update("sessions",values(previous,"Recording"),"_id=?",new String[]{Long.toString(id)})!=1)throw new IllegalStateException("Active session missing");
        lastSaved = previous.elapsedMs;
    }
    void finish(String reason) {
        if (id < 0) return;
        if(getWritableDatabase().update("sessions",values(previous,reason),"_id=?",new String[]{Long.toString(id)})!=1)throw new IllegalStateException("Active session missing");
        if (windows!=null) windows.boundary();
        id = -1; previous = null; analysis=null;
    }
    private ContentValues values(BatterySnapshot s, String state) {
        ContentValues v = new ContentValues();
        long duration=Math.max(0,s.elapsedMs-startElapsed);
        v.put("end_wall",lastWall); v.put("duration_ms",duration);
        putFinite(v,"end_level",s.percent); putCounter(v,"end_q",s.chargeUah);
        v.put("covered_ms",covered); v.put("mah",mah); v.put("wh",wh); v.put("state",state);
        v.put("on_ms",analysis.onMs); v.put("off_ms",analysis.offMs);
        v.put("sleep_ms",analysis.sleepMs); v.put("awake_ms",analysis.awakeMs);
        v.put("on_counter_ms",analysis.onCounterMs); v.put("off_counter_ms",analysis.offCounterMs);
        v.put("on_mah",analysis.onMah); v.put("off_mah",analysis.offMah);
        putFinite(v,"peak_w",analysis.peakWatts); putFinite(v,"max_temp",analysis.maxTemp);
        double cap="Charging".equals(mode) && ("Stopped".equals(state)||"Completed".equals(state))
                ? BatteryAnalysis.capacity(startLevel,s.percent,startQ,s.chargeUah,duration,analysis.counterReliable) : Double.NaN;
        putFinite(v,"capacity_mah",cap);
        return v;
    }
    private static void putFinite(ContentValues v,String k,double d) {
        if (Double.isFinite(d)) v.put(k,d); else v.putNull(k);
    }
    private static void putCounter(ContentValues v,String k,long q) {
        if (q == CurrentCalibration.MISSING) v.putNull(k); else v.put(k,q);
    }
    private static String minutes(long ms){return String.format(Locale.getDefault(),"%.1f min",ms/60000.0);}
    private static String rate(double mah,long ms){return ms>0?String.format(Locale.getDefault(),"%.1f mA over %s",mah*3600000.0/ms,minutes(ms)):"Unavailable";}
    private static double number(Cursor c,int index){return c.isNull(index)?Double.NaN:c.getDouble(index);}
    List<SessionEntry> history() {return history(null,null);}
    List<SessionEntry> history(String first,String second) {
        checkpoint();
        List<SessionEntry> rows = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT mode,start_wall,duration_ms,start_level,end_level,covered_ms,mah,wh,start_q,end_q,state,on_ms,off_ms,sleep_ms,awake_ms,on_counter_ms,off_counter_ms,on_mah,off_mah,peak_w,max_temp,capacity_mah,_id,uid FROM sessions"+(first==null?" ORDER BY _id DESC LIMIT 100":" WHERE uid IN (?,?)"),first==null?null:new String[]{first,second==null?first:second})) {
            while(c.moveToNext()) {
                long duration = c.getLong(2), coveredMs=c.getLong(5);
                String levels = c.isNull(3)||c.isNull(4) ? "Level unavailable" : String.format(Locale.US,"%.0f%% → %.0f%%",c.getDouble(3),c.getDouble(4));
                String counter = c.isNull(8)||c.isNull(9) ? "Counter unavailable" : String.format(Locale.US,"Raw counter change: %+.1f mAh",(c.getLong(9)-c.getLong(8))/1000.0);
                StringBuilder row=new StringBuilder(c.getString(0)+" · "+c.getString(10)+"\n"+DateFormat.getDateTimeInstance().format(new Date(c.getLong(1)))+"\n"+levels+" · "+minutes(duration)+"\n"+(coveredMs>0?String.format(Locale.US,"Sampled: %.2f mAh / %.3f Wh · %.0f%% coverage",c.getDouble(6),c.getDouble(7),duration>0?100.0*coveredMs/duration:0):"Sampled energy unavailable · 0% coverage")+"\n"+counter);
                if(SessionMode.direction(c.getString(0))==0)row.append("\nNet counter change only; directional energy unavailable for this state.");
                if(coveredMs>0)row.append(String.format(Locale.getDefault(),"\nSampled average: %.2f W / %.1f mA",c.getDouble(7)*3600000.0/coveredMs,c.getDouble(6)*3600000.0/coveredMs));
                if(duration>0&&!c.isNull(3)&&!c.isNull(4)){
                    double change=c.getDouble(4)-c.getDouble(3), rate=change*3600000.0/duration;
                    row.append(String.format(Locale.getDefault(),"\nLevel change: %+.2f%%/h",rate));
                    if("Recording".equals(c.getString(10))&&duration>=600000&&Math.abs(change)>=3&&SessionMode.direction(c.getString(0))*change>0){
                        double level=c.getDouble(4), hours=rate>0?(100-level)/rate:level/(-rate);
                        if(hours>0&&hours<=168)row.append(String.format(Locale.getDefault(),"\nAt session-average rate: ~%.1f h to %s (rough estimate)",hours,rate>0?"full":"empty"));
                    }
                }
                if(!c.isNull(11)){
                    long on=c.getLong(11),off=c.getLong(12),sleep=c.getLong(13),awake=c.getLong(14);
                    row.append("\nObserved screen on: ").append(minutes(on)).append(" · off: ").append(minutes(off));
                    row.append("\nScreen transition/unknown: ").append(minutes(Math.max(0,duration-on-off)));
                    row.append("\nDeep sleep: ").append(minutes(sleep)).append(" · awake: ").append(minutes(awake));
                    if(sleep+awake>0)row.append(String.format(Locale.getDefault()," (%.0f%% sleep)",100.0*sleep/(sleep+awake)));
                    row.append("\nScreen-on counter rate: ").append(rate(c.getDouble(17),c.getLong(15)));
                    row.append("\nScreen-off counter rate: ").append(rate(c.getDouble(18),c.getLong(16)));
                    if(!c.isNull(19))row.append(String.format(Locale.getDefault(),"\nObserved peak: %.2f W",c.getDouble(19)));
                    if(!c.isNull(20))row.append(String.format(Locale.getDefault()," · max %.1f °C",c.getDouble(20)));
                    if(!c.isNull(21))row.append(String.format(Locale.getDefault(),"\nCapacity estimate: %.0f mAh",c.getDouble(21)));
                }
                SessionSummary summary=new SessionSummary(c.getLong(22),c.getString(0),c.getString(10),c.getLong(1),duration,coveredMs,c.getDouble(6),c.getDouble(7),c.getString(23));
                rows.add(new SessionEntry(summary,levels,row.toString(),number(c,3),number(c,4),
                        (number(c,9)-number(c,8))/1000.0,number(c,11),number(c,12),number(c,13),number(c,14),
                        number(c,15),number(c,16),number(c,17),number(c,18),number(c,19),number(c,20),number(c,21)));
            }
        }
        return rows;
    }
    List<SessionSummary> summaries() {
        checkpoint();
        List<SessionSummary> result=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT _id,mode,state,start_wall,duration_ms,covered_ms,mah,wh,uid FROM sessions ORDER BY _id DESC LIMIT 100",null)){
            while(c.moveToNext())result.add(new SessionSummary(c.getLong(0),c.getString(1),c.getString(2),c.getLong(3),c.getLong(4),c.getLong(5),c.getDouble(6),c.getDouble(7),c.getString(8)));
        }
        return result;
    }
    boolean deleteSession(String uid) {
        return getWritableDatabase().delete("sessions","uid=? AND state<>?",new String[]{uid,"Recording"})==1;
    }
    void exportTo(java.io.OutputStream output,boolean csv) throws java.io.IOException,org.json.JSONException {
        checkpoint(); SessionArchive.write(getReadableDatabase(),output,csv);
    }
    int restoreFrom(java.io.InputStream input) throws java.io.IOException,org.json.JSONException {
        return SessionArchive.restore(getWritableDatabase(),input);
    }
    BatteryUsage batteryUsage(double level,int design) {
        // Do not checkpoint just to read a report. The live row is supplied from memory.
        DrainSummary recent = new DrainSummary();
        SessionSummary session = null;
        long now = System.currentTimeMillis(), day = 86_400_000L;
        DrainSummary today = new DrainSummary(), week = new DrainSummary();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT start_wall,duration_ms,start_level,end_level,on_ms,off_ms,on_counter_ms,"
                + "off_counter_ms,on_mah,off_mah,awake_ms,sleep_ms,_id,uid,state,start_q,end_q FROM sessions "
                + "WHERE mode='Discharging' AND state IN ('Completed','Stopped') "
                + "AND (start_wall >= ? OR _id=(SELECT _id FROM sessions WHERE mode='Discharging' "
                + "AND state IN ('Completed','Stopped') AND duration_ms>0 AND ABS(end_wall-start_wall-duration_ms)<60000 "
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
                week.observeCapacity(c.getLong(1),number(c,2),number(c,3),number(c,15),number(c,16));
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
                    week.observeCapacity(duration,startLevel,previous.percent,startQ,previous.chargeUah);
                }
            }
        }
        return new BatteryUsage(recent,today,week,session,level,health(design));
    }

    private void addCurrent(DrainSummary summary,long duration) {
        summary.add(duration,startLevel,previous.percent,analysis.onMs,analysis.offMs,
                analysis.onCounterMs,analysis.offCounterMs,analysis.onMah,analysis.offMah,
                analysis.awakeMs,analysis.sleepMs);
    }

    private static void addDischarge(DrainSummary summary, Cursor c) {
        summary.add(c.getLong(1),number(c,2),number(c,3),c.getLong(4),c.getLong(5),c.getLong(6),
                c.getLong(7),number(c,8),number(c,9),c.getLong(10),c.getLong(11));
    }

    HealthReport health(int designMah) {
        double[] estimates=new double[20];int n=0;
        try(Cursor c=getReadableDatabase().rawQuery("SELECT capacity_mah FROM sessions WHERE capacity_mah IS NOT NULL AND mode='Charging' AND state IN ('Completed','Stopped') ORDER BY _id DESC LIMIT 20",null)){
            while(c.moveToNext())estimates[n++]=c.getDouble(0);
        }
        return new HealthReport(designMah,java.util.Arrays.copyOf(estimates,n));
    }
}
