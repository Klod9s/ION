package com.ion.batterymonitor.monitoring;

import com.ion.batterymonitor.telemetry.BatterySnapshot;

/** One connection. Count status time up to each boundary, but never integrate across it. */
final class PlugSession {
    private BatterySnapshot runStart;
    private long charging,full,measured,highMs;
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

    // A direct rise to Full can supply the last level and counter, never a power sample.
    static boolean finalStep(BatterySnapshot a,BatterySnapshot b){
        return charging(a) && "Full".equals(b.status) && b.plugged!=0 && b.elapsedMs>a.elapsedMs
                && a.percent>=0 && a.percent<100 && b.percent==100;
    }

    // Return the same measurement decision to the live dashboard and session store.
    boolean advance(BatterySnapshot a,BatterySnapshot b,boolean reliable){
        long dt=Math.max(0,b.elapsedMs-a.elapsedMs);
        if(charging(a))charging+=dt;
        else if("Full".equals(a.status))full+=dt;
        boolean terminal=finalStep(a,b);
        boolean measure=terminal || (charging(a) && charging(b));
        if(measure){
            measured+=dt;
            timing.add(b.percent,measured);
            if(dt>0 && highMs>=0){
                // A pause can move the gauge across 80%. Never carry a crossing into a new run.
                if(!(a.percent>=0 && a.percent<=100 && b.percent>=0 && b.percent<=100)
                        || (a.percent<80 && b.percent>=81) || (a.percent>=80 && b.percent<80))highMs=-1;
                else if(a.percent>=80)highMs+=dt;
            }
        }
        if(charging(a) && !charging(b)){
            // Preserve the last reliable health endpoint if the Full gauge is stale or invalid.
            boolean extend=terminal && BatteryAnalysis.validCounter(a.chargeUah)
                    && BatteryAnalysis.validCounter(b.chargeUah) && b.chargeUah>a.chargeUah
                    && BatteryAnalysis.validStep(dt,b.chargeUah-a.chargeUah,1);
            closeRun(terminal?b:a,extend?b:a,reliable);
        }else if(!charging(a) && charging(b))begin(b);
        return measure;
    }
    private void closeRun(BatterySnapshot last,BatterySnapshot healthEnd,boolean reliable){
        if(runStart==null)return;
        if(last.elapsedMs>runStart.elapsedMs){
            double gain=last.percent-runStart.percent;
            if(!Double.isFinite(gain) || gain<0)missing=true;
            else{
                points+=gain;
                highPoints+=above80(runStart.percent,last.percent);
            }
            if(reliable){
                Evidence candidate=new Evidence(runStart,healthEnd);
                if(Double.isFinite(candidate.capacity()) && (best==null || candidate.gain()>best.gain()))best=candidate;
            }
        }
        runStart=null;
    }
    private static double above80(double start,double end){return Math.max(0,end-Math.max(80,start));}
    Evidence finish(BatterySnapshot last,boolean reliable){
        closeRun(last,last,reliable);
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
                measured,valid?gain:Double.NaN,valid?high:Double.NaN,valid?highMs:-1);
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
