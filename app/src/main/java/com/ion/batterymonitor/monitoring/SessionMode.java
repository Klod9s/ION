package com.ion.batterymonitor.monitoring;

final class SessionMode {
    private SessionMode() {}
    static String of(String status) {
        if ("Charging".equals(status) || "Discharging".equals(status)
                || "Full".equals(status) || "Not charging".equals(status)) return status;
        return "Unknown";
    }
    static boolean connected(int plugged,String status,boolean previouslyConnected){
        if(plugged>=0)return plugged>0;
        if("Charging".equals(status)||"Full".equals(status))return true;
        return previouslyConnected && !"Discharging".equals(status);
    }
    static int direction(String status) {
        return "Charging".equals(status) ? 1 : "Discharging".equals(status) ? -1 : 0;
    }
}
