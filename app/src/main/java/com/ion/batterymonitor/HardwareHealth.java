package com.ion.batterymonitor;

import com.ion.batterymonitor.telemetry.ChargeCounter;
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
    // Read once per process, off the UI thread. Never treat the live charge counter
    // or learned full-charge capacity as the original battery specification.
    private static volatile int profile,voltageMv;
    private static volatile double gauge=Double.NaN;
    private static volatile int automatic=-1;
    static boolean detectionPending(){return automatic<0;}

    static int ratedMah(double value){
        return Double.isFinite(value)&&value>=500&&value<=30000?(int)Math.round(value):0;
    }
    static int driverMah(double value){
        return ratedMah(value>=500000?value/1000d:value);
    }
    static synchronized void detect(android.content.Context context){
        if(automatic>=0)return;
        int result=0;
        for(String source:new String[]{"battery","bms"}){
            String path="/sys/class/power_supply/"+source+"/charge_full_design";
            try(java.io.BufferedReader reader=new java.io.BufferedReader(new java.io.FileReader(path))){
                String line=reader.readLine();
                if(line!=null)result=driverMah(Double.parseDouble(line.trim()));
            }catch(java.io.IOException|SecurityException|NumberFormatException ignored){}
            if(result>0)break;
        }
        profile=profileMah(context.getResources());
        // One sticky snapshot, no additional sampling loop. Only use the charge counter
        // to distinguish reported units, never as the original rated capacity.
        try{
            android.content.Intent b=context.registerReceiver(null,
                    new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));
            if(b!=null){
                voltageMv=b.getIntExtra(android.os.BatteryManager.EXTRA_VOLTAGE,0);
                int level=b.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL,-1);
                int scale=b.getIntExtra(android.os.BatteryManager.EXTRA_SCALE,0);
                android.os.BatteryManager bm=context.getSystemService(android.os.BatteryManager.class);
                if(bm!=null && scale>0 && level>=scale*.2 && level<=scale){
                    long raw=bm.getLongProperty(android.os.BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
                    long q=ChargeCounter.microampHours(raw,100.0*level/scale,ChargeCounter.Unit.UNKNOWN);
                    if(q>0 && q<=100_000_000)gauge=q/1000d*scale/level;
                }
            }
        }catch(RuntimeException ignored){ /* Optional driver evidence. */ }
        automatic=result;
    }
    @android.annotation.SuppressLint("DiscouragedApi")
    private static int profileMah(android.content.res.Resources resources){
        try{
            int id=resources.getIdentifier("power_profile","xml","android");
            if(id==0)return 0;
            try(android.content.res.XmlResourceParser parser=resources.getXml(id)){
                while(parser.next()!=org.xmlpull.v1.XmlPullParser.END_DOCUMENT){
                    if(parser.getEventType()==org.xmlpull.v1.XmlPullParser.START_TAG
                            &&"item".equals(parser.getName())
                            &&"battery.capacity".equals(parser.getAttributeValue(null,"name"))){
                        return ratedMah(Double.parseDouble(parser.nextText().trim()));
                    }
                }
            }
        }catch(java.io.IOException|org.xmlpull.v1.XmlPullParserException|RuntimeException ignored){}
        return 0;
    }
    private static int driverFor(android.content.Context context){
        if(AccessMode.root(context)){
            RootSnapshots.Result cached=RootSnapshots.hardware();
            if(cached!=null&&cached.report!=null&&cached.report.sensors!=null){
                for(String source:new String[]{"battery","bms"}){
                    int design=driverMah(get(cached.report.sensors,source,"charge_full_design"));
                    if(design>0)return design;
                }
            }
        }
        return Math.max(0,automatic);
    }
    static CellCapacity.Mode mode(android.content.Context context){
        String value=context.getSharedPreferences("ui",0).getString("cell_mode","AUTO");
        try{return CellCapacity.Mode.valueOf(value);}
        catch(IllegalArgumentException invalid){return CellCapacity.Mode.AUTO;}
    }
    static CellCapacity cells(android.content.Context context){
        int manual=context.getSharedPreferences("ui",0).getInt("design_mah",0);
        int driver=driverFor(context);
        return CellCapacity.resolve(mode(context),voltageMv,driver,profile,manual,gauge);
    }
    // Drain calculations divide raw counter deltas by a capacity in matching units.
    static int designFor(android.content.Context context){return cells(context).counterDesign();}
    private static double get(Map<String,Double> values,String source,String name){
        Double value=values.get(source+"."+name);
        return value!=null&&Double.isFinite(value)&&value>=0&&(name.equals("cycle_count")||value>0)?value:Double.NaN;
    }
}
