# SageDose

**A 100% local-first, privacy-respecting Android medication tracker built for real-world dosing, anti-conditioning reminders, and F-Droid distribution.**

![Android](https://img.shields.io/badge/Android-10%2B%20(API%2029--36)-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![License: GPL-3.0-or-later](https://img.shields.io/badge/License-GPL--3.0--or--later-blue.svg)
![Architecture](https://img.shields.io/badge/Storage-100%25%20Local%20Room%20SQLite-2E6B4E)
![FOSS](https://img.shields.io/badge/FOSS-Zero%20Proprietary%20SDKs-1F6FEB)

---

> [!IMPORTANT]
> ### AI-Generated Code Disclaimer
> Substantial portions of this codebase, architecture, UI components, and documentation were generated with the assistance of AI coding tools. While the project has been compiled and verified against automated unit tests, **all source code should be independently reviewed, audited, and tested by human maintainers before relying on it in production or distributing release builds.**
>
> ### Medical Disclaimer
> SageDose is a personal logging and reminder utility only. It is **not** a certified medical device and does not provide medical advice, diagnosis, or treatment recommendations. Always follow your prescribing clinician's and pharmacist's instructions, and do not rely solely on software notifications for life-critical medications.

---

## Why SageDose?

Most medication reminder apps assume rigid schedules, single fixed pills, cloud accounts, and punitive streak counters. SageDose is designed around how people actually take medications—especially for conditions like **Asthma, ADHD, Allergies, Migraine, Anxiety, and multi-condition regimens**:

- **Anti-Conditioning Randomized Windows (±5 to ±30 min):** Instead of firing at the exact same minute every day (causing alarm fatigue and automatic dismissal), SageDose rolls a fresh cryptographically random trigger timestamp inside your chosen safe window each day.
- **Real-World Flexible Dosing:** Supports dose ranges (e.g., `10–20 mg` or `1–2 puffs`), splittable half-tablet increments (`½`, `1`, `1½`, `2` tabs), strength-to-unit conversion (e.g., `10 mg/tablet`), Rescue vs. Controller inhaler roles, and unscheduled PRN / extra booster doses.
- **Dynamic Condition-Aware Check-Ins:** Tag any medication with one or more built-in or custom conditions. Check-in prompts automatically adapt their relief/response chips and trigger tags (e.g., *Breathing Clear*, *Wheeze Eased*, *Pollen / Allergens*, *Exercise*, *Cold Air* for Asthma vs. *Steady Focus*, *Smooth*, *Rebound / Crash* for ADHD).
- **Shame-Free Adherence Tracking:** Highlights gentle 14-day momentum alongside a 30-day heatmap and a post-midnight **"Catch up on Yesterday"** banner—without guilt-tripping reset banners.
- **100% Local-First & F-Droid Ready:** Zero accounts, zero cloud sync, zero analytics, zero ads, and zero proprietary Google Play Services / Firebase dependencies. Your health history stays on your device.

---

## Key Features

### Bulletproof Android 14+ Reminders
- **Exact `AlarmManager` Scheduling:** Uses `AlarmManager.setExactAndAllowWhileIdle()` directly (never `WorkManager`) so pre-calculated randomized reminder timestamps fire reliably even in Doze mode.
- **Android 12+ / 14+ Permission Flow:** Checks `AlarmManager.canScheduleExactAlarms()`, surfaces an in-app onboarding banner and Settings status indicator linking to `Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM`, and falls back gracefully to `setAndAllowWhileIdle()` if denied.
- **Self-Healing Rescheduling:** A `BroadcastReceiver` listens for `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED`, and `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` to recalculate and re-arm all pending schedules, active user delays, and low-supply checks directly from Room.
- **Actionable Sticky Notifications & Repeat Nudges:** Notifications support **Take** (or **Take...** Quick-Dose-Picker for variable/half-step meds), **Delay...**, and **Skip / Not Needed**, plus configurable repeat nudges (`Off`, `10m`, `15m`, `30m`). A `deleteIntent` handler automatically queues a repeat nudge if a notification is swiped away without acting.
- **Custom Notification Sounds:** Preview and bind any system notification tone (or Silent/Vibrate) using versioned notification channels so sound changes apply immediately.

### Dosing Safety & Supply Forecasting
- **Double-Dose Safety Guard:** Configurable cooldown (`Off`, `2h`, `3h`, `4h`) evaluated strictly on UTC epoch millisecond deltas—immune to DST shifts and timezone travel—to prevent accidental double-dosing while allowing edits to the same slot.
- **Live Elapsed Timers:** Shows *"Last taken Xh Ym ago"* and cumulative daily intake summaries right on the Today screen.
- **Collapsible Completed Tray:** Shrinks taken, skipped, and extra doses into a compact expandable tray when upcoming doses remain, keeping next actions front-and-center while keeping 1-tap Check-In and Undo reachable.
- **Dual Refill Burn-Rate Forecasting:** Automatically switches from scheduled baseline to a rolling 14-day actual consumption rate once 3+ days are logged (accounting for half-tablets, variable doses, and rescue inhaler puffs), showing both **typical** and **worst-case max-dose** days remaining plus a pharmacy call-by lead date.
- **Bottle & Inhaler Count Reconciliation:** Reconcile remaining pills or inhaler puffs at any time to keep forecasts accurate.

### History, Doctor Reports & Portable Backups
- **30-Day Adherence Dashboard:** Interactive heatmap, day-by-day log inspector, retroactive missed-dose logging, and filtering by **condition tag** or **medication**.
- **On-Device Clinical Reports (PDF & CSV):** Generates structured clinician-ready reports using Android's native `PdfDocument` API (30d, 90d, or All Time, optionally scoped to a single condition) with adherence metrics, dosage adjustments, response/trigger check-ins, and refill forecasts—exportable via Storage Access Framework (SAF) or Android Share Sheet.
- **Versioned JSON Backup & Restore (Schema v4):** Export and restore all medications, schedules, intake logs (including UTC epoch millis + local zone offsets), dosage adjustments, custom condition profiles, and app preferences (theme, custom palette, refill timing, and reminder settings) to transfer between phones without cloud servers. Backward-compatible with v1–v3 backups; safely rejects unsupported future schema versions.

### Personalization & Adaptive Material 3 UI
- **6 Curated Palettes + Custom 3-Color Studio:** Botanical Sage, Coastal Mist, Lavender Dusk, Terracotta Sun, Nordic Slate, Rose Quartz, plus a custom Primary/Secondary/Tertiary palette builder with automatic harmony suggestions.
- **Material You & Pure Black AMOLED:** Optional dynamic wallpaper colors on Android 12+, Light/Dark/System mode, and true pitch-black AMOLED dark surfaces.
- **Heading Typography:** Switch between warm **Editorial** serif and crisp **Modern** sans-serif headings.
- **Adaptive Layouts:** Edge-to-edge Material 3 UI that switches cleanly between bottom `NavigationBar` on phones and `NavigationRail` on tablets/foldables.

---

## Strict FOSS & F-Droid Compliance

- **Zero proprietary dependencies:** No Google Play Services (GMS), Firebase, Crashlytics, ML Kit, or closed-source ad/analytics SDKs.
- **Open-source stack only:** Kotlin, Jetpack Compose (Material 3), AndroidX Room, DataStore Preferences, Navigation Compose, Lifecycle, Coroutines, Moshi, and Android platform APIs (`AlarmManager`, `PdfDocument`, `RingtoneManager`).
- **Reproducible build metadata:** `dependenciesInfo { includeInApk = false; includeInBundle = false }` is configured in `app/build.gradle.kts` to strip Google Play's proprietary dependency signing block.
- **Zero network permissions & no cloud auto-backup:** `INTERNET` is not requested in `AndroidManifest.xml`, and Android Auto Backup (`android:allowBackup="false"`) is disabled so sensitive medication logs stay strictly on-device unless you explicitly export them. See [`PRIVACY.md`](PRIVACY.md) for the full privacy policy.

---

## Architecture & Project Structure

SageDose follows an offline-first **MVVM + Pure Domain** architecture with unidirectional state flow (`StateFlow` + `collectAsStateWithLifecycle`) and strict separation of critical timing/forecasting math into pure JVM-testable domain classes:

```text
app/src/main/java/com/example/
├── MainActivity.kt               # Edge-to-edge host & notification deep-link routing
├── SageDoseApp.kt                # Application wiring (Room, DataStore, Scheduler, Repository)
├── data/
│   ├── local/                    # Room database (v6, migrations 1->6), DAO, DataStore prefs
│   ├── model/                    # Entities (with UTC + localZoneOffsetSeconds) & condition templates
│   └── repository/               # MedicationRepository (CRUD, dose logging, supply deduction)
├── domain/
│   ├── RefillForecastEngine.kt   # Pure domain: typical 14d actual vs. max-dose burn forecasting
│   ├── DoubleDoseGuard.kt        # Pure domain: UTC epoch delta safety cooldown evaluator
│   └── YesterdayCatchUpEvaluator.kt # Pure domain: timezone/DST-safe midnight rollover queue
├── export/
│   ├── BackupManager.kt          # Versioned JSON backup/restore (schemaVersion = 4)
│   └── ReportExporter.kt         # Native Android PdfDocument & CSV doctor report generator
├── notifications/
│   ├── ReminderScheduler.kt      # AlarmManager exact/fallback scheduling & jitter calculator
│   ├── NotificationHelper.kt     # Channels, actions (Take/Quick-Picker/Delay/Skip), deleteIntent
│   └── Receivers.kt              # Alarm, notification action/dismiss, & boot/time/tz receivers
├── ui/
│   ├── SageDoseRoot.kt           # Adaptive NavigationBar/NavigationRail & modal orchestration
│   ├── SageDoseViewModel.kt      # Reactive UI state combining Room + DataStore + domain engines
│   ├── components/               # Reusable M3 cards, CompletedTodayTray, dialogs, sheets
│   ├── screens/                  # TodayScreen, MedsScreen, HistoryScreen, SettingsScreen
│   ├── state/                    # Immutable UI state models
│   └── theme/                    # Color palettes, CustomPaletteGenerator, Typography, Theme
└── util/
    ├── DateTimeFormatters.kt     # Timezone-injectable date/UTC offset & DST-safe day math
    ├── DoseSlotMatcher.kt        # Slot matching resilient to schedule edits
    └── DoseSupplyCalculator.kt   # Strength conversion, half-step options, & domain delegates
```

---

## Permissions Used

| Permission | Purpose |
| :--- | :--- |
| `POST_NOTIFICATIONS` | *(Android 13+, runtime)* Deliver dose reminders, repeat nudges, and low-supply refill alerts. |
| `SCHEDULE_EXACT_ALARM` | *(Android 12+, user-granted in Settings)* Trigger randomized dose alarms at their exact calculated timestamp in Doze mode. Falls back gracefully to inexact alarms if denied. |
| `RECEIVE_BOOT_COMPLETED` | Automatically restore scheduled reminders, active delays, and refill checks after device restart. |
| `VIBRATE` | Haptic alert support for dose reminders, including Silent (Vibrate Only) mode. |

> SageDose does **not** request `INTERNET`, location, contacts, camera, or broad storage permissions (all file exports/imports use Android's zero-permission Storage Access Framework).

---

## Building & Testing

### Prerequisites
- **JDK 11+**
- **Android SDK** with Platform 36 (`compileSdk = 36`, `minSdk = 29`, `targetSdk = 36`)
- **Gradle** (or Android Studio)

### Build Debug APK
```bash
gradle :app:assembleDebug
```

### Build Release APK
Configure signing via environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) or your local signing setup, then run:
```bash
gradle :app:assembleRelease
```

### Run Unit Tests
```bash
gradle :app:testDebugUnitTest
```

The JVM unit test suite (`SageDoseLogicUnitTest.kt` and `SageDoseReliabilityUnitTest.kt`) covers:
- Randomized jitter window bounds and distribution
- DST Spring-Forward (23h day) & Fall-Back (25h day) alarm timing, calendar day math, and UTC double-dose guard deltas
- Cross-timezone travel (`America/New_York` ↔ `Asia/Tokyo`) zone offset tracking and midnight rollover catch-up
- Half-tablet, variable-range, and unscheduled rescue inhaler refill burn-rate forecasting
- Condition tag resolution, slot matching after edits, custom palette generation, and versioned JSON backup/restore (v1–v4 including preferences, plus unsupported future version rejection)

---

## Contributing

Contributions, security/privacy audits, code reviews, and bug reports are welcome—especially given the AI-assisted development origins noted above. Please ensure all contributions maintain strict FOSS / F-Droid compliance (no proprietary dependencies or tracking) and include unit tests for domain or scheduling changes.

## License

SageDose is free software: you can redistribute it and/or modify it under the terms of the **GNU General Public License** as published by the Free Software Foundation, either **version 3 of the License, or (at your option) any later version** (`GPL-3.0-or-later`).

See [`LICENSE`](LICENSE) for the full GNU GPL v3.0 license text.

### Third-Party Notices & Bundled Fonts
- Bundled typefaces (**Fraunces** and **Plus Jakarta Sans**) are licensed under the **SIL Open Font License, Version 1.1 (`OFL-1.1`)**.
- Runtime libraries (AndroidX, Kotlin & Coroutines, Moshi) are licensed under the **Apache License, Version 2.0 (`Apache-2.0`)**.

See [`THIRD_PARTY_LICENSES.md`](THIRD_PARTY_LICENSES.md) and [`app/src/main/assets/OFL-1.1.txt`](app/src/main/assets/OFL-1.1.txt) for the exact, unmodified SIL OFL-1.1 license text and copyright notices.
