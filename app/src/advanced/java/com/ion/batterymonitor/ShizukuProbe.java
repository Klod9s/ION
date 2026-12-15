package com.ion.batterymonitor;

/** Shizuku constructs this non-daemon user service out of process. */
public final class ShizukuProbe extends IBatteryProbe.Stub {
    public ShizukuProbe() {}

    @Override public String snapshot() {
        try { return ProbeCommand.read(false); }
        catch (Exception failure) { return null; }
    }

    @Override public void destroy() { System.exit(0); }
}
