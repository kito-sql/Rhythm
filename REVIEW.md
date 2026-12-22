# Rhythm Product Plan — Critical Review (`REVIEW.md`)

Source reviewed: `C:\Users\kito\Downloads\Rhythm product plan(1).html` (Product plan v2).

This document settles ambiguities, edge cases, and exact math before Stage 2 implementation so `:core:rhythm`, `:app/data`, NFC, notifications, Glance widget, and Compose screens never disagree.

---

## 1. Exact Math Clarifications

### 1.1 `soonFrom(everyDays)` and `EVERY_N_DAYS` states
Plan formula (from embedded JS):
```kotlin
fun soonFrom(everyDays: Int): Int {
    val n = everyDays.coerceAtLeast(1)
    return (n - maxOf(1, (n * 0.2).roundToInt())).coerceAtLeast(0)
}
```
Notice how the HTML mock-up defines thresholds when `e = daysSinceLast`:
- `e < soonFrom(n)` -> `FRESH`
- `soonFrom(n) <= e < n` -> `DUE_SOON`
- `e == n` -> `DUE_TODAY`
- `e > n` -> `DRIFTING`

**Edge cases to handle in `Engine.kt`:**
- `n = 1`: `soonFrom(1) = 0`. A rhythm logged today (`e = 0`) would immediately be `DUE_SOON`! **Recommendation:** enforce `everyDays >= 2` in add/edit UI (matching the simulator slider `min="2"`), and if `n <= 1`, treat `e == 0` as `FRESH`.
- `n = 2`: `max(1, round(0.4)) = 1`, `soonFrom = 1` (`0` Fresh, `1` Due soon, `2` Due today, `3+` Drifting).
- `n = 3`: `max(1, round(0.6)) = 1`, `soonFrom = 2`.
- `n = 5`: `max(1, round(1.0)) = 1`, `soonFrom = 4`.
- `n = 14`: `max(1, round(2.8)) = 3`, `soonFrom = 11`.
- `n = 30`: `max(1, round(6.0)) = 6`, `soonFrom = 24`.
- **Rounding parity:** JS `Math.round(x)` and Kotlin `Double.roundToInt()` both round positive `.5` toward `+∞`.
- **HTML simulator quirk:** The simulator renders the orange bar width as `n - soonFrom + 1` (covering both `DUE_SOON` and `DUE_TODAY`). Keep that mapping consistent in the header meter bar (`dueSoonCount` = `DUE_SOON` + `DUE_TODAY`).

### 1.2 `PER_WEEK` quota math + `weekStart`
- Week window: `[weekStartDay, weekStartDay + 6]` where `weekStartDay` is the most recent day `<= today` matching `weekStart` (`DayOfWeek.MONDAY` or locale default).
- `doneCount`: count of **distinct** epoch days in `[weekStartDay, today]` with at least one log for that rhythm (`FULL` or `TINY`). Logging twice on the same day still counts as `1`.
- `remaining = (target - doneCount).coerceAtLeast(0)`.
- `daysLeft` (**inclusive of today**): `7 - todayWeekIndex` (range `1..7`). Example: on the last day of the week (`todayWeekIndex = 6`), `daysLeft = 1`.
- State rules (from plan):
  - `doneCount >= target` -> `DONE`
  - `remaining > daysLeft` -> `DRIFTING` (mathematically impossible to finish within remaining days)
  - `remaining == daysLeft` -> `DUE_TODAY` (must do one today to hit target)
  - `0 < remaining < daysLeft` -> `ON_TRACK`
- **Edge cases:**
  - `perWeek` clamped to `1..7` in UI/validation.
  - On `Week` tab, `weekDaysDone` has length 7 ordered from `weekStart` (`0`) to end-of-week (`6`).

### 1.3 `learnedOffers` median ±30% rule
Plan rule: `JUST_LOG` rhythms with `>= 3` logs whose gaps sit within `30%` of the median.
- **Ambiguity:** Raw logs vs distinct epoch days? Two logs on the same day produce a `0`-day gap that breaks the median. **Settlement:** deduplicate and sort log days ascending first, then require `distinctDays.size >= 3` (which yields `>= 2` consecutive gaps).
- **Only recent window:** Use the most recent 3–6 distinct days (e.g., `takeLast(4)` or all recent? Wait: the plan copy explicitly says *"learned from your last 3 logs"*, so inspect `distinctDays.takeLast(3)` -> 2 gaps, or `distinctDays.takeLast(4)` -> 3 gaps when available; document exact choice in `Engine.kt`). Note: with `distinctDays.takeLast(3)`, there are 2 gaps `[g1, g2]`, median is `(g1 + g2) / 2.0`, and each gap must satisfy `abs(g - median) <= 0.30 * median`.
- **Filters & floors:**
  - Exclude `archived == true` and rhythms paused on `today`.
  - Exclude rhythms where `suggestHiddenUntil != null && today <= suggestHiddenUntil` (30-day "Not now" snooze sets `suggestHiddenUntil = today + 30`).
  - Require `median >= 2.0` so a burst of same-day or back-to-back logs never proposes `"every 1 day"`.
  - Round `suggestedEveryDays = median.roundToInt().coerceAtLeast(2)`.
- **Ordering / cap:** Today shows **at most 1** offer at a time. Sort deterministically (e.g. most recently logged first, then by `rhythm.name`).

### 1.4 `seedDay` semantics ("When did you last do this?")
- Onboarding choices (`SeedChoice`):
  - `TODAY` -> `seedDay = today`
  - `ABOUT_A_WEEK_AGO` -> `seedDay = today - 7`
  - `ABOUT_A_MONTH_AGO` -> `seedDay = today - 30`
  - `NOT_SURE` -> `seedDay = null`
- When computing `daysSinceLast`:
  - Take the max of `(max log.day <= today)` and `rhythm.seedDay` (ignoring future dates if clock jumped backwards).
  - If `daysSinceLast == null` (never logged and `seedDay == null`):
    - For `EVERY_N_DAYS`: treat as `DUE_TODAY` (or `FRESH` if `createdDay == today`? **Settlement:** `DUE_TODAY` with label `"Not logged yet"` so it gently invites a first log without fabricating fake drift).
    - For `JUST_LOG`: calm (`JUST_LOG`), label `"No logs yet"`.
- **Strip rendering:** Do **not** draw `seedDay` as a solid completed stop dot once real logs exist (or mark it as a hollow/estimated anchor if zero real logs exist) so history stays honest.

### 1.5 `easeBackInSuggested` threshold
Plan rule: *"After 2 or more days with no logs while something drifted, Today offers 'pick 2 to reset' and 'snooze the rest 3 days'."*
- **Edge case (new user):** On day 1–2 after onboarding with zero logs at all, if someone chose `"about a month ago"` for a 14-day task, it would immediately look like a lapse. **Settlement:** only trigger `easeBackInSuggested` when:
  1. There is at least one active rhythm in `Freshness.DRIFTING`, AND
  2. There is at least one historical log in the database, AND
  3. `(today - mostRecentLogDay) >= 2` (i.e., zero logs on `today` AND `today - 1`, matching "2 or more days with no logs").
- Snoozing "the rest 3 days" should set `pausedUntil = today + 2` (hidden for today, tomorrow, day+2 = 3 days inclusive) or `skippedOn`? Using `pausedUntil = today + 2` matches "3 days" across app restarts and keeps reminders quiet.

### 1.6 `pausedUntil`, `skippedOn`, and Header Counts
- **Ambiguity:** Inclusive vs exclusive end date for `pausedUntil`.
  - **Settlement in `Model.kt`:** `isPausedOn(today) = pausedUntil != null && today <= pausedUntil` (inclusive). When user chooses "pause until Friday", it stays paused on Friday and resumes Saturday.
- **Ambiguity:** Should skipped rhythms count in `needCount` or `calmCount`?
  - **Settlement:** Skipped rhythms are hidden from Today's actionable list until tomorrow (`skippedOn == today`) and excluded from `allActionableItems` / widget / reminder. Exclude paused rhythms from `needCount` and meter counts; keep skipped rhythms out of `needCount` (or note them separately) so header counts always match what the user sees on Today.
- **Archived rhythms:** Completely excluded from `todaySummary()`, `learnedOffers()`, `weekSummary()` active quotas (past logs still count toward `fullCount`/`tinyCount` historical totals if logged this week), widget, and reminders.

### 1.7 `Model.kt` naming note
- The plan pseudocode calls the room-capacity enum `Room`. To prevent constant name collisions with `androidx.room.Room` inside `:app`, `:core:rhythm` exports it as `RoomSize` (`LIGHT(2)`, `NORMAL(4)`, `FULL(Int.MAX_VALUE)`).
- `:core:rhythm` has **zero Android imports** and **no Room `@Entity` annotations**. `:app/data/` defines Room entities and maps cleanly to/from `com.rhythm.core.Rhythm` and `com.rhythm.core.Log`.

---

## 2. Security, Platform & Scope Edge Cases

### 2.1 NFC tag `rhythm://log/<id>` validation & UX
- **Exported activity surface:** `NfcLogActivity` has `exported="true"` (required for `NDEF_DISCOVERED` and `VIEW` intents). Any external app or malicious NFC tag can launch it with arbitrary URIs.
  - Strictly validate `intent.data`: scheme must be `"rhythm"`, host must be `"log"`, and `lastPathSegment` must match a strict UUID regex (`^[0-9a-fA-F-]{36}$`) with no extra path segments/query parameters.
  - Look up the rhythm in Room; if missing or `archived == true`, fail silently/with a brief non-crashing toast and `finish()`.
- **Accidental double-tap debounce:** A phone resting on a sticker can fire NDEF twice within ~1–2 seconds. Debounce same-rhythm `TAG` logs within e.g. `10_000 ms` (using `lastLog.at`) so a single tap never writes duplicate logs.
- **Vibration & Notification permissions:**
  - `VIBRATE` is a normal permission (declared in manifest). Handle both `VibratorManager` (API 31+) and `Vibrator` (API 26–30).
  - `POST_NOTIFICATIONS` is runtime-granted on Android 13+; if denied, still save the log and vibrate without crashing.
- **State hygiene:** `NfcLogActivity` uses `Theme.Rhythm.Transparent`, `excludeFromRecents="true"`, `noHistory="true"`, `taskAffinity=""`, performs work in an async coroutine anchored to `Application` scope (so `finish()` doesn't cancel the DB write mid-flight!), triggers widget refresh, and finishes immediately.

### 2.2 Glance 4×2 Widget (v1 scope)
- Per the plan's risk table, **v1 widget has `Done` only** — `Tiny` and `Skip` stay in the app.
- Shows the summary header (`"4 need you · 6 calm"` or `"All calm · N fresh"`) and up to **3 most urgent** items from `TodayPlan.allActionableItems` (ignoring the Today screen's `RoomSize` cap so urgent items aren't hidden on the home screen).
- Due text is right-aligned with tabular figures (no percentage, no progress ring).
- Clicking a `Done` circle fires a Glance `ActionCallback` that inserts a `Log` with `source = Source.WIDGET`, `mode = Mode.FULL`, random UUID, refreshes Room/widget state via `RhythmWidget().updateAll(context)`.
- Ensure the `ActionCallback` respects the same repository & refreshes reminders if all due rhythms are now cleared.
- Note: Overpass TTFs are not natively renderable inside `RemoteViews` text elements; Glance widgets use system sans with `fontFeatureSettings` where supported. Inside the app, Compose uses the bundled Overpass fonts directly.

### 2.3 Notifications & Alarms
- Use **inexact daily alarm** (`AlarmManager.setInexactRepeating` or next-day `setAndAllowWhileIdle` — no `SCHEDULE_EXACT_ALARM` permission needed!).
- Silent when `needCount == 0` (never nag on a calm day).
- Fixed notification ID so daily reminders replace instead of stacking.
- `BootReceiver` re-schedules on `BOOT_COMPLETED`, `TIME_SET`, `TIMEZONE_CHANGED`, and `MY_PACKAGE_REPLACED`.

---

## 3. Plan Risks & Stage 2 Guardrails

| Risk flagged in plan | Stage 2 guardrail |
|---|---|
| Users stop by week 3 | Ship widget, calm reminder, and zero-guilt copy before polishing Week charts. |
| Design drifting back to dark/leafy AI wellness look | Lock `Theme.kt` to Timetable tokens: Light default, Enamel blue `#2448D8`, Ink `#121418`, Signal orange `#E8890C`/`#B86A00`, Vermilion `#D93A24`, dynamic color **OFF**, no green brand, no rings/percentages, no leaves/emojis. |
| Interactive Glance widget taking too long | Strictly v1 `Done` only + top 3 rows. |
| Learned offers feeling wrong/creepy | Max 1 offer on Today, distinct days `>= 3`, `±30%` median rule, always state `"learned from your last X logs"`, 30-day `"Not now"` snooze. |
| Wingit code reuse | Zero Wingit code copied into this scaffold; forked Gradle/toolchain setup from Beta only. |

---

## 4. Environment Notes (Scaffold Check)
- **Gradle / AGP / Kotlin / Compose / Room / DataStore / Robolectric:** Forked directly from Beta (`AGP 9.5.3`, `Kotlin 2.4.21`, `KSP 2.3.16`, `Compose BOM 2026.09.00`, `Room 2.8.5`, `DataStore 1.2.1`, `Robolectric 4.18.1`, `compileSdk 37`, `targetSdk 36`, `minSdk 26`).
- **Jetpack Glance:** Added `androidx.glance:glance-appwidget:1.2.0` and `androidx.glance:glance-material3:1.2.0` to `gradle/libs.versions.toml` and `app/build.gradle.kts`.
- **Overpass Fonts:** Downloaded static TTFs directly from `RedHatOfficial/Overpass` (`fonts/ttf/`) into `app/src/main/res/font/`:
  - `overpass_regular.ttf` (210,416 bytes)
  - `overpass_semibold.ttf` (215,608 bytes)
  - `overpass_extrabold.ttf` (215,216 bytes)
- **JDK Toolchain:** Beta's `gradle/gradle-daemon-jvm.properties` pins `toolchainVersion=25` while system `java -version` is OpenJDK 21; check Gradle wrapper execution before assuming system JDK is used.

---

## 5. Decisions after the December 2026 audit (these override the sections above)
- **Lead-in** is capped at 7 days (`MAX_LEAD_DAYS`). Reminders cover only due-today and late items.
- **Paused days never count as late.** `pausedFrom` stays after a pause ends (database v2).
- **Unlogged, unseeded rhythms** start calm and become due one interval after they were added.
- **Weekly rhythms logged today** leave Today. Weeks joined or paused midway are never "drifting".
- **Never use `OnConflictStrategy.REPLACE` on `rhythms`**: it cascades and deletes every log.
- **Theme**: the shipped palette is matte green, not the original Enamel blue. No rings or percentages.
- **Android backup stays on**, and the app says so instead of claiming data never leaves the phone.
