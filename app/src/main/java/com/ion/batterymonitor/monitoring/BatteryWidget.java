package com.ion.batterymonitor.monitoring;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import com.ion.batterymonitor.MainActivity;
import com.ion.batterymonitor.R;
import com.ion.batterymonitor.ReadingFormat;
import com.ion.batterymonitor.telemetry.BatterySnapshot;
import java.util.Locale;

/** A snapshot with explicit time and manual refresh. Never starts recording. */
public final class BatteryWidget extends AppWidgetProvider {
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
        RemoteViews views=new RemoteViews(c.getPackageName(),R.layout.ion_widget);
        String level=sample.percent>=0 && sample.percent<=100
                ?String.format(Locale.getDefault(),"%.0f%%",sample.percent):"—";
        String temperature=Double.isFinite(sample.celsius)
                ?String.format(Locale.getDefault(),"%.1f °C",sample.celsius):"—";
        String power=CalibrationAccounting.trusted(sample.calibration)?ReadingFormat.power(sample.watts):"—";
        views.setTextViewText(R.id.widget_level,level);
        views.setTextViewText(R.id.widget_values,c.getString(R.string.widget_values,power,temperature));
        String time=android.text.format.DateUtils.formatDateTime(c,wall,
                android.text.format.DateUtils.FORMAT_SHOW_DATE|android.text.format.DateUtils.FORMAT_ABBREV_MONTH|
                android.text.format.DateUtils.FORMAT_SHOW_TIME);
        views.setTextViewText(R.id.widget_time,c.getString(R.string.widget_time,time));
        int flags=PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT;
        views.setOnClickPendingIntent(R.id.widget_open,PendingIntent.getActivity(c,10,
                new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),flags));
        views.setOnClickPendingIntent(R.id.widget_refresh,PendingIntent.getBroadcast(c,11,
                new Intent(c,BatteryWidget.class).setAction(REFRESH),flags));
        return views;
    }

    /** Accessed on the sampler worker only. No widget means no repeated launcher queries. */
    static final class Publisher {
        private Boolean installed;
        private long last=-1;
        private String status;
        boolean detect(Context context){
            installed=false;
            AppWidgetManager manager=AppWidgetManager.getInstance(context);
            if(manager!=null)installed=manager.getAppWidgetIds(new ComponentName(context,BatteryWidget.class)).length>0;
            return installed;
        }
        void publish(Context c,BatterySnapshot sample,boolean force){
            if(installed==null)detect(c);
            if(!installed || (!force && last>=0 && sample.elapsedMs-last<60000
                    && sample.status.equals(status)))return;
            // Throttle failed updates too, e.g. while a launcher is restarting.
            last=sample.elapsedMs;
            status=sample.status;
            AppWidgetManager.getInstance(c).updateAppWidget(new ComponentName(c,BatteryWidget.class),
                    views(c,sample,System.currentTimeMillis()));
        }
    }
}
