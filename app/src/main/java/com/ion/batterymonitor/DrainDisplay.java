package com.ion.batterymonitor;

import android.content.Context;
import java.util.Locale;

/** Display preference only. Percent is a share of the explicitly labeled report total. */
final class DrainDisplay {
    private DrainDisplay(){}
    static boolean percent(Context c){return c.getSharedPreferences("ui",Context.MODE_PRIVATE).getBoolean("drain_percent",false);}
    static void setPercent(Context c,boolean value){c.getSharedPreferences("ui",Context.MODE_PRIVATE).edit().putBoolean("drain_percent",value).apply();}
    static boolean rootPercent(Context c){return c.getSharedPreferences("ui",Context.MODE_PRIVATE).getBoolean("root_drain_percent",false);}
    static void setRootPercent(Context c,boolean value){c.getSharedPreferences("ui",Context.MODE_PRIVATE).edit().putBoolean("root_drain_percent",value).apply();}
    static double share(double amount,double total){
        return Double.isFinite(amount)&&amount>=0&&Double.isFinite(total)&&total>0?100*amount/total:Double.NaN;
    }
    static String format(double amount,double total,boolean percent){
        if(!percent)return ReadingFormat.counterChange(amount);
        double value=share(amount,total);
        return Double.isFinite(value)?String.format(Locale.getDefault(),"%.1f%%",value):"—";
    }
}
