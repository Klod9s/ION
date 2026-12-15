package com.ion.batterymonitor.monitoring;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Versioned, local session archive; fixed fields and atomic restore. */
final class SessionArchive {
    private static final int MAX_ROWS=10000, MAX_BYTES=12*1024*1024;
    private static final String[] FIELDS={"uid","mode","state","start_wall","end_wall","duration_ms","start_level","end_level","covered_ms","mah","wh","start_q","end_q","on_ms","off_ms","sleep_ms","awake_ms","on_counter_ms","off_counter_ms","on_mah","off_mah","peak_w","max_temp","capacity_mah"};
    private static final String SELECT=String.join(",",FIELDS);
    private static boolean decimal(String k){
        return k.equals("start_level")||k.equals("end_level")||k.equals("mah")||k.equals("wh")||k.equals("on_mah")||k.equals("off_mah")||k.equals("peak_w")||k.equals("max_temp")||k.equals("capacity_mah");
    }
    /** Stream into a bounded staging file; callers publish only a complete archive. */
    static void write(SQLiteDatabase db,OutputStream out,boolean csv)throws IOException,JSONException{
        BoundedOutput sink=new BoundedOutput(out);
        sink.text(csv?SELECT+"\n":"{\"format\":\"ION-sessions\",\"version\":1,\"sessions\":[");
        try(Cursor c=db.rawQuery("SELECT "+SELECT+(csv?"":",charge_curve,usage_origin,level_ms")+" FROM sessions WHERE state<>'Recording' ORDER BY _id",null)){
            int count=0;
            while(c.moveToNext()){
                if(++count>MAX_ROWS)throw new IOException("Archive limit exceeded");
                JSONObject row=csv?null:new JSONObject();
                StringBuilder line=csv?new StringBuilder():null;
                for(int i=0;i<FIELDS.length;i++){
                    Object value=c.isNull(i)?JSONObject.NULL:i<3?c.getString(i):decimal(FIELDS[i])?Double.valueOf(c.getDouble(i)):(Object)Long.valueOf(c.getLong(i));
                    if(csv){if(i>0)line.append(',');if(value!=JSONObject.NULL)line.append(value);}
                    else row.put(FIELDS[i],value);
                }
                if(csv)sink.text(line.append('\n').toString());
                else {
                    if(!c.isNull(FIELDS.length))row.put("charge_curve",c.getString(FIELDS.length));
                    if(!c.isNull(FIELDS.length+1))row.put("usage_origin",c.getString(FIELDS.length+1));
                    if(!c.isNull(FIELDS.length+2))row.put("level_ms",c.getLong(FIELDS.length+2));
                    if(count>1)sink.text(",");
                    sink.text(row.toString());
                }
            }
        }
        if(!csv){
            sink.text("],\"drain_windows\":[");
            java.util.Map<String,Long> lastEnd=new java.util.HashMap<>();
            try(Cursor c=db.rawQuery("SELECT w.uid,w.start_wall,w.duration,w.uah FROM drain_windows w JOIN sessions s ON s.uid=w.uid WHERE s.state<>'Recording' AND w.start_wall>=s.start_wall AND w.start_wall+w.duration<=s.end_wall ORDER BY w.start_wall,w._id",null)){
                int count=0;
                while(c.moveToNext()){
                    String uid=c.getString(0);long start=c.getLong(1);int duration=c.getInt(2),uah=c.getInt(3);
                    Long last=lastEnd.get(uid);
                    // Older v5 data may contain overlapping windows after a clock adjustment.
                    // Only nonoverlapping, physically plausible intervals can be safely restored.
                    if(start<=0||duration<=0||duration>66000||uah<0||uah>70000.0*duration/3600+5000||last!=null&&start<last)continue;
                    lastEnd.put(uid,start+duration);
                    if(++count>32768)throw new IOException("Window limit exceeded");
                    if(count>1)sink.text(",");
                    sink.text(new JSONArray().put(uid).put(start).put(duration).put(uah).toString());
                }
            }
            sink.text("]}");
        }
        out.flush();
    }
    private static final class BoundedOutput {
        final OutputStream out;int count;
        BoundedOutput(OutputStream out){this.out=out;}
        void text(String value)throws IOException{
            byte[] bytes=value.getBytes(StandardCharsets.UTF_8);
            if(bytes.length>MAX_BYTES-count)throw new IOException("Archive exceeds size limit");
            out.write(bytes);count+=bytes.length;
        }
    }
    private static JSONException bad(){return new JSONException("Invalid ION session archive");}
    static int restore(SQLiteDatabase db,InputStream input)throws IOException,JSONException{
        ByteArrayOutputStream data=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
        while((n=input.read(buf))!=-1){if(n>MAX_BYTES-data.size())throw new IOException("Archive exceeds size limit");data.write(buf,0,n);}
        JSONObject root=new JSONObject(data.toString("UTF-8"));
        if(!"ION-sessions".equals(root.optString("format"))||root.optInt("version")!=1)throw bad();
        JSONArray rows=root.getJSONArray("sessions");if(rows.length()>MAX_ROWS)throw bad();
        JSONArray windows=root.has("drain_windows")?root.getJSONArray("drain_windows"):new JSONArray();
        if(windows.length()>32768)throw bad();
        java.util.Map<String,ContentValues> accepted=new java.util.HashMap<>();
        int imported=0;
        db.beginTransaction();
        try{
            for(int i=0;i<rows.length();i++){
                ContentValues v=validate(rows.getJSONObject(i));
                String uid=v.getAsString("uid");
                if(accepted.put(uid,v)!=null)throw bad();
                // Stable session identifier makes repeated restore idempotent.
                if(db.insertWithOnConflict("sessions",null,v,SQLiteDatabase.CONFLICT_IGNORE)!=-1)imported++;
            }
            restoreWindows(db,windows,accepted);
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        return imported;
    }
    private static void restoreWindows(SQLiteDatabase db,JSONArray windows,java.util.Map<String,ContentValues> sessions)throws JSONException{
        java.util.Map<String,Long> lastEnd=new java.util.HashMap<>();
        ContentValues values=new ContentValues(4);
        for(int i=0;i<windows.length();i++){
            JSONArray row=windows.getJSONArray(i);
            if(row.length()!=4||!(row.get(0) instanceof String))throw bad();
            String uid=row.getString(0);
            long start=whole(row.get(1)),duration=whole(row.get(2)),uah=whole(row.get(3));
            ContentValues session=sessions.get(uid);
            if(session==null||!"Discharging".equals(session.getAsString("mode"))||start<=0||duration<=0||duration>66000
                    ||uah<0||uah>70000.0*duration/3600+5000)throw bad();
            long first=session.getAsLong("start_wall"),length=session.getAsLong("duration_ms"),end=session.getAsLong("end_wall");
            if(start<first||start>end||duration>end-start)throw bad();
            Long last=lastEnd.put(uid,start+duration);
            if(last!=null&&start<last)throw bad();
            // Existing sessions must match the archived time range. Never attach data to a conflicting UID.
            try(Cursor c=db.rawQuery("SELECT mode,start_wall,duration_ms,end_wall,usage_origin FROM sessions WHERE uid=?",new String[]{uid})){
                if(!c.moveToFirst()||!"Discharging".equals(c.getString(0))||c.getLong(1)!=first||c.getLong(2)!=length||c.getLong(3)!=end)throw bad();
                // An older or foreign archive cannot supplement a locally attributed record.
                if(!java.util.Objects.equals(c.getString(4),session.getAsString("usage_origin")))continue;
            }
            try(Cursor c=db.rawQuery("SELECT start_wall,duration,uah FROM drain_windows WHERE uid=? AND start_wall>? AND start_wall<? AND start_wall+duration>?",
                    new String[]{uid,Long.toString(start-66000),Long.toString(start+duration),Long.toString(start)})){
                if(c.moveToFirst()){
                    if(c.getLong(0)!=start||c.getLong(1)!=duration||c.getLong(2)!=uah||c.moveToNext())throw bad();
                    continue;
                }
            }
            values.put("uid",uid);values.put("start_wall",start);values.put("duration",duration);values.put("uah",uah);
            db.insertOrThrow("drain_windows",null,values);
        }
        if(windows.length()>0)DrainWindowStore.prune(db);
    }
    private static void validateScreenCharge(Long duration,Double charge)throws JSONException{
        if(charge==null)return;
        if(charge<0||duration==null&&charge>0||duration!=null&&(duration==0&&charge>0||charge>70000.0*duration/3600000+5))throw bad();
    }
    private static long whole(Object value)throws JSONException{
        if(!(value instanceof Number))throw bad();
        double d=((Number)value).doubleValue();
        if(!Double.isFinite(d)||Math.abs(d)>9e15||d!=Math.rint(d))throw bad();
        return ((Number)value).longValue();
    }
    private static ContentValues validate(JSONObject row)throws JSONException{
        ContentValues v=new ContentValues();
        for(int i=0;i<FIELDS.length;i++){
            String k=FIELDS[i];if(!row.has(k))throw bad();Object value=row.get(k);
            if(i<3){
                if(!(value instanceof String))throw bad();String s=(String)value;
                if(i==0&&!s.matches("[0-9a-f]{32}"))throw bad();
                if(i==1&&!SessionMode.of(s).equals(s))throw bad();
                if(i==2&&!s.equals("Completed")&&!s.equals("Stopped")&&!s.equals("Interrupted"))throw bad();
                v.put(k,s);continue;
            }
            if(value==JSONObject.NULL){
                if(k.equals("start_wall")||k.equals("end_wall")||k.equals("duration_ms")||k.equals("covered_ms")||k.equals("mah")||k.equals("wh"))throw bad();
                v.putNull(k);continue;
            }
            if(!(value instanceof Number))throw bad();double d=((Number)value).doubleValue();
            if(!Double.isFinite(d)||Math.abs(d)>9e15)throw bad();
            if(!k.equals("max_temp")&&d<0)throw bad();
            if(decimal(k)){
                if((k.equals("start_level")||k.equals("end_level"))&&d>100)throw bad();
                if(k.equals("capacity_mah")&&(d<500||d>30000))throw bad();
                if(k.equals("max_temp")&&(d< -40||d>120))throw bad();
                v.put(k,d);
            }else{
                if(d!=Math.rint(d))throw bad();
                if((k.equals("start_q")||k.equals("end_q"))&&(d<=0||d>100000000))throw bad();
                v.put(k,((Number)value).longValue());
            }
        }
        long duration=v.getAsLong("duration_ms"),covered=v.getAsLong("covered_ms");
        if(covered>duration||!EnergyInterval.validTotals(covered,v.getAsDouble("mah"),v.getAsDouble("wh")))throw bad();
        Double peak=v.getAsDouble("peak_w");if(peak!=null&&peak>300*(1+1e-9))throw bad();
        for(String k:new String[]{"on_ms","off_ms","awake_ms","sleep_ms","on_counter_ms","off_counter_ms"}){
            Long t=v.getAsLong(k);if(t!=null&&t>duration)throw bad();
        }
        Long on=v.getAsLong("on_ms"),off=v.getAsLong("off_ms"),awake=v.getAsLong("awake_ms"),sleep=v.getAsLong("sleep_ms");
        if(on!=null&&off!=null&&on+off>duration||awake!=null&&sleep!=null&&awake+sleep>duration)throw bad();
        Long onCount=v.getAsLong("on_counter_ms"),offCount=v.getAsLong("off_counter_ms");
        if(onCount!=null&&(on==null||onCount>on)||offCount!=null&&(off==null||offCount>off))throw bad();
        validateScreenCharge(onCount,v.getAsDouble("on_mah"));
        validateScreenCharge(offCount,v.getAsDouble("off_mah"));
        long levelMs=duration;
        if(row.has("level_ms")&&!row.isNull("level_ms")){
            levelMs=whole(row.get("level_ms"));
            if(levelMs<0||levelMs>duration||levelMs<covered)throw bad();
        }else if(awake!=null&&sleep!=null&&awake+sleep>=covered)levelMs=awake+sleep;
        v.put("level_ms",levelMs);
        Double capacity=v.getAsDouble("capacity_mah");
        if(capacity!=null){
            if(!"Charging".equals(v.getAsString("mode"))||"Interrupted".equals(v.getAsString("state")))throw bad();
            Double startLevel=v.getAsDouble("start_level"),endLevel=v.getAsDouble("end_level");
            Long startQ=v.getAsLong("start_q"),endQ=v.getAsLong("end_q");
            if(startLevel==null||endLevel==null||startQ==null||endQ==null)throw bad();
            double calculated=BatteryAnalysis.capacity(startLevel,endLevel,startQ,endQ,duration,true);
            if(!Double.isFinite(calculated)||Math.abs(calculated-capacity)>0.01)throw bad();
        }
        if(row.has("usage_origin")&&!row.isNull("usage_origin")){
            Object token=row.get("usage_origin");
            if(!(token instanceof String)||!((String)token).matches("[0-9a-f]{32}"))throw bad();
            v.put("usage_origin",(String)token);
        }
        if(row.has("charge_curve")&&!row.isNull("charge_curve")){
            Object curve=row.get("charge_curve");
            if(!(curve instanceof String)||!"Charging".equals(v.getAsString("mode")))throw bad();
            try{v.put("charge_curve",ChargeCurve.decode((String)curve).encode());}
            catch(IllegalArgumentException invalid){throw bad();}
        }
        return v;
    }
}
