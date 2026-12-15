package com.ion.batterymonitor.monitoring;

/** Aggregates only recorded discharge. Missing data never counts as measured zero. */
public final class DrainSummary {
    int count;
    long duration, levelMs, on, off, onCovered, offCovered, awake, sleep;
    double drop, onMah, offMah;
    private double capacityPoints, capacityCharge;

    // Fallback for runtime only. Never contribute discharge endpoints to Health.
    void observeCapacity(long durationMs,double start,double end,double startQ,double endQ) {
        double points=start-end, charge=(startQ-endQ)/1000.0;
        if (durationMs<1800000 || !(points>=10 && start<=100 && end>=0)
                || !(endQ>0 && startQ<=100000000 && charge>0)) return;
        double estimate=100*charge/points;
        if (estimate<500 || estimate>30000) return;
        capacityPoints+=points;
        capacityCharge+=charge;
    }

    double dischargeCapacity() {
        return capacityPoints>=20 ? 100*capacityCharge/capacityPoints : Double.NaN;
    }

    void add(long ms, double start, double end, long onMs, long offMs, long onCounterMs,
             long offCounterMs, double onCharge, double offCharge, long awakeMs, long sleepMs) {
        add(ms,start,end,onMs,offMs,onCounterMs,offCounterMs,onCharge,offCharge,awakeMs,sleepMs,ms);
    }

    void add(long ms,double start,double end,long onMs,long offMs,long onCounterMs,long offCounterMs,
             double onCharge,double offCharge,long awakeMs,long sleepMs,long measuredMs) {
        if (ms <= 0) return;
        count++;
        duration += ms;
        if (measuredMs>0 && measuredMs<=ms && Double.isFinite(start) && Double.isFinite(end) && start >= end && end >= 0 && start <= 100) {
            drop += start - end;
            levelMs += measuredMs;
        }
        if (onMs >= 0 && offMs >= 0 && onMs + offMs <= ms) {
            on += onMs;
            off += offMs;
            if (onCounterMs > 0 && onCounterMs <= onMs && Double.isFinite(onCharge) && onCharge >= 0) {
                onCovered += onCounterMs;
                onMah += onCharge;
            }
            if (offCounterMs > 0 && offCounterMs <= offMs && Double.isFinite(offCharge) && offCharge >= 0) {
                offCovered += offCounterMs;
                offMah += offCharge;
            }
        }
        if (awakeMs >= 0 && sleepMs >= 0 && awakeMs + sleepMs <= ms) {
            awake += awakeMs;
            sleep += sleepMs;
        }
    }

    public double levelRate() { return levelMs > 0 ? drop * 3600000 / levelMs : Double.NaN; }
    public double screenRate(boolean interactive) {
        long covered = interactive ? onCovered : offCovered;
        return covered > 0 ? (interactive ? onMah : offMah) * 3600000 / covered : Double.NaN;
    }
    public int count() { return count; }
    public long duration() { return duration; }
    public long screen(boolean interactive) { return interactive ? on : off; }
    public long covered(boolean interactive) { return interactive ? onCovered : offCovered; }
    public double charge(boolean interactive) {
        return covered(interactive)>0 ? (interactive ? onMah : offMah) : Double.NaN;
    }
    public long sleep() { return awake+sleep>0 ? sleep : -1; }
    public double sleepPercent() { return awake+sleep>0 ? 100.0*sleep/(awake+sleep) : Double.NaN; }
    public double points() { return levelMs>0 ? drop : Double.NaN; }
}
