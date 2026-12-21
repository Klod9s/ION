package com.ion.batterymonitor;

import java.util.Locale;

/** Shares use the full session as denominator, including any unclassified time. */
final class TimeSplit {
    final double first,second,unknown;
    final String left,right,gap;

    TimeSplit(double total,double a,double b){
        boolean valid=Double.isFinite(total)&&total>0&&a>=0&&b>=0&&a+b<=total;
        first=valid?a/total:0;
        second=valid?b/total:0;
        unknown=valid?total-a-b:Double.NaN;
        double leftPercent=valid?100*a/total:Double.NaN;
        int start=(int)Math.round(leftPercent);
        int end=unknown==0?start:(int)Math.round(100*(total-b)/total);
        left=percent(leftPercent);
        right=valid?label(100*second,100-end):"—";
        gap=unknown>0?label(100*unknown/total,end-start):"";
    }
    static String percent(double value){
        return value>=0&&value<=100?label(value,(int)Math.round(value)):"—";
    }
    private static String label(double value,int rounded){
        if(rounded==0&&value>0)return "<1%";
        if(rounded==100&&value<100)return ">99%";
        return String.format(Locale.getDefault(),"%d%%",rounded);
    }
}
