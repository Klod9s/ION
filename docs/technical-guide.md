# ION technical guide

[Back to ION](../README.md)

## Standard monitoring

Before upgrading a development build, stop recording and export your sessions. Use the same signing key for updates.

- **Monitor** leads with battery level, status and battery-side power. Positive readings appear without a leading plus. Negative values keep their minus sign on screen and in reports. The current graph shows up to 60 seconds from the current visit to Monitor. Switching tabs or leaving the app stops live graph updates. Returning starts a fresh trace without changing session recording. The live rows show average usage or charge per hour, voltage in volts to three decimal places (for example, 4.121 V), temperature and the charge counter. Tap the **Off** status pill to start recording. It shows **On** once the service starts. The notification shows **Monitoring : On** until you stop. Tap it to open ION or use **Turn off** to stop. Battery alerts remain separate. **Off** ends recording and keeps the live dashboard available. When a charging or discharging session spans at least 10 minutes and three percentage points in the expected direction, a rough time to full or empty appears under the level. Changes in load or charging speed affect this estimate.
- **Sessions** contains history, comparisons, export, restore and a discharge summary. Tap a session for the battery range, total, duration, hourly change and deep sleep share.
  - **Battery breakdown** shows screen time as a share of the entire session, then deep sleep and awake time as shares of screen-off time. Stripes mark unknown time. New sessions save Monitor’s screen-on and screen-off mAh, including time-based estimates when a single observed transition splits a reading. Tap ⓘ for missing time, direct counter coverage and average current from single-state readings.
  - **App usage** shows five apps at a time with optional Usage Access. Bars show each app's share of measured screen-on drain, including unassigned drain in the denominator. Tap a row for activity times and measurement details.
  - Expand **Battery readings** for sampled power, current, temperature, charge and energy. Charging sessions with at least three timed level crossings also show the observed levels over time. Tap ⓘ for net counter change and sample coverage. Scheduled power sampling pauses while the screen is off, but the charge counter can still measure screen-off changes.
- **Health** estimates current capacity from qualified charging sessions. The health percentage also needs the original design capacity. ION checks supported battery drivers and the Android power profile automatically. A manual entry takes priority. Tap the **Design capacity** tile to set or edit the value. It can take several sessions to build evidence.
- **About** contains app updates, support links, metric explanations and credits.
- **Settings** groups color mode, current unit, app activity and alerts in one card. Choose **ION**, **Light** or **Dark** in one row. The yellow ION theme is the default when there is no saved theme. An explicit legacy system setting keeps the current light or dark appearance. Current calibration stays automatic unless you override the unit. Screen transitions split elapsed time at an observed broadcast and are sampled immediately while that broadcast is pending, so the boundary is recorded before the device can suspend. Charge spanning multiple or unobserved transitions remains unassigned to screen states. There is no timer during screen-off, reboot autostart or wake lock. Android can still delay broadcasts and alerts.

ION uses database schema 11. The upgrade adds nullable timing, gain and capacity evidence columns. Earlier rows retain their original durations and estimates. Version 1 JSON archives accept the new optional fields. CSV includes the three charging clocks in milliseconds (status, full and sampled active intervals) plus gain and gain above 80%. JSON backups preserve the optional `monitor_*` charge and coverage fields separately from single-state measurements. Older sessions and backups use the original measurements because the split cannot be recovered. CSV still exports the direct measurements. Charging sessions retain bounded observations of power and temperature by battery percentage, not a per-second timeline. Device testing is still required for notification delivery, sensor accuracy, session continuity and overhead.

## Battery usage

Open any charging or discharging session in **Sessions**. **Total gained** or **Total used** shows the level change and charge in mAh. New charging sessions sum gains from active intervals and exclude idle drift. ION prefers the difference between the first and last valid counter readings. When that is unavailable, Monitor’s whole-phone charge can be used if counter readings cover the entire observed interval. **Est.** identifies a conversion from level change and available capacity when a matching counter change is missing. If neither is available, only the known value is shown. A partial total ends at the last observed reading.

Open **Health → Battery usage** or **Sessions → More → Discharge summary**. Tap refresh for a new snapshot.

On **Monitor**, live cards reset to zero as soon as a session starts. Reaching full or pausing while connected keeps the same cards. Earlier sessions remain in **Sessions**. Stopping monitoring freezes the last session until the next start or process exit.

The top rows show **Total**, the screen-off breakdown, **Screen on** and **Screen off (combined)** for the current session. The three totals show mAh on the left and duration on the right. The values stack when space is tight. **Awake (screen off)** and **Deep sleep** are included in the combined total. Unknown sleep state can leave some combined usage unassigned. A dash means unavailable. Tap **Total** for charge gained, charge used, awake and deep sleep durations, unknown time and capacity.

**Estimates** shows **Screen on** and **Screen off (combined)** in %/h. Rates restart at the next session. While plugged in, pauses and time at full are excluded.

After one minute and the first percentage point of discharge, ION splits the reported drop in proportion to each screen state's recorded mAh. This requires complete level coverage and a plausible charge-to-level ratio. Measured states must cover at least 99% of the time and account for at least 99.5% of the recorded discharge. Monitor and new Session analysis records tolerate up to 30 seconds of missing counter readings only with at least 99.5% overall and 99% per-state counter coverage. Tap **Total ⓘ** to see partial coverage.

For example, 110 mAh on and 25 mAh off across a two-point drop give 1.6% on and 0.4% off. State rates use the same split before rounding; the overall rate uses the full drop and duration. Early rates can fluctuate as the reported level changes in whole steps. This display calculation never fills missing mAh or changes capacity or health estimates.

Short, incomplete or mixed recordings and multi-session reports use the capacity sources below. Battery usage reports, app attribution and sleep learning exclude mixed screen intervals. These can have lower coverage than the Monitor and Session analysis display. Each live hourly estimate needs at least one minute of valid readings covering half the state's time. **Average charge** in Live readings shows the speed for the current charging period and can fall back to the overall battery level change.

**Missed screen transitions:** ION counts suspend time (elapsed time minus uptime) as screen-off sleep and leaves the awake remainder unknown. Session analysis and discharge reports can also recover this time from older records with complete clocks and an explicit screen-off split. No charge is assigned to either screen state for these intervals. For gaps over 15 minutes and up to 12 hours, Monitor can include a valid counter drop in the phone total if both samples show discharge, the level did not rise and the device spent at least half the gap suspended. Average usage uses the whole-session level drop when available, even with partial counter coverage.

**Awake and deep sleep:** ION measures time using elapsed time and uptime. The counter only gives the combined change between readings. For discharging intervals with at least a minute each of awake and suspended screen-off time, a consistent local sleep rate can lower the time-based sleep estimate. The remainder goes to awake use. The combined mAh and recorded times stay the same. Tap **Total** to check whether sleep history helped.

ION considers up to 15 recent measurements from completed or stopped local discharges in the past 28 days and earlier fully screen-off intervals in the current discharge. Each needs at least 30 minutes off, 97% of it asleep, at least 95% counter coverage and positive measured drain. At least three readings and a majority must be within 25% of the median. Otherwise the split uses time. Short, consecutive single-state readings can form one non-overlapping measurement. A transition, invalid reading or counter rebound breaks the window. A long reading counts only once.

**Wake checks** in Monitor → Total ⓘ use existing discharge samples only. ION pairs a screen-off interval of at least one minute ending within 500 ms of the wake broadcast with the first observed counter drop after wake, or an unchanged reading at 30–35 seconds. Interrupted checks are discarded. The dialog counts completed checks and unchanged counters at wake, and shows the largest first drop alongside its preceding interval. The elapsed time is the sampling interval, not a measured sensor delay. This in-memory summary resets with the session and does not change charge allocation.

- **Current / Latest** shows the ongoing discharge or the last saved discharge when charging or stopped. **24 hours** and **7 days** combine completed, stopped and live discharges that started within the selected period. A session crossing the start of a period is excluded because older records store totals, not a minute-by-minute history. Unrecorded time is excluded.
- **Time on battery** compares screen-on and screen-off duration, estimated battery used and drain per hour in one card. A dash means data is unavailable. Tap the info icon for average drain, measured time, coverage, charge in mAh, average current and the capacity source. Unassigned time stays separate. Deep sleep includes only recorded screen-off sleep. Its percentage is total screen-off sleep divided by total screen-off time. If the split is incomplete, only the known duration is shown. Stable screen-off discharges can use counter endpoints up to 12 hours apart. The stricter protections for sampled energy and health are unchanged.
- **Estimated runtime** uses seven days of recorded discharges. Read each row as a separate scenario. The first column starts at the current level and the second assumes a full battery. Mixed use needs 30 minutes of usable level data and at least three percentage points lost. Screen-specific estimates need 15 minutes on or an hour off with at least half of the corresponding time covered, plus at least 0.5% of capacity observed. Rows appear when at least one forecast is available. A dash marks a missing value.
- Screen estimates use the median qualified charging capacity when available, then the detected or manually entered design capacity. Next, ION checks gauge endpoints from discharges lasting at least 30 minutes with 10 or more percentage points lost per session and at least 20 in total.
- If those sources are unavailable, ION estimates full capacity from remaining mAh divided by the battery level as a fraction. It keeps the first plausible result (500–30,000 mAh at 20–100% charge) in memory. If that reading arrives later, Monitor rechecks the battery cell scale before displaying the next usage figures. Tap **Total** to see when this **Gauge estimate** is in use. Neither this estimate nor discharge history supplies the factory rating or counts toward battery health.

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

### Plugged-in sessions

While recording, the first observation of external power opens a charging session. Android’s plug flag takes precedence over status, including during wireless charging, charge limits and temporary reverse current. If the flag is unavailable, Charging or Full starts the session and Discharging ends it. Unplugging, stopping monitoring or an interruption ends the record. Older status-based sessions remain separate.

Each interval up to the next observed boundary belongs to its starting status. **Total plugged-in time** includes **Charging time**, **Time at full charge** and, when present, **Paused or unknown**. Full follows Android’s Full status. A displayed 100% alone does not change the timer. The final gap to unplug counts toward the timers only.

Speed and measured gain use intervals with charging readings at both ends. The charge graph uses a clock that advances only during those intervals. The existing sampling, calibration and counter checks still apply. Screen and sleep durations cover the entire connection. Health evaluates each uninterrupted charging run separately and keeps at most one estimate per connection, choosing the largest qualifying percentage gain. A pause or top-up cannot turn two short runs into a qualifying charge.

### Capacity confidence and charging wear

**Health** divides the range of qualified estimates by their median. One or two charges show Learning. Three or four with a spread up to 10% show Moderate. Five or more within the same spread show High. Larger spreads show Low once three charges qualify. The label describes repeatability. Incorrect design capacity or a biased gauge can still affect health. When ten charges qualify, the capacity trend compares the median of the newest five with the preceding five. The change is relative to that earlier median and can be positive or negative.

**Charging wear** shows recorded charge equivalents, the fraction of the gain above 80%, elapsed time from 80% and peak battery temperature. A charge from 40% to 90% adds 0.50 full charge equivalents. Ten of the 50 points were above 80%, giving a 20% share. Time starts at the recorded 80% crossing or the first observation if already at or above 80%. It ends at the last charging observation. The elapsed time excludes pauses and time at full for new sessions. Missing crossings stay unavailable. This does not measure time plugged in after charging ends.

The **28-day** summary weights the share by recorded gain. It excludes missing, stationary and reversed levels. It follows the same finished-session and restored-history settings as Battery trends. Charge equivalents are separate from system cycle counts and discharge totals. 80% is a comparison point. These observations cannot establish how much permanent wear a particular charge caused.

### Home screen widget

The picker offers 2×1 ION, Light and Dark cards. The ION card uses Monitor’s ring. A bolt indicates charging. The clock shows the reading time in local 24-hour format. Missing readings and unverified power display a dash. Tap the card to open ION.

- While the phone is interactive, the widget shares existing Monitor and recording samples. Routine redraws are at least 15 seconds apart. Changes to the displayed level, charging status or power connection can update sooner. An observed screen-on transition during recording also refreshes the card.
- Outside recording, one receiver serves all installed styles. When Monitor is closed, it requests a snapshot on screen wake, unlock, battery level or status changes, and Android’s minute tick. It ignores screen-off events and combines nearby wake, unlock and tick requests. Recording or removing the last widget unregisters this receiver.
- Adding or resizing a widget requests a snapshot. Each installed style also requests Android’s 30-minute update schedule. Android can defer updates and suspend or stop the app process. Widget providers have no reliable live signal for whether a specific home-screen page is visible.

Widget snapshots use the existing worker and stay outside session accounting. They add no recording service, custom timer, wake lock or permission.

### History, backup and alerts

- JSON v1 keeps finished sessions, anonymous drain windows, optional crossing times and optional screen-off awake and sleep counters. The 10,000-session and 12 MiB limits apply. Restore streams and validates entries in a transaction. Repeated restore keeps existing identifiers. Android usage events, package names and preferences are excluded.
- **Settings → Include restored history in estimates** is off by default. Same-installation sessions count automatically. Enable the switch only when all restored sessions belong to this battery. It includes foreign and legacy backups in health, trends and discharge estimates. It never enables local app matching for those sessions. Pre-v6 databases cannot distinguish earlier imports.
- **Settings → Battery alerts** provides independent charge target, low battery and temperature alerts. The charge target uses a dedicated alarm channel for up to 60 seconds. Low battery requires confirmed discharge. Monitoring and notification access are required. Android can delay delivery. Add ION's Quick Settings tile to start with confirmation or stop monitoring.

### Unusual drain

Enable **Settings → Battery alerts → Unusual battery drain** to compare directly measured current with the phone’s own history. ION examines up to 20 recent local, completed or stopped discharges over 28 days. Each screen state needs at least three sessions with 15 minutes in that state, positive drain and at least 90% counter coverage. The alert settings show the number of usable sessions for each state. Foreign history stays excluded even when enabled for other estimates.

ION checks non-overlapping windows at the first available sample after 30 minutes. It weights the median current for each screen state by its measured time. A warning requires at least 90% coverage, a drop of at least two percentage points and average current at least double the baseline and at least 50 mA higher. Windows over 12 hours are ignored. Monitoring never wakes the device for this check. A delivered alert suppresses repeats until a new discharge. Turning the feature or monitoring off dismisses it. This comparison cannot tell whether a demanding game or unexpected background activity caused the change.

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

Use Android SDK 37, Gradle 9.6.0, Android Gradle Plugin 9.5.1 and JDK 25. Set `sdk.dir` in your local `local.properties` if needed. Use the included Gradle wrapper.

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

ION 1.2.0 (version code 7) enables R8 optimization and resource shrinking for release builds. The assembleRelease task produces an unsigned release APK. Use Android Studio’s **Generate Signed Bundle / APK** with your release key before distribution. Keep the matching mapping file from `app/build/outputs/mapping/release/mapping.txt` for crash reports. Monitoring works offline. ION uses Internet permission to check public GitHub releases from About. Automatic checks are off by default. When enabled, opening About checks at most once every six hours after success, with a 15-minute retry delay after failure. Manual checks bypass the delay. Stable builds show newer stable releases with an APK attached. View release opens GitHub for manual installation. No battery data is sent. Use **Settings → Access mode** to change modes without reinstalling.

## Architecture

- `BatteryReader`: public BatteryManager properties and sticky battery broadcast, missing-value handling, firmware-scoped inferred unit/sign preferences.
- `CurrentCalibration` and `BatteryPowerUnitWindow` check both mA and µA interpretations against battery voltage. Keep Monitor visible for about 10 seconds while charging or discharging. At least six samples, 80% support and no opposing votes are required to save the power-based inference. Provisional values are excluded from sampled energy totals. ION reuses its normal sampling schedule and can still infer mA from two consistent charge-counter windows. Three consecutive readings beyond the mA range can correct a stale mA choice. An incorrect µA choice can recover from two matching counter windows. The sign is learned only on unplugged discharge.
- Current and power are provisional during automatic unit detection. For charging above 10 W and up to 60 W under the mA interpretation, ION waits for six consistent readings over at least ten seconds and a rise of at least one percentage point, or corroboration from the charge counter. At 95% or higher an ambiguous trickle can show a dash until the unit is known.
- `ChargeCounter` converts remaining charge to µAh independently of current calibration. A small counter at 10% or higher can be interpreted as mAh if its implied full capacity is 500–30,000 mAh. Below 10% or without a level, ambiguous small values need a previously recognized format. Firmware changes and calibration resets clear that choice. Existing session totals stay unchanged.
- The provisional default is µA except on Honor devices and OnePlus CPH2645 on Android 15, where ONYX uses mA for small readings. Manual units always take priority. To retry detection, choose **Settings → Reset calibration** and return to Monitor. Use the info button beside **Current unit** to see the last reading and calibration source.
- `BatterySnapshot`: immutable sample with elapsed time, raw current, counter, voltage, temperature, status, percentage and signed battery-side watts. Not wall charger power.
- `MainActivity`: five-tab native dashboard, one 60-second current graph, minimal controls, recording controls and latest 100 sessions ordered by start time, displayed in groups of 20.
- `MonitoringEngine`: one worker and reader. The Monitor tab refreshes every second. Sessions, Health and Settings do not subscribe to live samples. Health reads the cycle count on refresh. While recording with the screen on and no live subscriber, the worker finishes its pending interval, then samples every 5 s when charging or 30 s otherwise. Screen-off events can trigger a reading without a periodic timer.
- `BatteryMonitorService`: explicit user-started foreground service with notification and **Turn off** action. No automatic reboot or process-death restart. Notification permission required by ION on API 33+. The specialUse foreground-service type requires distribution policy review.
- `SessionStore`: SQLite summaries, 30-second periodic checkpoints and screen-off checkpoints; connection-based charging sessions while recording is enabled; interrupted rows marked on reopening. Charging sessions save at most 101 observed state-of-charge points; discharge sessions do not save a per-sample history. Session boundaries use observed readings.
- `EnergyInterval`: gap and calibration-boundary rejection; sampled energy and coverage instead of extrapolated screen-off watts. Charge-counter endpoint difference is raw net change, not verified capacity.

The ION theme and power-based unit detection are adapted from [ONYX](https://github.com/Klod9s/ONYX). ION uses public Android APIs for live battery readings. Historical transport experiments remain in the experimental/battery-insights branch. The repository includes the GPL-3.0 license. Stable APKs are available on the [GitHub releases page](https://github.com/Klod9s/ION/releases).

## Device checklist

1. Install and open; confirm battery percentage, voltage and temperature against another monitor. Inspect raw current and calibration label.
2. Unplug and verify negative current/watts; plug in and verify positive net battery current while charging. Full/limited charging may be near zero or negative.
3. Check the remaining charge against battery level and rated capacity. Start near full, unplug and check that live readings recover. Observe automatic inference while awake; an mA-reporting device can require at least two minutes with changing charge counter. Try manual µA/mA and reset; reopen and verify persistence.
4. Repeat on Redmi Turbo 4 Pro and Honor 400 Pro; record raw readings, normalized readings, status and confidence. On ambiguous sensors compare against a trusted reference before accepting results.
5. Check minimal dashboard, current graph, inputs, all confirmation dialogs and selection lists; rotate, background and resume. Confirm the graph starts fresh on return and after switching tabs. Turn monitoring on, confirm the notification, lock and unlock, switch charging state, then turn it off via the notification. Confirm the pill follows the notification and Quick Settings tile. Check that the live Monitor cards freeze on stop, survive rotation and reset on the next start. Verify the awake and deep sleep breakdown, then check both hourly estimates. Check Average charge before unplugging and Average usage afterward. Open Health → Battery usage. Refresh session history and inspect coverage and counter change. Force-stop during recording, reopen and verify an interrupted row; monitoring must not silently restart.
6. Test with a device missing current or counter support; verify missing reads are not treated as valid zero. Some vendor firmware reports false zero; this cannot always be distinguished from genuine zero.
