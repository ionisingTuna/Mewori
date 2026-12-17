<p align="center">
  <img src="docs/assets/mewori_logo.png" alt="Mewori Logo" width="160" />
</p>

<h1 align="center">Mewori</h1>

<p align="center">
  <a href="README.md">English</a> · <a href="README.tr.md">Türkçe</a> · <strong>Deutsch</strong>
</p>

<p align="center">
  Ein lokaler Android-<strong>Tagesplaner, Erinnerungs-Manager und persönliches Erinnerungstagebuch</strong> im warmen Material-3-Design.<br />
  Keine Konten, keine Werbung, keine Cloud, kein Tracking — alle Pläne, Erinnerungen, Alarme und Erinnerungen bleiben ausschließlich auf deinem Gerät.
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
  - **Aufgaben:** Immer abhakbar (`✓`), mit exakten Alarmen (`setAlarmClock`), Vollbild-Alarmen und flexiblen Wiederholungsregeln (täglich, werktags, am Wochenende, wöchentliche Wunschtage, monatlich, jährlich) inkl. tagesgenauem Abhaken.
  - **Erinnerungen:** Ideal für Miete, Rechnungen, Termine und Routinen — optional mit Kontrollkästchen abhakbar oder als reine Alarm-Erinnerung mit automatischer Neuplanung.
  - **Besondere Tage & Zyklus-Tracking:** Geburtstage, Jahrestage und Meilensteine mit Countdown (*„in X Tagen“*) und Vorab-Erinnerung sowie optionalem Zyklus-Tracker mit Phasenprognose.
- **Zwei eigenständige Bücher:**
  - **Tagesplaner:** Mehrseitige Tagesansicht mit linierten, gepunkteten, karierten, Lavendel- und Sakura-Vorlagen, zeilengenauem Schreiben, Zeichenfläche (Stift, Bleistift, Textmarker, Radierer, Rückgängig/Wiederholen), Sprachnotizen, Polaroid-Medien und 3D-Umblättern oder vertikalem Scrollen.
  - **Erinnerungstagebuch:** Ruhiger chronologischer Feed mit 6 Stimmungen, Stimmungsfilter, liniertem/gepunktetem/schlichtem Tagebuchpapier, Medienanhängen und **bidirektionalen Verknüpfungen (Backlinks)** zwischen zusammengehörigen Tagen.
- **7 Sticker-Pakete · 140 eigene Vektor-Sticker:** Dekoriere Tagesplaner und Tagebuch mit 140 gestochen scharfen Vektor-Stickern für helles und AMOLED-dunkles Papier (*Mewori-Katzen, Erinnerungen, Planer & Washi, Saisonal & Sakura, Café & Tassen, Keks-Freunde, Kuchen-Gesichter*) — inkl. Ziehen, Skalieren, Drehen, Spiegeln und Sperrmodus.
- **Themes, Papierfarben & Widgets:** Wahl zwischen **Klassischem Notizbuchpapier** (Standard) oder **Theme-angepasstem Papier** in 7 handgefertigten Farbpaletten + Android-12+-Dynamikfarben (Hell, Dunkel, reines AMOLED-Schwarz) sowie 4 passenden Widgets (**Heute**, **Geplant**, **Tagebuch & Wochenstimmung**, **Zyklus-Tracker**).
- **Datenschutz, Suche & geprüfte Backups:** Sofortsuche über Aufgaben, Erinnerungen, Tagebucheinträge, Medienbeschreibungen, Sprachnotizen und `#Tags`; optionale Biometrie-/PIN-Sperre; lokale Speicher-/Cache-Verwaltung; lokale `.mewori`-Sicherung mit SHA-256-Prüfung und optionaler AES-256-GCM-Verschlüsselung (rückwärtskompatibel zu `.zip`).
- **Mehrsprachig:** Vollständige Unterstützung für **Deutsch**, **Englisch** und **Türkisch**.

## Technische Details

- **Paketname (`applicationId`):** `com.tempestian.mewori`
- **Stack:** Kotlin, Jetpack Compose, Material 3, Hilt, Room (`v17`), DataStore, Coroutines/Flow — 100 % quelloffene AndroidX-Bibliotheken, keine proprietären SDKs oder Tracker.
- **Kompatibilität:** Android 8.0+ (`minSdk 26`, `targetSdk 36`).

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

Unit-Tests ausführen:

```bash
./gradlew testDebugUnitTest
```

Unsignierte, F-Droid-kompatible Release-APK erstellen (`dependenciesInfo` und `vcsInfo` sind für reproduzierbare Builds deaktiviert):

```bash
./gradlew assembleRelease -PmeworiVersionName=0.6.1 -PmeworiVersionCode=31
```

> **Hinweis zu Reproducible Builds & SHA-256:** Lokale Dateien wie `local.properties` fließen nicht in die APK ein. Da offizielle GitHub-Release-APKs mit dem privaten Release-Schlüssel signiert sind, unterscheidet sich deren Roh-SHA-256 von unsignierten lokalen Builds; zur Bit-für-Bit-Prüfung können unsignierte Builds direkt verglichen oder die Release-Signatur mittels `apksigcopier` (wie bei F-Droid Reproducible Builds) auf den eigenen Build übertragen werden.

Zum Veröffentlichen einer signierten APK über GitHub Releases starte **Actions → Build & Publish APK Release → Run workflow** manuell mit `version_name` und `version_code`.

## Danksagungen

- Besonderer Dank an **[mkkurisu](https://github.com/mkkurisu)** für Fehlerberichte und hilfreiche Verbesserungsvorschläge.
- Besonderer Dank an **Elif ❤️** für kreative Ideen und Vorschläge zu den Sticker-Paketen.

## Lizenz

Apache 2.0 — siehe [LICENSE](LICENSE).
