package com.ion.batterymonitor;

import java.util.Map;

/** Select a single coherent driver source for hardware capacity, never combine two gauges. */
final class HardwareHealth {
    final String source;
    final double full,design,cycles,retention;
    private HardwareHealth(String source,double full,double design,double cycles){
        this.source=source;this.full=full;this.design=design;this.cycles=cycles;
        double ratio=full/design;
        retention=Double.isFinite(ratio)&&ratio>=.2&&ratio<=1.3?100*ratio:Double.NaN;
    }
    static HardwareHealth from(Map<String,Double> values){
        if(values==null)return new HardwareHealth("",Double.NaN,Double.NaN,Double.NaN);
        String best="";int score=0;
        for(String source:new String[]{"battery","bms"}){
            int n=(Double.isFinite(get(values,source,"charge_full"))?2:0)
                  +(Double.isFinite(get(values,source,"charge_full_design"))?2:0)
                  +(Double.isFinite(get(values,source,"cycle_count"))?1:0);
            if(n>score){score=n;best=source;}
        }
        return new HardwareHealth(best,get(values,best,"charge_full"),get(values,best,"charge_full_design"),get(values,best,"cycle_count"));
    }
    static HardwareHealth current(android.content.Context context){
        RootSnapshots.Result cached=AccessMode.root(context)?RootSnapshots.hardware():null;
        return from(cached!=null&&cached.report!=null?cached.report.sensors:null);
    }
    static int designFor(android.content.Context context){
        int manual=context.getSharedPreferences("ui",android.content.Context.MODE_PRIVATE).getInt("design_mah",0);
        if(manual>0)return manual;
        double design=current(context).design;
        return Double.isFinite(design)&&design>=500&&design<=30000?(int)Math.round(design):0;
    }
    private static double get(Map<String,Double> values,String source,String name){
        Double value=values.get(source+"."+name);
        return value!=null&&Double.isFinite(value)&&value>=0&&(name.equals("cycle_count")||value>0)?value:Double.NaN;
    }
}
