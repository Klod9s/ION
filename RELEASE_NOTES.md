# ION v1.1.0

ION adds a yellow Signature theme, interactive battery trends and a clearer breakdown of what happens while the screen is off.

## What’s new

- Choose **Signature**, **Light** or **Dark** in Settings. Signature includes an animated logo with a motion toggle.
- Tap the **On/Off** pill to control recording. Dismiss either setup reminder and restore it from Settings at any time.
- Compare screen-on and screen-off drain in mAh and as an estimated battery percentage when capacity is available.
- Check separate bars for session duration and sample coverage. Tap a day or week in Battery trends to see its drain rate and peak temperature.
- See how much screen-off time the phone spent awake or in deep sleep. Monitor, Sessions and Health now calculate the deep sleep percentage from screen-off time.
- Choose automatic, single-cell or dual-cell capacity handling for phones with batteries in series.

## Reading accuracy

- ION now checks the units of the charge counter independently of current. Automatic calibration can recover from a wrong current unit.
- Live current and power appear without a prefix during automatic unit detection. Fast charging may need a rise in battery level. Near full charge, ambiguous values may temporarily show a dash.
- The current graph starts fresh when you return to Monitor. Active recording continues while the graph is paused.

## Upgrading from v1.0.0

Stop monitoring and export a JSON backup from Sessions before updating. Install the signed APK over the existing app to keep your history. The database upgrades from schema 8 to 10. Older builds may be unable to open it afterward.

Your manual current unit stays in place. Automatic calibration starts fresh once. ION keeps previously recorded totals unchanged. Older sessions show a dash where missing readings prevent an accurate screen-off breakdown.
