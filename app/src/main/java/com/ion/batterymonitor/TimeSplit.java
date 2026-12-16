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
        int start=(int)Math.round(100*first);
        int end=unknown==0?start:(int)Math.round(100*(1-second));
        left=valid?label(first,start):"—";
        right=valid?label(second,100-end):"—";
        gap=unknown>0?label(unknown/total,end-start):"";
    }
    private static String label(double part,int rounded){
        if(rounded==0&&part>0)return "<1%";
        if(rounded==100&&part<1)return ">99%";
        return String.format(Locale.getDefault(),"%d%%",rounded);
    }
}
