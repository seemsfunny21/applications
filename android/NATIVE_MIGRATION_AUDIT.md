# Native Android migration — feature inventory and completion gate

## Scope and working method

This is a full native Android migration of the Applications suite, not a WebView wrapper. The web/PWA applications remain available to other users. The personal Android APK must reproduce the existing user-facing functions in native Android screens and preserve the existing Supabase services, authorization rules, data formats, and shared records where applicable.

Included:
- All 12 non-game Applications sections: Admin, Voltes, Activity, Douleia, Reminder, Parking, Kairos, TV Guide, Predictions, Apothiki, Adeies, Staff.
- Only SudokuFunny and ReversiFunny from the Games repository.
- Excluded: all other 23 games. Their launcher entries remain hidden and their source repositories are not part of this migration.

Build policy:
1. Complete a source-level feature inventory for every included repository.
2. Compare each feature with the current Android implementation.
3. Implement all missing native screens, workflows, persistence, integrations, and permissions in batches.
4. Run static checks and focused unit tests while implementing; do not generate repeated APKs during feature development.
5. When every checklist item is implemented, run one complete Android build and automated test suite.
6. Fix every build/test failure, rerunning only the relevant checks until green.
7. Deliver the APK for physical-device testing. The user will record all screens; visual and interaction fixes follow from those recordings.

“100%” means 100% of the verified feature checklist and acceptance criteria, not a subjective estimate of lines of code.

## Repository topology discovered

The Applications launcher is in `seemsfunny21/applications`. Its 12 non-game destinations are separate repositories or sub-applications:

| Section | Source |
|---|---|
| Admin | `seemsfunny21/admin` |
| Ποδηλασία | `seemsfunny21/voltes` |
| Δραστηριότητα | `seemsfunny21/activity` |
| Δρομολόγια | `seemsfunny21/douleia` |
| Υπενθυμίσεις | `seemsfunny21/reminder` |
| Πάρκινγκ | `seemsfunny21/Parking` |
| Καιρός | `applications/kairos` |
| Πρόγραμμα τηλεόρασης | `seemsfunny21/tvguide` |
| Προβλέψεις | `seemsfunny21/predictions` |
| Αποθήκη | `seemsfunny21/Apothiki` |
| Άδειες | `seemsfunny21/adeies` |
| Προσωπικό | `seemsfunny21/staff` |
| Sudoku | `seemsfunny21/games/sudokufunny` |
| Reversi | `seemsfunny21/games/reversifunny` |

The Games repository contains 25 games. Only Sudoku and Reversi are in scope.

## First-pass feature inventory

This is the initial source-derived inventory. Each module still needs a function-by-function parity checklist against its full source and backend contract before implementation can be marked complete.

### Admin
- Admin PIN login and session/logout.
- System health/status checks and per-app/version checks.
- Repair/check actions and repair history.
- Backup/restore status and guided full-backup workflow.
- Admin push-notification preferences, enable/test/disable and startup prompt.

### Ποδηλασία (Voltes)
- Public upcoming rides, completed rides, ride details, sign-up/cancel, ride completion and participant details.
- Ride creation, route templates, route editing, historical ride entry, ride history and statistics.
- Weather/ride forecast information and route/meeting-place selection.
- Admin PIN/session, member registration/login, member sessions, password change and one-hour password recovery.
- Member directory, profiles, photos, participation and activity rankings.
- Bicycle profiles, bicycle details, tyre pressures, components, service history, new service and scheduled maintenance.
- Backup/restore with validation, deleted-items trash/recovery, Keep Alive and admin settings.
- Activity/reward mini-games, appearance/inventory/shop, group/community functions, rankings, gifts/messages and admin economy/season tools.
- Push notifications and preferences; theme and profile settings.
- Activity pairing and daily step-reward integration with Activity.

### Δραστηριότητα (Activity)
- Health Connect permission-gated reads: steps, heart rate, resting heart rate, SpO₂, sleep, active calories, exercise sessions and distance.
- Local measurement history, day/source filtering, summaries and charts.
- Biking-session matching to cycling intervals and heart-rate source selection.
- JSON and Apple Health XML import; encrypted Activity backup import/export; CSV export; clear-history action.
- Watch-provider/source status and installation/help information.
- Secure one-time pairing with Voltes and daily aggregate step rewards.
- Background sync with Android scheduling constraints.
- Explicit boundary: only data made available through Health Connect or supported file imports; no assumption of universal direct Bluetooth watch support and no GPS-route import.

### Δρομολόγια (Douleia)
- Daily route/driver schedule and role-aware access.
- Route settings, route/driver assignment and driver selection.
- Route start/end timing, service-day and time windows, corrections and reason capture.
- Daily view, monthly statistics and historical route filtering/comparison.
- CSV export and route-history retrieval.
- Push notification preferences, test/enable/disable and standalone settings.

### Υπενθυμίσεις (Reminder)
- Quick-add and full reminder editor.
- Title, notes, date, time, category and repeat rules.
- Upcoming/today/overdue list, live countdowns and completion state.
- Edit, delete, swipe actions and confirmation dialogs.
- Local persistence, JSON import/export and notification categories.
- Local notifications and optional web-push subscription/preferences. Device scheduling/Android notification behavior must be native.

### Πάρκινγκ (Parking)
- Explicit GPS capture and save of the parked-car position.
- Preserve the previous saved position until a new one is confirmed.
- Date/time/accuracy, timer/progress and saved-position history.
- Map display, map theme, follow-location and navigation hand-off.
- Reverse geocoding/address labels and optional Street View configuration/key handling.
- Offline/online state and saved-position persistence.

### Καιρός (Kairos)
- Saved/default location (Ioannina), place search and location selection.
- Current conditions, apparent temperature, min/max, rain probability, wind/gusts, humidity, UV, sunrise and sunset.
- Hourly forecast, seven-day forecast and cycling suitability score/recommended time windows.
- Refresh, cached forecast, stale-data indication and failure handling.
- Open-Meteo forecast/geocoding integration.

### Πρόγραμμα τηλεόρασης (TV Guide)
- Daily EPG schedule and date navigation.
- Channel cards with current programme, elapsed/remaining progress and next programme.
- Programme detail/schedule expansion and refresh/source fallback handling.
- Movie recommendations, metadata/rating lookup and trailer/search links.
- TMDB/EPG data-source integration and update status.

### Προβλέψεις (Predictions)
- Player registration/login, session persistence and profile/avatar.
- Daily/round prediction questions, answer submission, ticket history and settlement/results.
- Virtual balance, credits, protected funds, loans, returns and economy rules.
- Casino games and limits, shop/collectibles, XP/achievements and profile appearance.
- Chat/private messaging and community interactions.
- Admin approval, player/account administration, grants, results, economy and season tools.
- Push notification setup/preferences and quiet-hours behavior.
- Important audit item: reconcile the current README's “standalone preview” wording with the active app code and Supabase function endpoints before porting; do not assume any preview-only rules are production-authoritative.

### Αποθήκη (Apothiki)
- Worker login/session and shared staff/leave directory.
- Daily route selection, one or multiple routes, work areas and task selection.
- Work assignment, start-time capture, fixed-person rules and immutable first-start records.
- Date navigation, daily work history and statistics.
- Weekly routes/schedule, settings and admin controls.
- Push notification preferences and backup/restore.
- Preserve the shared staff integration and backend task/route rules.

### Άδειες (Adeies)
- Employee login and session.
- Staff directory/search with Greek accent/case-insensitive matching.
- Leave calendar/list and employee-specific leave information.
- Role/active-state management and permitted staff editing.
- Shared work-directory integration and role-aware visibility.

### Προσωπικό (Staff)
- Employee login/session and shared staff directory.
- Profile and role information, active/inactive state and search.
- Employee editing and leave-aware data shared with Adeies, Douleia and Apothiki.
- Preserve existing access restrictions and shared source of truth.

### SudokuFunny
- 9×9 Sudoku game, difficulty selection, puzzle validation and completion.
- Number pad, notes, erase, undo, pause/resume and timer.
- Error display, game status, new game and fullscreen.
- Settings and local win/loss/statistics persistence.

### ReversiFunny
- Reversi board and legal-move engine.
- CPU and local two-player modes; difficulty selection and hints.
- Turn indicator, score, undo, pause/resume, timer and new game.
- Settings and local win/loss/draw statistics persistence.

## Current Android implementation — first-pass comparison

The Android project uses `NativeApplicationActivity` as its only application launcher and Compose-native screens/repositories for the 12 application modules. The legacy `HomeActivity` WebView has been removed from the manifest and source; its unused WebKit dependency and Activity dashboard asset-packaging task have also been removed. The separate `DashboardActivity` is Compose-native and displays `ActivityScreen`.

The Activity module has a developed native implementation:
- Native Compose dashboard and settings screens.
- Native Health Connect reader, permission handling, local app-private history and background worker.
- Secure Voltes pairing/token storage and daily-step upload.
- JSON / Apple Health XML / encrypted backup import, JSON / CSV / encrypted backup export and history deletion.

Other Compose-native business screens and repositories are present for Admin, Voltes, Dromologia, Reminder, Parking, Kairos, TV Guide, Predictions, Warehouse, Adeies and Staff. The native Voltes screen now includes route-template editing, trash recovery, group/rider statistics and historical ride entry. Warehouse includes first-start time reporting and CSV export. Sudoku and Reversi now have native game state persistence and statistics. Presence of a screen does not prove complete feature parity: every module still requires function-by-function comparison and acceptance tests. These recent edits have passed the Node-based native preflight, but have not yet been compiled or run through Android instrumentation tests.

## Live backend and existing native source audit

Two active Supabase projects were inspected read-only. Their public tables are reported with RLS enabled. The native client must call the existing Edge Functions and must not connect using service-role credentials or bypass server-side authorization.

### Central project: `zrbmsziipzabnniqcpav`
- Voltes rides/admin API: `rapid-responder` (state, login/logout, sign-up/cancel, create/edit/delete rides, route templates, rider/member management, finish/history, backup/restore and trash recovery).
- Bike/service API: `bike-services` (bike list/create, details, odometer, maintenance create/edit/delete/complete, default bike and service history/import).
- Member accounts: `member-accounts` (register/login/session/logout, avatar, password change/recovery, Activity pairing-code create/exchange, link status/revoke and admin account controls).
- Activity rewards: `activity-sync` (status and daily step sync).
- Voltes game/economy API: `voltes-game` (season state/start and economy plan/apply).
- Push/FCM, weather and keepalive: `voltes-push`, `voltes-fcm`, `voltes-weather`, `voltes-keepalive`.
- Predictions API: deployed `predictions-account` version 41 (login profiles, registration/login/logout/state, staff access/roster/photos, batch placements/votes, casino, bank, shop, season, chat, member management, avatar and admin operations); `predictions-push` handles push delivery/preferences.
- Admin: `system-maintenance` (login/verify/backup confirmation/logout) and `admin-backup-push` (backup/health push configuration, subscription, preferences and tests).
- Reminder: `reminder-push` handles subscription sync, test and scheduled dispatch.

### Dromologia project: `oikcdjnxkmgrpyedxera`
- `dromologia` is the live route-timing application/API (today, history, departure/arrival capture, corrections, statistics, driver management and CSV export). Its deployed version 7 contains the HTML application inside the Edge Function; the GitHub `douleia` repository is not the only source of truth for this module.
- `admin-routes` provides admin-only route state/history/audit/correction/removal and verifies the Predictions session server-side.
- `work-directory` provides warehouse snapshot read/write, staff directory/avatar links and leave/staff updates; it validates the Predictions session and approval server-side.
- `douleia-leaves` supplies staff, canonical staff mapping and leave records.
- `douleia-push` and `apothiki-push` handle their respective notification registration, preferences and dispatch.
- `system-maintenance` provides the linked Admin verification/health relay.

### Source-of-truth cautions
- Some live Edge Functions (notably `work-directory`, `dromologia`, `admin-routes`, and the central admin/Predictions services) are deployed directly in Supabase and are not fully represented by source files in the individual GitHub repositories. The live deployed function source was inspected where available and must be treated as authoritative for request/response and authorization contracts.
- The standalone `seemsfunny21/activity` repository also contains an Android Health Connect implementation. A direct source comparison confirmed that `HealthSync.kt` and `ActivityCloud.kt` are identical in both repositories. `applications/android/BackupCrypto.kt` is the extended copy with encrypted-backup decryption and input-size validation; the standalone copy is older. `applications/android/DashboardActivity.kt` is intentionally Compose-native, replacing the standalone Activity project’s legacy WebView dashboard. Keep the Applications copies as the APK source of truth and retain the standalone repository for its separate distribution.
- The Predictions GitHub README describes a standalone preview, while the central Supabase project has an active deployed Predictions API and the app source calls it. Confirm the currently deployed behavior and rules from the live service before deciding which UI paths are production features.
- The shared staff/leave/warehouse/route APIs use the Predictions session as a cross-app credential. Preserve this identity/session flow across the native suite instead of creating incompatible per-module logins.

### Native notification status and remaining external prerequisite

- Native FCM registration and server-side delivery are implemented for Voltes group notifications and Admin Keep Alive, Predictions notification queue, Admin weekly backup reminders and daily health alerts, Dromologia departure/arrival/delay alerts, and Apothiki scheduled pending-work reminders.
- Browser Web Push remains available for browser/PWA users. The corresponding server dispatchers now fan out to native FCM where remote notifications are needed; per-device delivery claims prevent duplicate successful deliveries and permit retries for failed module sends.
- Native category controls are available for Predictions and Admin backup/health. Dromologia and Apothiki have independent enable/test/disable controls. Shared work logout disables Predictions, Admin backup, Dromologia and Apothiki subscriptions; Admin logout disables Keep Alive. Global FCM disable clears all module flags.
- Server delivery is restricted to approved account identities with an unexpired Predictions session for Predictions/work modules, and approved Admin accounts with an active session for backup/health notifications. Admin backup cron dispatch uses a server-side secret; no service-role key or cron secret is embedded in the APK.
- Reminder uses exact local AlarmManager notifications when Android grants exact-alarm access, with WorkManager fallback and reboot/time/timezone rescheduling. It intentionally does not duplicate device-local reminders through remote FCM.
- The Applications Android project still does not contain android/app/google-services.json. The build only applies the Google Services plugin when that file exists, and Firebase Messaging cannot obtain a device token without the matching Firebase configuration. Therefore server-side FCM flows are implemented but physical-device FCM delivery is not yet operational or verified in the APK.
- The Android package ID is gr.seemsfunny.applications.native. Firebase configuration must be created/confirmed for this exact package; do not change the APK applicationId, because that would break in-place updates.
- Remaining notification acceptance gate: add the valid Firebase Android configuration, install the eventual APK, and verify registration, test messages, each module category, logout cleanup, scheduled Admin alerts, Dromologia/Apothiki events, and Android 13+ notification permission behavior on the physical device.

## Native architecture and parity requirements

- Native Android navigation and screens; no remote app iframes/WebView as the implementation of the 12 sections.
- Shared typed networking layer for the existing Supabase Edge Functions and external APIs. Preserve server-side authorization; never replace it with client-only checks.
- Encrypted credential/session storage and explicit role/permission handling.
- App-private local persistence for reminders, parking, games and Activity history; preserve import/export compatibility.
- WorkManager for deferred background work; native notification channels, runtime notification permission and FCM/Web Push migration where required.
- Health Connect for Activity; Android location APIs and map/navigation intents for Parking; forecast/EPG/movie providers for Kairos and TV Guide.
- Preserve shared staff/leave/route data relationships across Voltes, Douleia, Apothiki, Adeies and Staff.
- Keep the existing web/PWA projects unchanged for other users unless a backend compatibility fix is necessary.

## Recent verified implementation batch — 2026-12-06

- Removed stale Admin backup-dialog state references and added a preflight assertion against their return.
- Added native Sudoku and Reversi rules dialogs. Both games now restore into a paused state and persist pause/resume transitions, preventing timers from advancing immediately on screen entry.
- Added native Admin backup FCM enable/test/disable controls, explicit Android notification permission handling, and clear Firebase/approved-Admin-session prerequisites.
- Separated FCM device registration from Predictions opt-in. Only the Predictions screen explicitly binds/enables Predictions notifications; Admin and Voltes registration do not silently enable them. Token refresh preserves existing module preferences and recognizes Voltes, Predictions and Admin identities.
- Compared the duplicated Activity Android sources: HealthSync.kt and ActivityCloud.kt are identical; the Applications BackupCrypto.kt adds encrypted-backup decryption and input bounds; the Applications DashboardActivity.kt is Compose-native rather than the standalone repository's legacy WebView.
- GitHub Actions native preflight run #90 (47607506168) passed on 2026-12-06. This is the Node-based source/routing/notification preflight only; it is not a Kotlin compilation, Android instrumentation run or APK build.

## Native notification and Dromologia Admin batch — 2026-12-06

- Added `dromologia_enabled` and `apothiki_enabled` subscription flags plus per-device delivery deduplication to the central FCM registry. The migration is applied and stored in the Voltes repository.
- Extended `voltes-fcm` with authenticated Dromologia and Apothiki delivery, per-module enable/test/disable actions, account-bound opt-in and retry-safe per-device delivery claims. The deployed central function is ACTIVE at version 7.
- Updated the Dromologia push dispatcher to fan out departure, arrival and delay events to native FCM alongside browser Web Push. The deployed `douleia-push` is ACTIVE at version 9, with retry-safe native delivery for delay alerts and activity events.
- Updated the Apothiki push dispatcher to fan out scheduled pending-work reminders to native FCM alongside browser Web Push. The deployed `apothiki-push` is ACTIVE at version 4, with per-device native FCM failure accounting and retry support.
- Added native notification enable/test/disable controls to Dromologia and Apothiki, plus authenticated native Admin editing for Apothiki notification schedule enablement and up to 24 time slots. Server dispatch now filters to devices linked to currently approved work accounts; shared logout disables Predictions, Dromologia, Apothiki and Admin backup subscriptions before clearing the session.
- Routed native Dromologia correction/removal through the server-verified Admin `admin-routes` endpoint and added a paginated Admin audit-history tab. Arrival time can be cleared; the native form enforces the server's minimum reason length and hides correction/removal from non-Admin users.
- Native preflight run #103 (`47611022722`) passed. This checks source-level controls and routing, not Kotlin compilation, instrumentation or physical FCM delivery.
- Remaining delivery prerequisite: valid Firebase Android configuration for package `gr.seemsfunny.applications.native` and a physical-device test. The Firebase configuration is not present in the repository.

## Voltes game Admin parity batch — 2026-12-06

- Added a native Admin panel for pending game-member approvals, pending activity approvals/rejections and pending group-activity approvals/rejections.
- Added native editing of per-sport reward rates and daily caps, group multipliers and shop catalogue prices.
- Added the server-backed economy preview/apply wizard with fingerprint conflict protection, plus season status, archive listing and guarded season rollover.
- All actions use the existing `voltes-game` Edge Function and Admin session; no direct client database access was added.
- Native preflight run #108 (`47611524684`) passed after the new source assertions. This is a source-level check, not Kotlin compilation or emulator validation.

## Reminder reliability and Kairos rendering batch — 2026-12-06

- Upgraded native Reminder scheduling to use `AlarmManager.setExactAndAllowWhileIdle` when exact-alarm access is granted, with WorkManager as the fallback when Android denies that access.
- Added the exact-alarm access guidance/status in Reminder settings, plus manifest permissions and receivers to rebuild schedules after boot, app replacement, clock/date changes, timezone changes and exact-alarm permission changes.
- Schedule-all now replaces stale work/alarm entries so changed dates and timezone offsets are recalculated rather than retaining old delays.
- Scanned all 39 native Kotlin source files for unexpanded `§{...}` interpolation markers. Three literal placeholders in Kairos weather metrics/summary were corrected, and the scan is now part of native preflight.
- Native preflight run #119 (`47612136001`) passed. This remains a source-level check; exact alarms, reboot restoration and notification timing still require physical-device validation.

## Predictions casino daily-limit Admin control — 2026-12-06

- Added `casino_daily_wager_limit` to `predictions_settings`, preserving the existing 500-coin default and constraining Admin changes to 100–2,000 per Europe/Athens day.
- Updated `predictions_casino_action` to read the configured limit for both initial wagers and Blackjack double/split wagers; the existing daily wager accounting remains unchanged.
- Extended the Admin economy preview/apply RPC with the new limit. The preview fingerprint now includes both current and proposed settings, so changing the limit after preview invalidates the plan. Audit records include old/new limits.
- Updated the deployed `predictions-account` Edge Function to validate and pass `casino_limit`; deployed version 42 is ACTIVE.
- Added the daily-limit control to native Predictions Admin economy settings. The existing default remains 500 until an Admin changes it; 2,000 is the maximum selectable value.
- A read-only Admin economy preview was executed successfully for a proposed limit of 2,000; the persisted setting remained 500. No production cap change was applied.
- Restricted the new Admin economy RPC to `postgres` and `service_role`; direct execution by `PUBLIC`, `anon` and `authenticated` is revoked. Verified the resulting function ACL.
- Native preflight run #129 (`47613766217`) passed after adding the daily-limit input and invalidating stale economy previews when any proposed value is edited.
- Native preflight run #136 (`47614575726`) passed after adding Admin Backup/health category preferences and an explicit Admin Keep Alive on/off control. Global FCM disable and Voltes Admin logout now also disable Keep Alive alerts.
- Admin Keep Alive can now be disabled even after the Admin token expires; enabling still requires a verified Admin session. Native Voltes loads the current Keep Alive state on screen entry.
- Native preflight run #138 (`47615062383`) passed after the automatic Keep Alive state load was added.

## Scheduled native Admin backup and health alerts — 2026-12-06

- Connected the existing `admin-backup-push` weekly schedule and daily system-health alerts to the central native FCM service, while preserving browser Web Push delivery.
- Native Admin FCM now uses per-device idempotent delivery claims for each weekly slot and health day; failed device sends release their claims for retry on the next dispatch.
- Added separate native preferences for weekly Backup reminders and system-health alerts. The server filters delivery to devices linked to currently approved Admin accounts.
- Added the `admin_backup_disabled_kinds` device preference column and extended the FCM delivery ledger to include the Admin module.
- Deployed `voltes-fcm` version 11 and `admin-backup-push` version 5; both are ACTIVE. Real device delivery still requires Firebase Android configuration.

## Completion gates

- [ ] Detailed function-by-function inventory completed for all 14 included destinations.
- [ ] Existing backend endpoints, request/response shapes, authentication and role permissions documented.
- [ ] Native navigation and shared application architecture implemented.
- [ ] All 12 non-game modules implemented in native UI and behavior.
- [ ] Sudoku and Reversi implemented in native UI and behavior.
- [ ] Local persistence, import/export, offline behavior and background work covered.
- [ ] Every feature has at least one relevant unit/instrumentation or contract test.
- [ ] No excluded game appears in the Android launcher.
- [ ] Static analysis, JavaScript legacy syntax checks where retained for shared engines, Kotlin compilation, instrumentation tests and APK signing all pass.
- [ ] One final signed APK built and delivered for real-device video acceptance.
- [ ] User-recorded device videos reviewed; visual/interaction defects fixed in a consolidated pass.


## Native parity implementation batch — 2026-12-06 (ride management, bike service editing, Activity analytics and themes)

- Added the missing Admin ride-completion workflow to native Voltes. It validates real distance, common group speed, elevation, moving time, actual attendees, slowdown observations and optional HTTPS Strava URL before calling the existing `rapid-responder` `finish` action. The values and request keys follow the existing browser `completion.js` contract.
- Added confirmed soft-delete actions for planned and completed rides through the existing Admin-authorized `delete` action. The UI explains that retention/recovery is governed by the server trash rules.
- Added per-rider ride statistics using completed-ride attendees, total distance, ride count, accumulated elevation and moving time. The display explicitly does not claim individual speed from the group's shared average.
- Added editing for existing bike service records through the existing `updateService` action, preserving the original bike ID (including non-default bikes).
- Added full editing of maintenance intervals, including interval distance/days, last-service odometer/date and notes, through the existing `saveMaintenance` upsert contract. Existing complete/delete actions remain.
- Added persistent native Voltes color theme selection (blue, green, white, black) and propagated the selected palette through the member extras and Admin screens.
- Added arbitrary local-calendar date-range filtering to Activity history, in addition to the quick period presets. Added selection of Health Connect biking sessions and per-source heart-rate comparison over the actual session time interval. No GPS route data is requested or inferred.
- These source changes are committed, but only count as accepted after the current Kotlin debug/release build and the relevant live-account/device checks pass.

## Remaining known gates after this batch

- Native Voltes shop now has category filtering and item preview; the browser's full product artwork/appearance preview still needs visual parity verification.
- Native Voltes now has a separate `voltes_enabled` preference and test/disable controls; it does not use the global FCM disable action.
- Firebase Android configuration for application ID `gr.seemsfunny.applications.native` is absent. FCM token registration and physical delivery cannot be completed until a valid `google-services.json` for that exact application ID is supplied/configured.
- Hardened `public.voltes_fcm_module_deliveries`: RLS is enabled; `PUBLIC`, `anon` and `authenticated` have no table privileges; `service_role` has only `INSERT`, `DELETE` and column-level `SELECT` on `module`, `delivery_key`, `device_id` for filtered cleanup. Verified `anon` cannot SELECT/TRUNCATE, `authenticated` cannot INSERT, and a rollback-only `SET LOCAL ROLE service_role` insert/delete contract test succeeds.
- Native feature contract tests against deployed Supabase Edge Functions, Android emulator/instrumentation checks, and real-device Health Connect/watch, GPS, exact-alarm and notification checks remain required. A successful Kotlin compile alone is not a 100% acceptance result.


## CI instrumentation coverage added

- The Android build workflow now has a separate emulator-backed instrumentation job, dependent on a successful debug/release assemble job.
- `NativeSuiteLaunchTest` launches every one of the 13 native launcher entries from the real launcher, verifies that no entry falls through to the placeholder screen, returns through the shared Applications button, and separately opens/returns from both included game screens (Sudoku and Reversi), covering all 14 included destinations.
- This is a startup/navigation smoke test, not a substitute for feature-level data-contract tests or physical-device checks. The first run must pass before this test can be treated as an established regression gate.


## Backend notification regression verification

- The Voltes repository's full existing smoke/regression workflow passes after the native FCM weather extension, including the mocked native FCM-only delivery case.
- A Deno type-check workflow now checks `voltes-fcm`, `voltes-push` and `voltes-weather`; all three checks pass.
- Live Supabase functions are active at `voltes-fcm` v13, `voltes-push` v8 and `voltes-weather` v8. The live `voltes_fcm_devices` table confirms the new `voltes_enabled` column, and the existing registered device retains its opt-in.

## Native parity implementation batch — 2026-12-06 (continued)

- Dromologia native now follows the browser's three-tab navigation and daily route schedule: the 2026-11-30 BG to B/G split, weekday-only starts, optional second Combo expansion/collapse, active-driver exclusion, shared staff avatars and browser-style driver tiles.
- Dromologia history now paginates safely, filters by date/route/driver, compares completed runs against live route records, and exports the filtered result with duration. Monthly statistics load the full month and show route/driver averages and route-record comparisons.
- Voltes native navigation now matches the browser's five bottom tabs (Home, Profile, Shop, Sport, More). More exposes ride history, public member directory, authenticated XP/sport ranking with period filters, achievements, group activity, gifts/shop, bike maintenance, settings and a deep link to the native Activity screen.
- Voltes state now includes public member avatars and aggregate group participation. The native directory shows public member profiles and activity totals; the authenticated ranking uses the existing `voltes-game` state response and the same XP/sport/period ranking dimensions as the browser.
- Activity now has the browser-matched four-tab navigation (Today, History, Stats, Settings) with a daily metrics dashboard; the Health Connect connection, encrypted import/export, and background-sync controls are grouped under Settings.
- Parking now has a live follow-location map mode and a scrollable screen so map actions and history remain reachable on short displays.
- Added individual Sudoku and Reversi launches, Dromologia internal tabs, Voltes More/member-directory/achievements/history/bike/Activity navigation to `NativeSuiteLaunchTest`. The current GitHub Actions build and emulator instrumentation run must pass before these changes are accepted.

## Release candidate status — 2026-12-06

- Signed Android release `v2.0.6` is published for package `gr.seemsfunny.applications.native` (versionCode 12). The release contains `app-release.apk` and its SHA-256 file.
- Debug and signed release assembly both pass on the current native source.
- The first emulator smoke attempt did not reach test execution: the GitHub Linux runner has no hardware acceleration, and QEMU refused `-accel off` without `ANDROID_I_WANT_MY_TCG=yes` (`emulator-5554` was never created). This is an emulator provisioning failure, not an app assertion failure.
- The workflow now uses the stable API 34 Google APIs image, SwiftShader, no snapshots, a 15-minute boot timeout, and explicitly enables TCG software CPU emulation with `ANDROID_I_WANT_MY_TCG=yes`. The replacement emulator run is pending.
- `app/google-services.json` is not present. Firebase Cloud Messaging remote delivery therefore remains unconfigured; local notifications and app-side notification controls are separate. Final device acceptance still requires Firebase configuration and real Android-device testing.


## Activity wearable-data coverage extension — 2026-12-06

- Expanded the native Health Connect reader from the initial eight categories to 24 provider-backed record classes: steps, heart rate, resting heart rate, oxygen saturation, sleep, active/total calories, blood pressure, body temperature, weight, respiratory rate, VO₂ max, basal metabolic rate, body fat, floors climbed, elevation gain, HRV, height, cycling cadence, cycling power, speed, step cadence, exercise sessions and distance.
- Added matching Android Health Connect read permissions, visible Activity dashboard/history labels for the additional metrics, and JSON import validation for the new record types. Individual sleep-session stages (awake, light, deep, REM and related states) are now preserved as separate interval records and included in history/JSON import.
- Extended the overnight worker's overlapping backfill window from 7 to 30 days so delayed WorkManager execution does not immediately create a gap in local history. Duplicate records remain deduplicated by source/type/record ID.
- This remains a provider-agnostic Health Connect integration, not a universal direct Bluetooth protocol. The APK can import only data that a watch companion app actually publishes to Health Connect or that the user supplies through supported import files. Each watch/provider's metric coverage and overnight delivery timing must be verified on a real device.
- The latest Kotlin build and emulator instrumentation must pass before this batch is accepted; watch-provider and Health Connect permission verification remains a physical-device acceptance gate.
