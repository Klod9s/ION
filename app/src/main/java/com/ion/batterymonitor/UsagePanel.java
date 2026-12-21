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
    private static final int[] TOTAL_STATES={TOTAL,ON,OFF};
    private static final int[] RATE_STATES={ON,OFF};
    private final TextView[] values=new TextView[TOTAL_STATES.length];
    private final ValuePair[] details=new ValuePair[TOTAL_STATES.length];
    private final TextView[] rates=new TextView[RATE_STATES.length];
    private final ValuePair awake,sleep;
    private final MinimalStyle.Palette palette;
    private DashboardUsage previous;
    private double previousCapacity=Double.NaN;
    private boolean gaugeEstimate;

    UsagePanel(Context context,TextView estimates){
        super(context);
        palette=MinimalStyle.palette(context);
        setOrientation(VERTICAL);
        LinearLayout top=cardRow();
        addTotal(top,0,"Total");
        LinearLayout split=card(top);
        awake=splitValue(split,"Awake (screen off)");
        sleep=splitValue(split,"Deep sleep");
        LinearLayout screen=cardRow();
        addTotal(screen,1,"Screen on");
        addTotal(screen,2,"Screen off (combined)");
        estimates.setPadding(0,dp(18),0,0);
        addView(estimates);
        addRates();
        update(EMPTY,Double.NaN,false);
    }

    private void showUsageInfo(){
        new MinimalStyle.Builder(getContext()).setTitle("Session usage")
                .setMessage(usageInfo()).setPositiveButton(android.R.string.ok,null).show();
    }

    private String usageInfo(){
        DashboardUsage d=previous;
        String totals="Charge gained  "+ReadingFormat.counterChange(d.gainedMah())
                +"\nCharge used  "+ReadingFormat.counterChange(d.usedMah());
        for(int state:TOTAL_STATES){
            double coverage=d.counterCoverage(state);
            if(coverage<100){
                String label=state==TOTAL?"Total":state==ON?"Screen on":"Screen off";
                totals+="\n"+label+" counter coverage  "+DrainDisplay.coverage(coverage);
            }
        }
        long unknown=d.duration(TOTAL)-d.duration(ON)-d.duration(OFF);
        if(unknown>0)totals+="\nUnknown screen state  "+ReadingFormat.time(unknown);
        if(d.knownTime(AWAKE))totals+="\nAwake with screen off  "+ReadingFormat.time(d.duration(AWAKE));
        if(d.knownTime(SLEEP))totals+="\nDeep sleep  "+ReadingFormat.time(d.duration(SLEEP))
                +(Double.isFinite(d.sleepShare())?" · "+TimeSplit.percent(d.sleepShare())+" of screen off":"");
        long missing=d.duration(OFF)-d.duration(AWAKE)-d.duration(SLEEP);
        if(missing>0)totals+="\nUnknown sleep state  "+ReadingFormat.time(missing);
        WakeReadings wakes=d.wakeReadings();
        if(wakes!=null){
            totals+="\n\nWake checks  "+wakes.count+" · "+wakes.unchanged+" with no counter drop at wake"
                    +"\nLargest first drop after wake  "+format(wakes.afterMah,"%.2f mAh")
                    +" in "+format(wakes.afterMs/1000.0,"%.2f s")
                    +"\nPreceding screen-off interval  "+format(wakes.beforeMah,"%.2f mAh")
                    +" in "+ReadingFormat.time(wakes.beforeMs)
                    +"\nThis can include screen use or a delayed counter update.";
        }
        if(Double.isFinite(d.dischargeReference())){
            totals+="\n\nPercentages and hourly rates divide the battery level drop in proportion to the mAh recorded in each state.";
        }else if(d.duration(TOTAL)>0){
            totals+=Double.isFinite(previousCapacity)?(gaugeEstimate?"\nGauge estimate  ":"\nCapacity used  ")+format(previousCapacity,"%.0f mAh")
                    :"\nCapacity unavailable. Record longer charges or discharges, or set design capacity in Health.";
            if(gaugeEstimate)totals+="\nION estimates full capacity from remaining charge and battery level. You can enter the rated capacity in Health.";
            totals+="\n\nScreen percentages use charge readings and capacity. They can differ from the reported battery level change. Average usage uses the recorded level drop when available.";
        }
        return totals+"\n\nCards reset when a session starts. While plugged in, pauses and time at full stay in the same session. Previous sessions are saved in Sessions. Stopping monitoring freezes the last readings."
                +"\n\nHourly estimates exclude pauses and time at full. Each screen state needs at least one minute of readings covering half its active time. A dash means there is too little data."
                +"\n\nScreen off includes awake time with the screen off and deep sleep. If a screen transition is missed, ION counts confirmed suspend time but leaves the interval’s charge out of the screen breakdown."
                +"\n\nAwake and deep sleep consumption are estimates. "+(d.usedSleepHistory()
                ?"ION used this phone’s past sleep drain to help split shared readings."
                :"ION split shared readings by time. No sleep history adjustment was applied.");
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
    private LinearLayout cardRow(){
        LinearLayout row=new LinearLayout(getContext());
        row.setBaselineAligned(false);
        row.setPadding(0,dp(8),0,0);
        addView(row);
        return row;
    }
    private void addTotal(LinearLayout row,int i,String label){
        LinearLayout cell=card(row);
        cell.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=text(label,13,false);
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
        details[i]=new ValuePair(getContext(),12,12,false);
        cell.addView(details[i],new LayoutParams(-1,-2));
    }
    private ValuePair splitValue(LinearLayout cell,String label){
        TextView title=text(label,12,false);
        if(cell.getChildCount()>0)title.setPadding(0,dp(8),0,0);
        cell.addView(title);
        ValuePair value=new ValuePair(getContext(),14,13,true);
        cell.addView(value,new LayoutParams(-1,-2));
        return value;
    }
    private final class ValuePair extends LinearLayout {
        private final TextView primary,secondary;

        ValuePair(Context context,int primarySize,int secondarySize,boolean bold){
            super(context);
            primary=text("—",primarySize,bold);
            secondary=text("",secondarySize,false);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(0,dp(2),0,0);
            addView(primary,new LayoutParams(-2,-2,1));
            addView(secondary,new LayoutParams(-2,-2));
        }

        void show(String value,String other){
            changed(primary,value);
            changed(secondary,other);
            secondary.setVisibility(other.isEmpty()?GONE:VISIBLE);
        }

        @Override protected void onMeasure(int widthSpec,int heightSpec){
            // Stack long readings instead of squeezing the two units together.
            int gap=dp(8);
            boolean stack=secondary.getVisibility()==VISIBLE && MeasureSpec.getMode(widthSpec)!=MeasureSpec.UNSPECIFIED
                    && Math.ceil(android.text.Layout.getDesiredWidth(primary.getText(),primary.getPaint()))
                    +Math.ceil(android.text.Layout.getDesiredWidth(secondary.getText(),secondary.getPaint()))
                    +gap>MeasureSpec.getSize(widthSpec);
            setOrientation(stack?VERTICAL:HORIZONTAL);
            secondary.setPaddingRelative(stack?0:gap,0,0,0);
            super.onMeasure(widthSpec,heightSpec);
        }
    }
    private void addRates(){
        LinearLayout row=cardRow();
        for(int i=0;i<RATE_STATES.length;i++){
            LinearLayout cell=card(row);
            cell.setGravity(Gravity.CENTER_VERTICAL);
            cell.addView(text(i==0?"Screen on":"Screen off (combined)",13,false));
            TextView rate=text("—",21,true);
            rate.setMaxLines(1);
            rate.setAutoSizeTextTypeUniformWithConfiguration(12,21,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            rate.setPadding(0,dp(3),0,dp(2));
            cell.addView(rate,new LayoutParams(-1,-2));
            rates[i]=rate;
        }
    }
    private void updateSplit(ValuePair view,int state,DashboardUsage d,double capacity,DashboardUsage old,double oldCapacity){
        if(old!=null && old.knownTime(state)==d.knownTime(state) && old.mixed()==d.mixed()
                && old.duration(state)==d.duration(state) && same(old.observedMah(state),d.observedMah(state))
                && same(old.displayPoints(state,oldCapacity),d.displayPoints(state,capacity)))return;
        if(!d.knownTime(state))view.show("—","");
        else if(d.mixed())view.show(ReadingFormat.time(d.duration(state)),"");
        else if(d.duration(state)==0)view.show(DrainDisplay.percent(0),ReadingFormat.counterChange(0));
        else {
            double mah=d.observedMah(state);
            double points=d.displayPoints(state,capacity);
            if(Double.isFinite(points))view.show(DrainDisplay.estimatedPercent(points),DrainDisplay.charge(mah));
            else view.show(DrainDisplay.charge(mah),"");
        }
    }
    private static void changed(TextView view,String value){if(!android.text.TextUtils.equals(view.getText(),value))view.setText(value);}
    private static boolean same(double a,double b){return Double.compare(a,b)==0;}
    private static String format(double n,String pattern){
        return Double.isFinite(n)?String.format(Locale.getDefault(),pattern,n):"—";
    }
    void update(DashboardUsage d,double capacity,boolean useGauge){
        gaugeEstimate=useGauge;
        if(previous==d && same(previousCapacity,capacity))return;
        DashboardUsage old=previous;
        double oldCapacity=previousCapacity;
        previous=d;
        previousCapacity=capacity;
        updateSplit(awake,AWAKE,d,capacity,old,oldCapacity);
        updateSplit(sleep,SLEEP,d,capacity,old,oldCapacity);
        boolean empty=d.duration(TOTAL)==0;
        for(int i=0;i<RATE_STATES.length;i++){
            int state=RATE_STATES[i];
            double rate=d.rate(state,capacity);
            if(old==null || (old.duration(TOTAL)==0)!=empty || !same(old.rate(state,oldCapacity),rate))
                changed(rates[i],empty?ReadingFormat.levelRate(0):DrainDisplay.estimatedRate(rate));
        }
        for(int i=0;i<TOTAL_STATES.length;i++){
            int k=TOTAL_STATES[i];
            boolean known=d.knownTime(k);
            boolean refresh=old==null || known!=old.knownTime(k) || old.mixed()!=d.mixed();
            if(!known){
                if(refresh){changed(values[i],"—");details[i].show("—","");}
                continue;
            }
            long ms=d.duration(k);
            boolean timeChanged=refresh || (old.duration(k)==0)!=(ms==0) || old.duration(k)/60000!=ms/60000
                    || (ms<60000 && old.duration(k)/1000!=ms/1000);
            if(ms==0){
                if(timeChanged){
                    changed(values[i],format(0,"%.1f%%"));
                    details[i].show(ReadingFormat.counterChange(0),ReadingFormat.time(0));
                }
                continue;
            }
            double points=d.displayPoints(k,capacity);
            if(refresh || old.duration(k)==0 || !same(old.displayPoints(k,oldCapacity),points)
                    || (i==0 && Double.isFinite(old.points(TOTAL))!=Double.isFinite(d.points(TOTAL)))){
                boolean reported=i==0 && Double.isFinite(d.points(TOTAL));
                changed(values[i],reported?format(points,"%.1f%%"):DrainDisplay.estimatedPercent(points));
            }
            if(timeChanged || !same(old.observedMah(k),d.observedMah(k))){
                double mah=d.observedMah(k);
                details[i].show(!d.mixed() && Double.isFinite(mah)?DrainDisplay.charge(mah):"mAh —",ReadingFormat.time(ms));
            }
        }
    }
}
