package com.ion.batterymonitor.monitoring;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.json.JSONObject;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class ChargeCurveMigrationTest {
    @Test public void versionElevenKeepsExistingRowsWithoutInventingExposure(){
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name="ion-test-"+java.util.UUID.randomUUID()+".db";
        try{
            try(SQLiteDatabase old=context.openOrCreateDatabase(name,Context.MODE_PRIVATE,null)){
                old.execSQL("CREATE TABLE sessions (_id INTEGER PRIMARY KEY, charge_sample_ms INTEGER)");
                old.execSQL("INSERT INTO sessions VALUES (1,60000)");
                old.setVersion(11);
            }
            try(SessionStore store=new SessionStore(context,name);
                Cursor c=store.getWritableDatabase().rawQuery("SELECT charge_sample_ms,charge_high_ms FROM sessions",null)){
                assertTrue(c.moveToFirst());
                assertEquals(60000,c.getLong(0));
                assertTrue(c.isNull(1));
            }
        }finally{context.deleteDatabase(name);}
    }
    @Test public void oldHistorySurvivesAndCurveBackupsRoundTrip() throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name="ion-test-"+java.util.UUID.randomUUID()+".db";
        SessionStore store=null;
        try{
            try(SQLiteDatabase old=context.openOrCreateDatabase(name,Context.MODE_PRIVATE,null)){
                old.execSQL("CREATE TABLE sessions (_id INTEGER PRIMARY KEY, mode TEXT NOT NULL, start_wall INTEGER NOT NULL, end_wall INTEGER NOT NULL, duration_ms INTEGER NOT NULL, start_level REAL, end_level REAL, covered_ms INTEGER NOT NULL, mah REAL NOT NULL, wh REAL NOT NULL, start_q INTEGER, end_q INTEGER, state TEXT NOT NULL,on_ms INTEGER,off_ms INTEGER,sleep_ms INTEGER,awake_ms INTEGER,on_counter_ms INTEGER,off_counter_ms INTEGER,on_mah REAL,off_mah REAL,peak_w REAL,max_temp REAL,capacity_mah REAL,uid TEXT)");
                old.execSQL("CREATE UNIQUE INDEX session_uid ON sessions(uid)");
                old.execSQL("INSERT INTO sessions (_id,uid,mode,state,start_wall,end_wall,duration_ms,start_level,end_level,covered_ms,mah,wh) VALUES (1,'0123456789abcdef0123456789abcdef','Charging','Stopped',1000,61000,60000,20,21,0,0,0)");
                // Legacy awake/asleep subtotals can be shorter than the sampled interval.
                old.execSQL("UPDATE sessions SET covered_ms=60000,awake_ms=50000,sleep_ms=0 WHERE _id=1");
                old.setVersion(3);
            }
            store=new SessionStore(context,name);
            SQLiteDatabase db=store.getWritableDatabase();
            assertEquals(12,db.getVersion());
            try(Cursor c=db.rawQuery("SELECT uid,charge_curve FROM sessions",null)){
                assertTrue(c.moveToFirst());assertEquals("0123456789abcdef0123456789abcdef",c.getString(0));assertTrue(c.isNull(1));
            }
            ByteArrayOutputStream legacy=new ByteArrayOutputStream();store.exportTo(legacy,false);
            assertEquals(0,store.restoreFrom(new ByteArrayInputStream(legacy.toByteArray())));
            db.execSQL("UPDATE sessions SET charge_curve='20:4.0:30.0;21:5.0:31.0' WHERE _id=1");
            ByteArrayOutputStream out=new ByteArrayOutputStream();store.exportTo(out,false);
            byte[] bytes=out.toByteArray();
            assertTrue(store.deleteSession("0123456789abcdef0123456789abcdef"));
            assertEquals(1,store.restoreFrom(new ByteArrayInputStream(bytes)));
            assertEquals(0,store.restoreFrom(new ByteArrayInputStream(bytes)));
            SessionEntry entry=store.history("0123456789abcdef0123456789abcdef",null).get(0);
            assertEquals(60000,entry.summary.levelMs);
            assertNull(entry.summary.plug);
            assertTrue(Double.isNaN(entry.offAwakeMs));
            assertEquals(2,entry.chargeCurve().count());assertEquals(4,entry.chargeCurve().power(20),0);
            JSONObject invalid=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
            invalid.getJSONArray("sessions").getJSONObject(0).put("charge_curve","20:999:31");
            try{
                store.restoreFrom(new ByteArrayInputStream(invalid.toString().getBytes(StandardCharsets.UTF_8)));
                fail("Invalid archive accepted");
            }catch(org.json.JSONException expected){/* atomic failure */}
            assertEquals(2,store.history("0123456789abcdef0123456789abcdef",null).get(0).chargeCurve().count());
        }finally{
            if(store!=null)store.close();
            context.deleteDatabase(name);
        }
    }
}
