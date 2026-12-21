package com.ion.batterymonitor.monitoring;

import java.util.Arrays;

/** Worker-only evidence from this phone's nearly all-suspended discharge periods. */
final class SleepDrain {
    static final int LIMIT=15;
    private static final long MIN_OFF=1800000;
    private long pendingOff,pendingSleep,pendingUah;
    private final double[] rates=new double[LIMIT];
    private int next,count;
    private double median=Double.NaN;

    // Level broadcasts can fragment a continuous screen-off period. Consume each
    // strict interval once; never turn one long reading into multiple votes.
    void append(long off,long sleep,long uah){
        if(off>=MIN_OFF)breakWindow();
        pendingOff+=off;
        pendingSleep+=sleep;
        pendingUah+=uah;
        if(pendingOff>=MIN_OFF){
            observe(pendingOff,pendingSleep,pendingOff,pendingUah/1000.0);
            breakWindow();
        }
    }

    void breakWindow(){pendingOff=pendingSleep=pendingUah=0;}

    void observe(long off,long sleep,long covered,double mah){
        if(off<MIN_OFF || sleep<off*.97 || sleep>off || covered<off*.95 || covered>off
                || !(mah>0) || !Double.isFinite(mah))return;
        rates[next]=mah*3600000/covered;
        next=(next+1)%LIMIT;
        if(count<LIMIT)count++;
        if(count<3)return;
        double center=BatteryAnalysis.median(Arrays.copyOf(rates,count));
        int consistent=0;
        for(int i=0;i<count;i++)if(Math.abs(rates[i]-center)<=center*.25)consistent++;
        median=consistent>=3 && consistent>count/2 ? center : Double.NaN;
    }

    double currentMa(){return median;}

    static double sleepMah(double offMah,long off,long sleep,double sleepMa){
        if(sleep==off)return offMah;
        double byTime=offMah*sleep/off;
        long awake=off-sleep;
        // Only adjust mixed periods. Never move more than the measured off charge,
        // or imply an awake current above the same 30 A ceiling as counter validation.
        if(!(sleepMa>0) || awake<60000 || sleep<60000)return byTime;
        double fromHistory=sleepMa*sleep/3600000;
        return Math.min(byTime,Math.max(fromHistory,offMah-30000.0*awake/3600000));
    }
}
