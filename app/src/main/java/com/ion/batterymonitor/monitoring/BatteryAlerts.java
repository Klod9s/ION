package com.ion.batterymonitor.monitoring;

import android.app.Notification;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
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
    private boolean wasCharging;
    private DrainWatch drain;
    private static final int DRAIN_ID=208;
    private int lastHigh=-1,lastLow=-1,lastHot=-1;
    private static final String TARGET_CHANNEL="ion_charge_target";
    private static final int TARGET_ID=200+AlertPolicy.HIGH;
    private static final String CHANNEL="ion_alerts";
    BatteryAlerts(Context c){
        context=c;manager=c.getSystemService(NotificationManager.class);
        prefs=c.getSharedPreferences("alerts",Context.MODE_PRIVATE);
    }
    static void silenceTarget(Context context){
        NotificationManager manager=context.getSystemService(NotificationManager.class);
        try{
            if(manager!=null)manager.cancel(TARGET_ID);
        }catch(RuntimeException e){
            android.util.Log.w("IonMonitor","Could not dismiss charge alarm",e);
        }
    }
    void reset(){policy.reset();clearDrain();}
    void clearDrain(){
        drain=null;
        if(manager!=null)try{manager.cancel(DRAIN_ID);}
        catch(RuntimeException e){android.util.Log.w("IonMonitor","Cannot clear drain alert",e);}
    }
    void checkDrain(BatterySnapshot s,SessionStore store,boolean started){
        if(started || s.plugged>0 || !"Discharging".equals(s.status)){
            if(drain!=null)clearDrain();
            if(s.plugged>0 || !"Discharging".equals(s.status))return;
        }
        if(manager==null || !prefs.getBoolean("drain",false)){
            if(drain!=null)clearDrain();
            return;
        }
        if(drain==null){
            // If storage is temporarily unavailable, wait for the next session before learning again.
            drain=new DrainWatch();
            drain=store.drainHistory();
        }
        if(!store.unusualDrain(drain) || !manager.areNotificationsEnabled())return;
        NotificationChannel channel=manager.getNotificationChannel(CHANNEL);
        if(channel!=null && channel.getImportance()==NotificationManager.IMPORTANCE_NONE)return;
        if(channel==null)manager.createNotificationChannel(new NotificationChannel(CHANNEL,"Battery alerts",NotificationManager.IMPORTANCE_HIGH));
        PendingIntent open=PendingIntent.getActivity(context,3,new Intent(context,MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        String detail=context.getString(R.string.drain_detail,drain.actualMa,drain.usualMa,drain.elapsed/60000);
        manager.notify(DRAIN_ID,new Notification.Builder(context,CHANNEL).setSmallIcon(R.drawable.ic_ion)
                .setContentTitle(context.getString(R.string.drain_title)).setContentText(detail)
                .setStyle(new Notification.BigTextStyle().bigText(detail)).setContentIntent(open)
                .setAutoCancel(true).setTimeoutAfter(3600000L).build());
        drain.delivered();
    }
    void targetChanged(int high){
        // A sample may have observed the new preference before this worker task.
        if(high==lastHigh)return;
        silenceTarget(context);
        policy.reset(AlertPolicy.HIGH);
        lastHigh=high;
    }
    void observe(BatterySnapshot s){
        int high=prefs.getInt("high",0),low=prefs.getInt("low",0),hot=prefs.getInt("hot",0);
        boolean charging=s.plugged!=0 && ("Charging".equals(s.status)||"Full".equals(s.status));
        if(lastHigh>0&&(high!=lastHigh||(!charging&&wasCharging)))silenceTarget(context);
        wasCharging=charging;
        if(high!=lastHigh)policy.reset(AlertPolicy.HIGH);
        if(low!=lastLow)policy.reset(AlertPolicy.LOW);
        if(hot!=lastHot)policy.reset(AlertPolicy.HOT);
        lastHigh=high;lastLow=low;lastHot=hot;
        if(high==0&&low==0&&hot==0||manager==null)return;
        int flags=policy.evaluate(s.percent,s.celsius,charging,
                s.plugged<=0 && "Discharging".equals(s.status),high,low,hot);
        if(flags==0)return;
        int unsent=flags;
        try{
            if(!manager.areNotificationsEnabled())return;
            PendingIntent open=PendingIntent.getActivity(context,3,new Intent(context,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            // Keep each channel independent. A muted channel must not consume a crossing.
            if((flags&AlertPolicy.HIGH)!=0){
                try{
                    if(postTarget(high,open))unsent&=~AlertPolicy.HIGH;
                }catch(RuntimeException e){
                    android.util.Log.w("IonMonitor","Charge alarm unavailable",e);
                }
            }
            if((flags&(AlertPolicy.LOW|AlertPolicy.HOT))==0)return;
            NotificationChannel existing=manager.getNotificationChannel(CHANNEL);
            if(existing!=null&&existing.getImportance()==NotificationManager.IMPORTANCE_NONE)return;
            manager.createNotificationChannel(new NotificationChannel(CHANNEL,"Battery alerts",NotificationManager.IMPORTANCE_HIGH));
            if((flags&AlertPolicy.LOW)!=0)notify(AlertPolicy.LOW,context.getString(R.string.alert_low),open);
            unsent&=~AlertPolicy.LOW;
            if((flags&AlertPolicy.HOT)!=0)notify(AlertPolicy.HOT,context.getString(R.string.alert_hot),open);
            unsent&=~AlertPolicy.HOT;
        }finally{policy.reset(unsent);}
    }
    private boolean postTarget(int high,PendingIntent open){
        NotificationChannel channel=manager.getNotificationChannel(TARGET_CHANNEL);
        if(channel==null){
            channel=new NotificationChannel(TARGET_CHANNEL,context.getString(R.string.charge_alarm),NotificationManager.IMPORTANCE_HIGH);
            channel.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                    new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            manager.createNotificationChannel(channel);
        }else if(channel.getImportance()==NotificationManager.IMPORTANCE_NONE)return false;
        Intent intent=new Intent(context,BatteryMonitorService.class).setAction(BatteryMonitorService.SILENCE_TARGET);
        PendingIntent silence=PendingIntent.getService(context,4,intent,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification alarm=new Notification.Builder(context,TARGET_CHANNEL)
                .setSmallIcon(R.drawable.ic_ion).setCategory(Notification.CATEGORY_ALARM)
                .setContentTitle(context.getString(R.string.charge_reached,high))
                .setContentText(context.getString(R.string.charge_unplug))
                .setContentIntent(open).setAutoCancel(true).setTimeoutAfter(60_000L)
                .addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(context,R.drawable.ic_ion),
                        context.getString(R.string.charge_silence),silence).build()).build();
        alarm.flags|=Notification.FLAG_INSISTENT;
        manager.notify(TARGET_ID,alarm);
        return true;
    }
    private void notify(int id,String message,PendingIntent open){
        manager.notify(200+id,new Notification.Builder(context,CHANNEL).setSmallIcon(R.drawable.ic_ion)
                .setContentTitle("ION").setContentText(message).setContentIntent(open).setAutoCancel(true).build());
    }
}
