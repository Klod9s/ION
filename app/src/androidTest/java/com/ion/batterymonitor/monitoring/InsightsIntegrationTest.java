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
            assertTrue(widget.findViewById(R.id.widget_refresh).hasOnClickListeners());
            BatterySnapshot provisional=new BatterySnapshot(1,0,0,Double.NaN,2000,4,Double.NaN,
                    "Charging","test","µA · Checking (unverified)");
            BatteryWidget.views(context,provisional,System.currentTimeMillis()).reapply(context,widget);
            assertEquals("—",level.getText().toString());
            assertEquals(context.getString(R.string.widget_values,"—","—"),values.getText().toString());
        });
    }
    @Test public void widgetHasNoPeriodicWakeups(){
        if(!context.getPackageManager().hasSystemFeature("android.software.app_widgets"))return;
        ComponentName provider=new ComponentName(context,BatteryWidget.class);
        for(AppWidgetProviderInfo info:AppWidgetManager.getInstance(context).getInstalledProviders()){
            if(provider.equals(info.provider)){
                assertEquals(0,info.updatePeriodMillis);
                assertEquals(R.layout.ion_widget,info.initialLayout);
                return;
            }
        }
        fail("Missing ION widget provider");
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
