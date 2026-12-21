package com.ion.batterymonitor.monitoring;

import android.content.Context;
import android.database.Cursor;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.ion.batterymonitor.telemetry.BatterySnapshot;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class SessionReliabilityTest {
    private static BatterySnapshot sample(long elapsed,long q,double pct,String mode){
        return new BatterySnapshot(elapsed,0,q,pct,"Charging".equals(mode)?1000:-1000,4,30,mode,"test","µA · Manual");
    }
    @Test public void delayedWakeKeepsMonitorSplitAcrossCheckpointStopReopenAndRestore() throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String db="ion-wake-split-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-7200000;
        String mode="Discharging";
        try{
            DashboardUsage frozen;
            String uid;
            try(SessionStore store=new SessionStore(c,db)){
                store.acceptAt(sample(0,5694000,81,mode),-1,0,true,-1,wall);
                store.acceptAt(sample(800000,5594000,80,mode),-1,800000,true,-1,wall+800000);
                store.acceptAt(sample(1600000,5494000,78,mode),-1,1600000,true,-1,wall+1600000);
                store.acceptAt(sample(2060000,5442000,77,mode),-1,2060000,false,2060000,wall+2060000);
                store.acceptAt(sample(2306000,5436000,77,mode),-1,2108000,false,-1,wall+2306000);
                // The phone woke after 1100 s off. The gauge was read 100 ms later.
                store.acceptAt(sample(3406100,5430000,77,mode),-1,2108100,true,3406000,wall+3406100);
                SessionEntry recording=store.history().get(0);
                uid=recording.summary.uid;
                assertEquals(store.dashboard().observedMah(DashboardUsage.OFF),recording.screenMah(false),1e-9);
                frozen=store.stopAt(sample(3420000,5428000,77,mode),-1,2122000,true,-1,wall+3420000);
            }
            try(SessionStore store=new SessionStore(c,db)){
                SessionEntry saved=store.history(uid,null).get(0);
                assertTrue(saved.hasSharedReadings());
                assertEquals(266,frozen.usedMah(),1e-9);
                assertEquals(-266,saved.totalChange(),1e-9);
                assertEquals(12,saved.screenMah(false),.001);
                assertEquals(254,saved.screenMah(true),.001);
                assertEquals(frozen.dischargeReference(),saved.dischargeReference(),1e-9);
                assertEquals(1346000,saved.screenCovered(false),0);
                assertEquals(246000,saved.offCovered,0);
                assertEquals(6,saved.exclusiveMah(false),0);
                assertEquals(6,store.batteryUsage(77,7050).recent.charge(false),0);
                java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
                store.exportTo(out,false);
                assertTrue(store.deleteSession(uid));
                org.json.JSONObject json=new org.json.JSONObject(out.toString("UTF-8"));
                org.json.JSONObject record=json.getJSONArray("sessions").getJSONObject(0);
                record.put("monitor_off_mah",300);
                try{
                    store.restoreFrom(new java.io.ByteArrayInputStream(json.toString().getBytes("UTF-8")));
                    fail("Screen charge larger than whole-phone charge accepted");
                }catch(org.json.JSONException expected){}
                assertTrue(store.history().isEmpty());
                assertEquals(1,store.restoreFrom(new java.io.ByteArrayInputStream(out.toByteArray())));
                SessionEntry restored=store.history(uid,null).get(0);
                assertEquals(frozen.observedMah(DashboardUsage.ON),restored.screenMah(true),1e-9);
                assertEquals(frozen.observedMah(DashboardUsage.OFF),restored.screenMah(false),1e-9);
                assertEquals(frozen.dischargeReference(),restored.dischargeReference(),1e-9);
                // Old exports have only the single-state readings.
                for(String field:MonitorCharge.FIELDS)record.remove(field);
                assertTrue(store.deleteSession(uid));
                assertEquals(1,store.restoreFrom(new java.io.ByteArrayInputStream(json.toString().getBytes("UTF-8"))));
                assertEquals(6,store.history(uid,null).get(0).screenMah(false),0);
            }
        }finally{c.deleteDatabase(db);}
    }
    @Test public void mixedChargingIntervalAndUnobservedDischargeStaySeparate(){
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String db="ion-mixed-charge-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-7200000;
        try(SessionStore store=new SessionStore(c,db)){
            store.acceptAt(sample(0,2000000,40,"Charging"),-1,0,true,-1,wall);
            store.acceptAt(sample(60000,2050000,41,"Charging"),-1,30000,false,24000,wall+60000);
            store.acceptAt(sample(65000,2050000,41,"Discharging"),-1,35000,false,-1,wall+65000);
            SessionEntry charging=store.history().get(1);
            assertEquals(20,charging.screenMah(true),0);
            assertEquals(30,charging.screenMah(false),0);
            assertEquals(0,charging.onCovered+charging.offCovered,0);
            assertTrue(Double.isNaN(charging.dischargeReference()));
            store.stopAt(sample(3665000,2020000,40,"Discharging"),-1,95000,true,-1,wall+3665000);
            SessionEntry discharge=store.history().get(0);
            assertTrue(Double.isNaN(discharge.counterChange));
            assertEquals(-30,discharge.totalChange(),0);
            assertTrue(Double.isNaN(discharge.screenMah(false)));
            assertTrue(Double.isNaN(discharge.screenMah(true)));
            assertTrue(Double.isNaN(discharge.dischargeReference()));
        }finally{c.deleteDatabase(db);}
    }
    @Test public void monitorMatchesReportWhenLevelDropsJustAfterLock(){
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String db="ion-reliability-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-7200000L;
        try(SessionStore store=new SessionStore(c,db)){
            // 300 mA for nine minutes on, then a minute off, with one coarse level step.
            for(int i=0;i<=20;i++){
                long t=30000L*i;
                store.acceptAt(sample(t,4000000-2500L*i,i==20?79:80,"Discharging"),30000,t,
                        i<18,i==18?t:-1,wall+t);
            }
            DashboardUsage d=store.dashboard();
            BatteryUsage report=store.batteryUsage(79,5000);
            assertEquals(6,d.rate(DashboardUsage.ON,report.capacity),.001);
            assertEquals(6,d.rate(DashboardUsage.AWAKE,report.capacity),.001);
            assertEquals(report.screenRate(report.recent,true),d.rate(DashboardUsage.ON,report.capacity),.001);
            assertEquals(report.screenRate(report.recent,false),d.rate(DashboardUsage.AWAKE,report.capacity),.001);
            store.finish("Stopped");
        }finally{c.deleteDatabase(db);}
    }

    @Test public void pastSleepEvidenceIsLocalAndFollowsSessionDeletion(){
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String db="ion-sleep-history-"+java.util.UUID.randomUUID()+".db";
        long hour=3600000L,wall=System.currentTimeMillis()-10*hour;
        try(SessionStore store=new SessionStore(c,db)){
            for(int i=0;i<3;i++){
                long start=wall+i*hour;
                store.acceptAt(sample(0,4000000,80,"Discharging"),-1,0,false,-1,start);
                store.acceptAt(sample(hour,3991000,80,"Discharging"),-1,0,false,-1,start+hour);
                store.finish("Stopped");
            }
            String oldest=store.history().get(2).summary.uid;
            for(int i=0;i<2;i++){
                long start=wall+(3+i)*hour;
                store.acceptAt(sample(0,4000000,80,"Discharging"),-1,0,false,-1,start);
                store.acceptAt(sample(hour,3950000,79,"Discharging"),-1,hour/3,false,-1,start+hour);
                DashboardUsage d=store.dashboard();
                assertEquals(i==0,d.usedSleepHistory());
                assertEquals(i==0?6:50*2.0/3,d.observedMah(DashboardUsage.SLEEP),.001);
                assertEquals(50,d.usedMah(DashboardUsage.OFF),0);
                store.finish("Stopped");
                if(i==0)assertTrue(store.deleteSession(oldest));
            }
        }finally{c.deleteDatabase(db);}
    }

    @Test public void screenOffSplitSurvivesModeChangeAndBackup() throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String db="ion-screen-split-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-600000;
        try(SessionStore store=new SessionStore(c,db)){
            store.acceptAt(sample(0,4000000,80,"Charging"),-1,0,false,-1,wall);
            store.acceptAt(sample(60000,4050000,81,"Charging"),-1,10000,false,-1,wall+60000);
            store.acceptAt(sample(70000,4050000,81,"Discharging"),-1,20000,true,-1,wall+70000);
            store.acceptAt(sample(130000,4000000,80,"Discharging"),-1,80000,false,130000,wall+130000);
            store.acceptAt(sample(250000,3990000,80,"Discharging"),-1,110000,false,-1,wall+250000);
            assertEquals(75,store.batteryUsage(80,5000).recent.sleepPercent(),0);
            store.finish("Stopped");
            SessionEntry entry=store.history().get(0);
            assertEquals(75,store.batteryUsage(80,5000).day.sleepPercent(),0);
            assertEquals(30000,entry.offAwakeMs,0);
            assertEquals(90000,entry.offSleepMs,0);
            java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
            store.exportTo(out,false);
            assertTrue(store.deleteSession(entry.summary.uid));
            assertEquals(1,store.restoreFrom(new java.io.ByteArrayInputStream(out.toByteArray())));
            SessionEntry restored=store.history(entry.summary.uid,null).get(0);
            assertEquals(30000,restored.offAwakeMs,0);
            assertEquals(75,restored.offSleepPercent(),0);
            assertEquals(75,store.batteryUsage(80,5000).recent.sleepPercent(),0);
            org.json.JSONObject invalid=new org.json.JSONObject(out.toString("UTF-8"));
            invalid.getJSONArray("sessions").getJSONObject(1).put("off_awake_ms",120001);
            try{
                store.restoreFrom(new java.io.ByteArrayInputStream(invalid.toString().getBytes("UTF-8")));
                fail("Impossible screen-off time accepted");
            }catch(org.json.JSONException expected){}
        }finally{c.deleteDatabase(db);}
    }

    @Test public void unplugAfterFullRecoversRatesAndStopFreezesNewWindow(){
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String db="ion-reliability-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-7200000L;
        try(SessionStore store=new SessionStore(c,db)){
            store.acceptAt(sample(0,5000000,100,"Full"),-1,0,true,-1,wall);
            store.acceptAt(sample(30000,5000000,100,"Full"),30000,30000,true,-1,wall+30000);
            for(int i=0;i<120;i++){
                long t=60000+30000L*i;
                store.acceptAt(sample(t,5000000-2500L*i,100-i/20,"Discharging"),30000,t,true,-1,wall+t);
            }
            DashboardUsage d=store.stopAt(sample(3660000,4700000,94,"Discharging"),30000,3660000,true,-1,wall+3660000);
            assertFalse(d.mixed());
            assertEquals(3600000,d.duration(DashboardUsage.TOTAL));
            assertEquals(3600000,d.sessionDuration(DashboardUsage.ON));
            assertEquals(300,d.usedMah(),.001);
            assertEquals(6,d.rate(DashboardUsage.ON,5000),.001);
            assertEquals(6,d.rate(),.001);
            store.acceptAt(sample(3700000,4700000,94,"Discharging"),-1,3700000,true,-1,wall+3700000);
            assertEquals(0,store.dashboard().duration(DashboardUsage.TOTAL));
            assertEquals(6,d.rate(DashboardUsage.ON,5000),.001);
            store.finish("Stopped");
        }finally{c.deleteDatabase(db);}
    }

    @Test public void finalSamplePersistsAcrossReopenAndDeleteRemovesWindows(){
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String db="ion-reliability-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-120000;
        SessionStore store=new SessionStore(c,db);
        try{
            store.acceptAt(sample(1000,4000000,80,"Discharging"),-1,1000,true,-1,wall);
            DashboardUsage last=store.stopAt(sample(31000,3999000,79,"Discharging"),30000,31000,true,-1,wall+30000);
            assertEquals(30000,last.duration(DashboardUsage.TOTAL));
            SessionSummary saved=store.summaries().get(0);
            assertEquals("Stopped",saved.state);assertEquals(30000,saved.duration);assertEquals(30000,saved.covered);
            store.close();store=new SessionStore(c,db);
            DrainWindows windows=store.readWindows(saved,false);
            UsageTimeline t=new UsageTimeline(wall,wall+30000,true,windows.new Cursor(saved.uid));
            t.event(wall,1,"example.app","main");
            AppUsage.Row app=t.finish("session",true).rows.get(0);
            assertEquals(1,app.observedMah(),0);assertEquals(30000,app.coverage());
            assertTrue(store.deleteSession(saved.uid));
            try(Cursor rows=store.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM drain_windows",null)){
                assertTrue(rows.moveToFirst());assertEquals(0,rows.getInt(0));
            }
        }finally{store.close();c.deleteDatabase(db);}
    }
    @Test public void partialWindowSurvivesBackupAndRestoreWithoutDuplicates() throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String db="ion-backup-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-120000;
        try(SessionStore store=new SessionStore(c,db)){
            store.acceptAt(sample(1000,4000000,80,"Discharging"),-1,1000,true,-1,wall);
            store.stopAt(sample(11000,3999000,79,"Discharging"),10000,11000,true,-1,wall+10000);
            SessionSummary saved=store.summaries().get(0);
            java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
            store.exportTo(out,false);byte[] archive=out.toByteArray();
            org.json.JSONObject json=new org.json.JSONObject(out.toString("UTF-8"));
            assertEquals(1,json.getJSONArray("drain_windows").length());
            assertTrue(store.deleteSession(saved.uid));
            assertEquals(1,store.restoreFrom(new java.io.ByteArrayInputStream(archive)));
            assertEquals(0,store.restoreFrom(new java.io.ByteArrayInputStream(archive)));
            DrainWindows windows=store.readWindows(saved,false);
            AppUsage.Row row=new AppUsage.Row("app");
            windows.new Cursor(saved.uid).assign(wall,wall+10000,row);
            assertEquals(10000,row.coverage());assertEquals(1,row.observedMah(),0);
            try(Cursor count=store.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM drain_windows",null)){
                assertTrue(count.moveToFirst());assertEquals(1,count.getInt(0));
            }
            // Simulate a duplicate left by an older build. A repeat restore repairs it.
            store.getWritableDatabase().execSQL("INSERT INTO drain_windows(uid,start_wall,duration,uah) "
                    +"SELECT uid,start_wall,duration,uah FROM drain_windows");
            assertEquals(0,store.restoreFrom(new java.io.ByteArrayInputStream(archive)));
            assertArrayEquals(new long[]{10000,1000},store.readWindows(saved,false).new Cursor(saved.uid)
                    .eligible(wall,wall+10000));
            // Same time range with a different charge must still fail atomically.
            json.getJSONArray("drain_windows").getJSONArray(0).put(3,999);
            try{
                store.restoreFrom(new java.io.ByteArrayInputStream(json.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                fail("Conflicting drain window accepted");
            }catch(org.json.JSONException expected){}
            assertArrayEquals(new long[]{10000,1000},store.readWindows(saved,false).new Cursor(saved.uid)
                    .eligible(wall,wall+10000));
            json.getJSONArray("drain_windows").getJSONArray(0).put(3,Long.MAX_VALUE);
            assertTrue(store.deleteSession(saved.uid));
            try{
                store.restoreFrom(new java.io.ByteArrayInputStream(json.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                fail("Invalid drain window accepted");
            }catch(org.json.JSONException expected){}
            assertTrue(store.summaries().isEmpty());
        }finally{c.deleteDatabase(db);}
    }
    @Test public void screenOffFlushesOnlyPreviouslyObservedDrain() throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String db="ion-screen-boundary-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-120000;
        try(SessionStore store=new SessionStore(c,db)){
            store.acceptAt(sample(1000,4000000,80,"Discharging"),-1,1000,true,-1,wall);
            store.acceptAt(sample(11000,3999000,80,"Discharging"),10000,11000,true,-1,wall+10000);
            store.acceptAt(sample(12000,3998000,80,"Discharging"),-1,12000,false,11500,wall+11000);
            store.stopAt(sample(21000,3997000,79,"Discharging"),-1,12000,false,-1,wall+20000);
            SessionSummary saved=store.summaries().get(0);
            AppUsage.Row row=new AppUsage.Row("app");
            store.readWindows(saved,false).new Cursor(saved.uid).assign(wall,wall+20000,row);
            assertEquals(10000,row.coverage());
            assertEquals(1,row.observedMah(),0);
        }finally{c.deleteDatabase(db);}
    }
    @Test public void foreignAndLegacyArchivesCannotMatchLocalAppEvents() throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String db="ion-origin-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-120000;
        try(SessionStore store=new SessionStore(c,db)){
            store.acceptAt(sample(1000,4000000,80,"Discharging"),-1,1000,true,-1,wall);
            store.stopAt(sample(31000,3999000,79,"Discharging"),30000,31000,true,-1,wall+30000);
            SessionSummary saved=store.summaries().get(0);
            assertTrue(store.localUsage(saved));
            java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
            store.exportTo(out,false);
            byte[] original=out.toByteArray();
            org.json.JSONObject archive=new org.json.JSONObject(out.toString("UTF-8"));
            org.json.JSONObject record=archive.getJSONArray("sessions").getJSONObject(0);
            String localToken=record.getString("usage_origin");
            String foreignToken=java.util.UUID.randomUUID().toString().replace("-","");
            record.put("usage_origin",foreignToken);
            assertTrue(store.deleteSession(saved.uid));
            assertEquals(1,store.restoreFrom(new java.io.ByteArrayInputStream(archive.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8))));
            assertFalse(store.localUsage(saved));
            AppUsage.Row row=new AppUsage.Row("app");
            store.readWindows(saved,false).new Cursor(saved.uid).assign(wall,wall+30000,row);
            assertEquals(0,row.coverage());
            store.readWindows(null,true).new Cursor(null).assign(wall,wall+30000,row);
            assertEquals(0,row.coverage());
            out.reset();store.exportTo(out,false);
            org.json.JSONObject reexport=new org.json.JSONObject(out.toString("UTF-8"));
            assertEquals(foreignToken,reexport.getJSONArray("sessions").getJSONObject(0).getString("usage_origin"));
            assertEquals(1,reexport.getJSONArray("drain_windows").length());
            assertTrue(store.deleteSession(saved.uid));
            record.remove("usage_origin");
            assertEquals(1,store.restoreFrom(new java.io.ByteArrayInputStream(archive.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8))));
            assertFalse(store.localUsage(saved));
            assertTrue(store.deleteSession(saved.uid));
            assertEquals(1,store.restoreFrom(new java.io.ByteArrayInputStream(original)));
            assertTrue(store.localUsage(saved));
            assertNotEquals(localToken,foreignToken);
        }finally{c.deleteDatabase(db);}
    }
    @Test public void chronologicalRetentionProtectsNewerMeasurements(){
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String db="ion-prune-"+java.util.UUID.randomUUID()+".db";
        try(SessionStore store=new SessionStore(c,db)){
            android.database.sqlite.SQLiteDatabase sql=store.getWritableDatabase();
            sql.execSQL("INSERT INTO drain_windows(uid,start_wall,duration,uah) VALUES('recent',30000,1000,1),('recent',40000,1000,1),('old',1000,1000,1)");
            DrainWindowStore.prune(sql,2);
            try(Cursor rows=sql.rawQuery("SELECT start_wall FROM drain_windows ORDER BY start_wall",null)){
                assertTrue(rows.moveToFirst());assertEquals(30000,rows.getLong(0));
                assertTrue(rows.moveToNext());assertEquals(40000,rows.getLong(0));
                assertFalse(rows.moveToNext());
            }
        }finally{c.deleteDatabase(db);}
    }
    @Test public void promptAwakeScreenOffClosesWholePhoneSampleOnly(){
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String db="ion-awake-transition-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-120000;
        try(SessionStore store=new SessionStore(c,db)){
            store.acceptAt(sample(1000,4000000,80,"Discharging"),-1,1000,true,-1,wall);
            store.acceptAt(sample(16000,3996000,80,"Discharging"),30000,16000,false,15900,wall+15000);
            store.stopAt(sample(26000,3995000,80,"Discharging"),-1,16000,false,-1,wall+25000);
            SessionEntry e=store.history().get(0);
            assertEquals(15000,e.summary.covered);
            assertEquals(0,e.onCovered,0);
            assertEquals(10000,e.offCovered,0);
            AppUsage.Row row=new AppUsage.Row("app");
            store.readWindows(e.summary,false).new Cursor(e.summary.uid).assign(wall,wall+25000,row);
            assertEquals(0,row.coverage());
        }finally{c.deleteDatabase(db);}
    }
    @Test public void exactScreenOffEndpointPreservesShortWindow(){
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String db="ion-exact-boundary-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-120000;
        try(SessionStore store=new SessionStore(c,db)){
            store.acceptAt(sample(1000,4000000,80,"Discharging"),-1,1000,true,-1,wall);
            store.acceptAt(sample(16000,3996000,80,"Discharging"),30000,16000,false,16000,wall+15000);
            store.stopAt(sample(26000,3995000,80,"Discharging"),-1,16000,false,-1,wall+25000);
            SessionEntry e=store.history().get(0);
            assertEquals(15000,e.onCovered,0);
            AppUsage.Row row=new AppUsage.Row("app");
            store.readWindows(e.summary,false).new Cursor(e.summary.uid).assign(wall,wall+15000,row);
            assertEquals(15000,row.coverage());assertEquals(4,row.observedMah(),0);
        }finally{c.deleteDatabase(db);}
    }
    @Test public void counterResetHidesUnreliableNetChargeButRetainsSampledPower(){
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String db="ion-counter-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-120000;
        try(SessionStore store=new SessionStore(c,db)){
            store.acceptAt(sample(1000,4000000,80,"Discharging"),-1,1000,true,-1,wall);
            store.acceptAt(sample(2000,1000000,80,"Discharging"),1000,2000,true,-1,wall+1000);
            store.stopAt(sample(3000,999000,79,"Discharging"),1000,3000,true,-1,wall+2000);
            SessionEntry e=store.history().get(0);
            assertTrue(Double.isNaN(e.counterChange));
            assertTrue(Double.isNaN(e.totalChange()));
            assertEquals(1,e.screenMah(true),0);
            assertEquals(1000,e.screenCovered(true),0);
            assertEquals(2000,e.summary.covered);
            assertTrue(e.summary.mah>0);
        }finally{c.deleteDatabase(db);}
    }
    @Test public void modeChangeClosesUnknownGapWithoutAssigningEnergy(){
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String db="ion-boundary-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-120000;
        try(SessionStore store=new SessionStore(c,db)){
            store.acceptAt(sample(1000,4000000,80,"Discharging"),-1,1000,true,-1,wall);
            store.acceptAt(sample(31000,3999000,79,"Discharging"),30000,31000,true,-1,wall+30000);
            store.acceptAt(sample(36000,4000000,79,"Charging"),-1,36000,true,-1,wall+35000);
            SessionEntry old=store.history().get(1);
            assertEquals("Completed",old.summary.state);assertEquals(35000,old.summary.duration);
            assertEquals(30000,old.summary.covered);assertEquals(30000,old.onMs,0);
            DashboardUsage fresh=store.dashboard();
            assertEquals(1,fresh.direction);
            for(int state:new int[]{DashboardUsage.TOTAL,DashboardUsage.ON,DashboardUsage.OFF,
                    DashboardUsage.AWAKE,DashboardUsage.SLEEP}){
                assertEquals(0,fresh.duration(state));
                assertTrue(Double.isNaN(fresh.observedMah(state)));
                assertTrue(Double.isNaN(fresh.rate(state,5000)));
            }
            DashboardUsage closed=store.stopAt(sample(41000,4001000,79,"Charging"),5000,41000,true,-1,wall+40000);
            assertEquals(5000,closed.duration(DashboardUsage.TOTAL));
            assertEquals(1,closed.gainedMah(),0);
            assertTrue(Double.isNaN(closed.usedMah()));
            assertEquals(2,store.summaries().size());
        }finally{c.deleteDatabase(db);}
    }
    @Test public void sessionUsesWallEndpointAndKeepsUnknownTailOutOfRate() throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String db="ion-timing-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-7200000;
        try(SessionStore store=new SessionStore(c,db)){
            store.acceptAt(sample(1000,4000000,80,"Discharging"),-1,1000,true,-1,wall);
            store.stopAt(sample(31000,3997000,79,"Discharging"),30000,31000,true,-1,wall+30001);
            SessionSummary s=store.history().get(0).summary;
            assertEquals(wall+30001,s.endWall);
            assertEquals(30001,store.readWindows(s,false).new Cursor(s.uid).eligible(wall,s.endWall)[0]);
            store.acceptAt(sample(50000,3997000,79,"Discharging"),-1,50000,true,-1,wall+49000);
            store.acceptAt(sample(80000,3994000,78,"Discharging"),30000,80000,true,-1,wall+79000);
            store.stopAt(sample(100000,3994000,78,"Charging"),30000,100000,true,-1,wall+99000);
            SessionSummary last=store.history().get(0).summary;
            assertEquals(50000,last.duration);assertEquals(30000,last.levelMs);
            assertEquals(120,store.batteryUsage(78,7550).recent.levelRate(),0);
            java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
            store.exportTo(out,false);
            store.deleteSession(last.uid);
            assertEquals(1,store.restoreFrom(new java.io.ByteArrayInputStream(out.toByteArray())));
            assertEquals(30000,store.history().get(0).summary.levelMs);
        }finally{c.deleteDatabase(db);}
    }
    @Test public void livePartialWindowIsFrozenBeforeTheFollowingCheckpoint(){
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String db="ion-partial-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-120000;
        try(SessionStore store=new SessionStore(c,db)){
            store.acceptAt(sample(1000,4000000,80,"Discharging"),-1,1000,true,-1,wall);
            store.acceptAt(sample(4000,3999400,80,"Discharging"),3000,4000,true,-1,wall+3000);
            java.util.function.Supplier<DrainWindows> snapshot=store.windowSnapshot(null,true,wall+3000);
            store.stopAt(sample(6000,3999000,80,"Discharging"),2000,6000,true,-1,wall+5000);
            assertArrayEquals(new long[]{3000,600},snapshot.get().new Cursor(null).eligible(wall,wall+3000));
            assertArrayEquals(new long[]{5000,1000},store.readWindows(null,true).new Cursor(null).eligible(wall,wall+5000));
            try(Cursor rows=store.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM drain_windows",null)){
                assertTrue(rows.moveToFirst());
                assertEquals(1,rows.getInt(0));
            }
        }finally{c.deleteDatabase(db);}
    }

    @Test public void pendingAndSavedWindowsAreComparedInTimeOrder(){
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String db="ion-overlap-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-120000;
        try(SessionStore store=new SessionStore(c,db)){
            store.acceptAt(sample(1000,4000000,80,"Discharging"),-1,1000,true,-1,wall);
            store.acceptAt(sample(6000,3999000,80,"Discharging"),5000,6000,true,-1,wall+5000);
            store.checkpoint();
            store.acceptAt(sample(11000,3998000,80,"Discharging"),5000,11000,true,-1,wall+10000);
            // Simulate stored rows from a prior clock setting, including one disputed interval.
            store.getWritableDatabase().execSQL("INSERT INTO drain_windows(uid,start_wall,duration,uah) "
                    +"SELECT uid,?,5000,1500 FROM sessions",new Object[]{wall+8000});
            store.getWritableDatabase().execSQL("INSERT INTO drain_windows(uid,start_wall,duration,uah) "
                    +"SELECT uid,?,5000,600 FROM sessions",new Object[]{wall+13000});
            DrainWindows report=store.windowSnapshot(null,true,wall+18000).get();
            assertArrayEquals(new long[]{10000,1600},report.new Cursor(null).eligible(wall,wall+18000));
        }finally{c.deleteDatabase(db);}
    }

    @Test public void queuedReportCannotDoubleCountCheckpointedRows(){
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String db="ion-queued-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-120000;
        try(SessionStore store=new SessionStore(c,db)){
            store.acceptAt(sample(1000,4000000,80,"Discharging"),-1,1000,true,-1,wall);
            store.acceptAt(sample(6000,3999000,80,"Discharging"),5000,6000,true,-1,wall+5000);
            java.util.function.Supplier<DrainWindows> snapshot=store.windowSnapshot(null,true,wall+10000);
            store.checkpoint();
            store.stopAt(sample(11000,3998000,80,"Discharging"),5000,11000,true,-1,wall+10000);
            assertArrayEquals(new long[]{5000,1000},snapshot.get().new Cursor(null).eligible(wall,wall+10000));
            assertArrayEquals(new long[]{10000,2000},store.readWindows(null,true).new Cursor(null).eligible(wall,wall+10000));
        }finally{c.deleteDatabase(db);}
    }
    @Test public void chargeTimingBackupAndForeignHealthIsolation() throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String db="ion-trends-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-3600000;
        try(SessionStore store=new SessionStore(c,db)){
            for(int i=0;i<=20;i++){
                store.acceptAt(sample(1000+60000L*i,1000000+50000L*i,20+i,"Charging"),
                        5000,1000+60000L*i,true,-1,wall+60000L*i);
            }
            store.finish("Stopped");
            String uid=store.history().get(0).summary.uid;
            assertEquals(60,store.history(uid,null).get(0).timing().rate(20),0);
            assertEquals(5000,store.health(5000).median,0);
            assertEquals(wall,store.health(5000).date(0));
            java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
            store.exportTo(out,false);
            assertTrue(store.deleteSession(uid));
            assertEquals(1,store.restoreFrom(new java.io.ByteArrayInputStream(out.toByteArray())));
            assertEquals(60,store.history(uid,null).get(0).timing().rate(20),0);
            org.json.JSONObject archive=new org.json.JSONObject(out.toString("UTF-8"));
            archive.getJSONArray("sessions").getJSONObject(0).put("usage_origin","11111111111111111111111111111111");
            assertTrue(store.deleteSession(uid));
            store.restoreFrom(new java.io.ByteArrayInputStream(archive.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            assertFalse(store.localUsage(store.history().get(0).summary));
            boolean include=c.getSharedPreferences("ui",Context.MODE_PRIVATE).getBoolean("include_restored",false);
            assertEquals(include?1:0,store.health(5000).count);
        }finally{c.deleteDatabase(db);}
    }
}
