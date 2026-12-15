package com.ion.batterymonitor.monitoring;

import com.ion.batterymonitor.telemetry.BatterySnapshot;
import com.ion.batterymonitor.telemetry.CurrentCalibration;
import java.util.Map;

public final class AnalysisChecks {
    private static int checks;
    private static void check(boolean ok){if(!ok)throw new AssertionError("Analysis check "+(checks+1));checks++;}
    private static BatterySnapshot s(long t,long q,double level,String mode){
        return new BatterySnapshot(t,0,q,level,"Charging".equals(mode)?1000:-1000,4,30,mode,"test","uA");
    }
    public static void run(){
        checks=0;
        BatterySnapshot a=s(1000,2000000,40,"Discharging");
        BatterySnapshot b=s(61000,1990000,39,"Discharging");
        BatterySnapshot c=s(121000,1985000,38,"Discharging");
        BatterySnapshot d=s(181000,1980000,38,"Discharging");
        BatteryAnalysis x=new BatteryAnalysis(a,1000,true);
        x.add(a,b,61000,true,false);
        x.add(b,c,71000,false,true);
        x.add(c,d,81000,false,false);
        check(x.onMs==60000&&x.offMs==60000);
        check(x.onMah==10&&x.offMah==5);
        check(x.onCounterMs==60000&&x.offCounterMs==60000);
        check(x.sleepMs==100000&&x.awakeMs==80000);
        check(x.peakWatts==4&&x.maxTemp==30);
        check(x.counterReliable);
        x.add(d,s(241000,4000000,38,"Discharging"),141000,false,false);
        check(!x.counterReliable&&x.offCounterMs==60000);
        check(BatteryAnalysis.capacity(20,80,1000000,4000000,3600000,true)==5000);
        check(Double.isNaN(BatteryAnalysis.capacity(20,39,1000000,1950000,3600000,true)));
        check(Double.isNaN(BatteryAnalysis.capacity(20,80,1000000,4000000,3600000,false)));
        check(Double.isNaN(BatteryAnalysis.capacity(20,80,CurrentCalibration.MISSING,4000000,3600000,true)));
        check(Double.isNaN(BatteryAnalysis.capacity(20,80,1000000,4000000,599999,true)));
        check(BatteryAnalysis.median(new double[]{5000,4000,6000})==5000);
        check(BatteryAnalysis.median(new double[]{4000,6000})==5000);
        check(Double.isNaN(BatteryAnalysis.median(new double[]{})));
        UsageTimeline u=new UsageTimeline(0,10000,true);
        u.event(1000,1,"a","Main");
        u.event(2000,1,"a","Other");
        u.event(3000,1,"b","Main");
        u.event(4000,2,"a","Other");
        u.event(5000,16,null,null);
        u.event(6000,15,null,null);
        u.event(7000,1,"c","Main");
        u.event(8000,2,"c","Main");
        Map<String,Long> result=u.totals();
        check(result.get("a")==4000);
        check(result.get("b")==2000);
        check(result.get("c")==1000);
        UsageTimeline unknown=new UsageTimeline(0,10000,true);
        unknown.event(1000,2,"a","Main");
        unknown.event(2000,16,null,null);
        unknown.event(3000,1,"b","Main");
        unknown.event(4000,2,"b","Main");
        check(unknown.totals().isEmpty());
        UsageTimeline legacy=new UsageTimeline(0,10000,false);
        legacy.event(1000,1,"a","Main");legacy.event(3000,2,"a","Main");
        check(legacy.totals().get("a")==2000);
        BatterySnapshot unverified=new BatterySnapshot(1000,0,2000000,50,-2,4,30,"Discharging","test","µA · Android default (unverified)");
        BatterySnapshot corrected=new BatterySnapshot(2000,0,1999000,50,-2000,4,31,"Discharging","test","mA · Inferred");
        BatterySnapshot stable=new BatterySnapshot(3000,0,1998000,50,-1500,4,32,"Discharging","test","mA · Manual");
        BatteryAnalysis correctedAnalysis=new BatteryAnalysis(unverified,1000,true);
        check(Double.isNaN(correctedAnalysis.peakWatts));
        correctedAnalysis.add(unverified,corrected,2000,true,false);
        check(correctedAnalysis.peakWatts==8);
        correctedAnalysis.add(corrected,stable,3000,true,false);
        check(correctedAnalysis.peakWatts==8&&correctedAnalysis.maxTemp==32);
        check(correctedAnalysis.onCounterMs==2000&&correctedAnalysis.onMah==2);
        BatterySnapshot differentUnit=new BatterySnapshot(4000,0,1997000,50,-500,4,30,"Discharging","test","µA · Manual");
        correctedAnalysis.add(stable,differentUnit,4000,true,false);
        check(correctedAnalysis.peakWatts==2);
        BatterySnapshot offA=s(1000,4000000,80,"Discharging"),offB=s(3601000,3900000,78,"Discharging");
        BatteryAnalysis off=new BatteryAnalysis(offA,1000,false);
        off.add(offA,offB,2000,true,3601000L);
        check(off.offCounterMs==3600000&&off.offMah==100&&off.onCounterMs==0);
        BatteryAnalysis mixedWake=new BatteryAnalysis(offA,1000,false);
        mixedWake.add(offA,offB,2000,true,3600500L);
        check(mixedWake.offCounterMs==0&&mixedWake.onCounterMs==0);
        DashboardUsage flow=new DashboardUsage("Discharging");
        flow.add(60000,60000,0,60000,-1,10);flow.addUnknown(5000);
        check(flow.duration(DashboardUsage.TOTAL)==65000&&flow.duration(DashboardUsage.ON)==60000);
        check(Double.isNaN(flow.mah(DashboardUsage.TOTAL))&&flow.usedMah()==10);
        DashboardUsage charging=new DashboardUsage("Charging");charging.carryFrom(flow);
        charging.add(60000,0,60000,60000,1,20);
        check(charging.mixed()&&Double.isNaN(charging.rate())&&charging.gainedMah()==20&&charging.usedMah()==10);
        DrainWindows writer=new DrainWindows();
        DrainWindows.Window saved=writer.add("session",1000,31000,30000,1000);
        check(saved!=null&&saved.duration==30000&&saved.uah==1000);
        DrainWindows reader=new DrainWindows();reader.restore(saved);
        UsageTimeline timeline=new UsageTimeline(1000,31000,true,reader.new Cursor("session"));
        timeline.event(1000,1,"example","main");
        AppUsage.Row app=timeline.finish("session",true).rows.get(0);
        check(app.coverage()==30000&&app.observedMah()==1);
        System.out.println("Analysis checks passed: "+checks);
    }
    public static void main(String[] args){run();}
}
