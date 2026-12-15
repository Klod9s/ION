package com.ion.batterymonitor;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;

/** Contextual read-only root stats. One refresh icon, shared snapshot, no automatic root calls. */
final class RootStatsPanel extends LinearLayout {
    static final int MONITOR=0, HEALTH=1, USAGE=2, APPS=3;
    private final int kind;
    private final MinimalStyle.Palette palette;
    private final LinearLayout values;
    private final View refresh;
    private RootSnapshots.Result shown;
    private boolean pending;
    RootStatsPanel(Context c,int kind){
        super(c);this.kind=kind;palette=MinimalStyle.palette(c);
        setOrientation(VERTICAL);setBackground(MinimalStyle.card(c));setPadding(dp(12),dp(6),dp(12),dp(10));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);setLayoutParams(lp);
        String title=kind==MONITOR?"Hardware readings":kind==HEALTH?"Hardware health":kind==USAGE?"System battery usage":"System app drain";
        String help=kind==MONITOR?"Battery, BMS and USB driver readings. USB limits are not wall charger power.":kind==HEALTH?
                "Hardware-reported capacity and cycles may differ from ION's gauge estimates.":"Android BatteryStats estimates use a system-wide time window, not the selected ION session. App and component estimates can overlap. Kernel wakeup counts may span the boot.";
        LinearLayout head=MinimalStyle.heading(c,title,help);
        refresh=MinimalStyle.icon(c,R.drawable.ic_action_refresh,"Read root snapshot",v->read());
        head.addView(refresh);addView(head);
        values=new LinearLayout(c);values.setOrientation(VERTICAL);addView(values);
        sync();
    }
    private int dp(int n){return MinimalStyle.dp(getContext(),n);}
    private TextView text(String s,boolean bold){
        TextView t=new TextView(getContext());t.setText(s);t.setTextSize(bold?14:12);t.setTextColor(bold?palette.fg:palette.muted);
        if(bold)t.setTypeface(null,Typeface.BOLD);return t;
    }
    void sync(){
        boolean enabled=AccessMode.root(getContext());setVisibility(enabled?VISIBLE:GONE);
        if(!enabled){shown=null;values.removeAllViews();return;}
        if(pending)return;
        RootSnapshots.Result cached=RootSnapshots.cached();
        if(cached==shown&&values.getChildCount()>0)return;
        display(cached);
    }
    private void read(){
        if(pending||!AccessMode.root(getContext()))return;
        pending=true;refresh.setEnabled(false);values.removeAllViews();values.addView(text("Reading…",false));
        WeakReference<RootStatsPanel> ref=new WeakReference<>(this);
        RootSnapshots.read(getContext(),result->{
            RootStatsPanel panel=ref.get();
            if(panel==null)return;
            panel.pending=false;panel.refresh.setEnabled(true);
            if(!AccessMode.root(panel.getContext())){panel.sync();return;}
            panel.display(result);
        });
    }
    private void display(RootSnapshots.Result result){
        shown=result;values.removeAllViews();
        if(result==null){values.addView(text("Tap refresh to read.",false));return;}
        if(result.report==null){values.addView(text(result.error,false));return;}
        BatteryReport r=result.report;
        values.addView(text("Read "+DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(result.time)),false));
        int count=0;
        if(kind==MONITOR||kind==HEALTH){
            for(String supply:new String[]{"battery","bms","usb"}){
                if(kind==HEALTH&&"usb".equals(supply))continue;
                for(Map.Entry<String,Double> item:r.sensors.entrySet()){
                    String key=item.getKey();if(!key.startsWith(supply+"."))continue;
                    String field=key.substring(supply.length()+1);
                    boolean health=field.equals("charge_full")||field.equals("charge_full_design")||field.equals("cycle_count");
                    if(health!=(kind==HEALTH))continue;
                    String name=field.equals("charge_full")?"Full capacity":field.equals("charge_full_design")?"Design capacity":field.equals("cycle_count")?"Cycles":field.replace('_',' ');
                    String unit=field.startsWith("voltage")?"%.3f V":field.contains("current")?"%.1f mA":field.equals("temp")?"%.1f °C":field.equals("cycle_count")?"%.0f":"%.0f mAh";
                    row(supply+" · "+name,format(item.getValue(),unit),false);count++;
                }
                if(kind==HEALTH){
                    Double full=r.sensors.get(supply+".charge_full"),design=r.sensors.get(supply+".charge_full_design");
                    if(full!=null&&design!=null&&full/design>=.2&&full/design<=1.3){row(supply+" · Full/design",format(100*full/design,"%.1f%%"),false);count++;}
                }
            }
        }else{
            if(r.since>0)values.addView(text("System window: "+DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(r.since)),false));
            else values.addView(text("System window unavailable",false));
            if(kind==APPS){
                boolean percent=DrainDisplay.rootPercent(getContext());
                values.addView(new ChoiceStrip(getContext(),new String[]{"mAh","%"},percent?1:0,i->{DrainDisplay.setRootPercent(getContext(),i==1);display(result);}));
                if(percent)values.addView(text("% of system-estimated drain",false));
                for(String uid:BatteryReport.ranked(r.apps)){row(r.label(uid),DrainDisplay.format(r.apps.get(uid),r.totalMah,percent),true);count++;}
            }else{
                if(Double.isFinite(r.totalMah)){row("Estimated drain",format(r.totalMah,"%.1f mAh"),false);count++;}
                if(Double.isFinite(r.batteryMs)){row("On battery",ReadingFormat.time(r.batteryMs),false);count++;}
                if(!r.components.isEmpty())values.addView(text("Components",true));
                for(String key:BatteryReport.ranked(r.components)){row(key,format(r.components.get(key),"%.2f mAh"),false);count++;}
                if(!r.wakes.isEmpty())values.addView(text("Kernel wakeups · since boot or driver reset",true));
                for(String key:BatteryReport.ranked(r.wakes)){row(key,format(r.wakes.get(key),"%.0f"),false);count++;}
            }
        }
        if(count==0)values.addView(text("No supported readings.",false));
    }
    private static String format(double v,String f){return String.format(Locale.getDefault(),f,v);}
    private void row(String label,String value,boolean app){
        LinearLayout line=new LinearLayout(getContext());line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(0,dp(6),0,dp(6));
        TextView name=text(label,false);if(app)AppIcons.add(line,label,name);
        line.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        TextView metric=text(value,true);metric.setGravity(Gravity.END);
        line.addView(metric,new LinearLayout.LayoutParams(0,-2,.8f));values.addView(line);
    }
}
