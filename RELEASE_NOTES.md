# ION v1.2.1

**Build 8 · Android 8.0 and newer**

- **Full sessions** show time plugged in after reaching 100% separately so it no longer slows the recorded charging speed.
- **Average current** recovers more usable counter readings and labels partial averages. Health still requires a continuous qualifying charge. Tap ⓘ in Health for the confidence explanation.
- **Overnight idle** automatically finds long unplugged rest periods at any hour, even inside an ongoing discharge. Brief wakes are allowed. No sleep schedule, extra polling or manual session splitting is needed.
- **Health** shows the qualifying charge count once and explains the capacity range and spread.
- **Session groups** let you organize finished recordings and browse by Charging, Discharging or a custom group. Expand or collapse sections in All.
- **Multi-select** lets you pin sessions across filters. Pin two and tap Compare, or move several into a group at once.
- **Group exports** let you save one group or all finished sessions as JSON or CSV. JSON backups preserve custom group names. Importing an existing session keeps its current group.
- The group picker counts sessions in a single pass. Small group exports skip unrelated records, and rotating the device during export no longer requires saving a long list of session IDs.

Install over v1.2.0 with the same signing key to retain history and settings. The database upgrade preserves history and adds idle periods to JSON backups. Back up before upgrading. No new permissions are required.

---

# ION v1.2.0

ION now keeps each charging session together until you unplug, flags unusual battery drain and shows how consistent your battery health estimates are.

## What’s new

- New installs now start in **Light**. Updates keep your current theme. You can switch between **ION**, **Light** and **Dark** in **Settings**.
- See total plugged-in time, active charging time and time at full charge in one session. Pauses and top-ups stay together until you unplug or stop monitoring.
- Check **Charging wear** for charge added above 80%, time spent charging from 80% and peak battery temperature. Compare two charges or review 28 days of charging habits in **Battery trends**.
- Enable **Unusual battery drain** in **Settings → Battery alerts**. Once ION learns your screen-on and screen-off usage, it can warn you once per discharge if drain averages at least twice your usual rate over 30 minutes or longer.
- See how many charges qualify for **Battery health** and how closely their capacity estimates agree. After ten qualifying charges, compare the latest five with the previous five.
- Read elapsed time on the battery level chart and battery percentage on the power and temperature charts. Tap ⓘ for charging wear details and sampling coverage.

## Reading accuracy

- **Average current** uses the charge counter when reliable and falls back to sampled readings. Session comparisons show which source each recording used.
- **Average power** still uses sampled readings. Tap ⓘ beside **Battery readings** to check coverage, sampled charge and measured energy.
- Charging speed excludes pauses and time at full charge. Only the largest qualifying uninterrupted gain per connection contributes to battery health.

## Upgrading from v1.1.0

Stop monitoring and save a JSON backup through **Sessions → More → Export sessions**. Install the signed APK over the existing app to keep your history. ION upgrades the database to version 12. Older sessions stay separate, and older JSON backups can still be imported.

Unusual drain alerts are off by default. No new permissions or runtime dependencies are required.
