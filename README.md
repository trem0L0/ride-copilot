# Tafer v2.4.0 (Ride Copilot — Beta Ready)

Android read-only profit & Google Maps route copilot for rideshare drivers (Uber, Rapido, Ola, Grab, inDrive, Namma Yatri — and any platform configured remotely via `parser_config.json`).

## Key Capabilities
- **Zero Hardcoding & Live Settings Propagation**:
  - Every local setting (currency, fuel/km, commission %, min net/km, min net/hr, max detour, pickup/trip/duration limits, TomTom traffic limit, alert filter, audio chimes, voice TTS, banner position & duration, language) auto-saves and immediately propagates across Dashboard, Live Profit Preview, Simulations, Floating Overlay, TomTom Live Traffic (`motorcycle` for Bikes/Scooters vs `car` for Cars/Autos), and Background Services.
  - Every remote setting (`driver_packages`, `platform_names`, `offer_trigger_words`, `ignore_ui_labels`, fare/distance regexes, `tomtom_enabled`/`tomtom_api_key`, `telemetry` webhook & intervals, `app_tuning` decision ratios, `billing` prices/promos/kill-switch, and `announcement`/`announcements`) can be updated live in `parser_config.json` without shipping a new APK.
- **In-App Beta Announcements (Broadcast to All Testers)**:
  - Global top in-app banner visible across all tabs (`Home`, `Settings`, `Pro`) and Onboarding, optional in-app modal popup dialog (`display_mode: "banner" | "dialog" | "both"`), and Android system notification (`ConfigSyncJobService` polls every 15 min even when the app is closed, plus foreground sync every 60s).
  - Supports severity styling (`info`, `success`, `warning`, `urgent`), localization (`title_fr`, `body_fr`, `i18n`), CTA links, version targeting (`min_version_code`, `max_version_code`), and read/click/dismiss telemetry.
  - Broadcast in 1 command from Windows:
    ```powershell
    .\scripts\send_beta_notification.ps1 -Title "Tafer Beta Update" -Body "New build available!" -Severity "info" -DisplayMode "both" -Push
    ```
    Disable with:
    ```powershell
    .\scripts\send_beta_notification.ps1 -Disable -Push
    ```
- **Resilient Telemetry & Diagnostics**:
  - Persistent FIFO offline queue (`150` events) with automatic retry & flush when connectivity returns.
  - Global `UncaughtExceptionHandler` (`TaferApplication`) persisting full crash reports (`AppCrash`) synchronously to disk before process exit, uploaded automatically on next launch.
  - Monotonic `event_seq` per install, device/battery/network/ringer health metadata, `RawUnparsed` failure diagnosis (`no_trigger_word`, `no_fare_matched`, `no_distance_matched`), full `OfferEvaluated` snapshots, and 1-tap `Send diagnostics` / `Share logs` in Developer Options.
- **Beta Discussion & Feedback Channel (`Support` / `Aide` tab)**:
  - Testers can ask questions, report bugs, or flag misparsed offers directly in-app with a 1-tap toggle to attach diagnostic logs, active settings, and recent offers (queued offline if no network).
  - Supports optional `support_email` via `feedback_channel` in `parser_config.json`.
  - Reply directly to a specific tester (or all testers) right inside their in-app chat thread (+ Android notification):
    ```powershell
    .\scripts\reply_beta_feedback.ps1 -TargetAlias "rahul" -Message "Fixed in v2.4.1!" -MessageFr "Corrige en v2.4.1 !" -Push
    ```
- **Beta Distribution & Hidden Native In-App APK Updater (`UpdateActivity` / `tafer://update`)**:
  - Deterministic beta keystore (`app/keystore/tafer-beta.jks`) shared between local builds and GitHub Actions CI so beta testers can always install updates directly over previous APKs without uninstalling.
  - Native in-app APK updater (`InAppUpdateManager` + `FileProvider`): whenever `app_update.enabled = true` and `latest_version_code > currentVersionCode` in `parser_config.json`, older testers see a banner + popup + system notification, download `Tafer-Beta.apk` with live progress bar (and optional SHA-256 verification), and launch the Android installer directly inside Tafer.
  - Publish a new beta update in 1 command (after bumping `versionCode`/`versionName` in `app/build.gradle.kts`):
    ```powershell
    .\scripts\publish_beta_update.ps1 -VersionCode 39 -VersionName "2.4.1" -Notes "New fixes" -NotesFr "Nouveaux correctifs" -Tag -Push
    ```
  - Android 13/14/15 sideloading "Restricted Settings" helper card + 1-tap App Info shortcut in Onboarding Step 3 and Settings, plus Battery Optimization health check.
