# ION

ION is a free, open-source battery monitor for Android 8.0 and newer. See how fast your phone charges, how much battery it uses overnight, and how much charge it can still hold. Monitoring works offline and doesn’t require root.

[Download ION](https://github.com/Klod9s/ION/releases) · [Release notes](RELEASE_NOTES.md) · [Report a problem](https://github.com/Klod9s/ION/issues/new)

## Upgrading from v1.0.0

Stop recording and choose **Sessions → More → Export sessions** to save a JSON backup. Install the signed v1.1.0 APK over your existing app. The update keeps your history and manual current setting. Automatic calibration starts fresh once.

The update changes how ION stores screen-off time. Older builds may be unable to open the upgraded database. Older sessions show a dash when ION lacks enough data to separate awake time from deep sleep.

## Record your first session

1. Install the APK from the [Releases page](https://github.com/Klod9s/ION/releases) and allow notifications.
2. Open **Monitor** and tap the **Off** pill to start recording. You can close the app or lock your screen.
3. When you’re done, turn monitoring off and open **Sessions**. Tap a recording to see how your battery level changed.

If a setup reminder appears, tap **Unrestricted** to help ION keep recording with the screen off. **Usage Access** is optional. It lets ION show which apps were active during a session.

Tap **×** to hide either reminder, even if your phone keeps reporting a restriction. This leaves Android settings unchanged. To bring back dismissed reminders, open **Settings → Restore setup reminders**.

In **Settings**, choose **ION**, **Light** or **Dark**. The yellow ION theme is the default for new installs. Turn off **Animate logo** if you prefer a still logo. Current and power are provisional while ION checks the unit. Keep Monitor open while charging or discharging. Fast charging may need a rise in battery level before ION confirms the reading.

## What can I check?

| Question | Where to look |
| --- | --- |
| How much battery did I lose overnight? | Record overnight, then open **Health → Battery usage** to see screen-off drain and deep sleep. |
| How has drain changed? | Open **Health → Battery usage → Battery trends · 28 days** and tap a day or week to compare average drain and peak temperature. |
| How do I read the two bars in **Battery breakdown**? | The first bar splits the session into screen-on and screen-off time. The second splits screen-off time into deep sleep and awake time. Tap ⓘ beside **Battery readings** to see sample coverage. |
| Is my battery wearing out? | Open **Health** after a few charges. ION needs at least 10 minutes and a gain of 20 percentage points, such as 30% to 50%, for a charge to count. |
| Did changing a setting help? | In **Sessions**, swipe left on one recording to pin it, then tap another to compare. |

If your phone has two batteries in series, leave **Settings → Battery cells** on **Auto** first. If the capacity looks halved, choose **Dual-cell (series)** and enter the advertised total under **Health → Design capacity**. **Single-cell** keeps the original readings.

## Battery alerts

Open **Settings → Battery alerts** and choose the alerts you want. **Keep monitoring on** for alerts to work.

- **Charge target** plays an alarm for up to a minute. Tap **Stop alarm** or unplug your charger to silence it. ION can’t stop charging for you.
- **Low battery** and **high temperature** each send a notification when you reach your chosen limit.

## Save or restore your history

In **Sessions**, tap the three dots (**More** in Light and Dark) and choose **Export sessions** to make a backup or **Export CSV** for a spreadsheet. To restore a backup, turn monitoring off and tap the download arrow (**Import** in Light and Dark) in Sessions.

Swipe right to delete a session. Tap **Undo** if you change your mind.

[Technical guide](docs/technical-guide.md) · [Build and test](docs/technical-guide.md#build-and-test) · [Third-party notices](THIRD_PARTY_NOTICES.md)
