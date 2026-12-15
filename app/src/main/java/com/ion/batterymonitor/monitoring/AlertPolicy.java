package com.ion.batterymonitor.monitoring;

/** Edge-triggered alerts with hysteresis; no timers or wakeups. Worker-owned. */
final class AlertPolicy {
    static final int HIGH=1, LOW=2, HOT=4;
    private int latched;
    int evaluate(double percent,double temp,boolean charging,int high,int low,int hot) {
        return evaluate(percent,temp,charging,!charging,high,low,hot);
    }
    int evaluate(double percent,double temp,boolean charging,boolean discharging,int high,int low,int hot){
        int next=latched;
        if(high<=0||!charging||(Double.isFinite(percent)&&percent<=high-3))next&=~HIGH;
        if(low<=0||charging||(Double.isFinite(percent)&&percent>=low+3))next&=~LOW;
        if(hot<=0||(Double.isFinite(temp)&&temp<=hot-2))next&=~HOT;
        int before=next;
        if(high>0&&charging&&Double.isFinite(percent)&&percent>=high)next|=HIGH;
        if(low>0&&discharging&&Double.isFinite(percent)&&percent<=low)next|=LOW;
        if(hot>0&&Double.isFinite(temp)&&temp>=hot)next|=HOT;
        latched=next;
        return next&~before;
    }
    void reset(){latched=0;}
    void reset(int flags){latched &= ~flags;}
}
