# Contributing to Mewori

Thank you for considering contributing to **Mewori**! Mewori is an open-source, offline-first Android planner and personal memory diary built with Kotlin and Jetpack Compose.

## Local Setup & Verification

- **JDK 17** (`JAVA_HOME`) and **Android SDK 36** (`compileSdk 36`, `targetSdk 36`).
- Always use the bundled `./gradlew` wrapper.
- Before opening a Pull Request, run:

```bash
./gradlew testDebugUnitTest lintDebug compileDebugAndroidTestKotlin assembleDebug
```

## Project Conventions

### 1. Localization Parity (EN / TR / DE)
- Every user-facing string must exist in **all three** resource files with matching format specifiers:
  - `app/src/main/res/values/strings.xml` (English)
  - `app/src/main/res/values-tr/strings.xml` (Turkish)
  - `app/src/main/res/values-de/strings.xml` (German)
- Never hardcode user-visible UI strings in Kotlin composables.

### 2. Database (Room) Changes
- **Never** enable `fallbackToDestructiveMigration()`.
- Bump `MeworiDatabase.SCHEMA_VERSION`, add an explicit `Migration(N, N+1)` in `data/local/db/DatabaseMigrations.kt`, register it in `ALL_MIGRATIONS`, update `BackupManager.CURRENT_ROOM_IDENTITY_HASH`, and add migration coverage in `MeworiDatabaseMigrationTest`.

### 3. Themes, Paper Tones & Color Tokens
- Keep all color, typography, and shape tokens centralized in `ui/theme/Theme.kt`.
- Avoid hardcoded hex colors in feature screens so Light, Dark, AMOLED, and Material You Dynamic Wallpaper palettes remain consistent.

### 4. Adding Stickers, Fonts & Paper Templates
- **Stickers:** Add Vector XML / PNG / WebP assets under `app/src/main/res/drawable/` and register them in `domain/model/StickerModels.kt` (`StickerCatalog.allStickers`).
- **Fonts:** Drop `.ttf` or `.otf` files into `app/src/main/assets/fonts/` — `AssetFontLoader` discovers them automatically.
- **Paper Templates:** Add an entry to `domain/model/PageTemplate.kt` and draw its pattern in `feature/dailypage/components/NotebookPaperSurface.kt`.

### 5. Privacy & Offline-First Principles
- Do not introduce analytics, telemetry, ad SDKs, crash trackers, or unnecessary network calls.
- Any optional network feature (such as link previews) must remain user-toggleable and strictly SSRF-hardened.

## Pull Requests

- Keep pull requests focused and atomic.
- Include unit tests for bug fixes and new domain logic.
- Include before/after screenshots for UI changes (Light and AMOLED Dark when applicable).
