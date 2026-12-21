# ION v1.1.0

Wondering why your battery dropped overnight? ION now estimates how much charge your phone used in deep sleep and how much it used while awake with the screen off.

## Monitor and appearance

- Try the new yellow **ION** theme in **Settings → Theme**. It’s the default for new installs. **Light** and **Dark** are still available, and you can turn off **Animate logo**.
- Start or stop recording with the **On/Off** switch on Monitor. Dismiss the battery and Usage Access reminders separately, then bring them back with **Restore setup reminders** in Settings.
- Live totals reset when a new charging or discharging session begins. Previous recordings stay in **Sessions**.
- Tap **Total** to check for gaps in charge readings and see how the battery counter changed after wake-up when data is available.
- The current graph starts fresh when you return to Monitor. Recording continues while you’re away.

## Sessions and battery trends

- See **Total used** or **Total gained** in percent and mAh when available. ION marks estimated mAh and flags partial data.
- Compare screen-on and screen-off time and charge in **Battery breakdown**. Monitor, Sessions and Health now show deep sleep as a percentage of screen-off time.
- With Usage Access, see each app’s share of measured screen-on drain. Tap an app for activity times and measurement details.
- Expand **Battery readings** to see a graph of battery level over time for charges with enough readings. Tap the info icon to check sample coverage.
- Tap a day or week in **Health → Battery usage → Battery trends** to see average drain and peak temperature.

## Accuracy and fixes

- ION takes a reading as soon as Android reports a screen change. It can use your phone’s recent sleep history to estimate how much screen-off drain happened during deep sleep.
- Hourly estimates use the actual battery level drop when there’s enough data. If design capacity is unavailable, ION can estimate capacity from remaining charge and battery level for usage reports. This leaves battery health unchanged.
- ION now detects current and charge counter units separately. It can recover from incorrect calibration and double-check readings during fast charging.
- Improved support for phones with two cells in series. If **Auto** misses a series battery, choose **Settings → Battery cells → Dual-cell (series)**.
- Fixed the charge alarm so it rearms when you change the target.
- Rotating your phone after deleting a session no longer restarts the **Undo** timer.

## Upgrading from v1.0.0

Stop monitoring and save a JSON backup with **Sessions → More → Export sessions**. Install the signed APK over your existing app to keep your history. Older versions may be unable to open the upgraded database.

Your manual current unit stays in place. Automatic calibration starts fresh once. Older sessions keep their original totals and show a dash where readings are missing.
