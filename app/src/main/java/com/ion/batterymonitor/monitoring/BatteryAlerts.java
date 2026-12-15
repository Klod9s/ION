package com.ion.batterymonitor.monitoring;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import com.ion.batterymonitor.MainActivity;
import com.ion.batterymonitor.R;
import com.ion.batterymonitor.telemetry.BatterySnapshot;

/** Called only by the existing recording worker; never requests exact alarms. */
final class BatteryAlerts {
    private final Context context;
    private final NotificationManager manager;
    private final SharedPreferences prefs;
    private final AlertPolicy policy=new AlertPolicy();
    private int lastHigh=-1,lastLow=-1,lastHot=-1;
    private static final String CHANNEL="ion_alerts";
    BatteryAlerts(Context c){
        context=c;manager=c.getSystemService(NotificationManager.class);
        prefs=c.getSharedPreferences("alerts",Context.MODE_PRIVATE);
    }
    void reset(){policy.reset();}
    void observe(BatterySnapshot s){
        int high=prefs.getInt("high",0),low=prefs.getInt("low",0),hot=prefs.getInt("hot",0);
        if(high!=lastHigh)policy.reset(AlertPolicy.HIGH);
        if(low!=lastLow)policy.reset(AlertPolicy.LOW);
        if(hot!=lastHot)policy.reset(AlertPolicy.HOT);
        lastHigh=high;lastLow=low;lastHot=hot;
        if(high==0&&low==0&&hot==0||manager==null)return;
        int flags=policy.evaluate(s.percent,s.celsius,"Charging".equals(s.status)||"Full".equals(s.status),
                "Discharging".equals(s.status),high,low,hot);
        if(flags==0)return;
        int unsent=flags;
        try{
            if(!manager.areNotificationsEnabled())return;
            // A disabled alert channel must not consume a threshold crossing.
            NotificationChannel existing=manager.getNotificationChannel(CHANNEL);
            if(existing!=null&&existing.getImportance()==NotificationManager.IMPORTANCE_NONE)return;
            manager.createNotificationChannel(new NotificationChannel(CHANNEL,"Battery alerts",NotificationManager.IMPORTANCE_HIGH));
            PendingIntent open=PendingIntent.getActivity(context,3,new Intent(context,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            if((flags&AlertPolicy.HIGH)!=0)notify(AlertPolicy.HIGH,context.getString(R.string.alert_high),open);
            unsent&=~AlertPolicy.HIGH;
            if((flags&AlertPolicy.LOW)!=0)notify(AlertPolicy.LOW,context.getString(R.string.alert_low),open);
            unsent&=~AlertPolicy.LOW;
            if((flags&AlertPolicy.HOT)!=0)notify(AlertPolicy.HOT,context.getString(R.string.alert_hot),open);
            unsent&=~AlertPolicy.HOT;
        }finally{policy.reset(unsent);}
    }
    private void notify(int id,String message,PendingIntent open){
        manager.notify(200+id,new Notification.Builder(context,CHANNEL).setSmallIcon(R.drawable.ic_ion)
                .setContentTitle("ION").setContentText(message).setContentIntent(open).setAutoCancel(true).build());
    }
}
