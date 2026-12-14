package com.ion.batterymonitor.monitoring;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import com.ion.batterymonitor.MainActivity;

public final class MonitorTile extends TileService {
    @Override public void onStartListening(){super.onStartListening();update();}
    private void update(){
        Tile tile=getQsTile();
        if(tile==null)return;
        tile.setState(MonitoringEngine.get(this).isRecording()?Tile.STATE_ACTIVE:Tile.STATE_INACTIVE);
        tile.updateTile();
    }
    @Override public void onClick(){
        super.onClick();
        if(isLocked()){unlockAndRun(this::toggle);return;}
        toggle();
    }
    private void toggle(){
        if(MonitoringEngine.get(this).isRecording()){
            stopService(new Intent(this,BatteryMonitorService.class));return;
        }
        // Start through a visible activity to satisfy modern FGS start restrictions.
        Intent intent=new Intent(this,MainActivity.class).setAction(MainActivity.START_FROM_TILE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if(Build.VERSION.SDK_INT>=34)startActivityAndCollapse(PendingIntent.getActivity(this,4,intent,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        else openLegacy(intent);
    }
    // The PendingIntent overload was added in API 34. Older Android versions
    // require the Intent overload; never invoke it on Android 14 or newer.
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    @SuppressWarnings("deprecation")
    private void openLegacy(Intent intent){
        if(Build.VERSION.SDK_INT<34) startActivityAndCollapse(intent);
    }
}
