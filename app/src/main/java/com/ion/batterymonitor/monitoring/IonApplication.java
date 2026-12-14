package com.ion.batterymonitor.monitoring;

import android.app.Application;

/** Owns the process-wide monitoring engine without a static Context reference. */
public final class IonApplication extends Application {
    private MonitoringEngine engine;

    synchronized MonitoringEngine monitoringEngine() {
        if (engine == null) engine = new MonitoringEngine(this);
        return engine;
    }
}
