package com.ion.batterymonitor;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.LinearLayout.LayoutParams;
import android.widget.TextView;
import com.ion.batterymonitor.monitoring.SessionEntry;
import static com.ion.batterymonitor.ReadingFormat.time;

/** Duration bars and measured charge share a card, but use different denominators. */
final class SessionBreakdown {
    final LinearLayout content;
    private final Context context;
    private final SessionEntry entry;
    private final MinimalStyle.Palette palette;
    private final TimeSplit screen,sleep;
    private final double on,off;
    private TextView onPercent,offPercent;

    SessionBreakdown(Context context,SessionEntry entry){
        this.context=context;
        this.entry=entry;
        palette=MinimalStyle.palette(context);
        content=new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        screen=new TimeSplit(entry.summary.duration,entry.onMs,entry.offMs);
        sleep=new TimeSplit(entry.offMs,entry.offSleepMs,entry.offAwakeMs);
        on=entry.screenMah(true);
        off=entry.screenMah(false);
        boolean incomplete=screen.unknown!=0 || (entry.offMs>0 && sleep.unknown!=0)
                || (entry.directional() && ((entry.onMs>0 && (!Double.isFinite(on)||entry.onMs>entry.screenCovered(true)))
                || (entry.offMs>0 && (!Double.isFinite(off)||entry.offMs>entry.screenCovered(false)))));
        if(entry.summary.plug!=null){
            incomplete=screen.unknown!=0 || (entry.offMs>0 && sleep.unknown!=0)
                    || entry.screenCovered(true)+entry.screenCovered(false)<entry.rateTime();
        }
        if(incomplete && entry.summary.duration>0){
            TextView notice=label("Partial data",false);
            notice.setTextColor(palette.accent);
            notice.setPadding(dp(9),dp(3),dp(9),dp(3));
            notice.setBackground(MinimalStyle.solid(context,palette.selection,0,12));
            LayoutParams chip=new LayoutParams(-2,-2);chip.bottomMargin=dp(10);
            content.addView(notice,chip);
        }
        if(Double.isFinite(screen.unknown))
            content.addView(new TimeSplitBar(context,screen,"Screen on","Screen off"),new LayoutParams(-1,-2));
        boolean amounts=Double.isFinite(on)||Double.isFinite(off);
        if(amounts){
            captions("Screen on","Screen off");
            tableRow("Screen","Time","Charging".equals(entry.summary.mode)?"Gain":"Usage","mAh",true);
            onPercent=tableRow("On",time(entry.onMs),"—",DrainDisplay.chargeNumber(on),false);
            offPercent=tableRow("Off",time(entry.offMs),"—",DrainDisplay.chargeNumber(off),false);
            setReference(entry.dischargeReference());
        }else{
            captions("Screen on · "+time(entry.onMs),"Screen off · "+time(entry.offMs));
        }
        if(entry.offMs>0){
            TextView title=label("Screen-off activity",true);
            title.setPadding(0,dp(14),0,dp(8));content.addView(title);
            if(Double.isFinite(sleep.unknown))
                content.addView(new TimeSplitBar(context,sleep,"Deep sleep","Awake"),new LayoutParams(-1,-2));
            captions("Deep sleep · "+time(entry.offSleepMs),"Awake · "+time(entry.offAwakeMs));
        }
    }

    boolean needsCapacity(){
        return onPercent!=null && !Double.isFinite(entry.dischargeReference());
    }
    void setReference(double capacity){
        onPercent.setText(DrainDisplay.estimatedUse(on,capacity));
        offPercent.setText(DrainDisplay.estimatedUse(off,capacity));
    }
    private int dp(int n){return MinimalStyle.dp(context,n);}
    private TextView label(String text,boolean bold){
        TextView t=new TextView(context);
        t.setText(text);t.setTextSize(bold?14:12);t.setTextColor(bold?palette.fg:palette.muted);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    private void captions(String first,String second){
        LinearLayout row=new LinearLayout(context);
        row.setLayoutDirection(LinearLayout.LAYOUT_DIRECTION_LTR);
        row.setPadding(0,dp(5),0,dp(3));
        row.addView(label(first,false),new LayoutParams(0,-2,1));
        TextView right=label(second,false);right.setGravity(Gravity.END);
        row.addView(right,new LayoutParams(0,-2,1));
        content.addView(row);
    }
    private TextView tableRow(String state,String duration,String percent,String charge,boolean header){
        LinearLayout row=new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0,dp(header?8:5),0,dp(3));
        TextView name=label(state,!header),elapsed=label(duration,!header);
        TextView usage=label(percent,!header),mah=label(charge,!header);
        row.addView(name,new LayoutParams(0,-2,.8f));
        elapsed.setGravity(Gravity.END);usage.setGravity(Gravity.END);mah.setGravity(Gravity.END);
        row.addView(elapsed,new LayoutParams(0,-2,1.15f));
        row.addView(usage,new LayoutParams(0,-2,1));
        row.addView(mah,new LayoutParams(0,-2,1.05f));
        content.addView(row);
        return usage;
    }
    String info(){
        String details="The first bar shows screen time as a share of the whole session. Stripes mark unknown time.";
        if(screen.unknown>0)details+="\nUnknown screen time  "+time(screen.unknown)+" ("+screen.gap+")";
        if(entry.offMs>0){
            details+="\n\nDeep sleep is time suspended with the screen off. Awake is the rest of the known screen-off time.";
            double unknown=entry.offMs-(entry.offSleepMs>0?entry.offSleepMs:0)-(entry.offAwakeMs>0?entry.offAwakeMs:0);
            if(unknown>0)details+="\nUnknown sleep state  "+time(unknown);
        }
        if(entry.summary.plug!=null)
            details+="\n\nScreen time covers the connection. Charge is measured only while charging.";
        if(entry.directional()){
            details+="\n\nPartial data means some time or charge could not be assigned. A dash means unavailable.";
            if(entry.hasSharedReadings())
                details+="\n\nLike Monitor, the table includes estimates for readings shared across screen states. ION splits them by time when it observes the transition. The direct readings below exclude shared intervals.";
            details+="\n\n"+coverage("Screen on",entry.onCovered,entry.onMs,entry.exclusiveMah(true))
                    +"\n\n"+coverage("Screen off",entry.offCovered,entry.offMs,entry.exclusiveMah(false));
        }
        return details;
    }
    private static String coverage(String label,double covered,double duration,double mah){
        if(!(duration>0) || !Double.isFinite(covered))return label+"  —";
        return label+"  ·  "+time(covered)+" measured ("+DrainDisplay.coverage(100*covered/duration)+")"
                +"\nCharge  "+DrainDisplay.charge(mah)
                +"\nAverage current  "+ReadingFormat.current(covered>0?mah*3600000/covered:Double.NaN);
    }
}
