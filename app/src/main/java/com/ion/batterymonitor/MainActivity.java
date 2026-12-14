package com.ion.batterymonitor;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.widget.EditText;
import com.ion.batterymonitor.monitoring.UsageHistory;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.ion.batterymonitor.monitoring.BatteryMonitorService;
import com.ion.batterymonitor.monitoring.MonitoringEngine;
import com.ion.batterymonitor.telemetry.BatterySnapshot;
import com.ion.batterymonitor.telemetry.CurrentCalibration;
import java.util.Locale;
import java.util.function.Consumer;

public final class MainActivity extends Activity {
    public static final String START_FROM_TILE="com.ion.batterymonitor.START_FROM_TILE";
    private boolean tileStart;
    private int bg,card,fg,muted,accent,border;
    private boolean active, startAfterPermission, starting;
    private MonitoringEngine engine;
    private LinearLayout content,history;
    private TextView percent,state,current,watts,voltage,temp,diagnostics;
    private Button unitButton,recordButton;
    private TextView usageText,healthText,cycleText;
    private Button usageButton;
    private int usageGeneration, healthGeneration, designMah;
    private final LiveGraph[] graphs=new LiveGraph[4];
    private CurrentCalibration.Unit selected=CurrentCalibration.Unit.AUTO;
    private final Consumer<BatterySnapshot> observer=s->{if(active)render(s);};
    @Override public void onCreate(Bundle saved) {
        String theme=getSharedPreferences("ui",MODE_PRIVATE).getString("theme","system");
        boolean dark="dark".equals(theme)||("system".equals(theme)&&(getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES);
        setTheme(dark?R.style.Theme_ION:R.style.Theme_ION_Light);
        super.onCreate(saved);
        consumeTileIntent(getIntent());
        bg=dark?0xff141414:0xfff7f7f7;card=dark?0xff1b1b1b:0xffffffff;
        fg=dark?0xffeeeeee:0xff181818;muted=dark?0xffaaaaaa:0xff626262;accent=dark?0xffffbf50:0xff9a5d00;border=dark?0xff303030:0xffdddddd;
        engine=MonitoringEngine.get(this);
        try{selected=CurrentCalibration.Unit.valueOf(getSharedPreferences("calibration",MODE_PRIVATE).getString("manual","AUTO"));}catch(IllegalArgumentException ignored){}
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(bg);
        content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(16),dp(16),dp(16),dp(16));scroll.addView(content);
        scroll.setOnApplyWindowInsetsListener((v,insets)->{
            if(Build.VERSION.SDK_INT>=35){android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());content.setPadding(dp(16)+bars.left,dp(16)+bars.top,dp(16)+bars.right,dp(16)+bars.bottom);}
            return insets;
        });
        setContentView(scroll);if(Build.VERSION.SDK_INT>=35)scroll.requestApplyInsets();
        LinearLayout header=new LinearLayout(this);header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView title=text("ION",26,fg);title.setTypeface(null,Typeface.BOLD);
        header.addView(title,new LinearLayout.LayoutParams(0,-2,1));Button settings=button("Theme");header.addView(settings);content.addView(header);
        settings.setOnClickListener(v->chooseTheme(theme));
        content.addView(text("Battery monitor",14,muted));
        LinearLayout hero=panel("Battery");percent=text("—",44,accent);hero.addView(percent);state=text("Reading…",14,muted);hero.addView(state);
        recordButton=button("Start monitoring");hero.addView(recordButton);recordButton.setOnClickListener(v->toggleRecording());
        content.addView(text("Live readings · last 60 seconds",14,muted));
        current=metric("Current",0);watts=metric("Battery-side power",1);temp=metric("Temperature",2);
        LinearLayout level=panel("Battery level");addGraph(level,3);
        LinearLayout detail=panel("Voltage");voltage=text("—",24,fg);detail.addView(voltage);
        LinearLayout diag=panel("Calibration");diagnostics=text("Waiting for readings…",13,muted);diag.addView(diagnostics);
        unitButton=button("");diag.addView(unitButton);updateUnitLabel();
        unitButton.setOnClickListener(v->{
            CurrentCalibration.Unit[] units=CurrentCalibration.Unit.values();
            new AlertDialog.Builder(this).setTitle("Current unit").setSingleChoiceItems(new String[]{"Automatic","Microamps (µA)","Milliamps (mA)"},selected.ordinal(),(d,i)->{selected=units[i];engine.setUnit(selected);updateUnitLabel();d.dismiss();}).setNegativeButton("Cancel",null).show();
        });
        Button reset=button("Reset calibration");diag.addView(reset);reset.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Reset calibration?").setMessage("Clear inferred units, sign and manual override.").setPositiveButton("Reset",(d,w)->{selected=CurrentCalibration.Unit.AUTO;engine.resetCalibration();updateUnitLabel();}).setNegativeButton("Cancel",null).show());
        LinearLayout apps=panel("App activity");
        usageText=text(getString(R.string.usage_idle),13,muted);apps.addView(usageText);
        usageButton=button(getString(R.string.usage_settings));apps.addView(usageButton);
        usageButton.setOnClickListener(v->readUsage());
        Button access=button(getString(R.string.usage_settings));apps.addView(access);
        access.setOnClickListener(v->openUsageSettings());
        LinearLayout health=panel("Battery health");
        cycleText=text(getString(R.string.cycle_unavailable),14,muted);health.addView(cycleText);
        healthText=text(getString(R.string.analysis_loading),14,fg);health.addView(healthText);
        designMah=getSharedPreferences("ui",MODE_PRIVATE).getInt("design_mah",0);
        Button design=button(getString(R.string.design_capacity));health.addView(design);
        design.setOnClickListener(v->editDesignCapacity());
        Button refreshHealth=button(getString(R.string.refresh_health));health.addView(refreshHealth);
        refreshHealth.setOnClickListener(v->refreshHealth());
        LinearLayout alertPanel=panel(getString(R.string.alerts_title));
        Button alertsButton=button(getString(R.string.alerts_title));alertPanel.addView(alertsButton);
        alertsButton.setOnClickListener(v->editAlerts());
        LinearLayout hist=panel("Session history");Button refresh=button("Refresh history");hist.addView(refresh);
        history=new LinearLayout(this);history.setOrientation(LinearLayout.VERTICAL);hist.addView(history);
        refresh.setOnClickListener(v->refreshHistory());
    }
    private void chooseTheme(String currentTheme){
        String[] keys={"system","light","dark"};
        int choice="light".equals(currentTheme)?1:"dark".equals(currentTheme)?2:0;
        new AlertDialog.Builder(this).setTitle("Minimalist theme").setSingleChoiceItems(new String[]{"System","Light","Dark"},choice,(d,i)->{getSharedPreferences("ui",MODE_PRIVATE).edit().putString("theme",keys[i]).apply();d.dismiss();recreate();}).setNegativeButton("Cancel",null).show();
    }
    private void toggleRecording(){
        if(starting)return;
        if(engine.isRecording()){stopService(new Intent(this,BatteryMonitorService.class));return;}
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},100);return;
        }
        startMonitoring();
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(request,permissions,grants);
        if(request==100&&!isFinishing()){
            if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED){if(active)startMonitoring();else startAfterPermission=true;}
            else new AlertDialog.Builder(this).setMessage("Notification access is required by ION to keep monitoring visible. Enable notifications and try again.").setPositiveButton("OK",null).show();
        }
    }
    private void startMonitoring(){
        try{starting=true;recordButton.setEnabled(false);startForegroundService(new Intent(this,BatteryMonitorService.class));recordButton.postDelayed(()->{starting=false;recordButton.setEnabled(true);},2000);}
        catch(RuntimeException e){starting=false;recordButton.setEnabled(true);new AlertDialog.Builder(this).setMessage("Unable to start monitoring.").setPositiveButton("OK",null).show();}
    }
    @Override protected void onResume(){super.onResume();active=true;engine.attach(observer);refreshHistory();refreshHealth();refreshUsageAccess();if(startAfterPermission){startAfterPermission=false;startMonitoring();}if(tileStart){tileStart=false;if(!engine.isRecording())toggleRecording();}}
    @Override protected void onPause(){active=false;usageGeneration++;healthGeneration++;usageText.setText(R.string.usage_idle);engine.detach(observer);super.onPause();}
    private void consumeTileIntent(Intent intent) {
        if(intent!=null&&START_FROM_TILE.equals(intent.getAction())){
            tileStart=true;intent.setAction(null);
        }
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);consumeTileIntent(intent);
        if(active&&tileStart){tileStart=false;if(!engine.isRecording())toggleRecording();}
    }
    private void editAlerts(){
        android.content.SharedPreferences prefs=getSharedPreferences("alerts",MODE_PRIVATE);
        LinearLayout fields=new LinearLayout(this);fields.setOrientation(LinearLayout.VERTICAL);fields.setPadding(dp(20),0,dp(20),0);
        String[] keys={"high","low","hot"};int[] hints={R.string.alert_high_hint,R.string.alert_low_hint,R.string.alert_hot_hint};
        int[] mins={50,5,35},maxs={100,40,60};EditText[] inputs=new EditText[3];
        for(int i=0;i<3;i++){
            EditText e=new EditText(this);e.setInputType(InputType.TYPE_CLASS_NUMBER);e.setHint(hints[i]);
            e.setText(String.format(Locale.getDefault(),"%d",prefs.getInt(keys[i],0)));fields.addView(e);inputs[i]=e;
        }
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.alerts_title).setMessage(R.string.alerts_explain)
                .setView(fields).setPositiveButton(android.R.string.ok,null).setNegativeButton(android.R.string.cancel,null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            int[] values=new int[3];
            for(int i=0;i<3;i++){
                try{values[i]=Integer.parseInt(inputs[i].getText().toString());if(values[i]!=0&&(values[i]<mins[i]||values[i]>maxs[i]))throw new NumberFormatException();}
                catch(NumberFormatException e){inputs[i].setError(getString(R.string.alert_invalid));return;}
            }
            android.content.SharedPreferences.Editor edit=prefs.edit();for(int i=0;i<3;i++)edit.putInt(keys[i],values[i]);edit.apply();dialog.dismiss();
        }));dialog.show();
    }
    private void refreshUsageAccess() {
        usageButton.setText(UsageHistory.allowed(this)?R.string.usage_refresh:R.string.usage_grant);
    }
    private void openUsageSettings() {
        try { startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); }
        catch (RuntimeException e) { usageText.setText(R.string.usage_unavailable); }
    }
    private void readUsage() {
        if (!UsageHistory.allowed(this)) { openUsageSettings(); return; }
        int generation=++usageGeneration;
        usageText.setText(R.string.analysis_loading);
        engine.usageHistory(result->{
            if(active&&generation==usageGeneration){
                if(UsageHistory.allowed(this))usageText.setText(result);
                else usageText.setText(R.string.usage_idle);
                refreshUsageAccess();
            }
        });
    }
    private void editDesignCapacity() {
        EditText input=new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint(R.string.design_capacity_hint);
        if(designMah>0)input.setText(String.format(Locale.getDefault(),"%d",designMah));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.design_capacity)
                .setMessage(R.string.design_capacity_message).setView(input)
                .setPositiveButton(android.R.string.ok,null)
                .setNegativeButton(android.R.string.cancel,null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String raw=input.getText().toString().trim();
            int value=0;
            try {
                if(!raw.isEmpty())value=Integer.parseInt(raw);
                if(!raw.isEmpty()&&(value<500||value>30000))throw new NumberFormatException();
            } catch(NumberFormatException e){input.setError(getString(R.string.design_capacity_invalid));return;}
            designMah=value;getSharedPreferences("ui",MODE_PRIVATE).edit().putInt("design_mah",value).apply();
            dialog.dismiss();refreshHealth();
        }));
        dialog.show();
    }
    private void refreshHealth(){
        int generation=++healthGeneration;
        engine.health(designMah,result->{if(active&&generation==healthGeneration)healthText.setText(result);});
    }
    private void refreshHistory(){
        engine.history(rows->{if(!active)return;history.removeAllViews();if(rows.isEmpty())history.addView(text("No recorded sessions",14,muted));else for(String row:rows){TextView t=text(row,13,fg);t.setPadding(0,dp(10),0,dp(10));history.addView(t);}});
    }
    private void updateUnitLabel() {
        int unit = selected == CurrentCalibration.Unit.AUTO ? R.string.unit_auto
                : selected == CurrentCalibration.Unit.MICROAMP ? R.string.unit_microamp : R.string.unit_milliamp;
        unitButton.setText(getString(R.string.unit_label, getString(unit)));
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
    private Button button(String label){Button b=new Button(this);b.setText(label);b.setAllCaps(false);return b;}
    private LinearLayout panel(String label){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(12),dp(10),dp(12),dp(10));
        GradientDrawable d=new GradientDrawable();d.setColor(card);d.setCornerRadius(dp(5));d.setStroke(dp(1),border);l.setBackground(d);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);content.addView(l,lp);l.addView(text(label,14,muted));return l;
    }
    private TextView metric(String name,int index){LinearLayout l=panel(name);TextView t=text("—",24,fg);l.addView(t);addGraph(l,index);return t;}
    private void addGraph(LinearLayout l,int index){LiveGraph g=new LiveGraph(this,muted,accent);g.metric(index);graphs[index]=g;l.addView(g,new LinearLayout.LayoutParams(-1,dp(64)));}
    private static String fmt(double v,String f){return Double.isFinite(v)?String.format(Locale.US,f,v):"Unavailable";}
    private void render(BatterySnapshot s){
        percent.setText(fmt(s.percent,"%.0f%%"));state.setText(s.status);
        cycleText.setText(s.cycleCount>=0?getString(R.string.cycle_count,s.cycleCount):getString(R.string.cycle_unavailable));
        recordButton.setText(engine.isRecording()?"Stop monitoring":"Start monitoring");if(engine.isRecording()&&starting){starting=false;recordButton.setEnabled(true);}
        current.setText(fmt(s.milliamps,"%+.1f mA"));watts.setText(fmt(s.watts,"%+.2f W"));voltage.setText(fmt(s.volts,"%.3f V"));temp.setText(fmt(s.celsius,"%.1f °C"));
        for(LiveGraph g:graphs)g.add(s);
        String unavailable = getString(R.string.sensor_unavailable);
        String raw = CurrentCalibration.valid(s.rawCurrent)
                ? String.format(Locale.getDefault(), "%d", s.rawCurrent) : unavailable;
        String counter = s.chargeUah == CurrentCalibration.MISSING ? unavailable
                : getString(R.string.charge_counter_value, s.chargeUah);
        diagnostics.setText(getString(R.string.battery_diagnostics, raw, counter, s.calibration));
    }
}
