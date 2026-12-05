# Native parity matrix — Applications Android

Snapshot: 2026-12-05. This is an implementation inventory, not a completion claim.

## Included destinations

| Destination | Native entry point | Data / service layer | Source project | Parity state |
|---|---|---|---|---|
| Admin | `AdminScreen.kt` | `NativeBackend.kt` | `seemsfunny21/admin` | Native screen exists; backup, health, push preferences and repair flows require source-by-source acceptance checks |
| Ποδηλασία | `VoltesScreen.kt` | `NativeVoltesRepository.kt` | `seemsfunny21/voltes` | Broad native workflows exist; verify full ride/member/bike/service/economy/trash/settings parity and FCM |
| Δραστηριότητα | `ActivityScreen.kt` | `HealthSync.kt`, `ActivityCloud.kt` | `seemsfunny21/activity` | Native Health Connect and data management exist; compare dashboard/import semantics with source app and real watch providers |
| Δρομολόγια | `DromologiaScreen.kt` | `NativeDromologiaRepository.kt` | `seemsfunny21/douleia` + deployed Dromologia functions | Native daily/history/stats/driver flows exist; verify corrections, roles, push preferences and CSV contract |
| Υπενθυμίσεις | `ReminderScreen.kt` | `ReminderScheduler.kt` | `seemsfunny21/reminder` | Native reminder UI/scheduling exists; verify repeat rules, import/export, categories and rescheduling edge cases |
| Πάρκινγκ | `ParkingScreen.kt` | Android location + local storage | `seemsfunny21/Parking` | Native screen exists; verify history, geocoding, map themes, follow mode, navigation and offline behavior |
| Καιρός | `KairosScreen.kt` | `KairosRepository.kt` | `applications/kairos` | Native screen/repository exist; verify search, cache, hourly/7-day fields and cycling recommendations |
| Πρόγραμμα TV | `TVGuideScreen.kt` | `TVGuideRepository.kt` | `seemsfunny21/tvguide` | Native EPG/movie screen exists; verify refresh, source fallback, current/next progress and metadata links |
| Προβλέψεις | `PredictionsScreen.kt` | `PredictionsRepository.kt` | `seemsfunny21/predictions` + deployed account API | Large native workflow exists; reconcile every production action, account/admin permissions, chat, casino, bank, shop, season and push |
| Αποθήκη | `WarehouseScreen.kt` | `NativeWarehouseRepository.kt` | `seemsfunny21/Apothiki` + deployed work-directory API | Native task/route workflow exists; verify fixed-person rules, first-start immutability, schedule, backups and shared staff |
| Άδειες | `WorkDirectoryScreen.kt` | `NativeWorkRepository.kt` | `seemsfunny21/adeies` + deployed work-directory API | Shared native directory exists; verify leave visibility, staff search, role/active edits and access restrictions |
| Προσωπικό | `WorkDirectoryScreen.kt` | `NativeWorkRepository.kt` | `seemsfunny21/staff` + deployed work-directory API | Shared native directory exists; verify employee/profile edits, active state and shared records |
| Sudoku | `NativeSudokuScreen` | Local native engine/state | `seemsfunny21/games/sudokufunny` | First native implementation added; parity, puzzle generation, notes, undo, timer, pause, persistence and stats still require review |
| Reversi | `NativeReversiScreen` | Local native engine/state | `seemsfunny21/games/reversifunny` | First native implementation added; parity, CPU strength, hints, pass rules, undo, timer, persistence and stats still require review |

## Shared native infrastructure present

- Compose launcher and module navigation in `NativeApplicationActivity.kt`.
- Shared login/session flow for Predictions, Dromologia, Warehouse, Adeies and Staff.
- Secure session/token storage and typed repositories for the central services.
- Health Connect, Activity pairing and scheduled synchronization.
- Native location/map handling, local reminder scheduling, TV guide and weather repositories.
- Firebase Messaging integration has been added for Voltes. A shared, permission-aware FCM registration/preferences/delivery path for every module has not yet been verified.

## Known blockers to a 100% declaration

1. A route to a native screen is not proof of feature parity. Each source control, action, backend request, permission, error state and data relationship needs a mapped acceptance test.
2. The two retained games previously fell through to a generic placeholder in the native host. Native screens and routes have now been added, but they have not been compiled or tested after these changes.
3. The Activity dashboard still uses packaged HTML/JavaScript assets inside its Activity module. Its Health Connect service is native, but the dashboard is not fully Compose-native.
4. The central Applications launcher remains a WebView in `HomeActivity`; the separate Compose launcher is `NativeApplicationActivity`. The app's launch/manifest path must be checked to ensure the delivered APK actually opens the intended all-native launcher.
5. Native FCM coverage is not yet unified across Admin, Predictions, Dromologia, Reminder and Apothiki. Browser Service Worker push cannot be assumed to work inside the APK.
6. Source-of-truth APIs deployed directly in Supabase must be checked against the live contracts; local GitHub files alone do not describe all production behavior.
7. No APK build or emulator run has been executed after the latest native game commits. The last successful signed build predates those changes.

## Completion rule

Do not report 100% until every row has a completed source-to-native feature checklist, all included routes open real native screens (not generic placeholders or remote iframe apps), tests cover the acceptance criteria, and the final signed APK plus Android 15 emulator checks pass. Real watch-provider sync and user-recorded device acceptance remain physical-device checks.
