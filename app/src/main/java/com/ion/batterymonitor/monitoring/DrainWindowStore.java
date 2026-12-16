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
    static long write(SQLiteDatabase db,List<DrainWindows.Window> pending,long previousCount){
        if(pending.isEmpty())return previousCount;
        long count=previousCount<0?android.database.DatabaseUtils.longForQuery(db,"SELECT COUNT(*) FROM drain_windows",null):previousCount;
        ContentValues v=new ContentValues(4);
        for(DrainWindows.Window w:pending){
            v.put("uid",w.uid);v.put("start_wall",w.start);v.put("duration",w.duration);v.put("uah",w.uah);
            db.insertOrThrow("drain_windows",null,v);
        }
        count+=pending.size();
        removeOldest(db,count-32768);
        return Math.min(32768,count);
    }
    static void prune(SQLiteDatabase db){prune(db,32768);}
    static void prune(SQLiteDatabase db,int limit){
        long count=android.database.DatabaseUtils.longForQuery(db,"SELECT COUNT(*) FROM drain_windows",null);
        removeOldest(db,count-limit);
    }
    private static void removeOldest(SQLiteDatabase db,long excess){
        if(excess>0)db.execSQL("DELETE FROM drain_windows WHERE _id IN (SELECT _id FROM drain_windows ORDER BY start_wall,_id LIMIT ?)",new Object[]{excess});
    }
    // Capture a high-water mark on the writer before handing off the read.
    // Pending rows can be committed while queued and must never be counted twice.
    static java.util.function.Supplier<DrainWindows> snapshot(SQLiteDatabase db,SessionSummary session,
            boolean day,List<DrainWindows.Window> pending,DrainWindows.Window partial,String origin,long now){
        long lastId=android.database.DatabaseUtils.longForQuery(db,"SELECT COALESCE(MAX(_id),0) FROM drain_windows",null);
        List<DrainWindows.Window> tail=new ArrayList<>(pending);
        if(partial!=null)tail.add(partial);
        return ()->read(db,session,day,tail,origin,lastId,now);
    }
    static DrainWindows read(SQLiteDatabase db,SessionSummary session,boolean day,List<DrainWindows.Window> pending,
            String origin,long lastId,long now){
        if(origin==null)return new DrainWindows();
        long end=session==null?now:session.endWall;
        long start=session==null?end-(day?86400000L:3600000L):Math.max(session.start,end-86400000L);
        // Include measurements crossing the lower bound for overlap detection.
        // The cursor still assigns and counts only complete in-range measurements.
        long earliest=start-DrainWindows.MAX_DURATION_MS;
        pending.removeIf(w->w.start<earliest||w.start>=end||(session!=null&&!session.uid.equals(w.uid)));
        pending.sort(java.util.Comparator.comparingLong(w->w.start));
        String where="_id<="+lastId+" AND start_wall>=? AND start_wall<? AND uid IN (SELECT uid FROM sessions WHERE usage_origin=?)"+(session==null?"":" AND uid=?");
        String[] args=session==null?new String[]{Long.toString(earliest),Long.toString(end),origin}:
                new String[]{Long.toString(earliest),Long.toString(end),origin,session.uid};
        DrainWindows result;
        try(Cursor c=db.query("drain_windows",new String[]{"uid","start_wall","duration","uah"},where,args,null,null,"start_wall,_id","32768")){
            result=new DrainWindows(Math.max(1,c.getCount()+pending.size()),5000);
            // Pending timestamps can precede saved rows after a clock adjustment.
            int index=0;
            while(c.moveToNext()){
                long at=c.getLong(1);
                while(index<pending.size()&&pending.get(index).start<=at)result.restore(pending.get(index++));
                result.restore(new DrainWindows.Window(c.getString(0),at,c.getInt(2),c.getInt(3)));
            }
            while(index<pending.size())result.restore(pending.get(index++));
        }
        return result;
    }
}
