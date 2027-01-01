# Habit Harvest

**A private habit tracker and daily journal for Android.** Choose your commitments, answer a few cards each day and remember what helped you follow through.

[**Download the latest stable APK**](https://github.com/Parad0x008/habit-harvest/releases/latest/download/Habit-Harvest.apk) · [All releases](https://github.com/Parad0x008/habit-harvest/releases) · [Report an issue](https://github.com/Parad0x008/habit-harvest/issues)

Android 8.0+ · Native Android Views · Offline · No account required

## See it in action

| Today | Calendar | Moments |
|:---:|:---:|:---:|
| ![Today showing the current streak, daily cards and a free day](docs/screenshots/today.png) | ![A complete January calendar with a highlighted seven-day mission](docs/screenshots/calendar.png) | ![A searchable journal entry linked to a check-in](docs/screenshots/moments.png) |

| Insights | Icon library |
|:---:|:---:|
| <img src="docs/screenshots/insights.png" width="265" alt="Adherence and individual goals"> | <img src="docs/screenshots/icons.png" width="265" alt="Searchable grid of habit icons"> |

Screenshots show a sample practice week. Dates outside the mission remain visible without a tile.

## Start with one habit

1. Choose **Create my mission** or customize a template. Tap **?** on any setup step for examples.
2. Add a question such as “Did I stay calm today?” and decide what counts as success. Search for an icon by name or try “meditation”, “gym” or “hydration”. Choose from 20 colours.
3. Pick the days and time for a local reminder. If you want flexible days, set a date window and allowance. Keep non-negotiable cards **Always required**.
4. Answer your cards and optionally record what happened. A note like “I paused before replying” will show up in **Moments** alongside the date.
5. Revisit a day from **Calendar** or explore patterns and smoothed measurement charts in **Insights**.

## Install or update

Download the APK above on your Android phone. Open it and allow installation from that browser if Android asks. You can turn this permission off again afterwards.

Upgrading from Mission 365? Export a backup first, then install over the existing app. The Android package ID remains `app.mission365.daily` for updates. Uninstalling clears local data.

## Privacy

The app requests no internet permission. Journal data stays on your device and is encrypted using a key protected by Android Keystore. You can set an app PIN. Keep exported files private, especially readable CSV files. Use the built-in backup feature before changing phones.

## Release history

| Version | Channel | Changes |
| --- | --- | --- |
| [2.3.0](https://github.com/Parad0x008/habit-harvest/releases/tag/v2.3.0) | **Stable** | Habit Harvest name and launcher icon, 2,232 searchable icon choices, 20 colours for missions and questions |
| 2.2 | Previous | Guided setup, complete monthly calendars, improved navigation and visual pickers |
| 2.1 | Previous | Automated offline insights and chart smoothing |
| 2.0 | Previous | Native Android app and encrypted local storage |

## Build and test

On Linux, install JDK 17, Node.js, curl and Android SDK platform 35 with build tools 35.0.0. Set ANDROID_HOME to your SDK directory and run:

~~~sh
bash preview.sh
~~~

The script generates Android vectors, runs the rules tests and builds Habit-Harvest-preview.apk with a temporary signing key. Test preview builds on an emulator. They cannot update the stable installation. Android instrumentation tests in native/test require a disposable practice mission with a saved check-in and note in airplane mode.

Every push to main runs [Android CI](https://github.com/Parad0x008/habit-harvest/actions/workflows/android.yml). For a stable release, increment both manifest versions, update the table and release notes, and include the matching signed release/Habit-Harvest.apk. After tests, CI checks the signing certificate and publishes a new GitHub Release with its SHA-256 checksum. The stable signing key stays off GitHub.

## Credits

[Lucide icons](native/assets/lucide.txt) · [Inter](native/assets/inter.txt) · [Manrope](native/assets/manrope.txt)
