<div align="center">

<img src="app/src/main/res/drawable-nodpi/ion_signature.webp" width="520" alt="ION Battery Manager">

**Track battery drain, charging speed and battery health on Android.**

[![Latest release](https://img.shields.io/github/v/release/Klod9s/ION?style=for-the-badge&label=Release&color=FFDD33)](https://github.com/Klod9s/ION/releases/latest)
[![Android 8.0 and newer](https://img.shields.io/badge/Android-8.0%2B-30363D?style=for-the-badge&logo=android&logoColor=white)](#getting-started)
[![Downloads](https://img.shields.io/github/downloads/Klod9s/ION/total?style=for-the-badge&label=Downloads&color=FFDD33)](https://github.com/Klod9s/ION/releases)

[**Download APK**](https://github.com/Klod9s/ION/releases/latest) · [User guide](docs/user-guide.md) · [Release notes](RELEASE_NOTES.md) · [Report an issue](https://github.com/Klod9s/ION/issues/new)

Free and open source · Works offline · No root required

</div>

## What can I check?

| Question | Where to look |
| :-- | :-- |
| How much power is my phone using? | **Monitor** shows live power, current, voltage and temperature. |
| Where did my battery go overnight? | **Sessions** splits screen-off time into deep sleep and time awake. |
| Is my battery wearing out? | **Health** estimates capacity from qualifying charges and shows how consistent the readings are. |
| Did changing a setting help? | **Compare** puts two recordings side by side so you can check drain under similar conditions. |
| Can I get a reminder at 80%? | **Battery alerts** can sound an alarm at your target and warn about low battery, heat or unusual drain. |

## Getting started

1. [Install ION](https://github.com/Klod9s/ION/releases/latest) on Android 8.0 or newer and allow notifications.
2. Open **Monitor** and tap **Off** to start recording. You can lock your screen or leave the app.
3. Turn monitoring off when you’re done. Open **Sessions** and tap a recording to see the breakdown.

> **Upgrading to v1.2.1?** Stop monitoring and back up your history with **Sessions → More → Export sessions** first. Older builds can’t open the upgraded database. [Upgrade guide](docs/user-guide.md#upgrading-to-v121)

<details>
<summary><strong>What’s new in v1.2.1?</strong> · Idle drain, charging and groups</summary>

- **Overnight idle** finds long unplugged rest periods at any hour, even if you work nights.
- **Full sessions** separate time spent plugged in at 100% from charging time. Leaving your phone connected for two extra hours won’t lower the recorded charging speed.
- **Session groups** keep recordings together. Pin two to compare them, or export a whole group.

[Check the published version](https://github.com/Klod9s/ION/releases/latest) · [All changes](RELEASE_NOTES.md)

</details>

<details>
<summary><strong>Why is Overnight idle blank?</strong></summary>

Leave monitoring on while unplugged. ION needs at least three hours of measured screen-off time in one rest period and usable charge-counter readings. A dash means there isn’t enough data yet. You don’t need to set a sleep schedule.

[How idle periods are measured](docs/user-guide.md#automatic-overnight-idle)

</details>

<details>
<summary><strong>How does ION estimate battery health?</strong></summary>

A charge must last at least 10 minutes and add at least 20 percentage points to qualify. ION checks the readings and uses the median of qualifying estimates. Tap **ⓘ** in Health to see how much they vary.

[Capacity estimates and dual-cell phones](docs/user-guide.md#what-can-i-check) · [Charge counter and power samples](docs/user-guide.md#charging-sessions)

</details>

<details>
<summary><strong>Which permissions do I need?</strong></summary>

Standard monitoring works without root. **Usage Access** is optional and helps identify active apps. If recording stops when the screen turns off, try **Unrestricted** in Android’s battery settings.

[Optional root mode](docs/technical-guide.md#optional-root-battery-insights) adds read-only battery driver information and system estimates where available.

</details>

<details>
<summary><strong>How do I compare or back up recordings?</strong></summary>

In v1.2.1, swipe left or hold a finished session to pin it. Select a second session and tap **Compare**. Try to match the activity, brightness and duration.

Use **Export sessions** for a restorable JSON backup or **Export CSV** for a spreadsheet. Finish the current recording first so it’s included.

[Organize sessions](docs/user-guide.md#organize-and-compare-sessions) · [Restore a backup](docs/user-guide.md#save-or-restore-your-history)

</details>

## Project

[![AI-Assisted](https://img.shields.io/badge/Development-AI--Assisted-FFDD33?style=flat-square)](#development--ai-transparency)
[![License](https://img.shields.io/badge/License-GPL--3.0-30363D?style=flat-square)](LICENSE)

[Technical guide](docs/technical-guide.md) · [Build and test](docs/technical-guide.md#build-and-test) · [Third-party notices](THIRD_PARTY_NOTICES.md)

<a name="development--ai-transparency"></a>

<details>
<summary><strong>Development &amp; AI transparency</strong></summary>

ION is an independently maintained, AI-assisted open-source project.

Klod9s uses AI tools including ChatGPT to help implement features, debug issues, improve the interface and write documentation. Klod9s makes design decisions, reviews changes, tests builds on real devices and manages releases.

ION measures battery usage and estimates capacity on your device. These features work offline without an AI service.

</details>
