package com.ion.batterymonitor;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.ion.batterymonitor.monitoring.DashboardUsage;
import static com.ion.batterymonitor.monitoring.DashboardUsage.*;
import java.util.Locale;

/** Snapshot of the whole recording, independent of discharge history filters. */
final class UsagePanel extends LinearLayout {
    private final MinimalStyle.Palette palette;

    UsagePanel(Context context,DashboardUsage data){
        super(context);
        palette=MinimalStyle.palette(context);
        setOrientation(VERTICAL);
        setPadding(dp(20),dp(8),dp(20),dp(8));
        boolean empty=data.duration(TOTAL)==0;
        addView(text(empty?"Totals start with the first recorded interval.":"Since monitoring started, including charging and discharging.",false));
        interval("Total",data,TOTAL);
        row("Charge gained",ReadingFormat.counterChange(empty?0:data.gainedMah()));
        row("Charge used",ReadingFormat.counterChange(empty?0:data.usedMah()));
        interval("Screen on",data,ON);
        interval("Screen off",data,OFF);
        long unknown=data.duration(TOTAL)-data.duration(ON)-data.duration(OFF);
        if(unknown>0)row("Unknown screen state",ReadingFormat.time(unknown));

        if(data.duration(AWAKE)+data.duration(SLEEP)>0){
            TextView title=text("While the screen was off",true);
            title.setPadding(0,dp(16),0,dp(4));
            addView(title);
            addView(text("The phone can stay awake for background work. Deep sleep is time spent suspended.",false));
            interval("Phone awake",data,AWAKE);
            interval("Deep sleep",data,SLEEP);
            double share=data.sleepShare();
            if(Double.isFinite(share))row("Share spent asleep",String.format(Locale.getDefault(),"%.0f%%",share));
        }
        long missing=data.duration(OFF)-data.duration(AWAKE)-data.duration(SLEEP);
        if(missing>0)row("Unknown sleep state",ReadingFormat.time(missing));
        if(empty)return;
        TextView note=text("~ marks estimates based on time in each state. Charge totals include only intervals with readings. A dash means unavailable.",false);
        note.setPadding(0,dp(12),0,0);
        addView(note);
    }

    private void interval(String label,DashboardUsage data,int state){
        long duration=data.duration(state);
        row(label,ReadingFormat.time(duration));
        if(duration==0||data.mixed())return;
        String prefix=state==TOTAL?"":"~";
        StringBuilder detail=new StringBuilder();
        double points=data.points(state),mah=data.observedMah(state);
        if(Double.isFinite(points))detail.append(prefix).append(DrainDisplay.percent(points));
        if(Double.isFinite(mah)){
            if(state!=TOTAL){
                if(detail.length()>0)detail.append(" · ");
                detail.append(prefix).append(ReadingFormat.counterChange(mah));
            }
            double coverage=data.counterCoverage(state);
            if(coverage<100){
                if(detail.length()>0)detail.append(" · ");
                detail.append(DrainDisplay.percent(coverage)).append(" covered");
            }
        }
        if(detail.length()>0)addView(text(detail.toString(),false));
    }

    private void row(String label,String value){
        LinearLayout line=new LinearLayout(getContext());
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(0,dp(10),0,dp(2));
        line.addView(text(label,false),new LayoutParams(0,-2,1));
        line.addView(text(value,true));
        addView(line);
    }

    private TextView text(String label,boolean bold){
        TextView t=new TextView(getContext());
        t.setText(label);t.setTextSize(bold?15:13);t.setTextColor(bold?palette.fg:palette.muted);
        if(bold)t.setTypeface(null,Typeface.BOLD);
        return t;
    }
    private int dp(int n){return MinimalStyle.dp(getContext(),n);}
}
