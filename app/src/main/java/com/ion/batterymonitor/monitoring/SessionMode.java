package com.ion.batterymonitor.monitoring;

final class SessionMode {
    private SessionMode() {}
    static String of(String status) {
        if ("Charging".equals(status) || "Discharging".equals(status)
                || "Full".equals(status) || "Not charging".equals(status)) return status;
        return "Unknown";
    }
    static int direction(String status) {
        return "Charging".equals(status) ? 1 : "Discharging".equals(status) ? -1 : 0;
    }
}
