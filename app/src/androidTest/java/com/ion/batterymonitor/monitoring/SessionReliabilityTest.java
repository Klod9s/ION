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
            assertEquals(35000,store.dashboard().duration(DashboardUsage.TOTAL));
            DashboardUsage closed=store.stopAt(sample(41000,4001000,79,"Charging"),5000,41000,true,-1,wall+40000);
            assertEquals(40000,closed.duration(DashboardUsage.TOTAL));
            assertEquals(2,store.summaries().size());
        }finally{c.deleteDatabase(db);}
    }
}
