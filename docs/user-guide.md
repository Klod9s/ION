# ION user guide

[Back to ION](../README.md) · [Release notes](../RELEASE_NOTES.md) · [Technical guide](technical-guide.md)

This guide covers v1.2.1. Check the [latest published APK](https://github.com/Klod9s/ION/releases/latest) for the version available to install.

| I want to… | Open |
| :-- | :-- |
| Start recording | [First session](#record-your-first-session) · [Alerts](#battery-alerts) |
| Understand my readings | [Overnight idle](#automatic-overnight-idle) · [Charging speed](#charging-sessions) · [Health and capacity](#what-can-i-check) |
| Manage recordings | [Groups and comparisons](#organize-and-compare-sessions) · [Backup and restore](#save-or-restore-your-history) |
| Install an update | [Upgrading to v1.2.1](#upgrading-to-v121) |

## Upgrading to v1.2.1

Stop monitoring and save a JSON backup with **Sessions → More → Export sessions**. Install the update over the existing app using the same signing key. Version 1.2.1 upgrades the local database to retain idle periods and accepts older JSON backups. Back up first because older builds cannot open the upgraded database. Sessions from before v1.2.0 stay separate because ION didn’t record their charger state.

If you’re coming from v1.0.0, automatic calibration restarts once. Older builds may be unable to open it afterward.

## Automatic overnight idle

Leave monitoring on and unplug your phone. **Health → Battery usage → Battery trends → Overnight idle** estimates average screen-off current in mA over the last 28 days. It works at any hour, including daytime rest and changing shifts. It measures phone inactivity and cannot tell whether you were asleep.

ION looks for at least three measured screen-off hours in one rest period. Brief wakes up to two minutes can join stretches if the screen stayed off for at least 90% of the period. Screen-on time is excluded. A dash means there is no qualifying measurement yet. The phone must report usable charge-counter readings.

You can check after waking without stopping a recording. ION uses existing battery and screen events with no additional timers or wake-ups. Older records can contribute whole-session estimates, but ION cannot reconstruct individual breaks from their totals.

## Organize and compare sessions

In **Sessions**, tap **All** to filter by **Charging**, **Discharging** or a custom group. Choose **New group** to name a collection and select finished sessions. In **All**, tap a group heading to expand or collapse it.

- Swipe left or long-press a finished session to pin it. Tap more sessions to add or remove pins, even across filters.
- Pin exactly two sessions and tap **Compare**. The first pin is A and the second is B.
- Tap **Group** to move pinned sessions together. Choose **Ungrouped** to remove their custom group. To rename a group or remove it without deleting sessions, select it and open the picker again. Choose **Edit group**.

The list shows the latest 100 sessions. A group export includes all matching finished sessions, including older ones.

## Record your first session

1. Install the APK from the [Releases page](https://github.com/Klod9s/ION/releases) and allow notifications.
2. Open **Monitor** and tap the **Off** pill to start recording. You can close the app or lock your screen.
3. When you’re done, turn monitoring off and open **Sessions**. Tap a recording to see how your battery level changed.

If a setup reminder appears, tap **Unrestricted** to help ION keep recording with the screen off. **Usage Access** is optional. It lets ION show which apps were active during a session.

Tap **×** to hide either reminder, even if your phone keeps reporting a restriction. This leaves Android settings unchanged. To bring back dismissed reminders, open **Settings → Restore setup reminders**.

In **Settings**, choose **ION**, **Light** or **Dark**. New installs start in **Light**. Updates keep your current theme. Turn off **Animate logo** if you prefer a still logo. Current and power are provisional while ION checks the unit. Keep Monitor open while charging or discharging. Fast charging may need a rise in battery level before ION confirms the reading.

## Charging sessions

ION starts a separate **Full** session when it first sees 100% while plugged in, even if the phone still reports charging. A dip to 99% stays in Full. Below 99%, ION starts another plugged-in session. Unplugging ends the session. Older recordings keep their original timers.

For example, charging from 10% to 100% in 45 minutes gives a speed of 120%/h. Leaving the phone connected for another two hours adds a two-hour Full session. Full describes the displayed level. The phone may still top up the battery.

In **Battery readings**, the battery level chart shows elapsed charging time. The power and temperature charts show battery percentage along the bottom. Tap ⓘ beside **Charging wear** to see how many percentage points you added above 80%.

**Average current** uses the charge counter when reliable. A partial counter average needs at least 95% coverage and no more than 30 seconds missing. Otherwise ION falls back to sampled readings. **Average power** uses only sampled intervals. Scheduled power sampling pauses while the screen is off, so these averages can cover different parts of the session. Tap ⓘ beside **Battery readings** to check the current source, power sample coverage, sampled charge and measured energy.

## What can I check?

| Question | Where to look |
| --- | --- |
| How much battery did I lose overnight? | Record overnight, then open **Health → Battery usage** to see screen-off drain and deep sleep. |
| How has drain changed? | Open **Health → Battery usage → Battery trends · 28 days** and tap a day or week to compare average drain and peak temperature. |
| How do I read the two bars in **Battery breakdown**? | The first bar splits the session into screen-on and screen-off time. The second splits screen-off time into deep sleep and awake time. Tap ⓘ beside **Battery readings** to see sample coverage. |
| Is my battery wearing out? | Open **Health** after a few charges. ION needs at least 10 minutes and a gain of 20 percentage points, such as 30% to 50%, for a charge to count. |
| How reliable is my estimate? | **Health** shows the lowest and highest capacity estimates. Tap ⓘ to see how far apart they are. **Estimated capacity** is the median. After ten charges, it also compares the latest five capacity estimates with the previous five. |
| How often do I top up above 80%? | Open a charging session and look under **Charging wear**. **Battery trends** summarizes your recorded charging habits over 28 days. |
| Did changing a setting help? | In **Sessions**, pin two recordings and tap **Compare**. |

If your phone has two batteries in series, leave **Settings → Battery cells** on **Auto** first. If the capacity looks halved, choose **Dual-cell (series)** and enter the advertised total under **Health → Design capacity**. **Single-cell** keeps the original readings.

## Battery alerts

Open **Settings → Battery alerts** and choose the alerts you want. **Keep monitoring on** for alerts to work.

- **Charge target** plays an alarm for up to a minute. Tap **Stop alarm** or unplug your charger to silence it. ION can’t stop charging for you.
- **Low battery** and **high temperature** each send a notification when you reach your chosen limit.
- **Unusual battery drain** is off by default. It learns your typical screen-on and screen-off drain separately from recent sessions. With enough data, ION can alert you once per discharge when the average drain over at least 30 minutes reaches twice your usual rate.

## Save or restore your history

In **Sessions**, tap the three dots (**More** in Light and Dark) and choose **Export sessions** to make a backup or **Export CSV** for a spreadsheet. To restore a backup, turn monitoring off and tap the download arrow (**Import** in Light and Dark) in Sessions.

When a group is selected, choose between that group and **All sessions** for either export format. JSON backups retain custom groups. CSV contains measurements for spreadsheets. Neither format includes an active recording. Importing a duplicate leaves its existing group unchanged.

Swipe right to delete a session. Tap **Undo** if you change your mind.

[Back to ION](../README.md) · [Build and test](technical-guide.md#build-and-test) · [Third-party notices](../THIRD_PARTY_NOTICES.md)
