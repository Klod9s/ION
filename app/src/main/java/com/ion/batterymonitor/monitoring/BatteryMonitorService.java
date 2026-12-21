package com.ion.batterymonitor.monitoring;

import android.app.Service;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.IBinder;
import android.os.BatteryManager;
import com.ion.batterymonitor.MainActivity;
import com.ion.batterymonitor.R;

public final class BatteryMonitorService extends Service {
    static final String SILENCE_TARGET="com.ion.batterymonitor.SILENCE_TARGET";
    public static final String STOP = "com.ion.batterymonitor.STOP";
    private static final String CHANNEL = "ion_monitor";
    private boolean registered;
    private int lastStatus = -1, lastLevel = -1, lastPlug = -1, lastTemp = Integer.MIN_VALUE;
    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String action = i.getAction();
            boolean screen = Intent.ACTION_SCREEN_ON.equals(action) || Intent.ACTION_SCREEN_OFF.equals(action);
            boolean connectionChanged=false;
            if (Intent.ACTION_BATTERY_CHANGED.equals(action)) {
                int status = i.getIntExtra(BatteryManager.EXTRA_STATUS,-1);
                int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);
                int plug = i.getIntExtra(BatteryManager.EXTRA_PLUGGED,-1);
                if(plug==0&&lastPlug>0)BatteryAlerts.silenceTarget(c);
                int temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,Integer.MIN_VALUE);
                // Only threshold crossings, not every temperature fluctuation, wake the worker.
                int hot=getSharedPreferences("alerts",MODE_PRIVATE).getInt("hot",0);
                boolean tempCross=hot>0 && (temp>=hot*10)!=(lastTemp>=hot*10);
                boolean cooled=hot>0 && (temp<=(hot-2)*10)!=(lastTemp<=(hot-2)*10);
                lastTemp=temp;
                if (status == lastStatus && level == lastLevel && plug == lastPlug && !tempCross && !cooled) return;
                connectionChanged=lastPlug>=0 && (plug!=lastPlug || status!=lastStatus);
                lastStatus = status; lastLevel = level; lastPlug = plug;
            }
            if (screen || connectionChanged) {
                // Capture the boundary before the phone can suspend again.
                BroadcastReceiver.PendingResult pending = goAsync();
                try { MonitoringEngine.get(c).event(screen?android.os.SystemClock.elapsedRealtime():-1, pending::finish); }
                catch (RuntimeException e) { pending.finish(); throw e; }
                return;
            }
            MonitoringEngine.get(c).event(-1);
        }
    };
    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        if(intent!=null&&SILENCE_TARGET.equals(intent.getAction())){
            BatteryAlerts.silenceTarget(this);
            if(!registered)stopSelf(startId);
            return START_NOT_STICKY;
        }
        if (intent == null || STOP.equals(intent.getAction())) { stopSelf(); return START_NOT_STICKY; }
        // Duplicate start intents must not reset the ongoing notification or session.
        if(registered)return START_NOT_STICKY;
        NotificationManager nm = getSystemService(NotificationManager.class);
        try {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Battery monitoring",NotificationManager.IMPORTANCE_LOW));
            startForeground(100,notification(this));
            if(!canNotify(this)){stopSelf();return START_NOT_STICKY;}
        }catch(RuntimeException failure){
            android.util.Log.w("IonMonitor","Foreground start failed",failure);stopSelf();return START_NOT_STICKY;
        }
        if (!registered) {
            IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            filter.addAction(Intent.ACTION_SCREEN_ON); filter.addAction(Intent.ACTION_SCREEN_OFF);
            try{
                if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver,filter,Context.RECEIVER_NOT_EXPORTED);
                else registerReceiver(receiver,filter);
                registered = true;
                MonitoringEngine.get(this).setRecording(true);
            }catch(RuntimeException failure){android.util.Log.w("IonMonitor","Receiver registration failed",failure);stopSelf();}
        }
        return START_NOT_STICKY;
    }
    public static boolean canNotify(Context c){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        if(nm==null||!nm.areNotificationsEnabled())return false;
        NotificationChannel channel=nm.getNotificationChannel(CHANNEL);
        return channel==null||channel.getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    static Notification notification(Context c){
        PendingIntent open=PendingIntent.getActivity(c,1,new Intent(c,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop=PendingIntent.getService(c,2,new Intent(c,BatteryMonitorService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_ion)
                .setContentTitle("ION").setContentText(c.getString(R.string.monitoring_notification)).setContentIntent(open)
                .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
                .addAction(new Notification.Action.Builder(null,c.getString(R.string.monitoring_stop),stop).build()).build();
    }
    @Override public void onDestroy() {
        if (registered) { try{unregisterReceiver(receiver);}catch(IllegalArgumentException e){android.util.Log.w("IonMonitor","Receiver already removed",e);} registered = false; }
        MonitoringEngine.get(this).setRecording(false);
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent i) { return null; }
}
