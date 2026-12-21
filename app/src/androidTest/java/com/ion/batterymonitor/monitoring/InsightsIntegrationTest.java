package com.ion.batterymonitor.monitoring;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.ion.batterymonitor.R;
import com.ion.batterymonitor.telemetry.BatterySnapshot;
import java.util.Locale;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class InsightsIntegrationTest {
    private final Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
    private static BatterySnapshot sample(long t,long q,double percent,String mode){
        return new BatterySnapshot(t,0,q,percent,"Charging".equals(mode)?1000:-1000,4,32,mode,"test","µA · Manual");
    }
    @Test public void widgetInflatesShowsSignedPowerAndHidesUnverifiedPower(){
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            FrameLayout host=new FrameLayout(context);
            View widget=BatteryWidget.views(context,sample(0,3000000,60,"Discharging"),
                    System.currentTimeMillis()).apply(context,host);
            TextView level=widget.findViewById(R.id.widget_level);
            assertEquals(String.format(Locale.getDefault(),"%.0f%%",60.0),level.getText().toString());
            TextView values=widget.findViewById(R.id.widget_values);
            assertTrue(values.getText().toString().contains(String.format(Locale.getDefault(),"%.2f W",-4.0)));
            assertTrue(widget.findViewById(R.id.widget_open).hasOnClickListeners());
            assertEquals("Discharging",widget.findViewById(R.id.widget_status_icon).getContentDescription());
            assertTrue(((TextView)widget.findViewById(R.id.widget_time)).getText().toString().contains(":"));
            BatterySnapshot provisional=new BatterySnapshot(1,0,0,Double.NaN,2000,4,Double.NaN,
                    "Charging","test","µA · Checking (unverified)");
            BatteryWidget.views(context,provisional,System.currentTimeMillis()).reapply(context,widget);
            assertEquals("—",level.getText().toString());
            assertEquals("—",values.getText().toString());
            assertEquals("—",((TextView)widget.findViewById(R.id.widget_temperature)).getText().toString());
            for(int style=0;style<3;style++){
                View card=BatteryWidget.views(context,sample(0,5000000,100,"Full"),
                        System.currentTimeMillis(),style).apply(context,host);
                assertEquals("Full",card.findViewById(R.id.widget_status_icon).getContentDescription());
                assertTrue(card.findViewById(R.id.widget_open).hasOnClickListeners());
                assertEquals(style==0?View.VISIBLE:View.GONE,card.findViewById(R.id.widget_ring).getVisibility());
                int color=((TextView)card.findViewById(R.id.widget_level)).getCurrentTextColor();
                assertEquals(style==0?0xfffaf9f6:style==1?0xff000000:0xffffffff,color);
                for(int[] size:new int[][]{{110,40},{140,56},{210,64}}){
                    float density=context.getResources().getDisplayMetrics().density;
                    card.measure(View.MeasureSpec.makeMeasureSpec(Math.round(size[0]*density),View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(Math.round(size[1]*density),View.MeasureSpec.EXACTLY));
                    card.layout(0,0,card.getMeasuredWidth(),card.getMeasuredHeight());
                    for(int id:new int[]{R.id.widget_time,R.id.widget_level,R.id.widget_values,R.id.widget_temperature}){
                        TextView field=card.findViewById(id);
                        assertTrue(field.getWidth()>0 && field.getHeight()>0);
                        assertEquals(1,field.getLineCount());
                        assertEquals(0,field.getLayout().getEllipsisCount(0));
                        assertEquals(field.getText().length(),field.getLayout().getLineEnd(0));
                    }
                }
            }
        });
    }
    private static void record(SessionStore store,long wall,int minute,int percent,String status,int plugged){
        long t=minute*60000L;
        BatterySnapshot s=new BatterySnapshot(t,0,percent*50000L,percent,"Charging".equals(status)?3000:0,
                4,32,status,"test","µA · Manual",plugged);
        store.acceptAt(s,60000,t,true,-1,wall+t);
    }
    @Test public void oneChargeUntilUnplugKeepsRatesHealthAndBackup() throws Exception {
        String db="ion-plug-"+java.util.UUID.randomUUID()+".db";
        long wall=System.currentTimeMillis()-7200000;
        try(SessionStore store=new SessionStore(context,db)){
            for(int i=0;i<=52;i++)record(store,wall,i,48+i,"Charging",1);
            SessionEntry live=store.history().get(0);
            assertEquals(52*60000L,live.summary.covered);
            assertEquals(10.4,live.summary.wh,.0001);
            String uid=live.summary.uid;
            record(store,wall,53,100,"Full",1);
            record(store,wall,57,99,"Full",1);
            assertEquals(1,store.history().size());
            assertEquals("Recording",store.history().get(0).summary.state);
            record(store,wall,58,99,"Discharging",0);
            assertEquals(2,store.history().size());
            assertEquals("Discharging",store.history().get(0).summary.mode);
            assertEquals(1,store.health(5000).count);
            for(int pass=0;pass<2;pass++){
                SessionEntry e=store.history(uid,null).get(0);
                assertEquals("Completed",e.summary.state);
                assertEquals(58*60000L,e.summary.duration);
                assertEquals(53*60000L,e.summary.plug.chargingMs);
                assertEquals(5*60000L,e.summary.plug.fullMs);
                assertEquals(52*60000L,e.timing().observedAt(100));
                assertEquals(60,e.levelRate(),0);
                assertEquals(2600,e.totalChange(),.001);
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
    @Test public void allWidgetsRequestCompactAutomaticUpdates(){
        if(!context.getPackageManager().hasSystemFeature("android.software.app_widgets"))return;
        java.util.Map<ComponentName,Integer> expected=new java.util.HashMap<>();
        expected.put(new ComponentName(context,BatteryWidget.class),R.layout.ion_widget);
        expected.put(new ComponentName(context,BatteryWidget.Light.class),R.layout.ion_widget_light);
        expected.put(new ComponentName(context,BatteryWidget.Dark.class),R.layout.ion_widget_dark);
        for(AppWidgetProviderInfo info:AppWidgetManager.getInstance(context).getInstalledProviders()){
            Integer layout=expected.remove(info.provider);
            if(layout!=null){
                assertEquals(1800000,info.updatePeriodMillis);
                if(android.os.Build.VERSION.SDK_INT>=31){
                    assertEquals(2,info.targetCellWidth);
                    assertEquals(1,info.targetCellHeight);
                }
                assertEquals(layout.intValue(),info.initialLayout);
            }
        }
        assertTrue(expected.toString(),expected.isEmpty());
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
