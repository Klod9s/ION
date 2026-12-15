package com.ion.batterymonitor;

interface IBatteryProbe {
    void destroy() = 16777114;
    String snapshot() = 1;
}
