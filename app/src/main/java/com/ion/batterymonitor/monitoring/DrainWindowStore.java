package com.ion.batterymonitor.monitoring;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.util.ArrayList;
import java.util.List;

/** Local, bounded gauge windows; no package names or usage events are persisted. */
final class DrainWindowStore {
    private DrainWindowStore(){}
    static void create(SQLiteDatabase db){
        db.execSQL("CREATE TABLE drain_windows (_id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT NOT NULL, start_wall INTEGER NOT NULL, duration INTEGER NOT NULL, uah INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX drain_time ON drain_windows(start_wall)");
        db.execSQL("CREATE INDEX drain_session ON drain_windows(uid,start_wall)");
        db.execSQL("CREATE TRIGGER drain_delete AFTER DELETE ON sessions BEGIN DELETE FROM drain_windows WHERE uid=OLD.uid; END");
    }
    static void write(SQLiteDatabase db,List<DrainWindows.Window> pending){
        if(pending.isEmpty())return;
        ContentValues v=new ContentValues(4);
        for(DrainWindows.Window w:pending){
            v.put("uid",w.uid);v.put("start_wall",w.start);v.put("duration",w.duration);v.put("uah",w.uah);
            db.insertOrThrow("drain_windows",null,v);
        }
        prune(db);
    }
    static void prune(SQLiteDatabase db){prune(db,32768);}
    static void prune(SQLiteDatabase db,int limit){
        long count=android.database.DatabaseUtils.longForQuery(db,"SELECT COUNT(*) FROM drain_windows",null);
        long excess=count-limit;
        if(excess>0)db.execSQL("DELETE FROM drain_windows WHERE _id IN (SELECT _id FROM drain_windows ORDER BY start_wall,_id LIMIT ?)",new Object[]{excess});
    }
    static DrainWindows read(SQLiteDatabase db,SessionSummary session,boolean day,List<DrainWindows.Window> pending,String origin){
        if(origin==null)return new DrainWindows();
        long end=session==null?System.currentTimeMillis():session.start+session.duration;
        long start=session==null?end-(day?86400000L:3600000L):Math.max(session.start,end-86400000L);
        String where="start_wall>=? AND start_wall<? AND uid IN (SELECT uid FROM sessions WHERE usage_origin=?)"+(session==null?"":" AND uid=?");
        String[] args=session==null?new String[]{Long.toString(start),Long.toString(end),origin}:
                new String[]{Long.toString(start),Long.toString(end),origin,session.uid};
        List<DrainWindows.Window> rows=new ArrayList<>();
        try(Cursor c=db.query("drain_windows",new String[]{"uid","start_wall","duration","uah"},where,args,null,null,"start_wall DESC,_id DESC","32768")){
            while(c.moveToNext())rows.add(new DrainWindows.Window(c.getString(0),c.getLong(1),c.getInt(2),c.getInt(3)));
        }
        // Allocate only for the requested retained history, plus completed pending windows.
        DrainWindows result=new DrainWindows(Math.max(1,rows.size()+pending.size()),5000);
        for(int i=rows.size()-1;i>=0;i--)result.restore(rows.get(i));
        for(DrainWindows.Window w:pending)if(w.start>=start&&w.start<end&&(session==null||session.uid.equals(w.uid)))result.restore(w);
        return result;
    }
}
