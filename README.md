# ION — Standard mode | 0.1.0-dev

I0/I1: independent native Android battery reader and diagnostic screen. No root, Shizuku, WADB, companion dependencies, internet permission, foreground service, or wake lock. Not a completed battery monitor yet.

## Build (Windows)

The project matches the AGP 9.5.1 / Gradle 9.6.0 / API 37 setup inspected in ONYX's master branch; use the same installed JDK and Android SDK. Java source level 11, minSdk 26. The wrapper properties are included, but the binary wrapper JAR and launch scripts are NOT in this archive. Copy them from your existing ONYX checkout (do not copy app/build files or signing secrets). In Command Prompt, from the extracted ION directory:

```cmd
copy "C:\Users\Seren\AndroidStudioProjects\MyApplication final test legion\gradle\wrapper\gradle-wrapper.jar" gradle\wrapper\gradle-wrapper.jar
java -jar gradle\wrapper\gradle-wrapper.jar testDebugUnitTest lintDebug assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

If Android Studio needs SDK location, open the project and configure its SDK, or set `sdk.dir` in local.properties. The jar path above assumes the previous ONYX checkout location; adapt if it moved. Alternatively use installed Gradle 9.6.0 to generate the wrapper. Debug signing only, no release key. Android build/device testing not performed in the packaging environment (no SDK or Gradle). Pure Java core verified with `tools/test-core.sh` (JDK 11+).

## Architecture

- `BatteryReader`: public BatteryManager properties and sticky battery broadcast, missing-value handling, firmware-scoped inferred unit/sign preferences.
- `CurrentCalibration`: Android µA default (unverified); repeat high-value evidence for inferred µA; two independent charge-counter windows for inferred mA; manual override and reset; conservative sign learning while unplugged and discharging. No vendor-specific shortcut. Charge counter is assumed to be µAh; nonconforming counters can still bias inference. Manual override remains available. Inference is not hardware verification.
- `BatterySnapshot`: immutable sample with elapsed time, raw current, counter, voltage, temperature, status, percentage and signed battery-side watts. Not wall charger power.
- `MainActivity`: single scheduled worker; one sample per second while resumed; canceled on pause; stale callbacks rejected. Diagnostic UI only, not final design.

The calibration approach is informed by reviewing ONYX but implemented independently for public APIs only. No direct source copied, no shared dependencies. License choice for ION pending owner approval; GPL-3.0-or-later proposed previously. No release distribution yet.

## Device checklist

1. Install and open; confirm battery percentage, voltage and temperature against another monitor. Inspect raw current and calibration label.
2. Unplug and verify negative current/watts; plug in and verify positive net battery current while charging. Full/limited charging may be near zero or negative.
3. Observe automatic inference while awake; an mA-reporting device can require at least two minutes with changing charge counter. Try manual µA/mA and reset; reopen and verify persistence.
4. Repeat on Redmi Turbo 4 Pro and Honor 400 Pro; record raw readings, normalized readings, status and confidence. On ambiguous sensors compare against a trusted reference before accepting results.
5. Background, lock, return, rotate and close; check for crashes or stale values. No background monitoring is expected in this milestone.
6. Test with a device missing current or counter support; verify missing reads are not treated as valid zero. Some vendor firmware reports false zero; this cannot always be distinguished from genuine zero.

## Next milestones

I2 dashboard/live graphs; I3 adaptive background recording; I4 storage; I5 optional Usage Access; I6 charging/discharge/sleep; I7 capacity estimation; I8 alerts and QS tile; I9 history/export; I10 refinement; I11 device/overhead tests; I12 release. Privileged access and companion integration excluded from Standard mode.
