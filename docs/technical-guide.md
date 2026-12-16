# ION technical guide

[Back to ION](../README.md)

## Standard monitoring

Before upgrading a development build, stop recording and export your sessions. Use the same signing key for updates.

- **Monitor** leads with battery level, status and battery-side power. Positive readings appear without a leading plus. Negative values keep their minus sign on screen and in reports. The current graph shows up to 60 seconds from the current visit to Monitor. Switching tabs or leaving the app stops live graph updates. Returning starts a fresh trace without changing session recording. The live rows show average usage or charge per hour, voltage in volts to three decimal places (for example, 4.121 V), temperature and the charge counter. Tap the **Off** status pill to start recording. It shows **On** once the service starts. The notification shows **Monitoring : On** until you stop. Tap it to open ION or use **Turn off** to stop. Battery alerts remain separate. **Off** ends recording and keeps the live dashboard available. When a charging or discharging session spans at least 10 minutes and three percentage points in the expected direction, a rough time to full or empty appears under the level. Changes in load or charging speed affect this estimate.
- **Sessions** contains history, comparisons, export, restore and a discharge summary. Tap a session to see battery level, duration and activity. The duration bar shows each screen state as a share of the whole session. Stripes mark unknown time. The sample coverage bar separates measured and unmeasured time for power and energy. Scheduled sampling pauses while the screen is off, so the two bars often look alike. Delayed or invalid readings can reduce coverage even while the screen is on. Activity, App usage and Battery readings appear directly in session analysis, expanded by default and individually collapsible. **Awake (screen off)** and **Deep sleep** divide known screen-off time. Deep sleep percentage uses screen-off time. For older sessions, a dash marks values that gaps in the recording prevent ION from reconstructing. Optional Usage Access enables the inline app report. The Battery readings section shows net charge-counter change when available. If only current samples are available, it shows **Sampled charge**. Tap its info icon for coverage times, sampled charge and screen-specific current averages. Overall drain uses battery level change per hour. **Screen on drain** and **Screen off drain** show the charge recorded in each state in mAh and, when capacity is available, as an estimated percentage of a full battery. Partial totals cover only measured intervals. Readings spanning both states stay unassigned. The charge counter can measure screen-off changes even without periodic power samples.
- **Health** estimates current capacity from qualified charging sessions. The health percentage also needs the original design capacity. ION checks supported battery drivers and the Android power profile automatically. A manual entry takes priority. Tap the **Design capacity** tile to set or edit the value. It can take several sessions to build evidence.
- **About** contains app updates, support links, metric explanations and credits.
- **Settings** groups color mode, current unit, app activity and alerts in one card. Choose **Signature**, **Light** or **Dark** in one row. Signature is the default when there is no saved theme. An explicit legacy system setting keeps the current light or dark appearance. Current calibration stays automatic unless you override the unit. Screen transitions now split elapsed time at an observed broadcast. Multiple or unobserved transitions remain unassigned. Mixed counter deltas are excluded. There is no timer during screen-off, reboot autostart or wake lock. Android can delay broadcasts and alerts.

ION uses database schema 9. Charging sessions retain bounded observations of power and temperature by battery percentage, not a per-second timeline. Device testing is still required for notification delivery, sensor accuracy, session continuity and overhead.

## Battery usage

Open **Health → Battery usage** or **Sessions → More → Discharge summary**. Tap refresh for a new snapshot.

On **Monitor**, live cards below **Charge counter** start at zero, reset when monitoring starts and freeze on stop until the next start or process exit. The top rows show **Total**, the screen-off breakdown, **Screen on** and **Screen off (combined)** across the recording. The three totals show mAh on the left and duration on the right. The values stack when space is tight. The breakdown shows battery use in mAh and estimated battery percentage for **Awake (screen off)** and **Deep sleep**. Both are included in the combined total. Unknown sleep state can leave some combined usage unassigned. A dash means unavailable. Unknown time stays separate. Tap **Total** or the info icon for charge gained, charge used, screen-off awake and deep sleep durations, unknown time and capacity. When both charging and discharging occur, the cards retain durations and the dialog keeps the two charge totals separate.

**Estimates** shows **Screen on** and **Screen off (combined)** in %/h. Rates restart when charging status changes.

ION divides charge-counter changes by measured hours and converts the result to %/h using the same capacity sources as Battery usage. A tilde marks an estimate. ION splits shared readings by time and excludes missing intervals. Each state needs at least one minute of valid readings covering half its time. **Average charge** in Live readings shows the speed for the current charging period and can fall back to the overall battery level change.

- **Current / Latest** shows the ongoing discharge or the last saved discharge when charging or stopped. **24 hours** and **7 days** combine completed, stopped and live discharges that started within the selected period. A session crossing the start of a period is excluded because older records store totals, not a minute-by-minute history. Unrecorded time is excluded.
- **Time on battery** compares screen-on and screen-off duration, estimated battery used and drain per hour in one card. A tilde marks estimates. A dash means data is unavailable. Tap the info icon for average drain, measured time, coverage, charge in mAh, average current and the capacity source. Unassigned time stays separate. Deep sleep includes only recorded screen-off sleep. Its percentage is total screen-off sleep divided by total screen-off time. If the split is incomplete, only the known duration is shown. Stable screen-off discharges can use counter endpoints up to 12 hours apart. The stricter protections for sampled energy and health are unchanged.
- **Estimated runtime** uses seven days of recorded discharges. Read each row as a separate scenario. The first column starts at the current level and the second assumes a full battery. Mixed use needs 30 minutes of usable level data and at least three percentage points lost. Screen-specific estimates need 15 minutes on or an hour off with at least half of the corresponding time covered, plus at least 0.5% of capacity observed. Rows appear when at least one forecast is available. A dash marks a missing value.
- Screen estimates use the median qualified charging capacity when available, then the detected or manually entered design capacity. The final fallback uses gauge endpoints from discharges lasting at least 30 minutes with 10 or more percentage points lost per session and at least 20 in total. This fallback never writes to Health.

### App activity

App lists load icons for visible packages on demand. Hidden, shared or removed apps retain a generic icon. With optional Usage Access, open **Apps · last 24 h** for this phone’s observed app activity, even outside ION recordings. Open a session's **App activity** for its time window, or **Settings → App activity** for the last hour. Android can delay or omit events. The query includes up to one hour of earlier events to identify activities already running. Only time within the requested window counts. Session queries cover the last 24 hours of that session. A session restored from another installation cannot match local app events. A 20,000-event cap bounds the report. Usage Access queries run on a separate on-demand report worker (one running and one queued request, idle timeout of ten seconds), using a saved row boundary and a copy of pending measurements. Android 15 and newer filter the event types at the source when supported.

| View | What it measures |
| --- | --- |
| Foreground | Observed foreground activity. Split-screen apps may overlap. Android 8 reports foreground time without screen-state events. |
| Background | On Android 10 and later, time running a foreground service while the app is outside the foreground or the screen is off. Overlapping services from one app count once. Other background tasks are not visible here. |
| Drain | Whole-phone discharge while one app was observed in front. Display power, radios and other background activity contribute. Tap a row for matched time, matched percentage and average current. Tap the section info icon for total measured drain, unassigned drain and coverage. |

ION stores up to 32,768 anonymous intervals from the charge counter. New windows target five seconds when readings permit. A single 30-second background reading stays one measurement. A live report includes the latest measured seconds even before a five-second window closes. Opening the report leaves the recording schedule and stored intervals unchanged. If readings overlap after a clock adjustment, ION excludes the conflicting intervals and keeps the rest. Only complete windows inside one exclusive foreground period qualify. Mixed intervals remain unassigned, and recovery from a small gauge rebound is excluded from app matching. Recorded wall-clock endpoints keep short final intervals intact. A clock discontinuity can make the app report unavailable.

Foreground time follows Android event timestamps. For example, if two apps each run for 15 seconds during one 30-second measurement, each gets 15 seconds of foreground time. The charge stays unassigned because the reading spans both apps.

App percentages use all retained eligible screen-on drain, including unassigned charge. Report coverage compares matched time with eligible time. Each app's matched percentage compares its matched time with its foreground time. Average current in mA is matched mAh divided by matched hours. It needs a positive drop, at least one minute of matched time and at least 50% coverage. The rows reflect the whole phone while that app was in front. Foreground-service time can also include screen-on background activity.

### Trends and charging

- **Battery usage → Battery trends** charts average discharge rate and peak temperature. Choose **7 days** for daily readings or **4 weeks** for seven-day periods. Tap a bar to see both values for that date or week. A dot means zero and a dash means no readings. The cycles and overnight idle summary covers 28 local calendar days. Finished sessions belong to their start date. Rates exclude unknown time after the last level reading. Temperature includes all modes. Recorded equivalent cycles divide total recorded discharge percentage points by 100. This is a partial usage estimate, separate from the device cycle count.
- **Overnight idle** uses finished discharges entirely within 9 PM to 9 AM, at least 90% screen off, and at least three measured screen-off hours covering half or more of screen-off time. The rate uses measured screen-off charge and time only.
- **Sessions** supports pinning a finished session as A and selecting another to compare. Charging sessions show speed by level using observed crossings. Each ten-point band needs three consecutive steps or more. Skipped levels or gaps over 15 minutes break the estimate. Pre-upgrade sessions have no historical crossing times. A comparison shows bands available in both records.
- **Health** lists dated capacity estimates. A qualified charge spans at least 20 points and 10 minutes with plausible monotonic counter readings. Health uses the median of the newest 20 qualifying charges. Estimated wear appears after three estimates with a design capacity and retention at or below 100%. Confidence describes repeatability. The gauge can still be biased.

### History, backup and alerts

- JSON v1 keeps finished sessions, anonymous drain windows, optional crossing times and optional screen-off awake and sleep counters. The 10,000-session and 12 MiB limits apply. Restore streams and validates entries in a transaction. Repeated restore keeps existing identifiers. Android usage events, package names and preferences are excluded.
- **Settings → Include restored history in estimates** is off by default. Same-installation sessions count automatically. Enable the switch only when all restored sessions belong to this battery. It includes foreign and legacy backups in health, trends and discharge estimates. It never enables local app matching for those sessions. Pre-v6 databases cannot distinguish earlier imports.
- **Settings → Battery alerts** provides independent charge target, low battery and temperature alerts. The charge target uses a dedicated alarm channel for up to 60 seconds. Low battery requires confirmed discharge. Monitoring and notification access are required. Android can delay delivery. Add ION's Quick Settings tile to start with confirmation or stop monitoring.

### Quick device checks

1. Record an unplugged session. Use one app for a few minutes, switch apps, then lock the phone while playing music. Unlock, wait for updated Android events and compare the session totals with the app rows. Confirm the music service can appear under **Screen off** on supported devices.
2. Compare the phone's last 24 hours with the recorded 24-hour discharge summary. The former includes charging and time when ION was stopped. Revoke Usage Access and verify the regular monitor still works.
3. Check a long idle interval, a quick lock/unlock, split screen, missing counter support and process restart. Confirm unavailable estimates remain blank and the saved discharge survives. Verify both light and dark themes with large text.
4. Run `connectedDebugAndroidTest` on a test device to check the status pill, tab navigation, current unit controls and activity recreation. The test uses a separate pill for simulated service responses.
5. For power comparisons, match the battery range, brightness, radios, refresh rate and workload. Test each monitor separately, including a baseline without monitoring. Check long screen-off runs as well as interactive use.

## Optional Root battery insights

Choose **Settings → Access mode → Root** for optional driver readings in Health, Android estimates in Battery usage, and the System estimates tab in App usage. Full capacity and hardware health remain visible in Standard with unavailable values. Settings → Detailed diagnostics retains the full report and baseline comparisons. Entering Health in Root mode can request a read-only capacity and cycle check when the five-minute cache is stale. Selecting System estimates requests a full snapshot. Recording and selecting Root alone do not run a root command. Root denial, an unavailable superuser binary or an unsupported driver produces an unavailable report, not a monitoring failure. Return to Standard whenever desired.

The app uses a bounded, fixed read-only root command, verifies UID 0 and does not accept arbitrary shell commands. No Shizuku service, wireless pairing, network discovery or ADB transport is included. Usage Access remains the ordinary app activity source in both modes. If upgrading from an experimental Wireless ADB build, remove ION's old paired device in Android Wireless debugging and revoke its old Shizuku authorization manually; this APK does not use those credentials.

The app reads Android's current BatteryStats window with `dumpsys -t 8 batterystats -c --charged`. Estimated per-UID drain and component estimates overlap. Sampled ION energy and system estimates can have very different time windows. Shared UIDs stay grouped. Unknown UIDs retain their numeric labels. Output above 128 KiB is rejected. A failed BatteryStats command discards partial stats while independent hardware data can remain available. See [Android battery diagnostics](https://developer.android.com/tools/dumpsys#battery).

Tap **Use as baseline**, use the phone while unplugged and return to read again. Comparisons require the same statistics start time, more time on battery and a nondecreasing total. The ranking shows increases only for UIDs with matching labels in both reads. Matching device components and average estimated drain during additional on-battery time are also shown. Closing or recreating the screen, including rotation, clears the in-memory baseline.

Available battery, BMS and USB values use standard Linux power-supply units. Drivers can disagree or use other units. Full/design ratios are separate from Standard health estimates. USB limits do not measure wall power. Kernel wakeup counts may span the current boot. These tools issue no charging, kernel or BatteryStats reset commands.

### Root mode device checks

1. Verify Standard works on an unrooted phone, with optional Usage Access and without root prompts. Confirm session history survives the upgrade.
2. While recording, select Root. Confirm recording alone does not request root, then enter Health. Deny the request and verify recording continues; retry and grant on a rooted phone.
3. Compare the read-only battery report with Android battery usage, including baseline comparisons, missing fields and vendor-specific sensors. Verify timeouts and rotation/back navigation.
4. Switch back to Standard during monitoring; confirm Root entry points disappear and settings survive recreation. Root mode does not change monitoring cadence.
5. Benchmark matching screen-off and visible monitoring runs. Run connectedDebugAndroidTest for the mode-gating, database migration and existing UI tests.

## Build and test

Use Android SDK 37, Gradle 9.6.0, Android Gradle Plugin 9.5.1 and JDK 25. Set `sdk.dir` in your local `local.properties` if needed. This checkout includes the wrapper properties only. If the launcher is missing, use an installed Gradle 9.6.0 to run `gradle wrapper --gradle-version 9.6.0` once.

From the project root in PowerShell, run the local checks and builds:

```powershell
.\gradlew.bat clean testDebugUnitTest lintDebug lintRelease assembleDebug assembleRelease
```

Use an emulator or a spare device for instrumentation tests. Debug and release builds share the same app ID. Running these tests can replace or remove an existing installation and its data. Check the connected devices before starting.

```powershell
adb devices
.\gradlew.bat connectedDebugAndroidTest
```

Open `app/build/reports/androidTests/connected/debug/index.html` to review device test results.

ION 1.1.0 (version code 6) enables R8 optimization and resource shrinking for release builds. The assembleRelease task produces an unsigned release APK. Use Android Studio’s **Generate Signed Bundle / APK** with your release key before distribution. Keep the matching mapping file from `app/build/outputs/mapping/release/mapping.txt` for crash reports. Monitoring works offline. ION uses Internet permission to check public GitHub releases from About. Automatic checks are off by default. When enabled, opening About checks at most once every six hours after success, with a 15-minute retry delay after failure. Manual checks bypass the delay. Stable builds show newer stable releases with an APK attached. View release opens GitHub for manual installation. No battery data is sent. Use **Settings → Access mode** to change modes without reinstalling.

## Architecture

- `BatteryReader`: public BatteryManager properties and sticky battery broadcast, missing-value handling, firmware-scoped inferred unit/sign preferences.
- `CurrentCalibration` and `BatteryPowerUnitWindow` check both mA and µA interpretations against battery voltage. Keep Monitor visible for about 10 seconds while charging or discharging. At least six samples, 80% support and no opposing votes are required to save the power-based inference. Provisional values are excluded from sampled energy totals. ION reuses its normal sampling schedule and can still infer mA from two consistent charge-counter windows. Three consecutive readings beyond the mA range can correct a stale mA choice. An incorrect µA choice can recover from two matching counter windows. The sign is learned only on unplugged discharge.
- ION marks provisional power and current with **~**. For charging above 10 W and up to 60 W under the mA interpretation, ION waits for six consistent readings over at least ten seconds and a rise of at least one percentage point, or corroboration from the charge counter. At 95% or higher an ambiguous trickle can show a dash until the unit is known.
- `ChargeCounter` converts remaining charge to µAh independently of current calibration. A small counter at 10% or higher can be interpreted as mAh if its implied full capacity is 500–30,000 mAh. Below 10% or without a level, ambiguous small values need a previously recognized format. Firmware changes and calibration resets clear that choice. Existing session totals stay unchanged.
- The provisional default is µA except on Honor devices and OnePlus CPH2645 on Android 15, where ONYX uses mA for small readings. Manual units always take priority. To retry detection, choose **Settings → Reset calibration** and return to Monitor. Use the info button beside **Current unit** to see the last reading and calibration source.
- `BatterySnapshot`: immutable sample with elapsed time, raw current, counter, voltage, temperature, status, percentage and signed battery-side watts. Not wall charger power.
- `MainActivity`: five-tab native dashboard, one 60-second current graph, minimal controls, recording controls and latest 100 sessions ordered by start time, displayed in groups of 20.
- `MonitoringEngine`: one worker and reader. The Monitor tab refreshes every second. Sessions, Health and Settings do not subscribe to live samples. Health reads the cycle count on refresh. While recording with the screen on and no live subscriber, the worker finishes its pending interval, then samples every 5 s when charging or 30 s otherwise. Screen-off events can trigger a reading without a periodic timer.
- `BatteryMonitorService`: explicit user-started foreground service with notification and **Turn off** action. No automatic reboot or process-death restart. Notification permission required by ION on API 33+. The specialUse foreground-service type requires distribution policy review.
- `SessionStore`: SQLite summaries, 30-second periodic checkpoints and screen-off checkpoints; charging/discharging segmentation while recording is enabled; interrupted rows marked on reopening. Charging sessions save at most 101 observed state-of-charge points; discharge sessions do not save a per-sample history. Session boundaries use observed readings.
- `EnergyInterval`: gap and calibration-boundary rejection; sampled energy and coverage instead of extrapolated screen-off watts. Charge-counter endpoint difference is raw net change, not verified capacity.

The Signature surfaces and power-based unit detection are adapted from [ONYX](https://github.com/Klod9s/ONYX). ION uses public Android APIs for live battery readings. Historical transport experiments remain in the experimental/battery-insights branch. The repository includes the GPL-3.0 license. Stable APKs are available on the [GitHub releases page](https://github.com/Klod9s/ION/releases).

## Device checklist

1. Install and open; confirm battery percentage, voltage and temperature against another monitor. Inspect raw current and calibration label.
2. Unplug and verify negative current/watts; plug in and verify positive net battery current while charging. Full/limited charging may be near zero or negative.
3. Check the remaining charge against battery level and rated capacity. Start near full, unplug and check that live readings recover. Observe automatic inference while awake; an mA-reporting device can require at least two minutes with changing charge counter. Try manual µA/mA and reset; reopen and verify persistence.
4. Repeat on Redmi Turbo 4 Pro and Honor 400 Pro; record raw readings, normalized readings, status and confidence. On ambiguous sensors compare against a trusted reference before accepting results.
5. Check minimal dashboard, current graph, inputs, all confirmation dialogs and selection lists; rotate, background and resume. Confirm the graph starts fresh on return and after switching tabs. Turn monitoring on, confirm the notification, lock and unlock, switch charging state, then turn it off via the notification. Confirm the pill follows the notification and Quick Settings tile. Check that the live Monitor cards freeze on stop, survive rotation and reset on the next start. Verify the awake and deep sleep breakdown, then check both hourly estimates. Check Average charge before unplugging and Average usage afterward. Open Health → Battery usage. Refresh session history and inspect coverage and counter change. Force-stop during recording, reopen and verify an interrupted row; monitoring must not silently restart.
6. Test with a device missing current or counter support; verify missing reads are not treated as valid zero. Some vendor firmware reports false zero; this cannot always be distinguished from genuine zero.
