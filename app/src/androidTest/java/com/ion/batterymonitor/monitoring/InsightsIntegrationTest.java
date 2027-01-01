package com.ion.batterymonitor.monitoring;

import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.ion.batterymonitor.telemetry.BatterySnapshot;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class InsightsIntegrationTest {
    private final Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
    private static BatterySnapshot sample(long t,long q,double percent,String mode){
        return new BatterySnapshot(t,0,q,percent,"Charging".equals(mode)?1000:-1000,4,32,mode,"test","µA · Manual");
    }
    private static void record(SessionStore store,long wall,int minute,int percent,String status,int plugged){
        long t=minute*60000L;
        BatterySnapshot s=new BatterySnapshot(t,0,percent*50000L,percent,"Charging".equals(status)?3000:0,
                4,32,status,"test","µA · Manual",plugged);
        store.acceptAt(s,60000,t,true,-1,wall+t);
    }
    @Test public void fullSplitKeepsRatesHealthAndBackup() throws Exception {
        String db="ion-plug-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-7200000;
        try(SessionStore store=new SessionStore(context,db)){
            for(int i=0;i<=52;i++)record(store,wall,i,47+i,"Charging",1);
            SessionEntry live=store.history().get(0);
            assertEquals(52*60000L,live.summary.covered);
            assertEquals(10.4,live.summary.wh,.0001);
            String uid=live.summary.uid;
            record(store,wall,53,100,"Full",1);
            record(store,wall,57,99,"Full",1);
            assertEquals(2,store.history().size());
            assertEquals("Recording",store.history().get(0).summary.state);
            record(store,wall,58,99,"Discharging",0);
            assertEquals(3,store.history().size());
            SessionEntry full=store.history().get(1);
            assertEquals("Full",full.summary.mode);
            assertEquals(5*60000L,full.summary.duration);
            assertTrue(Double.isNaN(full.capacity));
            assertEquals("Discharging",store.history().get(0).summary.mode);
            assertEquals(1,store.health(5000).count);
            for(int pass=0;pass<2;pass++){
                SessionEntry e=store.history(uid,null).get(0);
                assertEquals("Completed",e.summary.state);
                assertEquals(53*60000L,e.summary.duration);
                assertEquals(53*60000L,e.summary.plug.chargingMs);
                assertEquals(0,e.summary.plug.fullMs);
                assertEquals(53*60000L,e.timing().observedAt(100));
                assertEquals(60,e.levelRate(),0);
                assertEquals(2650,e.totalChange(),.001);
                assertEquals(5000,e.capacity,0);
                assertEquals(live.summary.covered,e.summary.covered);
                assertEquals(live.summary.wh,e.summary.wh,0);
                if(pass==0){
                    java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
                    store.exportTo(out,false);
                    assertTrue(store.deleteSession(uid));
                    org.json.JSONObject broken=new org.json.JSONObject(out.toString("UTF-8"));
                    broken.getJSONArray("sessions").getJSONObject(0).put("full_ms",6*60000L);
                    try{
                        store.restoreFrom(new java.io.ByteArrayInputStream(broken.toString().getBytes("UTF-8")));
                        fail("Overlapping timers accepted");
                    }catch(org.json.JSONException expected){}
                    assertEquals(1,store.restoreFrom(new java.io.ByteArrayInputStream(out.toByteArray())));
                }
            }
        }finally{context.deleteDatabase(db);}
    }
    @Test public void fullEndpointAndResumedExposureSurviveBackup() throws Exception {
        String db="ion-full-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-7200000;
        try(SessionStore store=new SessionStore(context,db)){
            record(store,wall,0,80,"Charging",1);
            record(store,wall,9,99,"Charging",1);
            record(store,wall,10,100,"Full",1);
            SessionEntry live=store.history().get(1);
            assertEquals(20,live.summary.plug.gain,0);
            assertEquals(1000,live.totalChange(),0);
            assertEquals(0,live.summary.covered);
            record(store,wall,40,75,"Charging",1);
            record(store,wall,45,80,"Charging",1);
            record(store,wall,47,82,"Charging",1);
            store.finish("Stopped");
            String uid=live.summary.uid;
            for(int pass=0;pass<2;pass++){
                SessionEntry e=store.history(uid,null).get(0);
                SessionEntry resumed=store.history().get(0);
                assertEquals(7,resumed.summary.plug.gain,0);
                assertEquals(2*60000L,ChargeWear.timeFrom80(resumed),0);
                assertEquals(20,e.summary.plug.gain,0);
                assertEquals(10*60000L,e.summary.plug.sampleMs);
                assertEquals(10*60000L,ChargeWear.timeFrom80(e),0);
                assertEquals(5000,e.capacity,0);
                if(pass==0){
                    java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
                    store.exportTo(out,false);
                    assertTrue(store.deleteSession(uid));
                    org.json.JSONObject broken=new org.json.JSONObject(out.toString("UTF-8"));
                    broken.getJSONArray("sessions").getJSONObject(0).put("charge_high_ms",18*60000L);
                    try{
                        store.restoreFrom(new java.io.ByteArrayInputStream(broken.toString().getBytes("UTF-8")));
                        fail("High-charge time exceeded measured charging time");
                    }catch(org.json.JSONException expected){}
                    assertEquals(1,store.restoreFrom(new java.io.ByteArrayInputStream(out.toByteArray())));
                }
            }
        }finally{context.deleteDatabase(db);}
    }
    @Test public void laggingStatusAndTopOffDoNotDiluteSpeedOrDuplicateHealth() throws Exception {
        String db="ion-lag-"+java.util.UUID.randomUUID();
        long wall=System.currentTimeMillis()-4*3600000;
        try(SessionStore store=new SessionStore(context,db)){
            for(int i=0;i<=45;i++)record(store,wall,i,10+2*i,"Charging",1);
            record(store,wall,60,99,"Charging",1);
            record(store,wall,120,100,"Charging",1);
            record(store,wall,180,100,"Discharging",0);
            assertEquals(3,store.history().size());
            SessionEntry charge=store.history().get(2),full=store.history().get(1);
            assertEquals(120,charge.levelRate(),0);
            assertEquals(135*60000L,full.summary.duration);
            assertEquals("Full",full.summary.mode);
            assertEquals(0,full.summary.covered);
            assertEquals(1,store.health(5000).count);
            java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
            store.exportTo(out,false);
            assertTrue(store.deleteSession(full.summary.uid));
            assertEquals(1,store.restoreFrom(new java.io.ByteArrayInputStream(out.toByteArray())));
            assertEquals("Full",store.history().get(1).summary.mode);
        }finally{context.deleteDatabase(db);}
    }
    @Test public void staleStatusAtPartialUnplugDoesNotSplitDischarge(){
        for(String stale:new String[]{"Charging","Full"}){
            String db="ion-partial-"+java.util.UUID.randomUUID();
            long wall=System.currentTimeMillis()-7200000;
            try(SessionStore store=new SessionStore(context,db)){
                record(store,wall,0,70,"Charging",1);
                record(store,wall,8,80,"Not charging",1);
                record(store,wall,9,80,"Charging",1);
                assertFalse(store.atFull());
                record(store,wall,10,80,stale,0);
                record(store,wall,11,80,stale,0);
                record(store,wall,12,79,"Discharging",0);
                assertEquals(2,store.history().size());
                assertEquals("Discharging",store.history().get(0).summary.mode);
                assertEquals(120000,store.history().get(0).summary.duration);
            }finally{context.deleteDatabase(db);}
        }
    }
    @Test public void startsFullAndSurvivesStaleStatusOnUnplug(){
        String db="ion-start-full-"+java.util.UUID.randomUUID();
        long wall=System.currentTimeMillis()-7200000;
        try(SessionStore store=new SessionStore(context,db)){
            record(store,wall,0,100,"Charging",1);
            assertTrue(store.atFull());
            record(store,wall,30,100,"Full",0);
            assertFalse(store.atFull());
            record(store,wall,31,100,"Full",0);
            record(store,wall,32,99,"Discharging",0);
            assertEquals(2,store.history().size());
            SessionEntry full=store.history().get(1);
            assertEquals("Full",full.summary.mode);
            assertEquals(30*60000L,full.summary.duration);
            assertEquals(full.summary.duration,full.onMs+full.offMs,0);
            assertEquals("Discharging",store.history().get(0).summary.mode);
        }finally{context.deleteDatabase(db);}
    }
    @Test public void twoQualifyingTopUpsCountOnceUntilUnplug(){
        String db="ion-repeat-"+java.util.UUID.randomUUID();
        long wall=System.currentTimeMillis()-7200000;
        try(SessionStore store=new SessionStore(context,db)){
            record(store,wall,0,80,"Charging",1);
            record(store,wall,10,100,"Charging",1);
            record(store,wall,40,75,"Charging",1);
            record(store,wall,52,100,"Charging",1);
            assertEquals(1,store.health(5000).count);
            record(store,wall,53,100,"Discharging",0);
            record(store,wall,80,75,"Charging",1);
            record(store,wall,92,100,"Charging",1);
            assertEquals(2,store.health(5000).count);
        }finally{context.deleteDatabase(db);}
    }
    @Test public void stopAtFirstFullUsesFinalReadingWithoutEmptyRow(){
        String db="ion-stop-full-"+java.util.UUID.randomUUID();
        long wall=System.currentTimeMillis()-7200000;
        try(SessionStore store=new SessionStore(context,db)){
            record(store,wall,0,80,"Charging",1);
            record(store,wall,9,99,"Charging",1);
            store.stopAt(sample(600000,5000000,100,"Full"),-1,600000,true,-1,wall+600000);
            assertEquals(1,store.history().size());
            assertEquals(120,store.history().get(0).levelRate(),0);
            assertEquals(1,store.health(5000).count);
        }finally{context.deleteDatabase(db);}
    }
    @Test public void chargeLimitAndReverseCurrentStayConnectedUntilCableRemoval(){
        String db="ion-limited-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-7200000;
        try(SessionStore store=new SessionStore(context,db)){
            record(store,wall,0,75,"Charging",1);
            record(store,wall,5,80,"Not charging",1);
            record(store,wall,15,79,"Discharging",2);
            record(store,wall,35,78,"Charging",2);
            record(store,wall,37,80,"Charging",2);
            assertEquals(1,store.history().size());
            record(store,wall,38,80,"Charging",0);
            SessionEntry e=store.history().get(1);
            assertEquals("Completed",e.summary.state);
            assertEquals(38*60000L,e.summary.duration);
            assertEquals(30*60000L,e.summary.plug.pausedMs(e.summary.duration));
            assertEquals(0,e.summary.plug.fullMs);
            assertEquals(60,e.levelRate(),0);
            assertEquals(0,store.health(5000).count);
        }finally{context.deleteDatabase(db);}
    }
    @Test public void onlyLocalCompleteDischargesTeachTheAlertAndChargesFeedTrends(){
        String db="ion-insights-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-86400000;
        String mode="Discharging";
        try(SessionStore store=new SessionStore(context,db)){
            for(int i=0;i<4;i++){
                store.acceptAt(sample(0,4000000,80,mode),-1,0,true,-1,wall);
                store.acceptAt(sample(900000,3900000,78,mode),-1,900000,true,-1,wall+900000);
                store.finish(i==3?"Interrupted":"Stopped");
                wall+=1800000;
            }
            DrainWatch watch=store.drainHistory();
            assertEquals(3,watch.count(true));
            assertEquals(0,watch.count(false));
            store.acceptAt(sample(0,4000000,80,mode),-1,0,true,-1,wall);
            assertFalse(store.unusualDrain(watch));
            store.acceptAt(sample(900000,3750000,75,mode),-1,900000,true,-1,wall+900000);
            store.acceptAt(sample(1800000,3500000,70,mode),-1,1800000,true,-1,wall+1800000);
            assertTrue(store.unusualDrain(watch));
            assertEquals(400,watch.usualMa,0);
            assertEquals(1000,watch.actualMa,0);
            store.finish("Stopped");
            store.getWritableDatabase().execSQL("UPDATE sessions SET usage_origin=NULL");
            assertEquals(0,store.drainHistory().count(true));
            wall+=3600000;
            store.acceptAt(sample(0,2000000,40,"Charging"),-1,0,true,-1,wall);
            store.acceptAt(sample(600000,4500000,90,"Charging"),-1,600000,true,-1,wall+600000);
            assertFalse(store.unusualDrain(watch));
            store.finish("Stopped");
            ChargeWear wear=store.trends().get().charging();
            assertEquals(1,wear.count());
            assertEquals(20,wear.highShare(),0);
        }finally{context.deleteDatabase(db);}
    }
}
