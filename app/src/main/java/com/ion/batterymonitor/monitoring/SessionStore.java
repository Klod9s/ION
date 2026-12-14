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

/** All operations are owned by MonitoringEngine's worker. Bounded aggregate history. */
final class SessionStore extends SQLiteOpenHelper {
    private static final int VERSION = 1;
    private long id = -1, startWall, startElapsed, lastWall, covered, lastSaved;
    private double startLevel, mah, wh;
    private BatterySnapshot previous;
    private String mode;
    SessionStore(Context c) { super(c, "ion_sessions.db", null, VERSION); }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE sessions (_id INTEGER PRIMARY KEY, mode TEXT NOT NULL, start_wall INTEGER NOT NULL, end_wall INTEGER NOT NULL, duration_ms INTEGER NOT NULL, start_level REAL, end_level REAL, covered_ms INTEGER NOT NULL, mah REAL NOT NULL, wh REAL NOT NULL, start_q INTEGER, end_q INTEGER, state TEXT NOT NULL)");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new IllegalStateException("No migration from " + oldVersion);
    }
    void recover() {
        ContentValues v = new ContentValues(); v.put("state", "Interrupted");
        getWritableDatabase().update("sessions", v, "state=?", new String[]{"Recording"});
    }
    private static String mode(BatterySnapshot s) {
        return "Charging".equals(s.status) || "Discharging".equals(s.status) ? s.status : null;
    }
    void accept(BatterySnapshot s, long plannedDelay) {
        String next = mode(s);
        if (id >= 0 && !mode.equals(next)) finish("Completed");
        if (next == null) return;
        if (id < 0) {
            mode = next; startWall = lastWall = System.currentTimeMillis();
            startElapsed = lastSaved = s.elapsedMs; startLevel = s.percent; previous = s;
            covered = 0; mah = wh = 0;
            ContentValues v = values(s, "Recording");
            v.put("mode", mode); v.put("start_wall", startWall);
            putFinite(v,"start_level",startLevel); putCounter(v,"start_q",s.chargeUah);
            id = getWritableDatabase().insertOrThrow("sessions", null, v);
            return;
        }
        long dt = s.elapsedMs - previous.elapsedMs;
        double a = previous.milliamps, b = s.milliamps;
        boolean correctDirection = "Charging".equals(mode) ? a >= 0 && b >= 0 : a <= 0 && b <= 0;
        if (SamplingPolicy.canIntegrate(dt, plannedDelay, previous.calibration.equals(s.calibration))
                && correctDirection && Double.isFinite(previous.watts) && Double.isFinite(s.watts)) {
            covered += dt;
            mah += (Math.abs(a) + Math.abs(b)) * .5 * dt / 3600000.0;
            wh += (Math.abs(previous.watts) + Math.abs(s.watts)) * .5 * dt / 3600000.0;
        }
        previous = s; lastWall = System.currentTimeMillis();
        if (s.elapsedMs - lastSaved >= 30000) checkpoint();
    }
    void checkpoint() {
        if (id < 0) return;
        getWritableDatabase().update("sessions",values(previous,"Recording"),"_id=?",new String[]{Long.toString(id)});
        lastSaved = previous.elapsedMs;
    }
    void finish(String reason) {
        if (id < 0) return;
        getWritableDatabase().update("sessions",values(previous,reason),"_id=?",new String[]{Long.toString(id)});
        id = -1; previous = null;
    }
    private ContentValues values(BatterySnapshot s, String state) {
        ContentValues v = new ContentValues();
        v.put("end_wall",lastWall); v.put("duration_ms",Math.max(0,s.elapsedMs-startElapsed));
        putFinite(v,"end_level",s.percent); putCounter(v,"end_q",s.chargeUah);
        v.put("covered_ms",covered); v.put("mah",mah); v.put("wh",wh); v.put("state",state);
        return v;
    }
    private static void putFinite(ContentValues v,String k,double d) {
        if (Double.isFinite(d)) v.put(k,d); else v.putNull(k);
    }
    private static void putCounter(ContentValues v,String k,long q) {
        if (q == CurrentCalibration.MISSING) v.putNull(k); else v.put(k,q);
    }
    List<String> history() {
        checkpoint();
        List<String> rows = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT mode,start_wall,duration_ms,start_level,end_level,covered_ms,mah,wh,start_q,end_q,state FROM sessions ORDER BY _id DESC LIMIT 100",null)) {
            while(c.moveToNext()) {
                long duration = c.getLong(2);
                String levels = c.isNull(3)||c.isNull(4) ? "Level unavailable" : String.format(Locale.US,"%.0f%% → %.0f%%",c.getDouble(3),c.getDouble(4));
                String counter = c.isNull(8)||c.isNull(9) ? "Counter unavailable" : String.format(Locale.US,"Counter change: %+.1f mAh",(c.getLong(9)-c.getLong(8))/1000.0);
                rows.add(c.getString(0)+" · "+c.getString(10)+"\n"+DateFormat.getDateTimeInstance().format(new Date(c.getLong(1)))+"\n"+levels+" · "+duration/60000+" min\n"+String.format(Locale.US,"Sampled: %.2f mAh / %.3f Wh · %.0f%% coverage",c.getDouble(6),c.getDouble(7),duration>0?100.0*c.getLong(5)/duration:0)+"\n"+counter);
            }
        }
        return rows;
    }
}
