# ION · Battery monitor

ION helps you measure charging speed, compare battery drain across sessions and find out how much time your phone spends awake with the screen off. Monitoring works offline. The same APK supports **Standard** mode and optional read-only **Root** diagnostics.

**Android 8.0+** · **GNU GPLv3** · [Release notes](RELEASE_NOTES.md) · [Releases](https://github.com/Klod9s/ION/releases) · [Report an issue](https://github.com/Klod9s/ION/issues/new)

## Get started

1. Install the signed APK from [GitHub Releases](https://github.com/Klod9s/ION/releases) when available. Leave **Settings → Access mode** on **Standard** unless you want additional diagnostics on a rooted device.
2. Open **Monitor** and switch monitoring on. Use your phone normally, then switch monitoring off to finish the session.
3. Open **Sessions** and tap a card. To compare two finished sessions, swipe left on the first and tap the second.
4. Visit **Health** after a few charges. A qualifying charge gains at least 20 percentage points over at least 10 minutes with consistent readings.

**Upgrading from a development build?** Stop recording and export your sessions first. Use the same signing key for updates. Older versions may be unable to read the upgraded database.

## Session controls

| Action | Where to find it |
| --- | --- |
| Restore a JSON archive | Stop monitoring, then tap **Sessions → Import** |
| Back up finished sessions | **More → Export sessions** |
| Save a spreadsheet summary | **More → Export CSV** |
| Compare two sessions | **More → Compare sessions**, or swipe left to pin |
| Review discharge totals | **More → Discharge summary** |
| Delete one session | Swipe right or use the card’s **More → Delete** |
| Clear saved history | **More → Delete all**, then confirm. Active recordings continue. |

Tap **Undo** within 5.5 seconds to recover pending deletions. If you delete several sessions in a row, Undo restores the group.

## Standard monitoring

- **Monitor** leads with battery level, status and battery-side power. Positive readings appear without a leading plus. Negative values keep their minus sign on screen and in reports. The graph shows the last minute of current. The live rows show average usage or charge per hour, voltage in volts to three decimal places (for example, 4.121 V), temperature and the charge counter. Turn the switch **On** to record. The notification shows **Monitoring : On** until you stop. Tap it to open ION or use **Turn off** to stop. Battery alerts remain separate. **Off** ends recording and keeps the live dashboard available. When a charging or discharging session spans at least 10 minutes and three percentage points in the expected direction, a rough time to full or empty appears under the level. Changes in load or charging speed affect this estimate.
- **Sessions** contains history, comparisons, export, restore and a discharge summary. Tap a session to see battery level, duration and activity. Activity, App usage and Battery readings appear directly in session analysis, expanded by default and individually collapsible. Optional Usage Access enables the inline app report. The Battery readings section shows net charge-counter change when available. If only current samples are available, it shows **Sampled charge**. Tap its info icon for coverage times, sampled charge and screen-specific current averages.
- **Health** estimates current capacity from qualified charging sessions. The health percentage also needs the original design capacity. ION checks supported battery drivers and the Android power profile automatically. A manual entry takes priority. Tap the **Design capacity** tile to set or edit the value. It can take several sessions to build evidence.
- **About** contains app updates, support links, metric explanations and credits.
- **Settings** groups color mode, current unit, app activity and alerts in one card. Choose System default, Light or Dark. Current calibration stays automatic unless you override the unit. Screen transitions now split elapsed time at an observed broadcast. Multiple or unobserved transitions remain unassigned. Mixed counter deltas are excluded. There is no timer during screen-off, reboot autostart or wake lock. Android can delay broadcasts and alerts.

ION uses database schema 8. Charging sessions retain bounded observations of power and temperature by battery percentage, not a per-second timeline. Device testing is still required for notification delivery, sensor accuracy, session continuity and overhead.

## Battery usage

Open **Health → Battery usage** or **Sessions → More → Discharge summary**. Tap refresh for a new snapshot.

On **Monitor**, live cards below **Charge counter** start at zero, reset when monitoring starts and freeze on stop until the next start or process exit. The top rows show **Total**, **In deep sleep**, **Screen on** and **Screen off** across the recording. A dash means unavailable. Unknown time stays separate. Tap **Total** or the info icon for charge gained, charge used, unknown time and capacity. When both charging and discharging occur, the cards retain durations and the dialog keeps the two charge totals separate.

**Estimates** shows **Screen on**, **Screen off (awake)** and **Deep sleep** in one row. Hourly rates restart when the charging status changes. Each rate uses charge-counter change in mAh, divided by measured hours in that state and converted to %/h using the same capacity sources as Battery usage. At least one minute of valid readings covering half the state time is required. Screen estimates stay unavailable without capacity or charge readings. Only the overall average can fall back to the whole session's battery level change.

While the screen is off, the phone may stay awake for background work or enter deep sleep. ION estimates this split using elapsed time and uptime. A tilde marks estimates based on time in each state. Awake and deep sleep can show the same rate when they share a reading. Missing intervals are excluded. Session analysis shows awake and deep sleep across the whole session.

- **Current / Latest** shows the ongoing discharge or the last saved discharge when charging or stopped. **24 hours** and **7 days** combine completed, stopped and live discharges that started within the selected period. A session crossing the start of a period is excluded because older records store totals, not a minute-by-minute history. Unrecorded time is excluded.
- **Time on battery** compares screen-on and screen-off duration, estimated battery used and drain per hour in one card. A tilde marks estimates. A dash means data is unavailable. Tap the info icon for average drain, measured time, coverage, charge in mAh, average current and the capacity source. Unassigned time stays separate. Deep sleep overlaps screen-off time. Stable screen-off discharges can use counter endpoints up to 12 hours apart. The stricter protections for sampled energy and health are unchanged.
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

- **Battery usage → Battery trends** shows daily and seven-day average discharge rates and peak temperatures over 28 local calendar days. Finished sessions belong to their start date. Rates exclude unknown time after the last level reading. Temperature includes all modes. Recorded equivalent cycles divide total recorded discharge percentage points by 100. This is a partial usage estimate, separate from the device cycle count.
- **Overnight idle** uses finished discharges entirely within 9 PM to 9 AM, at least 90% screen off, and at least three measured screen-off hours covering half or more of screen-off time. The rate uses measured screen-off charge and time only.
- **Sessions** supports pinning a finished session as A and selecting another to compare. Charging sessions show speed by level using observed crossings. Each ten-point band needs three consecutive steps or more. Skipped levels or gaps over 15 minutes break the estimate. Pre-upgrade sessions have no historical crossing times. A comparison shows bands available in both records.
- **Health** lists dated capacity estimates. A qualified charge spans at least 20 points and 10 minutes with plausible monotonic counter readings. Health uses the median of the newest 20 qualifying charges. Estimated wear appears after three estimates with a design capacity and retention at or below 100%. Confidence describes repeatability. The gauge can still be biased.

### History, backup and alerts

- JSON v1 keeps finished sessions, anonymous drain windows and optional crossing times. The 10,000-session and 12 MiB limits apply. Restore streams and validates entries in a transaction. Repeated restore keeps existing identifiers. Android usage events, package names and preferences are excluded.
- **Settings → Include restored history in estimates** is off by default. Same-installation sessions count automatically. Enable the switch only when all restored sessions belong to this battery. It includes foreign and legacy backups in health, trends and discharge estimates. It never enables local app matching for those sessions. Pre-v6 databases cannot distinguish earlier imports.
- **Settings → Battery alerts** provides independent charge target, low battery and temperature alerts. Low battery requires confirmed discharge. Monitoring and notification access are required. Android can delay delivery. Add ION's Quick Settings tile to start with confirmation or stop monitoring.

### Quick device checks

1. Record an unplugged session. Use one app for a few minutes, switch apps, then lock the phone while playing music. Unlock, wait for updated Android events and compare the session totals with the app rows. Confirm the music service can appear under **Screen off** on supported devices.
2. Compare the phone's last 24 hours with the recorded 24-hour discharge summary. The former includes charging and time when ION was stopped. Revoke Usage Access and verify the regular monitor still works.
3. Check a long idle interval, a quick lock/unlock, split screen, missing counter support and process restart. Confirm unavailable estimates remain blank and the saved discharge survives. Verify both light and dark themes with large text.
4. Run `connectedDebugAndroidTest` on a test device to check the switch, tab navigation, current unit controls and activity recreation. The test uses a separate switch for simulated service responses.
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

With an authorized Android device or emulator connected, run the instrumentation tests:

```powershell
.\gradlew.bat connectedDebugAndroidTest
```

Open `app/build/reports/androidTests/connected/debug/index.html` to review device test results.

ION 1.0.0 (version code 5) enables R8 optimization and resource shrinking for release builds. The assembleRelease task produces an unsigned release APK. Use Android Studio’s **Generate Signed Bundle / APK** with your release key before distribution. Keep the matching mapping file from `app/build/outputs/mapping/release/mapping.txt` for crash reports. Monitoring works offline. ION uses Internet permission to check public GitHub releases from About. Automatic checks are off by default. When enabled, opening About checks at most once every six hours after success, with a 15-minute retry delay after failure. Manual checks bypass the delay. Stable builds show newer stable releases with an APK attached. View release opens GitHub for manual installation. No battery data is sent. Use **Settings → Access mode** to change modes without reinstalling.

## Architecture

- `BatteryReader`: public BatteryManager properties and sticky battery broadcast, missing-value handling, firmware-scoped inferred unit/sign preferences.
- `CurrentCalibration`: Android µA default (unverified); repeat high-value evidence for inferred µA; two independent charge-counter windows for inferred mA; manual override and reset; conservative sign learning while unplugged and discharging. No vendor-specific shortcut. Charge counter is assumed to be µAh; nonconforming counters can still bias inference. Manual override remains available. Inference is not hardware verification.
- `BatterySnapshot`: immutable sample with elapsed time, raw current, counter, voltage, temperature, status, percentage and signed battery-side watts. Not wall charger power.
- `MainActivity`: five-tab native dashboard, one 60-second current graph, minimal controls, recording controls and latest 100 sessions ordered by start time, displayed in groups of 20.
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
5. Check minimal dashboard, current graph, inputs, all confirmation dialogs and selection lists; rotate, background and resume. Turn monitoring on, confirm the notification, lock and unlock, switch charging state, then turn it off via the notification. Confirm the switch follows the notification and Quick Settings tile. Check that the live Monitor cards freeze on stop, survive rotation and reset on the next start. Verify that both rows of totals appear above three hourly estimates in one row. Open Health → Battery usage. Refresh session history and inspect coverage and counter change. Force-stop during recording, reopen and verify an interrupted row; monitoring must not silently restart.
6. Test with a device missing current or counter support; verify missing reads are not treated as valid zero. Some vendor firmware reports false zero; this cannot always be distinguished from genuine zero.
