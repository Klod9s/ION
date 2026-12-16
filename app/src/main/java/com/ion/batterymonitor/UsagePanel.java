package com.ion.batterymonitor;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.ion.batterymonitor.monitoring.DashboardUsage;
import static com.ion.batterymonitor.monitoring.DashboardUsage.*;
import java.util.Locale;

/** Reuse the live cards and skip formatting unchanged measurements. */
final class UsagePanel extends LinearLayout {
    private static final int[] TOTAL_STATES={TOTAL,SLEEP,ON,OFF};
    private static final int[] RATE_STATES={ON,OFF,SLEEP,TOTAL};
    private final TextView[] values=new TextView[TOTAL_STATES.length], details=new TextView[TOTAL_STATES.length];
    private final TextView[] rates=new TextView[RATE_STATES.length];
    private final MinimalStyle.Palette palette;
    private DashboardUsage previous;
    private double previousCapacity=Double.NaN;

    public UsagePanel(Context context){
        super(context);
        palette=MinimalStyle.palette(context);
        setOrientation(VERTICAL);
        addTotals(0,"Total","In deep sleep");
        addTotals(2,"Screen on","Screen off");
        addRates(0,"Screen on","Screen off (combined)");
        addRates(2,"Deep sleep","Charging speed");
        update(EMPTY,Double.NaN);
    }

    private void showUsageInfo(){
        new MinimalStyle.Builder(getContext()).setTitle("Session usage")
                .setMessage(usageInfo()).setPositiveButton(android.R.string.ok,null).show();
    }

    private String usageInfo(){
        DashboardUsage d=previous;
        String totals="Charge gained  "+ReadingFormat.counterChange(d.gainedMah())
                +"\nCharge used  "+ReadingFormat.counterChange(d.usedMah());
        long unknown=d.duration(TOTAL)-d.duration(ON)-d.duration(OFF);
        if(unknown>0)totals+="\nUnknown screen state  "+ReadingFormat.time(unknown);
        long missing=d.duration(OFF)-d.duration(AWAKE)-d.duration(SLEEP);
        if(missing>0)totals+="\nUnknown sleep state  "+ReadingFormat.time(missing);
        totals+=Double.isFinite(previousCapacity)?"\nCapacity used  "+format(previousCapacity,"%.0f mAh")
                :"\nCapacity unavailable. Record longer charges or discharges, or set design capacity in Health.";
        return totals+"\n\nThese totals cover recorded intervals with charge readings. They reset when you turn ION on and freeze when you turn it off."
                +"\n\nThe top cards keep recording totals. If you both charge and discharge, the cards keep time and the separate charge totals stay here."
                +"\n\nHourly estimates restart when charging status changes. Each state needs at least one minute of charge readings covering half its time. A dash means there is too little data."
                +"\n\nScreen off (combined) includes time awake and in deep sleep. Deep sleep is part of screen-off time."
                +"\n\n~ marks estimates. ION uses charge-counter changes divided by capacity and splits shared readings by time. Charging speed uses the current charging period and can fall back to the battery level change.";
    }

    private TextView text(String label,int size,boolean bold){
        TextView t=new TextView(getContext());
        t.setText(label);t.setTextSize(size);t.setTextColor(bold?palette.fg:palette.muted);
        if(bold)t.setTypeface(null,Typeface.BOLD);
        return t;
    }
    private int dp(int n){return MinimalStyle.dp(getContext(),n);}
    private LinearLayout card(LinearLayout row){
        LinearLayout cell=new LinearLayout(getContext());
        cell.setOrientation(VERTICAL);
        cell.setBackground(MinimalStyle.card(getContext()));
        int h=dp(10),v=dp(9);
        cell.setMinimumHeight(dp(84));
        cell.setPadding(h,v,h,v);
        LayoutParams lp=new LayoutParams(0,-1,1);
        if(row.getChildCount()>0)lp.setMarginStart(dp(8));
        row.addView(cell,lp);
        return cell;
    }
    private void addTotals(int first,String left,String right){
        LinearLayout row=new LinearLayout(getContext());
        row.setBaselineAligned(false);
        row.setPadding(0,dp(8),0,0);
        for(int i=first;i<first+2;i++){
            LinearLayout cell=card(row);
            TextView title=text(i==first?left:right,13,false);
            if(i==0){
                cell.setBackground(MinimalStyle.ripple(getContext(),MinimalStyle.card(getContext()),6));
                cell.setOnClickListener(v->showUsageInfo());
                cell.setTooltipText("Session usage");
                android.graphics.drawable.Drawable info=getContext().getDrawable(R.drawable.ic_setting_info).mutate();
                info.setBounds(0,0,dp(16),dp(16));
                info.setTint(palette.muted);
                title.setCompoundDrawablesRelative(null,null,info,null);
            }
            cell.addView(title);
            values[i]=text("—",21,true);
            values[i].setPadding(0,dp(3),0,dp(2));
            cell.addView(values[i]);
            details[i]=text("—",12,false);
            cell.addView(details[i]);
        }
        addView(row);
    }
    private void addRates(int first,String left,String right){
        LinearLayout row=new LinearLayout(getContext());
        row.setBaselineAligned(false);
        row.setPadding(0,dp(8),0,0);
        for(int i=first;i<first+2;i++){
            LinearLayout cell=card(row);
            cell.setGravity(Gravity.CENTER_VERTICAL);
            cell.addView(text(i==first?left:right,13,false));
            TextView rate=text("—",21,true);
            rate.setMaxLines(1);
            rate.setAutoSizeTextTypeUniformWithConfiguration(12,21,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            rate.setPadding(0,dp(3),0,dp(2));
            cell.addView(rate,new LayoutParams(-1,-2));
            rates[i]=rate;
        }
        addView(row);
    }
    private static double hourly(DashboardUsage d,int state,double capacity){
        return state==TOTAL?d.chargingSpeed(capacity):d.rate(state,capacity);
    }
    private static void changed(TextView view,String value){if(!android.text.TextUtils.equals(view.getText(),value))view.setText(value);}
    private static boolean same(double a,double b){return Double.compare(a,b)==0;}
    private static String format(double n,String pattern){
        return Double.isFinite(n)?String.format(Locale.getDefault(),pattern,n):"—";
    }
    void update(DashboardUsage d,double capacity){
        if(previous==d && same(previousCapacity,capacity))return;
        DashboardUsage old=previous;
        double oldCapacity=previousCapacity;
        previous=d;
        previousCapacity=capacity;
        boolean empty=d.duration(TOTAL)==0;
        for(int i=0;i<RATE_STATES.length;i++){
            int state=RATE_STATES[i];
            double rate=hourly(d,state,capacity);
            if(old==null || (old.duration(TOTAL)==0)!=empty || !same(hourly(old,state,oldCapacity),rate))
                changed(rates[i],empty?ReadingFormat.levelRate(0):DrainDisplay.estimatedRate(rate));
        }
        for(int i=0;i<TOTAL_STATES.length;i++){
            int k=TOTAL_STATES[i];
            boolean known=d.knownTime(k);
            boolean refresh=old==null || known!=old.knownTime(k) || old.mixed()!=d.mixed();
            if(!known){
                if(refresh){changed(values[i],"—");changed(details[i],"—");}
                continue;
            }
            long ms=d.duration(k);
            boolean timeChanged=refresh || (old.duration(k)==0)!=(ms==0) || old.duration(k)/60000!=ms/60000
                    || (ms<60000 && old.duration(k)/1000!=ms/1000);
            if(i==1){
                if(timeChanged)changed(values[i],ReadingFormat.time(ms));
                if(refresh || old.duration(OFF)!=d.duration(OFF) || !same(old.sleepShare(),d.sleepShare()))
                    changed(details[i],format(d.duration(OFF)==0?0:d.sleepShare(),"%.0f%% of screen off"));
                continue;
            }
            if(ms==0){
                if(timeChanged){
                    changed(values[i],format(0,"%.1f%%"));
                    changed(details[i],ReadingFormat.counterChange(0)+" · "+ReadingFormat.time(0));
                }
                continue;
            }
            double points=d.displayPoints(k,capacity);
            if(refresh || old.duration(k)==0 || !same(old.displayPoints(k,oldCapacity),points)
                    || (i==0 && Double.isFinite(old.points(TOTAL))!=Double.isFinite(d.points(TOTAL)))){
                boolean reported=i==0 && Double.isFinite(d.points(TOTAL));
                changed(values[i],reported?format(points,"%.1f%%"):DrainDisplay.estimatedPercent(points));
            }
            if(timeChanged || !same(old.observedMah(k),d.observedMah(k)) || !same(old.counterCoverage(k),d.counterCoverage(k))){
                String duration=ReadingFormat.time(ms);
                boolean measured=Double.isFinite(d.observedMah(k));
                String charge=measured?format(d.observedMah(k),i==0?"%.1f mAh":"~%.1f mAh"):"mAh —";
                String note=charge+" · "+duration;
                if(measured && d.counterCoverage(k)<100){
                    double coverage=d.counterCoverage(k);
                    note+=" · "+(coverage>=99.5?"<100% covered":coverage<.5?"<1% covered":format(coverage,"%.0f%% covered"));
                }
                changed(details[i],d.mixed()?duration:note);
            }
        }
    }
}
