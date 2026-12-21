package com.ion.batterymonitor;

/** UI-thread cache for the asynchronous capacity lookup used by Monitor. */
final class MonitorCapacity {
    private int generation, direction=Integer.MIN_VALUE, stage;
    private double gauge=Double.NaN, resolved=Double.NaN;

    void reset(){
        if(direction==Integer.MIN_VALUE)return;
        generation++;
        direction=Integer.MIN_VALUE;
        gauge=resolved=Double.NaN;
    }

    boolean needsLookup(int nextDirection,int nextStage,double nextGauge){
        // A late gauge can change the cell factor even with a known design rating.
        return direction!=nextDirection || Double.compare(gauge,nextGauge)!=0
                || (!Double.isFinite(resolved) && nextStage>stage);
    }

    int begin(int nextDirection,int nextStage,double nextGauge,int design){
        direction=nextDirection;
        stage=nextStage;
        gauge=nextGauge;
        resolved=design>=500 && design<=30000?design:Double.NaN;
        return ++generation;
    }

    boolean complete(int ticket,double capacity){
        if(ticket!=generation)return false;
        if(Double.isFinite(capacity))resolved=capacity;
        return true;
    }

    boolean usesGauge(){return !Double.isFinite(resolved) && Double.isFinite(gauge);}
    double value(){return Double.isFinite(resolved)?resolved:gauge;}
}
