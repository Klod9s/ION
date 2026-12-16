package com.ion.batterymonitor;

import java.util.Locale;

/** Display preference only. Percent is a share of the explicitly labeled report total. */
final class DrainDisplay {
    private DrainDisplay(){}
    static double share(double amount,double total){
        return Double.isFinite(amount)&&amount>=0&&Double.isFinite(total)&&total>0?100*amount/total:Double.NaN;
    }
    static String format(double amount,double total,boolean percent){
        if(!percent)return ReadingFormat.counterChange(amount);
        return percent(share(amount,total));
    }
    static String estimatedUse(double mah,double capacity){
        return estimatedPercent(share(mah,capacity));
    }
    static String charge(double mah){
        if(!Double.isFinite(mah)||mah<0)return "—";
        return mah>0&&mah<.05?"<"+ReadingFormat.counterChange(.1):ReadingFormat.counterChange(mah);
    }
    static String amount(double mah,double capacity){
        String charge=charge(mah);
        double points=share(mah,capacity);
        return Double.isFinite(points)?estimatedPercent(points)+" · "+charge:charge;
    }
    static String estimatedPercent(double value){
        if(!Double.isFinite(value))return "—";
        if(value>0&&value<0.05)return "<"+percent(0.1);
        return "~"+percent(value);
    }
    static String estimatedRate(double rate){
        if(!Double.isFinite(rate)||rate<0)return "—";
        if(rate>0&&rate<0.005)return "<"+ReadingFormat.levelRate(0.01);
        return "~"+ReadingFormat.levelRate(rate);
    }
    static String percent(double value){
        return Double.isFinite(value)?String.format(Locale.getDefault(),"%.1f%%",value):"—";
    }
}
