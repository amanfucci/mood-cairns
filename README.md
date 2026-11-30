<div align="center">

  <img src="media/ic_launcher_round_512.png" alt="Mood Cairns icon: a stacked cairn of colorful round stones topped by a smiling brown stone" height="300" width="300">
  <br>
  <img src="https://img.shields.io/github/downloads/lcdcode/mood-cairns/total?label=Downloads&style=for-the-badge&color=aac7ff&labelColor=0a305f">
  <br>
  <a href="https://f-droid.org/packages/com.lcdcode.moodcairns"><img alt="F-Droid" src="https://f-droid.org/badge/get-it-on.png" height="80"/></a>
  <a href="https://github.com/lcdcode/mood-cairns/releases"><img alt="GitHub" src="https://user-images.githubusercontent.com/69304392/148696068-0cfea65d-b18f-4685-82b5-329a330b1c0d.png" height="80"/></a>

</div>

# Mood Cairns Assessment

An offline Android fork of [Mood Cairns](https://github.com/lcdcode/mood-cairns). It uses the English Internal State Scale (ISS v2) for self-monitoring and keeps questionnaire sessions separate from the upstream manual mood scales and journal.

- Open **Today → Start assessment**, enable the English ISS in the library, then answer its 15 scored items about the past 24 hours. Save a draft or explicitly submit it. Partial submissions display any missing scores.
- View four ISS scores, review answers and track changes under **History** and **Analytics**. Extra assessments are allowed and can cover overlapping 24-hour windows.
- Turn on reminders or ISS-derived patterns under **Settings**. Both are optional. Pattern display is for bipolar symptom self-monitoring. See the [instrument evidence and limitations](docs/instruments.md).
- Edit a schedule in **Settings** to disable it temporarily or delete it. Either action removes its prompts from Today and keeps saved drafts and assessments.
- Find the prior manual entry, charts, tags and journal under **Settings → Legacy mood tools**.
- Open **Encrypted backup and restore** to protect or transfer data. Questionnaire-only merge is also available for backups from this fork. Plaintext study exports require the existing plaintext export setting and an explicit file-picker action.

The additional clinical or research forms listed in the library remain unavailable pending source and rights review. Local JSON packs are limited to experimental instruments with a `local.` ID and no clinical classifier. See the [implementation audit](docs/implementation-audit.md) for behavior and test coverage.

## Notes about SDK and Methodology

This project was built targeting Android SDK 34 as it was developed as a proof of concept to *write, compile, and install all on-device using Termux.* I wanted the challenge of a self-contained mobile development platform.

Termux aapt2 version does not yet support SDK 35 but this is a work in progress.

## AI declaration

The upstream AI disclosure is recorded in [AI-DECLARATION.md](AI-DECLARATION.md). Codex assisted with the questionnaire changes.

## What it does

- **Custom scales.** Five built-in scales (Happiness, Anxiety, Stress, Boredom,
  Pain), each numeric and color-tagged. Add your own; archive the ones you
  don't want.
- **Prompt windows.** Define time-of-day windows (e.g. morning 08:00–12:00,
  evening 18:00–20:00). The app fires one notification per window per day at
  a randomized time inside it. Tap the notification to jump straight to the
  log entry screen.
- **History and charts.** Browse past entries, see per-scale trends over time.
- **Encrypted backups.** Manual export writes an AES-GCM-encrypted JSON file
  to `Documents/MoodCairns/`. The encryption key is derived from a backup
  passphrase you choose (minimum 8 characters) with PBKDF2-HMAC-SHA256 (600k
  iterations) and a fresh per-backup salt embedded in the envelope, so any
  install — including a fresh one — can decrypt with the same passphrase.
  Backups from older versions, which were encrypted with the app PIN, still
  import — just enter that PIN as the passphrase. Drop a file manager or
  Syncthing on that folder if you want off-device copies.
- **PIN + biometric lock.** PIN-gated app entry, with optional biometric
  unlock. The PIN is hashed (PBKDF2, 600k iterations) before being stored, and
  the database key is wrapped under a key derived from it. Biometric unlock uses
  a hardware-backed Android Keystore key that requires a strong (Class 3)
  biometric for every unlock.

## Privacy contract

The app declares **no network permissions**. Without `INTERNET` the process
literally cannot open a socket — phone-home is impossible regardless of what
any included library tries to do. The build enforces this:

```
./gradlew :app:verifyNoNetworkDebug
```

fails if any merged-manifest permission ever names `INTERNET`,
`ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_NETWORK_STATE`, or
`CHANGE_WIFI_STATE`. This task is wired into every `assemble*` build.

If you want backups synced off-device, point Syncthing (or any file manager
that can sync a folder) at `Documents/MoodCairns/`.

## Translations

Mood Cairns is ready for translation: every on-screen string, including the names
of the built-in scales and tags, comes from Android string resources, and dates,
times, and numbers follow each language's conventions. The language can be set in
Settings → Language, or on first launch, independently of the phone's language.

In addition to English, the app currently ships in German, Polish, Russian, Spanish, Swedish, and Ukrainian.
Translations are welcome as pull requests; [TRANSLATING.md](TRANSLATING.md) explains how, 
and partial translations are fine.

## Contact

The best way to get in touch with me for issues, feature requests, etc. is right here on github.
Just open an issue and I will usually respond within 3 business days.

## Tech stack

- Kotlin + Jetpack Compose, Material 3
- Hilt for DI, Room for storage, WorkManager for the daily rollover task,
  AlarmManager for the actual prompt fires (WorkManager's delayed work isn't
  reliable enough under Doze)
- Vico for charts
- commonmark-java for parsing journal Markdown (rendered by the app's own Compose code)
- AndroidX Security Crypto (`EncryptedSharedPreferences`) for PIN material
- `kotlinx.serialization` for the backup JSON envelope

## Building for yourself

### Requirements

- JDK 21
- Android SDK platform 34 and build-tools 34.0.0
- Gradle 8.10+ (the wrapper handles this)

### Configure the SDK

Create `local.properties` in the repo root pointing at your Android SDK:

```
sdk.dir=/path/to/your/android-sdk
```

### Build and verify

```sh
./gradlew :app:compileDebugKotlin :app:testDebugUnitTest :app:lintDebug
./gradlew :app:verifyNoNetworkDebug :app:assembleDebug
./gradlew :app:connectedDebugAndroidTest  # requires a running emulator or device
```

The debug APK is written under `app/build/outputs/apk/debug/` and the [Android debug APK workflow](.github/workflows/android-apk.yml) publishes it as a build artifact. Local builds use the standard debug signing certificate for that workstation. Use a stable signing certificate for installs you intend to update over time.

Install with `adb install -r path/to/debug.apk` or open the APK on your device. The fork uses `io.github.amanfucci.moodcairns` and can be installed alongside upstream Mood Cairns. For migration, create an encrypted backup in the old app and restore it from the fork's backup screen. Keep the old app and backup until you have checked your entries and tags. Journal backups are separate. Device-bound PIN and biometric credentials are configured separately in the fork. Older mood backups encrypted with a PIN can be opened with that PIN.

## Project layout

```
app/src/main/java/com/lcdcode/moodcairns/
  MainActivity.kt              # Compose host, handles deep-link from notifications
  MoodApp.kt                   # hilt integration / notif setup
  backup/                      # Encrypted JSON export/import
  data/                        # Room entities, DAOs, repositories
  notifications/               # PromptAlarmReceiver + channels
  receivers/                   # boot receiver
  security/                    # PIN hashing, lock state, db key crypto
  ui/                          # Compose screens (entry, history, charts, settings, backup, lock)
  widget/                      # Home-screen "Log mood" widget
  work/                        # PromptScheduler + DailyScheduleWorker
```

## Upstream legacy screens

<div align="center">

  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" alt="Mood Cairns screenshot 1 - Entry screen with Mood scales" width="400">
  <br>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" alt="Mood Cairns screenshot 2 - Top of Charts screen with chart type selectors" width="400">
  <br>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" alt="Mood Cairns screenshot 3 - Scrolled-down Charts screen showing chart key" width="400">
  <br>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" alt="Mood Cairns screenshot 4 - Bottom of Entry screen showing Tags" width="400">
  <br>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" alt="Mood Cairns screenshot 5 - History screen showing latest entries" width="400">
  <br>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" alt="Mood Cairns screenshot 6 - Tags edit screen with reordering handles" width="400">
  <br>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/7.png" alt="Mood Cairns screenshot 7 - Main menu screen" width="400">
  <br>

</div>

## License

Copyright (C) 2026 lcdcode

Mood Cairns is free software: you can redistribute it and/or modify it under the terms 
of the GNU General Public License as published by the Free Software Foundation, either 
version 3 of the License, or (at your option) any later version. It is distributed 
WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or 
FITNESS FOR A PARTICULAR PURPOSE.

See LICENSE for details.

Bundled third-party components and their licenses are listed in
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md), which is also shown in the app under
About > Open-source licenses.
