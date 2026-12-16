# ION v1.0.0

ION is a free, open-source battery monitor for Android 8.0 and later. Record a charge or discharge, compare two sessions, and see how much battery your phone uses while the screen is off. Standard mode works without root.

## Highlights

- **Live monitoring.** Watch battery level, power, current, voltage and temperature, with a rolling 60-second current graph.
- **Session comparisons.** Swipe left to pin a finished session as A, then tap or swipe left on another to compare. Swipe right to delete, with 5.5 seconds to undo.
- **Screen-off drain.** Separate awake time from deep sleep and review daily trends, overnight idle drain and estimated runtime.
- **Battery health.** ION estimates capacity from qualifying charges and checks for the original design capacity automatically. If your phone doesn’t expose it, tap **Health → Design capacity** to enter it.
- **Alerts and shortcuts.** Set independent charge, low-battery and temperature alerts. Start or stop monitoring from Quick Settings.
- **Portable history.** Export finished sessions as JSON for import, or choose CSV for a spreadsheet. **Delete all** leaves active recordings alone.

## Before installing

One APK supports both Standard and optional Root mode. Root adds read-only diagnostics on supported devices. Sensor availability varies by phone. App activity requires Usage Access, and drain shown alongside an app measures the whole phone during that time.

If you’re upgrading from a development build, stop monitoring and export a JSON backup first. Install over the previous build only if it uses the same signing key. This version uses database schema 8. Older builds may be unable to open the upgraded database.
