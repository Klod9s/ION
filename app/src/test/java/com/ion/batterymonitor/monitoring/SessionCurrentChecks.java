package com.ion.batterymonitor.monitoring;

/** Standalone regression checks for the read-only session analysis values. */
public final class SessionCurrentChecks {
    private static final long HOUR=3600000;
    private static int checks;
    private static SessionEntry entry(String mode,long duration,long covered,double delta,PlugTimes plug,MonitorCharge monitor){
        SessionSummary s=new SessionSummary(1,mode,"Complete",0,duration,covered,500.0*covered/HOUR,0,
                "test",duration,duration,plug);
        return new SessionEntry(s,"",20,80,delta,duration,0,0,duration,0,0,0,0,10,30,5500,
                null,null,0,0,1000000,monitor);
    }
    private static void check(boolean ok){
        if(!ok)throw new AssertionError("Session current check "+(checks+1));
        checks++;
    }
    public static void main(String[] args){
        SessionEntry sparse=entry("Charging",HOUR,30000,4200,null,null);
        check(sparse.averageCurrentMa()==4200);
        check(sparse.limitedSampling());
        check(entry("Discharging",HOUR,0,-250,null,null).averageCurrentMa()==250);
        check(!entry("Charging",HOUR,HOUR/2,1000,null,null).limitedSampling());
        for(double bad:new double[]{Double.NaN,0,-300,31000,Double.POSITIVE_INFINITY}){
            SessionEntry e=entry("Charging",HOUR,60000,bad,null,null);
            check(Double.isNaN(e.counterCurrentMa()));
            check(Math.abs(e.averageCurrentMa()-500)<1e-6);
        }
        check(Double.isNaN(entry("Discharging",HOUR,0,20,null,null).averageCurrentMa()));
        check(Math.abs(entry("Charging",30000,30000,10,null,null).averageCurrentMa()-500)<1e-6);
        PlugTimes plug=new PlugTimes(HOUR,HOUR/2,HOUR,60,0);
        MonitorCharge active=new MonitorCharge(HOUR,0,0,HOUR,3400,0,0);
        SessionEntry paused=entry("Charging",2*HOUR,0,3300,plug,active);
        check(paused.averageCurrentMa()==3400);
        check(paused.levelRate()==60 && paused.capacity==5500);
        check(Math.abs(entry("Charging",2*HOUR,60000,3300,plug,null).averageCurrentMa()-500)<1e-6);
        MonitorCharge partial=new MonitorCharge(HOUR/2,0,0,HOUR,1700,0,0);
        check(Double.isNaN(entry("Charging",2*HOUR,0,Double.NaN,plug,partial).averageCurrentMa()));
        check(entry("Charging",HOUR,0,Double.NaN,null,active).averageCurrentMa()==3400);
        System.out.println("Session current checks passed: "+checks);
    }
}
