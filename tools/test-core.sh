#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d); trap 'rm -rf "$out"' EXIT
base=app/src/main/java/com/ion/batterymonitor/telemetry
javac --release 11 -d "$out" "$base/CurrentCalibration.java" "$base/BatterySnapshot.java" app/src/test/java/com/ion/batterymonitor/telemetry/CoreChecks.java
java -cp "$out" com.ion.batterymonitor.telemetry.CoreChecks
