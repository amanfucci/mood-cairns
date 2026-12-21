<div align="center">
  <img src="media/mood-fieldnotes-icon.svg" alt="Mood Fieldnotes notebook icon" width="128" height="128">
</div>

# Mood Fieldnotes

**Mood Fieldnotes is an offline Android fork of [Mood Cairns](https://github.com/lcdcode/mood-cairns).** It uses questionnaire-based self-monitoring and a structured ABC Journal for reflecting on thoughts and emotions. The fork was previously called Mood Cairns Assessment and is maintained on [`main`](https://github.com/amanfucci/mood-cairns/tree/main). Its Android application ID is `io.github.amanfucci.moodcairns`, so it can be installed alongside the original app. [Compare the upstream baseline and the fork](https://github.com/amanfucci/mood-cairns/compare/9f9e439...main)

[Versioned GitHub releases](https://github.com/amanfucci/mood-cairns/releases) · [Android APK build and test runs](https://github.com/amanfucci/mood-cairns/actions/workflows/android-apk.yml)

## Screenshots from Mood Cairns Assessment

These screenshots show the earlier fork before the rebrand and use sample data.

| Today | Questionnaire | Assessment result |
| :---: | :---: | :---: |
| <a href="media/screenshots/today.png"><img src="media/screenshots/today.png" alt="Today tab with a planned assessment and a Start assessment button" width="240"></a> | <a href="media/screenshots/questionnaire.png"><img src="media/screenshots/questionnaire.png" alt="Internal State Scale item with its recall period and response choices" width="240"></a> | <a href="media/screenshots/assessment-result.png"><img src="media/screenshots/assessment-result.png" alt="Submitted Internal State Scale assessment showing subscale scores and their interpretation" width="240"></a> |

| Questionnaire schedule | ABC Journal entry | ABC Journal reflection |
| :---: | :---: | :---: |
| <a href="media/screenshots/schedule.png"><img src="media/screenshots/schedule.png" alt="Questionnaire schedule editor with local start and end times, random prompting, and days of the week" width="240"></a> | <a href="media/screenshots/abc-entry.png"><img src="media/screenshots/abc-entry.png" alt="ABC Journal editor with sample activating event and automatic thought" width="240"></a> | <a href="media/screenshots/abc-reflection.png"><img src="media/screenshots/abc-reflection.png" alt="ABC Journal thought and emotion link and Confutation fields" width="240"></a> |

## What changed from upstream

| Area | Behavior in this fork |
| --- | --- |
| **Main experience** | Launches on **Today** with questionnaire sessions. **History** and **Analytics** show assessments and their scores. |
| **Questionnaire engine** | Supports reviewed bundled instruments and optional experimental local JSON packs. Saved sessions keep the definition and scoring version used at the time. |
| **Reminders** | Uses questionnaire-specific schedules with selected days, time windows, optional notifications, and quiet hours. You can disable or delete a schedule and keep the assessments already saved. |
| **ABC Journal** | Adds a dedicated tab for recording a situation, an automatic thought, emotions, and what you did or wanted to do. Each reflection can be reopened, edited, or deleted. |
| **Legacy mood tools** | Retires manual mood entry, custom scale editing, manual mood charts, and legacy reminder scheduling. Earlier manual mood records are retained for backup and export compatibility. |
| **Shared features** | Keeps the separate daily Markdown journal, tags, language settings, optional PIN and biometric unlock, and encrypted backups. |
| **Build and distribution** | Uses a separate Android app ID. The fork’s GitHub Actions workflow builds and tests a debug APK. |

## Using the app

### Questionnaire assessments

1. Open **Today → Start assessment** and enable a questionnaire in the library.
2. Answer the items and review your responses. You can save a draft and return later. If you choose to submit a partial assessment, scores that depend on unanswered items are shown as unavailable.
3. Open **History** to revisit sessions, or **Analytics** to see scores by date and version. Submitted answers can be revised with revision tracking. Optional notes and tags can add context to a session.

The included English **Internal State Scale (ISS v2)** asks about the preceding 24 hours and reports **Activation**, **Well-being**, **Perceived conflict**, and **Depression index**. ISS-derived pattern display is optional and intended for bipolar symptom self-monitoring. The scores and patterns have clinical interpretation limits. [Instrument versions, scoring, and evidence](docs/instruments.md)

### Schedules and notifications

Open **Settings** to add or edit a questionnaire schedule. Choose days, a start and end time, and whether to prompt at the start or at a random time inside the window. First enabling the ISS creates a daily **19:00–23:00** window in local time. Notification delivery is optional and can be delayed by Android while the device is idle. [Scheduling implementation](docs/implementation-audit.md)

To remove a schedule from **Today**, open it in **Settings** and choose **Delete schedule**. Disabling it temporarily also hides its prompts. Saved drafts and submitted assessments remain accessible.

### Local questionnaire packs

Open **Today → Start assessment → Import a local JSON questionnaire**, choose your file, and enable the imported instrument. Local packs use an ID beginning with `local.` and are marked **experimental**. The app runs declarative scoring rules and keeps clinical classifiers unavailable for local imports. Catalog entries with pending evidence or rights review remain unavailable as bundled instruments. [Schema and validation](app/src/main/java/com/lcdcode/moodcairns/questionnaire/Instrument.kt) · [Catalog status](docs/instruments.md)

### ABC Journal

Open **ABC Journal → New ABC entry**. Record the **activating event**, the **belief or automatic thought**, and the **consequences and emotions**. Choose several emotion labels when they fit, add your own label if needed, and describe the action or urge you noticed. The journal shows your thought alongside the emotions you selected so you can explore how they relate.

Use **Confutation** to record evidence that supports the thought, evidence that challenges it, and a more balanced response. Sections can be left blank. You can write several entries per day. You decide how to interpret the connections you record. [ABC Journal guide and research sources](docs/abc-journal.md)

## Privacy, backups, and migration

The app works offline. Its merged Android manifest excludes network permissions, and a Gradle check enforces that rule. Questionnaire responses and ABC entries are held in a local SQLCipher database. Android system backups are disabled. App-level PIN and biometric settings are available under **Settings → Privacy, lock and language**. [Manifest](app/src/main/AndroidManifest.xml) · [App security model](SECURITY.md)

| Transfer option | What it covers |
| --- | --- |
| **Full encrypted backup** | Includes questionnaire data, ABC entries, and any retained legacy mood data. A current-format restore replaces those records with the contents of the backup. Older backup formats preserve local ABC entries. |
| **Questionnaire backup merge** | Merges questionnaire records and prompts you to resolve differing records with matching IDs. It keeps local configuration and other data. |
| **Daily Markdown journal backup** | Backs up the separate daily journal. Restore it through its own journal backup controls. |
| **Plaintext exports** | Questionnaire CSV and JSON research exports and legacy mood CSV are available after enabling plaintext exports. These files contain sensitive data. Use the encrypted backup for restore. |

To move data from the original app, export an encrypted backup there and import it under **Settings → Encrypted backup and restore** in the fork. Transfer the daily Markdown journal separately if you use it, and configure the fork’s app lock on the new installation. Legacy manual records remain retrievable through encrypted backup or the opt-in mood CSV export. [Storage and upgrade behavior](docs/abc-journal.md#storage-and-upgrade-behavior)

Encrypted exports are written to `Documents/MoodCairns/`. The full backup uses AES-GCM with a key derived from the chosen backup passphrase and a fresh salt. For backups made by older versions using the app PIN, enter the PIN that was used when the backup was created.

## Install and build

[GitHub releases](https://github.com/amanfucci/mood-cairns/releases) provide versioned downloads, including earlier builds named Mood Cairns Assessment. The new name uses the same fork application ID, backup formats and `Documents/MoodCairns/` folder. The Actions build produces a **debug APK** for Android 10 (API 29) or later. Open the APK on your device or install it using `adb install -r path/to/debug.apk`. Android requires matching app signatures for an in-place update. Debug APKs built on different runners can use different keys. Export both your encrypted data backup and any separate daily journal backup before replacing an installation signed with a different key. [Android app signing](https://developer.android.com/studio/publish/app-signing)

The questionnaire and ABC Journal implementation is maintained on `main`. To build the fork locally, check out `main` or the desired release tag and use **JDK 21**, Android SDK **platform 34**, **build-tools 34.0.0**, and the included Gradle wrapper. Point `ANDROID_HOME` at the SDK or set `sdk.dir` in a local `local.properties`.

```sh
./gradlew :app:compileDebugKotlin :app:testDebugUnitTest :app:lintDebug
./gradlew :app:verifyNoNetworkDebug :app:assembleDebug
./gradlew :app:connectedDebugAndroidTest
```

The connected tests require an Android device or emulator. The APK is written to `app/build/outputs/apk/debug/`. The [Android APK workflow](.github/workflows/android-apk.yml) publishes the debug APK and the test and lint reports. The [verified feature build](https://github.com/amanfucci/mood-cairns/actions/runs/46525994279) passed 596 JVM tests and 5 Android 14 emulator tests.

## AI use

This fork was developed with **OpenAI Codex** assistance. Codex helped apply the maintainer’s chosen Mood Fieldnotes name and design its notebook icon. It also helped design and implement the questionnaire workflow and ABC Journal, research instrument sources and scoring rules, write database migrations and automated tests, set up APK CI, and draft documentation. The fork maintainer supplied the requirements and directed feature and scope changes. Questionnaire scoring runs fixed rules on the device. Journal reflections are written by the user. [Upstream AI disclosure](AI-DECLARATION.md)

## Project and credits

The original Mood Cairns project supplies the Android foundation, including local storage, app locking, backup infrastructure, tags, and the daily Markdown journal. This fork uses Kotlin, Jetpack Compose, Room and SQLCipher, WorkManager and AlarmManager, and Kotlin serialization. [Upstream project](https://github.com/lcdcode/mood-cairns) · [Implementation audit](docs/implementation-audit.md)

The interface inherits translations in German, Polish, Russian, Spanish, Swedish, and Ukrainian. New fork strings can fall back to English. Questionnaire languages are listed separately in the instrument catalog. [Translation guide](TRANSLATING.md)

Report fork-specific issues in [this repository’s issue tracker](https://github.com/amanfucci/mood-cairns/issues). The app is distributed under the **GNU General Public License, version 3 or later**. Questionnaire sources and permissions are documented separately. [License](LICENSE) · [Third-party notices](THIRD_PARTY_NOTICES.md) · [Instrument rights](docs/instruments.md)
