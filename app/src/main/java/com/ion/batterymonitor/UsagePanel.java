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
    private static final int[] STATES={TOTAL,SLEEP,ON,AWAKE,SLEEP};
    private static final String[] LABELS={"Total","In deep sleep","Screen on","Screen off (awake)","Deep sleep"};
    private final TextView[] values=new TextView[STATES.length], details=new TextView[STATES.length];
    private final MinimalStyle.Palette palette;
    private DashboardUsage previous;

    public UsagePanel(Context context){
        super(context);
        palette=MinimalStyle.palette(context);
        setOrientation(VERTICAL);
        addCards(0,2,false);
        LinearLayout heading=new LinearLayout(context);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.addView(text("Estimates",13,true),new LayoutParams(0,-2,1));
        heading.addView(MinimalStyle.icon(context,R.drawable.ic_setting_info,"Session usage and estimates",v->showUsageInfo()));
        addView(heading);
        addCards(2,STATES.length,true);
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
        totals+="\nScreen off in total  "+ReadingFormat.time(d.duration(OFF));
        for(int i=2;i<STATES.length;i++){
            double coverage=d.counterCoverage(STATES[i]);
            if(coverage>0 && coverage<100 && !d.mixed())
                totals+="\n"+LABELS[i]+" · mAh coverage  "+format(coverage,"%.1f%%");
        }
        long unknown=d.duration(TOTAL)-d.duration(ON)-d.duration(OFF);
        if(unknown>0)totals+="\nUnknown screen state  "+ReadingFormat.time(unknown);
        long missing=d.duration(OFF)-d.duration(AWAKE)-d.duration(SLEEP);
        if(missing>0)totals+="\nUnknown sleep state  "+ReadingFormat.time(missing);
        return totals+"\n\nThese totals cover recorded intervals with charge readings. They reset when you turn ION on and freeze when you turn it off. A dash means no reading."
                +"\n\nWhen a recording spans charging and discharging, the cards show time and keep the two charge totals here."
                +"\n\nEach estimate shows battery change, time and charge for one state. An asterisk marks partial charge readings."
                +"\n\nScreen off (awake) means the phone was still running with the screen off. Deep sleep is time the phone was suspended."
                +"\n\n~ marks estimates. ION divides readings that span screen states by time in each state.";
    }

    private TextView text(String label,int size,boolean bold){
        TextView t=new TextView(getContext());
        t.setText(label);t.setTextSize(size);t.setTextColor(bold?palette.fg:palette.muted);
        if(bold)t.setTypeface(null,Typeface.BOLD);
        return t;
    }
    private int dp(int n){return MinimalStyle.dp(getContext(),n);}
    private void addCards(int first,int end,boolean compact){
        LinearLayout row=new LinearLayout(getContext());
        row.setOrientation(HORIZONTAL);
        row.setBaselineAligned(false);
        if(!compact)row.setPadding(0,dp(8),0,0);
        for(int i=first;i<end;i++){
            LinearLayout cell=new LinearLayout(getContext());
            cell.setOrientation(VERTICAL);
            if(i==0){
                cell.setBackground(MinimalStyle.ripple(getContext(),MinimalStyle.card(getContext()),6));
                cell.setOnClickListener(v->showUsageInfo());
                cell.setTooltipText("Session usage");
            }else cell.setBackground(MinimalStyle.card(getContext()));
            int inset=dp(compact?4:10);
            cell.setPadding(inset,dp(compact?6:9),inset,dp(compact?6:9));
            TextView label=text(LABELS[i],compact?12:13,false);
            values[i]=text("—",compact?17:21,true);
            values[i].setPadding(0,dp(3),0,dp(2));
            details[i]=text("—",12,false);
            if(compact){
                label.setMinLines(2);
                label.setGravity(Gravity.CENTER);
                values[i].setGravity(Gravity.CENTER);
                details[i].setGravity(Gravity.CENTER);
                label.setIncludeFontPadding(false);
                values[i].setIncludeFontPadding(false);
                details[i].setIncludeFontPadding(false);
            }
            cell.addView(label);
            cell.addView(values[i]);
            cell.addView(details[i]);
            LayoutParams lp=new LayoutParams(0,-1,1);
            if(i!=first)lp.setMarginStart(dp(compact?6:8));
            row.addView(cell,lp);
        }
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
        for(int i=0;i<STATES.length;i++){
            int k=STATES[i];
            boolean compact=i>=2;
            String separator=compact?"\n":" · ";
            if(d.duration(i==1?OFF:k)==0){
                if(old==null||old.duration(i==1?OFF:k)!=0){
                    values[i].setText(i==1?ReadingFormat.time(0):format(0,"%.1f%%"));
                    String zero=compact?ReadingFormat.time(0)+separator+ReadingFormat.counterChange(0)
                            :ReadingFormat.counterChange(0)+separator+ReadingFormat.time(0);
                    details[i].setText(i==1?format(0,"%.0f%% of screen off"):zero);
                }
                continue;
            }
            boolean timeChanged=old==null||(old.duration(k)==0)!=(d.duration(k)==0)||old.duration(k)/60000!=d.duration(k)/60000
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
                boolean measured=Double.isFinite(d.observedMah(k));
                String charge=measured?format(d.observedMah(k),compact?"~%.1f mAh":"%.1f mAh"):"mAh —";
                boolean partial=measured && d.counterCoverage(k)<100;
                String note=compact?duration+separator+charge+(partial?"*":""):charge+separator+duration;
                if(!compact && partial)note+=" · "+format(d.counterCoverage(k),"%.0f%% covered");
                changed(details[i],d.mixed()?duration:note);
            }
        }
    }
}
