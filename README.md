# Rhythm

A calm, adaptive, offline-first cadence app for Android. Track recurring chores, weekly habits, and unscheduled memory logs without streaks, guilt, accounts, or clutter.

![Platform](https://img.shields.io/badge/Android-API%2026%E2%80%9336%20(compile%2037)-1F6E4E?style=flat-square)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-56BA8C?style=flat-square)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-BOM%202026.09.00-1F6E4E?style=flat-square)
![Material 3](https://img.shields.io/badge/Material%203-Matte%20Charcoal--Green-15201C?style=flat-square)
![Room](https://img.shields.io/badge/Room-2.8.5-54665E?style=flat-square)
![DataStore](https://img.shields.io/badge/DataStore-1.2.1-54665E?style=flat-square)
![Glance](https://img.shields.io/badge/Glance-1.2.0-54665E?style=flat-square)
![NFC](https://img.shields.io/badge/NFC-rhythm%3A%2F%2Flog%2F%3Cuuid%3E-54665E?style=flat-square)
![Offline](https://img.shields.io/badge/Internet%20Permission-None-1F6E4E?style=flat-square)

---

## Screenshots

Rhythm ships with a high-contrast **Dark** (matte charcoal-green) palette and a daylight-readable **Light** counterpart, plus **System** theme support and static **Overpass** typography with tabular figures (`tnum`). Dynamic color (Material You) is intentionally disabled so state colors stay consistent across devices.

### Today & Today (scrolled)

| Dark | Light | Dark (scrolled) | Light (scrolled) |
| :---: | :---: | :---: | :---: |
| <img src="screenshots/today-dark.png" alt="Today screen in Dark mode" width="210" /> | <img src="screenshots/today-light.png" alt="Today screen in Light mode" width="210" /> | <img src="screenshots/today-scrolled-dark.png" alt="Scrolled Today screen in Dark mode showing Tiny pills and Insight card" width="210" /> | <img src="screenshots/today-scrolled-light.png" alt="Scrolled Today screen in Light mode showing Tiny pills and Insight card" width="210" /> |

### Rhythms, Week & Settings

| Screen | Dark | Light |
| :--- | :---: | :---: |
| **Rhythms**<br/>Search, filters, `RhythmStrip`, and `WeekCells` | <img src="screenshots/rhythms-dark.png" alt="Rhythms screen in Dark mode" width="230" /> | <img src="screenshots/rhythms-light.png" alt="Rhythms screen in Light mode" width="230" /> |
| **Week**<br/>Tabular Full/Tiny/Total counts and weekly quotas | <img src="screenshots/week-dark.png" alt="Week screen in Dark mode" width="230" /> | <img src="screenshots/week-light.png" alt="Week screen in Light mode" width="230" /> |
| **Settings**<br/>Theme, reduce motion, reminders, room cap, week start | <img src="screenshots/settings-dark.png" alt="Settings screen in Dark mode" width="230" /> | <img src="screenshots/settings-light.png" alt="Settings screen in Light mode" width="230" /> |

---

## Features

- **Today Room capacity (`Light` / `Normal` / `Full`)** — Cap how many rhythms appear at once: **Light** (2), **Normal** (4), or **Full** (all), with a configurable default in Settings.
- **Three rhythm types** — Interval schedules (`EVERY_N_DAYS`, with a "due soon" lead-in capped at 7 days), weekly quotas (`PER_WEEK`, counting distinct logged days with a configurable week start), and unscheduled memory logs (`JUST_LOG`).
- **RhythmStrip & WeekCells** — Clean timeline strips for interval rhythms and 7-day quota cells for weekly goals, with Overpass tabular numerals throughout.
- **Tiny wins & zero-guilt recovery** — Log `FULL` or `TINY` completions, swipe/skip for the day without writing a log, pause rhythms (`pausedFrom` / `pausedUntil` ensure paused days never count as late), and archive/restore rhythms without deleting history. Also supports backdated logs and per-log notes.
- **Learned offers** — Watches unscheduled `JUST_LOG` rhythms and gently suggests an interval when the last 3 distinct logged days show a steady rhythm (median ≥ 2 days, gaps within ±30%), at most one offer at a time with a 30-day snooze.
- **Ease-back-in reset** — After 2 or more days with no logs while at least one rhythm is drifting, Today offers to pick a few rhythms to reset and snooze the rest.
- **Starter packs** — Optional *Home reset*, *Body basics*, and *Adult admin* packs available during onboarding and from Settings.
- **NFC sticker logging (`rhythm://log/<uuid>`)** — Write NDEF URI tags from a rhythm's detail view. Tapping a sticker logs through a transparent trampoline activity (`NfcLogActivity`), vibrates, and posts a confirmation notification with an **Undo** action.
- **Glance 4×2 home widget** — Shows summary counts and up to 3 most urgent rhythms with one-tap **Done** logging directly from the home screen.
- **Quick Settings tile** — Adds a *Log a rhythm* tile (`QuickLogTileService`) that opens directly into the Quick Log sheet.
- **Calm inexact daily reminders** — Uses `AlarmManager.setWindow` (no `SCHEDULE_EXACT_ALARM` permission required), stays silent when nothing is due or late, re-arms daily for DST safety, and reschedules after boot, package updates, or time/timezone changes.
- **Safe JSON export & restore** — Export and restore rhythms, logs, and settings via `org.json` (`rhythm-backup` v1) with validation, a preview confirmation dialog before replacing data, and a safety-copy **Undo last restore** action.
- **Accessibility & motion** — Includes a **Reduce motion** toggle in Settings alongside respect for system animation preferences.

---

## Architecture & Project Structure

Rhythm splits pure scheduling logic from Android platform integrations across two Gradle modules:

```text
Rhythm/
├── core/rhythm/                  # Pure Kotlin JVM domain engine (zero Android imports)
│   └── src/main/kotlin/com/rhythm/core/
│       ├── Model.kt              # Kind, Mode, Source, RoomSize, Freshness, Rhythm, Log, TodayPlan, Offer, WeekSummary
│       └── Engine.kt             # soonFrom(), todaySummary(), learnedOffers(), weekSummary(), starterPacks()
├── app/
│   ├── schemas/                  # Exported Room database schemas (v2 with migration)
│   └── src/main/
│       ├── java/com/rhythm/app/
│       │   ├── data/             # Room entities/DAO/database, Repository, DataStore SettingsStore, JSON Backup
│       │   ├── nfc/              # Strict URI validator/writer (NfcTags) and trampoline NfcLogActivity
│       │   ├── notifications/    # ReminderScheduler, ReminderReceiver, BootReceiver
│       │   ├── tile/             # QuickLogTileService (Quick Settings launcher)
│       │   ├── widget/           # Jetpack Glance RhythmWidget & RhythmWidgetReceiver (4×2)
│       │   └── ui/
│       │       ├── theme/        # Matte charcoal-green & light tokens, Overpass typography
│       │       ├── components/   # RhythmStrip, WeekCells, RhythmCards, icons, date/time pickers
│       │       └── *Screen.kt    # Onboarding, Today, Rhythms, Week, Settings + RhythmViewModel
│       └── res/
│           ├── font/             # Static Overpass TTFs (Regular, SemiBold, ExtraBold)
│           └── xml/              # backup_rules, data_extraction_rules, rhythm_widget_info
├── screenshots/                  # Verified Dark & Light device screenshots
└── .github/workflows/ci.yml      # GitHub Actions: tests, lint, release build
```

All calendar arithmetic inside `:core:rhythm` uses local epoch days (`Int`, matching `LocalDate.toEpochDay().toInt()`) to avoid timezone and DST edge cases. Every `Log.id` is a random UUID, and database writes upsert rather than using `OnConflictStrategy.REPLACE` on `rhythms`, preventing cascading log loss on edits or archival.

---

## Tech Stack

| Component | Version |
| :--- | :--- |
| Android Gradle Plugin | `9.5.3` |
| Gradle Wrapper | `9.9.4` |
| Kotlin | `2.4.21` |
| KSP | `2.3.16` |
| Android SDK | `minSdk 26` · `targetSdk 36` · `compileSdk 37` |
| Java / Kotlin Target | `17` |
| Jetpack Compose BOM | `2026.09.00` (UI, Foundation, Material 3) |
| Activity Compose | `1.13.0` |
| Lifecycle (Compose) | `2.11.1` |
| AndroidX Core KTX | `1.20.0` |
| Room (Runtime, KTX, KSP) | `2.8.5` |
| DataStore Preferences | `1.2.1` |
| Jetpack Glance | `1.2.0` (`glance-appwidget`, `glance-material3`) |
| Unit / UI Testing | `JUnit 4.13.2`, `Robolectric 4.18.1`, `AndroidX Test Core 1.7.0`, `AndroidX Test JUnit 1.3.0`, `kotlinx-coroutines-test 1.10.2` |

---

## Getting Started

### Prerequisites

- **JDK 21** (matches [`.github/workflows/ci.yml`](.github/workflows/ci.yml)). Note: `gradle/gradle-daemon-jvm.properties` configures Gradle's daemon JVM toolchain to version `25` with Foojay download URLs if automatic toolchain provisioning is active.
- **Android SDK** with platform **API 37** (`compileSdk = 37`).
- A local `local.properties` pointing to your Android SDK (git-ignored):

```properties
sdk.dir=/path/to/Android/Sdk
```

### Build, Install & Test

```bash
# Build debug APK
./gradlew assembleDebug

# Install debug build onto a connected device or emulator
./gradlew installDebug

# Run pure domain engine tests and Android unit/Robolectric tests
./gradlew :core:rhythm:test :app:testDebugUnitTest

# Run the same check suite as CI (tests, lint, minified release build)
./gradlew :core:rhythm:test :app:testDebugUnitTest :app:lintDebug :app:assembleRelease --continue
```

> **Windows:** substitute `gradlew.bat` for `./gradlew`.

### Release Signing

`release` builds enable R8 minification (`isMinifyEnabled = true`) and resource shrinking (`isShrinkResources = true`) with [`app/proguard-rules.pro`](app/proguard-rules.pro). No keystore or signing config is committed to the repository; `./gradlew assembleRelease` produces an unsigned APK unless you configure local release signing (and `*.jks` / `*.keystore` are excluded via `.gitignore`).

---

## Privacy & Offline-First

- **No network permission** — Rhythm does not request `android.permission.INTERNET` and makes no outbound requests.
- **No account, ads, or analytics** — Everything runs locally with Room and DataStore.
- **Permissions used** — `POST_NOTIFICATIONS` (optional calm reminders & NFC Undo confirmation), `RECEIVE_BOOT_COMPLETED` (reschedule reminders after reboot), `VIBRATE` (NFC tap feedback), and `NFC` (`android.hardware.nfc` marked `required="false"`).
- **Android Backup disclosure** — `android:allowBackup="true"` is enabled with [`backup_rules.xml`](app/src/main/res/xml/backup_rules.xml) and [`data_extraction_rules.xml`](app/src/main/res/xml/data_extraction_rules.xml) covering the Room database and DataStore preferences. If Android backup is enabled on your device, your phone includes Rhythm data in it; the Settings screen states this explicitly. You can also export or restore a portable JSON file at any time.

---

## Licenses & Credits

- **Typography:** Bundles static Regular, SemiBold, and ExtraBold TTF weights of **Overpass** from [`RedHatOfficial/Overpass`](https://github.com/RedHatOfficial/Overpass) under `app/src/main/res/font/`.
- **Project License:** No `LICENSE` file is currently included in this repository.
