package com.ion.batterymonitor.monitoring;

import java.util.Arrays;

/** Immutable qualified gauge estimates, newest first. No capacity is invented. */
public final class HealthReport {
    public final int designMah,count;
    public final double median,min,max,retention;
    public final String confidence;
    private final double[] estimates;
    private final long[] dates;
    public long date(int index){return dates[index];}
    HealthReport(int designMah,double[] estimates){this(designMah,estimates,new long[estimates.length]);}
    HealthReport(int designMah,double[] estimates,long[] dates){
        this.dates=dates.clone();
        this.designMah=designMah;this.estimates=estimates.clone();count=estimates.length;
        median=BatteryAnalysis.median(estimates);
        double[] sorted=estimates.clone();Arrays.sort(sorted);
        min=count==0?Double.NaN:sorted[0];max=count==0?Double.NaN:sorted[count-1];
        retention=designMah>0?median*100/designMah:Double.NaN;
        confidence=count==0?"No qualified samples":count<3?"Preliminary":count>=5&&(max-min)/median<=.1?"Consistent estimates":"Limited confidence";
    }
    /** Capacity repeatability, independent of the accuracy of the design rating. */
    public double spreadPercent(){
        return count>=2 && median>0?100*(max-min)/median:Double.NaN;
    }
    public String confidenceBand(){
        if(count<3)return "Learning";
        if(!(spreadPercent()<=10))return "Low";
        return count>=5?"High":"Moderate";
    }
    /** Compare nonoverlapping groups. A difference is not evidence of a specific cause. */
    public double capacityChange(){
        if(count<10)return Double.NaN;
        double latest=BatteryAnalysis.median(Arrays.copyOfRange(estimates,0,5));
        double prior=BatteryAnalysis.median(Arrays.copyOfRange(estimates,5,10));
        return prior>0?100*(latest-prior)/prior:Double.NaN;
    }
    /** Convert a copy so percentage forecasts and archived samples keep native units. */
    public HealthReport forDisplay(int ratedMah,int factor){
        if(factor==1&&ratedMah==designMah)return this;
        double[] scaled=estimates.clone();
        for(int i=0;i<scaled.length;i++)scaled[i]*=factor;
        return new HealthReport(ratedMah,scaled,dates);
    }
    public double estimate(int index){return estimates[index];}
}
