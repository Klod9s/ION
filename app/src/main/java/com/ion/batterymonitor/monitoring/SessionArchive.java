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
    static void write(SQLiteDatabase db,OutputStream out,boolean csv)throws IOException,JSONException{
        JSONArray rows=new JSONArray();StringBuilder table=csv?new StringBuilder(SELECT).append('\n'):null;
        try(Cursor c=db.rawQuery("SELECT "+SELECT+(csv?"":",charge_curve")+" FROM sessions WHERE state<>'Recording' ORDER BY _id",null)){
            if(c.getCount()>MAX_ROWS)throw new IOException("Archive limit exceeded");
            while(c.moveToNext()){
                JSONObject row=csv?null:new JSONObject();
                for(int i=0;i<FIELDS.length;i++){
                    Object value=c.isNull(i)?JSONObject.NULL:i<3?c.getString(i):decimal(FIELDS[i])?Double.valueOf(c.getDouble(i)):(Object)Long.valueOf(c.getLong(i));
                    if(csv){if(i>0)table.append(',');if(value!=JSONObject.NULL)table.append(value);}
                    else row.put(FIELDS[i],value);
                }
                if(csv)table.append('\n');else {if(!c.isNull(FIELDS.length))row.put("charge_curve",c.getString(FIELDS.length));rows.put(row);}
            }
        }
        byte[] bytes=(csv?table.toString():new JSONObject().put("format","ION-sessions").put("version",1).put("sessions",rows).toString()).getBytes(StandardCharsets.UTF_8);
        if(bytes.length>MAX_BYTES)throw new IOException("Archive exceeds size limit");
        out.write(bytes);out.flush();
    }
    private static JSONException bad(){return new JSONException("Invalid ION session archive");}
    static int restore(SQLiteDatabase db,InputStream input)throws IOException,JSONException{
        ByteArrayOutputStream data=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
        while((n=input.read(buf))!=-1){if(n>MAX_BYTES-data.size())throw new IOException("Archive exceeds size limit");data.write(buf,0,n);}
        JSONObject root=new JSONObject(data.toString("UTF-8"));
        if(!"ION-sessions".equals(root.optString("format"))||root.optInt("version")!=1)throw bad();
        JSONArray rows=root.getJSONArray("sessions");if(rows.length()>MAX_ROWS)throw bad();
        int imported=0;
        db.beginTransaction();
        try{
            for(int i=0;i<rows.length();i++){
                ContentValues v=validate(rows.getJSONObject(i));
                // Stable session identifier makes repeated restore idempotent.
                if(db.insertWithOnConflict("sessions",null,v,SQLiteDatabase.CONFLICT_IGNORE)!=-1)imported++;
            }
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        return imported;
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
        Double capacity=v.getAsDouble("capacity_mah");
        if(capacity!=null){
            if(!"Charging".equals(v.getAsString("mode"))||"Interrupted".equals(v.getAsString("state")))throw bad();
            Double startLevel=v.getAsDouble("start_level"),endLevel=v.getAsDouble("end_level");
            Long startQ=v.getAsLong("start_q"),endQ=v.getAsLong("end_q");
            if(startLevel==null||endLevel==null||startQ==null||endQ==null)throw bad();
            double calculated=BatteryAnalysis.capacity(startLevel,endLevel,startQ,endQ,duration,true);
            if(!Double.isFinite(calculated)||Math.abs(calculated-capacity)>0.01)throw bad();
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
