package com.ion.batterymonitor.monitoring;

/** Read-only snapshot. Forecasts use the same seven-day history across all report ranges. */
public final class BatteryUsage {
    public final DrainSummary recent, day, week;
    public final SessionSummary session;
    public final double level, capacity;
    public final String capacitySource;

    BatteryUsage(DrainSummary recent, DrainSummary day, DrainSummary week, SessionSummary session,
                 double level, HealthReport health) {
        this(recent,day,week,session,level,health,Double.NaN);
    }
    BatteryUsage(DrainSummary recent, DrainSummary day, DrainSummary week, SessionSummary session,
                 double level, HealthReport health, double gaugeMah) {
        this.recent=recent;
        this.day=day;
        this.week=week;
        this.session=session;
        this.level=level;
        if (Double.isFinite(health.median)) {
            capacity=health.median;
            capacitySource="Charge estimate";
        } else if (health.designMah>=500 && health.designMah<=30000) {
            capacity=health.designMah;
            capacitySource="Design capacity";
        } else if (Double.isFinite(week.dischargeCapacity())) {
            capacity=week.dischargeCapacity();
            capacitySource="Discharge estimate";
        } else {
            capacity=gaugeMah>=500 && gaugeMah<=30000 ? gaugeMah : Double.NaN;
            capacitySource="Gauge estimate";
        }
    }

    /** Rows are mixed use, screen on, and screen off. Rates are percentage points per hour. */
    public double rate(int row) {
        if (row==0) return week.levelMs>=1800000 && week.drop>=3 ? week.levelRate() : Double.NaN;
        boolean on=row==1;
        long covered=on ? week.onCovered : week.offCovered;
        long total=on ? week.on : week.off;
        double measured=on ? week.onMah : week.offMah;
        if (covered < (on ? 900000 : 3600000) || covered < total * .5
                || !(measured>=capacity*.005)) return Double.NaN;
        return week.screenRate(on)*100/capacity;
    }

    public double screenRate(DrainSummary summary,boolean on){
        double scale=screenScale(summary);
        return scale>0 ? 100*summary.screenRate(on)/scale : Double.NaN;
    }

    public double screenScale(DrainSummary summary){
        double reference=summary.dischargeReference();
        return Double.isFinite(reference)?reference:capacity;
    }

    public long remaining(int row,boolean full) {
        double percent=full ? 100 : level;
        double rate=rate(row);
        if (!(percent>0 && percent<=100 && rate>0 && rate<=200)) return -1;
        double minutes=percent*60/rate;
        return minutes>60*24*90 ? -1 : Math.max(1,Math.round(minutes));
    }
}
