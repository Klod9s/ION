# ION · Battery monitor

ION has one APK with two access modes: **Standard** (default) and **Root**, selected in Settings. Both use the same monitoring engine, minimal themes, package ID and database. Root adds optional, read-only diagnostics without changing the sampling engine. Stop recording before updating the APK and use the same signing key.

## Build and test

Use Android SDK 37, Gradle 9.6.0 and AGP 9.5.1. The Gradle daemon requests JDK 25. Set `sdk.dir` locally if the committed development path differs. This checkout contains wrapper properties only. Use your existing wrapper JAR or replace `java -jar gradle\wrapper\gradle-wrapper.jar` with an installed `gradle` command.

From the ION directory in PowerShell:

```powershell
java -jar gradle\wrapper\gradle-wrapper.jar clean testDebugUnitTest lintDebug lintRelease assembleDebug assembleRelease
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

The release APK is unsigned. There are no privileged transport libraries or Internet permission in the unified runtime. Use **Settings → Access mode** to change modes without reinstalling.

## Standard monitoring

- **Monitor** leads with battery level, status and battery-side power. Positive readings appear without a leading plus. Negative values keep their minus sign on screen, in notifications and in reports. The graph shows the last minute of current. The live rows show average usage or charge per hour, voltage in mV, temperature and the charge counter. Turn the switch **On** to record with a visible notification. **Off** ends recording and keeps the live dashboard available. When a charging or discharging session spans at least 10 minutes and three percentage points in the expected direction, a rough time to full or empty appears under the level. Changes in load or charging speed affect this estimate.
- **Sessions** contains history, comparisons, export, restore and a discharge summary. Tap a session to see battery level, duration and activity. Activity, App usage and Battery readings appear directly in session analysis, expanded by default and individually collapsible. Optional Usage Access enables the inline app report.
- **Health** estimates capacity from qualified charging sessions and a user-entered design capacity. Tap the **Design capacity** tile to set or edit the value. It can take several sessions to build evidence.
- **Settings** groups color mode, current unit, app activity and alerts in one card. Choose System default, Light or Dark. Current calibration stays automatic unless you override the unit. Screen transitions now split elapsed time at an observed broadcast. Multiple or unobserved transitions remain unassigned. Mixed counter deltas are excluded. There is no timer during screen-off, reboot autostart or wake lock. Android can delay broadcasts and alerts.

The database is now version 4. Charging sessions retain bounded observations of power and temperature by battery percentage, not a per-second timeline. Device testing is still required for notification delivery, sensor accuracy, session continuity and overhead.

## Battery usage

The cards below **Charge counter** start at zero. Turning monitoring **On** starts fresh totals for level change, mAh, screen-on and screen-off time, and deep sleep. **Off** freezes the cards in memory until the next start or process exit. The live sensors still work. Saved sessions remain in history. Plugging or unplugging starts a separate history entry while the cards continue adding charge gained and charge used across recorded intervals. The hourly average starts updating after one minute. A tilde marks an estimate. For intervals spanning multiple states, ION divides the measured change by time in each state. Uptime and elapsed time estimate the awake and asleep portions of screen-off time. Actual energy use can differ substantially between these states. Missing counter intervals no longer hide the observed mAh subtotal: the dashboard shows partial totals with counter coverage. Charge gained and charge used are listed separately. This live breakdown never changes saved measurements or health estimates.

Open **Monitor → Battery usage** or **Sessions → ⋮ → Discharge summary**. While recording, the Monitor card shows the current session's screen-on, screen-off and deep-sleep minutes. The detail page uses a snapshot. Tap the refresh icon for new data. Info icons explain each section.

- **Current / Latest** shows the ongoing discharge or the last saved discharge when charging or stopped. **24 hours** and **7 days** combine completed, stopped and live discharges that started within the selected period. A session crossing the start of a period is excluded because older records store totals, not a minute-by-minute history. Unrecorded time is excluded.
- **Time on battery** shows recorded screen-on and screen-off totals. **Drain by screen state** appears when charge-counter data is available and separates charge in mAh, average current, estimated percentage used and counter coverage. Unassigned time stays separate. Deep sleep overlaps screen-off time. Stable screen-off discharges can use counter endpoints up to 12 hours apart. The stricter protections for sampled energy and health are unchanged.
- **Estimated runtime** uses seven days of recorded discharges. Read each row as a separate scenario. The first column starts at the current level and the second assumes a full battery. Mixed use needs 30 minutes of usable level data and at least three percentage points lost. Screen-specific estimates need 15 minutes on or an hour off with at least half of the corresponding time covered, plus at least 0.5% of capacity observed. Rows appear when at least one forecast is available. A dash marks a missing value.
- Screen estimates use the median qualified charging capacity when available, then the design capacity entered in Health. The final fallback uses gauge endpoints from discharges lasting at least 30 minutes with 10 or more percentage points lost per session and at least 20 in total. This fallback never writes to Health.

### App activity

App lists load icons for visible packages on demand. Hidden, shared or removed apps retain a generic icon. With optional Usage Access, open **Apps · last 24 h** for this phone's total screen time, even outside ION recordings. Open a session's **App activity** for its time window, or **Settings → App activity** for the last hour. Android can delay or omit events. The query includes up to one hour of earlier events to identify activities already running. Only time within the requested window counts. Session queries cover up to the last 24 hours and always use this phone's events, even for imported sessions. A 20,000-event cap bounds the report; Usage Access queries run on a separate on-demand report worker (one running and one queued request, idle timeout of ten seconds), using a copied drain ring. Android 15 and newer filter the event types at the source when supported.

| View | What it measures |
| --- | --- |
| Screen on | Observed foreground activity. Split-screen apps may overlap. Android 8 reports foreground time without screen-state events. |
| Screen off | On Android 10 and later, time with a foreground service running while the screen was non-interactive, such as a music player. Overlapping services from one app count once. Other background tasks are not visible here. |
| Drain | Whole-phone discharge while one app was observed in front. Display power, radios and other background activity contribute. Tap a row to see the matched time. |

Drain uses the existing charge counter. A memory-only ring holds up to 2,048 recent screen-on intervals of roughly 30 seconds or longer, without package names. Only entire measured intervals inside one app's foreground time qualify. Switching apps or sharing the screen can reduce coverage. Closing the process loses this buffer. Saved sessions keep their ordinary totals. No new permission, polling loop, database table for app attribution or wake lock is needed.

### Quick device checks

1. Record an unplugged session. Use one app for a few minutes, switch apps, then lock the phone while playing music. Unlock, wait for updated Android events and compare the session totals with the app rows. Confirm the music service can appear under **Screen off** on supported devices.
2. Compare the phone's last 24 hours with the recorded 24-hour discharge summary. The former includes charging and time when ION was stopped. Revoke Usage Access and verify the regular monitor still works.
3. Check a long idle interval, a quick lock/unlock, split screen, missing counter support and process restart. Confirm unavailable estimates remain blank and the saved discharge survives. Verify both light and dark themes with large text.
4. Run `connectedDebugAndroidTest` on a test device to check the switch, tab navigation, current unit controls and activity recreation. The test uses a separate switch for simulated service responses.
5. For power comparisons, match the battery range, brightness, radios, refresh rate and workload. Test each monitor separately, including a baseline without monitoring. Check long screen-off runs as well as interactive use.

## Optional Root battery insights

Choose **Settings → Access mode → Root**, then use the refresh icon in Health, System battery usage (Battery usage), or the System view of App usage. Full capacity and hardware health remain visible in Standard with unavailable values. Settings → Detailed diagnostics retains the full report and baseline comparisons. An explicit refresh requests superuser authorization. No root command runs merely by opening the app, choosing Root mode or recording a session. Root denial, an unavailable superuser binary or an unsupported driver produces an unavailable report, not a monitoring failure. Return to Standard whenever desired.

The app uses a bounded, fixed read-only root command, verifies UID 0 and does not accept arbitrary shell commands. No Shizuku service, wireless pairing, network discovery or ADB transport is included. Usage Access remains the ordinary app activity source in both modes. If upgrading from an experimental Wireless ADB build, remove ION's old paired device in Android Wireless debugging and revoke its old Shizuku authorization manually; this APK does not use those credentials.

The app reads Android's current BatteryStats window with `dumpsys -t 8 batterystats -c --charged`. Estimated per-UID drain and component estimates overlap. Sampled ION energy and system estimates can have very different time windows. Shared UIDs stay grouped. Unknown UIDs retain their numeric labels. Output is bounded, so unusually large reports may omit entries. See [Android battery diagnostics](https://developer.android.com/tools/dumpsys#battery).

Tap **Use as baseline**, use the phone while unplugged and return to read again. Comparisons require the same statistics start time, more time on battery and a nondecreasing total. The ranking shows increases only for UIDs with matching labels in both reads. Matching device components and average estimated drain during additional on-battery time are also shown. Closing or recreating the screen, including rotation, clears the in-memory baseline.

Available battery, BMS and USB values use standard Linux power-supply units. Drivers can disagree or use other units. Full/design ratios are separate from Standard health estimates. USB limits do not measure wall power. Kernel wakeup counts may span the current boot. These tools issue no charging, kernel or BatteryStats reset commands.

### On-device checks before merging

1. Verify Standard works on an unrooted phone, with optional Usage Access and without root prompts. Confirm session history survives the upgrade.
2. While recording, select Root. Confirm there is no superuser request until Read snapshot. Deny the request and verify recording continues; retry and grant on a rooted phone.
3. Compare the read-only battery report with Android battery usage, including baseline comparisons, missing fields and vendor-specific sensors. Verify timeouts and rotation/back navigation.
4. Switch back to Standard during monitoring; confirm Root entry points disappear and settings survive recreation. Root mode does not change monitoring cadence.
5. Benchmark matching screen-off and visible monitoring runs. Run connectedDebugAndroidTest for the mode-gating, database migration and existing UI tests.

## Architecture

- `BatteryReader`: public BatteryManager properties and sticky battery broadcast, missing-value handling, firmware-scoped inferred unit/sign preferences.
- `CurrentCalibration`: Android µA default (unverified); repeat high-value evidence for inferred µA; two independent charge-counter windows for inferred mA; manual override and reset; conservative sign learning while unplugged and discharging. No vendor-specific shortcut. Charge counter is assumed to be µAh; nonconforming counters can still bias inference. Manual override remains available. Inference is not hardware verification.
- `BatterySnapshot`: immutable sample with elapsed time, raw current, counter, voltage, temperature, status, percentage and signed battery-side watts. Not wall charger power.
- `MainActivity`: four-tab native dashboard, one 60-second current graph, minimal controls, recording controls and latest 100 session summaries.
- `MonitoringEngine`: one worker and reader. The Monitor tab refreshes every second. Sessions, Health and Settings do not subscribe to live samples. Health reads the cycle count on refresh. While recording with the screen on and no live subscriber, the worker finishes its pending interval, then samples every 5 s when charging or 30 s otherwise. Screen-off events can trigger a reading without a periodic timer.
- `BatteryMonitorService`: explicit user-started foreground service with notification and **Turn off** action. No automatic reboot or process-death restart. Notification permission required by ION on API 33+. The specialUse foreground-service type requires distribution policy review.
- `SessionStore`: SQLite summaries, 30-second periodic checkpoints and screen-off checkpoints; charging/discharging segmentation while recording is enabled; interrupted rows marked on reopening. Charging sessions save at most 101 observed state-of-charge points; discharge sessions do not save a per-sample history. Session boundaries use observed readings.
- `EnergyInterval`: gap and calibration-boundary rejection; sampled energy and coverage instead of extrapolated screen-off watts. Charge-counter endpoint difference is raw net change, not verified capacity.

The calibration approach is informed by reviewing ONYX but implemented independently for public APIs only. Historical transport experiments remain in the experimental/battery-insights branch. The repository includes the GPL-3.0 license. No release distribution yet.

## Device checklist

1. Install and open; confirm battery percentage, voltage and temperature against another monitor. Inspect raw current and calibration label.
2. Unplug and verify negative current/watts; plug in and verify positive net battery current while charging. Full/limited charging may be near zero or negative.
3. Observe automatic inference while awake; an mA-reporting device can require at least two minutes with changing charge counter. Try manual µA/mA and reset; reopen and verify persistence.
4. Repeat on Redmi Turbo 4 Pro and Honor 400 Pro; record raw readings, normalized readings, status and confidence. On ambiguous sensors compare against a trusted reference before accepting results.
5. Check minimal dashboard, current graph, inputs, all confirmation dialogs and selection lists; rotate, background and resume. Turn monitoring on, confirm the notification, lock and unlock, switch charging state, then turn it off via the notification. Confirm the switch follows the notification and Quick Settings tile. Check that the cards freeze, survive rotation and return to zero on the next start. Refresh session history and inspect coverage and counter change. Force-stop during recording, reopen and verify an interrupted row; monitoring must not silently restart.
6. Test with a device missing current or counter support; verify missing reads are not treated as valid zero. Some vendor firmware reports false zero; this cannot always be distinguished from genuine zero.

## I5–I7 analysis

- App activity: optional Usage Access, read on explicit request only, with screen state, foreground activities and service intervals where available. The Drain view matches recent whole-device readings. Incomplete intervals, split-screen and OEM event behavior limit accuracy. No polling; the report worker is temporary.
- Session analysis: sampled average power/current, peak watts (only with consistent calibration), maximum temperature, level change per hour, rough active-session projection, screen-on/off counter rates and coverage durations, deep sleep estimated from elapsed time minus uptime. Multiple or unobserved screen transitions remain unassigned.
- Health: user-provided rated design capacity; median of up to 20 qualified completed/stopped charging sessions. Requires at least 20 percentage points over 10 minutes, plausible monotonic charge-counter readings without large gaps, and plausible capacity. Estimates are gauge-based; displayed confidence describes repeatability, not accuracy. Cycle count is available on Android 14+ only if reported.
- SQLite version 2 adds nullable columns without dropping existing sessions. Older sessions have no retroactive health or screen statistics. The charging observation chart is sparse, and no persistent app timeline is kept.
- Verify upgrade without data loss; grant/deny/revoke Usage Access; record unplugged screen-on then screen-off; charge over a 20-point range; check capacity and missing sensor handling.

## I8–I9 notifications and history

- Monitoring records Full, Not charging and Unknown as separate session states, including at 100%. Ambiguous states report net counter change and screen/sleep statistics, not directional energy.
- Optional charge target (50–100%), low battery (5–40%) and temperature (35–60 °C) alerts. Under **Settings → Battery alerts**, enable each alert separately, drag the slider or tap the arrows for one-point adjustments, then tap **Save**. Disabled alerts stay off. Alerts require active monitoring and enabled notifications. Independent alert hysteresis avoids repeated notifications; changing one threshold does not rearm unrelated alerts. No charging controls, exact alarms, wake locks or separate sampling loop. The monitor notification updates at most every 30 seconds when a sample is available.
- Quick Settings tile starts through the visible activity with confirmation and stops the running monitor. Add it from the Android tile editor.
- Compare or delete finished sessions from the latest 100 rows. CSV exports and JSON backups include all finished sessions up to 10,000 records/12 MiB, not settings or active sessions. Restore merges by stable identifier without overwriting an existing record; invalid archives roll back. Restored capacity estimates must agree with their original charging endpoints. Restore only your own device history if using battery health estimates. Stop monitoring before restoring. Files are chosen through Android's document picker.
- Database version 3 adds stable session IDs while preserving prior history. Alert and session-mode regression tests run in the Gradle test suite.
- Test at 100% while plugged in, start/stop via the tile and notification, configure an alert, compare two finished sessions, export CSV, and restore the same JSON twice. Verify no duplicate rows and no history loss.

### I10 analysis, health and settings refinement

Session cards open an internal read-only analysis screen; use Compare with… to pin session A and tap another finished session B. Both screens query stored session data on the existing worker. Comparisons display coverage and missing measurements explicitly; they do not infer charger input efficiency. Health uses the same qualified capacity estimates in a median/range report, with a design-capacity retention hero and up to 20 estimates. Settings shows actions in one card with adjacent information buttons. Existing schema and sampling policy are unchanged. History retains the most recent 100 rows limit; selected analysis queries use stable session IDs. HealthReport unit tests run in the Gradle test suite.

## Minimal theme experiment

This branch preserves the latest four-tab layout, structured session analysis, pinned comparison, health reports, and monitoring behavior from `experimental/onyx-monitor-layout`. The Signature branch remains separate. Settings → Color mode offers System default, Light and Dark. Both palettes use flat monochrome surfaces, compact 6dp corners, contrast-aware icons and dialogs, and one non-glowing current graph. Theme changes recreate only the activity; the process-wide monitoring service and stored sessions remain independent. Visual verification on a device is pending.

## I11 — accuracy, lifecycle and efficiency audit

- Sampled energy and peak power now exclude the unverified Android-default current unit. If effective unit or sign changes, earlier sampled totals/peak in the current session are discarded rather than mixing potentially incorrect scales. Counter-based statistics, elapsed duration and capacity qualification are independent. A confidence-label change alone does not reset accumulated totals. Users may see reduced coverage or unavailable energy until automatic inference succeeds or the correct unit is selected manually. Historical finished sessions are not rewritten.
- Avoid duplicate checkpoints, per-sample calibration label allocations, unchanged UI text formatting/updates, notification IPC when all alerts are disabled, repeated screen-state reads, and JSON objects during CSV exports. UI sample delivery is latest-only under main-thread congestion; recording still accounts for each worker sample. Analysis opens using a targeted query for one or two stable session UIDs; deletion and pinning also use those UIDs rather than reusable SQLite row IDs.
- Foreground start is idempotent, blocked monitoring notifications prevent startup, and stale storage failures cannot stop a newer recording request. Failed storage is closed and recovered on the next open. Archive validation rejects impossible sampled totals and peaks; restore remains transactional. Those I11 changes did not add a migration, permissions, worker, wake lock or sampling cadence change; the later observation and reporting features are described below.
- Verification: 80 SDK-free Java assertions passed (24 calibration, 31 monitoring, 25 analysis), using copies verified against the Git blob hashes of the checked-in sources. On-device SQLite and document picker behavior, foreground-service behavior, OEM compatibility and physical battery overhead still need verification.

### I11 device verification

1. Upgrade in place with existing sessions. Verify both themes, rotation, session details, A/B comparison, deletion, CSV export and JSON backup/restore twice. Check an interrupted session after force-stop; no silent restart.
2. Unplug and reset calibration, allow inference, test correct manual unit and return to Automatic. Confirm signed readings and that a unit/polarity change does not contaminate sampled totals. Test a charging session and 100%/Not charging transitions.
3. Rapid start/stop through the app, notification and QS tile; background, screen off/on, and reopen. Disable notifications/channel and verify startup is refused. Re-enable and retry. Confirm independent alert hysteresis.
4. On at least the Redmi and Honor test devices, verify gauge support, counter-based rates, sleep/awake accounting and capacity after a qualifying charge. Compare with a trusted monitor, separately, not concurrently during overhead tests.
5. Compare the pre-audit commit ce748fe against this build in matched conditions: 30 minutes idle baseline, 30 minutes recording in background with screen off, and 30 minutes visible Monitor. Use the same battery range, temperature, radios, brightness/refresh rate and workload; repeat when possible. Disconnect USB or use identical wireless ADB conditions. Do not infer an mA improvement from source review alone. Collect CPU/memory and IonMonitor logs after each run.

## Charging observations and final feature additions (development)

- Charging session details show level gain per hour, net gauge charge gained, average and peak battery-side power, maximum temperature and separate sparse power/temperature charts. Each chart retains the first valid observation for each integer battery level (up to 101 points). Unverified power is omitted; a unit/polarity correction clears earlier power observations, not temperature. No interpolation, additional sensor reads, or screen-off timer. Saved history before this version has no retroactively invented curve.
- Database v4 adds one nullable column without dropping sessions. JSON backups preserve valid curves and remain compatible with v1 archives lacking them. CSV retains the existing summary columns. The existing 12 MiB archive size limit still applies. Back up before upgrading; older v3 APKs cannot open the upgraded database in place. Standard and Root share the same v4 database.
- Health displays a trend of up to 20 qualified estimates ordered by session date; the confidence label describes consistency rather than directly measured wear. Dashboard charge totals expose observed subtotals and partial coverage. Estimated mixed-screen allocations remain separate from measured saved session counters; long wake transitions can therefore have different coverage.
- In Root mode, App usage includes a separate optional per-UID report with an explicit distinction between the Android BatteryStats window and ION's selected time period. Usage Access is enough for ordinary activity tracking. No elevated access is needed for Standard. The new bounded report worker exists only for requested reports and does not run periodic work. Root access remains explicitly requested and read-only.
- New regression coverage: curve bounds and encoding, calibration corrections, partial coverage and mixed charging/discharging, copied drain windows, Root BatteryStats baseline comparisons and isolated Android v3-to-v4 migration/backup validation. The new full Gradle and Android tests have been added but not executed here. A separate SDK-free Java smoke harness passed 32 assertions against five source copies whose Git blob hashes matched the latest repository files (charging observations, archive encoding, calibration and partial/mixed dashboard accounting). Build the unified APK and verify both access modes, migration, permissions, long screen-off monitoring and root denial/grant before tagging a release. Version/signing remain unchanged pending these checks.

## Analysis layout and contextual Root readings

Session details are ordered Activity, App usage, Battery readings. A coverage bar shows measured and unmeasured durations. Net counter changes are distinguished from sampled charge/energy; charging observations remain inside Battery readings. Session app usage loads once on opening or explicit refresh using the existing bounded report worker. The separate device-wide app usage report remains available. Root statistics appear in Health, Battery Usage and App Usage, not Monitor; one process-local snapshot is shared across panels and timestamped. Only explicit refresh starts a root read; at most one is in flight. Switching access modes invalidates the cache and in-flight results. No changes to the sampling engine, database or session accounting. Android compilation, lint and visual/device checks remain pending.

### App usage display and background reliability

App usage shows one card per app, with foreground time, observed background-service time, drain percentage and mAh together. Percent means share of all matched phone drain in that report, not percentage points of battery capacity. Root system estimates are available in the standalone App usage page, not session analysis. Session app usage loads automatically and has no source selector or reload button. Selecting System estimates in the standalone report triggers a read automatically. Full capacity and hardware health form the last row of the existing Health grid. Design capacity uses the user's manual value, falling back to a supported hardware value in Root mode; cycles prefer the public Android value and fall back to the selected hardware source. Hardware health uses one driver source and never mixes capacity values from different sources. Entering Health in Root mode automatically reads a snapshot if none is cached; the existing Health refresh can request a newer snapshot. No periodic root reads. Missing or zero denominators display a dash. Hardware readings have been removed from Monitor; the full driver report remains in Settings → Detailed diagnostics. On the first normal launch where Android reports battery optimization is active, a dismissible recommendation opens ION's system app settings. Users can reopen it through Settings → Background battery. ION does not change optimization settings itself, request an exemption permission or add a wake lock. OEM menu names and restrictions vary. Android build and device validation of these UI changes remain pending.

## Reliability audit branch

- Stop captures a final gauge sample when the previous reading is at least 500 ms old. If the battery mode changes, the previous session closes at the observed boundary and the ambiguous interval contributes duration only, not sampled energy, screen time or counter allocation. Capacity still uses the last actually observed endpoints. Exact long screen-off wake endpoints are accepted; a mixed interval remains unassigned in saved measured screen counters.
- Calibration accepts normal 30-second awake background samples (35-second gap limit, up to 150 seconds for a counter window); screen transitions and actual pauses still invalidate evidence. Mixed-direction dashboard totals show gained and used charge separately, rather than displaying a combined rate.
- Database v5 adds `drain_windows` non-destructively. Up to 32,768 anonymous, approximately 30-second screen-on counter windows are retained locally; each report considers up to the newest 2,048 matching windows, including uncommitted completed windows. Writes join existing session checkpoints and session deletion removes matching windows. App names and Usage Access events are not stored. OS usage history can expire, older measurements can be evicted, and v1 JSON/CSV exports remain summary-only (drain windows are not exported). Back up before upgrading; do not install an older v4 APK over v5 data.
- Hardware snapshots refresh on Health entry if older than five minutes; no periodic root polling. Oversized root output fails instead of silently truncating; a failed BatteryStats command discards its partial stats but can retain independent hardware data. Report worker keeps one running and one newest queued report.
- Added calibration, boundary, drain reconstruction, root parser and report queue regression tests plus SQLite v3 migration and v5 final-sample/reopen/delete tests. 18 independent SDK-free smoke assertions passed using nine source copies verified by Git blob hashes. Full Android compilation, lint, SQLite instrumentation and physical overhead testing remain pending.
