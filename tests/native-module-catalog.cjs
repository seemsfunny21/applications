const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");

const root = path.resolve(__dirname, "..");
const read = (file) => fs.readFileSync(path.join(root, file), "utf8");
const manifest = read("android/app/src/main/AndroidManifest.xml");
const catalog = read("android/app/src/main/java/gr/seemsfunny/activitybridge/NativeModuleCatalog.kt");
const host = read("android/app/src/main/java/gr/seemsfunny/activitybridge/NativeApplicationActivity.kt");
const games = read("android/app/src/main/java/gr/seemsfunny/activitybridge/NativeGamesScreens.kt");
const activity = read("android/app/src/main/java/gr/seemsfunny/activitybridge/NativeApplicationActivity.kt");
const fcm = read("android/app/src/main/java/gr/seemsfunny/activitybridge/VoltesFcmService.kt");
const reminder = read("android/app/src/main/java/gr/seemsfunny/activitybridge/ReminderScheduler.kt");
const reminderScreen = read("android/app/src/main/java/gr/seemsfunny/activitybridge/ReminderScreen.kt");
const reminderReceivers = read("android/app/src/main/java/gr/seemsfunny/activitybridge/ReminderReceivers.kt");
const admin = read("android/app/src/main/java/gr/seemsfunny/activitybridge/AdminScreen.kt");
const adminRepository = read("android/app/src/main/java/gr/seemsfunny/activitybridge/NativeAdminRepository.kt");
const voltes = read("android/app/src/main/java/gr/seemsfunny/activitybridge/VoltesScreen.kt");
const warehouse = read("android/app/src/main/java/gr/seemsfunny/activitybridge/WarehouseScreen.kt");
const warehouseRepository = read("android/app/src/main/java/gr/seemsfunny/activitybridge/NativeWarehouseRepository.kt");
const dromologia = read("android/app/src/main/java/gr/seemsfunny/activitybridge/DromologiaScreen.kt");
const dromologiaRepository = read("android/app/src/main/java/gr/seemsfunny/activitybridge/NativeDromologiaRepository.kt");
const predictions = read("android/app/src/main/java/gr/seemsfunny/activitybridge/PredictionsScreen.kt");
const predictionsRepository = read("android/app/src/main/java/gr/seemsfunny/activitybridge/PredictionsRepository.kt");
const voltesRepository = read("android/app/src/main/java/gr/seemsfunny/activitybridge/NativeVoltesRepository.kt");
const authRepository = read("android/app/src/main/java/gr/seemsfunny/activitybridge/NativeAuthRepository.kt");
const nativePushCard = read("android/app/src/main/java/gr/seemsfunny/activitybridge/NativeModulePushCard.kt");
const updater = read("android/app/src/main/java/gr/seemsfunny/activitybridge/AppUpdater.kt");
const gradle = read("android/app/build.gradle.kts");

const modules = [
  "ADMIN", "VOLTES", "ACTIVITY", "DOULEIA", "REMINDER", "PARKING", "KAIROS",
  "TV_GUIDE", "PREDICTIONS", "APOTHIKI", "ADEIES", "STAFF", "SUDOKU", "REVERSI"
];
for (const module of modules) assert.match(catalog, new RegExp("\\b" + module + "\\("), `Missing native catalog module: ${module}`);

const nativeActivityStart = manifest.indexOf('<activity android:name=".NativeApplicationActivity"');
const nativeActivity = manifest.slice(nativeActivityStart, manifest.indexOf("</activity>", nativeActivityStart));
assert.ok(nativeActivityStart >= 0 && nativeActivity.includes('android:launchMode="singleTop"') && nativeActivity.includes("android.intent.action.MAIN") && nativeActivity.includes("android.intent.category.LAUNCHER"), "NativeApplicationActivity must be the singleTop launcher");
assert.doesNotMatch(manifest, /\.HomeActivity" android:exported="true">[\\s\\S]*?android\.intent\.action\.MAIN/);

const screenRoutes = [
  ["AdminScreen", "AdminScreen("],
  ["VoltesScreen", "VoltesScreen("],
  ["ActivityScreen", "ActivityScreen("],
  ["DromologiaScreen", "DromologiaScreen("],
  ["ReminderScreen", "ReminderScreen("],
  ["ParkingScreen", "ParkingScreen("],
  ["KairosScreen", "KairosScreen("],
  ["TVGuideScreen", "TVGuideScreen("],
  ["PredictionsScreen", "PredictionsScreen("],
  ["WarehouseScreen", "WarehouseScreen("],
  ["WorkDirectoryScreen", "WorkDirectoryScreen("],
  ["NativeSudokuScreen", "NativeSudokuScreen("],
  ["NativeReversiScreen", "NativeReversiScreen("]
];
for (const [screen, call] of screenRoutes) {
  assert.ok(host.includes(call), `Native host does not route to ${screen}`);
  assert.ok(fs.existsSync(path.join(root, "android/app/src/main/java/gr/seemsfunny/activitybridge", screen + ".kt")) || games.includes("fun " + screen), `Missing source for ${screen}`);
}
assert.ok(!host.includes("Η native οθόνη αυτής της ενότητας βρίσκεται σε φάση υλοποίησης."), "Generic placeholder screen remains reachable");
assert.ok(games.includes("NativeSudokuEngine") && games.includes("reversiMinimax"), "Native game engines are missing");
assert.ok(games.includes('NativeGameStore.save(context, "sudoku"') && games.includes('NativeGameStore.save(context, "reversi"'), "Native game persistence is missing");
assert.ok(games.includes("native_sudoku_stats") && games.includes("native_reversi_stats"), "Native game statistics are missing");
assert.ok(games.includes('optBoolean("paused", true) ?: true') && (games.match(/\.put\("paused", paused\)/g) || []).length === 2, "Native games must restore paused state and avoid starting timers on entry");
assert.ok(games.includes("showErrors, paused)") && games.includes("history, paused)"), "Native games must persist pause/resume state immediately");
assert.ok((games.match(/Κανόνες Sudoku/g) || []).length === 1 && (games.match(/Κανόνες Reversi/g) || []).length === 1, "Native game help dialogs are missing");
assert.ok(games.includes("nativeSignedIntList(64, -1, 1)"), "Reversi signed board restoration is missing");
assert.ok(activity.includes('intent.getStringExtra("open_module")') && activity.includes("NativeApplicationsRoot(initialRoute = requestedModule, routeRequest = routeRequest)") && activity.includes("routeRequest++"), "Native notification deep-link handling is missing");
assert.ok(activity.includes("AppUpdater.check(this@NativeApplicationActivity)") && activity.includes("AppUpdater.installPending(this)") && updater.includes("ComponentActivity"), "Native launcher auto-update flow is missing");
assert.doesNotMatch(manifest, /HomeActivity|WebView/);
assert.ok(!fs.existsSync(path.join(root, "android/app/src/main/java/gr/seemsfunny/activitybridge/HomeActivity.kt")), "Legacy WebView Activity source still exists");
const kotlinFiles = [];
function collectKotlin(dir) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) collectKotlin(full);
    else if (entry.isFile() && entry.name.endsWith(".kt")) kotlinFiles.push(full);
  }
}
collectKotlin(path.join(root, "android/app/src/main/java"));
for (const file of kotlinFiles) {
  const source = fs.readFileSync(file, "utf8");
  assert.doesNotMatch(source, /android\.webkit\.WebView|\bWebView\s*\(/, "WebView implementation remains in " + path.relative(root, file));
  assert.doesNotMatch(source, /§\{/, "Unexpanded Kotlin string interpolation marker remains in " + path.relative(root, file));
}
assert.ok(!gradle.includes("androidx.webkit:webkit") && !gradle.includes("copyActivityDashboard"), "Legacy WebView assets/dependency are still packaged");
assert.ok(fcm.includes("NativeApplicationActivity::class.java") && fcm.includes('putExtra("open_module", module)') && fcm.includes('?: "voltes"'), "FCM notifications do not route to native modules");
assert.ok(reminder.includes("NativeApplicationActivity::class.java") && reminder.includes('putExtra("open_module", "reminder")'), "Reminder notifications do not open native Reminder");
assert.ok(reminder.includes("setExactAndAllowWhileIdle") && reminder.includes("exactAlarmAvailable(context)") && reminder.includes("ExistingWorkPolicy.REPLACE"), "Native Reminder exact alarms or WorkManager fallback are incomplete");
assert.ok(reminderScreen.includes("ACTION_REQUEST_SCHEDULE_EXACT_ALARM") && reminderScreen.includes("exactAlarmGranted"), "Native Reminder exact-alarm permission guidance is missing");
assert.ok(reminderReceivers.includes("class ReminderAlarmReceiver") && reminderReceivers.includes("class ReminderBootReceiver") && reminderReceivers.includes("ReminderScheduler.scheduleAll"), "Native Reminder alarm/reboot receivers are missing");
assert.ok(manifest.includes("android.permission.SCHEDULE_EXACT_ALARM") && manifest.includes("android.permission.RECEIVE_BOOT_COMPLETED") && manifest.includes(".ReminderBootReceiver"), "Reminder exact-alarm and reboot permissions are missing");
assert.ok(admin.includes("checkApps()") && admin.includes("loadVersions()") && adminRepository.includes("checkPublishedApps") && adminRepository.includes("latestVersions"), "Native Admin diagnostics are incomplete");
assert.ok(admin.includes("backupCoreDb && backupDromologiaDb && backupStorage && backupFunctions && backupGitHub"), "Native Admin backup confirmation checklist is missing");
assert.doesNotMatch(admin, /\bbackup(Sql|Files|Code)\b/, "Obsolete Admin backup state references remain");
assert.ok(voltes.includes('"routes" ->') && voltes.includes('"trash" ->') && voltes.includes('"stats" ->') && voltes.includes('"history" ->'), "Native Voltes Admin routes, trash, statistics or historical entry is missing");
assert.ok(voltes.includes('rideAction("addHistoricalRide"') && voltes.includes('if (routeEditId.isBlank()) "saveRoute" else "editRoute"') && voltes.includes('rideAction("deleteRoute"'), "Native Voltes route and historical ride actions are missing");
assert.ok(voltes.includes('adminPanel = "game"') && voltes.includes("loadGameAdminPanel()") && voltes.includes('gameAdminAction("approve_member"') && voltes.includes('gameAdminAction("approve_activity"') && voltes.includes('gameAdminAction("approve_group"'), "Native Voltes game Admin approvals are missing");
assert.ok(voltes.includes('gameAdminAction("set_rate"') && voltes.includes('gameAdminAction("set_multiplier"') && voltes.includes('gameAdminAction("set_price"') && voltes.includes('"economy_apply"') && voltes.includes('"season_start"'), "Native Voltes game economy and season administration are incomplete");
assert.ok(voltes.includes('horizontalScroll(rememberScrollState())') && voltes.includes("economyReward.replace(',', '.')"), "Native Voltes Admin navigation and decimal input handling are incomplete");
assert.ok(voltes.includes('NativeVoltesRepository.fcm(context, "adminAlerts", enabled = next)') && voltesRepository.includes('fcm(context, "adminAlerts", enabled = false)') && voltesRepository.includes("fun adminLogout(context: Context)"), "Native Admin Keep Alive notification toggle and logout cleanup are missing");
assert.ok(warehouse.includes("Εξαγωγή CSV περιόδου") && warehouse.includes("taskStartedAt") && warehouse.includes("csvField"), "Native Warehouse CSV start-time export is missing");
assert.ok(dromologia.includes("Ημερομηνία;Δρομολόγιο;Οδηγός;Αναχώρηση;Άφιξη") && dromologia.includes("\\uFEFF"), "Native Dromologia CSV compatibility is missing");
assert.ok(predictions.includes("predictionsPushKinds") && predictions.includes("requestNativeFcm()") && predictions.includes("savePushPreferences()"), "Native Predictions push preferences are missing");
assert.ok(predictions.includes('NativeVoltesRepository.fcm(context, "predictionsTest")') && predictionsRepository.includes('PUSH_URL'), "Native Predictions FCM test or preferences endpoint is missing");
assert.ok(voltesRepository.includes('body.put("predictionsSession", it)'), "Native FCM registration is not linked to the active Predictions account");
assert.ok(voltesRepository.includes("fun hasPushIdentity(context: Context)") && fcm.includes("NativeVoltesRepository.hasPushIdentity(this)"), "FCM token rotation must work for Predictions and Admin-only sessions, not only Voltes members");
assert.ok(admin.includes("requestAdminPush()") && admin.includes('NativeVoltesRepository.fcm(context, "adminBackupEnabled", enabled = true)') && voltesRepository.includes('action == "adminBackupEnabled"'), "Native Admin FCM enable/test/disable controls are missing");
assert.ok(admin.includes("saveAdminPushPreferences()") && admin.includes("adminBackupDisabledKinds") && admin.includes('"adminBackupPreferences"') && voltesRepository.includes("disabledKinds: List<String>? = null"), "Native Admin backup/health notification category preferences are missing");
assert.ok(admin.includes("Απαιτείται Firebase Android configuration") && admin.includes("ενεργή εγκεκριμένη σύνδεση Admin στις Προβλέψεις"), "Native Admin FCM prerequisites must be explicit to the user");
assert.ok(admin.includes('includePredictionsSession = false') && voltesRepository.includes("includePredictionsSession: Boolean = false") && predictions.includes('includePredictionsSession = true'), "Only explicit Predictions opt-in may bind/enable Predictions notifications");
assert.ok(predictions.includes("adminCasinoLimit") && predictions.includes('"casino_limit"') && predictions.includes("100..2000") && predictions.includes("Συνολικό ημερήσιο ποντάρισμα καζίνο"), "Native Predictions Admin must expose the adjustable daily casino wager cap");
assert.ok(dromologia.includes("requestDromologiaPush()") && dromologia.includes('NativeVoltesRepository.fcm(context, "dromologiaEnabled", enabled = true)') && dromologia.includes("NativeModulePushCard("), "Native Dromologia FCM enable/test/disable controls are missing");
assert.ok(warehouse.includes("requestApothikiPush()") && warehouse.includes('NativeVoltesRepository.fcm(context, "apothikiEnabled", enabled = true)') && warehouse.includes("NativeModulePushCard("), "Native Apothiki FCM enable/test/disable controls are missing");
assert.ok(nativePushCard.includes("onEnable: () -> Unit") && nativePushCard.includes("onTest: () -> Unit") && nativePushCard.includes("onDisable: () -> Unit"), "Shared native module notification card is incomplete");
assert.ok(warehouse.includes("Πρόγραμμα ειδοποιήσεων") && warehouse.includes("savePushSchedule()") && warehouse.includes("pushScheduleTimes.size < 24"), "Native Apothiki Admin schedule controls are incomplete");
assert.ok(warehouseRepository.includes("fun pushSettings(context: Context)") && warehouseRepository.includes("fun savePushSettings(context: Context") && warehouseRepository.includes('setRequestProperty("x-predictions-session", session)'), "Native Apothiki push schedule must use the authenticated work session");
assert.ok(dromologia.includes('tab == "audit" && isAdmin') && dromologia.includes("NativeDromologiaRepository.adminAudit(context, offset)"), "Native Dromologia Admin audit history is missing");
assert.ok(dromologia.includes("NativeDromologiaRepository.adminAction(context, action, fields)") && dromologiaRepository.includes('setRequestProperty("x-predictions-session", token)'), "Native Dromologia corrections/removals must use the authenticated Admin endpoint");
assert.ok(dromologiaRepository.includes('JSONObject().put("action", "audit")') && dromologiaRepository.includes("data class DromologiaAuditEntry"), "Native Dromologia audit contract model is missing");
assert.ok(dromologia.includes('if (isAdmin) TextButton(onClick = { onEdit(run) })') && dromologia.includes('if (isAdmin) TextButton(onClick = { openCorrection(run) })'), "Native Dromologia correction actions must be Admin-gated");
assert.ok(dromologia.includes('?: JSONObject.NULL') && dromologia.includes("editReason.trim().length < 4"), "Native Dromologia correction must support clearing arrival and enforce server reason length");
assert.ok(voltesRepository.includes('action == "dromologiaEnabled"') && voltesRepository.includes('action == "apothikiEnabled"'), "Native Dromologia and Apothiki FCM actions must carry the authenticated work session");
assert.ok(voltesRepository.includes('(action == "dromologiaEnabled" || action == "apothikiEnabled") && enabled == true') && voltesRepository.includes('body.put("predictionsSession", it)'), "Enabling native Dromologia/Apothiki FCM must bind the active approved work session");
assert.ok(authRepository.includes('NativeVoltesRepository.fcm(context, "predictionsEnabled", enabled = false)') && authRepository.includes('NativeVoltesRepository.fcm(context, "dromologiaEnabled", enabled = false)') && authRepository.includes('NativeVoltesRepository.fcm(context, "apothikiEnabled", enabled = false)') && authRepository.includes('NativeVoltesRepository.fcm(context, "adminBackupEnabled", enabled = false)'), "Shared logout must disable account-bound native notification subscriptions");
console.log("Native module catalog, launcher manifest and screen routing checks passed.");
