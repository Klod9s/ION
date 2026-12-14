# ION — Standard mode | 0.2.0-dev

I0–I4: native Android battery reader, Minimalist Light/Dark, live charts, user-started foreground recording and SQLite session summaries. No root, Shizuku, WADB, companion dependencies, internet permission or wake lock. Not a completed battery monitor yet.

## Build (Windows)

The project matches the AGP 9.5.1 / Gradle 9.6.0 / API 37 setup inspected in ONYX's master branch; use the same installed JDK and Android SDK. Java source level 11, minSdk 26. The wrapper properties are included, but the binary wrapper JAR and launch scripts are NOT in this archive. Copy them from your existing ONYX checkout (do not copy app/build files or signing secrets). In Command Prompt, from the extracted ION directory:

```cmd
copy "C:\Users\Seren\AndroidStudioProjects\MyApplication final test legion\gradle\wrapper\gradle-wrapper.jar" gradle\wrapper\gradle-wrapper.jar
java -jar gradle\wrapper\gradle-wrapper.jar testDebugUnitTest lintDebug assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

If Android Studio needs SDK location, open the project and configure its SDK, or set `sdk.dir` in local.properties. The jar path above assumes the previous ONYX checkout location; adapt if it moved. Alternatively use installed Gradle 9.6.0 to generate the wrapper. Debug signing only, no release key. Android build/device testing not performed in the packaging environment (no SDK or Gradle). Pure Java calibration (24 checks) and monitoring math/policy (17 checks) verified with JDK 11-compatible compilation; use `tools/test-core.sh` (JDK 11+) to repeat. Android build, UI, service lifecycle, SQLite and overhead still require device verification.

## Architecture

- `BatteryReader`: public BatteryManager properties and sticky battery broadcast, missing-value handling, firmware-scoped inferred unit/sign preferences.
- `CurrentCalibration`: Android µA default (unverified); repeat high-value evidence for inferred µA; two independent charge-counter windows for inferred mA; manual override and reset; conservative sign learning while unplugged and discharging. No vendor-specific shortcut. Charge counter is assumed to be µAh; nonconforming counters can still bias inference. Manual override remains available. Inference is not hardware verification.
- `BatterySnapshot`: immutable sample with elapsed time, raw current, counter, voltage, temperature, status, percentage and signed battery-side watts. Not wall charger power.
- `MainActivity`: native dashboard, four 60-second live graphs, Minimalist theme selector, recording controls and latest 100 session summaries.
- `MonitoringEngine`: single worker and reader; 1 s while visible, 5 s while charging in the awake background, 30 s otherwise awake in the background. No periodic screen-off sampling; screen/charge/level events can trigger a sample.
- `BatteryMonitorService`: explicit user-started foreground service with notification and Stop action. No automatic reboot or process-death restart. Notification permission required by ION on API 33+. The specialUse foreground-service type requires distribution policy review.
- `SessionStore`: SQLite summaries, 30-second periodic checkpoints and screen-off checkpoints; charging/discharging segmentation while recording is enabled; interrupted rows marked on reopening. No persistent per-sample graph history yet. Session boundaries use observed readings.
- `EnergyInterval`: gap and calibration-boundary rejection; sampled energy and coverage instead of extrapolated screen-off watts. Charge-counter endpoint difference is raw net change, not verified capacity.

The calibration approach is informed by reviewing ONYX but implemented independently for public APIs only. No direct source copied, no shared dependencies. The repository includes the GPL-3.0 license. No release distribution yet.

## Device checklist

1. Install and open; confirm battery percentage, voltage and temperature against another monitor. Inspect raw current and calibration label.
2. Unplug and verify negative current/watts; plug in and verify positive net battery current while charging. Full/limited charging may be near zero or negative.
3. Observe automatic inference while awake; an mA-reporting device can require at least two minutes with changing charge counter. Try manual µA/mA and reset; reopen and verify persistence.
4. Repeat on Redmi Turbo 4 Pro and Honor 400 Pro; record raw readings, normalized readings, status and confidence. On ambiguous sensors compare against a trusted reference before accepting results.
5. Switch Light/Dark/System; rotate, background and resume. Start monitoring, confirm notification, lock/unlock, switch charging state, and stop via the notification. Refresh session history and inspect coverage and counter change. Force-stop during recording, reopen and verify an interrupted row; monitoring must not silently restart.
6. Test with a device missing current or counter support; verify missing reads are not treated as valid zero. Some vendor firmware reports false zero; this cannot always be distinguished from genuine zero.

## Next milestones

I5 optional Usage Access; I6 charging/discharge/sleep; I7 capacity estimation; I8 alerts and QS tile; I9 history/export; I10 refinement; I11 device/overhead tests; I12 release. Privileged access and companion integration excluded from Standard mode.
