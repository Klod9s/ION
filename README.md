# ION · Battery monitor

This experimental branch has two builds. **Standard** is the default and works without elevated access. **Advanced** adds an optional diagnostics page. Both use the same minimal light and dark themes, package ID, local database and recording engine. Install with the same signing key to switch builds in place. Stop recording before updating the APK.

## Build and test

Use Android SDK 37, Gradle 9.6.0 and AGP 9.5.1. The Gradle daemon requests JDK 25. Set `sdk.dir` locally if the committed development path differs. This checkout contains wrapper properties only. Use your existing wrapper JAR or replace `java -jar gradle\wrapper\gradle-wrapper.jar` with an installed `gradle` command.

From the ION directory in PowerShell, build Standard with

```powershell
java -jar gradle\wrapper\gradle-wrapper.jar testDebugUnitTest lintDebug lintRelease assembleDebug assembleRelease
```

To test Advanced, run

```powershell
java -jar gradle\wrapper\gradle-wrapper.jar -PionAdvanced=true testDebugUnitTest lintDebug lintRelease assembleDebug assembleRelease
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

Both commands use the same output paths. Install the desired APK before switching builds. The release APK is unsigned. Standard excludes the elevated source set, Shizuku provider, ADB libraries and Internet permission. Advanced uses a restricted JitPack repository for libadb and SPAKE2. See [dependency notices](THIRD_PARTY_NOTICES.md).

## Standard monitoring

- **Monitor** shows signed battery-side power, current, voltage, temperature, charge counter and calibration. Start monitoring to record with a visible notification. When a charging or discharging session spans at least 10 minutes and three percentage points in the expected direction, a rough time to full or empty appears under the level. Changes in load or charging speed affect this estimate.
- **Sessions** contains history, comparisons, export and restore. The menu's **Discharge summary** covers the last 24 hours and seven days. Only completed or stopped discharge sessions wholly inside each window with consistent timestamps count. Screen rates use valid counter coverage. Results can omit parts of the day.
- **Session analysis → App activity** optionally queries Usage Access on demand. It looks up this phone's activity during the session time, limited to the last 24 hours of the session and 20,000 events. Imported sessions still query this phone. Foreground minutes can overlap and do not measure energy. No package history is stored.
- **Health** estimates capacity from qualified charging sessions and a user-entered design capacity. It can take several sessions to build evidence.
- **Settings** contains theme, calibration, optional usage access and threshold alerts. Screen transitions now split elapsed time at an observed broadcast. Multiple or unobserved transitions remain unassigned. Mixed counter deltas are excluded. There is no timer during screen-off, reboot autostart or wake lock. Android can delay broadcasts and alerts.

The database stays at version 3. There is no persistent per-sample charging curve. Device testing is still required for notification delivery, sensor accuracy, session continuity and overhead.

## Optional battery insights

In Advanced, open **Settings → Advanced → Battery insights**. Choose a source and tap **Read snapshot**. Each read is independent. Access failures do not switch to another source or stop recording.

| Source | Setup and behavior |
| --- | --- |
| Shizuku | Start Shizuku and grant ION access on request. ION uses a temporary user service for one fixed read, then unbinds. |
| Wireless ADB | On Android 11 or newer, use split screen with Developer options → Wireless debugging. Open **Pair device with pairing code**. Enter the pairing port and six digits in ION. After pairing, enter the separate **connection port** shown on the main Wireless debugging page. Update it when Android changes ports. |
| Root | Select Root explicitly and approve the superuser request. Kernel wakeup counts are shown when the kernel exposes a supported table. Root-backed Shizuku or ADB can provide these too. |

Wireless ADB is restricted to `127.0.0.1`. The local identity is encrypted with Android Keystore and stored outside backups. To revoke it, forget the local key in ION and remove ION from Android's paired devices. The pairing code and snapshot data are not written to session storage. Reinstalling Standard alone does not revoke pairing. Advanced lint flags trust-manager implementations in libadb and Bouncy Castle. Do not extend this client to remote hosts without a separate transport review.

The app reads Android's current BatteryStats window with `dumpsys -t 8 batterystats -c --charged`. Estimated per-UID drain and component estimates overlap. Sampled ION energy and system estimates can have very different time windows. Shared UIDs stay grouped. Unknown UIDs retain their numeric labels. Output is bounded, so unusually large reports may omit entries. See [Android battery diagnostics](https://developer.android.com/tools/dumpsys#battery).

Tap **Use as baseline**, use the phone while unplugged and return to read again. Comparisons require the same statistics start time, more time on battery and a nondecreasing total. The ranking shows increases only for UIDs with matching labels in both reads. Closing or recreating the screen, including rotation, clears the in-memory baseline.

Available battery, BMS and USB values use standard Linux power-supply units. Drivers can disagree or use other units. Full/design ratios are separate from Standard health estimates. USB limits do not measure wall power. Kernel wakeup counts may span the current boot. These tools issue no charging, kernel or BatteryStats reset commands.

### On-device checks before merging

1. Start a Standard recording, lock and unlock the phone, and check screen-off duration. Stop, open the session and test Usage Access granted, denied and revoked. Check the discharge summary and an existing backup.
2. Install Advanced over Standard. Confirm old sessions and settings survive. With monitoring running, deny Shizuku and root, use an incorrect port, then confirm the recording still progresses.
3. Read with each available method. Compare against Android's battery usage view over the same time period. Repeat after a workload, verify the baseline comparison and check unsupported fields. Disconnect each source and retry.
4. Forget the ADB key, remove the pairing on Android, then pair again. Rotate during a read and leave the screen. Check that the old result cannot appear on the new screen.
5. Reinstall Standard with the same signer. Confirm normal monitoring and history still work. Compare idle drain in matched screen-off runs without simultaneous monitoring apps.

## Architecture

- `BatteryReader`: public BatteryManager properties and sticky battery broadcast, missing-value handling, firmware-scoped inferred unit/sign preferences.
- `CurrentCalibration`: Android µA default (unverified); repeat high-value evidence for inferred µA; two independent charge-counter windows for inferred mA; manual override and reset; conservative sign learning while unplugged and discharging. No vendor-specific shortcut. Charge counter is assumed to be µAh; nonconforming counters can still bias inference. Manual override remains available. Inference is not hardware verification.
- `BatterySnapshot`: immutable sample with elapsed time, raw current, counter, voltage, temperature, status, percentage and signed battery-side watts. Not wall charger power.
- `MainActivity`: four-tab native dashboard, one 60-second current graph, minimal controls, recording controls and latest 100 session summaries.
- `MonitoringEngine`: single worker and reader; 1 s while visible, 5 s while charging in the awake background, 30 s otherwise awake in the background. No periodic screen-off sampling; screen/charge/level events can trigger a sample.
- `BatteryMonitorService`: explicit user-started foreground service with notification and Stop action. No automatic reboot or process-death restart. Notification permission required by ION on API 33+. The specialUse foreground-service type requires distribution policy review.
- `SessionStore`: SQLite summaries, 30-second periodic checkpoints and screen-off checkpoints; charging/discharging segmentation while recording is enabled; interrupted rows marked on reopening. No persistent per-sample graph history yet. Session boundaries use observed readings.
- `EnergyInterval`: gap and calibration-boundary rejection; sampled energy and coverage instead of extrapolated screen-off watts. Charge-counter endpoint difference is raw net change, not verified capacity.

The calibration approach is informed by reviewing ONYX but implemented independently for public APIs only. The optional Advanced build separately adapts ONYX pairing and identity handling. The repository includes the GPL-3.0 license. No release distribution yet.

## Device checklist

1. Install and open; confirm battery percentage, voltage and temperature against another monitor. Inspect raw current and calibration label.
2. Unplug and verify negative current/watts; plug in and verify positive net battery current while charging. Full/limited charging may be near zero or negative.
3. Observe automatic inference while awake; an mA-reporting device can require at least two minutes with changing charge counter. Try manual µA/mA and reset; reopen and verify persistence.
4. Repeat on Redmi Turbo 4 Pro and Honor 400 Pro; record raw readings, normalized readings, status and confidence. On ambiguous sensors compare against a trusted reference before accepting results.
5. Check minimal dashboard, current graph, inputs, all confirmation dialogs and selection lists; rotate, background and resume. Start monitoring, confirm notification, lock/unlock, switch charging state, and stop via the notification. Refresh session history and inspect coverage and counter change. Force-stop during recording, reopen and verify an interrupted row; monitoring must not silently restart.
6. Test with a device missing current or counter support; verify missing reads are not treated as valid zero. Some vendor firmware reports false zero; this cannot always be distinguished from genuine zero.

## I5–I7 analysis

- App activity: optional Usage Access, read on explicit request only, last hour of observed resumed-activity events. No app-power attribution or permanent app history; incomplete intervals, split-screen and OEM event behavior limit accuracy. No polling or additional worker.
- Session analysis: sampled average power/current, peak watts (only with consistent calibration), maximum temperature, level change per hour, rough active-session projection, screen-on/off counter rates and coverage durations, deep sleep estimated from elapsed time minus uptime. Multiple or unobserved screen transitions remain unassigned.
- Health: user-provided rated design capacity; median of up to 20 qualified completed/stopped charging sessions. Requires at least 20 percentage points over 10 minutes, plausible monotonic charge-counter readings without large gaps, and plausible capacity. Estimates are gauge-based; displayed confidence describes repeatability, not accuracy. Cycle count is available on Android 14+ only if reported.
- SQLite version 2 adds nullable columns without dropping existing sessions. Older sessions have no retroactive health or screen statistics. No continuous charging curve or persistent app timeline yet.
- Verify upgrade without data loss; grant/deny/revoke Usage Access; record unplugged screen-on then screen-off; charge over a 20-point range; check capacity and missing sensor handling.

## I8–I9 notifications and history

- Monitoring records Full, Not charging and Unknown as separate session states, including at 100%. Ambiguous states report net counter change and screen/sleep statistics, not directional energy.
- Optional charge target (50–100%), low battery (5–40%) and temperature (35–60 °C) alerts; enter 0 to disable. Alerts require active monitoring and enabled notifications. Independent alert hysteresis avoids repeated notifications; changing one threshold does not rearm unrelated alerts. No charging controls, exact alarms, wake locks or separate sampling loop. The monitor notification updates at most every 30 seconds when a sample is available.
- Quick Settings tile starts through the visible activity with confirmation and stops the running monitor. Add it from the Android tile editor.
- Compare or delete finished sessions from the latest 100 rows. CSV exports and JSON backups include all finished sessions up to 10,000 records/12 MiB, not settings or active sessions. Restore merges by stable identifier without overwriting an existing record; invalid archives roll back. Restored capacity estimates must agree with their original charging endpoints. Restore only your own device history if using battery health estimates. Stop monitoring before restoring. Files are chosen through Android's document picker.
- Database version 3 adds stable session IDs while preserving prior history. Alert and session-mode regression tests run in the Gradle test suite.
- Test at 100% while plugged in, start/stop via the tile and notification, configure an alert, compare two finished sessions, export CSV, and restore the same JSON twice. Verify no duplicate rows and no history loss.

### I10 analysis, health and settings refinement

Session cards open an internal read-only analysis screen; use Compare with… to pin session A and tap another finished session B. Both screens query stored session data on the existing worker. Comparisons display coverage and missing measurements explicitly; they do not infer charger input efficiency. Health uses the same qualified capacity estimates in a median/range report, with a design-capacity retention hero and up to 20 estimates. Settings uses collapsible groups and information dialogs. Existing schema and sampling policy are unchanged. History and analysis retain the most recent 100 rows limit. HealthReport unit tests run in the Gradle test suite.

## Minimal theme experiment

This branch preserves the latest four-tab layout, structured session analysis, pinned comparison, health reports, and monitoring behavior from `experimental/onyx-monitor-layout`. The Signature branch remains separate. Settings → Appearance offers Follow system (default), Minimal light, and Minimal dark. Both palettes use flat monochrome surfaces, compact 6dp corners, contrast-aware icons and dialogs, and one non-glowing current graph. Theme changes recreate only the activity; the process-wide monitoring service and stored sessions remain independent. Visual verification on a device is pending.

## I11 — accuracy, lifecycle and efficiency audit

- Sampled energy and peak power now exclude the unverified Android-default current unit. If effective unit or sign changes, earlier sampled totals/peak in the current session are discarded rather than mixing potentially incorrect scales. Counter-based statistics, elapsed duration and capacity qualification are independent. A confidence-label change alone does not reset accumulated totals. Users may see reduced coverage or unavailable energy until automatic inference succeeds or the correct unit is selected manually. Historical finished sessions are not rewritten.
- Avoid duplicate checkpoints, per-sample calibration label allocations, unchanged UI text formatting/updates, notification IPC when all alerts are disabled, repeated screen-state reads, and JSON objects during CSV exports. UI sample delivery is latest-only under main-thread congestion; recording still accounts for each worker sample. Analysis opens using a targeted query for one or two stable session UIDs; deletion and pinning also use those UIDs rather than reusable SQLite row IDs.
- Foreground start is idempotent, blocked monitoring notifications prevent startup, and stale storage failures cannot stop a newer recording request. Failed storage is closed and recovered on the next open. Archive validation rejects impossible sampled totals and peaks; restore remains transactional. No schema migration, new permissions, new worker, wake lock, or sampling cadence change.
- Verification: 80 SDK-free Java assertions passed (24 calibration, 31 monitoring, 25 analysis), using copies verified against the Git blob hashes of the checked-in sources. On-device SQLite and document picker behavior, foreground-service behavior, OEM compatibility and physical battery overhead still need verification.

### I11 device verification

1. Upgrade in place with existing sessions. Verify both themes, rotation, session details, A/B comparison, deletion, CSV export and JSON backup/restore twice. Check an interrupted session after force-stop; no silent restart.
2. Unplug and reset calibration, allow inference, test correct manual unit and return to Automatic. Confirm signed readings and that a unit/polarity change does not contaminate sampled totals. Test a charging session and 100%/Not charging transitions.
3. Rapid start/stop through the app, notification and QS tile; background, screen off/on, and reopen. Disable notifications/channel and verify startup is refused. Re-enable and retry. Confirm independent alert hysteresis.
4. On at least the Redmi and Honor test devices, verify gauge support, counter-based rates, sleep/awake accounting and capacity after a qualifying charge. Compare with a trusted monitor, separately, not concurrently during overhead tests.
5. Compare the pre-audit commit ce748fe against this build in matched conditions: 30 minutes idle baseline, 30 minutes recording in background with screen off, and 30 minutes visible Monitor. Use the same battery range, temperature, radios, brightness/refresh rate and workload; repeat when possible. Disconnect USB or use identical wireless ADB conditions. Do not infer an mA improvement from source review alone. Collect CPU/memory and IonMonitor logs after each run.
