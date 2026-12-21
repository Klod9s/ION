package com.ion.batterymonitor.monitoring;

/** Null for historical rows where charger state was not recorded. */
public final class PlugTimes {
    static final String[] FIELDS={"charging_ms","full_ms","charge_sample_ms","charge_gain","charge_high_gain","charge_high_ms"};
    static final String[] HEALTH={"health_start_level","health_end_level","health_start_q","health_end_q","health_ms"};
    static final String SELECT=String.join(",",FIELDS);
    public final long chargingMs,fullMs,sampleMs;
    final long highMs; // -1 when a crossing was missed or the recording predates this timer.
    public final double gain,highGain;
    PlugTimes(long charging,long full,long measured,double points,double high){
        this(charging,full,measured,points,high,-1);
    }
    PlugTimes(long charging,long full,long measured,double points,double high,long highMs){
        this.highMs=highMs;
        chargingMs=charging;fullMs=full;sampleMs=measured;gain=points;highGain=high;
    }
    public long pausedMs(long duration){return duration-chargingMs-fullMs;}
    public double rate(){return sampleMs>0?gain*3600000/sampleMs:Double.NaN;}
    boolean valid(long duration,long observed,long covered){
        return chargingMs>=0 && fullMs>=0 && chargingMs<=duration && fullMs<=duration-chargingMs
                && highMs>=-1 && highMs<=sampleMs
                && sampleMs>=covered && sampleMs<=chargingMs && sampleMs<=observed
                && ((Double.isNaN(gain)&&Double.isNaN(highGain)) ||
                (sampleMs>0 && gain>=0 && Double.isFinite(gain) && highGain>=0 && highGain<=gain+1e-8));
    }
}
