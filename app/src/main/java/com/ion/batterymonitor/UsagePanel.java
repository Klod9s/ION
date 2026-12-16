package com.ion.batterymonitor;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.ion.batterymonitor.monitoring.DashboardUsage;
import static com.ion.batterymonitor.monitoring.DashboardUsage.*;
import java.util.Locale;

/** Six fixed cells. Reuse the views and skip formatting unchanged measurements. */
final class UsagePanel extends LinearLayout {
    private final TextView[] values=new TextView[6], details=new TextView[6];
    private final int[] kinds={TOTAL,SLEEP,ON,OFF,AWAKE,SLEEP};
    private final MinimalStyle.Palette palette;
    private DashboardUsage previous;

    public UsagePanel(Context context){
        super(context);
        palette=MinimalStyle.palette(context);
        setOrientation(VERTICAL);
        pair(0,"Total","In deep sleep");
        pair(2,"Screen on","Screen off");
        LinearLayout heading=new LinearLayout(context);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.addView(text("Screen off · estimates",13,true),new LayoutParams(0,-2,1));
        heading.addView(MinimalStyle.icon(context,R.drawable.ic_setting_info,"Session usage and estimates",v->showUsageInfo()));
        addView(heading);
        pair(4,"Awake","Deep sleep");
        update(EMPTY);
    }

    private void showUsageInfo(){
        new MinimalStyle.Builder(getContext()).setTitle("Session usage")
                .setMessage(usageInfo()).setPositiveButton(android.R.string.ok,null).show();
    }

    private String usageInfo(){
        DashboardUsage d=previous;
        String totals="Charge gained  "+ReadingFormat.counterChange(d.gainedMah())
                +"\nCharge used  "+ReadingFormat.counterChange(d.usedMah());
        return totals+"\n\nThese totals cover recorded intervals with charge readings. They reset when you turn ION on and freeze when you turn it off. A dash means no reading."
                +"\n\nWhen a recording spans charging and discharging, the cards show time and keep the two charge totals here."
                +"\n\n~ marks estimates. ION divides readings that span screen states by time in each state. Deep sleep is estimated from the gap between elapsed time and awake time while the screen is off.";
    }

    private TextView text(String label,int size,boolean bold){
        TextView t=new TextView(getContext());
        t.setText(label);t.setTextSize(size);t.setTextColor(bold?palette.fg:palette.muted);
        if(bold)t.setTypeface(null,Typeface.BOLD);
        return t;
    }
    private int dp(int n){return MinimalStyle.dp(getContext(),n);}
    private void pair(int first,String a,String b){
        LinearLayout row=new LinearLayout(getContext());
        row.setBaselineAligned(false);
        for(int i=first;i<first+2;i++){
            LinearLayout cell=new LinearLayout(getContext());
            cell.setOrientation(VERTICAL);
            if(i==0){
                cell.setBackground(MinimalStyle.ripple(getContext(),MinimalStyle.card(getContext()),6));
                cell.setOnClickListener(v->showUsageInfo());
                cell.setTooltipText("Session usage");
            }else cell.setBackground(MinimalStyle.card(getContext()));
            cell.setPadding(dp(10),dp(9),dp(10),dp(9));
            cell.addView(text(i==first?a:b,13,false));
            values[i]=text("—",21,true);
            values[i].setPadding(0,dp(3),0,dp(2));
            cell.addView(values[i]);
            details[i]=text("—",12,false);
            cell.addView(details[i]);
            LayoutParams lp=new LayoutParams(0,-1,1);
            if(i!=first)lp.setMarginStart(dp(8));
            row.addView(cell,lp);
        }
        if(first!=4)row.setPadding(0,dp(8),0,0);
        addView(row);
    }
    private static void changed(TextView view,String value){if(!android.text.TextUtils.equals(view.getText(),value))view.setText(value);}
    private static boolean same(double a,double b){return Double.compare(a,b)==0;}
    private static String format(double n,String pattern){
        return Double.isFinite(n)?String.format(Locale.getDefault(),pattern,n):"—";
    }
    void update(DashboardUsage d){
        if(previous==d)return;
        DashboardUsage old=previous;
        previous=d;
        for(int i=0;i<6;i++){
            int k=kinds[i];
            if(d.duration(i==1?OFF:k)==0){
                if(old==null||old.duration(i==1?OFF:k)!=0){
                    values[i].setText(i==1?ReadingFormat.time(0):format(0,"%.1f%%"));
                    details[i].setText(i==1?format(0,"%.0f%% of screen off"):format(0,"%.1f mAh")+" · "+ReadingFormat.time(0));
                }
                continue;
            }
            boolean timeChanged=old==null||old.duration(k)/60000!=d.duration(k)/60000
                    ||(d.duration(k)<60000&&old.duration(k)/1000!=d.duration(k)/1000);
            if(i==1){
                if(timeChanged)values[i].setText(ReadingFormat.time(d.duration(k)));
                if(old==null||old.duration(OFF)==0||!same(old.sleepShare(),d.sleepShare()))
                    changed(details[i],format(d.sleepShare(),"%.0f%% of screen off"));
                continue;
            }
            if(old==null||old.duration(k)==0||old.mixed()!=d.mixed()||!same(old.points(k),d.points(k)))
                changed(values[i],d.mixed()?"—":format(d.points(k),i==0?"%.1f%%":"~%.1f%%"));
            if(timeChanged||old==null||old.mixed()!=d.mixed()||!same(old.observedMah(k),d.observedMah(k))||!same(old.counterCoverage(k),d.counterCoverage(k))){
                String duration=ReadingFormat.time(d.duration(k));
                String note=Double.isFinite(d.observedMah(k))?format(d.observedMah(k),i==0?"%.1f mAh":"~%.1f mAh")+" · "+duration:duration+" · mAh —";
                if(Double.isFinite(d.observedMah(k))&&d.counterCoverage(k)<100)note+=" · "+format(d.counterCoverage(k),"%.0f%% covered");
                changed(details[i],d.mixed()?duration:note);
            }
        }
    }
}
