package com.ion.batterymonitor.monitoring;

import java.util.Arrays;

/** Worker-owned. Compare direct counter readings with the same screen mix on this phone. */
final class DrainWatch {
    static final int LIMIT=20, REQUIRED=3;
    static final long WINDOW=30*60_000L;
    private final double[] on=new double[LIMIT],off=new double[LIMIT];
    private int onCount,offCount;
    private long start=-1,onStart,offStart;
    private double level,onCharge,offCharge;
    private boolean sent;
    double actualMa,usualMa;
    long elapsed;

    void learn(boolean screenOn,long duration,long measured,double mah){
        if(duration<15*60_000L || measured<.9*duration || measured>duration ||
                !(mah>0) || !Double.isFinite(mah))return;
        double rate=mah*3600000/measured;
        if(rate>30000)return;
        if(screenOn && onCount<LIMIT)on[onCount++]=rate;
        if(!screenOn && offCount<LIMIT)off[offCount++]=rate;
    }
    int count(boolean screenOn){return screenOn?onCount:offCount;}
    private double baseline(boolean screenOn,long ms){
        if(ms==0)return 0;
        int n=count(screenOn);
        if(n<REQUIRED)return Double.NaN;
        return BatteryAnalysis.median(Arrays.copyOf(screenOn?on:off,n))*ms;
    }

    /** Samples are cumulative within one discharge. Only directly covered time contributes. */
    boolean evaluate(long now,double percent,long onMs,long offMs,double onMah,double offMah){
        if(sent)return false;
        if(!(percent>=0 && percent<=100)){start=-1;return false;}
        if(start>=0 && now>=start && percent<=level && now-start<WINDOW
                && onMs>=onStart && offMs>=offStart && onMah>=onCharge && offMah>=offCharge)return false;
        boolean high=false;
        elapsed=now-start;
        long a=onMs-onStart,b=offMs-offStart,covered=a+b;
        if(start>=0 && elapsed>=WINDOW && elapsed<=12*3600000L && level-percent>=2
                && a>=0 && b>=0 && covered>=.9*elapsed && covered<=elapsed
                && onMah>=onCharge && offMah>=offCharge
                && (a>0 || onMah==onCharge) && (b>0 || offMah==offCharge)){
            actualMa=((onMah-onCharge)+(offMah-offCharge))*3600000/covered;
            usualMa=(baseline(true,a)+baseline(false,b))/covered;
            high=actualMa<=30000 && actualMa>=2*usualMa && actualMa-usualMa>=50;
        }
        start=now; level=percent; onStart=onMs; offStart=offMs;
        onCharge=onMah; offCharge=offMah;
        return high;
    }
    void delivered(){sent=true;}
}
