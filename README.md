<p align="center">
  <img src="docs/assets/mewori_logo.png" alt="Mewori Logo" width="160" />
</p>

<h1 align="center">Mewori</h1>

<p align="center">
  <strong>English</strong> · <a href="README.tr.md">Türkçe</a> · <a href="README.de.md">Deutsch</a>
</p>

<p align="center">
  A local-first Android <strong>daily planner, reminder app, and personal memory diary</strong> with a warm Material 3 design.<br />
  No accounts, no ads, no cloud sync, no tracking — your plans, reminders, alarms, and memories stay strictly on your device.
</p>

---

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/en/01_calendar.png" alt="Calendar" width="250" /><br /><sub><b>Calendar</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/en/02_daily_planner.png" alt="Daily Planner" width="250" /><br /><sub><b>Daily Planner</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/en/03_diary_entry.png" alt="Personal Diary" width="250" /><br /><sub><b>Personal Diary</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/en/04_planned_upcoming.png" alt="Planned & Reminders" width="250" /><br /><sub><b>Planned &amp; Reminders</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/en/05_sticker_picker.png" alt="Sticker Packs" width="250" /><br /><sub><b>7 Packs · 140 Stickers</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/en/06_amoled_dark.png" alt="AMOLED Dark Mode" width="250" /><br /><sub><b>AMOLED Dark Mode</b></sub></td>
  </tr>
</table>

## Features

- **Unified Planning & Reminder Engine:** Keep your **Calendar**, **Daily Planner**, **Planned Hub**, and **Home-Screen Widgets** seamlessly in sync with three clear item types:
  - **Tasks:** Always checkable (`✓`), with exact alarms (`setAlarmClock`), full-screen alerts, and flexible repeating rules (daily, weekdays, weekends, custom weekly days, monthly, yearly) with independent per-day completion.
  - **Reminders:** Built for bills, rent, appointments, and routines — optionally checkable once paid/handled, or pure alert-only reminders, with automatic rescheduling.
  - **Special Days & Cycle Tracking:** Birthdays, anniversaries, and custom milestones with countdowns (*"in X days"*) and advance reminders, plus optional period/cycle tracking with phase predictions.
- **Two Distinct Notebooks:**
  - **Daily Planner (`Ajanda`):** Multi-page daily agenda with ruled, dotted, grid, lavender, and sakura paper templates, baseline-aligned writing, drawing canvas (pen, pencil, highlighter, whole-stroke eraser, undo/redo), voice notes, Polaroid media, and 3D page flip or vertical scroll.
  - **Personal Diary (`Hatıra Defteri`):** Calm chronological memory feed with 6 moods, mood filtering, lined/dotted/plain diary paper, media attachments, and **bidirectional backlinks** connecting related days.
- **7 Sticker Packs · 140 Custom Vector Stickers:** Decorate both your Daily Planner and Diary with 140 crisp, die-cut vector stickers designed for both Light and AMOLED Dark paper (*Mewori Cats, Memories & Mood, Planner & Washi, Seasonal & Sakura, Cafe & Cups, Cookie Buddies, Cake Faces*) — with drag, resize, rotate, flip, and lock mode.
- **Themes, Paper Tones & Widgets:** Choose between **Classic Notebook Paper** (default) or **Theme-Matched Paper** across 7 handcrafted palettes + Android 12+ Dynamic Wallpaper color in Light, Dark, and pure-black AMOLED modes, paired with 4 theme-aware home-screen widgets (**Today**, **Planned**, **Diary & Weekly Mood**, and **Cycle Tracker**).
- **Privacy, Search & Verified Backups:** Instant search across tasks, reminders, diary entries, captions, voice notes, and `#tags`; optional biometric/PIN app lock; local storage & cache cleanup; and full local `.mewori` backup & restore with SHA-256 integrity validation and optional AES-256-GCM encryption (backwards-compatible with `.zip`).
- **Multilingual:** Full in-app support for **English**, **Turkish**, and **German**.

## Technical Details

- **Package ID:** `com.tempestian.mewori`
- **Stack:** Kotlin, Jetpack Compose, Material 3, Hilt, Room (`v17`), DataStore, Coroutines/Flow — 100% open-source AndroidX dependencies, zero proprietary SDKs or analytics.
- **Compatibility:** Android 8.0+ (`minSdk 26`, `targetSdk 36`).

## Build

### Prerequisites

Mewori uses a modern Android toolchain — most local build failures come from an older JDK, missing SDK 36, or an outdated IDE/Gradle version:

- **JDK 17** (e.g. Eclipse Temurin 17) — set `JAVA_HOME` to JDK 17.
- **Android SDK Platform 36** & **Build-Tools 36** (`compileSdk 36`, `targetSdk 36`) — point `ANDROID_HOME` to your Android SDK or create a local `local.properties` file with `sdk.dir=/path/to/Android/Sdk`.
- **Gradle Wrapper (`./gradlew`):** Always use the bundled `./gradlew` (`Gradle 9.6.0`, `AGP 9.5.3`, `Kotlin 2.4.10`, `KSP 2.3.12`) instead of a system Gradle installation. If opening in Android Studio, use a release that supports AGP `9.5+`.

### Commands

Build a debug APK:

```bash
./gradlew assembleDebug
```

Run unit tests:

```bash
./gradlew testDebugUnitTest
```

Build an unsigned, F-Droid-friendly release APK (with `dependenciesInfo` and `vcsInfo` disabled for reproducible builds):

```bash
./gradlew assembleRelease -PmeworiVersionName=0.6.0 -PmeworiVersionCode=30
```

> **Note on Reproducible Builds & SHA-256:** Local files such as `local.properties` or signing keystores are never part of the source build inputs (`local.properties` only tells Gradle where the Android SDK lives). Official GitHub Release APKs are signed with the project's private release key, so raw file hashes differ from unsigned local builds; to verify bit-for-bit reproducibility against an official Release APK, compare unsigned builds or copy the release signature onto your freshly built unsigned APK with `apksigcopier` (the same method F-Droid Reproducible Builds uses).

To publish a signed APK on GitHub Releases, trigger **Actions → Build & Publish APK Release → Run workflow** manually with a `version_name` and `version_code`.

## Acknowledgements

- Special thanks to **[mkkurisu](https://github.com/mkkurisu)** for bug reports and thoughtful feature feedback.
- Special thanks to **Elif ❤️** for sticker pack ideas and creative suggestions.

## License

Apache 2.0 — see [LICENSE](LICENSE).
