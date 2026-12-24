<p align="center">
  <img src="docs/assets/mewori_logo.png" alt="Mewori Logo" width="160" />
</p>

<h1 align="center">Mewori</h1>

<p align="center">
  <strong>English</strong> · <a href="README.tr.md">Türkçe</a> · <a href="README.de.md">Deutsch</a>
</p>

<p align="center">
  <a href="https://github.com/tempestian/Mewori/releases/latest"><img src="https://img.shields.io/github/v/release/tempestian/Mewori?style=flat-square&color=D67A95&label=Release" alt="Latest Release" /></a>
  <a href="https://github.com/tempestian/Mewori/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/tempestian/Mewori/ci.yml?branch=main&style=flat-square&label=Android%20CI" alt="Android CI" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache%202.0-7CB69D?style=flat-square" alt="Apache 2.0 License" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026–36)-7BA9D9?style=flat-square" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Languages-EN%20%C2%B7%20TR%20%C2%B7%20DE-9C89C9?style=flat-square" alt="Languages: EN, TR, DE" />
</p>

<p align="center">
  A local-first Android <strong>daily planner, reminder app, and personal memory diary</strong> with a warm Material 3 design.<br />
  No accounts, no ads, no cloud sync, no tracking — your plans, reminders, alarms, and memories stay strictly on your device.
</p>

<p align="center">
  <a href="https://github.com/tempestian/Mewori/releases/latest">Download APK</a> ·
  <a href="https://tempestian.com/mewori">Website</a> ·
  <a href="https://github.com/tempestian/Mewori/issues">Report a Bug</a> ·
  <a href="https://github.com/tempestian/Mewori/discussions">Discussions</a>
</p>

<p align="center">
  <a href="assets/promo.mp4">Watch the 8-second promo video</a>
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
  - **Tasks:** Always checkable (`✓`), with exact alarms (`setAlarmClock`), full-screen alerts, custom default or per-task alarm sounds (system ringtone or local audio), and flexible repeating rules (daily, weekdays, weekends, custom weekly days, monthly, yearly) with independent per-day completion.
  - **Reminders:** Built for bills, rent, appointments, and routines — optionally checkable once paid/handled, or pure alert-only reminders, with automatic rescheduling and alarm history tracking.
  - **Special Days & Cycle Tracking:** Birthdays, anniversaries, and custom milestones with countdowns (*"in X days"*) and advance reminders, plus optional period/cycle tracking with phase predictions.
- **Two Distinct Multi-Page Notebooks:**
  - **Daily Planner (`Ajanda`):** Multi-page daily agenda with ruled, dotted, grid, lavender, and sakura paper templates, baseline-aligned writing, drawing canvas (pen, pencil, highlighter, pixel & whole-stroke eraser, undo/redo), voice notes, Polaroid media cards with hold-to-peek preview, optional link previews, and 3D page flip or vertical scroll.
  - **Personal Diary (`Hatıra Defteri`):** Calm chronological memory feed with 6 moods, mood filtering, *On This Day* flashbacks, multi-page diary entries, lined/dotted/plain diary paper, stickers, media & voice attachments, and **bidirectional backlinks** connecting related days.
- **Calendar Systems & Time Formatting:** Switch freely between **Gregorian**, **Solar Hijri (Jalali)**, and **Lunar Hijri** calendars, configurable week start (Monday/Sunday), and 12-hour or 24-hour time formatting.
- **7 Sticker Packs · 140 Custom Vector Stickers:** Decorate both your Daily Planner and Diary with 140 crisp, die-cut vector stickers designed for both Light and AMOLED Dark paper (*Mewori Cats, Memories & Mood, Planner & Washi, Seasonal & Sakura, Cafe & Cups, Cookie Buddies, Cake Faces*) — with drag, resize, rotate, flip, recent stickers, and editing lock mode.
- **Themes, Paper Tones, Icons & Widgets:** Choose between **Classic Notebook Paper** (default) or **Theme-Matched Paper** across 7 handcrafted palettes + Android 12+ Dynamic Wallpaper color in Light, Dark, and pure-black AMOLED modes, with selectable corner cat stickers, 14 adaptive app icons, and 4 theme-aware home-screen widgets (**Today**, **Planned**, **Diary & Weekly Mood**, and **Cycle Tracker**).
- **Privacy, Search & Verified Backups:** Instant search across tasks, reminders, diary entries, captions, voice notes, and `#tags`; optional biometric/PIN app lock with recents screenshot protection; local storage & temporary cache cleanup; and local `.mewori` backup & restore with SHA-256 integrity validation, optional **AES-256-GCM** encryption (600,000 PBKDF2 iterations), **Auto-Backup Sync Folder** support, and database downgrade recovery (backwards-compatible with `.zip`).
- **Multilingual:** Full in-app support for **English**, **Turkish**, and **German**.

## Installation

Download the latest signed APK from [GitHub Releases](https://github.com/tempestian/Mewori/releases/latest) and install it directly on Android 8.0 or newer. Official releases are signed with a persistent release key so future versions update in-place without uninstalling.

## Technical Details

- **Package ID:** `com.tempestian.mewori`
- **Stack:** Kotlin, Jetpack Compose, Material 3, Hilt, Room (`v18`), DataStore, Coroutines/Flow — 100% open-source AndroidX dependencies, zero proprietary SDKs or analytics.
- **Compatibility:** Android 8.0+ (`minSdk 26`, `targetSdk 36`).
- **Architecture:** See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Build

### Prerequisites

Mewori uses a modern Android toolchain — most local build failures come from an older JDK, missing SDK 36, or an outdated IDE/Gradle version:

- **JDK 17** (e.g., Eclipse Temurin 17) — set `JAVA_HOME` to JDK 17.
- **Android SDK Platform 36** & **Build-Tools 36** (`compileSdk 36`, `targetSdk 36`) — point `ANDROID_HOME` to your Android SDK or create a local `local.properties` file with `sdk.dir=/path/to/Android/Sdk`.
- **Gradle Wrapper (`./gradlew`):** Always use the bundled `./gradlew` (`Gradle 9.6.0`, `AGP 9.5.3`, `Kotlin 2.4.10`, `KSP 2.3.12`) instead of a system Gradle installation. If opening in Android Studio, use a release that supports AGP `9.5+`.

### Commands

Build a debug APK:

```bash
./gradlew assembleDebug
```

Run unit tests and lint:

```bash
./gradlew testDebugUnitTest lintDebug
```

Build an unsigned, F-Droid-friendly release APK (with `dependenciesInfo` and `vcsInfo` disabled for reproducible builds):

```bash
./gradlew assembleRelease -PmeworiVersionName=0.6.1 -PmeworiVersionCode=31
```

> **Note on Reproducible Builds & SHA-256:** Local files such as `local.properties` or signing keystores are never part of the source build inputs (`local.properties` only tells Gradle where the Android SDK lives). Official GitHub Release APKs are signed with the project's private release key, so raw file hashes differ from unsigned local builds; to verify bit-for-bit reproducibility against an official Release APK, compare unsigned builds or copy the release signature onto your freshly built unsigned APK with `apksigcopier` (the same method F-Droid Reproducible Builds uses).

To publish a signed APK on GitHub Releases, trigger **Actions → Build & Publish APK Release → Run workflow** manually with a `version_name` and `version_code`.

## Contributing, Privacy & Security

- **Contributing:** Read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request.
- **Privacy Policy:** See [PRIVACY_POLICY.md](PRIVACY_POLICY.md).
- **Security Policy:** Report vulnerabilities privately following [SECURITY.md](SECURITY.md).

## Acknowledgements

- Special thanks to **[mkkurisu](https://github.com/mkkurisu)** for bug reports and thoughtful feature feedback.
- Special thanks to **Elif ❤️** for sticker pack ideas and creative suggestions.

## License

Apache License 2.0 — see [LICENSE](LICENSE).
