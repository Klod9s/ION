package com.ion.batterymonitor.monitoring;

import android.content.ContentValues;
import android.util.JsonReader;
import android.util.JsonToken;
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
    private static final String PLUG=PlugTimes.SELECT+","+String.join(",",PlugTimes.HEALTH);
    private static boolean plugKey(String key){
        return java.util.Arrays.asList(PlugTimes.FIELDS).contains(key)||java.util.Arrays.asList(PlugTimes.HEALTH).contains(key);
    }
    private static boolean decimal(String k){
        return k.equals("start_level")||k.equals("end_level")||k.equals("mah")||k.equals("wh")||k.equals("on_mah")||k.equals("off_mah")||k.equals("peak_w")||k.equals("max_temp")||k.equals("capacity_mah");
    }
    /** Stream into a bounded staging file; callers publish only a complete archive. */
    static void write(SQLiteDatabase db,OutputStream out,boolean csv)throws IOException,JSONException{
        write(db,out,csv,null);
    }
    static void write(SQLiteDatabase db,OutputStream out,boolean csv,java.util.Set<String> ids)throws IOException,JSONException{
        write(db,out,csv,ids,java.util.Collections.emptyMap());
    }
    private static String selection(String column,java.util.Set<String> ids,String[] args){
        if(ids!=null && ids.isEmpty())return " AND 0";
        return args==null ? "" : " AND "+column+" IN ("+String.join(",",java.util.Collections.nCopies(args.length,"?"))+")";
    }
    static void write(SQLiteDatabase db,OutputStream out,boolean csv,java.util.Set<String> ids,java.util.Map<String,?> groups)throws IOException,JSONException{
        // Keep small selections inside SQLite so unrelated curves and windows
        // never enter the cursor. Larger groups retain the bounded streaming path.
        String[] args=ids!=null && !ids.isEmpty() && ids.size()<=900 ? ids.toArray(new String[0]) : null;
        BoundedOutput sink=new BoundedOutput(out);
        sink.text(csv?SELECT+","+PlugTimes.SELECT+"\n":"{\"format\":\"ION-sessions\",\"version\":1,\"sessions\":[");
        try(Cursor c=db.rawQuery("SELECT "+SELECT+(csv?","+PlugTimes.SELECT:",charge_curve,usage_origin,level_ms,charge_times,off_awake_ms,off_sleep_ms,"+MonitorCharge.SELECT+","+PLUG+",idle_blocks")+" FROM sessions WHERE state<>'Recording'"+selection("uid",ids,args)+" ORDER BY _id",args)){
            int count=0;
            while(c.moveToNext()){
                if(ids!=null&&!ids.contains(c.getString(0)))continue;
                if(++count>MAX_ROWS)throw new IOException("Archive limit exceeded");
                JSONObject row=csv?null:new JSONObject();
                StringBuilder line=csv?new StringBuilder():null;
                for(int i=0;i<FIELDS.length;i++){
                    Object value=c.isNull(i)?JSONObject.NULL:i<3?c.getString(i):decimal(FIELDS[i])?Double.valueOf(c.getDouble(i)):(Object)Long.valueOf(c.getLong(i));
                    if(csv){if(i>0)line.append(',');if(value!=JSONObject.NULL)line.append(value);}
                    else row.put(FIELDS[i],value);
                }
                int extra=FIELDS.length+(csv?0:6+MonitorCharge.FIELDS.length);
                for(String[] fields:new String[][]{PlugTimes.FIELDS,PlugTimes.HEALTH}){
                    if(csv && fields==PlugTimes.HEALTH)break;
                    for(String key:fields){
                        int col=extra++;
                        if(csv)line.append(',');
                        if(c.isNull(col))continue;
                        Object value=key.endsWith("_ms")||key.endsWith("_q")
                                ?(Object)Long.valueOf(c.getLong(col)):Double.valueOf(c.getDouble(col));
                        if(csv)line.append(value);else row.put(key,value);
                    }
                }
                if(csv)sink.text(line.append('\n').toString());
                else {
                    if(!c.isNull(FIELDS.length))row.put("charge_curve",c.getString(FIELDS.length));
                    if(!c.isNull(FIELDS.length+1))row.put("usage_origin",c.getString(FIELDS.length+1));
                    if(!c.isNull(FIELDS.length+2))row.put("level_ms",c.getLong(FIELDS.length+2));
                    if(!c.isNull(FIELDS.length+3))row.put("charge_times",c.getString(FIELDS.length+3));
                    if(!c.isNull(FIELDS.length+4))row.put("off_awake_ms",c.getLong(FIELDS.length+4));
                    if(!c.isNull(FIELDS.length+5))row.put("off_sleep_ms",c.getLong(FIELDS.length+5));
                    for(int i=0;i<MonitorCharge.FIELDS.length;i++){
                        int column=FIELDS.length+6+i;
                        if(c.isNull(column))continue;
                        String key=MonitorCharge.FIELDS[i];
                        if(key.endsWith("_ms"))row.put(key,c.getLong(column));
                        else row.put(key,c.getDouble(column));
                    }
                    if(!c.isNull(extra))row.put("idle_blocks",c.getString(extra));
                    Object group=groups.get(c.getString(0));
                    if(group instanceof String&&!((String)group).isEmpty())row.put("custom_group",group);
                    if(count>1)sink.text(",");
                    sink.text(row.toString());
                }
            }
        }
        if(!csv){
            sink.text("],\"drain_windows\":[");
            java.util.Map<String,Long> lastEnd=new java.util.HashMap<>();
            try(Cursor c=db.rawQuery("SELECT w.uid,w.start_wall,w.duration,w.uah FROM drain_windows w JOIN sessions s ON s.uid=w.uid WHERE s.state<>'Recording' AND w.start_wall>=s.start_wall AND w.start_wall+w.duration<=s.end_wall"+selection("w.uid",ids,args)+" ORDER BY w.start_wall,w._id",args)){
                int count=0;
                while(c.moveToNext()){
                    String uid=c.getString(0);long start=c.getLong(1);int duration=c.getInt(2),uah=c.getInt(3);
                    if(ids!=null&&!ids.contains(uid))continue;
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
        return restore(db,input,new java.util.HashMap<>());
    }
    static int restore(SQLiteDatabase db,InputStream input,java.util.Map<String,String> groups)throws IOException,JSONException{
        java.util.Map<String,String> importedGroups=new java.util.HashMap<>();
        // The provider is staged separately. Cap the reader as well for direct imports.
        InputStream limited=new FilterInputStream(input){
            int remaining=MAX_BYTES;
            @Override public int read(byte[] bytes,int offset,int length)throws IOException{
                int n=super.read(bytes,offset,Math.min(length,remaining+1));
                if(n>remaining)throw new IOException("Archive exceeds size limit");
                if(n>0)remaining-=n;
                return n;
            }
            @Override public int read()throws IOException{
                int b=super.read();
                if(b>=0 && --remaining<0)throw new IOException("Archive exceeds size limit");
                return b;
            }
        };
        JsonReader reader=new JsonReader(new InputStreamReader(limited,StandardCharsets.UTF_8));
        java.util.Map<String,ContentValues> accepted=new java.util.HashMap<>();
        java.util.List<DrainWindows.Window> windows=new java.util.ArrayList<>();
        java.util.Set<String> keys=new java.util.HashSet<>();
        int imported=0;
        db.beginTransaction();
        try{
            reader.beginObject();
            while(reader.hasNext()){
                String key=reader.nextName();
                if(!keys.add(key))throw bad();
                switch(key){
                    case "format":
                        if(!"ION-sessions".equals(reader.nextString()))throw bad();
                        break;
                    case "version":
                        if(reader.peek()!=JsonToken.NUMBER||reader.nextDouble()!=1)throw bad();
                        break;
                    case "sessions":
                        reader.beginArray();
                        while(reader.hasNext()){
                            if(accepted.size()>=MAX_ROWS)throw bad();
                            JSONObject row=readSession(reader);
                            ContentValues v=validate(row);
                            String uid=v.getAsString("uid");
                            if(accepted.put(uid,v)!=null)throw bad();
                            if(db.insertWithOnConflict("sessions",null,v,SQLiteDatabase.CONFLICT_IGNORE)!=-1){
                                imported++;
                                Object group=row.opt("custom_group");
                                if(group instanceof String&&validGroup((String)group))importedGroups.put(uid,((String)group).trim());
                            }
                            // Keep only identity and bounds for windows, independent of field order.
                            for(String field:FIELDS)if(!field.equals("uid")&&!field.equals("start_wall")
                                    &&!field.equals("end_wall")&&!field.equals("duration_ms")&&!field.equals("mode"))v.remove(field);
                            v.remove("idle_blocks");v.remove("charge_curve");v.remove("charge_times");
                            v.remove("off_awake_ms");v.remove("off_sleep_ms");
                            for(String field:MonitorCharge.FIELDS)v.remove(field);
                            for(String field:PlugTimes.FIELDS)v.remove(field);
                            for(String field:PlugTimes.HEALTH)v.remove(field);
                        }
                        reader.endArray();
                        break;
                    case "drain_windows":
                        reader.beginArray();
                        while(reader.hasNext()){
                            if(windows.size()>=32768)throw bad();
                            reader.beginArray();
                            if(reader.peek()!=JsonToken.STRING)throw bad();
                            String uid=reader.nextString();
                            long start=integer(reader),duration=integer(reader),uah=integer(reader);
                            if(duration<=0||duration>66000||uah<0||uah>Integer.MAX_VALUE)throw bad();
                            reader.endArray();
                            windows.add(new DrainWindows.Window(uid,start,(int)duration,(int)uah));
                        }
                        reader.endArray();
                        break;
                    default:reader.skipValue();
                }
            }
            reader.endObject();
            if(reader.peek()!=JsonToken.END_DOCUMENT||!keys.contains("format")||!keys.contains("version")
                    ||!keys.contains("sessions"))throw bad();
            restoreWindows(db,windows,accepted);
            db.setTransactionSuccessful();
        }catch(IllegalStateException|NumberFormatException malformed){throw bad();}
        finally{db.endTransaction();}
        groups.putAll(importedGroups);
        return imported;
    }
    static boolean validGroup(String raw){
        String name=raw.trim();
        if(name.isEmpty()||name.length()>48||name.startsWith("@"))return false;
        for(int i=0;i<name.length();i++)if(Character.isISOControl(name.charAt(i)))return false;
        for(String reserved:new String[]{"All","All sessions","Charging","Discharging","Ungrouped","New group","Edit group"})
            if(reserved.equalsIgnoreCase(name))return false;
        return true;
    }
    private static long integer(JsonReader reader)throws IOException,JSONException{
        if(reader.peek()!=JsonToken.NUMBER)throw bad();
        return whole(reader.nextDouble());
    }
    private static JSONObject readSession(JsonReader reader)throws IOException,JSONException{
        JSONObject row=new JSONObject();
        reader.beginObject();
        while(reader.hasNext()){
            String key=reader.nextName();
            if(row.has(key))throw bad();
            switch(reader.peek()){
                case NULL:reader.nextNull();row.put(key,JSONObject.NULL);break;
                case NUMBER:row.put(key,reader.nextDouble());break;
                case STRING:row.put(key,reader.nextString());break;
                default:
                    if(key.equals("idle_blocks")||plugKey(key)||java.util.Arrays.asList(MonitorCharge.FIELDS).contains(key)
                            ||key.equals("usage_origin")||key.equals("charge_curve")||key.equals("charge_times")
                            ||key.equals("level_ms")||key.equals("off_awake_ms")||key.equals("off_sleep_ms"))throw bad();
                    reader.skipValue();
            }
        }
        reader.endObject();
        return row;
    }
    private static void restoreWindows(SQLiteDatabase db,java.util.List<DrainWindows.Window> windows,
            java.util.Map<String,ContentValues> sessions)throws JSONException{
        java.util.Map<String,Long> lastEnd=new java.util.HashMap<>();
        ContentValues values=new ContentValues(4);
        for(DrainWindows.Window row:windows){
            String uid=row.uid;
            long start=row.start,duration=row.duration,uah=row.uah;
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
            // rawQuery binds strings. The computed endpoint has no SQLite column
            // affinity, so explicitly compare it to a numeric timestamp.
            long keepId=0;
            int matches=0;
            try(Cursor c=db.rawQuery("SELECT _id,start_wall,duration,uah FROM drain_windows "
                    +"WHERE uid=? AND start_wall>? AND start_wall<? AND start_wall+duration>CAST(? AS INTEGER)",
                    new String[]{uid,Long.toString(start-DrainWindows.MAX_DURATION_MS),Long.toString(start+duration),Long.toString(start)})){
                while(c.moveToNext()){
                    if(c.getLong(1)!=start||c.getLong(2)!=duration||c.getLong(3)!=uah)throw bad();
                    if(matches++==0)keepId=c.getLong(0);
                }
            }
            // Earlier builds could reinsert the same row on every restore.
            // Repair only exact copies after checking all overlaps for conflicts.
            if(matches>1)db.execSQL("DELETE FROM drain_windows WHERE uid=? AND start_wall=? "
                    +"AND duration=? AND uah=? AND _id<>?",new Object[]{uid,start,duration,uah,keepId});
            if(matches>0)continue;
            values.put("uid",uid);values.put("start_wall",start);values.put("duration",duration);values.put("uah",uah);
            db.insertOrThrow("drain_windows",null,values);
        }
        if(!windows.isEmpty())DrainWindowStore.prune(db);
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
    private static void restoreMonitorCharge(JSONObject row,ContentValues v,long levelMs)throws JSONException{
        boolean present=false;
        for(String key:MonitorCharge.FIELDS){
            if(!row.has(key))continue;
            present=true;
            Object value=row.get(key);
            if(!(value instanceof Number))throw bad();
            if(key.endsWith("_ms"))v.put(key,whole(value));
            else v.put(key,((Number)value).doubleValue());
        }
        if(!present)return;
        for(String key:MonitorCharge.FIELDS)if(!v.containsKey(key))throw bad();
        Long on=v.getAsLong("on_ms"),off=v.getAsLong("off_ms");
        Long onRaw=v.getAsLong("on_counter_ms"),offRaw=v.getAsLong("off_counter_ms");
        MonitorCharge m=new MonitorCharge(v.getAsLong("monitor_counter_ms"),v.getAsLong("monitor_on_counter_ms"),
                v.getAsLong("monitor_off_counter_ms"),v.getAsLong("monitor_level_ms"),
                v.getAsDouble("monitor_mah"),v.getAsDouble("monitor_on_mah"),v.getAsDouble("monitor_off_mah"));
        if(SessionMode.direction(v.getAsString("mode"))==0 || on==null || off==null
                || onRaw==null || offRaw==null || m.onCovered<onRaw || m.offCovered<offRaw
                || !m.valid(levelMs,on,off))throw bad();
    }
    private static PlugTimes restorePlug(JSONObject row,ContentValues v,long duration,long levelMs,long covered)throws JSONException{
        boolean present=false,proof=false;
        for(String[] fields:new String[][]{PlugTimes.FIELDS,PlugTimes.HEALTH}){
            for(String k:fields){
                if(!row.has(k))continue;
                present=true;
                if(fields==PlugTimes.HEALTH)proof=true;
                Object value=row.get(k);
                if(!(value instanceof Number))throw bad();
                if(k.endsWith("_ms") || k.endsWith("_q"))v.put(k,whole(value));
                else {
                    double x=((Number)value).doubleValue();
                    if(!Double.isFinite(x))throw bad();
                    v.put(k,x);
                }
            }
        }
        if(!present)return null;
        if(!"Charging".equals(v.getAsString("mode")) || !v.containsKey("charging_ms")
                || !v.containsKey("full_ms") || !v.containsKey("charge_sample_ms"))throw bad();
        if(v.containsKey("charge_high_ms") && v.getAsLong("charge_high_ms")<0)throw bad();
        PlugTimes p=new PlugTimes(v.getAsLong("charging_ms"),v.getAsLong("full_ms"),v.getAsLong("charge_sample_ms"),
                row.optDouble("charge_gain",Double.NaN),row.optDouble("charge_high_gain",Double.NaN),
                v.containsKey("charge_high_ms")?v.getAsLong("charge_high_ms"):-1);
        if(!p.valid(duration,levelMs,covered) || proof!=(v.getAsDouble("capacity_mah")!=null))throw bad();
        if(proof){
            for(String k:PlugTimes.HEALTH)if(!v.containsKey(k))throw bad();
            if(v.getAsLong("health_ms")>p.sampleMs)throw bad();
        }
        if(v.containsKey("monitor_counter_ms") && v.getAsLong("monitor_counter_ms")>p.sampleMs)throw bad();
        return p;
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
        if(row.has("off_awake_ms")||row.has("off_sleep_ms")){
            long offAwake=whole(row.get("off_awake_ms")),offSleep=whole(row.get("off_sleep_ms"));
            if(off==null||offAwake<0||offSleep<0||offAwake+offSleep>off)throw bad();
            v.put("off_awake_ms",offAwake);
            v.put("off_sleep_ms",offSleep);
        }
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
        if(row.has("idle_blocks")){
            Object data=row.get("idle_blocks");
            if(!(data instanceof String)||!"Discharging".equals(v.getAsString("mode"))||off==null)throw bad();
            try{IdlePeriods.read((String)data,levelMs,off,0,null);}
            catch(IllegalArgumentException invalid){throw bad();}
            v.put("idle_blocks",(String)data);
        }
        restoreMonitorCharge(row,v,levelMs);
        PlugTimes plug=restorePlug(row,v,duration,levelMs,covered);
        Double capacity=v.getAsDouble("capacity_mah");
        if(capacity!=null){
            if(!"Charging".equals(v.getAsString("mode"))||"Interrupted".equals(v.getAsString("state")))throw bad();
            Double startLevel=v.getAsDouble("start_level"),endLevel=v.getAsDouble("end_level");
            Long startQ=v.getAsLong("start_q"),endQ=v.getAsLong("end_q");
            long measured=duration;
            if(plug!=null){
                startLevel=v.getAsDouble("health_start_level");endLevel=v.getAsDouble("health_end_level");
                startQ=v.getAsLong("health_start_q");endQ=v.getAsLong("health_end_q");
                measured=v.getAsLong("health_ms");
            }
            if(startLevel==null||endLevel==null||startQ==null||endQ==null)throw bad();
            double calculated=BatteryAnalysis.capacity(startLevel,endLevel,startQ,endQ,measured,true);
            if(!Double.isFinite(calculated)||Math.abs(calculated-capacity)>0.01)throw bad();
        }
        if(row.has("usage_origin")&&!row.isNull("usage_origin")){
            Object token=row.get("usage_origin");
            if(!(token instanceof String)||!((String)token).matches("[0-9a-f]{32}"))throw bad();
            v.put("usage_origin",(String)token);
        }
        if(row.has("charge_times")&&!row.isNull("charge_times")){
            Object data=row.get("charge_times");
            if(!(data instanceof String)||!"Charging".equals(v.getAsString("mode")))throw bad();
            try{v.put("charge_times",ChargeTiming.decode((String)data,plug==null?levelMs:plug.sampleMs).encode());}
            catch(IllegalArgumentException invalid){throw bad();}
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
