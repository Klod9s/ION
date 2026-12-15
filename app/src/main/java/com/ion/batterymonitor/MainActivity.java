package com.ion.batterymonitor;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.widget.EditText;
import com.ion.batterymonitor.monitoring.UsageHistory;
import android.view.View;
import android.view.Gravity;
import android.widget.ImageView;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.ion.batterymonitor.monitoring.BatteryMonitorService;
import com.ion.batterymonitor.monitoring.MonitoringEngine;
import com.ion.batterymonitor.monitoring.SessionSummary;
import com.ion.batterymonitor.monitoring.SessionEntry;
import com.ion.batterymonitor.monitoring.HealthReport;
import java.util.ArrayList;
import java.util.List;
import com.ion.batterymonitor.telemetry.BatterySnapshot;
import com.ion.batterymonitor.telemetry.CurrentCalibration;
import java.util.Locale;
import java.util.function.Consumer;

public final class MainActivity extends Activity {
    public static final String START_FROM_TILE="com.ion.batterymonitor.START_FROM_TILE";
    private boolean tileStart, archiveBusy;
    private static final int EXPORT_CSV=201, BACKUP_JSON=202, RESTORE_JSON=203;
    private int fg,muted,accent;
    private MinimalStyle.Palette palette;
    private boolean observing;
    private boolean active, startAfterPermission;
    private MonitoringEngine engine;
    private LinearLayout content,history;
    private TextView sessionCount;
    private int historyGeneration;
    private long shownEta = -1;
    private MonitoringEngine.ScreenTimes shownTimes;
    private TextView onTime, offTime, sleepTime;
    private LinearLayout screenRow;
    private TextView projection,percent,state,current,watts,voltage,temp,diagnostics;
    private Button unitButton;
    private MonitoringSwitch monitoring;
    private TextView usageText,healthText,cycleText,retentionValue,capacityEstimate,designValue,confidenceValue,rangeValue;
    private LinearLayout capacityHistory,pinBanner;
    private String pinnedUid;
    private List<SessionEntry> displayedSessions=java.util.Collections.emptyList();
    private Button usageButton,access;
    private int healthGeneration, designMah;
    private LiveGraph currentGraph;
    private final ScrollView[] pages=new ScrollView[4];
    private final TextView[] tabs=new TextView[4];
    private final View[] indicators=new View[4];
    private int selectedTab;
    private TextView counterValue, calibrationValue;
    private BatterySnapshot lastSnapshot, renderedSnapshot;
    private int renderedTab=-1;
    private CurrentCalibration.Unit selected=CurrentCalibration.Unit.AUTO;
    private final Consumer<BatterySnapshot> observer=s->{if(observing)render(s);};
    @Override public void onCreate(Bundle saved) {
        MinimalStyle.apply(this);
        super.onCreate(saved);
        palette=MinimalStyle.palette(this);fg=palette.fg;muted=palette.muted;accent=palette.accent;
        engine=MonitoringEngine.get(this);
        try{selected=CurrentCalibration.Unit.valueOf(getSharedPreferences("calibration",MODE_PRIVATE).getString("manual","AUTO"));}catch(IllegalArgumentException ignored){}
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(MinimalStyle.page(this));
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            if(Build.VERSION.SDK_INT>=30){
                android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                root.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            }
            return insets;
        });
        LinearLayout header=new LinearLayout(this);
        header.setGravity(Gravity.CENTER);
        header.setPadding(0,dp(8),0,dp(8));
        ImageView wordmark=new ImageView(this);
        wordmark.setImageResource(R.drawable.ic_ion_wordmark);
        wordmark.setColorFilter(fg);
        wordmark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        wordmark.setContentDescription(getString(R.string.ion_name));
        header.addView(wordmark,new LinearLayout.LayoutParams(dp(64),dp(32)));
        root.addView(header,new LinearLayout.LayoutParams(-1,-2));
        divider(root);
        android.widget.FrameLayout frame=new android.widget.FrameLayout(this);
        root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));
        for(int i=0;i<pages.length;i++){
            ScrollView page=new ScrollView(this);page.setFillViewport(true);page.setClipToPadding(false);
            LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(dp(18),dp(8),dp(18),dp(28));page.addView(body);
            pages[i]=page;page.setVisibility(View.GONE);
            frame.addView(page,new android.widget.FrameLayout.LayoutParams(-1,-1));
        }
        divider(root);
        LinearLayout nav=new LinearLayout(this);
        nav.setId(R.id.ion_tabs);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.setBackgroundColor(palette.bg);
        String[] names={"Monitor","Sessions","Health","Settings"};
        for(int i=0;i<tabs.length;i++){
            final int index=i;
            LinearLayout item=new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(dp(2),dp(4),dp(2),dp(4));
            TextView label=text(names[i],12,muted);
            label.setTypeface(null,Typeface.BOLD);
            label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            item.addView(label,new LinearLayout.LayoutParams(-1,-2));
            tabs[i]=label;
            indicators[i]=new View(this);
            LinearLayout.LayoutParams line=new LinearLayout.LayoutParams(dp(28),dp(2));
            line.topMargin=dp(4);
            item.addView(indicators[i],line);
            item.setContentDescription(names[i]);
            item.setFocusable(true);
            item.setOnClickListener(v->showTab(index,true));
            nav.addView(item,new LinearLayout.LayoutParams(0,-1,1));
        }
        root.addView(nav,new LinearLayout.LayoutParams(-1,dp(52)));
        setContentView(root);MinimalStyle.systemBars(this);if(Build.VERSION.SDK_INT>=30)root.requestApplyInsets();
        content=body(0);
        LinearLayout monitorHeader=tabHeader("MONITOR");
        monitoring=new MonitoringSwitch(this);
        monitoring.setId(R.id.ion_monitoring);
        monitoring.onRequest(this::requestMonitoring);
        monitoring.display(engine.isRecording());
        monitorHeader.addView(monitoring);
        LinearLayout hero=new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(0,dp(8),0,dp(4));
        content.addView(hero);
        LinearLayout summary=new LinearLayout(this);
        summary.setGravity(android.view.Gravity.CENTER_VERTICAL);
        summary.setBaselineAligned(false);
        android.content.res.Configuration config=getResources().getConfiguration();
        boolean narrow=config.screenWidthDp/config.fontScale<325;
        percent=text("—",narrow?32:36,accent);
        percent.setTypeface(null,Typeface.BOLD);
        percent.setFontFeatureSettings("tnum");
        summary.addView(percent,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout flow=new LinearLayout(this);
        flow.setOrientation(LinearLayout.VERTICAL);
        flow.setGravity(android.view.Gravity.END);
        state=text("Reading…",14,muted);
        watts=text("—",narrow?18:22,fg);
        watts.setTypeface(null,Typeface.BOLD);
        flow.addView(state);
        flow.addView(watts);
        summary.addView(flow,new LinearLayout.LayoutParams(0,-2,1));
        hero.addView(summary);
        projection=text("",14,muted);
        projection.setVisibility(View.GONE);
        hero.addView(projection);
        LinearLayout usage=panel("Battery usage");
        usage.setFocusable(true);
        usage.setBackground(MinimalStyle.ripple(this,MinimalStyle.card(this),6));
        usage.setOnClickListener(v->startActivity(new Intent(this,BatteryUsageActivity.class)));
        TextView usageTitle=(TextView)usage.getChildAt(0);
        android.graphics.drawable.Drawable chevron=getDrawable(R.drawable.ic_usage_open);
        if(chevron!=null){
            chevron=chevron.mutate();
            chevron.setTint(muted);
            chevron.setBounds(0,0,dp(18),dp(18));
            usageTitle.setCompoundDrawablesRelative(null,null,chevron,null);
        }
        screenRow=new LinearLayout(this);
        screenRow.setBaselineAligned(false);
        onTime=timeCell("Screen on");
        offTime=timeCell("Screen off");
        sleepTime=timeCell("Deep sleep");
        usage.addView(screenRow);
        screenRow.setVisibility(View.GONE);
        TextView live=text("Live",13,accent);
        live.setTypeface(null,Typeface.BOLD);
        live.setPadding(0,dp(16),0,dp(4));
        content.addView(live);
        current=reading("Current · 60 s",false);
        currentGraph=new LiveGraph(this,muted,accent);
        currentGraph.metric(0);
        content.addView(currentGraph,new LinearLayout.LayoutParams(-1,dp(64)));
        divider(content);
        voltage=reading("Voltage",true);
        temp=reading("Temperature",true);
        counterValue=reading("Charge counter",true);
        calibrationValue=reading("Calibration",true);
        LinearLayout calibrationCard=(LinearLayout)calibrationValue.getParent();
        calibrationCard.setId(R.id.ion_calibration);
        calibrationCard.setMinimumHeight(dp(48));
        calibrationCard.setBackground(MinimalStyle.ripple(this,null,6));
        calibrationCard.setFocusable(true);
        content=body(3);
        tabHeader("SETTINGS");
        LinearLayout appearance=panel("Appearance");
        Button themeButton=button("");MinimalStyle.settingsAction(themeButton,R.drawable.nav_settings,false);
        String[] themeNames={getString(R.string.theme_system),getString(R.string.theme_light),getString(R.string.theme_dark)};
        themeButton.setText(getString(R.string.theme_current,themeNames[MinimalStyle.choice(this)]));
        appearance.addView(themeButton);
        themeButton.setOnClickListener(v->new MinimalStyle.Builder(this).setTitle(R.string.theme_title)
                .setSingleChoiceItems(themeNames,MinimalStyle.choice(this),(d,i)->{
                    d.dismiss();
                    if(i==MinimalStyle.choice(this))return;
                    getSharedPreferences(MinimalStyle.PREF,MODE_PRIVATE).edit().putInt(MinimalStyle.KEY,i).apply();
                    recreate();
                }).setNegativeButton(android.R.string.cancel,null).show());
        LinearLayout diag=settingsGroup("Calibration",R.drawable.ic_action_tune,
                "ION infers current units and polarity from battery readings. Override only if the device reports an incorrect unit.",calibrationCard);
        diagnostics=text("Waiting for readings…",13,muted);
        diag.addView(diagnostics);
        unitButton=button("");styleSettingRow(unitButton,R.drawable.ic_action_tune,false);diag.addView(unitButton);updateUnitLabel();
        unitButton.setOnClickListener(v->{
            CurrentCalibration.Unit[] units=CurrentCalibration.Unit.values();
            new MinimalStyle.Builder(this).setTitle("Current unit").setSingleChoiceItems(new String[]{"Automatic","Microamps (µA)","Milliamps (mA)"},selected.ordinal(),(d,i)->{selected=units[i];engine.setUnit(selected);updateUnitLabel();d.dismiss();}).setNegativeButton("Cancel",null).show();
        });
        Button reset=button("Reset calibration");styleSettingRow(reset,R.drawable.ic_action_refresh,true);diag.addView(reset);reset.setOnClickListener(v->new MinimalStyle.Builder(this).destructive().setTitle("Reset calibration?").setMessage("Clear inferred units, sign and manual override.").setPositiveButton("Reset",(d,w)->{selected=CurrentCalibration.Unit.AUTO;engine.resetCalibration();updateUnitLabel();}).setNegativeButton("Cancel",null).show());
        LinearLayout apps=settingsGroup(getString(R.string.app_activity),R.drawable.nav_monitor,"Usage Access lets ION match app events with recent device drain on request. No package history is saved.");
        usageText=text(getString(R.string.usage_idle),13,muted);apps.addView(usageText);
        usageButton=button(getString(R.string.usage_settings));styleSettingRow(usageButton,R.drawable.nav_monitor,false);apps.addView(usageButton);
        usageButton.setOnClickListener(v->readUsage());
        access=button(getString(R.string.usage_settings));styleSettingRow(access,R.drawable.nav_settings,false);apps.addView(access);
        access.setOnClickListener(v->openUsageSettings());
        content=body(2);
        LinearLayout healthHeading=tabHeader("HEALTH");
        healthHeading.addView(MinimalStyle.icon(this,R.drawable.ic_setting_info,"Battery health information",
                v->new MinimalStyle.Builder(this).setTitle("Battery health")
                        .setMessage("A charge must gain at least 20 percentage points over at least 10 minutes with consistent readings.\n\nHealth compares the median of up to 20 qualifying charges with your design capacity.")
                        .setPositiveButton(android.R.string.ok,null).show()));
        healthHeading.addView(MinimalStyle.icon(this,R.drawable.ic_action_refresh,getString(R.string.refresh_health),v->refreshHealth()));
        LinearLayout health=panel("Battery health");
        retentionValue=text("—",52,accent);retentionValue.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));health.addView(retentionValue);
        healthText=text(getString(R.string.analysis_loading),13,muted);health.addView(healthText);
        rangeValue=text("",13,muted);
        rangeValue.setVisibility(View.GONE);
        health.addView(rangeValue);
        designMah=getSharedPreferences("ui",MODE_PRIVATE).getInt("design_mah",0);
        LinearLayout capacityRow=metricRow();
        capacityEstimate=metricTile(capacityRow,R.drawable.ic_action_capacity,"Estimated capacity",false);
        designValue=metricTile(capacityRow,R.drawable.ic_metric_battery,"Design capacity",true);
        View designCard=(View)designValue.getParent();
        designCard.setOnClickListener(v->editDesignCapacity());
        designCard.setFocusable(true);
        designCard.setBackground(MinimalStyle.ripple(this,MinimalStyle.card(this),6));
        designCard.setTooltipText("Edit design capacity");
        LinearLayout confidenceRow=metricRow();
        cycleText=metricTile(confidenceRow,R.drawable.ic_action_refresh,"Charge cycles",false);
        confidenceValue=metricTile(confidenceRow,R.drawable.nav_health,"Charges used",true);
        capacityHistory=panel("Recent charges");
        content=body(3);
        LinearLayout alertPanel=settingsGroup(getString(R.string.alerts_title),R.drawable.ic_action_bell,"Alerts operate while monitoring is enabled. They do not control charging or wake the device.");
        Button alertsButton=button(getString(R.string.alerts_title));styleSettingRow(alertsButton,R.drawable.ic_action_bell,false);alertPanel.addView(alertsButton);
        alertsButton.setOnClickListener(v->editAlerts());
        if(BuildConfig.ADVANCED){
            LinearLayout insights=panel("Advanced");
            Button open=button("Battery insights");
            styleSettingRow(open,R.drawable.nav_health,false);
            insights.addView(open);
            open.setOnClickListener(v->startActivity(new Intent().setClassName(this,
                    getPackageName()+".InsightsActivity")));
        }
        LinearLayout about=settingsGroup("About ION",R.drawable.nav_settings,"Standard mode uses public Android APIs. No root, Shizuku or wireless ADB is required.");
        about.addView(text(BuildConfig.ADVANCED?"ION · Optional diagnostics":"ION · Standard mode",14,fg));
        content=body(1);
        LinearLayout toolbar=tabHeader("SESSIONS");
        sessionCount=text("—",10,muted);sessionCount.setTypeface(null,Typeface.BOLD);
        sessionCount.setPadding(dp(10),dp(7),dp(10),dp(7));
        sessionCount.setBackground(MinimalStyle.solid(this,palette.surface,palette.line,6));
        toolbar.addView(sessionCount);
        toolbar.addView(sessionIcon(R.drawable.ic_action_refresh,"Refresh sessions",v->refreshHistory()),new LinearLayout.LayoutParams(dp(44),dp(44)));
        toolbar.addView(sessionIcon(R.drawable.ic_session_more,"Session management",this::showSessionMenu),new LinearLayout.LayoutParams(dp(44),dp(44)));
        pinBanner=new LinearLayout(this);pinBanner.setGravity(android.view.Gravity.CENTER_VERTICAL);pinBanner.setPadding(dp(12),dp(4),dp(6),dp(4));
        pinBanner.setBackground(MinimalStyle.solid(this,palette.selection,palette.line,6));pinBanner.setVisibility(View.GONE);
        pinBanner.addView(text("Pinned as A · tap another saved session",12,accent),new LinearLayout.LayoutParams(0,-2,1));
        Button cancelPin=button("Cancel");pinBanner.addView(cancelPin,new LinearLayout.LayoutParams(-2,-2));cancelPin.setOnClickListener(v->clearPin());
        content.addView(pinBanner,new LinearLayout.LayoutParams(-1,-2));
        history=new LinearLayout(this);history.setOrientation(LinearLayout.VERTICAL);
        content.addView(history,new LinearLayout.LayoutParams(-1,-2));
        if(saved!=null)pinnedUid=saved.getString("pin_uid");
        showTab(saved==null?0:Math.max(0,Math.min(3,saved.getInt("tab",0))),false);
        consumeTileIntent(getIntent());
    }
    private android.widget.ImageButton sessionIcon(int res,String description,View.OnClickListener listener){
        android.widget.ImageButton button=new android.widget.ImageButton(this);
        button.setImageResource(res);button.setColorFilter(muted);
        button.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        button.setPadding(dp(11),dp(11),dp(11),dp(11));
        button.setBackground(MinimalStyle.ripple(this,null,6));
        button.setContentDescription(description);button.setTooltipText(description);button.setOnClickListener(listener);
        return button;
    }
    private void showSessionMenu(View anchor){
        String[] labels={getString(R.string.session_compare),getString(R.string.archive_export),
                getString(R.string.archive_backup),getString(R.string.archive_restore),"Discharge summary",getString(R.string.session_delete)};
        sessionPopup(anchor,labels,5,index->{
            if(index==0)chooseComparison();
            else if(index==1)pickArchive(EXPORT_CSV);
            else if(index==2)pickArchive(BACKUP_JSON);
            else if(index==3)new MinimalStyle.Builder(this).setMessage(R.string.archive_restore_confirm)
                    .setPositiveButton(android.R.string.ok,(e,w)->pickArchive(RESTORE_JSON))
                    .setNegativeButton(android.R.string.cancel,null).show();
            else if(index==4)startActivity(new Intent(this,BatteryUsageActivity.class));
            else chooseDelete();
        });
    }
    private void sessionPopup(View anchor,String[] labels,int destructiveIndex,java.util.function.IntConsumer action){
        LinearLayout menu=new LinearLayout(this);menu.setOrientation(LinearLayout.VERTICAL);
        menu.setPadding(dp(6),dp(6),dp(6),dp(6));
        menu.setBackground(MinimalStyle.solid(this,palette.surface,palette.line,6));
        android.widget.PopupWindow popup=new android.widget.PopupWindow(menu,dp(220),-2,true);
        popup.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        popup.setElevation(dp(8));popup.setOutsideTouchable(true);
        for(int i=0;i<labels.length;i++){
            final int index=i;TextView row=text(labels[i],14,i==destructiveIndex?palette.danger:fg);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);row.setMinHeight(dp(44));row.setPadding(dp(12),0,dp(12),0);
            row.setBackground(MinimalStyle.ripple(this,null,6));
            row.setFocusable(true);row.setOnClickListener(v->{popup.dismiss();action.accept(index);});
            menu.addView(row,new LinearLayout.LayoutParams(-1,-2));
        }
        popup.showAsDropDown(anchor,0,0,android.view.Gravity.END);
    }
    private void sessionDetails(SessionEntry entry){
        if(pinnedUid!=null){
            if(pinnedUid.equals(entry.summary.uid)){clearPin();return;}
            if("Recording".equals(entry.summary.state)){showMessage("Choose a finished session.");return;}
            String first=pinnedUid;clearPin();openAnalysis(first,entry.summary.uid);return;
        }
        openAnalysis(entry.summary.uid,null);
    }
    private void openAnalysis(String first,String second){
        Intent intent=new Intent(this,SessionAnalysisActivity.class).putExtra(SessionAnalysisActivity.FIRST,first);
        if(second!=null)intent.putExtra(SessionAnalysisActivity.SECOND,second);
        startActivity(intent);
    }
    private void clearPin(){pinnedUid=null;renderHistoryCards();}
    private void pin(String id){pinnedUid=id;renderHistoryCards();}
    private void cardMenu(View anchor,SessionEntry entry){
        if("Recording".equals(entry.summary.state)){
            sessionPopup(anchor,new String[]{"View details"},-1,i->openAnalysis(entry.summary.uid,null));
            return;
        }
        sessionPopup(anchor,new String[]{"View details","Compare with…","Delete"},2,i->{
            if(i==0)openAnalysis(entry.summary.uid,null);
            else if(i==1)compareFrom(entry.summary);
            else confirmDelete(entry.summary.uid);
        });
    }
    private void compareFrom(SessionSummary first){
        int count=0;for(SessionEntry entry:displayedSessions)if(!"Recording".equals(entry.summary.state))count++;
        if(count<2){showMessage(getString(R.string.session_not_enough));return;}
        pin(first.uid);
    }
    private void confirmDelete(String id){
        new MinimalStyle.Builder(this).destructive().setMessage(R.string.session_delete_confirm)
                .setPositiveButton(android.R.string.ok,(e,w)->engine.deleteSession(id,ok->{
                    if(active){showMessage(getString(ok?R.string.session_deleted:R.string.session_delete_failed));refreshHistory();if(selectedTab==2)refreshHealth();}
                })).setNegativeButton(android.R.string.cancel,null).show();
    }
    private void divider(LinearLayout parent){
        View line=new View(this);
        line.setBackgroundColor(palette.line);
        parent.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
    }
    private LinearLayout tabHeader(String title){
        LinearLayout header=new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setMinimumHeight(dp(44));
        TextView titleView=text(title,20,fg);
        titleView.setTypeface(null,Typeface.BOLD);
        titleView.setTranslationY(-dp(1));
        header.addView(titleView,new LinearLayout.LayoutParams(0,-2,1));
        content.addView(header);
        return header;
    }
    private TextView reading(String label,boolean underline){
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0,dp(8),0,dp(8));
        TextView title=text(label,12,muted);
        title.setTypeface(null,Typeface.BOLD);
        row.addView(title,new LinearLayout.LayoutParams(0,-2,2));
        TextView value=text("—",18,fg);
        value.setGravity(Gravity.END);
        value.setTypeface(null,Typeface.BOLD);
        value.setFontFeatureSettings("tnum");
        row.addView(value,new LinearLayout.LayoutParams(0,-2,3));
        content.addView(row);
        if(underline)divider(content);
        return value;
    }
    private LinearLayout body(int i){return (LinearLayout)pages[i].getChildAt(0);}
    private void showTab(int index,boolean refresh){
        selectedTab=index;
        for(int i=0;i<tabs.length;i++){
            boolean chosen=i==index;
            pages[i].setVisibility(chosen?View.VISIBLE:View.GONE);
            tabs[i].setTextColor(chosen?accent:muted);
            indicators[i].setBackgroundColor(chosen?accent:android.graphics.Color.TRANSPARENT);
            ((View)tabs[i].getParent()).setSelected(chosen);
        }
        updateLiveReadings();
        if(lastSnapshot!=null)renderValues(lastSnapshot,false);
        if(refresh&&active){
            if(index==1)refreshHistory();
            else if(index==2)refreshHealth();
            else if(index==3)refreshUsageAccess();
        }
    }
    @Override protected void onSaveInstanceState(Bundle state){state.putInt("tab",selectedTab);state.putString("pin_uid",pinnedUid);super.onSaveInstanceState(state);}
    private TextView timeCell(String label){
        LinearLayout cell=new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setPadding(0,dp(8),dp(4),0);
        TextView value=text("—",18,fg);
        value.setTypeface(null,Typeface.BOLD);
        cell.addView(value);
        cell.addView(text(label,12,muted));
        screenRow.addView(cell,new LinearLayout.LayoutParams(0,-2,1));
        return value;
    }
    private LinearLayout metricRow(){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBaselineAligned(false);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);
        content.addView(row,lp);return row;
    }
    /** Compact capacity and health tile. */
    private TextView metricTile(LinearLayout row,int iconRes,String label,boolean last){
        LinearLayout tile=new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(14),dp(11),dp(14),dp(12));
        tile.setBackground(MinimalStyle.card(this));
        tile.setMinimumHeight(dp(86));
        LinearLayout header=new LinearLayout(this);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);header.setMinimumHeight(dp(20));
        android.widget.ImageView icon=new android.widget.ImageView(this);
        icon.setImageResource(iconRes);icon.setColorFilter(muted);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(dp(14),dp(14));ip.setMarginEnd(dp(6));
        header.addView(icon,ip);
        TextView labelView=text(label,12,muted);
        header.addView(labelView,new LinearLayout.LayoutParams(0,-2,1));
        tile.addView(header);
        TextView value=text("—",21,fg);value.setTypeface(null,Typeface.BOLD);
        value.setPadding(0,dp(4),0,0);
        // Wrap on narrow screens / large accessibility fonts rather than truncate a reading.
        tile.addView(value,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);
        if(!last)lp.setMarginEnd(dp(8));
        row.addView(tile,lp);return value;
    }
    // A live subscriber is only needed where a one-second reading is visible.
    boolean observingLiveReadings(){return observing;}
    private void updateLiveReadings(){
        boolean live=active && (selectedTab==0 || (selectedTab==3
                && ((View)diagnostics.getParent()).getVisibility()==View.VISIBLE));
        if(live==observing)return;
        observing=live;
        if(live)engine.attach(observer);
        else engine.detach(observer);
    }
    private final Runnable recordingChanged=this::syncMonitoring;
    private void syncMonitoring(){
        monitoring.removeCallbacks(recordingChanged);
        monitoring.display(engine.isRecording());
        monitoring.setEnabled(true);
        if(!engine.isRecording()){
            shownTimes=null;
            screenRow.setVisibility(View.GONE);
            shownEta=-1;
            projection.setVisibility(View.GONE);
        }
    }
    private void requestMonitoring(boolean enabled){
        // Permission dialogs, service startup and notification actions can all change the state.
        monitoring.display(engine.isRecording());
        if(!monitoring.isEnabled() || enabled==engine.isRecording())return;
        if(enabled && Build.VERSION.SDK_INT>=33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},100);
            return;
        }
        changeMonitoring(enabled);
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(request,permissions,grants);
        if(request==100&&!isFinishing()){
            if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED){if(active)changeMonitoring(true);else startAfterPermission=true;}
            else new MinimalStyle.Builder(this).setMessage("Notification access is required by ION to keep monitoring visible. Enable notifications and try again.").setPositiveButton("OK",null).show();
        }
    }
    private void changeMonitoring(boolean enabled){
        if(enabled==engine.isRecording()){syncMonitoring();return;}
        if(enabled&&!BatteryMonitorService.canNotify(this)){
            showMessage("Enable ION notifications and the Battery monitoring channel first.");
            return;
        }
        monitoring.setEnabled(false);
        // One fallback for a rejected service request with no state callback.
        monitoring.postDelayed(recordingChanged,2000);
        Intent intent=new Intent(this,BatteryMonitorService.class);
        try{
            if(enabled)startForegroundService(intent);
            else if(!stopService(intent))syncMonitoring();
        }catch(RuntimeException e){
            syncMonitoring();
            showMessage("Unable to change monitoring.");
        }
    }
    @Override protected void onResume(){
        super.onResume();
        active=true;
        engine.observeRecording(recordingChanged);
        syncMonitoring();
        updateLiveReadings();
        if(selectedTab==1)refreshHistory();
        else if(selectedTab==2)refreshHealth();
        refreshUsageAccess();
        if(startAfterPermission){startAfterPermission=false;changeMonitoring(true);}
        if(tileStart){tileStart=false;showTab(0,false);if(!engine.isRecording())confirmTileStart();}
    }
    @Override protected void onPause(){
        active=false;
        healthGeneration++;
        historyGeneration++;
        usageText.setText(R.string.usage_idle);
        monitoring.removeCallbacks(recordingChanged);
        engine.removeRecordingObserver(recordingChanged);
        updateLiveReadings();
        super.onPause();
    }
    private void confirmTileStart(){
        new MinimalStyle.Builder(this).setTitle(R.string.tile_confirm_title).setMessage(R.string.tile_confirm_message)
                .setPositiveButton(R.string.tile_start,(d,w)->{requestMonitoring(true);})
                .setNegativeButton(android.R.string.cancel,null).show();
    }
    private void pickArchive(int code){
        if(archiveBusy)return;
        Intent intent=new Intent(code==RESTORE_JSON?Intent.ACTION_OPEN_DOCUMENT:Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(code==EXPORT_CSV?"text/csv":code==RESTORE_JSON?"*/*":"application/json");
        if(code!=RESTORE_JSON)intent.putExtra(Intent.EXTRA_TITLE,code==EXPORT_CSV?"ION-sessions.csv":"ION-backup.json");
        try{startActivityForResult(intent,code);}
        catch(RuntimeException e){showMessage(getString(R.string.archive_picker_failed));}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=EXPORT_CSV&&request!=BACKUP_JSON&&request!=RESTORE_JSON)return;
        if(result!=RESULT_OK||data==null||data.getData()==null||archiveBusy)return;
        archiveBusy=true;
        engine.archive(data.getData(),request==RESTORE_JSON,request==EXPORT_CSV,message->{
            archiveBusy=false;
            if(!isFinishing()&&!isDestroyed()){showMessage(message);if(active){refreshHistory();if(selectedTab==2)refreshHealth();}}
        });
    }
    private void showMessage(String message){
        android.widget.Toast.makeText(this,message,android.widget.Toast.LENGTH_LONG).show();
    }
    private List<SessionSummary> finished(List<SessionSummary> rows){
        List<SessionSummary> result=new ArrayList<>();
        for(SessionSummary row:rows)if(!"Recording".equals(row.state))result.add(row);
        return result;
    }
    private String[] labels(List<SessionSummary> rows){
        String[] result=new String[rows.size()];for(int i=0;i<result.length;i++)result[i]=rows.get(i).label();return result;
    }
    private void chooseComparison(){
        List<SessionSummary> rows=new ArrayList<>();
        for(SessionEntry entry:displayedSessions)if(!"Recording".equals(entry.summary.state))rows.add(entry.summary);
        if(rows.size()<2){showMessage(getString(R.string.session_not_enough));return;}
        new MinimalStyle.Builder(this).setTitle(R.string.session_choose_first).setItems(labels(rows),(d,i)->pin(rows.get(i).uid))
                .setNegativeButton(android.R.string.cancel,null).show();
    }
    private void chooseDelete(){
        engine.summaries(all->{
            if(!active)return;
            List<SessionSummary> rows=finished(all);
            if(rows.isEmpty()){showMessage(getString(R.string.session_delete_failed));return;}
            new MinimalStyle.Builder(this).setTitle(R.string.session_delete).setItems(labels(rows),(d,i)->{
                String id=rows.get(i).uid;
                new MinimalStyle.Builder(this).destructive().setMessage(R.string.session_delete_confirm).setPositiveButton(android.R.string.ok,(e,w)->{
                    engine.deleteSession(id,ok->{if(active){showMessage(getString(ok?R.string.session_deleted:R.string.session_delete_failed));refreshHistory();if(selectedTab==2)refreshHealth();}});
                }).setNegativeButton(android.R.string.cancel,null).show();
            }).setNegativeButton(android.R.string.cancel,null).show();
        });
    }
    private void consumeTileIntent(Intent intent) {
        if(intent!=null&&START_FROM_TILE.equals(intent.getAction())){
            tileStart=true;intent.setAction(null);
        }
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);consumeTileIntent(intent);
        if(active&&tileStart){tileStart=false;showTab(0,false);if(!engine.isRecording())confirmTileStart();}
    }
    private void editAlerts(){
        android.content.SharedPreferences prefs=getSharedPreferences("alerts",MODE_PRIVATE);
        LinearLayout fields=new LinearLayout(this);fields.setOrientation(LinearLayout.VERTICAL);fields.setPadding(dp(20),dp(8),dp(20),dp(8));
        String[] keys={"high","low","hot"};int[] hints={R.string.alert_high_hint,R.string.alert_low_hint,R.string.alert_hot_hint};
        int[] mins={50,5,35},maxs={100,40,60};EditText[] inputs=new EditText[3];
        for(int i=0;i<3;i++){
            EditText e=new EditText(this);MinimalStyle.input(e);e.setInputType(InputType.TYPE_CLASS_NUMBER);e.setHint(hints[i]);
            e.setText(String.format(Locale.getDefault(),"%d",prefs.getInt(keys[i],0)));fields.addView(e);inputs[i]=e;
        }
        AlertDialog dialog=new MinimalStyle.Builder(this).setTitle(R.string.alerts_title).setMessage(R.string.alerts_explain)
                .setView(fields).setPositiveButton(android.R.string.ok,null).setNegativeButton(android.R.string.cancel,null).create();
        dialog.setOnShowListener(d->{MinimalStyle.decorate(dialog,false);dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            int[] values=new int[3];
            for(int i=0;i<3;i++){
                try{values[i]=Integer.parseInt(inputs[i].getText().toString());if(values[i]!=0&&(values[i]<mins[i]||values[i]>maxs[i]))throw new NumberFormatException();}
                catch(NumberFormatException e){inputs[i].setError(getString(R.string.alert_invalid));return;}
            }
            android.content.SharedPreferences.Editor edit=prefs.edit();for(int i=0;i<3;i++)edit.putInt(keys[i],values[i]);edit.apply();dialog.dismiss();
        });});dialog.show();
    }
    private void refreshUsageAccess() {
        boolean granted=UsageHistory.allowed(this);
        usageButton.setText(granted?R.string.usage_refresh:R.string.usage_grant);
        access.setVisibility(granted?View.VISIBLE:View.GONE);
    }
    private void openUsageSettings() {
        try { startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); }
        catch (RuntimeException e) { usageText.setText(R.string.usage_unavailable); }
    }
    private void readUsage() {
        if (!UsageHistory.allowed(this)) { openUsageSettings(); return; }
        BatteryUsageActivity.openApps(this,null,false);
    }
    private void editDesignCapacity() {
        EditText input=new EditText(this);MinimalStyle.input(input);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint(R.string.design_capacity_hint);
        if(designMah>0)input.setText(String.format(Locale.getDefault(),"%d",designMah));
        LinearLayout field=new LinearLayout(this);field.setOrientation(LinearLayout.VERTICAL);field.setPadding(dp(20),dp(8),dp(20),dp(8));field.addView(input);
        AlertDialog dialog=new MinimalStyle.Builder(this).setTitle(R.string.design_capacity)
                .setMessage(R.string.design_capacity_message).setView(field)
                .setPositiveButton(android.R.string.ok,null)
                .setNegativeButton(android.R.string.cancel,null).create();
        dialog.setOnShowListener(d->{MinimalStyle.decorate(dialog,false);dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String raw=input.getText().toString().trim();
            int value=0;
            try {
                if(!raw.isEmpty())value=Integer.parseInt(raw);
                if(!raw.isEmpty()&&(value<500||value>30000))throw new NumberFormatException();
            } catch(NumberFormatException e){input.setError(getString(R.string.design_capacity_invalid));return;}
            designMah=value;getSharedPreferences("ui",MODE_PRIVATE).edit().putInt("design_mah",value).apply();
            dialog.dismiss();refreshHealth();
        });});
        dialog.show();
    }
    private void refreshHealth(){
        int generation=++healthGeneration;
        designValue.setText(designMah>0?fmt(designMah,"%.0f mAh"):"Set capacity");
        engine.health(designMah,(result,cycles)->{
            if(!active||generation!=healthGeneration)return;
            changedText(cycleText,cycles>=0?fmt(cycles,"%.0f"):"—");
            cycleText.setContentDescription(cycles>=0?getString(R.string.cycle_count,cycles):getString(R.string.cycle_unavailable));
            renderHealth(result);
        });
    }
    private void renderHealth(HealthReport report){
        retentionValue.setText(report==null?"—":fmt(report.retention,"%.1f%%"));
        capacityEstimate.setText(report==null?"—":fmt(report.median,"%.0f mAh"));
        confidenceValue.setText(report==null?"—":fmt(report.count,"%.0f"));
        boolean showRange=report!=null&&report.count>1;
        rangeValue.setVisibility(showRange?View.VISIBLE:View.GONE);
        if(showRange)rangeValue.setText(String.format(Locale.getDefault(),"Range  %.0f–%.0f mAh",report.min,report.max));
        healthText.setText(report==null?getString(R.string.health_unavailable):report.count==0?
                getString(R.string.health_need_charge):report.designMah<=0?getString(R.string.health_need_design,report.confidence):report.confidence);
        while(capacityHistory.getChildCount()>1)capacityHistory.removeViewAt(capacityHistory.getChildCount()-1);
        boolean hasEstimates=report!=null&&report.count>0;
        capacityHistory.setVisibility(hasEstimates?View.VISIBLE:View.GONE);
        if(!hasEstimates)return;
        for(int i=0;i<report.count;i++){
            LinearLayout row=new LinearLayout(this);row.setPadding(0,dp(8),0,dp(8));
            row.addView(text(i==0?"Latest":String.format(Locale.getDefault(),"Previous %d",i),13,muted),new LinearLayout.LayoutParams(0,-2,1));
            row.addView(text(fmt(report.estimate(i),"%.0f mAh"),14,fg));capacityHistory.addView(row);
        }
    }
    private LinearLayout settingsGroup(String title,int icon,String info){
        return settingsGroup(title,icon,info,null);
    }
    private LinearLayout settingsGroup(String title,int icon,String info,View shortcut){
        LinearLayout outer=new LinearLayout(this);outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackground(MinimalStyle.card(this));outer.setPadding(dp(14),dp(8),dp(14),dp(8));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);content.addView(outer,lp);
        LinearLayout head=new LinearLayout(this);head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        android.widget.ImageView image=new android.widget.ImageView(this);image.setImageResource(icon);image.setColorFilter(accent);
        head.addView(image,new LinearLayout.LayoutParams(dp(18),dp(18)));
        TextView label=text(title,14,accent);label.setTypeface(null,Typeface.BOLD);label.setPadding(dp(8),0,0,0);
        head.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        android.widget.ImageButton help=sessionIcon(R.drawable.ic_setting_info,title+" information",v->new MinimalStyle.Builder(this).setTitle(title).setMessage(info).setPositiveButton(android.R.string.ok,null).show());head.addView(help,new LinearLayout.LayoutParams(dp(44),dp(44)));
        android.widget.ImageButton toggle=sessionIcon(R.drawable.ic_setting_chevron,"Expand or collapse "+title,v->{});head.addView(toggle,new LinearLayout.LayoutParams(dp(44),dp(44)));
        outer.addView(head);
        LinearLayout group=new LinearLayout(this);group.setOrientation(LinearLayout.VERTICAL);outer.addView(group);group.setVisibility(View.GONE);
        toggle.setOnClickListener(v->{
            boolean open=group.getVisibility()!=View.VISIBLE;
            group.setVisibility(open?View.VISIBLE:View.GONE);
            toggle.setRotation(open?180f:0f);
            toggle.setSelected(open);
            if(diagnostics.getParent()==group){
                updateLiveReadings();
                if(open&&lastSnapshot!=null)renderValues(lastSnapshot,false);
            }
        });
        if(shortcut!=null)shortcut.setOnClickListener(v->{
            showTab(3,true);
            if(group.getVisibility()!=View.VISIBLE)toggle.performClick();
            pages[3].post(()->pages[3].scrollTo(0,outer.getTop()));
        });
        label.setOnClickListener(v->toggle.performClick());return group;
    }
    private void styleSettingRow(Button button,int icon,boolean destructive){
        MinimalStyle.settingsAction(button,icon,destructive);
        button.setBackground(MinimalStyle.ripple(this,null,6));
        button.setPadding(dp(4),0,dp(4),0);
    }
    private void refreshHistory(){
        int generation=++historyGeneration;
        engine.history(rows->{
            if(!active||generation!=historyGeneration)return;
            displayedSessions=rows==null?java.util.Collections.emptyList():rows;
            if(pinnedUid!=null){boolean found=false;for(SessionEntry entry:displayedSessions)if(pinnedUid.equals(entry.summary.uid)&&!"Recording".equals(entry.summary.state))found=true;if(!found)pinnedUid=null;}
            if(rows==null){history.removeAllViews();pinBanner.setVisibility(View.GONE);sessionCount.setText("—");history.addView(text("History unavailable",13,muted));return;}
            renderHistoryCards();
        });
    }
    private void renderHistoryCards(){
            List<SessionEntry> rows=displayedSessions;
            history.removeAllViews();pinBanner.setVisibility(pinnedUid!=null?View.VISIBLE:View.GONE);
            if(rows.isEmpty()){
                sessionCount.setText(getString(R.string.session_shown_count,0));
                TextView empty=text("Turn on monitoring to see sessions here.",14,muted);
                empty.setPadding(dp(16),dp(18),dp(16),dp(18));
                empty.setBackground(MinimalStyle.card(this));
                history.addView(empty,new LinearLayout.LayoutParams(-1,-2));return;
            }
            int saved=0;
            for(SessionEntry entry:rows)if(!"Recording".equals(entry.summary.state))saved++;
            sessionCount.setText(getString(R.string.session_shown_count,saved));
            for(SessionEntry entry:rows)addSessionCard(entry);
    }
    private void addSessionCard(SessionEntry entry){
        SessionSummary summary=entry.summary;
        LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(MinimalStyle.ripple(this,MinimalStyle.card(this),6));
        card.setPadding(dp(14),dp(8),dp(10),dp(12));
        LinearLayout title=new LinearLayout(this);title.setGravity(android.view.Gravity.CENTER_VERTICAL);
        java.util.Date when=new java.util.Date(summary.start);
        String date=java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(when);
        String time=java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(when);
        android.text.SpannableString line=new android.text.SpannableString(date+"  ·  "+time);
        line.setSpan(new android.text.style.ForegroundColorSpan(accent),date.length()+5,line.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView heading=text("",15,fg);heading.setTypeface(null,Typeface.BOLD);heading.setText(line);
        title.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        if(summary.uid.equals(pinnedUid)){
            TextView badge=text("A",14,palette.onAccent);badge.setGravity(android.view.Gravity.CENTER);badge.setTypeface(null,Typeface.BOLD);
            badge.setBackground(MinimalStyle.solid(this,accent,0,6));title.addView(badge,new LinearLayout.LayoutParams(dp(28),dp(28)));
            card.setBackground(MinimalStyle.solid(this,palette.selection,accent,6));
            card.setPadding(dp(14),dp(8),dp(10),dp(12));
        }else title.addView(sessionIcon(R.drawable.ic_session_more,"Session options",v->cardMenu(v,entry)),new LinearLayout.LayoutParams(dp(44),dp(44)));
        card.addView(title);
        LinearLayout stats=new LinearLayout(this);
        stats.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView levels=text(entry.levels,19,fg);
        levels.setTypeface(null,Typeface.BOLD);
        stats.addView(levels,new LinearLayout.LayoutParams(0,-2,1));
        stats.addView(text(ReadingFormat.time(summary.duration),15,fg));
        card.addView(stats);
        String status="Completed".equals(summary.state)?summary.mode:summary.mode+" · "+summary.state;
        TextView mode=text(status,13,"Recording".equals(summary.state)?accent:muted);
        mode.setPadding(0,dp(4),0,0);
        card.addView(mode);
        card.setOnClickListener(v->sessionDetails(entry));card.setFocusable(true);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);
        history.addView(card,lp);
    }
    private void updateUnitLabel() {
        int unit = selected == CurrentCalibration.Unit.AUTO ? R.string.unit_auto
                : selected == CurrentCalibration.Unit.MICROAMP ? R.string.unit_microamp : R.string.unit_milliamp;
        unitButton.setText(getString(R.string.unit_label, getString(unit)));
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
    private Button button(String label){Button b=new Button(this);b.setText(label);MinimalStyle.button(b,false,false);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(6);b.setLayoutParams(lp);return b;}
    private LinearLayout panel(String label){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(14),dp(14),dp(14),dp(14));
        l.setBackground(MinimalStyle.card(this));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);content.addView(l,lp);
        if(label!=null){
            TextView heading=text(label,14,muted);
            heading.setTypeface(null,Typeface.BOLD);
            l.addView(heading);
        }
        return l;
    }
    private static String fmt(double v,String f){return Double.isFinite(v)?String.format(Locale.getDefault(),f,v):"—";}
    private void render(BatterySnapshot s){lastSnapshot=s;renderValues(s,true);}
    private static void changedText(TextView view,String value){
        if(!android.text.TextUtils.equals(view.getText(),value))view.setText(value);
    }
    private static boolean same(double a,double b){return Double.doubleToLongBits(a)==Double.doubleToLongBits(b);}
    private void renderValues(BatterySnapshot s,boolean addSample){
        if(addSample&&selectedTab==0)currentGraph.add(s);
        BatterySnapshot old=renderedTab==selectedTab&&addSample?renderedSnapshot:null;
        renderedTab=selectedTab;renderedSnapshot=s;
        if(selectedTab==1||selectedTab==2)return;
        if(selectedTab==3){
            if(diagnostics.isShown()){
                String unavailable=getString(R.string.sensor_unavailable);
                String raw=CurrentCalibration.valid(s.rawCurrent)?Long.toString(s.rawCurrent):unavailable;
                String counter=s.chargeUah==CurrentCalibration.MISSING?unavailable:getString(R.string.charge_counter_value,s.chargeUah);
                changedText(diagnostics,getString(R.string.battery_diagnostics,raw,counter,s.calibration));
            }
            return;
        }
        if(old==null||old.chargeUah!=s.chargeUah)changedText(counterValue,s.chargeUah==CurrentCalibration.MISSING?"—":fmt(s.chargeUah/1000.0,"%.0f mAh"));
        if(old==null||!old.calibration.equals(s.calibration)){
            changedText(calibrationValue,s.calibration.replace("Android default (unverified)","Unverified"));
        }
        if(old==null||!same(old.percent,s.percent))changedText(percent,fmt(s.percent,"%.0f%%"));
        if(old==null||!old.status.equals(s.status))changedText(state,s.status);
        MonitoringEngine.ScreenTimes times=engine.screenTimes();
        if(times!=shownTimes){
            shownTimes=times;
            screenRow.setVisibility(times==null ? View.GONE : View.VISIBLE);
            if(times!=null){
                changedText(onTime,ReadingFormat.time(times.on*60000));
                changedText(offTime,ReadingFormat.time(times.off*60000));
                changedText(sleepTime,ReadingFormat.time(times.sleep*60000));
            }
        }
        long eta=engine.projectedMinutes();
        if(old==null||eta!=shownEta||!old.status.equals(s.status)){
            shownEta=eta;
            projection.setVisibility(eta>0?View.VISIBLE:View.GONE);
            if(eta>0)projection.setText(getString("Charging".equals(s.status)?R.string.time_to_full:R.string.time_left,
                    ReadingFormat.time(eta*60000L)));
        }
        if(old==null||!same(old.milliamps,s.milliamps))changedText(current,ReadingFormat.current(s.milliamps));
        if(old==null||!same(old.watts,s.watts))changedText(watts,ReadingFormat.power(s.watts));
        if(old==null||!same(old.volts,s.volts))changedText(voltage,fmt(s.volts,"%.3f V"));
        if(old==null||!same(old.celsius,s.celsius))changedText(temp,fmt(s.celsius,"%.1f °C"));

    }
}
