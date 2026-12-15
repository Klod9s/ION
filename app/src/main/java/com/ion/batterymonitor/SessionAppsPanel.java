package com.ion.batterymonitor;

import android.app.Activity;
import android.content.Intent;
import android.provider.Settings;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.*;
import com.ion.batterymonitor.monitoring.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/** Session app usage embedded in analysis. One bounded query per open/refresh; no polling. */
final class SessionAppsPanel extends LinearLayout {
    private final Activity host;
    private final SessionSummary session;
    private final BooleanSupplier valid;
    private final MinimalStyle.Palette palette;
    private AppUsage result;
    private int sort;
    private int request;
    private double matchedTotal;
    SessionAppsPanel(Activity host,SessionSummary session,BooleanSupplier valid){
        super(host);this.host=host;this.session=session;this.valid=valid;palette=MinimalStyle.palette(host);
        setOrientation(VERTICAL);
        load();
    }
    private int dp(int n){return MinimalStyle.dp(host,n);}
    private TextView text(String s,boolean bold){
        TextView t=new TextView(host);t.setText(s);t.setTextColor(bold?palette.fg:palette.muted);t.setTextSize(bold?14:12);
        if(bold)t.setTypeface(null,Typeface.BOLD);return t;
    }
    private Button button(String label,Runnable action){
        Button b=new Button(host);b.setText(label);MinimalStyle.button(b,false,false);b.setOnClickListener(v->action.run());return b;
    }
    private void load(){
        int ticket=++request;removeAllViews();result=null;
        if(!UsageHistory.allowed(host)){
            addView(button("Allow Usage Access",()->{
                try{host.startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));}
                catch(RuntimeException missing){removeAllViews();addView(text("Usage Access unavailable",false));}
            }));return;
        }
        addView(text("Loading…",false));
        MonitoringEngine.get(host).appUsage(session,false,report->{
            if(ticket!=request||!valid.getAsBoolean())return;
            if(!UsageHistory.allowed(host)){load();return;}
            result=report;render();
        });
    }
    private double value(AppUsage.Row r){return sort==2?r.observedMah():sort==1?r.serviceWhileOff():r.foreground();}
    private String amount(AppUsage.Row r){return sort==2?DrainDisplay.format(r.observedMah(),matchedTotal,DrainDisplay.percent(host)):ReadingFormat.time(value(r));}
    private void render(){
        removeAllViews();
        if(result==null||!result.available){addView(text(result==null?"App usage unavailable":result.title,false));addView(button("Refresh",this::load));return;}
        if(!result.serviceEvents&&sort==1)sort=0;
        String[] options=result.serviceEvents?new String[]{"Screen on","Screen off","Phone drain"}:new String[]{"Foreground","Phone drain"};
        int index=sort==2?options.length-1:sort;
        addView(new ChoiceStrip(host,options,index,i->{sort=i==options.length-1?2:i;render();}));
        LinearLayout controls=new LinearLayout(host);controls.setGravity(Gravity.CENTER_VERTICAL);
        matchedTotal=0;
        for(AppUsage.Row r:result.rows)if(Double.isFinite(r.observedMah()))matchedTotal+=r.observedMah();
        if(sort==2){
            boolean percent=DrainDisplay.percent(host);
            controls.addView(new ChoiceStrip(host,new String[]{"mAh","%"},percent?1:0,i->{DrainDisplay.setPercent(host,i==1);render();}),new LayoutParams(0,-2,1));
        }else controls.addView(new android.view.View(host),new LayoutParams(0,1,1));
        controls.addView(MinimalStyle.icon(host,R.drawable.ic_action_refresh,"Refresh app usage",v->load()));addView(controls);
        if(sort==2&&DrainDisplay.percent(host))addView(text("% of matched phone drain",false));
        List<AppUsage.Row> rows=new ArrayList<>(result.rows);
        rows.removeIf(r->sort==2?r.coverage()==0:value(r)<=0);
        rows.sort((a,b)->Double.compare(value(b),value(a)));
        if(rows.isEmpty()){addView(text("No matching usage",false));return;}
        LinearLayout list=new LinearLayout(host);list.setOrientation(VERTICAL);addView(list);append(list,rows,0);
    }
    private void append(LinearLayout list,List<AppUsage.Row> rows,int start){
        int end=Math.min(rows.size(),start+8);
        for(int i=start;i<end;i++){
            AppUsage.Row r=rows.get(i);LinearLayout line=new LinearLayout(host);line.setGravity(Gravity.CENTER_VERTICAL);
            line.setMinimumHeight(dp(48));line.setBackground(MinimalStyle.ripple(host,null,6));
            TextView name=text(r.packageName,true);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            AppIcons.add(line,r.packageName,name);line.addView(name,new LayoutParams(0,-2,1));
            TextView metric=text(amount(r),true);metric.setPadding(dp(8),0,0,0);line.addView(metric);
            line.setOnClickListener(v->new MinimalStyle.Builder(host).setTitle(r.packageName)
                    .setMessage("Foreground: "+ReadingFormat.time(r.foreground())+"\nScreen-off service: "+ReadingFormat.time(r.serviceWhileOff())+
                            "\nPhone drain: "+ReadingFormat.counterChange(r.observedMah())+"\nMatched duration: "+ReadingFormat.time(r.coverage()))
                    .setPositiveButton(android.R.string.ok,null).show());list.addView(line);
        }
        if(end<rows.size()){Button more=new Button(host);more.setText("Show more");MinimalStyle.button(more,false,false);
            more.setOnClickListener(v->{list.removeView(more);append(list,rows,end);});list.addView(more);}
    }
}
