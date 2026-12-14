# ION — Standard mode | 0.4.0-dev

I0–I9: native Android battery reader, ION Signature (neon yellow), live charts, user-started foreground recording and SQLite session summaries. No root, Shizuku, WADB, companion dependencies, internet permission or wake lock. Not a completed battery monitor yet.

## Build (Windows)

The project matches the AGP 9.5.1 / Gradle 9.6.0 / API 37 setup inspected in ONYX's master branch; use the same installed JDK and Android SDK. Java source level 11, minSdk 26. The wrapper properties are included, but the binary wrapper JAR and launch scripts are NOT in this archive. Copy them from your existing ONYX checkout (do not copy app/build files or signing secrets). In Command Prompt, from the extracted ION directory:

```cmd
copy "C:\Users\Seren\AndroidStudioProjects\MyApplication final test legion\gradle\wrapper\gradle-wrapper.jar" gradle\wrapper\gradle-wrapper.jar
java -jar gradle\wrapper\gradle-wrapper.jar testDebugUnitTest lintDebug assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

If Android Studio needs SDK location, open the project and configure its SDK, or set `sdk.dir` in local.properties. The jar path above assumes the previous ONYX checkout location; adapt if it moved. Alternatively use installed Gradle 9.6.0 to generate the wrapper. Debug signing only, no release key. Android build/device testing not performed in the packaging environment (no SDK or Gradle). Use `tools/test-core.sh` (JDK 11+) to run calibration, monitoring and new analysis checks. The new checks have not been executed in this environment. Android build, UI, service lifecycle, SQLite and overhead still require device verification.

## Architecture

- `BatteryReader`: public BatteryManager properties and sticky battery broadcast, missing-value handling, firmware-scoped inferred unit/sign preferences.
- `CurrentCalibration`: Android µA default (unverified); repeat high-value evidence for inferred µA; two independent charge-counter windows for inferred mA; manual override and reset; conservative sign learning while unplugged and discharging. No vendor-specific shortcut. Charge counter is assumed to be µAh; nonconforming counters can still bias inference. Manual override remains available. Inference is not hardware verification.
- `BatterySnapshot`: immutable sample with elapsed time, raw current, counter, voltage, temperature, status, percentage and signed battery-side watts. Not wall charger power.
- `MainActivity`: native dashboard, four 60-second live graphs, signature glass-style controls, recording controls and latest 100 session summaries.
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
5. Check signature dashboard, graphs, inputs, all confirmation dialogs and selection lists; rotate, background and resume. Start monitoring, confirm notification, lock/unlock, switch charging state, and stop via the notification. Refresh session history and inspect coverage and counter change. Force-stop during recording, reopen and verify an interrupted row; monitoring must not silently restart.
6. Test with a device missing current or counter support; verify missing reads are not treated as valid zero. Some vendor firmware reports false zero; this cannot always be distinguished from genuine zero.

## I5–I7 analysis

- App activity: optional Usage Access, read on explicit request only, last hour of observed resumed-activity events. No app-power attribution or permanent app history; incomplete intervals, split-screen and OEM event behavior limit accuracy. No polling or additional worker.
- Session analysis: sampled average power/current, peak watts (only with consistent calibration), maximum temperature, level change per hour, rough active-session projection, screen-on/off counter rates and coverage durations, deep sleep estimated from elapsed time minus uptime. Ambiguous screen transitions remain unassigned.
- Health: user-provided rated design capacity; median of up to 20 qualified completed/stopped charging sessions. Requires at least 20 percentage points over 10 minutes, plausible monotonic charge-counter readings without large gaps, and plausible capacity. Estimates are gauge-based; displayed confidence describes repeatability, not accuracy. Cycle count is available on Android 14+ only if reported.
- SQLite version 2 adds nullable columns without dropping existing sessions. Older sessions have no retroactive health or screen statistics. No continuous charging curve or persistent app timeline yet.
- Verify upgrade without data loss; grant/deny/revoke Usage Access; record unplugged screen-on then screen-off; charge over a 20-point range; check capacity and missing sensor handling.

## I8–I9 notifications and history

- Monitoring records Full, Not charging and Unknown as separate session states, including at 100%. Ambiguous states report net counter change and screen/sleep statistics, not directional energy.
- Optional charge target (50–100%), low battery (5–40%) and temperature (35–60 °C) alerts; enter 0 to disable. Alerts require active monitoring and enabled notifications. Independent alert hysteresis avoids repeated notifications; changing one threshold does not rearm unrelated alerts. No charging controls, exact alarms, wake locks or separate sampling loop. The monitor notification updates at most every 30 seconds when a sample is available.
- Quick Settings tile starts through the visible activity with confirmation and stops the running monitor. Add it from the Android tile editor.
- Compare or delete finished sessions from the latest 100 rows. CSV exports and JSON backups include all finished sessions up to 10,000 records/12 MiB, not settings or active sessions. Restore merges by stable identifier without overwriting an existing record; invalid archives roll back. Restored capacity estimates must agree with their original charging endpoints. Restore only your own device history if using battery health estimates. Stop monitoring before restoring. Files are chosen through Android's document picker.
- Database version 3 adds stable session IDs while preserving prior history. New alert and session-mode regression tests are in the normal Gradle test suite; execution and Android device verification are pending.
- Test at 100% while plugged in, start/stop via the tile and notification, configure an alert, compare two finished sessions, export CSV, and restore the same JSON twice. Verify no duplicate rows and no history loss.

## Next milestones

I10 refinement; I11 device/overhead tests; I12 release. Privileged access and companion integration excluded from Standard mode.

## Experimental signature theme

This branch replaces the Minimalist appearance with a dark ONYX-inspired signature palette (#EAFF00 accent), gradient cards, static glass-style actions and cached graph glow. All app-owned alert dialogs share a themed builder; validated capacity and alert dialogs retain their custom positive-button handlers. Destructive confirmations use red. System permission dialogs, document pickers, keyboard, notifications and Quick Settings remain system-controlled. No sampler or database changes. Android rendering and lint must be verified on a device.

## Experimental ONYX monitor layout

Four persistent tabs (Monitor, Sessions, Health, Settings), a large signed battery-side wattage hero, one 60-second current chart, and numeric live stats. Calibration and usage controls live in Settings; full session details open from compact history rows. The glass drawable adapts ONYX's actual Monitor glass shader construction, with translucent fills, lower-corner glow and gradient strokes cached on bounds changes. All app dialogs retain shared signature styling, with inset surfaces and padded capacity input. This is a visual/UI branch; no changes to telemetry, service or database. Compile/lint and device rendering still require verification.

### I10 analysis, health and settings refinement

Session cards open an internal read-only analysis screen; use Compare with… to pin session A and tap another finished session B. Both screens query stored session data on the existing worker. Comparisons display coverage and missing measurements explicitly; they do not infer charger input efficiency. Health uses the same qualified capacity estimates in a median/range report, with a design-capacity retention hero and up to 20 estimates. Settings uses collapsible groups and information dialogs. Existing schema and sampling policy are unchanged. History and analysis retain the most recent 100 rows limit. New HealthReport unit tests require running the Gradle test task; device UI and lint verification are pending.

## Minimal theme experiment

This branch preserves the latest four-tab layout, structured session analysis, pinned comparison, health reports, and monitoring behavior from `experimental/onyx-monitor-layout`. The Signature branch remains separate. Settings → Appearance offers Follow system (default), Minimal light, and Minimal dark. Both palettes use flat monochrome surfaces, compact 6dp corners, contrast-aware icons and dialogs, and one non-glowing current graph. Theme changes recreate only the activity; the process-wide monitoring service and stored sessions remain independent. Android build, lint, and visual verification are pending.
