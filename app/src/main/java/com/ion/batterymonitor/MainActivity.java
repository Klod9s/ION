package com.ion.batterymonitor;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.widget.EditText;
import com.ion.batterymonitor.monitoring.UsageHistory;
import android.view.View;
import android.view.MotionEvent;
import android.widget.FrameLayout;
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
import com.ion.batterymonitor.monitoring.DashboardUsage;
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
    private boolean signature;
    private IonLogoView signatureLogo;
    private static final int[] TAB_ICONS={R.drawable.nav_monitor,R.drawable.nav_sessions,
            R.drawable.nav_health,R.drawable.nav_settings,R.drawable.ic_setting_info};
    private MinimalStyle.Palette palette;
    private boolean observing;
    private boolean active, startAfterPermission;
    private MonitoringEngine engine;
    private LinearLayout content,history;
    private TextView sessionCount, groupPicker;
    private String selectedGroup="";
    private final java.util.Set<String> expandedGroups=new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    private String exportGroup;
    private static final String CHARGING_GROUP="@charging", DISCHARGING_GROUP="@discharging";
    private int historyGeneration;
    private static final int PAGE_SIZE=20;
    private int visibleSessions=PAGE_SIZE;
    private long shownEta = -1;
    private UsagePanel usagePanel;
    private LinearLayout settingsCard;
    private TextView hardwareFull,hardwareHealth;
    private int publicCycles=-1;
    private boolean hardwareAttempted;
    private boolean hardwarePending;
    private TextView average,averageLabel;
    private double lastRate=Double.NaN;
    private final MonitorCapacity monitorCapacity=new MonitorCapacity();
    private TextView projection,percent,state,current,watts,voltage,temp;
    private Button unitButton;
    private MonitoringSwitch monitoring;
    private TextView healthText,cycleText,retentionValue,capacityEstimate,designValue,confidenceValue,rangeValue;
    private LinearLayout capacityHistory,pinDock;
    private TextView clearPinsAction,sessionHint;
    private View importAction,moreAction;
    private android.widget.ImageButton compareAction,groupAction;
    private final SessionPins pins=new SessionPins();
    private List<SessionEntry> displayedSessions=java.util.Collections.emptyList();
    private Button usageButton,access,restoreReminders;
    private SetupReminders setupBanner;
    private int healthGeneration, designMah;
    private LiveGraph currentGraph;
    private static final String[] TAB_NAMES={"Monitor","Sessions","Health","Settings","About"};
    private static final int ABOUT_TAB=4;
    private final ScrollView[] pages=new ScrollView[TAB_NAMES.length];
    private final TextView[] tabs=new TextView[TAB_NAMES.length];
    private final View[] indicators=new View[TAB_NAMES.length];
    private int selectedTab;
    private TextView counterValue;
    private BatterySnapshot lastSnapshot, renderedSnapshot;
    private int renderedTab=-1;
    private CurrentCalibration.Unit selected=CurrentCalibration.Unit.AUTO;
    private final Consumer<BatterySnapshot> observer=s->{if(observing)render(s);};
    @Override public void onCreate(Bundle saved) {
        MinimalStyle.apply(this);
        super.onCreate(saved);
        palette=MinimalStyle.palette(this);fg=palette.fg;muted=palette.muted;accent=palette.accent;
        signature=palette==MinimalStyle.YELLOW;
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
        if(signature){
            header.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0xff201f1b,0xff141413}));
            signatureLogo=new IonLogoView(this);
            signatureLogo.setId(R.id.ion_signature_logo);
            header.addView(signatureLogo,new LinearLayout.LayoutParams(-2,-2));
        }else{
            header.setPadding(0,dp(8),0,dp(8));
            ImageView wordmark=new ImageView(this);
            wordmark.setImageResource(R.drawable.ic_ion_wordmark);
            wordmark.setColorFilter(fg);
            wordmark.setScaleType(ImageView.ScaleType.FIT_CENTER);
            wordmark.setContentDescription(getString(R.string.ion_name));
            header.addView(wordmark,new LinearLayout.LayoutParams(dp(64),dp(32)));
        }
        root.addView(header,new LinearLayout.LayoutParams(-1,-2));
        divider(root,true);
        android.widget.FrameLayout frame=new android.widget.FrameLayout(this);
        root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));
        for(int i=0;i<pages.length;i++){
            ScrollView page=new ScrollView(this);page.setFillViewport(true);page.setClipToPadding(false);
            LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(dp(18),dp(8),dp(18),dp(28));page.addView(body);
            pages[i]=page;page.setVisibility(View.GONE);
            frame.addView(page,new android.widget.FrameLayout.LayoutParams(-1,-1));
        }
        installUndoBar(frame);
        divider(root,true);
        LinearLayout nav=new LinearLayout(this);
        nav.setId(R.id.ion_tabs);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.setBackgroundColor(signature?0xff171716:palette.bg);
        for(int i=0;i<tabs.length;i++){
            final int index=i;
            LinearLayout item=new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(dp(2),dp(4),dp(2),dp(4));
            TextView label=text(TAB_NAMES[i],12,muted);
            label.setTypeface(null,Typeface.BOLD);
            label.setGravity(Gravity.CENTER);
            if(signature){
                label.setTextSize(10);
                setTabIcon(label,TAB_ICONS[i],muted,21,true);
            }
            label.setSingleLine(true);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            item.addView(label,new LinearLayout.LayoutParams(-1,-2));
            tabs[i]=label;
            indicators[i]=new View(this);
            LinearLayout.LayoutParams line=new LinearLayout.LayoutParams(dp(28),dp(2));
            line.topMargin=dp(4);
            item.addView(indicators[i],line);
            item.setContentDescription(TAB_NAMES[i]);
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
        setupBanner=new SetupReminders(this,getSharedPreferences("ui",MODE_PRIVATE),
                this::openBackgroundSettings,this::openUsageSettings);
        LinearLayout.LayoutParams setupParams=new LinearLayout.LayoutParams(-1,-2);
        setupParams.setMargins(0,dp(6),0,dp(6));
        content.addView(setupBanner,setupParams);
        android.content.res.Configuration config=getResources().getConfiguration();
        boolean narrow=config.screenWidthDp/config.fontScale<325;
        addBatterySummary(narrow);
        TextView live=signature?sectionTitle("Live readings"):text("Live",13,accent);
        live.setTypeface(null,Typeface.BOLD);
        live.setPadding(0,dp(signature?18:16),0,dp(4));
        content.addView(live);
        LinearLayout readings=signature?panel(null):content;
        if(signature){
            ((LinearLayout.LayoutParams)readings.getLayoutParams()).topMargin=dp(4);
            readings.setPadding(dp(14),dp(4),dp(14),dp(12));
        }
        current=reading(readings,"Current · 60 s",false);
        currentGraph=new LiveGraph(this,muted,accent);
        currentGraph.metric(0);
        readings.addView(currentGraph,new LinearLayout.LayoutParams(-1,dp(64)));
        currentGraph.setBackground(signature?MinimalStyle.solid(this,0x55050505,0,10):MinimalStyle.solid(this,palette.surface,palette.fg,4));
        if(signature&&!narrow){
            LinearLayout top=metricRow();
            averageLabel=metricCaption("Average usage");
            average=metricTile(top,R.drawable.nav_monitor,averageLabel,false);
            voltage=metricTile(top,R.drawable.ic_metric_bolt,metricCaption("Voltage"),true);
            LinearLayout bottom=metricRow();
            temp=metricTile(bottom,R.drawable.ic_metric_temp,metricCaption("Temperature"),false);
            counterValue=metricTile(bottom,R.drawable.ic_metric_battery,metricCaption("Charge counter"),true);
        }else{
            average=reading(readings,"Average usage",true);
            averageLabel=(TextView)((LinearLayout)average.getParent()).getChildAt(0);
            voltage=reading(readings,"Voltage",true);
            temp=reading(readings,"Temperature",true);
            counterValue=reading(readings,"Charge counter",!signature);
        }
        if(signature){
            TextView totals=sectionTitle("Session usage");
            totals.setPadding(0,dp(18),0,0);
            content.addView(totals);
        }
        usagePanel=new UsagePanel(this,signature?sectionTitle("Estimates"):aboutTitle("Estimates",13));
        usagePanel.setId(R.id.ion_monitor_cards);
        content.addView(usagePanel);
        content=body(3);
        tabHeader("SETTINGS");
        settingsCard=panel("Theme");
        addThemePicker();
        if(signature){
            settingsCard.setPadding(dp(14),dp(14),dp(14),dp(6));
            addLogoMotionSwitch();
        }
        unitButton=setting("Current unit",R.drawable.ic_action_tune,v->showUnitInfo());
        updateUnitLabel();
        unitButton.setOnClickListener(v->{
            CurrentCalibration.Unit[] units=CurrentCalibration.Unit.values();
            new MinimalStyle.Builder(this).setTitle("Current unit").setSingleChoiceItems(new String[]{"Automatic","Microamps (µA)","Milliamps (mA)"},selected.ordinal(),(d,i)->{selected=units[i];engine.setUnit(selected);updateUnitLabel();d.dismiss();}).setNegativeButton("Cancel",null).show();
        });
        Button reset=button("Reset calibration");styleSettingRow(reset,R.drawable.ic_action_refresh,true);settingsCard.addView(reset);reset.setOnClickListener(v->new MinimalStyle.Builder(this).destructive().setTitle("Reset calibration?").setMessage("Clear inferred units, sign and manual override.").setPositiveButton("Reset",(d,w)->{selected=CurrentCalibration.Unit.AUTO;engine.resetCalibration();updateUnitLabel();}).setNegativeButton("Cancel",null).show());
        usageButton=setting(getString(R.string.app_activity),R.drawable.nav_monitor,v->
                info(getString(R.string.app_activity),getString(R.string.usage_idle)));
        usageButton.setOnClickListener(v->readUsage());
        access=button(getString(R.string.usage_settings));styleSettingRow(access,R.drawable.nav_settings,false);settingsCard.addView(access);
        access.setOnClickListener(v->openUsageSettings());
        content=body(2);
        LinearLayout healthHeading=tabHeader("HEALTH");
        healthHeading.addView(MinimalStyle.icon(this,R.drawable.ic_setting_info,"Battery health information",
                v->new MinimalStyle.Builder(this).setTitle("Battery health")
                        .setMessage(healthExplanation())
                        .setPositiveButton(android.R.string.ok,null).show()));
        healthHeading.addView(MinimalStyle.icon(this,R.drawable.ic_action_refresh,getString(R.string.refresh_health),v->{refreshHealth();if(AccessMode.root(this))refreshHardwareHealth();}));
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
        LinearLayout hardwareRow=metricRow();
        hardwareFull=metricTile(hardwareRow,R.drawable.ic_action_capacity,"Full capacity",false);
        hardwareHealth=metricTile(hardwareRow,R.drawable.nav_health,"Hardware health",true);
        syncHardwareHealth();
        LinearLayout usage=panel("Battery usage");
        usage.setId(R.id.ion_battery_usage);
        usage.setMinimumHeight(dp(48));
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
        capacityHistory=panel("Recent charges");
        content=body(3);
        Button alertsButton=setting(getString(R.string.alerts_title),R.drawable.ic_action_bell,v->
                info(getString(R.string.alerts_title),getString(R.string.alerts_explain)));
        alertsButton.setId(R.id.ion_alerts);
        alertsButton.setOnClickListener(v->editAlerts());
        Button cells=setting("Battery cells",R.drawable.ic_metric_battery,v->
                info("Battery cells","Auto looks for a series battery and compares the battery driver with the rated capacity. Single-cell keeps the original readings. Use Dual-cell for two cells in series if Auto misses them. If only one rating is available, ION keeps it unchanged. For parallel cells, keep Auto.\n\nEnter the advertised total in Health → Design capacity if needed. Capacity estimates use the equivalent mAh. Voltage, current, power and the live counter stay as reported."));
        String[] modes={"Auto","Single-cell","Dual-cell (series)"};
        cells.setText("Battery cells: "+modes[HardwareHealth.mode(this).ordinal()]);
        cells.setOnClickListener(v->new MinimalStyle.Builder(this).setTitle("Battery cells")
                .setSingleChoiceItems(modes,HardwareHealth.mode(this).ordinal(),(dialog,index)->{
                    dialog.dismiss();
                    getSharedPreferences("ui",MODE_PRIVATE).edit()
                            .putString("cell_mode",CellCapacity.Mode.values()[index].name()).apply();
                    cells.setText("Battery cells: "+modes[index]);
                    monitorCapacity.reset();
                    syncHardwareHealth();
                }).setNegativeButton(android.R.string.cancel,null).show());
        Button accessMode=setting("Access mode",R.drawable.nav_settings,v->
                info("Access mode","Standard uses public Android APIs. Root enables optional read-only battery diagnostics. Changing modes does not interrupt monitoring or request root."));
        accessMode.setId(R.id.ion_access_mode);
        accessMode.setText(getString(R.string.access_mode_label,AccessMode.label(this)));
        Button open=button("Detailed diagnostics");
        styleSettingRow(open,R.drawable.nav_health,false);
        settingsCard.addView(open);
        open.setId(R.id.ion_root_insights);
        open.setVisibility(AccessMode.root(this)?View.VISIBLE:View.GONE);
        open.setOnClickListener(v->{if(AccessMode.root(this))startActivity(new Intent(this,InsightsActivity.class));});
        accessMode.setOnClickListener(v->new MinimalStyle.Builder(this).setTitle("Access mode")
                .setSingleChoiceItems(new String[]{"Standard","Root"},AccessMode.root(this)?1:0,(d,i)->{
                    d.dismiss();
                    AccessMode.setRoot(this,i==1);
                    accessMode.setText(getString(R.string.access_mode_label,AccessMode.label(this)));
                    open.setVisibility(i==1?View.VISIBLE:View.GONE);
                    hardwareAttempted=false;syncHardwareHealth();
                }).setNegativeButton(android.R.string.cancel,null).show());
        divider(settingsCard);
        android.widget.Switch restored=new android.widget.Switch(this);
        restored.setText(R.string.include_restored);
        restored.setTextColor(fg);restored.setMinHeight(dp(48));
        android.content.SharedPreferences ui=getSharedPreferences("ui",MODE_PRIVATE);
        restored.setChecked(ui.getBoolean("include_restored",false));
        restored.setOnClickListener(v->{
            if(!restored.isChecked()){ui.edit().putBoolean("include_restored",false).apply();return;}
            restored.setChecked(false);
            new MinimalStyle.Builder(this).setTitle("Use restored sessions?")
                    .setMessage("Only enable this if all your backups came from this phone and battery. Restored sessions will affect health, usage, trends and runtime. App matching stays local.")
                    .setPositiveButton("Include",(d,w)->{ui.edit().putBoolean("include_restored",true).apply();restored.setChecked(true);})
                    .setNegativeButton(android.R.string.cancel,null).show();
        });
        settingsCard.addView(restored);
        restoreReminders=button(getString(R.string.restore_setup_reminders));
        styleSettingRow(restoreReminders,R.drawable.ic_action_refresh,false);
        restoreReminders.setVisibility(View.GONE);
        restoreReminders.setOnClickListener(v->{setupBanner.restore();refreshUsageAccess();});
        settingsCard.addView(restoreReminders);
        content=body(ABOUT_TAB);
        tabHeader("ABOUT");
        addAbout();
        content=body(1);
        LinearLayout toolbar=tabHeader("SESSIONS");
        sessionCount=text("—",10,muted);
        importAction=signature?sessionHeaderIcon(R.drawable.ic_import,"Import sessions",v->importSessions())
                :sessionAction("Import",v->importSessions());
        moreAction=signature?sessionHeaderIcon(R.drawable.ic_session_more,"More options",this::showSessionMenu)
                :sessionAction("More",this::showSessionMenu);
        importAction.setId(R.id.ion_session_import);moreAction.setId(R.id.ion_session_more);
        toolbar.addView(importAction);toolbar.addView(moreAction);
        clearPinsAction=sessionAction("Clear (0)",v->clearPin());
        clearPinsAction.setVisibility(View.GONE);toolbar.addView(clearPinsAction);
        LinearLayout filter=new LinearLayout(this);filter.setGravity(Gravity.CENTER_VERTICAL);filter.setMinimumHeight(dp(44));
        groupPicker=text("All",14,accent);groupPicker.setTypeface(null,Typeface.BOLD);
        groupPicker.setSingleLine(true);groupPicker.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        groupPicker.setGravity(Gravity.CENTER_VERTICAL);
        filter.addView(groupPicker,new LinearLayout.LayoutParams(0,-2,1));
        sessionHint=text("Tap to open · Swipe for actions",11,muted);
        sessionHint.setPadding(dp(8),0,0,0);sessionHint.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        filter.addView(sessionHint,new LinearLayout.LayoutParams(-2,-2));
        filter.setFocusable(true);filter.setOnClickListener(v->chooseGroups(java.util.Collections.emptyList()));
        content.addView(filter,new LinearLayout.LayoutParams(-1,-2));
        pinDock=new LinearLayout(this);pinDock.setGravity(Gravity.CENTER_VERTICAL);
        pinDock.setPadding(dp(16),0,dp(16),dp(12));pinDock.setClipChildren(false);
        compareAction=pinButton(R.drawable.ic_session_compare,"Compare",v->comparePins());
        groupAction=pinButton(R.drawable.ic_session_group,"Group",v->chooseGroups(pins.snapshot()));
        pinDock.addView(compareAction,new LinearLayout.LayoutParams(dp(60),dp(60)));
        pinDock.addView(new android.widget.Space(this),new LinearLayout.LayoutParams(0,0,1));
        pinDock.addView(groupAction,new LinearLayout.LayoutParams(dp(60),dp(60)));
        FrameLayout.LayoutParams dockParams=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
        frame.addView(pinDock,dockParams);pinDock.setVisibility(View.GONE);
        history=new LinearLayout(this);history.setOrientation(LinearLayout.VERTICAL);
        content.addView(history,new LinearLayout.LayoutParams(-1,-2));
        if(getLastNonConfigurationInstance() instanceof PendingUndo){
            PendingUndo undo=(PendingUndo)getLastNonConfigurationInstance();
            pendingDeletes.addAll(undo.ids);
            showUndo(undo.deadline);
        }
        if(saved!=null){ArrayList<String> restoredPins=saved.getStringArrayList("pins");if(restoredPins!=null)for(String id:restoredPins)pins.toggle(id);selectedGroup=saved.getString("session_group","");
            exportGroup=saved.getString("export_group");
            ArrayList<String> expanded=saved.getStringArrayList("expanded_groups");if(expanded!=null)expandedGroups.addAll(expanded); }
        showTab(saved==null?0:Math.max(0,Math.min(tabs.length-1,saved.getInt("tab",0))),false);
        consumeTileIntent(getIntent());
        if(HardwareHealth.detectionPending()){
            new Thread(()->{
                HardwareHealth.detect(getApplicationContext());
                runOnUiThread(()->{
                    if(isFinishing()||isDestroyed())return;
                    monitorCapacity.reset();
                    if(observing)renderUsage(engine.dashboard());
                    if(active&&selectedTab==2)refreshHealth();
                    else syncHardwareHealth();
                });
            },"ION-design-capacity").start();
        }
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
    private View sessionHeaderIcon(int res,String label,View.OnClickListener action){
        android.widget.ImageButton button=sessionIcon(res,label,action);
        button.setPadding(dp(8),dp(8),dp(8),dp(8));
        button.setBackground(MinimalStyle.ripple(this,null,22));
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(44),dp(44)));
        return button;
    }
    private TextView sessionAction(String label,View.OnClickListener action){
        TextView view=aboutTitle(label,12);
        view.setGravity(Gravity.CENTER);
        view.setMinWidth(dp(52));
        view.setLayoutParams(new LinearLayout.LayoutParams(-2,dp(44)));
        view.setFocusable(true);
        view.setBackground(MinimalStyle.ripple(this,null,6));
        view.setOnClickListener(action);
        return view;
    }
    private void importSessions(){
        if(engine.isRecording())showMessage("Stop monitoring before importing sessions.");
        else pickArchive(RESTORE_JSON);
    }
    private void showSessionMenu(View anchor){
        String[] actions={getString(R.string.session_compare),getString(R.string.archive_export),
                "Export sessions","Discharge summary","Delete all"};
        sessionPopup(anchor,actions,actions.length-1,index->{
            switch(index){
                case 0: chooseComparison();break;
                case 1: chooseExportScope(EXPORT_CSV);break;
                case 2: chooseExportScope(BACKUP_JSON);break;
                case 3: startActivity(new Intent(this,BatteryUsageActivity.class));break;
                case 4: confirmDeleteAll();break;
            }
        });
    }
    private String[] labels(List<SessionSummary> rows){
        String[] result=new String[rows.size()];for(int i=0;i<result.length;i++)result[i]=rows.get(i).label();return result;
    }
    private void chooseComparison(){
        List<SessionSummary> rows=new ArrayList<>();
        for(SessionEntry entry:visibleHistory())if(!"Recording".equals(entry.summary.state))rows.add(entry.summary);
        if(rows.size()<2){showMessage(getString(R.string.session_not_enough));return;}
        new MinimalStyle.Builder(this).setTitle(R.string.session_choose_first).setItems(labels(rows),(d,i)->pin(rows.get(i).uid))
                .setNegativeButton(android.R.string.cancel,null).show();
    }
    private void confirmDeleteAll(){
        engine.finishedIds(ids->{
            if(!active||selectedTab!=1)return;
            if(ids==null){showMessage("Couldn’t read saved sessions.");return;}
            ids.removeAll(pendingDeletes);
            if(ids.isEmpty()){showMessage("No saved sessions to delete.");return;}
            new MinimalStyle.Builder(this).destructive().setTitle("Delete all sessions?")
                    .setMessage("Remove all "+ids.size()+" saved sessions, including imported sessions? Any current recording will continue.")
                    .setPositiveButton("Delete all",(d,w)->queueDelete(ids))
                    .setNegativeButton(android.R.string.cancel,null).show();
        });
    }
    private void sessionPopup(View anchor,String[] labels,int destructiveIndex,java.util.function.IntConsumer action){
        LinearLayout menu=new LinearLayout(this);menu.setOrientation(LinearLayout.VERTICAL);
        menu.setPadding(dp(6),dp(6),dp(6),dp(6));
        menu.setBackground(MinimalStyle.floating(this,6));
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
        if(pins.size()>0){if(!"Recording".equals(entry.summary.state))pin(entry.summary.uid);return;}
        openAnalysis(entry.summary.uid,null);
    }
    private void openAnalysis(String first,String second){
        Intent intent=new Intent(this,SessionAnalysisActivity.class).putExtra(SessionAnalysisActivity.FIRST,first);
        if(second!=null)intent.putExtra(SessionAnalysisActivity.SECOND,second);
        startActivity(intent);
    }
    private int compareColor(){
        if(!signature)return palette.bg==Color.WHITE?0xff686868:0xffb0b0b0;
        float[] hsv=new float[3];
        Color.colorToHSV(accent,hsv);
        hsv[0]=(hsv[0]+240f)%360f;
        hsv[1]=Math.max(.70f,hsv[1]);
        hsv[2]=Math.max(.95f,hsv[2]);
        return Color.HSVToColor(hsv);
    }
    private void clearPin(){pins.clear();renderHistoryCards();}
    private void pin(String id){if(pendingDeletes.contains(id))return;pins.toggle(id);renderHistoryCards();}
    private void comparePins(){
        if(!pins.canCompare())return;
        List<String> ids=pins.snapshot();clearPin();openAnalysis(ids.get(0),ids.get(1));
    }
    private android.widget.ImageButton pinButton(int icon,String label,View.OnClickListener action){
        android.widget.ImageButton button=sessionIcon(icon,label,action);button.setStateListAnimator(null);button.setBackgroundTintList(null);
        return button;
    }
    private void stylePinButton(android.widget.ImageButton b,boolean primary){
        int ink=primary?palette.bg:b.isEnabled()?accent:muted;
        b.setColorFilter(ink);b.setPadding(dp(12),dp(12),dp(12),dp(12));
        b.setBackground(MinimalStyle.ripple(this,MinimalStyle.solid(this,primary?accent:palette.surface,primary?0:palette.line,30),30));
        b.setElevation(dp(b.isEnabled()?5:2));
    }
    private void updatePins(){
        boolean selected=pins.size()>0;
        importAction.setVisibility(selected?View.GONE:View.VISIBLE);moreAction.setVisibility(selected?View.GONE:View.VISIBLE);
        clearPinsAction.setText("Clear ("+pins.size()+")");clearPinsAction.setVisibility(selected?View.VISIBLE:View.GONE);
        sessionHint.setVisibility(selected?View.GONE:View.VISIBLE);
        boolean dock=selected&&selectedTab==1;
        pinDock.setVisibility(dock?View.VISIBLE:View.GONE);
        FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)pinDock.getLayoutParams();
        int bottom=pendingDeletes.isEmpty()?0:dp(64);
        if(lp.bottomMargin!=bottom){lp.bottomMargin=bottom;pinDock.setLayoutParams(lp);}
        body(1).setPadding(dp(18),dp(8),dp(18),dp(28)+(dock?dp(72):0)+(pendingDeletes.isEmpty()?0:dp(64)));
        compareAction.setEnabled(pins.canCompare());compareAction.setContentDescription(pins.canCompare()?"Compare pinned sessions":"Compare requires exactly two pins");
        stylePinButton(compareAction,false);stylePinButton(groupAction,true);
    }
    private void cardMenu(View anchor,SessionEntry entry){
        if("Recording".equals(entry.summary.state)){
            sessionPopup(anchor,new String[]{"View details"},-1,i->openAnalysis(entry.summary.uid,null));return;
        }
        sessionPopup(anchor,new String[]{"View details","Pin","Move to group","Delete"},3,i->{
            if(i==0)openAnalysis(entry.summary.uid,null);
            else if(i==1)pin(entry.summary.uid);
            else if(i==2)chooseGroups(java.util.Collections.singletonList(entry.summary.uid));
            else queueDelete(java.util.Collections.singletonList(entry.summary.uid));
        });
    }
    private SharedPreferences groupMeta(){
        return getSharedPreferences("session_groups",MODE_PRIVATE);
    }
    private String customGroup(String uid){return groupMeta().getString(uid,"");}
    private java.util.SortedSet<String> customGroups(){
        java.util.SortedSet<String> names=new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for(SessionEntry e:visibleHistory()){
            String name=customGroup(e.summary.uid);
            if(!name.isEmpty())names.add(name);
        }
        return names;
    }
    private boolean matchesGroup(SessionEntry e,String group){
        if(group.isEmpty())return true;
        if(CHARGING_GROUP.equals(group))return "Charging".equals(e.summary.mode)||"Full".equals(e.summary.mode)||e.summary.plug!=null;
        if(DISCHARGING_GROUP.equals(group))return "Discharging".equals(e.summary.mode)&&e.summary.plug==null;
        return group.equalsIgnoreCase(customGroup(e.summary.uid));
    }
    private String groupTitle(String group){
        if(group.isEmpty())return "All sessions";
        if(CHARGING_GROUP.equals(group))return "Charging";
        if(DISCHARGING_GROUP.equals(group))return "Discharging";
        return group;
    }
    private void selectGroup(String group){
        selectedGroup=group;visibleSessions=PAGE_SIZE;renderHistoryCards();
        pages[1].scrollTo(0,0);
    }
    private LinearLayout groupChoice(String title,Integer count,boolean active){
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setMinimumHeight(dp(52));
        row.setPadding(dp(12),dp(8),dp(12),dp(8));row.setFocusable(true);
        row.setBackground(MinimalStyle.ripple(this,MinimalStyle.solid(this,active?palette.selection:Color.TRANSPARENT,active?accent:0,6),6));
        TextView label=text(title,15,active||count==null?accent:fg);label.setTypeface(null,active||count==null?Typeface.BOLD:Typeface.NORMAL);
        label.setMaxLines(2);label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        label.setCompoundDrawablesRelativeWithIntrinsicBounds(count==null?R.drawable.ic_profile_add:R.drawable.ic_builder_done,0,0,0);
        label.setCompoundDrawableTintList(ColorStateList.valueOf(active||count==null?accent:Color.TRANSPARENT));label.setCompoundDrawablePadding(dp(10));
        row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        if(count!=null){TextView total=text(String.valueOf(count),13,active?accent:muted);total.setGravity(Gravity.CENTER);total.setMinWidth(dp(32));row.addView(total);}
        return row;
    }
    private void chooseGroups(List<String> ids){
        boolean browse=ids.isEmpty();
        List<String> keys=new ArrayList<>();
        if(browse){keys.add("");keys.add(CHARGING_GROUP);keys.add(DISCHARGING_GROUP);}
        if(!browse)keys.add("");
        // Count in one pass instead of scanning history for each group.
        java.util.Map<String,Integer> counts=new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        List<SessionEntry> visible=visibleHistory();
        for(SessionEntry e:visible){
            if(!browse && "Recording".equals(e.summary.state))continue;
            counts.merge(customGroup(e.summary.uid),1,Integer::sum);
            if(browse){
                if(matchesGroup(e,CHARGING_GROUP))counts.merge(CHARGING_GROUP,1,Integer::sum);
                if(matchesGroup(e,DISCHARGING_GROUP))counts.merge(DISCHARGING_GROUP,1,Integer::sum);
            }
        }
        for(String key:counts.keySet())if(!key.isEmpty()&&!key.startsWith("@"))keys.add(key);
        String common=null;
        for(String id:ids){String name=customGroup(id);if(common==null)common=name;else if(!common.equalsIgnoreCase(name)){common=null;break;}}
        final String current=browse?selectedGroup:common;
        ScrollView scroll=new ScrollView(this);LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(12),dp(12),dp(12),dp(12));scroll.addView(body);
        TextView heading=text(browse?"Session groups":"Move to group",20,fg);heading.setTypeface(null,Typeface.BOLD);
        heading.setPadding(dp(12),dp(6),dp(12),dp(14));body.addView(heading);
        AlertDialog dialog=new MinimalStyle.Builder(this).setView(scroll).create();
        for(int i=0;i<keys.size();i++){
            String key=keys.get(i);
            if((browse&&(i==1||i==3))||(!browse&&i==1))groupPickerDivider(body);
            int count=browse&&key.isEmpty()?visible.size():counts.getOrDefault(key,0);
            LinearLayout row=groupChoice(key.isEmpty()?(browse?"All":"Ungrouped"):groupTitle(key),count,key.equalsIgnoreCase(current));
            row.setOnClickListener(v->{dialog.dismiss();if(browse)selectGroup(key);else moveGroup(ids,key);});body.addView(row);
        }
        groupPickerDivider(body);
        LinearLayout create=groupChoice("New group",null,false);
        create.setOnClickListener(v->{dialog.dismiss();editGroup(null,browse?pins.snapshot():ids);});body.addView(create);
        if(browse&&!selectedGroup.isEmpty()&&!selectedGroup.startsWith("@")){
            LinearLayout edit=groupChoice("Edit group",null,false);edit.setOnClickListener(v->{dialog.dismiss();editGroup(selectedGroup,java.util.Collections.emptyList());});body.addView(edit);
        }
        dialog.setOnShowListener(v->MinimalStyle.decorate(dialog,false));dialog.show();
    }
    private void groupPickerDivider(LinearLayout body){
        View line=new View(this);line.setBackgroundColor(palette.line);
        LinearLayout.LayoutParams rule=new LinearLayout.LayoutParams(-1,dp(1));
        rule.setMargins(dp(12),dp(6),dp(12),dp(6));body.addView(line,rule);
    }
    private void moveGroup(List<String> ids,String key){
        SharedPreferences.Editor change=groupMeta().edit();
        for(String id:ids){if(key.isEmpty())change.remove(id);else change.putString(id,key);}
        change.apply();pins.clear();if(!key.isEmpty())expandedGroups.add(key);selectGroup(key);
    }
    private void editGroup(String existing,List<String> ids){
        List<SessionEntry> rows=new ArrayList<>();
        for(SessionEntry e:visibleHistory())if(!"Recording".equals(e.summary.state))rows.add(e);
        if(rows.isEmpty()){showMessage("Save a session first.");return;}
        EditText name=new EditText(this);name.setSingleLine(true);name.setHint("Group name");
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(48)});
        if(existing!=null)name.setText(existing);
        LinearLayout header=new LinearLayout(this);header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(20),dp(12),dp(20),dp(8));
        header.addView(text(existing==null?"New group":"Edit group",18,fg));header.addView(name);
        String[] labels=new String[rows.size()];boolean[] checked=new boolean[rows.size()];
        for(int i=0;i<rows.size();i++){
            SessionSummary item=rows.get(i).summary;labels[i]=item.label();
            checked[i]=!ids.isEmpty()?ids.contains(item.uid):existing!=null&&existing.equalsIgnoreCase(customGroup(item.uid));
        }
        MinimalStyle.Builder builder=new MinimalStyle.Builder(this);
        if(ids.isEmpty())builder.setCustomTitle(header).setMultiChoiceItems(labels,checked,(d,i,value)->checked[i]=value);
        else {header.addView(text(ids.size()+" selected sessions",12,muted));builder.setView(header);}
        builder.setPositiveButton("Save",null).setNegativeButton("Cancel",null);
        if(existing!=null)builder.setNeutralButton("Ungroup all",(d,w)->{
            new MinimalStyle.Builder(this).setTitle("Remove group?").setMessage("All sessions will be kept.")
                .setPositiveButton("Ungroup",(confirm,which)->{
                    SharedPreferences.Editor change=groupMeta().edit();
                    for(java.util.Map.Entry<String,?> entry:groupMeta().getAll().entrySet())
                        if(existing.equalsIgnoreCase(String.valueOf(entry.getValue())))change.remove(entry.getKey());
                    change.apply();selectGroup("");
                }).setNegativeButton("Cancel",null).show();
        });
        AlertDialog dialog=builder.show();
        if(dialog.getWindow()!=null)dialog.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String value=name.getText().toString().trim();
            if(!MonitoringEngine.validGroupName(value)){
                name.setError("Choose a different group name");return;
            }
            if(!value.equalsIgnoreCase(existing))for(Object stored:groupMeta().getAll().values())
                if(stored instanceof String&&value.equalsIgnoreCase((String)stored)){name.setError("Group already exists");return;}
            if(!ids.isEmpty()){moveGroup(ids,value);dialog.dismiss();return;}
            boolean any=false;for(boolean item:checked)any|=item;
            if(!any){showMessage("Select at least one session.");return;}
            SharedPreferences.Editor change=groupMeta().edit();
            if(existing!=null)for(java.util.Map.Entry<String,?> entry:groupMeta().getAll().entrySet())
                if(existing.equalsIgnoreCase(String.valueOf(entry.getValue())))change.putString(entry.getKey(),value);
            if(existing!=null)for(int i=0;i<rows.size();i++)if(!checked[i]&&existing.equalsIgnoreCase(customGroup(rows.get(i).summary.uid)))change.remove(rows.get(i).summary.uid);
            for(int i=0;i<rows.size();i++)if(checked[i])change.putString(rows.get(i).summary.uid,value);
            change.apply();dialog.dismiss();pins.clear();expandedGroups.add(value);selectGroup(value);
        });
    }
    private void compareFrom(SessionSummary first){
        int count=0;for(SessionEntry entry:visibleHistory())if(!"Recording".equals(entry.summary.state))count++;
        if(count<2){showMessage(getString(R.string.session_not_enough));return;}
        pin(first.uid);
    }
    private final java.util.Set<String> pendingDeletes=new java.util.HashSet<>();
    private static final class PendingUndo {
        final List<String> ids;
        final long deadline;
        PendingUndo(java.util.Set<String> ids,long deadline){
            this.ids=new ArrayList<>(ids);
            this.deadline=deadline;
        }
    }
    private long undoDeadline;
    private final Runnable finishDelete=this::commitDeletes;
    private LinearLayout undoBar;
    private TextView undoMessage;

    private void installUndoBar(FrameLayout frame){
        undoBar=new LinearLayout(this);
        undoBar.setGravity(Gravity.CENTER_VERTICAL);
        undoBar.setBackground(MinimalStyle.floating(this,10));
        undoBar.setPadding(dp(14),0,dp(4),0);
        undoBar.setVisibility(View.GONE);
        undoMessage=text("",14,fg);
        undoMessage.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        undoBar.addView(undoMessage,new LinearLayout.LayoutParams(0,-2,1));
        TextView undo=aboutTitle("Undo",14);
        undo.setTextColor(accent);
        undo.setGravity(Gravity.CENTER);
        undo.setMinHeight(dp(48));
        undo.setPadding(dp(14),dp(12),dp(14),dp(12));
        undo.setFocusable(true);
        undo.setOnClickListener(v->{
            undoBar.removeCallbacks(finishDelete);
            pendingDeletes.clear();
            undoBar.setVisibility(View.GONE);
            renderHistoryCards();
        });
        undoBar.addView(undo);
        FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(-1,dp(48),Gravity.BOTTOM);
        params.setMargins(dp(12),0,dp(12),dp(16));
        frame.addView(undoBar,params);
    }
    private void queueDelete(java.util.Collection<String> ids){
        pendingDeletes.addAll(ids);
        pins.remove(pendingDeletes);
        showUndo(android.os.SystemClock.uptimeMillis()+5500);
    }
    private void showUndo(long deadline){
        undoDeadline=deadline;
        int count=pendingDeletes.size();
        undoMessage.setText(count==1?"Session deleted":count+" sessions deleted");
        undoBar.setVisibility(View.VISIBLE);
        undoBar.removeCallbacks(finishDelete);
        undoBar.postDelayed(finishDelete,Math.max(0L,deadline-android.os.SystemClock.uptimeMillis()));
        renderHistoryCards();
    }
    private void commitDeletes(){
        if(pendingDeletes.isEmpty())return;
        undoBar.removeCallbacks(finishDelete);
        undoBar.setVisibility(View.GONE);
        historyGeneration++;
        displayedSessions=visibleHistory();
        List<String> ids=new ArrayList<>(pendingDeletes);
        pendingDeletes.clear();
        updatePins();
        engine.deleteSessions(ids,ok->{
            if(ok){SharedPreferences.Editor edit=groupMeta().edit();for(String id:ids)edit.remove(id);edit.apply();}
            if(!active)return;
            if(!ok)showMessage(getString(R.string.session_delete_failed));
            if(selectedTab==1)refreshHistory();
            if(selectedTab==2)refreshHealth();
        });
    }
    private List<SessionEntry> visibleHistory(){
        if(pendingDeletes.isEmpty())return displayedSessions;
        List<SessionEntry> rows=new ArrayList<>();
        for(SessionEntry entry:displayedSessions)
            if(!pendingDeletes.contains(entry.summary.uid))rows.add(entry);
        return rows;
    }
    private void divider(LinearLayout parent){divider(parent,false);}
    private void divider(LinearLayout parent,boolean edge){
        View line=new View(this);
        if(signature&&edge){
            line.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{0x00ffea00,0x6bffea00,0x00ffea00}));
        }else line.setBackgroundColor(palette.line);
        parent.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
    }
    private void setTabIcon(TextView label,int res,int tint,int size,boolean above){
        android.graphics.drawable.Drawable icon=getDrawable(res).mutate();
        icon.setTint(tint);
        icon.setBounds(0,0,dp(size),dp(size));
        label.setCompoundDrawablePadding(dp(above?2:9));
        label.setCompoundDrawablesRelative(above?null:icon,above?icon:null,null,null);
    }
    private LinearLayout tabHeader(String title){
        LinearLayout header=new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setMinimumHeight(dp(44));
        TextView titleView=text(title,20,fg);
        titleView.setTypeface(null,Typeface.BOLD);
        if(signature){
            for(int i=0;i<TAB_NAMES.length;i++){
                if(TAB_NAMES[i].equalsIgnoreCase(title)){
                    setTabIcon(titleView,TAB_ICONS[i],muted,22,false);
                    break;
                }
            }
        }
        titleView.setTranslationY(-dp(1));
        header.addView(titleView,new LinearLayout.LayoutParams(0,-2,1));
        content.addView(header);
        return header;
    }
    private void addBatterySummary(boolean narrow){
        LinearLayout card=new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
        if(signature){
            card.setBackground(MinimalStyle.highlight(this));
            card.setPadding(dp(16),dp(14),dp(16),dp(14));
            params.topMargin=dp(8);
        }else card.setPadding(0,dp(8),0,dp(4));
        content.addView(card,params);

        LinearLayout summary=new LinearLayout(this);
        summary.setGravity(Gravity.CENTER_VERTICAL);
        summary.setBaselineAligned(false);
        card.addView(summary);
        percent=text("—",narrow?32:36,signature?fg:accent);
        percent.setId(R.id.ion_battery_level);
        percent.setTypeface(Typeface.DEFAULT_BOLD);
        percent.setFontFeatureSettings("tnum");
        if(signature){
            int size=dp(narrow?76:90);
            percent.setBackground(new BatteryLevelRing());
            percent.setGravity(Gravity.CENTER);
            percent.setIncludeFontPadding(false);
            percent.setMaxLines(1);
            percent.setPadding(dp(10),0,dp(10),0);
            percent.setAutoSizeTextTypeUniformWithConfiguration(12,27,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            summary.addView(percent,new LinearLayout.LayoutParams(size,size));
        }else summary.addView(percent,new LinearLayout.LayoutParams(0,-2,1));

        LinearLayout flow=new LinearLayout(this);
        flow.setOrientation(LinearLayout.VERTICAL);
        flow.setGravity(signature?Gravity.CENTER_HORIZONTAL:Gravity.END);
        // Equal insets keep the readings centered in all the space beside the ring.
        if(signature)flow.setPadding(dp(6),0,dp(6),0);
        summary.addView(flow,new LinearLayout.LayoutParams(0,-2,1));
        state=text("Reading…",signature?16:14,signature?MinimalStyle.SECTION_INK:muted);
        state.setId(R.id.ion_battery_status);
        int powerSize=signature?(narrow?26:34):(narrow?18:22);
        watts=text("—",powerSize,fg);
        watts.setId(R.id.ion_battery_power);
        watts.setTypeface(Typeface.DEFAULT_BOLD);
        if(signature){
            state.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            state.setGravity(Gravity.CENTER);
            watts.setGravity(Gravity.CENTER);
            state.setPadding(0,0,0,dp(3));
            watts.setFontFeatureSettings("tnum");
            watts.setIncludeFontPadding(false);
            watts.setMaxLines(1);
            // Fit signed power values on small displays without clipping the unit.
            watts.setAutoSizeTextTypeUniformWithConfiguration(12,powerSize,1,
                    android.util.TypedValue.COMPLEX_UNIT_SP);
        }
        flow.addView(state,new LinearLayout.LayoutParams(signature?-2:-1,-2));
        flow.addView(watts);
        projection=text("",signature?12:14,muted);
        projection.setVisibility(View.GONE);
        if(signature){projection.setGravity(Gravity.CENTER);projection.setPadding(0,dp(5),0,0);}
        (signature?flow:card).addView(projection);
    }

    private void showBatteryLevel(double level){
        String label=fmt(level,"%.0f%%");
        if(!signature){changedText(percent,label);return;}
        boolean known=Double.isFinite(level);
        percent.getBackground().setLevel(known?(int)Math.round(level*100):0);
        if(android.text.TextUtils.equals(percent.getText(),label))return;
        if(!known){percent.setText(label);return;}
        android.text.SpannableString styled=new android.text.SpannableString(label);
        styled.setSpan(new android.text.style.RelativeSizeSpan(.62f),label.length()-1,label.length(),0);
        percent.setText(styled);
    }

    private void showBatteryStatus(String status){
        changedText(state,status);
        if(!signature)return;
        boolean charging="Charging".equals(status);
        boolean active=charging||"Discharging".equals(status)||"Full".equals(status);
        int color=active?MinimalStyle.SECTION_INK:muted;
        state.setTextColor(color);
        setTabIcon(state,charging?R.drawable.ic_metric_bolt:R.drawable.ic_metric_battery,color,19,false);
        state.setCompoundDrawablePadding(dp(5));
    }

    private TextView reading(LinearLayout parent,String label,boolean underline){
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
        parent.addView(row);
        if(underline)divider(parent);
        return value;
    }
    private LinearLayout body(int i){return (LinearLayout)pages[i].getChildAt(0);}
    private void showTab(int index,boolean refresh){
        if(selectedTab!=index)hardwareAttempted=false;
        selectedTab=index;
        if(index==2)syncHardwareHealth();
        for(int i=0;i<tabs.length;i++){
            boolean chosen=i==index;
            pages[i].setVisibility(chosen?View.VISIBLE:View.GONE);
            tabs[i].setTextColor(chosen?accent:muted);
            if(signature)tabs[i].getCompoundDrawables()[1].setTint(chosen?accent:muted);
            indicators[i].setBackgroundColor(chosen?accent:android.graphics.Color.TRANSPARENT);
            ((View)tabs[i].getParent()).setSelected(chosen);
        }
        if(pinDock!=null)updatePins();
        updateLiveReadings();
        if(lastSnapshot!=null)renderValues(lastSnapshot,false);
        if(refresh&&active){
            if(index==1)refreshHistory();
            else if(index==2){refreshHealth();maybeReadHardwareHealth();}
            else if(index==0||index==3)refreshUsageAccess();
            else if(index==ABOUT_TAB)updates.onShown();
        }
    }
    @Override public Object onRetainNonConfigurationInstance(){
        return pendingDeletes.isEmpty()?null:new PendingUndo(pendingDeletes,undoDeadline);
    }
    @Override protected void onSaveInstanceState(Bundle state){state.putInt("tab",selectedTab);state.putStringArrayList("pins",new ArrayList<>(pins.snapshot()));state.putString("session_group",selectedGroup);state.putString("export_group",exportGroup);state.putStringArrayList("expanded_groups",new ArrayList<>(expandedGroups));super.onSaveInstanceState(state);}
    private LinearLayout metricRow(){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBaselineAligned(false);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);
        content.addView(row,lp);return row;
    }
    private TextView metricCaption(String label){
        TextView caption=text(label,10,muted);
        caption.setAllCaps(true);
        caption.setLetterSpacing(.035f);
        caption.setTypeface(Typeface.DEFAULT_BOLD);
        return caption;
    }
    private TextView metricTile(LinearLayout row,int iconRes,String label,boolean last){
        return metricTile(row,iconRes,text(label,12,muted),last);
    }
    private TextView metricTile(LinearLayout row,int iconRes,TextView labelView,boolean last){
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
        header.addView(labelView,new LinearLayout.LayoutParams(0,-2,1));
        tile.addView(header);
        TextView value=text("—",21,fg);value.setTypeface(null,Typeface.BOLD);
        value.setFontFeatureSettings("tnum");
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
        boolean live=active && selectedTab==0;
        if(live==observing)return;
        observing=live;
        if(live){
            monitorCapacity.reset();
            currentGraph.reset(android.os.SystemClock.elapsedRealtime());
            engine.attach(observer);
        }else engine.detach(observer);
    }
    private final Runnable recordingChanged=()->{
        syncMonitoring();
        if(active&&selectedTab==1)refreshHistory();
    };
    private void syncMonitoring(){
        monitoring.removeCallbacks(recordingChanged);
        monitoring.display(engine.isRecording());
        monitoring.setEnabled(true);
        renderUsage(engine.dashboard());
        if(!engine.isRecording()){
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
        if(signatureLogo!=null)signatureLogo.setResumed(true);
        active=true;
        syncHardwareHealth();
        engine.observeRecording(recordingChanged);
        syncMonitoring();
        updateLiveReadings();
        if(selectedTab==1)refreshHistory();
        else if(selectedTab==2){refreshHealth();maybeReadHardwareHealth();}
        refreshUsageAccess();
        if(selectedTab==ABOUT_TAB)updates.onShown();
        if(startAfterPermission){startAfterPermission=false;changeMonitoring(true);}
        if(tileStart){tileStart=false;showTab(0,false);if(!engine.isRecording())confirmTileStart();}
    }
    @Override protected void onPause(){
        if(signatureLogo!=null)signatureLogo.setResumed(false);
        active=false;
        healthGeneration++;
        historyGeneration++;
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
    private void chooseExportScope(int code){
        if(selectedGroup.isEmpty()){pickArchive(code);return;}
        String group=selectedGroup;
        new MinimalStyle.Builder(this).setTitle("Export sessions")
                .setItems(new String[]{groupTitle(group),"All sessions"},(d,i)->{
                    if(i==1){pickArchive(code);return;}
                    pickArchive(code,group,groupTitle(group));
                }).setNegativeButton("Cancel",null).show();
    }
    private void pickArchive(int code){pickArchive(code,"","sessions");}
    private void pickArchive(int code,String group,String title){
        if(archiveBusy)return;
        if(!pendingDeletes.isEmpty()){
            showMessage("Wait for deletion to finish or tap Undo first.");
            return;
        }
        Intent intent=new Intent(code==RESTORE_JSON?Intent.ACTION_OPEN_DOCUMENT:Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(code==EXPORT_CSV?"text/csv":code==RESTORE_JSON?"*/*":"application/json");
        // Persist only the scope. Large lists of UIDs can overflow the activity state bundle.
        exportGroup=group;
        if(code!=RESTORE_JSON)intent.putExtra(Intent.EXTRA_TITLE,"ION-"+title.replaceAll("[^a-zA-Z0-9 _-]","_")+(code==EXPORT_CSV?".csv":".json"));
        try{startActivityForResult(intent,code);}
        catch(RuntimeException e){exportGroup=null;showMessage(getString(R.string.archive_picker_failed));}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=EXPORT_CSV&&request!=BACKUP_JSON&&request!=RESTORE_JSON)return;
        String group=exportGroup;exportGroup=null;
        if(result!=RESULT_OK||data==null||data.getData()==null||archiveBusy)return;
        if(group==null){showMessage("Choose the export or import again.");return;}
        archiveBusy=true;
        engine.archiveGroup(data.getData(),request==RESTORE_JSON,request==EXPORT_CSV,group,message->{
            archiveBusy=false;
            if(!isFinishing()&&!isDestroyed()){showMessage(message);if(active){refreshHistory();if(selectedTab==2)refreshHealth();}}
        });
    }
    private static String display(String version){
        if(version==null || version.isEmpty())return "Unknown";
        return version.startsWith("v") || version.startsWith("V")?version:"v"+version;
    }
    private static final String PROJECT="https://github.com/Klod9s/ION";
    private Updates updates;

    private void openLink(String url){
        try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)));}
        catch(RuntimeException unavailable){showMessage("No app could open this link.");}
    }
    private Button link(String label,String url){
        Button b=button(label);
        b.setOnClickListener(v->openLink(url));
        return b;
    }
    private void pairButtons(LinearLayout card,Button left,Button right){
        LinearLayout row=new LinearLayout(this);
        row.setBaselineAligned(false);
        LinearLayout.LayoutParams first=new LinearLayout.LayoutParams(0,-1,1);
        first.setMarginEnd(dp(8));
        row.addView(left,first);
        row.addView(right,new LinearLayout.LayoutParams(0,-1,1));
        row.setPadding(0,dp(8),0,0);
        card.addView(row);
    }
    private TextView sectionTitle(String label){
        TextView title=aboutTitle(label.toUpperCase(Locale.ROOT),13);
        title.setTextColor(MinimalStyle.SECTION_INK);
        android.graphics.Path path=new android.graphics.Path();
        path.moveTo(3,0);path.lineTo(10,0);path.lineTo(7,12);path.lineTo(0,12);path.close();
        android.graphics.drawable.ShapeDrawable mark=new android.graphics.drawable.ShapeDrawable(
                new android.graphics.drawable.shapes.PathShape(path,10,12));
        mark.getPaint().setColor(accent);
        mark.setBounds(0,0,dp(10),dp(12));
        title.setCompoundDrawablesRelative(mark,null,null,null);
        title.setCompoundDrawablePadding(dp(8));
        return title;
    }
    private TextView aboutTitle(String label,int size){
        TextView t=text(label,size,fg);
        t.setTypeface(null,Typeface.BOLD);
        return t;
    }
    private LinearLayout aboutCard(){
        LinearLayout card=panel(null);
        card.setPadding(dp(16),dp(16),dp(16),dp(16));
        ((LinearLayout.LayoutParams)card.getLayoutParams()).topMargin=dp(14);
        return card;
    }
    private int aboutSecondary(){
        return signature?muted:0xff919eaf;
    }
    private void styleSwitch(android.widget.Switch toggle){
        int[][] states={{android.R.attr.state_checked},{}};
        GradientDrawable track=MinimalStyle.solid(this,palette.line,0,10);
        track.setSize(dp(36),dp(20));
        GradientDrawable thumb=MinimalStyle.solid(this,muted,0,8);
        thumb.setSize(dp(16),dp(16));
        toggle.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        toggle.setShowText(false);
        toggle.setSplitTrack(false);
        toggle.setSwitchMinWidth(dp(36));
        toggle.setSwitchPadding(dp(8));
        toggle.setPaddingRelative(0,dp(1),dp(2),dp(1));
        toggle.setSingleLine(false);
        toggle.setTrackDrawable(track);
        toggle.setThumbDrawable(new android.graphics.drawable.InsetDrawable(thumb,dp(2)));
        toggle.setTrackTintList(new ColorStateList(states,new int[]{signature?0xff655f36:MinimalStyle.requestedLight(this)?0xff858585:0xff838383,palette.line}));
        toggle.setThumbTintList(new ColorStateList(states,new int[]{accent,muted}));
    }
    private TextView aboutCopy(String message){
        TextView copy=text(message,12,aboutSecondary());
        copy.setLineSpacing(dp(2),1f);
        copy.setPadding(0,dp(8),0,dp(12));
        return copy;
    }
    private Button aboutAction(Button b,int height){
        b.setTypeface(null,Typeface.BOLD);
        b.setLetterSpacing(.025f);
        if(signature)b.setBackground(MinimalStyle.ripple(this,
                MinimalStyle.solid(this,Color.TRANSPARENT,0xff504d41,50),50));
        b.setMinHeight(dp(height));
        b.setMinimumHeight(dp(height));
        ((LinearLayout.LayoutParams)b.getLayoutParams()).topMargin=0;
        return b;
    }
    private LinearLayout aboutField(LinearLayout row,String label,String value,boolean framed){
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        if(framed){
            box.setBackground(MinimalStyle.solid(this,palette.surface,signature?0:palette.line,10));
            box.setPadding(dp(12),dp(10),dp(12),dp(10));
        }
        TextView caption=framed?aboutTitle(label,11):text(label,11,aboutSecondary());
        if(signature&&framed)caption.setTextColor(MinimalStyle.SECTION_INK);
        box.addView(caption);
        box.addView(aboutTitle(value,14));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);
        if(row.getChildCount()>0)lp.setMarginStart(dp(8));
        row.addView(box,lp);
        return box;
    }
    private void addAbout(){
        String version=null;
        try{version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}
        catch(PackageManager.NameNotFoundException ignored){}
        LinearLayout about=aboutCard();
        ((LinearLayout.LayoutParams)about.getLayoutParams()).topMargin=dp(12);
        LinearLayout title=new LinearLayout(this);
        title.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams titleParams=new LinearLayout.LayoutParams(0,-2,1);
        titleParams.setMarginEnd(dp(16));
        title.addView(signature?sectionTitle("ION BATTERY MONITOR"):aboutTitle("ION BATTERY MONITOR",12),titleParams);
        TextView badge=aboutTitle(display(version),10);
        badge.setSingleLine(true);
        badge.setTextColor(accent);
        badge.setBackground(MinimalStyle.solid(this,palette.surface,accent,50));
        badge.setPadding(dp(10),dp(4),dp(10),dp(4));
        title.addView(badge);
        about.addView(title);
        about.addView(aboutCopy("Track battery drain, charging speed and temperature in real time. Compare sessions, check battery health and see how much power your phone uses while the screen is off."));
        LinearLayout credits=new LinearLayout(this);
        credits.setBaselineAligned(false);
        aboutField(credits,"DEVELOPER","Klod9s",true);
        aboutField(credits,"LICENSE","GNU GPLv3",true);
        about.addView(credits);
        updates=new Updates(version);
        LinearLayout support=aboutCard();
        support.addView(signature?sectionTitle("SUPPORT DEVELOPMENT"):aboutTitle("SUPPORT DEVELOPMENT",13));
        support.addView(aboutCopy("ION is free, ad-free and open source. If it helps you understand your battery usage, consider supporting the project."));
        support.addView(aboutAction(link("BUY ME A COFFEE","https://buymeacoffee.com/klod9s"),46));
        pairButtons(support,aboutAction(link("GITHUB",PROJECT),44),aboutAction(link("REPORT ISSUE",PROJECT+"/issues/new"),44));
        LinearLayout details=aboutCard();
        details.addView(signature?sectionTitle("HOW METRICS WORK"):aboutTitle("HOW METRICS WORK",13));
        aboutMetric(details,"Current & Power","Positive current means the battery is charging. Negative current means it’s discharging. Power shows the same flow in watts.");
        aboutMetric(details,"Battery Drain","Compare screen-on and screen-off drain to see how quickly your battery runs down during a session.");
        aboutMetric(details,"Hourly Estimates","ION splits the battery level drop in proportion to the charge recorded in each screen state. Short sessions or significant gaps use battery capacity instead. A dash means there is too little data.");
        details.addView(new android.widget.Space(this),new LinearLayout.LayoutParams(-1,dp(12)));
        aboutRow(details,"Metric Calculation Guide","Power (W) = current (A) × voltage (V). Divide milliamps by 1,000 to get amps.\n\nA drop from 80% to 74% over two hours averages 3 percentage points per hour.");

        LinearLayout acknowledgments=aboutCard();
        acknowledgments.addView(signature?sectionTitle("CREDITS & ACKNOWLEDGMENTS"):aboutTitle("CREDITS & ACKNOWLEDGMENTS",13));
        acknowledgments.addView(aboutCopy("ION uses Android platform APIs for battery readings. The ION theme, current calibration and the update checker are adapted from Klod9s/ONYX."));
        aboutRow(acknowledgments,"Third-party notices","ION uses Android platform APIs. Libraries from the earlier experimental pairing client are excluded from this APK. The ION theme, current calibration and the update checker are adapted from Klod9s/ONYX under GNU GPLv3.");
    }
    private void aboutMetric(LinearLayout card,String title,String description){
        LinearLayout row=new LinearLayout(this);
        row.setPadding(0,dp(10),0,0);
        View dot=new View(this);
        dot.setBackground(MinimalStyle.solid(this,accent,0,4));
        LinearLayout.LayoutParams mark=new LinearLayout.LayoutParams(dp(7),dp(7));
        mark.topMargin=dp(7);
        mark.setMarginEnd(dp(10));
        row.addView(dot,mark);
        LinearLayout column=new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.addView(aboutTitle(title,14));
        TextView copy=aboutCopy(description);
        copy.setPadding(0,0,0,0);
        column.addView(copy);
        row.addView(column,new LinearLayout.LayoutParams(0,-2,1));
        card.addView(row);
    }
    private void aboutRow(LinearLayout card,String title,String message){
        divider(card);
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0,dp(12),0,dp(2));
        row.addView(text(title,14,fg),new LinearLayout.LayoutParams(0,-2,1));
        row.addView(text("›",20,aboutSecondary()));
        row.setFocusable(true);
        row.setOnClickListener(v->info(title,message));
        card.addView(row);
    }
    @Override protected void onDestroy(){
        undoBar.removeCallbacks(finishDelete);
        if(!isChangingConfigurations())commitDeletes();
        if(updates!=null)updates.destroy();
        super.onDestroy();
    }
    private final class Updates {
        private static final long CACHE_MS=6*3600000L,RETRY_MS=900000L;
        private static final String AUTO="auto";
        private final android.content.SharedPreferences prefs=getSharedPreferences("release_updates",MODE_PRIVATE);
        private final String installed,prefix;
        private final ReleaseVersion installedVersion;
        private final TextView heading=aboutTitle("App updates",15),status=text("",12,aboutSecondary()),notes=text("",12,aboutSecondary());
        private final LinearLayout availableBox;
        private final TextView available;
        private final Button check=button("Check for updates"),later=button("Later");
        private final LinearLayout actions=new LinearLayout(MainActivity.this);
        private ReleaseUpdateClient.Release update;
        private String error="";
        private Thread worker;
        private boolean checking,destroyed;

        Updates(String version){
            installed=version;
            installedVersion=ReleaseVersion.parse(version);
            prefix=display(version)+"_";
            LinearLayout card=aboutCard();
            card.setPadding(dp(16),dp(16),dp(16),dp(14));
            if(signature){
                LinearLayout updateTitle=new LinearLayout(MainActivity.this);
                updateTitle.setGravity(Gravity.CENTER_VERTICAL);
                ImageView icon=new ImageView(MainActivity.this);
                icon.setImageResource(R.drawable.ic_update_download);
                icon.setColorFilter(accent);
                icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                LinearLayout.LayoutParams iconParams=new LinearLayout.LayoutParams(dp(22),dp(22));
                iconParams.setMarginEnd(dp(10));
                updateTitle.addView(icon,iconParams);
                LinearLayout copy=new LinearLayout(MainActivity.this);
                copy.setOrientation(LinearLayout.VERTICAL);
                copy.addView(heading);
                status.setPadding(0,dp(4),0,0);
                copy.addView(status);
                updateTitle.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
                updateTitle.setPadding(0,0,0,dp(14));
                card.addView(updateTitle);
            }else{
                card.addView(heading);
                status.setPadding(0,dp(4),0,dp(14));
                card.addView(status);
            }
            LinearLayout versions=new LinearLayout(MainActivity.this);
            versions.setBaselineAligned(false);
            versions.setPadding(0,0,0,dp(12));
            aboutField(versions,"Installed",display(version),false);
            availableBox=aboutField(versions,"Available","",false);
            available=(TextView)availableBox.getChildAt(1);
            card.addView(versions);
            card.addView(notes);
            actions.setOrientation(LinearLayout.VERTICAL);
            Button view=button("View release");
            view.setOnClickListener(v->{if(update!=null)openLink(update.url());});
            later.setOnClickListener(v->{
                if(update==null)return;
                if(dismissed())prefs.edit().remove(prefix+"dismissed").apply();
                else prefs.edit().putString(prefix+"dismissed",update.tag).apply();
                render();
            });
            pairButtons(actions,aboutAction(later,42),aboutAction(view,42));
            if(signature){
                available.setTextColor(accent);
                view.setTextColor(palette.onAccent);
                view.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x30000000),
                        MinimalStyle.solid(MainActivity.this,accent,0,50),null));
            }
            card.addView(actions);
            android.widget.Switch auto=new android.widget.Switch(MainActivity.this);
            auto.setText("Automatically check for updates");
            auto.setTextColor(fg);
            auto.setTextSize(13);
            styleSwitch(auto);
            auto.setMinHeight(dp(36));
            auto.setMinimumHeight(dp(36));
            auto.setChecked(prefs.getBoolean(AUTO,false));
            auto.setOnCheckedChangeListener((v,on)->{
                prefs.edit().putBoolean(AUTO,on).apply();
                if(on)check(false);
            });
            card.addView(auto);
            check.setOnClickListener(v->check(true));
            TextView explanation=text("Checks when About is opened, at most every 6 hours after a successful check. No background checks.",11,aboutSecondary());
            explanation.setPadding(0,dp(2),0,dp(10));
            card.addView(explanation);
            card.addView(aboutAction(check,42));
            String tag=prefs.getString(prefix+"tag","");
            if(ReleaseVersion.eligible(tag,false,version))
                update=new ReleaseUpdateClient.Release(tag,prefs.getString(prefix+"notes",""));
            render();
        }
        private boolean dismissed(){
            return update!=null && update.tag.equals(prefs.getString(prefix+"dismissed",""));
        }
        private void render(){
            String message=installedVersion==null?"Installed version unavailable."
                    :prefs.getLong(prefix+"success",0)>0?"You're up to date as of the last check.":"Check GitHub for a newer version.";
            heading.setText(update==null?"App updates":"Update available");
            availableBox.setVisibility(update==null?View.INVISIBLE:View.VISIBLE);
            available.setText(update==null?"":display(update.tag));
            if(update!=null)message="A newer version of ION is available.";
            if(checking)message="Checking GitHub…";
            else if(!error.isEmpty())message=error;
            status.setText(message);
            notes.setText(update==null?"":update.notes);
            notes.setVisibility(update==null||dismissed()?View.GONE:View.VISIBLE);
            actions.setVisibility(update==null?View.GONE:View.VISIBLE);
            later.setText(dismissed()?"What's new":"Later");
            check.setEnabled(!checking && installedVersion!=null);
            check.setText(checking?"Checking…":"Check for updates");
        }
        private boolean recent(long timestamp, long now, long duration) {
            return timestamp > 0 && now >= timestamp && now - timestamp < duration;
        }

        void onShown() {
            if (prefs.getBoolean(AUTO, false)) check(false);
        }

        private void check(boolean manual) {
            if (destroyed || checking || installedVersion == null) return;
            long now = System.currentTimeMillis();
            if (!manual && (recent(prefs.getLong(prefix + "success", 0), now, CACHE_MS)
                    || recent(prefs.getLong(prefix + "attempt", 0), now, RETRY_MS))) return;
            prefs.edit().putLong(prefix + "attempt", now).apply();
            checking = true;
            error = "";
            render();
            worker = new Thread(() -> {
                ReleaseUpdateClient.Release result = null;
                boolean ok = false;
                try {
                    result = ReleaseUpdateClient.fetch(installed);
                    ok = true;
                } catch (Exception ignored) {}
                final ReleaseUpdateClient.Release fetched = result;
                final boolean success = ok;
                MainActivity.this.runOnUiThread(() -> {
                    if (destroyed || MainActivity.this.isDestroyed() || MainActivity.this.isFinishing()) return;
                    checking = false;
                    worker = null;
                    if (success) {
                        update = fetched;
                        android.content.SharedPreferences.Editor edit = prefs.edit().putLong(prefix + "success", System.currentTimeMillis());
                        if (fetched == null) edit.remove(prefix + "tag").remove(prefix + "notes");
                        else edit.putString(prefix + "tag", fetched.tag).putString(prefix + "notes", fetched.notes);
                        edit.apply();
                    } else {
                        error = "Couldn't check GitHub. Check your connection and try again.";
                    }
                    render();
                });
            }, "IonReleaseCheck");
            worker.start();
        }

        void destroy() {
            destroyed = true;
            if (worker != null) worker.interrupt();
        }
    }


    private void showMessage(String message){
        android.widget.Toast.makeText(this,message,android.widget.Toast.LENGTH_LONG).show();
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
        ScrollView scroll=new ScrollView(this);
        LinearLayout fields=new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(dp(20),dp(8),dp(20),dp(8));
        scroll.addView(fields);
        AlertControl high=new AlertControl(fields,R.string.alert_high_hint,"%",50,100,80,prefs.getInt("high",0));
        TextView alarmHint=text(getString(R.string.charge_alarm_hint),12,muted);
        alarmHint.setPadding(0,0,0,dp(12));
        fields.addView(alarmHint);
        divider(fields);
        AlertControl low=new AlertControl(fields,R.string.alert_low_hint,"%",5,40,20,prefs.getInt("low",0));
        divider(fields);
        AlertControl hot=new AlertControl(fields,R.string.alert_hot_hint," °C",35,60,45,prefs.getInt("hot",0));
        divider(fields);
        android.widget.Switch drain=new android.widget.Switch(this);
        drain.setText(R.string.drain_title);
        drain.setTextColor(fg);
        drain.setTextSize(14);
        drain.setSwitchPadding(dp(8));
        drain.setMinHeight(dp(48));
        styleSwitch(drain);
        boolean wasEnabled=prefs.getBoolean("drain",false);
        drain.setChecked(wasEnabled);
        fields.addView(drain);
        fields.addView(text(getString(R.string.drain_hint),12,muted));
        TextView learned=text("",13,accent);
        learned.setPadding(0,dp(8),0,dp(8));
        fields.addView(learned);
        engine.drainHistory((on,off)->{
            if(!isFinishing()&&!isDestroyed())
                learned.setText(getString(R.string.drain_history,on,off));
        });
        new MinimalStyle.Builder(this).setTitle(R.string.alerts_title).setView(scroll)
                .setPositiveButton("Save",(d,w)->{
                    int target=high.value();
                    boolean changed=target!=prefs.getInt("high",0);
                    prefs.edit().putInt("high",target).putInt("low",low.value()).putInt("hot",hot.value())
                            .putBoolean("drain",drain.isChecked()).apply();
                    if(wasEnabled!=drain.isChecked())engine.drainSettingChanged();
                    if(changed)engine.chargeTargetChanged(target);
                })
                .setNegativeButton(android.R.string.cancel,null).show();
    }

    final class AlertControl {
        final android.widget.Switch toggle=new android.widget.Switch(MainActivity.this);
        final android.widget.SeekBar slider=new android.widget.SeekBar(MainActivity.this);
        final android.widget.ImageButton down,up;
        final TextView label=text("",16,fg);
        final String unit,thresholdFormat;

        AlertControl(LinearLayout parent,int title,String unit,int min,int max,int initial,int saved){
            this.unit=unit;
            thresholdFormat=title==R.string.alert_low_hint?"≤ %d%s":"≥ %d%s";
            String name=getString(title);
            toggle.setText(name);
            toggle.setTextColor(fg);
            toggle.setTextSize(14);
            toggle.setSwitchPadding(dp(8));
            toggle.setMinHeight(dp(48));
            toggle.setChecked(saved>=min&&saved<=max);
            parent.addView(toggle);
            slider.setMin(min);
            slider.setMax(max);
            slider.setProgress(toggle.isChecked()?saved:initial);
            slider.setKeyProgressIncrement(1);
            slider.setContentDescription(name);
            slider.setMinimumHeight(dp(48));
            LinearLayout row=new LinearLayout(MainActivity.this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            down=sessionIcon(R.drawable.ic_setting_chevron,"Decrease "+name,v->slider.incrementProgressBy(-1));
            up=sessionIcon(R.drawable.ic_setting_chevron,"Increase "+name,v->slider.incrementProgressBy(1));
            up.setRotation(180);
            row.addView(down,new LinearLayout.LayoutParams(dp(48),dp(48)));
            row.addView(slider,new LinearLayout.LayoutParams(0,dp(48),1));
            row.addView(up,new LinearLayout.LayoutParams(dp(48),dp(48)));
            label.setGravity(Gravity.CENTER);
            label.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            parent.addView(label);
            parent.addView(row);
            toggle.setOnCheckedChangeListener((button,checked)->refresh());
            slider.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener(){
                public void onProgressChanged(android.widget.SeekBar bar,int progress,boolean user){refresh();}
                public void onStartTrackingTouch(android.widget.SeekBar bar){}
                public void onStopTrackingTouch(android.widget.SeekBar bar){}
            });
            refresh();
        }
        int value(){return toggle.isChecked()?slider.getProgress():0;}
        void refresh(){
            boolean on=toggle.isChecked();
            slider.setEnabled(on);
            down.setEnabled(on&&value()>slider.getMin());
            up.setEnabled(on&&value()<slider.getMax());
            down.setAlpha(down.isEnabled()?1f:.3f);
            up.setAlpha(up.isEnabled()?1f:.3f);
            label.setText(on?String.format(Locale.getDefault(),thresholdFormat,value(),unit):getString(R.string.alert_off));
            label.setTextColor(on?fg:muted);
        }
    }
    private boolean needsBatterySetup(){
        android.os.PowerManager power=getSystemService(android.os.PowerManager.class);
        if(power!=null&&!power.isIgnoringBatteryOptimizations(getPackageName()))return true;
        if(Build.VERSION.SDK_INT>=28){
            android.app.ActivityManager manager=getSystemService(android.app.ActivityManager.class);
            return manager!=null&&manager.isBackgroundRestricted();
        }
        return false;
    }
    private void refreshUsageAccess() {
        boolean granted=UsageHistory.allowed(this);
        usageButton.setText(granted?R.string.usage_refresh:R.string.usage_grant);
        access.setVisibility(granted?View.VISIBLE:View.GONE);
        setupBanner.update(needsBatterySetup(),!granted);
        restoreReminders.setVisibility(setupBanner.hasDismissals()?View.VISIBLE:View.GONE);
    }
    private void openBackgroundSettings(){
        try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName())));}
        catch(RuntimeException unavailable){showMessage("Open Android Settings → Apps → ION → Battery.");}
    }
    private void openUsageSettings() {
        try { startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); }
        catch (RuntimeException e) { showMessage(getString(R.string.usage_unavailable)); }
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
    private void syncHardwareHealth(){
        if(hardwareFull==null)return;
        HardwareHealth readings=HardwareHealth.current(this);
        CellCapacity cells=HardwareHealth.cells(this);
        hardwareFull.setText(fmt(cells.full(readings.full,readings.design),"%.0f mAh"));
        hardwareHealth.setText(fmt(readings.retention,"%.1f%%"));
        int design=cells.designMah;
        designValue.setText(design>0?fmt(design,"%.0f mAh"):HardwareHealth.detectionPending()?"Checking…":"Tap to enter");
        double cycles=publicCycles>=0?publicCycles:readings.cycles;
        changedText(cycleText,fmt(cycles,"%.0f"));
        cycleText.setContentDescription(Double.isFinite(cycles)?getString(R.string.cycle_count,(int)cycles):getString(R.string.cycle_unavailable));
        hardwareFull.setContentDescription("Full capacity: "+hardwareFull.getText()+(AccessMode.root(this)?"":"; Root required"));
        hardwareHealth.setContentDescription("Hardware health: "+hardwareHealth.getText()+(AccessMode.root(this)?"":"; Root required"));
    }
    private void maybeReadHardwareHealth(){
        if(!AccessMode.root(this)||hardwareAttempted||hardwarePending)return;
        hardwareAttempted=true;
        if(!RootSnapshots.hardwareFresh())refreshHardwareHealth();
    }
    private void refreshHardwareHealth(){
        if(hardwarePending||!AccessMode.root(this))return;
        hardwareAttempted=true;hardwarePending=true;
        java.lang.ref.WeakReference<MainActivity> ref=new java.lang.ref.WeakReference<>(this);
        RootSnapshots.readHardware(this,result->{
            MainActivity screen=ref.get();
            if(screen==null||screen.isDestroyed()||screen.isFinishing())return;
            screen.hardwarePending=false;screen.syncHardwareHealth();
            if(screen.active&&screen.selectedTab==2&&result.report!=null&&AccessMode.root(screen))screen.refreshHealth();
            if(result.error!=null&&screen.active&&screen.selectedTab==2&&AccessMode.root(screen))screen.showMessage(result.error);
        });
    }
    private void refreshHealth(){
        int generation=++healthGeneration;
        int design=HardwareHealth.designFor(this);
        syncHardwareHealth();
        engine.health(design,(result,cycles)->{
            if(!active||generation!=healthGeneration)return;
            publicCycles=cycles;syncHardwareHealth();
            CellCapacity cells=HardwareHealth.cells(this);
            int factor=result==null?cells.counterFactor:cells.factorFor(result.median);
            renderHealth(result==null?null:result.forDisplay(cells.designMah,factor));
            if(cells.series){
                String note=factor==2?"Dual-cell · equivalent capacity":"Dual-cell · original readings";
                healthText.append("\n"+note);
            }
        });
    }
    private HealthReport displayedHealth;
    private String healthExplanation(){
        HealthReport r=displayedHealth;
        String difference=r!=null && r.count>1 ? String.format(Locale.getDefault(),
                "\n\nYour highest and lowest estimates differ by %,.0f mAh. That’s %.1f%% of your estimated capacity. This shows how closely the readings agree, not how much capacity you’ve lost.",
                r.max-r.min,r.spreadPercent()) : "";
        return "Battery health compares your estimated capacity with the battery’s original design capacity."
                +"\n\nION uses up to 20 recent charges. Each must add at least 20 percentage points over at least 10 minutes with reliable readings. ION sorts the estimates and takes the middle value, averaging the middle two if needed."
                +difference
                +"\n\nAfter three charges, confidence is moderate if the estimates differ by 10% or less, and high after five. Larger differences mean low confidence."
                +"\n\nION checks the battery driver and Android power profile for design capacity. A manual value overrides automatic detection. Full capacity and hardware health require supported drivers and Root. Charge cycles use Android’s reading first, then the hardware reading.";
    }
    private void renderHealth(HealthReport report){
        displayedHealth=report;
        retentionValue.setText(report==null?"—":fmt(report.retention,"%.1f%%"));
        capacityEstimate.setText(report==null?"—":fmt(report.median,"%.0f mAh"));
        confidenceValue.setText(report==null?"—":fmt(report.count,"%.0f"));
        boolean showRange=report!=null&&report.count>1;
        rangeValue.setVisibility(showRange?View.VISIBLE:View.GONE);
        if(showRange)rangeValue.setText(Math.round(report.min)==Math.round(report.max)
                ?String.format(Locale.getDefault(),"All estimates were about %,.0f mAh.",report.median)
                :String.format(Locale.getDefault(),"Estimates ranged from %,.0f to %,.0f mAh.",report.min,report.max));
        if(report==null)healthText.setText(R.string.health_unavailable);
        else if(report.count==0)healthText.setText(R.string.health_need_charge);
        else{
            String evidence="Capacity confidence · "+report.confidenceBand();
            if(report.count<3)evidence+="\nConfidence is available after 3 qualifying charges.";
            healthText.setText(report.designMah<=0?getString(R.string.health_need_design,evidence):evidence);
        }
        while(capacityHistory.getChildCount()>1)capacityHistory.removeViewAt(capacityHistory.getChildCount()-1);
        boolean hasEstimates=report!=null&&report.count>0;
        capacityHistory.setVisibility(hasEstimates?View.VISIBLE:View.GONE);
        if(!hasEstimates)return;
        if(report.count>=2){
            double[] order=new double[report.count],values=new double[report.count];
            for(int i=0;i<report.count;i++){order[i]=i;values[i]=report.estimate(report.count-1-i);}
            capacityHistory.addView(text("Capacity trend · mAh",13,muted));
            capacityHistory.addView(new ObservationGraph(this,order,values,0,report.count-1,"mAh","Oldest to newest",true),new LinearLayout.LayoutParams(-1,dp(132)));
        }
        if(report.count>=3&&report.designMah>0&&Double.isFinite(report.retention)&&report.retention<=100){
            capacityHistory.addView(text(fmt(100-report.retention,"Estimated wear  %.1f%%"),14,fg));
        }
        if(Double.isFinite(report.capacityChange())){
            capacityHistory.addView(text(fmt(report.capacityChange(),"Median capacity change  %+.1f%%"),14,fg));
            capacityHistory.addView(text("Latest five qualifying charges compared with the previous five. Temperature and charging conditions can affect the result.",12,muted));
        }
        capacityHistory.addView(text("Confidence reflects how closely readings agree. A consistent estimate can still differ from actual capacity.",12,muted));
        for(int i=0;i<report.count;i++){
            LinearLayout row=new LinearLayout(this);row.setPadding(0,dp(8),0,dp(8));
            String date=java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT)
                    .format(new java.util.Date(report.date(i)));
            row.addView(text(date,13,muted),new LinearLayout.LayoutParams(0,-2,1));
            row.addView(text(fmt(report.estimate(i),"%.0f mAh"),14,fg));capacityHistory.addView(row);
        }
    }
    private void addLogoMotionSwitch(){
        SharedPreferences prefs=getSharedPreferences(MinimalStyle.PREF,MODE_PRIVATE);
        android.widget.Switch motion=new android.widget.Switch(this);
        motion.setId(R.id.ion_logo_motion);
        motion.setText("Animate logo");
        motion.setTextColor(fg);
        motion.setTextSize(14);
        styleSwitch(motion);
        motion.setMinHeight(dp(48));
        motion.setChecked(prefs.getBoolean(MinimalStyle.LOGO_MOTION,true));
        signatureLogo.setMotionEnabled(motion.isChecked());
        motion.setOnCheckedChangeListener((button,enabled)->{
            signatureLogo.setMotionEnabled(enabled);
            prefs.edit().putBoolean(MinimalStyle.LOGO_MOTION,enabled).apply();
        });
        settingsCard.addView(motion,new LinearLayout.LayoutParams(-1,-2));
    }
    private void addThemePicker(){
        int[] modes={MinimalStyle.SIGNATURE,MinimalStyle.LIGHT,MinimalStyle.DARK};
        String[] labels={"ION","Light","Dark"};
        int selected=MinimalStyle.choice(this);
        LinearLayout strip=new LinearLayout(this);
        strip.setId(R.id.ion_theme_picker);
        strip.setBaselineAligned(false);
        strip.setPadding(dp(3),dp(3),dp(3),dp(3));
        int base=signature?0xff20201e:palette.selection;
        strip.setBackground(MinimalStyle.solid(this,base,0,signature?24:6));
        for(int i=0;i<modes.length;i++){
            int choice=modes[i];
            boolean checked=selected==choice;
            int radius=signature?21:6;
            TextView option=aboutTitle(labels[i],13);
            option.setMinHeight(dp(42));
            option.setPadding(dp(3),dp(6),dp(3),dp(6));
            option.setGravity(Gravity.CENTER);
            option.setSelected(checked);
            option.setFocusable(true);
            option.setBackground(MinimalStyle.ripple(this,MinimalStyle.solid(this,
                    checked?(signature?palette.selection:palette.surface):base,checked?accent:0,radius),radius));
            option.setOnClickListener(v->{
                if(checked)return;
                getSharedPreferences(MinimalStyle.PREF,MODE_PRIVATE).edit().putInt(MinimalStyle.KEY,choice).apply();
                recreate();
            });
            strip.addView(option,new LinearLayout.LayoutParams(0,-1,1));
        }
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
        params.setMargins(0,dp(10),0,dp(12));
        settingsCard.addView(strip,params);
    }
    private Button setting(String title,int icon,View.OnClickListener help){
        divider(settingsCard);
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        Button action=button(title);
        styleSettingRow(action,icon,false);
        row.addView(action,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(sessionIcon(R.drawable.ic_setting_info,title+" information",help),
                new LinearLayout.LayoutParams(dp(48),dp(48)));
        settingsCard.addView(row);
        return action;
    }
    private void info(String title,String message){
        new MinimalStyle.Builder(this).setTitle(title).setMessage(message)
                .setPositiveButton(android.R.string.ok,null).show();
    }
    private void showUnitInfo(){
        String message="Automatic checks current against voltage, battery level and changes in remaining charge. Current and power are provisional during this check. Keep Monitor open for at least 10 seconds. Fast charging may need a rise in battery level to confirm the unit. Near full, ambiguous readings can stay blank. You can also choose the unit manually.";
        BatterySnapshot s=lastSnapshot;
        if(s!=null){
            String unavailable=getString(R.string.sensor_unavailable);
            String raw=CurrentCalibration.valid(s.rawCurrent)?Long.toString(s.rawCurrent):unavailable;
            String counter=s.chargeUah==CurrentCalibration.MISSING?unavailable:getString(R.string.charge_counter_value,s.chargeUah);
            message+="\n\nLast reading\n"+getString(R.string.battery_diagnostics,raw,counter,s.calibration);
        }
        info("Current unit",message);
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
            if(rows!=null){java.util.Set<String> available=new java.util.HashSet<>();for(SessionEntry e:rows)if(!"Recording".equals(e.summary.state))available.add(e.summary.uid);pins.retain(available);}
            if(rows==null){history.removeAllViews();updatePins();groupPicker.setText("Session groups");sessionCount.setText("—");history.addView(text("History unavailable",13,muted));return;}
            renderHistoryCards();
        });
    }
    private void renderHistoryCards(){
            List<SessionEntry> all=visibleHistory();
            if(!selectedGroup.isEmpty()&&!selectedGroup.startsWith("@")&&pendingDeletes.isEmpty()&&!customGroups().contains(selectedGroup))selectedGroup="";
            List<SessionEntry> rows=new ArrayList<>();
            for(SessionEntry entry:all)if(matchesGroup(entry,selectedGroup))rows.add(entry);
            groupPicker.setText((selectedGroup.isEmpty()?"All":groupTitle(selectedGroup))+"  ·  "+rows.size());
            history.removeAllViews();updatePins();
            if(rows.isEmpty()){
                sessionCount.setText("0 SAVED");
                TextView empty=text(selectedGroup.isEmpty()?"Turn on monitoring to see sessions here.":"No sessions in this group.",14,muted);
                empty.setPadding(dp(16),dp(18),dp(16),dp(18));
                empty.setBackground(MinimalStyle.card(this));
                LinearLayout.LayoutParams emptyParams=new LinearLayout.LayoutParams(-1,-2);
                emptyParams.topMargin=dp(8);
                history.addView(empty,emptyParams);
                return;
            }
            int saved=0;
            for(SessionEntry entry:rows)if(!"Recording".equals(entry.summary.state))saved++;
            sessionCount.setText(saved+" SAVED");
            if(selectedGroup.isEmpty()&&!customGroups().isEmpty()){
                renderGroupSections(rows);
            }else{
                for(int i=0;i<Math.min(rows.size(),visibleSessions);i++)addSessionCard(rows.get(i));
                appendMore(rows);
            }
    }
    private void renderGroupSections(List<SessionEntry> rows){
        java.util.Map<String,List<SessionEntry>> sections=new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for(SessionEntry e:rows)sections.computeIfAbsent(customGroup(e.summary.uid),k->new ArrayList<>()).add(e);
        int remaining=visibleSessions;
        boolean more=false;
        List<String> order=new ArrayList<>(sections.keySet());if(order.remove(""))order.add("");
        for(String key:order){
            List<SessionEntry> items=sections.get(key);
            boolean open=key.isEmpty()?!expandedGroups.contains(""):expandedGroups.contains(key);
            LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);header.setFocusable(true);
            header.setPadding(dp(16),dp(10),dp(12),dp(10));header.setMinimumHeight(dp(56));
            header.setBackground(MinimalStyle.ripple(this,MinimalStyle.card(this),6));
            TextView name=text(key.isEmpty()?"Ungrouped":key,14,accent);name.setTypeface(null,Typeface.BOLD);
            name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if(signature){
                name.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_section_mark,0,0,0);
                name.setCompoundDrawablePadding(dp(8));
                name.setCompoundDrawableTintList(ColorStateList.valueOf(accent));
            }
            header.addView(name,new LinearLayout.LayoutParams(0,-2,1));
            TextView total=text(String.valueOf(items.size()),12,muted);total.setPadding(dp(8),0,dp(8),0);header.addView(total);
            ImageView chevron=new ImageView(this);chevron.setImageResource(R.drawable.ic_setting_chevron);chevron.setColorFilter(muted);
            chevron.setRotation(open?0:-90);header.addView(chevron,new LinearLayout.LayoutParams(dp(32),dp(20)));
            header.setContentDescription((open?"Collapse ":"Expand ")+name.getText()+", "+items.size()+" sessions");
            header.setOnClickListener(v->{if(!expandedGroups.remove(key))expandedGroups.add(key);renderHistoryCards();});
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);params.topMargin=dp(8);history.addView(header,params);
            if(open){
                int count=Math.min(Math.max(1,remaining),items.size());
                for(int i=0;i<count;i++)addSessionCard(items.get(i),true);
                remaining=Math.max(0,remaining-count);more|=count<items.size();
            }
        }
        if(more){Button button=button("Show older sessions");button.setOnClickListener(v->{visibleSessions+=PAGE_SIZE;renderHistoryCards();});history.addView(button);}
    }
    private void appendMore(List<SessionEntry> rows){
        if(visibleSessions>=rows.size())return;
        Button more=button("Show older sessions");
        more.setOnClickListener(v->{
            history.removeView(more);
            int start=visibleSessions;
            visibleSessions+=PAGE_SIZE;
            for(int i=start;i<Math.min(visibleSessions,rows.size());i++)addSessionCard(rows.get(i));
            appendMore(rows);
        });
        history.addView(more);
    }
    private void addSessionCard(SessionEntry entry){
        addSessionCard(entry,false);
    }
    private void addSessionCard(SessionEntry entry,boolean nested){
        SessionSummary summary=entry.summary;
        LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(MinimalStyle.ripple(this,MinimalStyle.card(this),6));
        card.setPadding(dp(18),dp(4),dp(8),dp(10));
        LinearLayout title=new LinearLayout(this);title.setGravity(android.view.Gravity.CENTER_VERTICAL);
        java.util.Date when=new java.util.Date(summary.start);
        String date=java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(when);
        String time=java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(when);
        TextView heading=aboutTitle(date+"  ·  "+time,15);
        if(signature){
            android.text.SpannableString line=new android.text.SpannableString(heading.getText());
            line.setSpan(new android.text.style.ForegroundColorSpan(accent),line.length()-time.length(),line.length(),0);
            heading.setText(line);
        }
        title.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        String pinBadge=pins.badge(summary.uid);
        boolean pinned=pinBadge!=null;
        int pinFill="A".equals(pinBadge)?accent:compareColor();
        int pinInk=signature?fg:palette.bg;
        if(pinned){
            title.setMinimumHeight(dp(44));
            if(!signature){heading.setText(date+"  ·  "+time);heading.setTextColor(pinInk);}
            TextView badge=aboutTitle(pinBadge,14);
            badge.setTextColor(signature?palette.bg:pinFill);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(MinimalStyle.solid(this,signature?pinFill:pinInk,0,8));
            LinearLayout.LayoutParams badgeParams=new LinearLayout.LayoutParams(dp(26),dp(26));
            badgeParams.rightMargin=dp(7);
            title.addView(badge,badgeParams);
            card.setBackground(signature?new SignatureSurface(dp(16),1.5f*getResources().getDisplayMetrics().density,false,false,pinFill)
                    :MinimalStyle.solid(this,pinFill,pinFill,6));
            card.setPadding(dp(18),dp(4),dp(8),dp(10));
        }else if(pins.size()>0){
            title.setMinimumHeight(dp(44));
        }else if(signature){
            title.addView(sessionHeaderIcon(R.drawable.ic_session_more,"Session options",v->cardMenu(v,entry)));
        }else{
            TextView more=aboutTitle("More",12);
            more.setTextColor(muted);
            more.setGravity(Gravity.CENTER);
            more.setPadding(dp(8),0,dp(8),0);
            more.setFocusable(true);
            more.setOnClickListener(v->cardMenu(v,entry));
            title.addView(more,new LinearLayout.LayoutParams(-2,dp(44)));
        }
        card.addView(title);
        int secondary=pinned&&!signature?pinInk:muted;
        LinearLayout stats=new LinearLayout(this);
        stats.setGravity(Gravity.CENTER_VERTICAL);
        stats.setPadding(0,0,dp(10),0);
        TextView levels=text(entry.levels,16,pinned?pinInk:fg);
        levels.setTypeface(Typeface.DEFAULT_BOLD);
        levels.setFontFeatureSettings("tnum");
        stats.addView(levels,new LinearLayout.LayoutParams(0,-2,1));
        stats.addView(text(ReadingFormat.time(summary.duration),13,secondary));
        card.addView(stats);
        String status="Completed".equals(summary.state)?summary.mode:summary.mode+" · "+summary.state;
        String group=customGroup(summary.uid);if(!group.isEmpty())status+=" · "+group;
        TextView mode=text(status,12,"Recording".equals(summary.state)?accent:secondary);
        mode.setPadding(0,dp(3),0,dp(2));
        card.addView(mode);
        if(entry.startLevel>=0&&entry.startLevel<=100&&entry.endLevel>=0&&entry.endLevel<=100){
            LevelRange range=new LevelRange(entry.startLevel,entry.endLevel,pinned,pinFill);
            LinearLayout.LayoutParams rangeParams=new LinearLayout.LayoutParams(-1,dp(8));
            rangeParams.setMargins(0,dp(6),dp(10),0);
            card.addView(range,rangeParams);
        }
        card.setOnClickListener(v->sessionDetails(entry));card.setFocusable(true);
        if(!"Recording".equals(summary.state))card.setOnLongClickListener(v->{pin(summary.uid);return true;});
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);
        if(nested)lp.setMarginStart(dp(16));
        history.addView("Recording".equals(summary.state)?card:new SwipeRow(card,entry),lp);
    }

    /** Battery scale, with an open start marker and a solid end marker. */
    private final class LevelRange extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float start,end;
        private final int track,ink,surface;
        LevelRange(double start,double end,boolean pinned,int pinFill){
            super(MainActivity.this);
            this.start=(float)start/100f;
            this.end=(float)end/100f;
            boolean filled=pinned&&!signature;
            track=filled?palette.bg:palette.line;
            ink=filled?palette.bg:signature?accent:fg;
            surface=filled?pinFill:palette.surface;
            paint.setStrokeCap(Paint.Cap.ROUND);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onDraw(Canvas canvas){
            float y=getHeight()/2f,r=dp(3),width=getWidth()-2*r;
            float a=r+width*start,b=r+width*end;
            paint.setStrokeWidth(dp(1));
            paint.setColor(track);
            canvas.drawLine(r,y,r+width,y,paint);
            paint.setColor(ink);
            paint.setStrokeWidth(dp(2));
            canvas.drawLine(a,y,b,y,paint);
            canvas.drawCircle(a,y,r,paint);
            paint.setColor(surface);
            canvas.drawCircle(a,y,dp(2),paint);
            paint.setColor(ink);
            canvas.drawCircle(b,y,r,paint);
        }
    }

    private final class SwipeRow extends FrameLayout {
        private final View card;
        private final SessionEntry entry;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private android.graphics.drawable.Drawable trash;
        private static final int DELETE_RED=0xfff0687a;
        private final int slop;
        private float startX,startY;
        private boolean dragging,blocked;

        SwipeRow(View card,SessionEntry entry){
            super(MainActivity.this);
            this.card=card;
            this.entry=entry;
            slop=android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(dp(13));
            addView(card,new FrameLayout.LayoutParams(-1,-2));
        }
        @Override public boolean onInterceptTouchEvent(MotionEvent event){
            switch(event.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    card.animate().cancel();
                    card.setTranslationX(0);
                    invalidate();
                    startX=event.getX();
                    startY=event.getY();
                    dragging=blocked=false;
                    break;
                case MotionEvent.ACTION_POINTER_DOWN:
                    blocked=true;
                    break;
                case MotionEvent.ACTION_MOVE:
                    if(blocked)break;
                    float dx=event.getX()-startX;
                    float dy=event.getY()-startY;
                    if(Math.abs(dy)>slop&&Math.abs(dy)>=Math.abs(dx))blocked=true;
                    if(!blocked&&Math.abs(dx)>slop&&Math.abs(dx)>1.4f*Math.abs(dy)){
                        dragging=true;
                        getParent().requestDisallowInterceptTouchEvent(true);
                        slide(dx);
                        return true;
                    }
                    break;
            }
            return false;
        }
        private void slide(float dx){
            card.setTranslationX(dx);
            invalidate();
        }
        // Match ONYX SessionsSwipeCallback in Minimal mode, independent of the system theme.
        @Override protected void dispatchDraw(Canvas canvas){
            float dx=card.getTranslationX();
            if(dx!=0)drawAction(canvas,dx);
            super.dispatchDraw(canvas);
        }
        private int blendUnpinGray(){
            // Neutral gray strip, like ONYX Signature's muted unpin treatment.
            return 0xff555555;
        }
        private void drawAction(Canvas canvas,float dx){
            boolean deleting=dx>0;
            boolean unpin=pins.contains(entry.summary.uid);
            int ink=deleting?DELETE_RED:signature&&unpin?muted:palette.bg;
            int unpinFill=signature?blendUnpinGray():fg;
            paint.setColor(deleting?0xff3a1b22:unpin?unpinFill:pins.size()==0?accent:compareColor());
            int radius=dp(signature?16:6);
            canvas.drawRoundRect(0,0,getWidth(),getHeight(),radius,radius,paint);
            canvas.save();
            canvas.clipRect(deleting?0:getWidth()+dx,0,deleting?dx:getWidth(),getHeight());
            float cy=getHeight()/2f;
            float baseline=cy-(paint.ascent()+paint.descent())/2f;
            paint.setColor(ink);
            if(deleting){
                if(trash==null){
                    trash=getContext().getDrawable(R.drawable.ic_delete_outline_x).mutate();
                    trash.setTint(DELETE_RED);
                }
                int left=dp(18),size=dp(20),center=getHeight()/2;
                trash.setBounds(left,center-size/2,left+size,center+size/2);
                trash.draw(canvas);
                canvas.drawText("Delete",left+size+dp(8),baseline,paint);
            }else{
                String label=unpin?"Unpin":"Pin";
                float x=getWidth()-dp(18)-paint.measureText(label);
                canvas.drawText(label,x,baseline,paint);
            }
            canvas.restore();
        }
        @Override public boolean onTouchEvent(MotionEvent event){
            if(!dragging)return false;
            int action=event.getActionMasked();
            if(action==MotionEvent.ACTION_MOVE){
                slide(event.getX()-startX);
                return true;
            }
            if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN){
                dragging=false;
                getParent().requestDisallowInterceptTouchEvent(false);
                if(action==MotionEvent.ACTION_UP)slide(event.getX()-startX);
                float dx=card.getTranslationX();
                if(action==MotionEvent.ACTION_UP&&getWidth()>0&&Math.abs(dx)>=getWidth()*.4f){
                    if(dx>0)queueDelete(java.util.Collections.singletonList(entry.summary.uid));
                    else pin(entry.summary.uid);
                }else{
                    card.animate().translationX(0).setDuration(150).setUpdateListener(a->invalidate()).start();
                }
            }
            return true;
        }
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
            TextView heading=signature?sectionTitle(label):text(label,14,muted);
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
    private void renderUsage(DashboardUsage data){
        // A capacity lookup is tied to visible sessions, never to the one-second timer.
        if(data.duration(DashboardUsage.TOTAL)==0){
            monitorCapacity.reset();
        }else if(observing){
            int stage=data.capacityStage();
            double gauge=HardwareHealth.usageEstimate();
            if(monitorCapacity.needsLookup(data.direction,stage,gauge)){
                int design=HardwareHealth.designFor(this);
                int ticket=monitorCapacity.begin(data.direction,stage,gauge,design);
                engine.monitorCapacity(design,capacity->{
                    if(!observing || !monitorCapacity.complete(ticket,capacity))return;
                    renderUsage(engine.dashboard());
                });
            }
        }
        double capacity=monitorCapacity.value();
        usagePanel.update(data,capacity,monitorCapacity.usesGauge());
        changedText(averageLabel,data.direction>0?"Average charge":data.direction<0?"Average usage":"Average flow");
        double rate=data.duration(DashboardUsage.TOTAL)==0?0:data.overallRate(capacity);
        if(!same(lastRate,rate)){
            lastRate=rate;
            changedText(average,ReadingFormat.levelRate(rate));
        }
    }
    private void renderValues(BatterySnapshot s,boolean addSample){
        if(addSample&&selectedTab==0)currentGraph.add(s);
        BatterySnapshot old=renderedTab==selectedTab&&addSample?renderedSnapshot:null;
        renderedTab=selectedTab;renderedSnapshot=s;
        if(selectedTab!=0)return;
        HardwareHealth.observeGauge(s.chargeUah,s.percent);
        if(old==null||old.chargeUah!=s.chargeUah)changedText(counterValue,s.chargeUah==CurrentCalibration.MISSING?"—":fmt(s.chargeUah/1000.0,"%.0f mAh"));
        if(old==null||!same(old.percent,s.percent))showBatteryLevel(s.percent);
        if(old==null||!old.status.equals(s.status))showBatteryStatus(s.status);
        renderUsage(engine.dashboard());
        long eta=engine.projectedMinutes();
        if(old==null||eta!=shownEta||!old.status.equals(s.status)){
            shownEta=eta;
            projection.setVisibility(eta>0?View.VISIBLE:View.GONE);
            if(eta>0)projection.setText(getString("Charging".equals(s.status)?R.string.time_to_full:R.string.time_left,
                    ReadingFormat.time(eta*60000L)));
        }
        if(old==null || !same(old.milliamps,s.milliamps))
            changedText(current,ReadingFormat.current(s.milliamps));
        if(old==null || !same(old.watts,s.watts))
            changedText(watts,ReadingFormat.power(s.watts));
        if(old==null||!same(old.volts,s.volts))changedText(voltage,ReadingFormat.voltage(s.volts));
        if(old==null||!same(old.celsius,s.celsius))changedText(temp,fmt(s.celsius,"%.1f °C"));

    }
}
