#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d); trap 'rm -rf "$out"' EXIT
base=app/src/main/java/com/ion/batterymonitor/telemetry
javac --release 11 -d "$out" "$base/CurrentCalibration.java" "$base/ChargeCounter.java" "$base/BatteryPowerUnitWindow.java" "$base/BatterySnapshot.java" app/src/test/java/com/ion/batterymonitor/telemetry/CoreChecks.java
java -cp "$out" com.ion.batterymonitor.telemetry.CoreChecks
monitor=app/src/main/java/com/ion/batterymonitor/monitoring
javac --release 11 -cp "$out" -d "$out" "$monitor/SamplingPolicy.java" "$monitor/CalibrationAccounting.java" "$monitor/EnergyInterval.java" app/src/test/java/com/ion/batterymonitor/monitoring/MonitoringChecks.java
java -cp "$out" com.ion.batterymonitor.monitoring.MonitoringChecks
javac --release 11 -cp "$out" -d "$out" \
    "$monitor/MonitorCharge.java" "$monitor/DischargeScale.java" "$monitor/SleepDrain.java" \
    "$monitor/SessionMode.java" "$monitor/DashboardUsage.java" "$monitor/BatteryAnalysis.java" \
    "$monitor/PlugSession.java" "$monitor/PlugTimes.java" "$monitor/ChargeTiming.java" "$monitor/SessionProjection.java" \
    "$monitor/UsageTimeline.java" "$monitor/AppUsage.java" "$monitor/DrainWindows.java" \
    app/src/test/java/com/ion/batterymonitor/monitoring/AnalysisChecks.java
java -cp "$out" com.ion.batterymonitor.monitoring.AnalysisChecks
javac --release 11 -cp "$out" -d "$out" \
    "$monitor/SessionEntry.java" "$monitor/SessionSummary.java" "$monitor/ChargeCurve.java" "$monitor/ScreenOffTime.java" \
    app/src/test/java/com/ion/batterymonitor/monitoring/SessionCurrentChecks.java
java -cp "$out" com.ion.batterymonitor.monitoring.SessionCurrentChecks
