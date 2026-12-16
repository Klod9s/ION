package com.ion.batterymonitor.telemetry;

/** Single-worker state. Android specifies microamps; ambiguous samples never prove mA. */
public final class CurrentCalibration {
    public enum Unit { AUTO, MICROAMP, MILLIAMP }
    public static final long MISSING = Long.MIN_VALUE;
    private static final double MAX_MA = 20_000;
    private final BatteryPowerUnitWindow power = new BatteryPowerUnitWindow();
    private final boolean defaultMa;
    private Unit manual = Unit.AUTO, learned = Unit.AUTO, provisional = Unit.MICROAMP;
    private boolean powerInferred;
    private boolean inverted;
    private int signVotes, signCandidate, highVotes, maWindows;
    private long previous = -1, start = -1, firstCharge, lastCharge;
    private double lastMagnitude, integral;
    private int steps, lastFlow;
    private double fastStartPercent;
    private long fastStart=-1;
    private int fastSamples;

    public CurrentCalibration() { this("", "", 0); }

    CurrentCalibration(String manufacturer, String model, int sdk) {
        // ONYX compatibility defaults apply only when neither unit has sufficient evidence.
        defaultMa = (manufacturer != null && manufacturer.toLowerCase(java.util.Locale.ROOT).contains("honor"))
                || ("oneplus".equalsIgnoreCase(manufacturer) && "CPH2645".equalsIgnoreCase(model) && sdk == 35);
    }

    public void restore(Unit manual, Unit learned, boolean inverted) {
        restore(manual, learned, inverted, false);
    }
    void restore(Unit manual, Unit learned, boolean inverted, boolean powerInferred) {
        this.powerInferred = learned != Unit.AUTO && powerInferred;
        this.manual = manual; this.learned = learned; this.inverted = inverted;
        resetEvidence();
    }
    public void resetEvidence() {
        power.reset();
        fastStart=-1;
        provisional = defaultMa ? Unit.MILLIAMP : Unit.MICROAMP;
        previous = -1; lastFlow = 0; signVotes = 0; highVotes = 0; maWindows = 0;
        clearWindow();
    }
    private void clearWindow() { start = -1; integral = 0; steps = 0; }
    public Unit manual() { return manual; }
    public Unit learned() { return learned; }
    public boolean inverted() { return inverted; }
    boolean powerInferred() { return powerInferred; }
    public Unit effective() { return manual != Unit.AUTO ? manual : learned != Unit.AUTO ? learned : provisional; }
    public String confidence() {
        if (manual != Unit.AUTO) return "Manual";
        if (learned == Unit.AUTO) return "Checking (unverified)";
        return powerInferred ? "Inferred from power" : "Inferred";
    }
    public static boolean valid(long raw) { return raw != Integer.MIN_VALUE && raw != MISSING && Math.abs((double)raw) <= MAX_MA * 1000; }
    private static boolean validCounter(long q) { return q > 0 && q <= 100_000_000; }

    /** flow: -1 only when unplugged and discharging; +1 only when charging; 0 otherwise. */
    public double observe(long raw, long chargeUah, int flow, long now) {
        return observe(raw, chargeUah, flow, now, Double.NaN);
    }
    public double observe(long raw, long chargeUah, int flow, long now, double volts) {
        return observe(raw,chargeUah,flow,now,volts,Double.NaN);
    }
    double observe(long raw,long chargeUah,int flow,long now,double volts,double percent) {
        if (!valid(raw) || now < 0) { resetEvidence(); return Double.NaN; }
        if (previous >= 0 && now <= previous) { resetEvidence(); return Double.NaN; }
        long dt = previous < 0 ? 0 : now - previous;
        if (dt > 35_000 || flow != lastFlow) { resetEvidence(); dt = 0; }
        if (dt > 0 && dt < 500) return Double.NaN;
        double mag = Math.abs((double)raw);
        boolean ambiguousTopOff=false;
        if (manual == Unit.AUTO) {
            if(learned==Unit.MILLIAMP){
                // One driver spike must not rewrite the saved scale. Repeated readings
                // impossible in mA are direct evidence, even without a charge counter.
                highVotes=mag>MAX_MA?highVotes+1:0;
                if(highVotes>=3){
                    learned=Unit.MICROAMP;
                    powerInferred=false;
                    clearWindow();
                    maWindows=0;
                }
            }else if(learned==Unit.MICROAMP){
                // Only sustained counter agreement can overturn a plausible µA scale.
                if(mag<=MAX_MA)observeCounter(mag,chargeUah,flow,now,dt,volts);
                else { clearWindow(); maWindows=0; }
            }else{
                Unit vote = BatteryPowerUnitWindow.vote(raw, volts, flow);
                // Near full, a genuine trickle in µA can mimic an ordinary mA reading.
                ambiguousTopOff=flow>0 && percent>=95 && mag>0 && mag<=MAX_MA;
                if(ambiguousTopOff)vote=Unit.AUTO;
                boolean fast=!ambiguousTopOff && mag<=MAX_MA && BatteryPowerUnitWindow.possibleFastCharge(raw,volts,flow);
                provisional = fast ? Unit.MILLIAMP : vote != Unit.AUTO ? vote
                        : defaultMa && mag <= MAX_MA ? Unit.MILLIAMP : Unit.MICROAMP;
                learned = power.observe(vote, now);
                // Above 10 W the µA interpretation is also possible. Require a
                // rising battery level or matching gauge movement before trusting it.
                if(!fast || !Double.isFinite(percent))fastStart=-1;
                else if(fastStart<0 || percent<fastStartPercent || dt>15000){
                    fastStart=now;
                    fastStartPercent=percent;
                    fastSamples=1;
                }else{
                    fastSamples++;
                    if(fastSamples>=6 && now-fastStart>=10000 && percent-fastStartPercent>=1)
                        learned=Unit.MILLIAMP;
                }
                if (learned != Unit.AUTO) {
                    powerInferred = true;
                    clearWindow();
                    maWindows=highVotes=0;
                } else {
                    observeCounter(mag, chargeUah, flow, now, dt, volts);
                }
            }
        }
        previous = now; lastFlow = flow;
        if(ambiguousTopOff && learned==Unit.AUTO)return Double.NaN;
        double ma = effective() == Unit.MILLIAMP ? raw : raw / 1000.0;
        if (Math.abs(ma) > MAX_MA) { signVotes = 0; return Double.NaN; }
        // Only unplugged discharge is a reliable sign-learning condition.
        if (flow == -1 && Math.abs(ma) >= 150) {
            int candidate = ma > 0 ? 1 : -1;
            if (candidate != signCandidate) { signCandidate = candidate; signVotes = 0; }
            if (++signVotes >= 4) { inverted = candidate > 0; signVotes = 4; }
        } else signVotes = 0;
        return inverted ? -ma : ma;
    }
    private void observeCounter(double mag, long chargeUah, int flow, long now, long dt, double volts) {
        if (mag > MAX_MA) {
            // Keep the old high-current fallback for missing voltage and sparse background reads.
            highVotes++;
            if (highVotes >= 3 && (!Double.isFinite(volts) || volts < 2 || volts > 12 || dt > 15_000))
                learned = Unit.MICROAMP;
            clearWindow();
            maWindows = 0;
            return;
        }
        highVotes = 0;
        if (flow == 0 || mag < 100 || !validCounter(chargeUah)) {
            clearWindow();
            maWindows = 0;
            return;
        }
        if (start < 0 || dt <= 0 || (chargeUah - lastCharge) * flow < 0) {
            maWindows = 0;
            begin(now, chargeUah, mag);
            return;
        }
        integral += (lastMagnitude + mag) * .5 * dt;
        if (chargeUah != lastCharge) steps++;
        lastMagnitude = mag;
        lastCharge = chargeUah;
        long span = now - start;
        if (span >= 60_000 && steps >= 4) {
            double measured = Math.abs((double)(chargeUah - firstCharge)) * 3600 / span;
            double ratio = measured / (integral / span);
            if (measured >= 50 && measured <= MAX_MA && ratio >= .5 && ratio <= 2) {
                if (++maWindows >= 2) {
                    learned = Unit.MILLIAMP;
                    powerInferred=false;
                    highVotes=0;
                }
            } else maWindows = 0;
            begin(now, chargeUah, mag);
        } else if (span >= 150_000) {
            maWindows = 0;
            begin(now, chargeUah, mag);
        }
    }
    private void begin(long now, long charge, double mag) {
        start = now; firstCharge = lastCharge = charge; lastMagnitude = mag; integral = 0; steps = 0;
    }
}
