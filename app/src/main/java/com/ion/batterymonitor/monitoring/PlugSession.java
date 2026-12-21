package com.ion.batterymonitor.monitoring;

import com.ion.batterymonitor.telemetry.BatterySnapshot;

/** One connection. Count status time up to each boundary, but never integrate across it. */
final class PlugSession {
    private BatterySnapshot runStart;
    private long charging,full,measured;
    private double points,highPoints;
    private boolean missing;
    private Evidence best;
    final ChargeTiming timing=new ChargeTiming();

    PlugSession(BatterySnapshot first){
        if(charging(first))begin(first);
    }
    static boolean charging(BatterySnapshot s){return "Charging".equals(s.status);}
    private void begin(BatterySnapshot s){
        runStart=s;
        timing.resume(s.percent);
    }

    // Called before BatteryAnalysis processes the new sample. Reliability belongs to the old run.
    void advance(BatterySnapshot a,BatterySnapshot b,boolean reliable){
        long dt=Math.max(0,b.elapsedMs-a.elapsedMs);
        if(charging(a))charging+=dt;
        else if("Full".equals(a.status))full+=dt;
        if(charging(a) && charging(b)){
            measured+=dt;
            timing.add(b.percent,measured);
        }else if(charging(a)){
            closeRun(a,reliable);
        }else if(charging(b))begin(b);
    }
    private void closeRun(BatterySnapshot last,boolean reliable){
        if(runStart==null)return;
        if(last.elapsedMs>runStart.elapsedMs){
            double gain=last.percent-runStart.percent;
            if(!Double.isFinite(gain) || gain<0)missing=true;
            else{
                points+=gain;
                highPoints+=above80(runStart.percent,last.percent);
            }
            if(reliable){
                Evidence candidate=new Evidence(runStart,last);
                if(Double.isFinite(candidate.capacity()) && (best==null || gain>best.gain()))best=candidate;
            }
        }
        runStart=null;
    }
    private static double above80(double start,double end){return Math.max(0,end-Math.max(80,start));}
    Evidence finish(BatterySnapshot last,boolean reliable){
        closeRun(last,reliable);
        return best;
    }
    long projection(BatterySnapshot last){
        return runStart==null?-1:SessionProjection.minutes("Charging",runStart.percent,last.percent,
                last.elapsedMs-runStart.elapsedMs);
    }
    PlugTimes snapshot(BatterySnapshot last,long tail){
        double gain=points,high=highPoints;
        if(runStart!=null && last.elapsedMs>runStart.elapsedMs){
            if(!(last.percent>=runStart.percent))gain=Double.NaN;
            else{
                gain+=last.percent-runStart.percent;
                high+=above80(runStart.percent,last.percent);
            }
        }
        boolean valid=measured>0 && !missing && Double.isFinite(gain);
        return new PlugTimes(charging+(charging(last)?tail:0),full+("Full".equals(last.status)?tail:0),
                measured,valid?gain:Double.NaN,valid?high:Double.NaN);
    }

    /** Keep the largest independently qualified span, never stitch two top-ups into one. */
    static final class Evidence {
        final double from,to;
        final long startQ,endQ,ms;
        Evidence(BatterySnapshot a,BatterySnapshot b){
            from=a.percent;to=b.percent;startQ=a.chargeUah;endQ=b.chargeUah;ms=b.elapsedMs-a.elapsedMs;
        }
        double gain(){return to-from;}
        double capacity(){return BatteryAnalysis.capacity(from,to,startQ,endQ,ms,true);}
    }
}
