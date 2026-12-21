# ION v1.2.0

## What’s new

- **Unusual battery drain alerts.** ION learns how much power your phone usually draws with the screen on and off. Enable the alert in **Settings → Battery alerts**. Once enough sessions qualify, ION can warn you when drain reaches twice your usual rate over at least 30 minutes. It sends at most one warning per discharge.
- **Battery health confidence.** See how closely your capacity readings agree and how many charges qualify. After ten qualifying charges, compare your latest five with the previous five.
- **One session until unplugged.** See total plugged-in time, charging time and time at full charge. Pauses and top-ups stay in the same session. Charging speed excludes idle time, and only one uninterrupted qualifying charge per connection contributes to Health.
- **Charging wear.** Open a charging session to check how much charge you added above 80%, how long you spent charging from 80% and the peak battery temperature. Compare two charges or review your habits over 28 days in **Battery trends**. Permanent capacity loss is estimated separately in **Health**.
- **Home screen widgets.** Choose the yellow ION gauge or a Light or Dark card in the widget picker. Check battery level, power and temperature at a glance. Tap the refresh icon for a new reading or tap the card to open ION. The widget uses existing samples while monitoring and shows the time of the last reading.

## Upgrading

Stop monitoring and save a JSON backup through **Sessions → More → Export sessions** before updating. ION upgrades the database to version 11. Older backups can still be imported. Existing sessions stay as recorded. Unusual drain alerts are off by default.

No new permissions or runtime dependencies.
