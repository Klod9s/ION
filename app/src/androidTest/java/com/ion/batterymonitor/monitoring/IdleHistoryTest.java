package com.ion.batterymonitor.monitoring;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.platform.app.InstrumentationRegistry;
import com.ion.batterymonitor.telemetry.BatterySnapshot;
import java.io.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class IdleHistoryTest {
    private static final long H=3600000;
    private BatterySnapshot sample(long t,long q,int level){
        return new BatterySnapshot(t,0,q,level,-10,4,30,"Discharging","test","test",0);
    }
    @Test public void liveAndFinishedAndRestoredUseTheSamePeriodOnce()throws Exception{
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String a="idle-"+java.util.UUID.randomUUID(),b="restore-"+java.util.UUID.randomUUID();
        try(SessionStore store=new SessionStore(c,a);SessionStore restored=new SessionStore(c,b)){
            long start=System.currentTimeMillis()-10*H;
            store.acceptAt(sample(0,4000000,80),-1,0,true,-1,start);
            store.acceptAt(sample(H,3900000,78),-1,H,false,H,start+H);
            store.acceptAt(sample(7*H+100,3840000,77),-1,H+5000,true,7*H,start+7*H+100);
            java.util.function.Supplier<UsageTrends> live=store.trends();
            assertEquals(10,live.get().idleCurrent(),0);
            store.finish("Stopped");
            assertEquals(1,live.get().idleSessions());
            assertEquals(6*H,store.trends().get().idleTime());
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            store.exportTo(out,false);
            assertEquals(1,restored.restoreFrom(new ByteArrayInputStream(out.toByteArray())));
            assertEquals(10,restored.trends().get().idleCurrent(),0);
            restored.deleteSessions(restored.finishedIds());
            assertEquals(0,restored.trends().get().idleSessions());
        }finally{c.deleteDatabase(a);c.deleteDatabase(b);}
    }
    @Test public void upgradePreservesLegacyTotals(){
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name="idle-upgrade-"+java.util.UUID.randomUUID();
        try{
            try(SQLiteDatabase old=c.openOrCreateDatabase(name,Context.MODE_PRIVATE,null)){
                old.execSQL("CREATE TABLE sessions (_id INTEGER PRIMARY KEY,off_mah REAL)");
                old.execSQL("INSERT INTO sessions VALUES(1,44)");
                old.setVersion(12);
            }
            try(SessionStore store=new SessionStore(c,name);
                android.database.Cursor rows=store.getWritableDatabase().rawQuery("SELECT off_mah,idle_blocks FROM sessions",null)){
                assertTrue(rows.moveToFirst());assertEquals(44,rows.getInt(0));assertTrue(rows.isNull(1));
            }
        }finally{c.deleteDatabase(name);}
    }
}
