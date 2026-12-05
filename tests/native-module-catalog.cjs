const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");

const root = path.resolve(__dirname, "..");
const read = (file) => fs.readFileSync(path.join(root, file), "utf8");
const manifest = read("android/app/src/main/AndroidManifest.xml");
const catalog = read("android/app/src/main/java/gr/seemsfunny/activitybridge/NativeModuleCatalog.kt");
const host = read("android/app/src/main/java/gr/seemsfunny/activitybridge/NativeApplicationActivity.kt");
const games = read("android/app/src/main/java/gr/seemsfunny/activitybridge/NativeGamesScreens.kt");

const modules = [
  "ADMIN", "VOLTES", "ACTIVITY", "DOULEIA", "REMINDER", "PARKING", "KAIROS",
  "TV_GUIDE", "PREDICTIONS", "APOTHIKI", "ADEIES", "STAFF", "SUDOKU", "REVERSI"
];
for (const module of modules) assert.match(catalog, new RegExp("\\b" + module + "\\("), `Missing native catalog module: ${module}`);

assert.match(manifest, /\.NativeApplicationActivity" android:exported="true">[\\s\\S]*?android\.intent\.action\.MAIN[\\s\\S]*?android\.intent\.category\.LAUNCHER/);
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
console.log("Native module catalog, launcher manifest and screen routing checks passed.");
