package com.ion.batterymonitor.monitoring;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import com.ion.batterymonitor.MainActivity;
import com.ion.batterymonitor.BatteryLevelRing;
import com.ion.batterymonitor.R;
import com.ion.batterymonitor.ReadingFormat;
import com.ion.batterymonitor.telemetry.BatterySnapshot;
import java.util.Locale;

/** A snapshot with explicit time and manual refresh. Never starts recording. */
public class BatteryWidget extends AppWidgetProvider {
    public static final class Light extends BatteryWidget {}
    public static final class Dark extends BatteryWidget {}
    private static final Class<?>[] PROVIDERS={BatteryWidget.class,Light.class,Dark.class};
    private static final int[] LAYOUTS={R.layout.ion_widget,R.layout.ion_widget_light,R.layout.ion_widget_dark};
    private static final String REFRESH="com.ion.batterymonitor.REFRESH_WIDGET";

    @Override public void onReceive(Context context,Intent intent){
        if(REFRESH.equals(intent.getAction()))request(context);
        else super.onReceive(context,intent);
    }
    @Override public void onUpdate(Context context,AppWidgetManager manager,int[] ids){request(context);}
    @Override public void onDisabled(Context context){request(context);}
    private void request(Context context){
        PendingResult pending=goAsync();
        try{
            MonitoringEngine.get(context).refreshWidget(()->{if(pending!=null)pending.finish();});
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
                ?String.format(Locale.getDefault(),"%.1f °C",sample.celsius):"—";
        String power=CalibrationAccounting.trusted(sample.calibration)?ReadingFormat.power(sample.watts):"—";
        views.setTextViewText(R.id.widget_level,level);
        views.setTextViewText(R.id.widget_values,power);
        views.setTextViewText(R.id.widget_temperature,temperature);
        views.setTextViewText(R.id.widget_state,sample.status);
        views.setImageViewResource(R.id.widget_status_icon,"Charging".equals(sample.status)
                ?R.drawable.ic_metric_bolt:R.drawable.ic_metric_battery);
        if(style==0){
            views.setImageViewBitmap(R.id.widget_ring,BatteryLevelRing.widgetRing(c,sample.percent));
        }else views.setViewVisibility(R.id.widget_ring,android.view.View.GONE);
        String time=android.text.format.DateUtils.formatDateTime(c,wall,
                android.text.format.DateUtils.FORMAT_SHOW_DATE|android.text.format.DateUtils.FORMAT_ABBREV_MONTH|
                android.text.format.DateUtils.FORMAT_SHOW_TIME);
        views.setTextViewText(R.id.widget_time,time);
        int flags=PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT;
        views.setOnClickPendingIntent(R.id.widget_open,PendingIntent.getActivity(c,10,
                new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),flags));
        views.setOnClickPendingIntent(R.id.widget_refresh,PendingIntent.getBroadcast(c,11,
                new Intent(c,BatteryWidget.class).setAction(REFRESH),flags));
        return views;
    }

    /** Accessed on the sampler worker only. No widget means no repeated launcher queries. */
    static final class Publisher {
        private int installed=-1;
        private long last=-1;
        private String status;
        boolean detect(Context context){
            installed=0;
            AppWidgetManager manager=AppWidgetManager.getInstance(context);
            if(manager!=null)for(int i=0;i<PROVIDERS.length;i++){
                if(manager.getAppWidgetIds(new ComponentName(context,PROVIDERS[i])).length>0)installed|=1<<i;
            }
            return installed!=0;
        }
        void publish(Context c,BatterySnapshot sample,boolean force){
            if(installed<0)detect(c);
            if(installed==0 || (!force && last>=0 && sample.elapsedMs-last<60000
                    && sample.status.equals(status)))return;
            // Throttle failed updates too, e.g. while a launcher is restarting.
            last=sample.elapsedMs;
            status=sample.status;
            AppWidgetManager manager=AppWidgetManager.getInstance(c);
            long now=System.currentTimeMillis();
            for(int i=0;i<PROVIDERS.length;i++)if((installed&(1<<i))!=0)
                manager.updateAppWidget(new ComponentName(c,PROVIDERS[i]),views(c,sample,now,i));
        }
    }
}
