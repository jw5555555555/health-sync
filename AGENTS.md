# AGENTS.md — HealthSync

## Project Overview
HealthSync is a personal, battery-efficient Android health & fitness companion built specifically for **OPPO ColorOS 17** and **OPPO Watch S**, paired with a high-performance Rust self-hosted receiver server:
1. **Health Connect Raw Data Sync**: Incremental delta sync of 40 Health Connect record types via per-type `ChangesToken` + GZIP batched JSON uploads.
2. **Quick Water Logging & Watch S Reminders**: In-app quick log, zero-polling ColorOS desktop widget (`RemoteViews`), and interactive push notifications (`+150ml / +250ml / +500ml`) mirrored to OPPO Watch S.
3. **Gym Workout Logger**: Bottom-tab module tailored to a 2-day badminton strength & cardio split (Mon Lower+Core, Thu Upper+Cardio), with per-set weight/reps steppers, persistent machine/seat gear notes, foreground rest timer, and server sync (`record_type = "workout_log"`).
4. **Companion Server (`server-rs/`)**: Rust (Axum + Tokio + bundled SQLite WAL) receiver optimized for Raspberry Pi Ubuntu with Bearer token auth, bounded streaming GZIP decompression, `RawValue` zero-copy JSON pass-through, idempotent upserts, and built-in status dashboard.

---

## Tech Stack
- **Android (`android-app/`)**: Kotlin `2.0.21`, AGP `8.9.1`, Gradle `8.11.1`, `compileSdk = 36`, `targetSdk = 36`, `minSdk = 28`, Jetpack Compose BOM `2024.12.01`, Material 3, `androidx.health.connect:connect-client:1.1.0`, `androidx.work:work-runtime-ktx:2.10.0`, `androidx.datastore:datastore-preferences:1.1.2`, `okhttp:4.12.0`, `kotlinx-serialization-json:1.7.3`.
- **Server (`server-rs/`)**: Rust `2021` (`axum 0.8`, `tokio 1`, `rusqlite 0.34` bundled SQLite WAL, `serde_json` `raw_value`, `flate2`, `tower-http`, `clap`). Zero external runtime dependencies.
- **Local Windows Toolchain**:
  - JDK 17: `%USERPROFILE%\.local\android-tools\jdk17`
  - Android SDK: `%LOCALAPPDATA%\Android\Sdk` (API 35 & 36, `build-tools;36.0.0`, `platform-tools`)
  - MuMu Emulator (Android 15): `F:\Program Files\MuMuPlayer\nx_main\MuMuManager.exe` (VM `0`, ADB `127.0.0.1:16384`)

---

## Commands

```powershell
# 1. Server unit & integration tests (always run after server or protocol changes)
cd server-rs; cargo test; cargo clippy --all-targets -- -D warnings

# 2. Run companion server locally
cd server-rs; cargo run --release -- --host 0.0.0.0 --port 8765 --token dev-token --db data/healthsync.db

# 3. Build R8-optimized Release APK (recommended; ~3.3 MB, signed with debug key for sideload)
cd android-app
.\gradlew.bat assembleRelease --no-daemon

# 4. Build Debug APK
cd android-app
.\gradlew.bat assembleDebug --no-daemon

# 5. Launch MuMu Android 15 emulator & install Release APK
& "F:\Program Files\MuMuPlayer\nx_main\MuMuManager.exe" control -v 0 launch
adb connect 127.0.0.1:16384
adb -s 127.0.0.1:16384 install -r -g "android-app\app\build\outputs\apk\release\app-release.apk"
adb -s 127.0.0.1:16384 shell am start -n com.healthsync.app/.MainActivity

# 6. Capture emulator screenshot on Windows PowerShell 5.1 (NEVER use `exec-out > file.png`)
adb -s 127.0.0.1:16384 shell screencap -p /sdcard/shot.png
adb -s 127.0.0.1:16384 pull /sdcard/shot.png shot.png

# 7. Package & upload Release APK to Google Drive ("HealthSync Releases" folder)
Copy-Item "android-app\app\build\outputs\apk\release\app-release.apk" "dist\HealthSync-v<versionName>-release.apk"
gdrive mutate upload "dist\HealthSync-v<versionName>-release.apk" --mime-type "application/vnd.android.package-archive" --parent 1zlVP7m5kQ9zykNS1XWrf1P8ZwM8r7Dqb
```

---

## Project Map (Load Selectively per Task)

- **`android-app/app/src/main/java/com/healthsync/app/`**
  - `HealthSyncApp.kt`: Lightweight lazy-singleton container (`settingsRepository`, `hydrationRepository`, `workoutRepository`, `hydrationManager`, `apiClient`, `syncEngine`). Keep `onCreate()` empty for fast background cold starts.
  - `MainActivity.kt`: 2-tab ColorOS bottom navigation (`同步与饮水` / `健身锻炼`), runtime permission launchers (Health Connect + `POST_NOTIFICATIONS`).
  - `PermissionsRationaleActivity.kt`: Mandatory Health Connect privacy rationale (`ACTION_SHOW_PERMISSIONS_RATIONALE` & `VIEW_PERMISSION_USAGE`).
- **`data/` (DataStore persistence)**
  - `SyncSettingsRepository.kt`: Server URL/token, sync policy, enabled Health Connect categories, per-type `ChangesToken` map, recent sync logs.
  - `HydrationRepository.kt`: Water logs, daily goal, external Health Connect daily cache, reminder schedule prefs.
  - `WorkoutRepository.kt`: Mon/Thu workout presets, active draft, completed history, per-exercise learned weight/reps/seat-gear prefs, and `workout_log` DTO export.
- **`health/` (Health Connect & Sync)**
  - `HealthDataCatalog.kt`: All 40 supported `Record` types grouped into 6 `HealthCategory` enums + feature-flag checks.
  - `RawRecordSerializer.kt`: Lossless JSON serialization for every `Record` type and its samples/stages/routes/metadata.
  - `HealthSyncEngine.kt`: Per-type `ChangesToken` delta reader, zero-change fast path, fallback hydration + `workout_log` batching, atomic post-2xx token commit.
  - `HydrationManager.kt`: Instant local persist -> Health Connect `HydrationRecord` upsert (`clientRecordId` dedupe) -> widget refresh -> reminder reset.
- **`network/`**
  - `SyncModels.kt`, `SyncApiClient.kt`: Shared single `OkHttpClient`, optional GZIP request body compression, `/api/v1/health` & `/api/v1/sync/batch`.
- **`worker/` & `system/`**
  - `SyncScheduler.kt`, `HealthSyncWorker.kt`: `WorkManager` periodic sync with `flexInterval`, network/battery/charging constraints, exponential backoff.
  - `OppoColorOsHelper.kt`: ColorOS battery optimization, auto-start, notification channel, and Health Connect Settings deep-links with safe fallbacks.
- **`widget/` & `notification/`**
  - `HydrationWidgetProvider.kt` + `res/layout/widget_hydration.xml` + `res/values{,-night}/colors.xml`: Zero-polling (`updatePeriodMillis="0"`) ColorOS light/dark desktop widget.
  - `HydrationReminderManager.kt`, `HydrationReminderReceiver.kt`, `HydrationBootReceiver.kt`: `AlarmManager.setWindow` (5-min coalescing window) + watch-compatible interactive notification actions.
- **`ui/`**
  - `HealthSyncTheme.kt`: `LocalColorOsPalette` tokens (Aquamorphic Light `#F7F8FA`/`#FFFFFF` & AMOLED Dark `#000000`/`#191B1F`).
  - `HealthSyncScreen.kt`: Tab 1 (water hero card, Watch S reminder card, sync KPI, permissions, ColorOS guard, server config, energy policy, categories, logs).
  - `WorkoutScreen.kt`: Tab 2 (Mon/Thu switcher, active session hero, Fluid Cloud rest timer, set steppers, cardio card, workout history).
- **`server-rs/`**
  - `src/` (`main.rs`, `lib.rs`, `config.rs`, `db.rs`, `handlers.rs`, `models.rs`, `auth.rs`, `error.rs`), `tests/integration_test.rs`, `deploy/` (`healthsync.service`, `healthsync.env.example`): High-performance Rust companion receiver server optimized for Raspberry Pi Ubuntu.

---

## Conventions & Design Rules

### 1. OPPO ColorOS Aquamorphic UI
- Use `LocalColorOsPalette.current` tokens from `HealthSyncTheme.kt` — never hardcode raw Material purple/gray colors.
- Canvas is `#F7F8FA` (light) / `#000000` (dark); cards are `#FFFFFF` / `#191B1F` with `RoundedCornerShape(24.dp)`, `0.dp` shadow elevation, and `0.6.dp` `cardBorder`.
- Use full-capsule (`CircleShape`) action buttons/pills, inset `18.dp` hairlines inside grouped cards, `Icons.Rounded.*` (or `Icons.AutoMirrored.Rounded.*`), and `fontFeatureSettings = "tnum"` on numeric metrics.
- Keep desktop widget colors in `res/values/colors.xml` and `res/values-night/colors.xml` so ColorOS Dark Mode switches seamlessly.

### 2. Battery Efficiency (Non-Negotiable)
- **Never** add persistent Foreground Services, WakeLocks, or `AlarmManager.setExactAndAllowWhileIdle` / `SCHEDULE_EXACT_ALARM`.
- Preserve the zero-change = zero-HTTP fast path in `HealthSyncEngine.kt`; never upload empty batches or advance `ChangesToken` before HTTP 2xx confirmation.
- Keep `android:updatePeriodMillis="0"` on `hydration_widget_info.xml`.
- Workout elapsed & rest timers must remain foreground-only Compose coroutines computing elapsed time from `startedAtMs` (zero background timers).

### 3. Health Connect 1.1.0 & OPPO Watch S Gotchas
- `IntervalRecord` and `InstantaneousRecord` are `internal` in `connect-client:1.1.0` — always dispatch on concrete public `Record` classes (see `RawRecordSerializer.extractTimeBounds`).
- `MindfulnessSessionRecord` and `FEATURE_MINDFULNESS_SESSION` require `@OptIn(ExperimentalMindfulnessSessionApi::class)`.
- Use `DeletionChange.recordId` (not `uid`) and check `ChangesResponse.changesTokenExpired` (boolean).
- Always pass `Metadata.manualEntry(clientRecordId = ..., clientRecordVersion = 1L)` and strict `startTime < endTime` when inserting `HydrationRecord`.
- Always degrade gracefully when Health Connect is unavailable (e.g., emulators) or only partially granted.
- Watch S interactive notifications must keep `setLocalOnly(false)`, `VISIBILITY_PUBLIC`, `IMPORTANCE_HIGH`, and ≤ 3 short `PendingIntent.getBroadcast` actions with `setShowsUserInterface(false)` + `WearableExtender`.
- Never write `ExerciseSessionRecord` from the gym workout logger into Health Connect (avoids double-counting workouts recorded by OPPO Watch S); sync gym details as `record_type = "workout_log"`.

### 4. Build & Network Gotchas (Windows)
- Keep `-Djava.net.preferIPv4Stack=true` in `android-app/gradle.properties` (Java IPv6 stalls on this host).
- When adding any `@Serializable` class under a new package, add a corresponding `-keep` rule in `android-app/app/proguard-rules.pro` so R8 Release builds don't strip generated `$$serializer` classes.

---

## Reference Pattern (ColorOS Card + Persist-First State)

```kotlin
// Prefer LocalColorOsPalette + flat 24dp card + hairline border
val palette = LocalColorOsPalette.current
Surface(
    shape = RoundedCornerShape(24.dp),
    color = palette.cardBackground,
    border = BorderStroke(0.6.dp, palette.cardBorder),
    shadowElevation = 0.dp,
    modifier = Modifier.fillMaxWidth(),
) {
    // Numeric readouts use fontFeatureSettings = "tnum"
    Text(
        text = "${value} ml",
        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
        color = palette.textPrimary,
    )
}
```

---

## Boundaries & Verification Checklist
- **Never commit** `android-app/local.properties`, bearer tokens/secrets, or `server-rs/data/*.db`.
- **Keep `server-rs/` self-contained** (bundled SQLite WAL) and maintain `(device_id, uid)` idempotent upserts + GZIP/chunked/plain JSON compatibility.
- **Ask before** changing the `/api/v1/sync/batch` JSON schema or breaking existing DataStore preference keys.
- **Release APK distribution**: Every time a release APK is packaged/released, copy `android-app/app/build/outputs/apk/release/app-release.apk` to `dist/HealthSync-v<versionName>-release.apk` and upload it to the Google Drive folder `HealthSync Releases` (ID: `1zlVP7m5kQ9zykNS1XWrf1P8ZwM8r7Dqb`, https://drive.google.com/drive/folders/1zlVP7m5kQ9zykNS1XWrf1P8ZwM8r7Dqb) via `gdrive mutate upload ... --parent 1zlVP7m5kQ9zykNS1XWrf1P8ZwM8r7Dqb`.
- **Before finishing any task**, verify:
  - [ ] `cd server-rs; cargo test; cargo clippy --all-targets -- -D warnings` passes
  - [ ] `.\gradlew.bat assembleRelease --no-daemon` succeeds (verifies Kotlin, R8 shrinking, and `lintVitalRelease`)
  - [ ] UI changes visually verified on MuMu Android 15 emulator via `screencap` + `adb pull`
  - [ ] When packaging a release APK: copied to `dist/HealthSync-v<versionName>-release.apk` and uploaded to Google Drive folder `HealthSync Releases` (`1zlVP7m5kQ9zykNS1XWrf1P8ZwM8r7Dqb`)
