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
    private final TextView[] values=new TextView[TOTAL_STATES.length], coverageNotes=new TextView[TOTAL_STATES.length];
    private final ValuePair[] details=new ValuePair[TOTAL_STATES.length];
    private final TextView[] rates=new TextView[RATE_STATES.length];
    private final ValuePair awake,sleep;
    private final MinimalStyle.Palette palette;
    private DashboardUsage previous;
    private double previousCapacity=Double.NaN;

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
        if(d.knownTime(AWAKE))totals+="\nAwake with screen off  "+ReadingFormat.time(d.duration(AWAKE));
        if(d.knownTime(SLEEP))totals+="\nDeep sleep  "+ReadingFormat.time(d.duration(SLEEP))
                +(Double.isFinite(d.sleepShare())?format(d.sleepShare()," · %.0f%% of screen off"):"");
        long missing=d.duration(OFF)-d.duration(AWAKE)-d.duration(SLEEP);
        if(missing>0)totals+="\nUnknown sleep state  "+ReadingFormat.time(missing);
        totals+=Double.isFinite(previousCapacity)?"\nCapacity used  "+format(previousCapacity,"%.0f mAh")
                :"\nCapacity unavailable. Record longer charges or discharges, or set design capacity in Health.";
        return totals+"\n\nThese totals cover recorded intervals with charge readings. They reset when you turn ION on and freeze when you turn it off."
                +"\n\nUnclassified time means ION could not verify the screen state. It counts toward Total only. If you both charge and discharge, ↓ means charge used and ↑ means charge gained. Each card shows the directions with readings."
                +"\n\nHourly estimates restart when charging status changes. Each state needs at least one minute of charge readings covering half its time. A dash means there is too little data."
                +"\n\nAwake here means the phone was running with its screen off. Screen off (combined) includes that time and deep sleep."
                +"\n\n~ marks estimates. ION uses charge-counter changes divided by capacity and splits shared readings by time. Shared readings cannot tell how much power the phone used in each state.";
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
        coverageNotes[i]=text("",12,false);
        coverageNotes[i].setVisibility(GONE);
        cell.addView(coverageNotes[i]);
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
                && same(oldCapacity,capacity))return;
        if(!d.knownTime(state))view.show("Unknown","");
        else if(d.mixed())view.show(ReadingFormat.time(d.duration(state)),"");
        else if(d.duration(state)==0)view.show(DrainDisplay.percent(0),ReadingFormat.counterChange(0));
        else {
            double mah=d.observedMah(state);
            double points=d.displayPoints(state,capacity);
            if(Double.isFinite(points))view.show(DrainDisplay.estimatedPercent(points),DrainDisplay.charge(mah));
            else view.show(DrainDisplay.charge(mah),"");
        }
    }
    private void showDetails(int i,String left,String right,String coverage){
        details[i].show(left,right);
        changed(coverageNotes[i],coverage);
        coverageNotes[i].setVisibility(coverage.isEmpty()?GONE:VISIBLE);
    }
    private static void changed(TextView view,String value){if(!android.text.TextUtils.equals(view.getText(),value))view.setText(value);}
    private static boolean same(double a,double b){return Double.compare(a,b)==0;}
    private static String format(double n,String pattern){
        return Double.isFinite(n)?String.format(Locale.getDefault(),pattern,n):"—";
    }
    private static String flow(String arrow,double mah,double capacity){
        return arrow+(capacity>=500 && capacity<=30000
                ? DrainDisplay.estimatedPercent(mah*100/capacity)
                : format(mah,mah>=10?"~%.0f mAh":"~%.1f mAh"));
    }
    void update(DashboardUsage d,double capacity){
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
                long unknown=d.duration(TOTAL)-d.duration(ON)-d.duration(OFF);
                if(refresh || unknown/1000!=(old.duration(TOTAL)-old.duration(ON)-old.duration(OFF))/1000){
                    changed(values[i],"Unknown");
                    showDetails(i,ReadingFormat.time(unknown)+" unclassified","","");
                }
                continue;
            }
            long ms=d.duration(k);
            boolean timeChanged=refresh || (old.duration(k)==0)!=(ms==0) || old.duration(k)/60000!=ms/60000
                    || (ms<60000 && old.duration(k)/1000!=ms/1000);
            if(ms==0){
                if(timeChanged){
                    changed(values[i],format(0,"%.1f%%"));
                    showDetails(i,ReadingFormat.counterChange(0),ReadingFormat.time(0),"");
                }
                continue;
            }
            double points=d.displayPoints(k,capacity);
            if(!d.mixed() && (refresh || old.duration(k)==0 || !same(old.displayPoints(k,oldCapacity),points)
                    || (i==0 && Double.isFinite(old.points(TOTAL))!=Double.isFinite(d.points(TOTAL))))){
                boolean reported=i==0 && Double.isFinite(d.points(TOTAL));
                changed(values[i],reported?format(points,"%.1f%%"):DrainDisplay.estimatedPercent(points));
            }
            if(timeChanged || (d.mixed() && (!same(capacity,oldCapacity)
                    || !same(old.usedMah(k),d.usedMah(k)) || !same(old.gainedMah(k),d.gainedMah(k))))
                    || !same(old.observedMah(k),d.observedMah(k)) || !same(old.counterCoverage(k),d.counterCoverage(k))){
                String duration=ReadingFormat.time(ms);
                boolean measured=Double.isFinite(d.observedMah(k));
                String charge=measured?format(d.observedMah(k),i==0?"%.1f mAh":"~%.1f mAh"):"mAh —";
                String note="";
                if(measured && d.counterCoverage(k)<100){
                    double coverage=d.counterCoverage(k);
                    note=coverage>=99.5?"<100% covered":coverage<.5?"<1% covered":format(coverage,"%.0f%% covered");
                }
                if(d.mixed()){
                    double used=d.usedMah(k),gained=d.gainedMah(k);
                    boolean hasUse=Double.isFinite(used),hasGain=Double.isFinite(gained);
                    if(hasUse && hasGain){
                        if(used==0 && gained>0)hasUse=false;
                        else if(gained==0)hasGain=false;
                    }
                    String gain=hasGain?flow("↑ ",gained,capacity):"";
                    changed(values[i],hasUse?flow("↓ ",used,capacity):hasGain?gain:"—");
                    showDetails(i,hasUse && hasGain?gain:"",duration,note);
                }
                else showDetails(i,charge,duration,note);
            }
        }
    }
}
