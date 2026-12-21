package com.ion.batterymonitor.telemetry;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.Build;
import android.os.SystemClock;

/** No shell, permissions, service or wake lock. Access only from one worker. */
public final class BatteryReader {
    private final Context context;
    private final BatteryManager manager;
    private final SharedPreferences prefs;
    private static final int ALGORITHM = 3;
    private ChargeCounter.Unit counterUnit;
    private final CurrentCalibration calibration =
            new CurrentCalibration(Build.MANUFACTURER, Build.MODEL, Build.VERSION.SDK_INT);
    private String calibrationLabel;
    private CurrentCalibration.Unit labelUnit,labelManual,labelLearned;
    private boolean labelInverted;
    private final IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
    public BatteryReader(Context context) {
        this.context = context.getApplicationContext();
        manager = this.context.getSystemService(BatteryManager.class);
        prefs = this.context.getSharedPreferences("calibration", Context.MODE_PRIVATE);
        if (!Build.FINGERPRINT.equals(prefs.getString("firmware", "")) || prefs.getInt("algorithm", 0) != ALGORITHM) {
            prefs.edit().remove("counterUnit").remove("learned").remove("powerInferred").remove("inverted").putString("firmware", Build.FINGERPRINT).putInt("algorithm", ALGORITHM).apply();
        }
        try { counterUnit=ChargeCounter.Unit.valueOf(prefs.getString("counterUnit","UNKNOWN")); }
        catch (IllegalArgumentException invalid) { counterUnit=ChargeCounter.Unit.UNKNOWN; }
        calibration.restore(unit("manual"), unit("learned"), prefs.getBoolean("inverted", false),
                prefs.getBoolean("powerInferred", false));
    }
    private CurrentCalibration.Unit unit(String key) {
        try { return CurrentCalibration.Unit.valueOf(prefs.getString(key, "AUTO")); }
        catch (IllegalArgumentException e) { return CurrentCalibration.Unit.AUTO; }
    }
    public void setUnit(CurrentCalibration.Unit unit) {
        calibration.restore(unit, calibration.learned(), calibration.inverted(), calibration.powerInferred());
        prefs.edit().putString("manual", unit.name()).apply();
    }
    public void pauseEvidence() { calibration.resetEvidence(); }
    public void reset() {
        calibrationLabel = null;
        counterUnit=ChargeCounter.Unit.UNKNOWN;
        calibration.restore(CurrentCalibration.Unit.AUTO, CurrentCalibration.Unit.AUTO, false);
        prefs.edit().remove("manual").remove("counterUnit").remove("learned").remove("powerInferred").remove("inverted").apply();
    }
    private long property(int id) {
        if (manager == null) return CurrentCalibration.MISSING;
        try { long v = manager.getLongProperty(id); return v == Integer.MIN_VALUE ? CurrentCalibration.MISSING : v; }
        catch (RuntimeException e) { return CurrentCalibration.MISSING; }
    }
    private Intent batteryIntent() {
        try { return context.registerReceiver(null, filter); }
        catch (RuntimeException e) { return null; }
    }
    private static int cycles(Intent b) {
        return b!=null && Build.VERSION.SDK_INT>=34 ? b.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT,-1) : -1;
    }
    /** Health refresh reads the sticky broadcast once without sampling current or calibration. */
    public int readCycleCount() { return Build.VERSION.SDK_INT>=34 ? cycles(batteryIntent()) : -1; }
    public BatterySnapshot read() {
        Intent b=batteryIntent();
        long raw = property(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        long rawCharge = property(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
        int state = b == null ? 0 : b.getIntExtra(BatteryManager.EXTRA_STATUS, 0);
        int plugged = b == null ? -1 : b.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1);
        int flow = state == BatteryManager.BATTERY_STATUS_CHARGING && plugged > 0 ? 1
                : state == BatteryManager.BATTERY_STATUS_DISCHARGING && plugged == 0 ? -1 : 0;
        String status = state == BatteryManager.BATTERY_STATUS_CHARGING ? "Charging" : state == BatteryManager.BATTERY_STATUS_DISCHARGING ? "Discharging" : state == BatteryManager.BATTERY_STATUS_FULL ? "Full" : state == BatteryManager.BATTERY_STATUS_NOT_CHARGING ? "Not charging" : "Unknown";
        int level = b == null ? -1 : b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = b == null ? -1 : b.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        int mv = b == null ? -1 : b.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
        int temp = b == null ? Integer.MIN_VALUE : b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
        double percent = level >= 0 && scale > 0 && level <= scale ? 100.0 * level / scale : Double.NaN;
        ChargeCounter.Unit detected=ChargeCounter.detect(rawCharge,percent);
        long q=ChargeCounter.microampHours(rawCharge,percent,counterUnit);
        if(detected!=ChargeCounter.Unit.UNKNOWN && detected!=counterUnit){
            counterUnit=detected;
            prefs.edit().putString("counterUnit",detected.name()).apply();
        }
        double volts = mv >= 1500 && mv <= 15000 ? mv / 1000.0 : Double.NaN;
        double celsius = temp >= -400 && temp <= 1200 ? temp / 10.0 : Double.NaN;
        long now = SystemClock.elapsedRealtime();
        CurrentCalibration.Unit before = calibration.learned(); boolean sign = calibration.inverted();
        double ma = calibration.observe(raw, q, flow, now, volts, percent);
        if (before != calibration.learned() || sign != calibration.inverted()) {
            prefs.edit().putString("learned", calibration.learned().name())
                    .putBoolean("powerInferred", calibration.powerInferred())
                    .putBoolean("inverted", calibration.inverted()).apply();
        }
        CurrentCalibration.Unit effective=calibration.effective(),manual=calibration.manual(),learned=calibration.learned();
        boolean inverted=calibration.inverted();
        if(calibrationLabel==null||effective!=labelUnit||manual!=labelManual||learned!=labelLearned||inverted!=labelInverted){
            calibrationLabel=(effective==CurrentCalibration.Unit.MILLIAMP?"mA":"µA")+" · "+calibration.confidence()+(inverted?" · inverted sign":"");
            labelUnit=effective;labelManual=manual;labelLearned=learned;labelInverted=inverted;
        }
        return new BatterySnapshot(now, raw, q, percent, ma, volts, celsius, status, "BatteryManager + battery broadcast", calibrationLabel,plugged);
    }
}
