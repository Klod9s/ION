package com.ion.batterymonitor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.ion.batterymonitor.monitoring.UsageTrends;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Two synchronized plots. Selecting a period changes only the readout and highlight. */
final class TrendCharts extends LinearLayout {
    private final MinimalStyle.Palette colors;
    private final TextView period,drain,peak;
    private final UsageTrends.Period[] periods;
    private final String[] dates;
    private final LinearLayout[] plots=new LinearLayout[2];

    TrendCharts(Context context,UsageTrends trends,boolean weekly){
        super(context);
        colors=MinimalStyle.palette(context);
        setOrientation(VERTICAL);
        int count=weekly?4:7,latest=-1;
        periods=new UsageTrends.Period[count];
        dates=new String[count];
        SimpleDateFormat date=new SimpleDateFormat("MMM d",Locale.getDefault());
        for(int i=0;i<count;i++){
            int index=count-1-i;
            UsageTrends.Period p=weekly?trends.week(index):trends.day(index);
            periods[i]=p;
            dates[i]=(weekly?"Week of ":"")+date.format(new Date(p.start));
            if(Double.isFinite(p.rate())||Double.isFinite(p.peak()))latest=i;
        }
        if(latest<0){
            TextView empty=label("No finished sessions with readings in this period.",14,false);
            empty.setPadding(0,dp(20),0,dp(20));
            addView(empty);
            period=drain=peak=null;
            return;
        }
        period=label("",14,true);
        period.setPadding(0,dp(14),0,0);
        period.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        addView(period);
        drain=plot(0,"Average drain",weekly);
        peak=plot(1,"Peak temperature",weekly);
        select(latest);
    }
    private int dp(int value){return MinimalStyle.dp(getContext(),value);}
    private TextView label(String text,int size,boolean strong){
        TextView v=new TextView(getContext());
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(strong?colors.fg:colors.muted);
        if(strong)v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }
    private TextView axisLabel(double value,String pattern){
        TextView axis=label(String.format(Locale.getDefault(),pattern,value),11,false);
        axis.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        axis.setMaxLines(1);
        axis.setAutoSizeTextTypeUniformWithConfiguration(8,11,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        return axis;
    }
    private String reading(int kind,int i){
        if(kind==0)return ReadingFormat.levelRate(periods[i].rate());
        double v=periods[i].peak();
        return Double.isFinite(v)?String.format(Locale.getDefault(),"%.1f °C",v):"—";
    }
    private void select(int index){
        period.setText(dates[index]);
        period.setContentDescription(dates[index]+", Average drain "+reading(0,index)+", Peak temperature "+reading(1,index));
        drain.setText(reading(0,index));
        peak.setText(reading(1,index));
        for(LinearLayout row:plots)if(row!=null){
            for(int i=0;i<row.getChildCount();i++){
                LinearLayout cell=(LinearLayout)row.getChildAt(i);
                cell.setSelected(i==index);
                ((TextView)cell.getChildAt(1)).setTextColor(i==index?colors.accent:colors.muted);
            }
        }
    }
    private TextView plot(int kind,String name,boolean weekly){
        LinearLayout title=new LinearLayout(getContext());
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(0,dp(10),0,dp(4));
        title.addView(label(name,13,false),new LayoutParams(0,-2,1));
        TextView value=label("",15,true);
        value.setTextColor(colors.accent);
        title.addView(value);
        addView(title);
        double[] values=new double[periods.length];
        double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
        for(int i=0;i<values.length;i++){
            double v=kind==0?periods[i].rate():periods[i].peak();
            values[i]=v;
            if(Double.isFinite(v)){min=Math.min(min,v);max=Math.max(max,v);}
        }
        if(!Double.isFinite(max)){
            addView(label(kind==0?"No recorded discharge":"No temperature readings",12,false));
            return value;
        }
        // Show a labelled, narrower temperature range. Drain always starts at zero.
        double low=kind==0?0:Math.floor(min/5)*5;
        double high=kind==0?Math.max(.1,Math.ceil(max*10)/10):Math.ceil(max/5)*5;
        if(kind==1){
            if(min==low)low-=5;
            if(high-low<10)high=low+10;
        }
        LinearLayout frame=new LinearLayout(getContext());
        frame.setBaselineAligned(false);
        frame.setLayoutDirection(LAYOUT_DIRECTION_LTR);
        LinearLayout axis=new LinearLayout(getContext());
        axis.setOrientation(VERTICAL);
        String pattern=kind==0?"%.1f":"%.0f";
        axis.addView(axisLabel(high,pattern),new LayoutParams(-1,dp(18)));
        axis.addView(new View(getContext()),new LayoutParams(1,0,1));
        axis.addView(axisLabel(low,pattern),new LayoutParams(-1,dp(18)));
        axis.setPadding(0,0,dp(4),0);
        frame.addView(axis,new LayoutParams(dp(40),dp(88)));
        LinearLayout row=plots[kind]=new LinearLayout(getContext());
        row.setBaselineAligned(false);
        SimpleDateFormat tick=new SimpleDateFormat(weekly?"MMM d":"d",Locale.getDefault());
        for(int i=0;i<values.length;i++){
            int index=i;
            LinearLayout cell=new LinearLayout(getContext());
            cell.setOrientation(VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setContentDescription(dates[i]+", "+name+", "+reading(kind,i));
            cell.setFocusable(true);
            cell.setBackground(MinimalStyle.ripple(getContext(),null,6));
            cell.setOnClickListener(v->select(index));
            cell.addView(new Bar(getContext(),(values[i]-low)/(high-low)),new LayoutParams(-1,dp(88)));
            TextView day=label(tick.format(new Date(periods[i].start)),11,false);
            day.setGravity(Gravity.CENTER);
            day.setMaxLines(1);
            day.setAutoSizeTextTypeUniformWithConfiguration(8,11,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            day.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            cell.addView(day,new LayoutParams(-1,dp(22)));
            row.addView(cell,new LayoutParams(0,-2,1));
        }
        frame.addView(row,new LayoutParams(0,-2,1));
        addView(frame);
        return value;
    }
    private final class Bar extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float fraction;
        Bar(Context context,double fraction){super(context);this.fraction=(float)fraction;}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),base=getHeight()-dp(7),range=base-dp(7);
            paint.setColor(colors.line);
            for(int j=0;j<3;j++)c.drawRect(0,base-range*j/2,w,base-range*j/2+dp(1),paint);
            paint.setColor(isSelected()?colors.accent:colors.muted);
            if(!Float.isFinite(fraction)){
                c.drawRect(w*.35f,base-dp(2),w*.65f,base,paint);
            }else if(fraction==0){
                c.drawCircle(w/2,base-dp(3),dp(3),paint);
            }else{
                float half=Math.min(w*.32f,dp(17));
                c.drawRoundRect(w/2-half,base-Math.max(dp(3),range*fraction),w/2+half,base,dp(4),dp(4),paint);
            }
        }
    }
}
