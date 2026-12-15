package com.ion.batterymonitor;

import android.app.Activity;
import android.content.Intent;
import android.provider.Settings;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.*;
import com.ion.batterymonitor.monitoring.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.text.DateFormat;
import java.lang.ref.WeakReference;

/** One AOSP-style list for either local activity or a separately labeled system window. */
final class SessionAppsPanel extends LinearLayout {
    private final Activity host;
    private final SessionSummary session;
    private final BooleanSupplier valid;
    private final boolean day;
    private final MinimalStyle.Palette palette;
    private AppUsage local,systemActivity;
    private RootSnapshots.Result root;
    private boolean system,loading;
    private String error;
    private int request;
    private static final class Entry {
        final String name; final AppUsage.Row activity; final double mah;
        Entry(String name,AppUsage.Row activity,double mah){this.name=name;this.activity=activity;this.mah=mah;}
    }
    SessionAppsPanel(Activity host,SessionSummary session,BooleanSupplier valid){this(host,session,false,valid);}
    SessionAppsPanel(Activity host,SessionSummary session,boolean day,BooleanSupplier valid){
        super(host);this.host=host;this.session=session;this.day=day;this.valid=valid;palette=MinimalStyle.palette(host);
        setOrientation(VERTICAL);loadLocal();
    }
    private int dp(int n){return MinimalStyle.dp(host,n);}
    private TextView text(String s,boolean bold){
        TextView t=new TextView(host);t.setText(s);t.setTextColor(bold?palette.fg:palette.muted);t.setTextSize(bold?14:12);
        if(bold)t.setTypeface(null,Typeface.BOLD);return t;
    }
    private Button button(String label,Runnable action){
        Button b=new Button(host);b.setText(label);MinimalStyle.button(b,false,false);b.setOnClickListener(v->action.run());return b;
    }
    private boolean current(int ticket){return ticket==request&&valid.getAsBoolean();}
    private void loadLocal(){
        int ticket=++request;local=null;error=null;loading=false;
        if(!UsageHistory.allowed(host)){render();return;}
        loading=true;render();
        MonitoringEngine.get(host).appUsage(session,day,report->{
            if(!current(ticket))return;
            loading=false;local=UsageHistory.allowed(host)?report:null;render();
        });
    }
    private void loadSystem(){
        int ticket=++request;error=null;systemActivity=null;loading=true;render();
        WeakReference<SessionAppsPanel> ref=new WeakReference<>(this);
        RootSnapshots.read(host,result->{SessionAppsPanel p=ref.get();if(p!=null)p.acceptRoot(ticket,result);});
    }
    private void acceptRoot(int ticket,RootSnapshots.Result result){
        if(!current(ticket)||session!=null||!AccessMode.root(host))return;
        root=result;
        if(result.report==null){loading=false;error=result.error;render();return;}
        long start=result.report.since,end=result.time;
        if(!UsageHistory.allowed(host)||start<=0||end<=start||end-start>86400000L){loading=false;render();return;}
        MonitoringEngine.get(host).systemAppUsage(start,end,report->{
            if(!current(ticket)||!AccessMode.root(host))return;
            loading=false;systemActivity=UsageHistory.allowed(host)?report:null;render();
        });
    }
    private void select(boolean next){
        if(system==next)return;
        system=next;request++;loading=false;error=null;
        if(system)loadSystem();else if(local==null)loadLocal();else render();
    }
    private void render(){
        removeAllViews();
        boolean rootEnabled=session==null&&AccessMode.root(host);
        if(!rootEnabled)system=false;
        if(rootEnabled)addView(new ChoiceStrip(host,new String[]{"Recent usage","System estimates"},system?1:0,i->select(i==1)));
        if(loading){addView(text("Loading…",false));return;}
        List<Entry> rows=new ArrayList<>();
        double total=0;
        boolean backgroundAvailable=false;
        if(system){
            if(error!=null){addView(text(error,false));return;}
            if(root==null||root.report==null){addView(text("System estimates unavailable.",false));return;}
            BatteryReport report=root.report;total=report.totalMah;
            addView(text(report.since>0?"System · "+DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(report.since)):"System window unavailable",false));
            addView(text("Read "+DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(root.time)),false));
            Map<String,AppUsage.Row> activity=new HashMap<>();
            if(systemActivity!=null&&systemActivity.available){
                backgroundAvailable=systemActivity.serviceEvents;
                for(AppUsage.Row r:systemActivity.rows)activity.put(r.packageName,r);
            }
            // Match only a unique exact package label. Shared UIDs and unknown names stay unassigned.
            Map<String,Integer> labels=new HashMap<>();
            for(String uid:report.apps.keySet())labels.merge(report.label(uid),1,Integer::sum);
            for(String uid:report.apps.keySet()){
                String name=report.label(uid);
                rows.add(new Entry(name,labels.get(name)==1?activity.get(name):null,report.apps.get(uid)));
            }
            addView(text("Android-estimated drain · % of system total",false));
            if(!UsageHistory.allowed(host))addView(button("Allow Usage Access",this::permission));
            else if(systemActivity==null||!systemActivity.available)addView(text("Activity time unavailable for this system window.",false));
        }else{
            if(!UsageHistory.allowed(host)){addView(button("Allow Usage Access",this::permission));return;}
            if(local==null||!local.available){addView(text(local==null?"App usage unavailable":local.title,false));return;}
            addView(text(local.title+" · % of retained measured screen-on drain",false));
            total=local.eligibleMah();
            renderCoverage(local,total);
            backgroundAvailable=local.serviceEvents;
            for(AppUsage.Row r:local.rows){
                rows.add(new Entry(r.packageName,r,r.observedMah()));

            }
        }
        rows.sort((a,b)->{
            int order=Double.compare(Double.isFinite(b.mah)?b.mah:-1,Double.isFinite(a.mah)?a.mah:-1);
            if(order!=0)return order;
            long at=a.activity==null?0:a.activity.foreground(),bt=b.activity==null?0:b.activity.foreground();
            order=Long.compare(bt,at);return order!=0?order:a.name.compareTo(b.name);
        });
        if(rows.isEmpty()){addView(text("No app usage available",false));return;}
        LinearLayout list=new LinearLayout(host);list.setOrientation(VERTICAL);addView(list);append(list,rows,0,total,backgroundAvailable);
    }
    private void renderCoverage(AppUsage usage,double total){
        if(usage.eligibleDuration()<=0){
            addView(text("No retained eligible drain measurements",false));return;
        }
        double coverage=usage.attributionCoverage();
        addView(text("Attribution coverage: "+(Double.isFinite(coverage)?String.format(Locale.getDefault(),"%.1f%%",coverage):"—")
                +" · "+ReadingFormat.time(usage.matchedDuration())+" / "+ReadingFormat.time(usage.eligibleDuration()),false));
        double unassigned=usage.unassignedMah();
        addView(text("Measured screen-on drain: "+ReadingFormat.counterChange(total)
                +" · Unassigned: "+ReadingFormat.counterChange(unassigned)
                +" ("+DrainDisplay.format(unassigned,total,true)+")",false));
        addView(text("Retained eligible intervals only; missing samples and expired history are excluded. Includes system and background drain.",false));
    }
    private void permission(){
        try{host.startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));}
        catch(RuntimeException missing){addView(text("Usage Access unavailable",false));}
    }
    private void append(LinearLayout list,List<Entry> rows,int start,double total,boolean backgroundAvailable){
        int end=Math.min(rows.size(),start+12);
        for(int i=start;i<end;i++){
            Entry r=rows.get(i);LinearLayout line=new LinearLayout(host);line.setGravity(Gravity.CENTER_VERTICAL);
            line.setPadding(dp(9),dp(8),dp(9),dp(8));line.setMinimumHeight(dp(68));
            line.setBackground(MinimalStyle.ripple(host,MinimalStyle.card(host),6));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(4);
            TextView name=text(r.name,true);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            AppIcons.add(line,r.name,name);
            LinearLayout times=new LinearLayout(host);times.setOrientation(VERTICAL);times.addView(name);
            String foreground=r.activity==null?"—":ReadingFormat.time(r.activity.foreground());
            String background=r.activity==null||!backgroundAvailable?"—":ReadingFormat.time(r.activity.background());
            times.addView(text("Foreground: "+foreground,false));times.addView(text("Background: "+background,false));
            String matched="";
            if(!system&&r.activity!=null&&r.activity.foreground()>0){
                matched=String.format(Locale.getDefault(),"Matched %.1f%%",r.activity.coveragePercent());
                times.addView(text(matched,false));
            }
            line.addView(times,new LayoutParams(0,-2,1));
            LinearLayout drain=new LinearLayout(host);drain.setOrientation(VERTICAL);drain.setGravity(Gravity.END);
            drain.setPadding(dp(8),0,0,0);
            TextView share=text(DrainDisplay.format(r.mah,total,true),true);share.setGravity(Gravity.END);
            TextView charge=text(DrainDisplay.format(r.mah,total,false),false);charge.setGravity(Gravity.END);
            drain.addView(share);drain.addView(charge);
            String rate=ReadingFormat.current(r.activity==null?Double.NaN:r.activity.averageMa());
            if(!system&&r.activity!=null&&r.activity.foreground()>0)drain.addView(text(rate,false));
            line.addView(drain);
            String detail=matched;
            line.setOnClickListener(v->new MinimalStyle.Builder(host).setTitle(r.name)
                    .setMessage("Foreground: "+foreground+"\nBackground: "+background+"\n"+(system?"Estimated drain: ":"Matched phone drain: ")+ReadingFormat.counterChange(r.mah)
                            +(system?"": "\nMatched duration: "+(r.activity==null?"—":ReadingFormat.time(r.activity.coverage()))
                            +"\n"+detail+"\nAverage phone drain: "+rate
                            +"\n\nAverage current uses matched time only. It needs at least one minute, half the foreground time and a measurable drop. Other apps, the screen and radios also use power."))
                    .setPositiveButton(android.R.string.ok,null).show());list.addView(line,lp);
        }
        if(end<rows.size())list.addView(button("Show more",()->{list.removeViewAt(list.getChildCount()-1);append(list,rows,end,total,backgroundAvailable);}));
    }
}
