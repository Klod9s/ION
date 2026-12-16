package com.ion.batterymonitor.monitoring;

import com.ion.batterymonitor.telemetry.BatterySnapshot;

public final class MonitoringChecks {
    private static int checks;
    private static void check(boolean ok){if(!ok)throw new AssertionError("Check "+(checks+1));checks++;}
    private static BatterySnapshot s(long t,double ma,double v,String status,String calibration){
        return new BatterySnapshot(t,0,1000000,50,ma,v,30,status,"test",calibration);
    }
    public static void run(){
        checks=0;
        check(SamplingPolicy.delay(true,false,true,false)==1000);
        check(SamplingPolicy.delay(false,true,true,true)==5000);
        check(SamplingPolicy.delay(false,true,true,false)==30000);
        check(SamplingPolicy.delay(false,false,true,false)==-1);
        check(SamplingPolicy.delay(true,true,false,true)==-1);
        BatterySnapshot a=s(1000,-1000,4,"Discharging","uA");
        BatterySnapshot b=s(2000,-2000,4,"Discharging","uA");
        EnergyInterval valid=EnergyInterval.between(a,b,1000,false);
        check(valid.durationMs==1000);
        check(Math.abs(valid.mah-1500.0/3600)<1e-9);
        check(Math.abs(valid.wh-6.0/3600)<1e-9);
        check(EnergyInterval.between(a,b,-1,false).durationMs==0);
        check(EnergyInterval.between(a,s(100000,-1000,4,"Discharging","uA"),1000,false).durationMs==0);
        check(EnergyInterval.between(a,s(2000,-1000,4,"Discharging","mA"),1000,false).durationMs==0);
        check(EnergyInterval.between(a,s(2000,1000,4,"Charging","uA"),1000,false).durationMs==0);
        check(EnergyInterval.between(a,s(2000,1000,4,"Discharging","uA"),1000,false).durationMs==0);
        check(EnergyInterval.between(a,s(2000,-1000,Double.NaN,"Discharging","uA"),1000,false).durationMs==0);
        check(EnergyInterval.between(a,a,1000,false).durationMs==0);
        check(EnergyInterval.between(b,a,1000,false).durationMs==0);
        check(EnergyInterval.between(s(1000,1000,4,"Charging","uA"),s(6000,2000,4,"Charging","uA"),5000,true).durationMs==5000);
        BatterySnapshot uncertain=s(1000,-1,4,"Discharging","µA · Android default (unverified)");
        check(EnergyInterval.between(uncertain,s(2000,-1,4,"Discharging",uncertain.calibration),1000,false).durationMs==0);
        check(EnergyInterval.between(uncertain,s(2000,-1000,4,"Discharging","mA · Inferred"),1000,false).durationMs==0);
        check(EnergyInterval.between(s(1000,-1000,4,"Discharging","mA · Inferred"),s(2000,-1000,4,"Discharging","mA · Inferred"),1000,false).durationMs==1000);
        String checking="mA · Checking (unverified)", inferred="mA · Inferred from power";
        check(CalibrationAccounting.sameScaleAndSign(checking,inferred));
        check(EnergyInterval.between(s(0,-400,4,"Discharging",checking),s(1000,-400,4,"Discharging",checking),1000,false).durationMs==0);
        check(EnergyInterval.between(s(0,-400,4,"Discharging",checking),s(1000,-400,4,"Discharging",inferred),1000,false).durationMs==0);
        check(EnergyInterval.between(s(0,-400,4,"Discharging",inferred),s(1000,-400,4,"Discharging",inferred),1000,false).durationMs==1000);
        check(CalibrationAccounting.sameScaleAndSign("µA · Android default (unverified)","µA · Inferred"));
        check(CalibrationAccounting.sameScaleAndSign("mA · Manual · inverted sign","mA · Inferred · inverted sign"));
        check(!CalibrationAccounting.sameScaleAndSign("µA · Manual","mA · Manual"));
        check(!CalibrationAccounting.sameScaleAndSign("µA · Inferred","µA · Inferred · inverted sign"));
        check(EnergyInterval.empty()==EnergyInterval.between(a,a,1000,false));
        check(EnergyInterval.validTotals(0,0,0));
        check(!EnergyInterval.validTotals(0,1,0));
        check(EnergyInterval.validTotals(3600000,20000,300));
        check(!EnergyInterval.validTotals(3600000,20001,300));
        check(!EnergyInterval.validTotals(3600000,20000,301));
        check(!EnergyInterval.validTotals(1000,Double.NaN,0));
        System.out.println("Monitoring checks passed: "+checks);
    }
    public static void main(String[] args){run();}
}
