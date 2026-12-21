# ION

ION is a free, open-source battery monitor for Android 8.0 and newer. See how fast your phone charges, how much battery it uses overnight, and how much charge it can still hold. Monitoring works offline and doesn’t require root.

[Download ION](https://github.com/Klod9s/ION/releases) · [Release notes](RELEASE_NOTES.md) · [Report a problem](https://github.com/Klod9s/ION/issues/new)

## Upgrading to v1.2.0

Stop monitoring and save a JSON backup with **Sessions → More → Export sessions**. Install the update over the existing app using the same signing key. ION upgrades the database to version 11 and can import older JSON backups. Existing sessions stay separate because their charger state was never recorded.

If you’re coming from v1.0.0, automatic calibration restarts once. Older builds may be unable to open it afterward.

## Record your first session

1. Install the APK from the [Releases page](https://github.com/Klod9s/ION/releases) and allow notifications.
2. Open **Monitor** and tap the **Off** pill to start recording. You can close the app or lock your screen.
3. When you’re done, turn monitoring off and open **Sessions**. Tap a recording to see how your battery level changed.

If a setup reminder appears, tap **Unrestricted** to help ION keep recording with the screen off. **Usage Access** is optional. It lets ION show which apps were active during a session.

Tap **×** to hide either reminder, even if your phone keeps reporting a restriction. This leaves Android settings unchanged. To bring back dismissed reminders, open **Settings → Restore setup reminders**.

In **Settings**, choose **ION**, **Light** or **Dark**. The yellow ION theme is the default for new installs. Turn off **Animate logo** if you prefer a still logo. Current and power are provisional while ION checks the unit. Keep Monitor open while charging or discharging. Fast charging may need a rise in battery level before ION confirms the reading.

## Charging sessions

While recording, ION keeps one session until you unplug, even if charging pauses, reaches full or resumes. Stopping monitoring also ends the recording. Open the session or compare two charges to see **Total plugged-in time**, **Charging time** and **Time at full charge**. A pause or unknown status appears separately when needed.

For example, 53 minutes charging followed by 5 minutes at full gives you one 58-minute session. The timers follow Android’s reported status, so a phone that still reports charging at 100% continues counting charging time. Time spent full or paused does not lower charging speed. Health uses the largest qualifying uninterrupted gain from each connection.

## Home screen widget

Long-press your home screen, open **Widgets** and choose **ION**, **ION · Light** or **ION · Dark**. Each starts at 2×1 on supported launchers and keeps its own theme. Tap the card to open ION. If an existing widget keeps its old size, resize it or add it again.

The widget updates automatically. The small clock shows when ION took the reading. During recording, the widget shares Monitor’s samples. With recording off, screen and battery events can refresh it while Android keeps ION active. Android also schedules updates about every 30 minutes and may delay them. Adding a widget never starts a recording. If power shows a dash, open Monitor to let the current sensor calibrate.

## What can I check?

| Question | Where to look |
| --- | --- |
| How much battery did I lose overnight? | Record overnight, then open **Health → Battery usage** to see screen-off drain and deep sleep. |
| How has drain changed? | Open **Health → Battery usage → Battery trends · 28 days** and tap a day or week to compare average drain and peak temperature. |
| How do I read the two bars in **Battery breakdown**? | The first bar splits the session into screen-on and screen-off time. The second splits screen-off time into deep sleep and awake time. Tap ⓘ beside **Battery readings** to see sample coverage. |
| Is my battery wearing out? | Open **Health** after a few charges. ION needs at least 10 minutes and a gain of 20 percentage points, such as 30% to 50%, for a charge to count. |
| How reliable is my estimate? | **Health** shows how closely your qualifying charges agree. After ten charges, it also compares the latest five capacity estimates with the previous five. |
| How often do I top up above 80%? | Open a charging session and look under **Charging wear**. **Battery trends** summarizes your recorded charging habits over 28 days. |
| Did changing a setting help? | In **Sessions**, swipe left on one recording to pin it, then tap another to compare. |

If your phone has two batteries in series, leave **Settings → Battery cells** on **Auto** first. If the capacity looks halved, choose **Dual-cell (series)** and enter the advertised total under **Health → Design capacity**. **Single-cell** keeps the original readings.

## Battery alerts

Open **Settings → Battery alerts** and choose the alerts you want. **Keep monitoring on** for alerts to work.

- **Charge target** plays an alarm for up to a minute. Tap **Stop alarm** or unplug your charger to silence it. ION can’t stop charging for you.
- **Low battery** and **high temperature** each send a notification when you reach your chosen limit.
- **Unusual battery drain** is off by default. It learns your typical screen-on and screen-off drain separately from recent sessions. With enough data, ION can alert you once per discharge when the average drain over at least 30 minutes reaches twice your usual rate.

## Save or restore your history

In **Sessions**, tap the three dots (**More** in Light and Dark) and choose **Export sessions** to make a backup or **Export CSV** for a spreadsheet. To restore a backup, turn monitoring off and tap the download arrow (**Import** in Light and Dark) in Sessions.

Swipe right to delete a session. Tap **Undo** if you change your mind.

[Technical guide](docs/technical-guide.md) · [Build and test](docs/technical-guide.md#build-and-test) · [Third-party notices](THIRD_PARTY_NOTICES.md)
