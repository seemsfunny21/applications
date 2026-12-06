# Native parity matrix — Applications Android

Snapshot: 2026-12-06. This is a working implementation and gap inventory, not a completion claim.

## Included destinations

| Destination | Native entry point | Native implementation present | Remaining parity work |
|---|---|---|---|
| Admin | `AdminScreen.kt` | Native system-maintenance status/check/repair, backup receipt confirmation checklist, published-app HTTP health checks, GitHub repository version list, Admin backup/health FCM enable/test/disable and separate category preferences | Firebase Android configuration and an approved Predictions Admin session are required to activate FCM; verify scheduled backup/health delivery and every remaining web Admin action |
| Ποδηλασία | `VoltesFeatureScreen.kt` + `VoltesRepository.kt` | Native currently exposes planned/completed rides, member registration/login/profile and ride sign-up/cancel. The latest native batch adds authenticated activity status/join/manual activity submission, shop catalogue/purchase and a first bicycle/service/maintenance workflow using the existing `voltes-game` and `bike-services` Edge Functions. Bike selection/default, service creation/history, maintenance creation/completion are wired to the server. | **Remaining parity gap:** Admin ride management, route templates/editing, historical rides, rider directory/statistics, backup/restore/trash, full bike details/tyre-pressure/odometer editing, service editing/deletion and maintenance edit/delete, Activity pairing UI, shop category/preview/equip/gift, activity history/plans/groups/chat/gifts, game Admin controls, themes and notification settings are not fully represented. New flows require live-account contract tests; the game/shop catalog and purchase response must be verified against deployed data. |
| Δραστηριότητα | `ActivityScreen.kt` | Native Compose dashboard, Health Connect permissions and reading, daily steps, local history, charts/statistics, Activity pairing, imports/exports and background sync | Verify all source filters/metrics and real watch-provider output on device; no direct universal Bluetooth watch protocol |
| Δρομολόγια | `DromologiaScreen.kt` | Daily route operations, start/arrival, Admin-only correction/removal through authenticated `admin-routes`, Admin audit history, history filters, route/driver statistics, CSV export and native FCM enable/test/disable | Firebase Android configuration and physical delivery test; verify all role and correction edge cases |
| Υπενθυμίσεις | `ReminderScreen.kt` | Local SQLite persistence, repeat rules, categories, exact AlarmManager notifications with WorkManager fallback, notification test/preferences, import/export and reboot/time/timezone rescheduling | Validate recurrence edge cases, exact timing under Doze and permission/reboot behavior on a physical device |
| Πάρκινγκ | `ParkingScreen.kt` | Native GPS capture, local five-position history, reverse geocoding, OSM/CARTO map, navigation and Google Street View handoff | Verify offline map, follow mode, geocoding failure and permission-denial behavior against the source |
| Καιρός | `KairosScreen.kt` | Native weather repository and screen | Verify every source field, search/cache fallback and cycling recommendation behavior |
| Πρόγραμμα TV | `TVGuideScreen.kt` | Native EPG current/next progress, channel rows, daily selection, TMDB recommendations, ratings and trailer links | Verify EPG fallback/refresh and all channel/date edge cases against the source |
| Προβλέψεις | `PredictionsScreen.kt` | Native login/session, predictions, account/admin workflows, game, bank, casino, shop, chat, shared work identity, native FCM registration/test/category preferences and Admin-adjustable daily casino wager cap (100–2.000) | Complete action-by-action parity checklist; verify every push category, quiet-hours behavior and account/session edge cases |
| Αποθήκη | `WarehouseScreen.kt` | Native picking, fixed-person rules, start times, day history, staff/leave sync, weekly schedules, statistics, backup/restore, CSV export of first-start times, native FCM enable/test/disable and Admin push schedule editing | Firebase Android configuration and physical delivery test; verify every export/backup/initial-transfer conflict case |
| Άδειες | `WorkDirectoryScreen.kt` | Shared native staff directory, roles, active state, leave creation/history/deletion and shared authentication | Verify all permissions, validation, access restrictions and source-specific role rules |
| Προσωπικό | `WorkDirectoryScreen.kt` | Shared native staff directory, search, roles, active state and leave visibility | Verify all permissions, validation, access restrictions and shared-record consistency |
| Sudoku | `NativeSudokuScreen` | Native unique-solution puzzle generator, difficulty, notes, erase, undo, timer, pause/resume restoration, error highlighting, persistent current puzzle, in-game rules dialog and win/loss/best-time statistics | Verify puzzle quality, persistence and stats with automated game tests; compare remaining settings/help details with source |
| Reversi | `NativeReversiScreen` | Native legal-move engine, pass rules, positional minimax CPU, difficulty, hints, undo, timer, pause/resume restoration, persistent board/history, in-game rules dialog and CPU/local statistics | Verify AI strength and all endgame/undo/statistics cases against source |

## Shared native infrastructure present

- Compose launcher and module navigation in `NativeApplicationActivity.kt`; manifest launches this Activity as `singleTop`.
- Notification deep links can route to a named native module; Voltes FCM and local Reminder notifications use this path.
- Shared login/session flow for Predictions, Dromologia, Warehouse, Adeies and Staff.
- Secure session/token storage and typed repositories for the central services.
- Health Connect, Activity pairing and scheduled synchronization.
- Native location/map handling, exact AlarmManager reminder scheduling with WorkManager fallback, TV guide and weather repositories.
- Native FCM registration, test and module deep-link routing cover Voltes, Predictions, Admin backup/Keep Alive, Dromologia and Apothiki. Dromologia departure/arrival/delay events and Apothiki scheduled pending-work reminders now dispatch through FCM; native Apothiki Admin schedule editing is available. Token rotation recognizes Voltes-member, Predictions-session and Admin-session identities; shared logout disables account-bound module subscriptions, and server dispatch suppresses devices whose work account is no longer approved or whose session has expired. Reminder uses exact local AlarmManager notifications when allowed and WorkManager fallback otherwise; remote Web Push is not duplicated inside the APK. Firebase Android configuration is absent from the repository.

## Known blockers to a 100% declaration

1. A route to a native screen is not proof of feature parity. Every source control, action, backend request, permission, error state and data relationship needs a mapped acceptance test.
2. Native FCM registration/delivery is implemented for Voltes, Predictions, Admin backup/Keep Alive, Dromologia and Apothiki. Dromologia and Apothiki retain their existing Web Push paths for browser users, while the same scheduled/event dispatch now also calls the native FCM endpoint. Reminder uses native exact local alarms with WorkManager fallback rather than duplicating its local reminders through remote FCM. Browser Service Worker subscriptions do not work as a substitute inside the APK. Firebase Android configuration is not present in the repository, so physical FCM delivery remains unverified.
3. The Predictions, Dromologia and Warehouse source applications still need a complete production action-to-native acceptance matrix, including all admin and failure paths.
4. Supabase Edge Functions and live schemas are part of the source of truth. GitHub files alone do not prove deployed function parity.
5. The latest native changes are being compiled by GitHub Actions. A green assemble job is required before accepting the source change; Android instrumentation and physical-device tests remain separate acceptance gates.
6. Real watch-provider output, Health Connect permissions, notification delivery, GPS and battery/background behavior require a physical Android device test.

## Completion rule

Do not report 100% until every row has a completed source-to-native feature checklist, all included routes open real native screens, tests cover the acceptance criteria, required push delivery is native, and the final signed APK plus Android 15 emulator checks pass. The final physical-device and real-watch acceptance remains after APK delivery.
