## Summary

<!-- Briefly describe what this PR changes and why. -->

Closes #

## Changes

- 

## Screenshots (UI Changes Only)

<!-- Include Light and AMOLED Dark screenshots if you changed any UI. -->

## Verification Checklist

- [ ] `./gradlew testDebugUnitTest lintDebug compileDebugAndroidTestKotlin assembleDebug` passes locally.
- [ ] All user-facing strings have 100% key and format-specifier parity across `values/strings.xml`, `values-tr/strings.xml`, and `values-de/strings.xml`.
- [ ] If Room entities changed: `SCHEMA_VERSION` bumped, sequential `Migration` added, `CURRENT_ROOM_IDENTITY_HASH` updated, and `MeworiDatabaseMigrationTest` covers it.
- [ ] No hardcoded hex colors outside `ui/theme/Theme.kt`; Light, Dark, and AMOLED modes verified.
- [ ] No analytics, trackers, or proprietary SDKs introduced.
