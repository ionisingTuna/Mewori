<p align="center">
  <img src="docs/assets/mewori_logo.png" alt="Mewori Logo" width="160" />
</p>

<h1 align="center">Mewori</h1>

<p align="center">
  <a href="README.md">English</a> · <a href="README.tr.md">Türkçe</a> · <strong>Deutsch</strong>
</p>

<p align="center">
  <a href="https://github.com/tempestian/Mewori/releases/latest"><img src="https://img.shields.io/github/v/release/tempestian/Mewori?style=flat-square&color=D67A95&label=Release" alt="Aktuelle Version" /></a>
  <a href="https://github.com/tempestian/Mewori/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/tempestian/Mewori/ci.yml?branch=main&style=flat-square&label=Android%20CI" alt="Android CI" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/Lizenz-Apache%202.0-7CB69D?style=flat-square" alt="Apache 2.0 Lizenz" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026–36)-7BA9D9?style=flat-square" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Sprachen-EN%20%C2%B7%20TR%20%C2%B7%20DE-9C89C9?style=flat-square" alt="Sprachen: EN, TR, DE" />
</p>

<p align="center">
  Ein lokaler Android-<strong>Tagesplaner, Erinnerungs-Manager und persönliches Erinnerungstagebuch</strong> im warmen Material-3-Design.<br />
  Keine Konten, keine Werbung, keine Cloud, kein Tracking — alle Pläne, Erinnerungen, Alarme und Erinnerungen bleiben ausschließlich auf deinem Gerät.
</p>

<p align="center">
  <a href="https://github.com/tempestian/Mewori/releases/latest">APK herunterladen</a> ·
  <a href="https://tempestian.com/mewori">Website</a> ·
  <a href="https://github.com/tempestian/Mewori/issues">Fehler melden</a> ·
  <a href="https://github.com/tempestian/Mewori/discussions">Diskussionen</a>
</p>

---

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/de/01_calendar.png" alt="Kalender" width="250" /><br /><sub><b>Kalender</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/de/02_daily_planner.png" alt="Tagesplaner" width="250" /><br /><sub><b>Tagesplaner</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/de/03_diary_entry.png" alt="Erinnerungstagebuch" width="250" /><br /><sub><b>Erinnerungstagebuch</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/de/04_planned_upcoming.png" alt="Geplant und Erinnerungen" width="250" /><br /><sub><b>Geplant &amp; Erinnerungen</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/de/05_sticker_picker.png" alt="Sticker-Pakete" width="250" /><br /><sub><b>7 Pakete · 140 Sticker</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/de/06_amoled_dark.png" alt="AMOLED-Dunkelmodus" width="250" /><br /><sub><b>AMOLED-Dunkelmodus</b></sub></td>
  </tr>
</table>

## Funktionen

- **Synchronisierter Planer & Erinnerungs-Motor:** **Kalender**, **Tagesplaner**, **Geplant-Übersicht** und **Startbildschirm-Widgets** bleiben mit drei klaren Typen stets synchron:
  - **Aufgaben:** Immer abhakbar (`✓`), mit exakten Alarmen (`setAlarmClock`), Vollbild-Alarmen, eigenem Standard- oder Einzel-Alarmton (Systemklingelton oder lokale Audiodatei) und flexiblen Wiederholungsregeln (täglich, werktags, am Wochenende, wöchentliche Wunschtage, monatlich, jährlich) inkl. tagesgenauem Abhaken.
  - **Erinnerungen:** Ideal für Miete, Rechnungen, Termine und Routinen — optional mit Kontrollkästchen abhakbar oder als reine Alarm-Erinnerung mit automatischer Neuplanung und Alarmverlauf.
  - **Besondere Tage & Zyklus-Tracking:** Geburtstage, Jahrestage und Meilensteine mit Countdown (*„in X Tagen“*) und Vorab-Erinnerung sowie optionalem Zyklus-Tracker mit Phasenprognose.
- **Zwei eigenständige, mehrseitige Bücher:**
  - **Tagesplaner:** Mehrseitige Tagesansicht mit linierten, gepunkteten, karierten, Lavendel- und Sakura-Vorlagen, zeilengenauem Schreiben, Zeichenfläche (Stift, Bleistift, Textmarker, Pixel- & Strich-Radierer, Rückgängig/Wiederholen), Sprachnotizen, Polaroid-Medien mit Schnellvorschau (gedrückt halten), optionalen Link-Vorschauen und 3D-Umblättern oder vertikalem Scrollen.
  - **Erinnerungstagebuch:** Ruhiger chronologischer Feed mit 6 Stimmungen, Stimmungsfilter, *An diesem Tag*-Rückblicken, mehrseitigen Tagebucheinträgen, liniertem/gepunktetem/schlichtem Papier, Stickern, Medien- & Sprachanhängen sowie **bidirektionalen Verknüpfungen (Backlinks)** zwischen zusammengehörigen Tagen.
- **Kalendersysteme & Zeitformat:** Wechsel zwischen **Gregorianischem**, **Sonnen-Hidschri- (Dschalali)** und **Mond-Hidschri-Kalender**, frei wählbarem Wochenbeginn (Montag/Sonntag) und 12- oder 24-Stunden-Anzeige.
- **7 Sticker-Pakete · 140 eigene Vektor-Sticker:** Dekoriere Tagesplaner und Tagebuch mit 140 gestochen scharfen Vektor-Stickern für helles und AMOLED-dunkles Papier (*Mewori-Katzen, Erinnerungen, Planer & Washi, Saisonal & Sakura, Café & Tassen, Keks-Freunde, Kuchen-Gesichter*) — inkl. Ziehen, Skalieren, Drehen, Spiegeln, zuletzt genutzten Stickern und Bearbeitungssperre.
- **Themes, Papierfarben, Icons & Widgets:** Wahl zwischen **Klassischem Notizbuchpapier** (Standard) oder **Theme-angepasstem Papier** in 7 handgefertigten Farbpaletten + Android-12+-Dynamikfarben (Hell, Dunkel, reines AMOLED-Schwarz), wählbarer Eckenkatze, 14 adaptiven App-Icons sowie 4 passenden Widgets (**Heute**, **Geplant**, **Tagebuch & Wochenstimmung**, **Zyklus-Tracker**).
- **Datenschutz, Suche & geprüfte Backups:** Sofortsuche über Aufgaben, Erinnerungen, Tagebucheinträge, Medienbeschreibungen, Sprachnotizen und `#Tags`; optionale Biometrie-/PIN-Sperre mit Screenshot-Schutz in der App-Übersicht; lokale Speicher-/Cache-Verwaltung; lokale `.mewori`-Sicherung mit SHA-256-Prüfung, optionaler **AES-256-GCM**-Verschlüsselung (600.000 PBKDF2-Iterationen), **Auto-Backup-Sync-Ordner** und Downgrade-Schutz (rückwärtskompatibel zu `.zip`).
- **Mehrsprachig:** Vollständige Unterstützung für **Deutsch**, **Englisch** und **Türkisch**.

## Installation

Lade die aktuelle signierte APK von [GitHub Releases](https://github.com/tempestian/Mewori/releases/latest) herunter und installiere sie direkt auf Android 8.0 oder neuer. Offizielle Releases sind dauerhaft mit demselben Release-Schlüssel signiert, sodass Updates direkt ohne Deinstallation eingespielt werden können.

## Technische Details

- **Paketname (`applicationId`):** `com.tempestian.mewori`
- **Stack:** Kotlin, Jetpack Compose, Material 3, Hilt, Room (`v18`), DataStore, Coroutines/Flow — 100 % quelloffene AndroidX-Bibliotheken, keine proprietären SDKs oder Tracker.
- **Kompatibilität:** Android 8.0+ (`minSdk 26`, `targetSdk 36`).
- **Architektur:** Siehe [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Build

### Voraussetzungen

Mewori nutzt eine aktuelle Android-Toolchain — lokale Build-Fehler entstehen meist durch ein veraltetes JDK, fehlendes SDK 36 oder eine zu alte Gradle-/IDE-Version:

- **JDK 17** (z. B. Eclipse Temurin 17) — `JAVA_HOME` muss auf JDK 17 zeigen.
- **Android SDK Platform 36** & **Build-Tools 36** (`compileSdk 36`, `targetSdk 36`) — `ANDROID_HOME` setzen oder eine lokale `local.properties` mit `sdk.dir=/pfad/zum/Android/Sdk` anlegen.
- **Gradle Wrapper (`./gradlew`):** Immer das mitgelieferte `./gradlew` verwenden (`Gradle 9.6.0`, `AGP 9.5.3`, `Kotlin 2.4.10`, `KSP 2.3.12`) statt einer systemweiten Gradle-Version. Für Android Studio wird eine Version mit AGP-`9.5+`-Unterstützung benötigt.

### Befehle

Debug-APK erstellen:

```bash
./gradlew assembleDebug
```

Unit-Tests und Lint ausführen:

```bash
./gradlew testDebugUnitTest lintDebug
```

Unsignierte, F-Droid-kompatible Release-APK erstellen (`dependenciesInfo` und `vcsInfo` sind für reproduzierbare Builds deaktiviert):

```bash
./gradlew assembleRelease -PmeworiVersionName=0.6.1 -PmeworiVersionCode=31
```

> **Hinweis zu Reproducible Builds & SHA-256:** Lokale Dateien wie `local.properties` fließen nicht in die APK ein. Da offizielle GitHub-Release-APKs mit dem privaten Release-Schlüssel signiert sind, unterscheidet sich deren Roh-SHA-256 von unsignierten lokalen Builds; zur Bit-für-Bit-Prüfung können unsignierte Builds direkt verglichen oder die Release-Signatur mittels `apksigcopier` (wie bei F-Droid Reproducible Builds) auf den eigenen Build übertragen werden.

Zum Veröffentlichen einer signierten APK über GitHub Releases starte **Actions → Build & Publish APK Release → Run workflow** manuell mit `version_name` und `version_code`.

## Mitwirken, Datenschutz & Sicherheit

- **Mitwirken:** Lies vor einem Pull Request bitte [CONTRIBUTING.md](CONTRIBUTING.md).
- **Datenschutzerklärung:** Siehe [PRIVACY_POLICY.md](PRIVACY_POLICY.md).
- **Sicherheitshinweise:** Melde Sicherheitslücken vertraulich gemäß [SECURITY.md](SECURITY.md).

## Danksagungen

- Besonderer Dank an **[mkkurisu](https://github.com/mkkurisu)** für Fehlerberichte und hilfreiche Verbesserungsvorschläge.
- Besonderer Dank an **Elif ❤️** für kreative Ideen und Vorschläge zu den Sticker-Paketen.

## Lizenz

Apache License 2.0 — siehe [LICENSE](LICENSE).
