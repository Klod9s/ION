package com.ion.batterymonitor.monitoring;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.PowerManager;
import android.widget.RemoteViews;
import com.ion.batterymonitor.MainActivity;
import com.ion.batterymonitor.BatteryLevelRing;
import com.ion.batterymonitor.R;
import com.ion.batterymonitor.ReadingFormat;
import com.ion.batterymonitor.telemetry.BatterySnapshot;
import java.util.Locale;

/** Compact, timestamped snapshot. Widget updates never start a recording. */
public class BatteryWidget extends AppWidgetProvider {
    public static final class Light extends BatteryWidget {}
    public static final class Dark extends BatteryWidget {}
    private static final Class<?>[] PROVIDERS={BatteryWidget.class,Light.class,Dark.class};
    private static final int[] LAYOUTS={R.layout.ion_widget,R.layout.ion_widget_light,R.layout.ion_widget_dark};

    @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager manager,int id,android.os.Bundle options){
        request(c);
    }
    @Override public void onUpdate(Context context,AppWidgetManager manager,int[] ids){request(context);}
    @Override public void onDisabled(Context context){request(context);}
    private void request(Context context){
        PendingResult pending=goAsync();
        try{
            MonitoringEngine.get(context).refreshWidget(true,false,()->{if(pending!=null)pending.finish();});
        }catch(RuntimeException failure){
            if(pending!=null)pending.finish();
            android.util.Log.w("IonMonitor","Widget request unavailable",failure);
        }
    }

    static RemoteViews views(Context c,BatterySnapshot sample,long wall){
        return views(c,sample,wall,0);
    }
    static RemoteViews views(Context c,BatterySnapshot sample,long wall,int style){
        RemoteViews views=new RemoteViews(c.getPackageName(),LAYOUTS[style]);
        String level=sample.percent>=0 && sample.percent<=100
                ?String.format(Locale.getDefault(),"%.0f%%",sample.percent):"—";
        String temperature=Double.isFinite(sample.celsius)
                ?String.format(Locale.getDefault(),"%.1f°C",sample.celsius):"—";
        String power=CalibrationAccounting.trusted(sample.calibration)?ReadingFormat.power(sample.watts):"—";
        views.setTextViewText(R.id.widget_level,level);
        views.setTextViewText(R.id.widget_values,power);
        views.setTextViewText(R.id.widget_temperature,temperature);
        views.setContentDescription(R.id.widget_status_icon,sample.status);
        views.setImageViewResource(R.id.widget_status_icon,"Charging".equals(sample.status)
                ?R.drawable.ic_metric_bolt:R.drawable.ic_metric_battery);
        if(style==0){
            views.setImageViewBitmap(R.id.widget_ring,BatteryLevelRing.widgetRing(c,sample.percent));
        }else views.setViewVisibility(R.id.widget_ring,android.view.View.GONE);
        String time=new java.text.SimpleDateFormat("HH:mm",Locale.getDefault()).format(new java.util.Date(wall));
        views.setTextViewText(R.id.widget_time,time);
        views.setContentDescription(R.id.widget_time,android.text.format.DateUtils.formatDateTime(c,wall,
                android.text.format.DateUtils.FORMAT_SHOW_DATE|android.text.format.DateUtils.FORMAT_SHOW_TIME));
        int flags=PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT;
        views.setOnClickPendingIntent(R.id.widget_open,PendingIntent.getActivity(c,10,
                new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),flags));
        return views;
    }

    /** One process-local receiver shared by all styles while the recording service is off. */
    private static final class Signals extends BroadcastReceiver {
        private int level=-1,status=-1,plug=-1;
        @Override public void onReceive(Context c,Intent intent){
            boolean battery=Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction());
            if(battery){
                int l=intent.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);
                int s=intent.getIntExtra(BatteryManager.EXTRA_STATUS,-1);
                int p=intent.getIntExtra(BatteryManager.EXTRA_PLUGGED,-1);
                if(level==l && status==s && plug==p)return;
                level=l;status=s;plug=p;
                if(isInitialStickyBroadcast())return;
            }
            PowerManager power=c.getSystemService(PowerManager.class);
            if(power==null || !power.isInteractive())return;
            PendingResult pending=goAsync();
            try{MonitoringEngine.get(c).refreshWidget(false,battery,pending::finish);}
            catch(RuntimeException e){
                pending.finish();
                android.util.Log.w("IonMonitor","Widget signal unavailable",e);
            }
        }
    }

    /** Accessed on the sampler worker only. No widget means no repeated launcher queries. */
    static final class Publisher {
        private int installed=-1;
        private Signals signals;
        private final WidgetUpdates updates=new WidgetUpdates();

        void observe(Context c,boolean recording){
            boolean needed=installed>0 && !recording;
            if(needed==(signals!=null))return;
            try{
                if(needed){
                    IntentFilter filter=new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
                    filter.addAction(Intent.ACTION_SCREEN_ON);
                    filter.addAction(Intent.ACTION_USER_PRESENT);
                    filter.addAction(Intent.ACTION_TIME_TICK);
                    Signals receiver=new Signals();
                    if(Build.VERSION.SDK_INT>=33)c.registerReceiver(receiver,filter,Context.RECEIVER_NOT_EXPORTED);
                    else c.registerReceiver(receiver,filter);
                    signals=receiver;
                }else{
                    Signals receiver=signals;
                    signals=null;
                    c.unregisterReceiver(receiver);
                }
            }catch(RuntimeException e){android.util.Log.w("IonMonitor","Widget signals unavailable",e);}
        }
        boolean detect(Context c,boolean recording){
            int mask=0;
            AppWidgetManager manager=AppWidgetManager.getInstance(c);
            if(manager!=null)for(int i=0;i<PROVIDERS.length;i++){
                if(manager.getAppWidgetIds(new ComponentName(c,PROVIDERS[i])).length>0)mask|=1<<i;
            }
            installed=mask;
            observe(c,recording);
            return installed>0;
        }
        boolean needsSnapshot(long now,boolean batteryChanged){
            return installed>0 && updates.needsSnapshot(now,batteryChanged);
        }
        void publish(Context c,BatterySnapshot sample,boolean force,boolean recording){
            if(installed<0)detect(c,recording);
            if(installed==0 || !updates.accept(sample,force))return;
            AppWidgetManager manager=AppWidgetManager.getInstance(c);
            long now=System.currentTimeMillis();
            for(int i=0;i<PROVIDERS.length;i++)if((installed&(1<<i))!=0){
                try{manager.updateAppWidget(new ComponentName(c,PROVIDERS[i]),views(c,sample,now,i));}
                catch(RuntimeException e){android.util.Log.w("IonMonitor","Widget update unavailable",e);}
            }
        }
    }
}
